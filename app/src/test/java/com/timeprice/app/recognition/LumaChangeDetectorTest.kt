package com.timeprice.app.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LumaChangeDetectorTest {
    @Test
    fun firstFrameIsNewThenIdenticalFramesAreSkipped() {
        val detector = LumaChangeDetector(4, 4)
        val frame = IntArray(16) { 100 }
        assertEquals(ScreenChange.FIRST, detector.observe(frame))
        assertEquals(ScreenChange.SAME, detector.observe(frame))
    }

    @Test
    fun localisedSignificantContrastChangeTriggersRescan() {
        val detector = LumaChangeDetector(4, 4)
        val frame = IntArray(16) { 100 }
        detector.observe(frame)
        val changed = frame.copyOf().also { it[5] = 230 }
        assertEquals(ScreenChange.CHANGED, detector.observe(changed))
    }

    @Test
    fun subthresholdNoiseIsIgnoredAndResetMakesNextFrameNew() {
        val detector = LumaChangeDetector(4, 4)
        val frame = IntArray(16) { 100 }
        detector.observe(frame)
        assertEquals(ScreenChange.SAME, detector.observe(IntArray(16) { 103 }))
        detector.reset()
        assertEquals(ScreenChange.FIRST, detector.observe(frame))
    }

    @Test
    fun singleLocalizedDigitLikeChangeIsNotAMajorPageChange() {
        val detector = LumaChangeDetector()
        val base = IntArray(48 * 72) { 100 }
        assertEquals(ScreenChange.FIRST, detector.observeDetailed(base).change)
        val minor = base.copyOf().also { it[200] = 230 }
        val details = detector.observeDetailed(minor)
        assertEquals(ScreenChange.CHANGED, details.change)
        assertFalse("one changed cell must not look like a new page", details.majorPageChange)
    }

    @Test
    fun largeLayoutTransitionIsClassifiedAsMajorPageChange() {
        val detector = LumaChangeDetector()
        val base = IntArray(48 * 72) { 40 }
        detector.observeDetailed(base)
        val differentPage = IntArray(48 * 72) { index -> if (index % 2 == 0) 210 else 70 }
        val details = detector.observeDetailed(differentPage)
        assertEquals(ScreenChange.CHANGED, details.change)
        assertTrue(details.majorPageChange)
        assertTrue(details.changedFraction > ScreenChangeDetails.MAJOR_CHANGED_FRACTION)
    }
}
