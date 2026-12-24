package com.timeprice.app.domain.recognition

/** Pure freshness rule shared by the accessibility reader and JVM regressions. */
object AccessibilitySnapshotPolicy {
    fun isFresh(attachedAtMs: Long, snapshotAtMs: Long, nowMs: Long, maxAgeMs: Long): Boolean {
        if (attachedAtMs <= 0L || snapshotAtMs <= 0L || snapshotAtMs < attachedAtMs) return false
        if (nowMs < snapshotAtMs) return false
        return maxAgeMs <= 0L || nowMs - snapshotAtMs <= maxAgeMs
    }
}
