package com.timeprice.app.domain.recognition

/** Keeps retrying OCR after a no-price result even when the screen stops changing. */
class StablePageRetryPolicy(
    private val fastDelayMs: Long = 1000L,
    private val maxDelayMs: Long = 12000L,
    private val fastBurstAttempts: Int = 3
) {
    private var nextAttemptAtMs: Long = 0L
    private var noPriceStreak: Int = 0

    fun onNoPrice(nowMs: Long): Long {
        noPriceStreak += 1
        val delay = if (noPriceStreak <= fastBurstAttempts) {
            fastDelayMs.coerceAtLeast(250L)
        } else {
            val exponent = (noPriceStreak - fastBurstAttempts).coerceIn(1, 4)
            (fastDelayMs.coerceAtLeast(250L) shl exponent).coerceAtMost(maxDelayMs.coerceAtLeast(fastDelayMs))
        }
        nextAttemptAtMs = nowMs + delay
        return nextAttemptAtMs
    }

    /** A meaningful page/scroll change starts a fresh short recovery burst. */
    fun onSignificantChange(nowMs: Long): Long {
        noPriceStreak = 0
        nextAttemptAtMs = nowMs
        return nextAttemptAtMs
    }

    fun clear() {
        nextAttemptAtMs = 0L
        noPriceStreak = 0
    }

    fun shouldAttempt(nowMs: Long): Boolean = nextAttemptAtMs == 0L || nowMs >= nextAttemptAtMs

    fun nextAttemptAtMs(): Long = nextAttemptAtMs
}
