package com.timeprice.app.domain.parser

enum class AmbiguityObservation { NONE, PENDING, CONFIRMED, HOLD_PRICE }

/**
 * Confirms an ambiguous price layout independently of generic screen-change
 * debounce. Status-ball width changes can reset ordinary frame debounce even
 * though the same two sale prices remain visible; this bounded timer prevents
 * a permanent "确认价格中" state.
 */
class AmbiguousPriceConfirmationTracker(
    private val confirmDelayMs: Long = DEFAULT_CONFIRM_DELAY_MS
) {
    private var signature: String? = null
    private var firstSeenAtMs: Long = 0L
    private var lastAmbiguousAtMs: Long = 0L
    private var observations: Int = 0

    fun reset() {
        signature = null
        firstSeenAtMs = 0L
        lastAmbiguousAtMs = 0L
        observations = 0
    }

    fun observe(outcome: PriceOutcome, nowMs: Long): AmbiguityObservation {
        if (!outcome.isAmbiguous) {
            if (signature != null && nowMs - lastAmbiguousAtMs <= HOLD_WINDOW_MS) {
                return AmbiguityObservation.HOLD_PRICE
            }
            reset()
            return AmbiguityObservation.NONE
        }
        lastAmbiguousAtMs = nowMs
        val nextSignature = signatureOf(outcome)
        if (nextSignature != signature || nowMs < firstSeenAtMs) {
            signature = nextSignature
            firstSeenAtMs = nowMs
            observations = 1
            return AmbiguityObservation.PENDING
        }
        observations += 1
        return if (observations >= MIN_OBSERVATIONS && nowMs - firstSeenAtMs >= confirmDelayMs) {
            AmbiguityObservation.CONFIRMED
        } else AmbiguityObservation.PENDING
    }

    private fun signatureOf(outcome: PriceOutcome): String {
        val candidates = outcome.ambiguousCandidates.sortedBy { it.value }
        if (candidates.isNotEmpty()) {
            return candidates.joinToString("|") { c ->
                PriceSemanticClassifier.normalized(c.value) + ":" + (c.label ?: "")
            }
        }
        return outcome.rawText.replace(Regex("\\s+"), "")
    }

    companion object {
        const val DEFAULT_CONFIRM_DELAY_MS = 650L
        const val HOLD_WINDOW_MS = 1500L
        private const val MIN_OBSERVATIONS = 2
    }
}
