package com.timeprice.app.domain.recognition

/** Input for the next capture interval; all times are monotonic milliseconds. */
data class SamplingContext(
    val baseIntervalMs: Long,
    val screenChanged: Boolean,
    val cacheHit: Boolean,
    val hasCandidate: Boolean,
    val awaitingConfirmation: Boolean,
    val failureStreak: Int,
    val cachedHitsSinceFullCheck: Int
)

/**
 * Chooses how quickly to sample. Stable known pages back off, while visible
 * change or a new candidate uses a fast review interval. Cache hits are bounded
 * so a real page change cannot be hidden behind the short-lived cache forever.
 */
object AdaptiveSamplingPolicy {
    const val FAST_MS = 250L
    const val MAX_CACHE_HITS_BEFORE_FULL = 3

    fun intervalMs(ctx: SamplingContext): Long {
        if (ctx.failureStreak > 0) {
            val base = ctx.baseIntervalMs.coerceAtLeast(FAST_MS)
            val multiplier = 1L shl (ctx.failureStreak - 1).coerceIn(0, 4)
            return (base * multiplier).coerceAtMost(12_000L).coerceAtLeast(FAST_MS)
        }
        val base = ctx.baseIntervalMs.coerceIn(FAST_MS, 5000L)
        return when {
            ctx.screenChanged || ctx.awaitingConfirmation -> FAST_MS
            // A cache is an acceleration path with a bounded number of
            // consecutive uses. Ask for a fast full OCR re-check after it.
            ctx.cachedHitsSinceFullCheck >= MAX_CACHE_HITS_BEFORE_FULL -> FAST_MS
            ctx.hasCandidate && !ctx.cacheHit -> minOf(base, 500L)
            ctx.cacheHit -> minOf(base, 700L)
            else -> (base * 2).coerceIn(1000L, 5000L)
        }
    }

    fun mayServeFromCache(ctx: SamplingContext, nowMs: Long, lastFullVerificationAtMs: Long): Boolean =
        !ctx.screenChanged && ctx.hasCandidate && ctx.cacheHit && ctx.failureStreak == 0 &&
            ctx.cachedHitsSinceFullCheck < MAX_CACHE_HITS_BEFORE_FULL &&
            lastFullVerificationAtMs > 0L && nowMs >= lastFullVerificationAtMs &&
            nowMs - lastFullVerificationAtMs <= FULL_RECHECK_WINDOW_MS

    const val FULL_RECHECK_WINDOW_MS = 6000L
}
