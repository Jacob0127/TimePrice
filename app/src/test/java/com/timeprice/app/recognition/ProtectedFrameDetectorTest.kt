package com.timeprice.app.recognition

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedFrameDetectorTest {
    private fun frame(size: Int = 48 * 72, fill: Int = 0) = IntArray(size) { fill }

    @Test
    fun threeConsecutiveBlackSamplesAreRequiredBeforeStopping() {
        val detector = ProtectedFrameDetector()
        val black = frame()
        val first = detector.observe(black)
        val second = detector.observe(black)
        val third = detector.observe(black)
        assertTrue(first.suspicious)
        assertFalse(first.shouldStop)
        assertFalse(second.shouldStop)
        assertTrue(third.shouldStop)
        assertTrue(third.information.meanLuma < 0.01)
        detector.reset()
        assertFalse(detector.observe(black).shouldStop)
    }

    @Test
    fun protectedFrameWithTinyStatusBarIconsStillCountsAsNearBlack() {
        val detector = ProtectedFrameDetector()
        val samples = frame().also { data ->
            // Sparse white status icons along one edge; most of the frame is black.
            for (i in 0 until 20) data[i] = 255
        }
        val info = ProtectedFrameDetector.analyze(samples)
        assertTrue(info.meanLuma < 2.0)
        assertTrue(info.brightFraction < 0.01)
        repeat(2) { assertFalse(detector.observe(samples).shouldStop) }
        assertTrue(detector.observe(samples).shouldStop)
    }

    @Test
    fun normalDarkShoppingUiAndDarkGrayPagesAreInformative() {
        val detector = ProtectedFrameDetector()
        // A dark #080808-like background is already above the near-black mean threshold.
        val darkGray = frame(fill = 8)
        repeat(5) {
            val result = detector.observe(darkGray)
            assertFalse(result.suspicious)
            assertFalse(result.shouldStop)
        }
        // Pure-black OLED background with 10% bright text-like cells is informative.
        val darkUi = frame(fill = 2).also { data ->
            for (i in data.indices step 10) data[i] = 220
        }
        val info = ProtectedFrameDetector.analyze(darkUi)
        assertTrue(info.meanLuma > 20.0)
        assertTrue(info.brightFraction > 0.05)
        repeat(5) { assertFalse(detector.observe(darkUi).shouldStop) }
    }

    @Test
    fun normalLightBlankPageIsNeverTreatedAsProtected() {
        val detector = ProtectedFrameDetector()
        val white = frame(fill = 248)
        repeat(6) {
            val result = detector.observe(white)
            assertFalse(result.suspicious)
            assertFalse(result.shouldStop)
        }
        assertTrue(detector.observe(frame(fill = 248)).information.brightFraction > 0.99)
    }

    @Test
    fun informativeFrameResetsSuspiciousStreak() {
        val detector = ProtectedFrameDetector()
        val black = frame()
        val informative = frame(fill = 12)
        detector.observe(black)
        detector.observe(black)
        assertFalse(detector.observe(informative).suspicious)
        assertFalse(detector.observe(black).shouldStop)
        assertFalse(detector.observe(black).shouldStop)
        assertTrue(detector.observe(black).shouldStop)
    }
}
