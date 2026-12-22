package com.timeprice.app.recognition

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Tracks whether any activity belonging to TimePrice is started, without any
 * sensitive permission. The recognition service uses this as its primary
 * self-screen guard so its own onboarding/home UI can never become a product.
 */
object OwnAppVisibility {
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible
    private var startedActivities = 0

    @Synchronized
    fun onActivityStarted() {
        startedActivities += 1
        _visible.value = startedActivities > 0
    }

    @Synchronized
    fun onActivityStopped() {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        _visible.value = startedActivities > 0
    }

    fun isVisible(): Boolean = _visible.value
}
