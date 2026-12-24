package com.timeprice.app.domain.parser

/**
 * Decides the cheapest correct path for a frame's already-recognized text
 * lines. This is domain logic only: no Android dependency, no screenshot I/O.
 *
 * The cache is checked only AFTER a visible price-semantic candidate has been
 * found. It never accepts an arbitrary number. A hit returns a confirmed price
 * outcome and its amount location; a miss asks the full parser and temporal
 * confirmation to run as before.
 */
data class FrameEvaluation(
    val outcome: PriceOutcome,
    val fromCache: Boolean,
    val reusedFull: Boolean = false,
    val candidateCount: Int = 0,
    val reason: String = "",
    val contextKey: String = ""
)

class TrustedPriceEvaluator(
    private val cache: VerifiedPriceCache = VerifiedPriceCache(),
    private val parser: PriceParser = PriceParser,
    private val screenWidth: Int,
    private val screenHeight: Int
) {
    fun evaluate(
        lines: List<com.timeprice.app.recognition.OcrLine>,
        frameSignature: String,
        settingsVersion: String,
        nowMs: Long
    ): FrameEvaluation {
        val semantic = PriceSemanticClassifier.classify(lines)
        val strong = semantic.filter { it.strong }
        if (strong.isEmpty()) {
            val full = parser.parse(lines.map { OcrBlock(it.text, it.bounds) }, screenWidth, screenHeight)
            return FrameEvaluation(full, fromCache = false, candidateCount = 0, reason = "未发现可信售价语义")
        }
        // Multiple sufficiently plausible candidates are ambiguous until the full
        // price parser proves one is clearly stronger. Never pick one by cache.
        if (strong.size > 1) {
            val full = parser.parse(lines.map { OcrBlock(it.text, it.bounds) }, screenWidth, screenHeight)
            return FrameEvaluation(full, fromCache = false, candidateCount = strong.size, reason = "多个售价候选，交完整价格解析")
        }
        val only = strong.single()
        val exactKey = SemanticContextKey.of(only, frameSignature, emptyList())
        val hit = cache.lookup(only, exactKey, settingsVersion, nowMs)
        if (hit.hit) {
            val confirmed = hit.entry!!
            val matchingLine = lines.firstOrNull { it.bounds == confirmed.line.bounds } ?: only.line.let {
                com.timeprice.app.recognition.OcrLine(it.text, it.bounds, emptyList())
            }
            // Re-measure visible amount from the current frame's symbols. The
            // number of digits can differ in width even when the price is same.
            val amountBounds = AmountBoundsResolver.resolve(matchingLine, confirmed.outcome)
                ?: confirmed.outcome.amountBounds
            return FrameEvaluation(
                outcome = confirmed.outcome.copy(priceBounds = only.line.bounds, amountBounds = amountBounds),
                fromCache = true,
                candidateCount = 1,
                reason = "金额、原文、位置与页面语义均匹配"
            )
        }
        val full = parser.parse(lines.map { OcrBlock(it.text, it.bounds) }, screenWidth, screenHeight, null)
        return FrameEvaluation(full, fromCache = false, candidateCount = 1, reason = "候选未命中缓存：" + hit.reason)
    }

    /** Only call after VerifiedPriceProbe confirmed the visible line in a region crop. */
    fun reuseConfirmed(
        confirmedCandidate: SemanticPrice,
        frameSignature: String,
        settingsVersion: String,
        nowMs: Long
    ): FrameEvaluation? {
        if (!confirmedCandidate.strong) return null
        // Animated banners/security indicators can alter a global frame hash
        // while the confirmed sale label and amount stay put. This second-level
        // key binds exact text, amount, bounds and settings, and is consulted
        // only after OCR re-read the visible price line in its region.
        val key = SemanticContextKey.of(confirmedCandidate, "", emptyList()) + "|region-verified"
        val refreshed = cache.refreshMatching(confirmedCandidate, key, settingsVersion, nowMs) ?: return null
        return FrameEvaluation(
            outcome = refreshed.outcome.copy(
                priceBounds = confirmedCandidate.line.bounds,
                amountBounds = refreshed.outcome.amountBounds ?: refreshed.line.bounds
            ),
            fromCache = true,
            candidateCount = 1,
            reason = "小区域复读到相同明确售价，金额、原文、位置和上下文均命中",
            contextKey = key
        )
    }

    fun remember(
        outcome: PriceOutcome,
        lines: List<com.timeprice.app.recognition.OcrLine>,
        frameSignature: String,
        settingsVersion: String,
        nowMs: Long
    ): SemanticPrice? {
        if (outcome.type != PriceOutcomeType.PRICE || outcome.price == null) return null
        val semantic = PriceSemanticClassifier.classify(lines).filter { it.strong }
        if (semantic.size != 1) return null
        val chosen = semantic.firstOrNull {
            PriceSemanticClassifier.normalized(it.value) == PriceSemanticClassifier.normalized(outcome.price!!)
        } ?: return null
        // Returning from 100 back to 680 must come from current semantics,
        // never from an older 680 mapping left in the TTL window.
        cache.discardOtherPrices(chosen.value)
        val key = SemanticContextKey.of(chosen, frameSignature, emptyList())
        cache.put(outcome, chosen.line, key, settingsVersion, nowMs)
        // The second cache level is keyed by visible semantic content only.
        // A new full-frame signature must not invalidate a freshly re-read
        // identical line, otherwise the small-region fast path could never hit.
        val semanticKey = SemanticContextKey.of(chosen, "", emptyList()) + "|region-verified"
        cache.put(outcome, chosen.line, semanticKey, settingsVersion, nowMs)
        return chosen
    }

    fun clearCache() {
        cache.clear()
    }
}
