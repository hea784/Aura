package com.heasafe.aura.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 订阅解析与合并的纯逻辑（不依赖网络与 Android Context）。 */
class CosmeticSubscriptionTest {

    @Test
    fun parsesPlainSelectorList() {
        val text = """
            # 注释行
            ! 也是注释
            .ad-banner
              .adsbygoogle  
            [data-ad-slot]
            #id-selector

        """.trimIndent()
        assertEquals(
            listOf(".ad-banner", ".adsbygoogle", "[data-ad-slot]", "#id-selector"),
            CosmeticSubscription.parseSelectors(text)
        )
    }

    @Test
    fun rejectsInjectionCharacters() {
        assertFalse(CosmeticSubscription.isSafeSelector("div{display:none}"))
        assertFalse(CosmeticSubscription.isSafeSelector("a;b"))
        assertFalse(CosmeticSubscription.isSafeSelector("img onerror=x"))
        assertFalse(CosmeticSubscription.isSafeSelector("<script>"))
        assertFalse(CosmeticSubscription.isSafeSelector("\""))
        assertFalse(CosmeticSubscription.isSafeSelector(".x".repeat(101)))
        assertTrue(CosmeticSubscription.isSafeSelector(".ad-slot"))
        assertTrue(CosmeticSubscription.isSafeSelector("#div-gpt-ad-123"))
        assertTrue(CosmeticSubscription.isSafeSelector("div[class*=ad]"))
        assertTrue(CosmeticSubscription.isSafeSelector(".广告位"))
    }

    @Test
    fun dropsUnsafeLinesButKeepsValidOnes() {
        val text = ".ok-one\n.bad{js}\n.ok-two\n<script>"
        assertEquals(listOf(".ok-one", ".ok-two"), CosmeticSubscription.parseSelectors(text))
    }

    @Test
    fun mergeKeepsExistingFirstAndDedupes() {
        val merged = CosmeticSubscription.mergeSelectors(
            listOf(".a", ".b", ""),
            listOf(".b", ".c")
        )
        assertEquals(listOf(".a", ".b", ".c"), merged)
    }

    @Test
    fun mergeCapsAtLimit() {
        val existing = (1..CosmeticSubscription.MAX_SELECTORS).map { ".e$it" }
        val merged = CosmeticSubscription.mergeSelectors(existing, listOf(".new"))
        assertEquals(CosmeticSubscription.MAX_SELECTORS, merged.size)
        assertFalse(merged.contains(".new"))
    }

    @Test
    fun parseCapsAtLimit() {
        val text = (1..(CosmeticSubscription.MAX_SELECTORS + 100)).joinToString("\n") { ".s$it" }
        assertEquals(CosmeticSubscription.MAX_SELECTORS, CosmeticSubscription.parseSelectors(text).size)
    }
}
