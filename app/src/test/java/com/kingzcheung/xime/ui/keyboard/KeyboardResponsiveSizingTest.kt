package com.kingzcheung.xime.ui.keyboard

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardResponsiveSizingTest {
    private val tolerance = 0.0001f

    @Test
    fun phoneSizedKeyKeepsOriginalSizing() {
        assertEquals(1f, adaptiveKeyContentScale(keyHeightDp = 56f), tolerance)
        assertEquals(1f, adaptiveHintScale(contentScale = 1f), tolerance)
        assertEquals(14f, adaptiveHintOffsetDp(contentScale = 1f), tolerance)
    }

    @Test
    fun largerKeyScalesLabelsAndHintsWithinLimits() {
        assertEquals(1.25f, adaptiveKeyContentScale(keyHeightDp = 70f), tolerance)
        assertEquals(1.7f, adaptiveHintScale(contentScale = 1.5f), tolerance)
        assertEquals(1.5f, adaptiveBubbleScale(contentScale = 1.5f), tolerance)
        assertEquals(24f, adaptiveHintOffsetDp(contentScale = 1.5f), tolerance)
    }

    @Test
    fun smallerKeysAreNotShrunkAndLargeKeysAreClamped() {
        assertEquals(1f, adaptiveKeyContentScale(keyHeightDp = 20f), tolerance)
        assertEquals(1.5f, adaptiveKeyContentScale(keyHeightDp = 120f), tolerance)
    }

    @Test
    fun swipeHintFontScaleGrowsButNeverExceedsMainFont() {
        // 竖屏手机：基础 11sp × 1.6 = 17.6sp，未超过主字符 18sp
        assertEquals(17.6f, effectiveSwipeHintFontSize(11f, 1f, 1f, 1.6f, 18f), tolerance)
        // 横屏紧凑键：主字符 12sp，放大后封顶 12sp
        assertEquals(12f, effectiveSwipeHintFontSize(11f, 1f, 1f, 1.6f, 12f), tolerance)
        // 平板大键：基础 25.245sp，放大后封顶主字符 27sp
        assertEquals(27f, effectiveSwipeHintFontSize(11f, 1.7f, 1.35f, 1.6f, 27f), tolerance)
        // 未配置倍率时保持原自适应行为
        assertEquals(11f, effectiveSwipeHintFontSize(11f, 1f, 1f, 1f, 18f), tolerance)
    }

    @Test
    fun opticalCenterShiftAlignsInkBoundsCenterToLayoutCenter() {
        // 行框 100×100，墨迹框中心 (20, 35)，应右移 30、下移 15
        val shift = opticalCenterShift(100f, 100f, Rect(10f, 20f, 30f, 50f))
        assertEquals(30f, shift.x, tolerance)
        assertEquals(15f, shift.y, tolerance)
    }

    @Test
    fun opticalCenterShiftIgnoresEmptyOrInvalidBounds() {
        assertEquals(Offset.Zero, opticalCenterShift(100f, 100f, Rect.Zero))
        assertEquals(Offset.Zero, opticalCenterShift(0f, 100f, Rect(10f, 20f, 30f, 50f)))
        assertEquals(Offset.Zero, opticalCenterShift(100f, 100f, Rect(10f, 20f, 10f, 50f)))
    }
}
