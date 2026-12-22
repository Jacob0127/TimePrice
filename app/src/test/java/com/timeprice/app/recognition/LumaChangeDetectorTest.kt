package com.timeprice.app.recognition

import org.junit.Assert.assertEquals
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
}
