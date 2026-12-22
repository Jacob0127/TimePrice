package com.timeprice.app.recognition

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockStateTrackerTest {
    @Test
    fun screenOffAndIntermediateScreenOnKeepRecognitionBlockedUntilUserPresent() {
        val tracker = LockStateTracker(DeviceLockState(interactive = true, locked = false))
        assertFalse(tracker.isBlocked())
        tracker.onScreenOff()
        assertTrue(tracker.isBlocked())
        tracker.onScreenOn()
        assertTrue("keyguard may still require PIN", tracker.isBlocked())
        tracker.onUserPresent()
        assertFalse(tracker.isBlocked())
    }

    @Test
    fun nonInteractiveOrLockedSystemProbeBlocksEvenWithoutBroadcast() {
        val tracker = LockStateTracker()
        tracker.updateFromSystem(DeviceLockState(interactive = false, locked = false))
        assertTrue(tracker.isBlocked())
        tracker.updateFromSystem(DeviceLockState(interactive = true, locked = true))
        assertTrue(tracker.isBlocked())
        tracker.updateFromSystem(DeviceLockState(interactive = true, locked = false))
        assertFalse(tracker.isBlocked())
    }
}
