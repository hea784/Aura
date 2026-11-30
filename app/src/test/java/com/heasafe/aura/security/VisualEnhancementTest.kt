package com.heasafe.aura.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualEnhancementTest {

    @Test
    fun offHasNeutralFilter() {
        // OFF 必须是中性参数：即便被误注入也只是恒等滤镜，不会改变画面
        assertEquals(false, VisualEnhancement.OFF.enabled)
        assertEquals("contrast(1.0) saturate(1.0) brightness(1.0)", VisualEnhancement.OFF.toCssFilter())
    }

    @Test
    fun balancedEnhancesContrastAndSaturation() {
        val css = VisualEnhancement.BALANCED.toCssFilter()
        assertTrue(css.contains("contrast(1.06)"))
        assertTrue(css.contains("saturate(1.12)"))
    }

    @Test
    fun vividIsStrongerThanBalanced() {
        assertTrue(VisualEnhancement.VIVID.contrast > VisualEnhancement.BALANCED.contrast)
        assertTrue(VisualEnhancement.VIVID.saturate > VisualEnhancement.BALANCED.saturate)
        assertTrue(VisualEnhancement.VIVID.sharpness > VisualEnhancement.BALANCED.sharpness)
    }
}
