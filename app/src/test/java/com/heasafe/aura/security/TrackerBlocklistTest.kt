package com.heasafe.aura.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 广告/跟踪拦截的启发式部分（不依赖 assets 加载，规则集为空时也能判定）。 */
class TrackerBlocklistTest {

    @Test
    fun blocksThirdPartyAdPath() {
        val hit = TrackerBlocklist.shouldBlock(
            "https://cdn.example-cdn.net/ads/banner.js",
            siteHost = "news.example.com"
        )
        assertNotNull(hit)
    }

    @Test
    fun blocksAdNetworkHost() {
        val hit = TrackerBlocklist.shouldBlock(
            "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
            siteHost = "news.example.com"
        )
        assertNotNull(hit)
    }

    @Test
    fun blocksProgrammaticAdHost() {
        assertNotNull(
            TrackerBlocklist.shouldBlock(
                "https://ib.adnxs.com/ttj?id=1", siteHost = "news.example.com"
            )
        )
        assertNotNull(
            TrackerBlocklist.shouldBlock(
                "https://static.criteo.net/js/ld/publishertag.js", siteHost = "news.example.com"
            )
        )
    }

    @Test
    fun allowsFirstPartyAdLookingPath() {
        // 站内自身的 /ads/ 路径属于站点内容，不应被启发式误伤
        assertNull(
            TrackerBlocklist.shouldBlock(
                "https://news.example.com/ads/about-us",
                siteHost = "news.example.com"
            )
        )
        assertNull(
            TrackerBlocklist.shouldBlock(
                "https://cdn.news.example.com/assets/app.js",
                siteHost = "news.example.com"
            )
        )
    }

    @Test
    fun videoKillingRulesAreDroppedAtParseTime() {
        // 根因：规则库里 P googlevideo.com/videoplayback? 和 D googleapis.com
        // 会杀掉全部 YouTube 正片流 / 字体 / API。必须在解析阶段就丢弃。
        val parsed = TrackerBlocklist.parseRulesForTest(
            listOf(
                "P googlevideo.com/videoplayback?",
                "P youtube.com/youtubei/v1/player/ad_break", // 真正的贴片广告路径，保留
                "D googleapis.com",
                "D pagead2.googlesyndication.com",           // 真正的广告域，保留
                "A imasdk.googleapis.com"
            )
        )
        assertFalse("视频流规则必须丢弃", parsed.paths["googlevideo.com"]?.contains("videoplayback?") == true)
        assertTrue("贴片广告规则必须保留", parsed.paths["youtube.com"]?.contains("youtubei/v1/player/ad_break") == true)
        assertFalse("googleapis 整域规则必须丢弃", parsed.domains.contains("googleapis.com"))
        assertTrue("精确广告域必须保留", parsed.domains.contains("pagead2.googlesyndication.com"))
        assertTrue("例外规则保留", parsed.allows.contains("imasdk.googleapis.com"))
    }

    @Test
    fun videoStreamRequestsBypassBlocking() {
        // 真回归：把致命规则灌进全局状态，验证运行时白名单 + 解析期过滤双层修复。
        val videoUrl = "https://rr3---sn-abc.googlevideo.com/videoplayback?expire=123&id=o-xxx"
        val fontUrl = "https://fonts.googleapis.com/css2?family=Roboto"

        // 灌入「未过滤的原始规则」：P videoplayback? 和 D googleapis.com 都在全局生效。
        // 此时字体必然被 D 规则拦；视频流靠 isMediaStream 白名单放行。
        val prev = TrackerBlocklist.overwriteRawRulesForTest(
            domains = setOf("googleapis.com"),
            paths = mapOf("googlevideo.com" to listOf("videoplayback?"))
        )
        try {
            assertNotNull("原始 D googleapis.com 规则下字体应被拦（证明测试有效）",
                TrackerBlocklist.shouldBlock(fontUrl, siteHost = "www.youtube.com"))
            assertNull("$videoUrl 视频流靠白名单必须放行",
                TrackerBlocklist.shouldBlock(videoUrl, siteHost = "www.youtube.com"))
        } finally {
            TrackerBlocklist.restoreState(prev)
        }

        // 走真实 parseLine：致命规则被过滤后，字体与视频流都放行，广告域仍拦。
        val prev2 = TrackerBlocklist.swapRulesForTest(
            listOf("P googlevideo.com/videoplayback?", "D googleapis.com", "D pagead2.googlesyndication.com")
        )
        try {
            assertNull("$fontUrl 解析期过滤后字体不应被误杀",
                TrackerBlocklist.shouldBlock(fontUrl, siteHost = "www.youtube.com"))
            assertNull("$videoUrl 视频流不应被拦截",
                TrackerBlocklist.shouldBlock(videoUrl, siteHost = "www.youtube.com"))
            assertNotNull("真正的广告域仍应被拦",
                TrackerBlocklist.shouldBlock("https://pagead2.googlesyndication.com/pagead/x.js", siteHost = "www.youtube.com"))
        } finally {
            TrackerBlocklist.restoreState(prev2)
        }
    }

    @Test
    fun mediaSegmentPathsAreNotAdMarkers() {
        // 分片媒体的 .ts/.m4s 路径属于视频内容，启发式不能当成广告路径
        assertNull(
            TrackerBlocklist.shouldBlock(
                "https://cdn.example-video.com/2024/12/seg-123.ts",
                siteHost = "example-video.com"
            )
        )
    }

    @Test
    fun allowsOrdinaryResources() {
        assertNull(
            TrackerBlocklist.shouldBlock(
                "https://cdn.example.org/static/main.css", siteHost = "example.org"
            )
        )
        assertNull(
            TrackerBlocklist.shouldBlock(
                "https://fonts.example.org/fonts/inter.woff2", siteHost = "example.org"
            )
        )
    }

    @Test
    fun doubleClickCdnAndTagServicesAreBlocked() {
        // 漏网场景：s0.2mdn.net（DoubleClick 素材 CDN）只有 A 例外没有 D 规则，
        // googletagservices.com 无任何规则。例外失效 + 启发式词表补齐后应拦住。
        assertNotNull(
            TrackerBlocklist.shouldBlock("https://s0.2mdn.net/879366/logo.gif", siteHost = "example.com")
        )
        assertNotNull(
            TrackerBlocklist.shouldBlock("https://www.googletagservices.com/tag/js/gpt.js", siteHost = "example.com")
        )
        // media.net 词条已清理，不应再误伤同形正常域
        assertNull(
            TrackerBlocklist.shouldBlock("https://static.media.netflix.com/x.js", siteHost = "netflix.com")
        )
    }

    @Test
    fun adExceptionsWithoutExactDomainRuleAreAlsoRemoved() {
        // s0.2mdn.net / pubads.g.doubleclick.net 只有 A 例外、精确 D 在父域，
        // matchesAllow 先于 matchesDomain 命中 → 例外必须无条件移除（不能要求 allow in domains）。
        val state = TrackerBlocklist.resolveAdExceptionsForTest(
            domains = setOf("2mdn.net", "doubleclick.net"),
            allows = setOf("s0.2mdn.net", "pubads.g.doubleclick.net", "imasdk.googleapis.com")
        )
        assertFalse("s0.2mdn.net 例外必须移除", state.allows.contains("s0.2mdn.net"))
        assertFalse("pubads.g.doubleclick.net 例外必须移除", state.allows.contains("pubads.g.doubleclick.net"))
        assertTrue("IMA SDK 例外保留", state.allows.contains("imasdk.googleapis.com"))
    }

    @Test
    fun adDomainDetectionDoesNotMatchWordSuffixes() {
        // threads / uploads / downloads 都以 ads 结尾，但不是广告域。
        // endsWith 匹配会把它们的合法 A 例外错误移除 → 资源被拦、页面缺块。
        val state = TrackerBlocklist.resolveAdExceptionsForTest(
            domains = setOf("threads.net", "uploads.example.com", "downloads.google.com", "adnxs.com"),
            allows = setOf("threads.net", "uploads.example.com", "downloads.google.com", "adnxs.com")
        )
        assertTrue("threads.net 例外必须保留", state.allows.contains("threads.net"))
        assertTrue("uploads 例外必须保留", state.allows.contains("uploads.example.com"))
        assertTrue("downloads 例外必须保留", state.allows.contains("downloads.google.com"))
        assertFalse("真正的广告域例外必须失效", state.allows.contains("adnxs.com"))
    }

    @Test
    fun adDomainExceptionsLoseToDomainRules() {
        // 规则库里有 75 个域同时被 A 和 D 覆盖，其中 32 个是明确广告网络
        // （adnxs.com / doubleclick.net / ads.twitter.com / moatads.com…）。
        // A 优先级高于 D → 这些广告域全部被放行。
        // 修复：解析后做一次后处理——域名含广告语义的 A 例外自动失效。
        // 公共服务域（cloudfront / amazonaws / bing）的例外必须保留，不能一刀切。
        val state = TrackerBlocklist.resolveAdExceptionsForTest(
            domains = setOf("adnxs.com", "doubleclick.net", "cloudfront.net", "amazonaws.com"),
            allows = setOf("adnxs.com", "doubleclick.net", "cloudfront.net", "amazonaws.com", "imasdk.googleapis.com")
        )
        assertFalse("adnxs 例外必须失效", state.allows.contains("adnxs.com"))
        assertFalse("doubleclick 例外必须失效", state.allows.contains("doubleclick.net"))
        assertTrue("公共服务 CDN 例外保留", state.allows.contains("cloudfront.net"))
        assertTrue("公共服务 CDN 例外保留", state.allows.contains("amazonaws.com"))
        assertTrue("IMA SDK 例外保留", state.allows.contains("imasdk.googleapis.com"))
    }

    @Test
    fun adNetworkExceptionsMustNotDisableBlocking() {
        // 根因：规则库末尾的 A 例外（pagead2 / googleads.g.doubleclick / tpc /
        // safeframe.googlesyndication）把 Google 系四大广告域全部放行，
        // 优先级高于 D 规则 → 广告脚本、广告 iframe 全部加载 → 拦不住广告。
        // 修复：解析阶段丢弃这些纯广告投放域的例外；但保留 imasdk.googleapis.com
        // （视频播放器依赖，拦掉会让视频重新播不了）。
        val parsed = TrackerBlocklist.parseRulesForTest(
            listOf(
                "A pagead2.googlesyndication.com",
                "A googleads.g.doubleclick.net",
                "A tpc.googlesyndication.com",
                "A safeframe.googlesyndication.com",
                "A imasdk.googleapis.com",
                "A google.com",
                "D pagead2.googlesyndication.com"
            )
        )
        assertFalse("AdSense 脚本域例外必须丢弃", parsed.allows.contains("pagead2.googlesyndication.com"))
        assertFalse("DoubleClick 例外必须丢弃", parsed.allows.contains("googleads.g.doubleclick.net"))
        assertFalse("广告 iframe 例外必须丢弃", parsed.allows.contains("tpc.googlesyndication.com"))
        assertFalse("safeframe 例外必须丢弃", parsed.allows.contains("safeframe.googlesyndication.com"))
        assertTrue("IMA SDK 例外保留（避免视频播不了）", parsed.allows.contains("imasdk.googleapis.com"))
        assertTrue("普通站点例外保留", parsed.allows.contains("google.com"))
        assertTrue("广告域 D 规则保留", parsed.domains.contains("pagead2.googlesyndication.com"))
    }

    @Test
    fun cosmeticSelectorsKeepAdSemanticIds() {
        // 真机二分结论：UI 破坏的真凶是 ad_cleaner 的「连父元素一起隐藏」逻辑，
        // 不是 cosmetic 通用 ID。放宽后 HN 页面 15 条完整渲染，证明这些 ID 安全。
        // 因此 cosmetic 必须保留含广告语义的 ID（否则广告位漏拦），
        // 只剔除真正无广告语义的通用选择器。
        val raw = listOf(
            "#AD_160", "#AC_ad", "#foot-ad2-wrap", "#adsbygoogle",
            "#div-gpt-ad-1234567890-0", "#google_ads_iframe_1234_0",
            ".ad-banner", ".header", ".content", "[data-ad-slot]", "img[src*=ads]"
        )
        val safe = TrackerBlocklist.sanitizeCosmetic(raw)
        assertTrue("广告语义 ID #AD_160 应保留（拦广告位）", safe.contains("#AD_160"))
        assertTrue("广告语义 ID #AC_ad 应保留", safe.contains("#AC_ad"))
        assertTrue("高置信度 ID #adsbygoogle 保留", safe.contains("#adsbygoogle"))
        assertTrue("Google 广告前缀 ID 保留（带数字后缀）", safe.contains("#div-gpt-ad-1234567890-0"))
        assertTrue("Google 广告前缀 ID 保留（带数字后缀）", safe.contains("#google_ads_iframe_1234_0"))
        assertTrue("广告 class 保留", safe.contains(".ad-banner"))
        assertTrue("无广告语义的 .header 剔除", !safe.contains(".header"))
        assertTrue("属性选择器保留", safe.contains("[data-ad-slot]"))
    }

    @Test
    fun realCosmeticAssetKeepsAdSelectors() {
        // 真实 assets：绝大多数 ID 都含广告语义，应保留以拦住广告位；
        // 只剔除不含广告语义的少量选择器。
        val asset = java.io.File("src/main/assets/cosmetic.txt")
        assertTrue("assets/cosmetic.txt 应存在", asset.exists())
        val raw = asset.readLines().filter { it.isNotBlank() }
        assertTrue("规则库应有足够样本", raw.size > 100)
        val safe = TrackerBlocklist.sanitizeCosmetic(raw)
        assertTrue("广告语义 ID #AD_160 应保留", safe.contains("#AD_160"))
        assertTrue("保留绝大多数广告选择器以拦广告", safe.size > raw.size * 0.8)
    }

    @Test
    fun cosmeticCssHasBuiltinSelectors() {
        val css = TrackerBlocklist.cosmeticCss()
        assertTrue(css.startsWith("html body "))
        assertTrue(css.contains(".adsbygoogle"))
        assertTrue(css.contains("display:none!important"))
    }

    @Test
    fun cosmeticCssIsWellFormed() {
        val css = TrackerBlocklist.cosmeticCss()
        // 分块输出：每条规则的选择器组 + 声明必须成对
        assertTrue(css.count { it == '{' } == css.count { it == '}' })
        assertTrue(css.contains("{display:none!important;}"))
        // 至少一条规则，且没有空规则
        assertTrue(css.lines().count { it.endsWith("{display:none!important;}") } >= 1)
        assertTrue(!css.contains(",,"))
    }

    @Test
    fun cosmeticCssIsChunked() {
        // 分块的意义：单个非法选择器不能连坐整批广告位。
        // 单测环境不加载 assets，用注入的 450 条模拟真实订阅规模。
        val selectors = (1..450).map { ".ad-fixture-$it" }
        val css = TrackerBlocklist.cosmeticCssFor(selectors)
        val rules = css.lines().count { it.endsWith("{display:none!important;}") }
        assertEquals("450 条选择器应按 200 一组拆成 3 块，实际 $rules 块", 3, rules)
        // 每块都必须自成合法规则
        assertTrue(css.count { it == '{' } == rules)
        assertTrue(css.count { it == '}' } == rules)
        assertTrue(css.contains(".ad-fixture-1,"))
        assertTrue(css.contains(".ad-fixture-450"))
    }
}
