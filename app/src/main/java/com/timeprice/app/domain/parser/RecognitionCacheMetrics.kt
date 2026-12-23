package com.timeprice.app.domain.parser

import java.math.BigDecimal

/** Compact screen fingerprint for cache context; never contains pixels or screenshot data. */
object FrameContextSignature {
    fun fromLuma(samples: IntArray): String {
        if (samples.isEmpty()) return "0:0"
        var hash = 2166136261L
        for (sample in samples) {
            hash = (hash xor (sample and 0xFF).toLong()) * 16777619L
        }
        return samples.size.toString() + ":" + java.lang.Long.toHexString(hash)
    }
}

/**
 * Tracks only app-owned fast-path state. The caller still has to re-confirm a
 * visible semantic price on every hit; a numeric match by itself is insufficient.
 */
data class FastCacheState(
    val hitsSinceFullCheck: Int,
    val lastFullCheckAtMs: Long,
    val lastVerifiedAtMs: Long,
    val appIdentity: String,
    val settingsVersion: String,
    val accepting: Boolean,
    val pageRevision: Long = -1L,
    val generation: Int = 0
) {
    companion object {
        val empty = FastCacheState(0, 0L, 0L, "", "", false)
    }
}

enum class CacheGate { HIT, MISS, FULL_CHECK_REQUIRED, NON_PRICE }

/** Deterministic cache policy independent of Android OCR and WindowManager. */
object TrustedCachePolicy {
    fun mayUse(
        state: FastCacheState,
        hasStrongSemanticCandidate: Boolean,
        screenChanged: Boolean,
        appIdentity: String,
        appIdentityKnown: Boolean,
        settingsVersion: String,
        nowMs: Long
    ): CacheGate = when {
        !hasStrongSemanticCandidate -> CacheGate.NON_PRICE
        screenChanged -> CacheGate.MISS
        !state.accepting -> CacheGate.MISS
        !appIdentityKnown || appIdentity.isBlank() || appIdentity != state.appIdentity -> CacheGate.MISS
        settingsVersion.isBlank() || settingsVersion != state.settingsVersion -> CacheGate.MISS
        state.hitsSinceFullCheck >= com.timeprice.app.domain.recognition.AdaptiveSamplingPolicy.MAX_CACHE_HITS_BEFORE_FULL -> CacheGate.FULL_CHECK_REQUIRED
        state.lastFullCheckAtMs <= 0L || nowMs < state.lastFullCheckAtMs -> CacheGate.MISS
        nowMs - state.lastFullCheckAtMs > com.timeprice.app.domain.recognition.AdaptiveSamplingPolicy.FULL_RECHECK_WINDOW_MS -> CacheGate.FULL_CHECK_REQUIRED
        nowMs < state.lastVerifiedAtMs -> CacheGate.MISS
        else -> CacheGate.HIT
    }
}

/** Per-session counters for measuring whether the cache actually saves text recognition. */
data class RecognitionCounters(
    val frames: Long = 0,
    val ocrRuns: Long = 0,
    val cacheHits: Long = 0,
    val cacheMisses: Long = 0,
    val safetyRejections: Long = 0
) {
    val cacheHitRate: Double get() = if (cacheHits + cacheMisses == 0L) 0.0 else cacheHits.toDouble() / (cacheHits + cacheMisses)
}
