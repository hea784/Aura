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
    fun cosmeticSelectorsMustNotBeSiteAgnosticIds() {
        // 根因：cosmetic.txt 的 2500 条是从 EasyList 提取的通用 ID（#AD_160、#AC_ad…），
        // 丢失了原规则的站点限定。全局 display:none 会误伤任何网站中同名的正常布局容器，
        // 是「有些网站 UI 界面被破坏」的系统性根因。
        val raw = listOf(
            "#AD_160", "#AC_ad", "#foot-ad2-wrap", "#adsbygoogle",
            "#div-gpt-ad-1234567890-0", "#google_ads_iframe_1234_0",
            ".ad-banner", ".header", ".content", "[data-ad-slot]", "img[src*=ads]"
        )
        val safe = TrackerBlocklist.sanitizeCosmetic(raw)
        assertTrue("通用 ID #AD_160 必须被剔除", !safe.contains("#AD_160"))
        assertTrue("通用 ID #AC_ad 必须被剔除", !safe.contains("#AC_ad"))
        assertTrue("高置信度 ID #adsbygoogle 保留", safe.contains("#adsbygoogle"))
        assertTrue("Google 广告前缀 ID 保留（带数字后缀）", safe.contains("#div-gpt-ad-1234567890-0"))
        assertTrue("Google 广告前缀 ID 保留（带数字后缀）", safe.contains("#google_ads_iframe_1234_0"))
        assertTrue("广告 class 保留", safe.contains(".ad-banner"))
        assertTrue("无广告语义的 .header 剔除", !safe.contains(".header"))
        assertTrue("属性选择器保留", safe.contains("[data-ad-slot]"))
    }

    @Test
    fun realCosmeticAssetIsSanitized() {
        // 用真实 assets 验证：2500 条通用 ID 不得整批进入全局注入集合。
        val asset = java.io.File("src/main/assets/cosmetic.txt")
        assertTrue("assets/cosmetic.txt 应存在", asset.exists())
        val raw = asset.readLines().filter { it.isNotBlank() }
        assertTrue("规则库应有足够样本", raw.size > 100)
        val safe = TrackerBlocklist.sanitizeCosmetic(raw)
        assertTrue("通用 ID 必须被剔除", !safe.contains("#AD_160"))
        assertTrue("通用 ID 必须被剔除", !safe.contains("#AC_ad"))
        assertTrue("全局注入的选择器必须收敛（原 ${raw.size} 条 → ${safe.size} 条）", safe.size < 60)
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
