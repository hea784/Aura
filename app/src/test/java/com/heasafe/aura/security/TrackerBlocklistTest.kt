package com.heasafe.aura.security

import org.junit.Assert.assertEquals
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
