package com.timeprice.app.recognition

data class DeviceLockState(val interactive: Boolean, val locked: Boolean) {
    val blocksRecognition: Boolean get() = !interactive || locked
}

/**
 * Pure state reducer for screen/keyguard signals. The service combines these
 * broadcasts with defensive PowerManager/KeyguardManager probes at frame time.
 */
class LockStateTracker(initial: DeviceLockState = DeviceLockState(true, false)) {
    @Volatile private var state: DeviceLockState = initial

    @Synchronized
    fun onScreenOff(): DeviceLockState {
        state = DeviceLockState(interactive = false, locked = true)
        return state
    }

    @Synchronized
    fun onScreenOn(): DeviceLockState {
        // Screen on is not proof of unlock; keep the locked flag until
        // USER_PRESENT or a system KeyguardManager probe says otherwise.
        state = state.copy(interactive = true)
        return state
    }

    @Synchronized
    fun onUserPresent(): DeviceLockState {
        state = DeviceLockState(interactive = true, locked = false)
        return state
    }

    @Synchronized
    fun updateFromSystem(observed: DeviceLockState): DeviceLockState {
        state = observed
        return state
    }

    fun snapshot(): DeviceLockState = state
    fun isBlocked(): Boolean = state.blocksRecognition
}
