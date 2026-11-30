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
                cosmetic = cosStream.bufferedReader().useLines { s -> s.filter { it.isNotBlank() }.take(COSMETIC_LIMIT).toList() }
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
            'D' -> if (line.length > 2) d.add(line.substring(2).trim().lowercase())
            'A' -> if (line.length > 2) a.add(line.substring(2).trim().lowercase())
            'P' -> run {
                val body = line.substring(2).trim().lowercase()
                val idx = body.indexOf('/')
                if (idx > 0) {
                    val host = body.substring(0, idx)
                    val prefix = body.substring(idx + 1)
                    if (host.contains('.') && prefix.isNotEmpty()) {
                        p.getOrPut(host) { mutableListOf() }.add(prefix)
                    }
                }
            }
            else -> if (line.contains('.')) d.add(line.lowercase()) // 兼容旧格式
        }
    }

    fun reload(context: Context) {
        synchronized(this) { loaded = false }
        load(context)
    }

    /** 返回命中的规则标识；null = 放行。siteHost = 当前站点主 host，用于防止启发式误伤站内资源。 */
    fun shouldBlock(url: String, siteHost: String = ""): String? {
        val lower = url.lowercase()
        val m = HOST_REGEX.find(lower) ?: return null
        // 剥掉端口（与 IPv6 方括号内可能的端口），否则 example.com:8080 绕过全部域名规则
        val host = m.groupValues[1].substringBefore(':')
        // P 规则只关心路径段，必须取捕获组而非整个匹配串
        val path = PATH_REGEX.find(lower)?.groupValues?.get(1)?.ifEmpty { "/" } ?: "/"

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
