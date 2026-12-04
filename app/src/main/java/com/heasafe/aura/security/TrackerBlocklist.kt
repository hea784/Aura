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
        "adnxs", "adsrvr", "criteo", "taboola", "outbrain", "revcontent",
        "mgid", "propellerads", "popads", "adsterra", "media.net", "smartadserver",
        "rubiconproject", "pubmatic", "openx", "yieldmo", "sharethrough",
        "amazon-adsystem", "moatads", "adcolony", "unityads", "applovin",
        "inmobi", "vungle", "chartboost", "ironsrc", "supersonicads"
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
                domainSet = d; allowSet = a; pathIndex = p

                val cosFile = java.io.File(context.filesDir, "cosmetic.txt")
                val cosStream = if (cosFile.exists()) cosFile.inputStream() else context.assets.open("cosmetic.txt")
                val raw = cosStream.bufferedReader().useLines { s -> s.filter { it.isNotBlank() }.take(COSMETIC_LIMIT).toList() }
                // 关键：从规则库提取的通用 ID（#AD_160 / #AC_ad…）丢失了站点限定，
                // 全局 display:none 会误伤任何网站里同名的正常布局容器 → 网站 UI 被破坏。
                // 只放行明确的广告选择器；通用 ID 不进入全局注入。
                cosmetic = sanitizeCosmetic(raw)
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
            'A' -> if (line.length > 2) a.add(line.substring(2).trim().lowercase())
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
     * 根因：assets/cosmetic.txt 里的 2500 条选择器是从 EasyList 提取的**通用 ID**
     * （#AC_ad / #AD_160 / #foot-ad2-wrap…），原规则带站点限定（example.com##...），
     * 提取时域名丢失。把它们无差别 display:none 到每个网站，会误伤任何站点里
     * 恰好同名的正常布局容器 —— 这是「有些网站 UI 没恢复」的系统性根因。
     *
     * 放行策略（保守）：
     *  - class 选择器（.ad-banner 等）：带语义词，误伤概率低 → 放行
     *  - 属性选择器（[data-ad-slot] 等）：语义明确 → 放行
     *  - ID 选择器：只有在高置信度白名单里才放行（#adsbygoogle 等）
     *  - 用户订阅里的选择器同样走这里，保证不会因订阅误伤网站 UI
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
     * ID 放行判定。
     * 精确 ID（#adsbygoogle）用全等；Google 广告容器 ID 带数字后缀
     * （div-gpt-ad-1234-0 / google_ads_iframe_1234_0）必须用前缀匹配，否则白名单形同虚设，
     * 订阅里的真实广告 ID 也全部被剔除。
     */
    private fun isSafeGlobalId(s: String): Boolean =
        s in SAFE_GLOBAL_EXACT_IDS || SAFE_GLOBAL_ID_PREFIXES.any { s.startsWith(it) }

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
    fun cosmeticCss(): String = cosmeticCssFor(BUILTIN_COSMETIC + cosmetic.filter { it.isNotBlank() })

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
