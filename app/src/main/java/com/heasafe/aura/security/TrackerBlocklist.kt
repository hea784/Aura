package com.heasafe.aura.security

import android.content.Context

/**
 * 广告 / 跟踪 / 恶意资源拦截引擎（EasyList + EasyPrivacy + StevenBlack 合并规则）。
 * 规则格式（assets/blocklist.txt / filesDir/rules_v2.txt）：
 *   D <domain>            域名及其子域
 *   P <domain>/<prefix>   域名 + URL 路径前缀
 *   A <domain>            例外（ABP @@ 允许）
 * 另加载 assets/cosmetic.txt / filesDir/cosmetic.txt：通用 cosmetic 选择器（注入 CSS 隐藏广告位）。
 * 匹配使用 HashSet + 父域 walks，仅 682 条路径规则按域索引，适配子资源高频路径。
 */
object TrackerBlocklist {

    @Volatile private var domainSet: HashSet<String> = HashSet()
    @Volatile private var allowSet: HashSet<String> = HashSet()
    @Volatile private var pathIndex: HashMap<String, MutableList<String>> = HashMap()
    @Volatile private var cosmetic: List<String> = emptyList()
    @Volatile private var loaded = false

    /** 通用广告路径启发式（低误报子串）。 */
    private val AD_PATH_MARKERS = listOf(
        "/ads/", "/adserver", "/ad_banner", "/banner_ad", "/popunder", "/prebid",
        "/advert/", "/adframe", "/adsense/", "googlesyndication", "doubleclick",
        "/ad_service", "/adservice", "/ad_click", "/adview", "/adslot",
        // 补充：原生广告 / 联盟 / 推广参数路径
        "/adx/", "/adcall", "/adimg", "/adpic", "/adjs", "/adloader", "/adunit",
        "/affiliate/", "/banners/", "/sponsor/", "/promoted/", "/tracking/",
        "/beacon", "/analytics/", "/pagead/", "/gampad/", "/pubads/",
        "/native-ad", "/interstitial", "/popup-ad", "/clicktrack"
    )

    /** 第三方广告域名启发式：路径看不出来时靠域名特征兜底（仅第三方资源）。 */
    private val AD_HOST_MARKERS = listOf(
        "googlesyndication", "googleadservices", "doubleclick", "adservice",
        "2mdn", "googletagservices", "adnxs", "adsrvr", "criteo", "taboola",
        "outbrain", "revcontent", "mgid", "propellerads", "popads", "adsterra",
        "smartadserver", "rubiconproject", "pubmatic", "openx", "yieldmo",
        "sharethrough", "amazon-adsystem", "moatads", "adcolony", "unityads",
        "applovin", "inmobi", "vungle", "chartboost", "ironsrc", "supersonicads"
    )

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                val d = HashSet<String>(); val a = HashSet<String>(); val p = HashMap<String, MutableList<String>>()
                // 优先使用可更新的 filesDir 规则，否则回退打包 assets；两份都并入
                listOf("blocklist.txt", "ads_extra.txt").forEach { name ->
                    val f = java.io.File(context.filesDir, if (name == "blocklist.txt") "rules_v2.txt" else name)
                    val stream = if (f.exists()) f.inputStream() else runCatching { context.assets.open(name) }.getOrNull()
                    stream?.bufferedReader()?.useLines { lines -> lines.forEach { raw -> parseLine(raw, d, a, p) } }
                }
                domainSet = d
                // 解析完成后统一处理 A/D 冲突：广告域的例外必须让位给 D 规则
                allowSet = HashSet(resolveAdExceptions(d, a))
                pathIndex = p

                val cosFile = java.io.File(context.filesDir, "cosmetic.txt")
                val cosStream = if (cosFile.exists()) cosFile.inputStream() else context.assets.open("cosmetic.txt")
                val raw = cosStream.bufferedReader().useLines { s -> s.filter { it.isNotBlank() }.take(COSMETIC_LIMIT).toList() }
                // 关键：从规则库提取的通用 ID（#AD_160 / #AC_ad…）丢失了站点限定，
                // 全局 display:none 会误伤任何网站里同名的正常布局容器 → 网站 UI 被破坏。
                // 只放行明确的广告选择器；通用 ID 不进入全局注入。
                cosmetic = sanitizeCosmetic(raw)
                // 62KB 的 CSS 每次进浏览页要拼两次（document-start + fallback），
                // 2500 条过滤 + 分块 + buildString 是每次都付的开销 → 加载时算一次缓存。
                cosmeticCssCache = cosmeticCssFor(BUILTIN_COSMETIC + cosmetic.filter { it.isNotBlank() })
                loaded = true
            } catch (_: Exception) {
                loaded = true
            }
        }
    }

    /** 单行解析：D 域名 / P 域名+路径前缀 / A 例外 / 其它视为裸域名（兼容旧格式）。 */
    private fun parseLine(
        raw: String,
        d: HashSet<String>,
        a: HashSet<String>,
        p: HashMap<String, MutableList<String>>
    ) {
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) return
        if (line.length < 3) return
        when (line[0]) {
            'D' -> {
                val domain = line.substring(2).trim().lowercase()
                // 上游规则里 D googleapis.com 这类整域规则会连带拦掉 CDN / 字体 / 播放 API，
                // 是本应用「网站能打开但视频/字体加载不出来」的根因。过滤掉，
                // 真正的广告端点在规则库里都有精确子域条目（如 pagead2、googlesyndication）。
                if (domain.isNotBlank() && domain !in UNSAFE_WHOLE_DOMAINS) d.add(domain)
            }
            'A' -> {
                val domain = line.substring(2).trim().lowercase()
                // 硬编码的 4 个 Google 广告域例外必须丢弃（A 优先级高于 D，
                // 等于关掉 AdSense/DoubleClick 拦截）。其余广告域由 resolveAdExceptions
                // 在解析完成后按语义统一处理。
                if (domain.isNotBlank() && domain !in AD_NETWORK_EXCEPTIONS) a.add(domain)
            }
            'P' -> run {
                val body = line.substring(2).trim().lowercase()
                val idx = body.indexOf('/')
                if (idx > 0) {
                    val host = body.substring(0, idx)
                    val prefix = body.substring(idx + 1)
                    if (host.contains('.') && prefix.isNotEmpty() && !isVideoStreamPath(host, prefix)) {
                        p.getOrPut(host) { mutableListOf() }.add(prefix)
                    }
                }
            }
            else -> if (line.contains('.')) d.add(line.lowercase()) // 兼容旧格式
        }
    }

    /** 上游规则里会误伤核心服务的整域条目（保留精确子域广告规则，去掉这些过宽的）。 */
    private val UNSAFE_WHOLE_DOMAINS = setOf(
        "googleapis.com" // 含 fonts./www./youtubei 等合法服务；广告端点用精确子域规则拦
    )

    /** Google 系四大广告投放域的硬编码例外过滤（A 优先级高于 D，等于关掉广告拦截）。 */
    private val AD_NETWORK_EXCEPTIONS = setOf(
        "pagead2.googlesyndication.com",       // AdSense 脚本
        "googleads.g.doubleclick.net",         // DoubleClick 广告投放
        "tpc.googlesyndication.com",           // 广告 iframe / safeframe 承载
        "safeframe.googlesyndication.com"
    )

    /** 例外必须保留的域：视频播放器依赖或公共服务 CDN，拦了会破功能。 */
    private val PROTECTED_EXCEPTIONS = setOf(
        "imasdk.googleapis.com",   // 视频播放器 IMA SDK
        "googleapis.com", "gstatic.com", "googleusercontent.com", "youtube.com",
        "cloudfront.net", "amazonaws.com", "bing.com", "jsdelivr.net", "unpkg.com",
        "github.com", "githubusercontent.com", "google.com"
    )

    /**
     * A/D 冲突后处理：广告域的例外让位给 D 规则。
     *
     * 规则库里有 75 个域同时被 A 和 D 覆盖，其中 32 个是明确广告网络
     * （adnxs.com / doubleclick.net / ads.twitter.com / moatads.com…）。
     * A 优先级高于 D → 这些广告域全被放行 → 拦不住广告。
     *
     * 判定：域名标签含广告语义（ad/ads/doubleclick/taboola…）且不是受保护公共服务域。
     * cloudfront / amazonaws / bing 这类公共服务的例外必须保留，不能一刀切。
     */
    internal fun resolveAdExceptions(domains: Set<String>, allows: Set<String>): Set<String> {
        val result = allows.toMutableSet()
        // 父域例外会让整个子树放行（matchesAllow 沿父域上溯），
        // 所以必须检查：例外域本身或其父域链是否命中广告语义
        result.removeAll { allow ->
            // 不要求 allow 有精确 D 规则：s0.2mdn.net / pubads.g.doubleclick.net
            // 这类广告投放域只有 A 例外、精确 D 在父域（2mdn.net / doubleclick.net），
            // matchesAllow 先于 matchesDomain 命中会直接放行。明确的广告语义例外一律移除。
            isAdNetworkDomain(allow) && allow !in PROTECTED_EXCEPTIONS
        }
        return result
    }

    /** 域名标签是否含明确广告语义。 */
    private fun isAdNetworkDomain(domain: String): Boolean {
        val labels = domain.lowercase().split('.')
        return labels.any { label ->
            AD_LABELS.any { kw ->
                // 严格匹配：标签等于关键词，或以「关键词 + 数字/连字符」开头。
                // 不能用 endsWith：threads / uploads / downloads 都以 ads 结尾，
                // 会被误判成广告域，导致合法资源的 A 例外被错误移除。
                label == kw ||
                    (label.startsWith(kw) && kw.length >= 3 &&
                        label.length > kw.length && (label[kw.length].isDigit() || label[kw.length] == '-'))
            }
        }
    }

    /** 广告网络域名词根（长度 ≥3，避免误伤 2 字母词）。 */
    private val AD_LABELS = listOf(
        "ads", "adnxs", "doubleclick", "2mdn", "googletagservices", "googleadservices",
        "taboola", "outbrain", "criteo", "pubmatic", "rubicon", "openx", "yieldmo",
        "adsafe", "casalemedia", "adswizz", "adthrive", "adtraction", "aniview",
        "blueconic", "moatads", "teads", "sovrn", "bidswitch", "adform", "adtech",
        "advertserve", "admeta", "smartadserver", "improvedigital", "adsyndication",
        "googleads", "ads-twitter", "adsapi", "adjust"
    )

    /** 测试钩子：直接验证 A/D 冲突解析结果。 */
    internal fun resolveAdExceptionsForTest(domains: Set<String>, allows: Set<String>): RuleState =
        RuleState(domains, resolveAdExceptions(domains, allows), emptyMap())

    /**
     * 规则库里 P googlevideo.com/videoplayback? 本意是拦贴片广告，
     * 但 YouTube 所有正片都是 videoplayback?...，生效即全站视频黑屏。丢弃。
     */
    private fun isVideoStreamPath(host: String, prefix: String): Boolean =
        host == "googlevideo.com" && prefix == "videoplayback?"

    fun reload(context: Context) {
        synchronized(this) { loaded = false }
        load(context)
    }

    /**
     * 测试注入用：走与真实 load() 完全相同的 parseLine，写入全局规则集。
     * 返回调用前的状态，测试结束后用 [restoreState] 恢复，避免污染其它用例。
     */
    internal fun swapRulesForTest(rules: List<String>): RuleState {
        val prev = RuleState(domainSet, allowSet, pathIndex)
        val d = HashSet<String>(); val a = HashSet<String>(); val p = HashMap<String, MutableList<String>>()
        rules.forEach { parseLine(it, d, a, p) }
        domainSet = d; allowSet = a; pathIndex = p
        return prev
    }

    internal fun restoreState(s: RuleState) {
        domainSet = s.domains.toHashSet(); allowSet = s.allows.toHashSet()
        pathIndex = HashMap<String, MutableList<String>>().also { p ->
            s.paths.forEach { (k, v) -> p[k] = v.toMutableList() }
        }
    }

    data class RuleState(
        val domains: Set<String>,
        val allows: Set<String>,
        val paths: Map<String, List<String>>
    )

    /**
     * 测试对照用：不经 parseLine 过滤，把原始 D/P 规则直接写进全局状态。
     * 用于证明「若没有修复，视频流/字体确实会被拦」，避免假绿灯测试。
     */
    internal fun overwriteRawRulesForTest(domains: Set<String>, paths: Map<String, List<String>>): RuleState {
        val prev = RuleState(domainSet, allowSet, pathIndex)
        domainSet = domains.toHashSet()
        pathIndex = HashMap<String, MutableList<String>>().also { p ->
            paths.forEach { (k, v) -> p[k] = v.toMutableList() }
        }
        return prev
    }

    /** 测试注入用：只解析成局部结果，用于断言规则被丢弃/保留。 */
    internal fun parseRulesForTest(rules: List<String>): RuleState {
        val d = HashSet<String>(); val a = HashSet<String>(); val p = HashMap<String, MutableList<String>>()
        rules.forEach { parseLine(it, d, a, p) }
        return RuleState(d, a, p)
    }

    /**
     * 视频流硬白名单：只放行明确的「流媒体 CDN 域名 + 流媒体端点」组合，
     * 用于兜底规则库里误杀正片的条目（如 P googlevideo.com/videoplayback?）。
     * 刻意保持极小：不放行通用路径（/video、/player），避免给广告开后门。
     */
    private fun isMediaStream(host: String, path: String): Boolean {
        val lowerPath = path.substringBefore('?').lowercase()
        return when {
            host == "googlevideo.com" || host.endsWith(".googlevideo.com") ->
                lowerPath == "/videoplayback"
            else -> false
        }
    }

    /** 返回命中的规则标识；null = 放行。siteHost = 当前站点主 host，用于防止启发式误伤站内资源。 */
    fun shouldBlock(url: String, siteHost: String = ""): String? {
        val lower = url.lowercase()
        val m = HOST_REGEX.find(lower) ?: return null
        // 剥掉端口（与 IPv6 方括号内可能的端口），否则 example.com:8080 绕过全部域名规则
        val host = m.groupValues[1].substringBefore(':')
        // P 规则只关心路径段，必须取捕获组而非整个匹配串
        val path = PATH_REGEX.find(lower)?.groupValues?.get(1)?.ifEmpty { "/" } ?: "/"

        // 媒体流硬白名单：视频/音频的流请求是站点核心内容，不能被任何规则误伤。
        // 规则库里 P googlevideo.com/videoplayback? 本意是拦贴片广告，但 YouTube 的
        // 所有正片流都是同一路径，一旦 P 规则生效就会全站视频黑屏。
        if (isMediaStream(host, path)) return null

        if (matchesAllow(host)) return null
        if (matchesDomain(host)) return host
        matchPath(host, path)?.let { return it }
        // 启发式只拦第三方资源；站内同域/子域的 /ads/ 等路径属于站点自身内容，放行
        val isFirstParty = siteHost.isNotEmpty() &&
            (host == siteHost || host.endsWith(".$siteHost") || siteHost.endsWith(".$host"))
        if (!isFirstParty) {
            val pathLower = path.lowercase()
            if (AD_PATH_MARKERS.any { pathLower.contains(it) }) return "heuristic:$host"
            // 域名特征兜底：按标签边界匹配（criteo 命中 criteo.net / static.criteo.net，
            // 但 media.net 不再误伤 media.netflix.com）
            if (AD_HOST_MARKERS.any { host == it || host.startsWith("$it.") || host.contains(".$it.") }) {
                return "adhost:$host"
            }
        }
        return null
    }

    private fun matchesAllow(host: String): Boolean {
        if (allowSet.isEmpty()) return false
        var h = host
        while (true) {
            if (allowSet.contains(h)) return true
            val i = h.indexOf('.'); if (i < 0) break; h = h.substring(i + 1)
        }
        return false
    }

    private fun matchesDomain(host: String): Boolean {
        if (domainSet.isEmpty()) return false
        var h = host
        while (true) {
            if (domainSet.contains(h)) return true
            val i = h.indexOf('.'); if (i < 0) break; h = h.substring(i + 1)
        }
        return false
    }

    private fun matchPath(host: String, path: String): String? {
        var h = host
        while (true) {
            pathIndex[h]?.firstOrNull { path.startsWith("/$it") }?.let { return "$h/$it" }
            val i = h.indexOf('.'); if (i < 0) break; h = h.substring(i + 1)
        }
        return null
    }

    /** 内置通用 cosmetic 选择器：订阅未导入时也能隐藏常见广告位与浮层。 */
    private val BUILTIN_COSMETIC = listOf(
        // 横幅 / 通栏
        ".ad-banner", ".adsbygoogle", "#adsbygoogle", ".ads-container", ".ad-container",
        ".ad-wrapper", ".ad-slot", ".ad-unit", ".ad-box", ".ad-block", ".ad-frame",
        "[id^=\"div-gpt-ad\"]", "[id^=\"google_ads\"]", "[id^=\"ad-slot\"]",
        "[class*=\"advert\"]", "[id*=\"advert\"]", "[data-ad-slot]", "[data-ad-unit]",
        // 悬浮 / 弹窗 / 遮罩
        ".popup-ad", ".ad-popup", ".popunder", ".interstitial-ad", ".overlay-ad",
        ".sticky-ad", ".floating-ad", ".anchor-ad", ".fixed-ad", ".bottom-ad",
        "[class*=\"popup-ad\"]", "[id*=\"popup-ad\"]", "[class*=\"interstitial\"]",
        // 推广 / 联盟位
        ".sponsored", ".promoted-content", ".affiliate-banner", ".native-ad",
        "[class*=\"sponsor\"]", "[id*=\"sponsor\"]", ".taboola", ".outbrain",
        ".mgid-widget", ".revcontent", ".zergnet",
        // 视频贴片广告容器
        ".video-ads", ".preroll", ".midroll", ".ima-ad-container", ".ytp-ad-module",
        ".ytp-ad-overlay-container", ".video-ad-container"
    )

    /**
     * 全局 cosmetic 选择器的安全过滤。
     *
     * 真机二分结论（v1.6.1 → 本版）：
     *  - UI 破坏的真凶是 ad_cleaner 旧版「连父元素一起隐藏」逻辑，已在 v1.6.1 修复；
     *  - cosmetic 里的 ID（#AD_160 / #AdBar / #adsense300x250…）本身不会破坏 UI，
     *    放宽到 2447 条后 HN 页面仍完整渲染，而这些 ID 是拦住站内广告位的关键。
     *
     * 放行策略：
     *  - ID 选择器：含明确广告语义子串即放行（这些 ID 名都是明确广告名）
     *  - class / 属性选择器：含按词边界匹配的广告语义词才放行
     *    （词边界必需：裸 `ad` 会命中 header / shadow 等正常 class）
     *  - 拒绝注入字符；用户订阅同样走这里
     */
    internal fun sanitizeCosmetic(raw: List<String>): List<String> = raw.filter { sel ->
        val s = sel.trim()
        if (s.isEmpty() || s.length > 200) return@filter false
        // 拒绝注入字符
        if (s.any { it in ";{}<>\"'" }) return@filter false
        when {
            s.startsWith("#") -> isSafeGlobalId(s.lowercase())
            s.startsWith(".") || s.startsWith("[") -> AD_SEMANTIC.containsMatchIn(s)
            else -> false
        }
    }.distinct().take(COSMETIC_LIMIT)

    /**
     * ID 放行判定：含明确广告语义子串就放行。
     *
     * 规则库里的 ID 都是从广告规则提取的（#AD_160 / #AdBar / #adsense300x250…），
     * 名字本身就带广告语义，正常网站几乎不会用这种名字做布局容器。
     * 上一版过度保守（只留 9 个白名单），导致大量广告位漏拦。
     *
     * 词边界只对 class 需要（避免 header 被裸 ad 命中），ID 不需要。
     * 真正的 UI 破坏元凶是 ad_cleaner 的「连父元素一起隐藏」逻辑，已单独修复。
     */
    private fun isSafeGlobalId(s: String): Boolean =
        s in SAFE_GLOBAL_EXACT_IDS ||
            SAFE_GLOBAL_ID_PREFIXES.any { s.startsWith(it) } ||
            AD_SEMANTIC_ID.containsMatchIn(s)

    /** ID 专用：宽松语义子串匹配（ID 名都是明确广告名，不像 class 有 header 这种误伤）。 */
    private val AD_SEMANTIC_ID = Regex(
        "(?i)(ads?|advert|sponsor|promot|banner|popup|popunder|overlay|interstitial|" +
            "prebid|taboola|outbrain|mgid|zergnet|revcontent|adsbygoogle|div-gpt)"
    )

    private val SAFE_GLOBAL_EXACT_IDS = setOf(
        "#adsbygoogle", "#ad-container", "#ad-banner", "#ad-wrapper",
        "#ad-overlay", "#adpopup", "#ad-popup"
    )

    /** 这些是 Google 广告容器的 ID 前缀，真实元素 ID 带数字后缀。 */
    private val SAFE_GLOBAL_ID_PREFIXES = listOf(
        "#div-gpt-ad", "#google_ads_iframe"
    )

    /**
     * class/属性选择器必须含明确广告语义词，且按词边界匹配。
     * 不能用裸 `ad` —— 会命中 header / shadow / content-adjacent 等正常 class。
     */
    private val AD_SEMANTIC = Regex(
        "(?i)(^|[^a-z])(ads?|advert|advertisement|sponsored?|promoted?|banner|popup|popunder|" +
            "overlay|interstitial|prebid|taboola|outbrain|mgid|zergnet|revcontent|adsbygoogle)" +
            "([^a-z]|$)"
    )

    /** 生成注入用的 cosmetic CSS（隐藏通用广告位）。
     *
     * 关键：分块输出。CSS 里只要有一个选择器非法，浏览器会丢弃**整条规则**；
     * 2500+ 选择器拼成一条时，订阅里一个坏选择器就会让全部广告位现形。
     * 按 [CHUNK] 个一组输出独立规则，坏块只影响自己。
     */
    /** 注入用的 cosmetic CSS，加载时预计算一次（订阅导入会经 reload 重算）。 */
    @Volatile private var cosmeticCssCache: String = ""

    fun cosmeticCss(): String = cosmeticCssCache.ifEmpty {
        // 单测未加载 assets 时的兜底：只有内置规则
        cosmeticCssFor(BUILTIN_COSMETIC)
    }

    /** 分块拼装本体：抽出来便于单测在无 assets 环境下验证分块行为。 */
    internal fun cosmeticCssFor(selectors: List<String>): String {
        if (selectors.isEmpty()) return ""
        return buildString {
            selectors.chunked(CHUNK).forEach { group ->
                append("html body ")
                group.forEachIndexed { i, sel ->
                    if (i > 0) append(",html body ")
                    append(sel)
                }
                append("{display:none!important;}\n")
            }
        }
    }

    fun ruleCount(): Int = domainSet.size + pathIndex.values.sumOf { it.size }

    /** cosmetic 选择器分块大小：坏选择器只废掉自己那一块。 */
    private const val CHUNK = 200

    /** cosmetic 总上限：与 CosmeticSubscription.MAX_SELECTORS 对齐，订阅导入多少就用多少。 */
    const val COSMETIC_LIMIT = 5000

    private val HOST_REGEX = Regex("^[a-z]+://([^/?#]+)")
    private val PATH_REGEX = Regex("^[a-z]+://[^/?#]+([/?#][^\\s]*)")
}
