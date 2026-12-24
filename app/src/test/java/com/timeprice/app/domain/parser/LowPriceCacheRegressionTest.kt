package com.timeprice.app.domain.parser

import com.timeprice.app.domain.recognition.AccessibilitySnapshotPolicy
import com.timeprice.app.recognition.OcrLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LowPriceCacheRegressionTest {
    private fun line(text: String, top: Int = 360, left: Int = 130, right: Int = 650) =
        OcrLine(text, Bounds(left, top, right, top + 74), emptyList())

    @Test fun lowPrice100IsParsedAndNeverConfusedWithOriginal680() {
        val outcome = PriceParser.parse(
            listOf(
                OcrBlock("到手价：¥100", Bounds(170, 360, 560, 434)),
                OcrBlock("原价：¥680", Bounds(170, 470, 500, 520))
            ),
            800,
            1280
        )
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals(PriceDecision.CONFIRMED, outcome.decision)
        assertEquals(100.0, outcome.price ?: 0.0, 0.0)
        assertNull(outcome.ambiguousCandidates.firstOrNull { it.value == 680.0 })
    }

    @Test fun cacheMissForLowPriceFallsBackToFullParserInsteadOfOldEntry() {
        val evaluator = TrustedPriceEvaluator(VerifiedPriceCache(ttlMs = 2200), PriceParser, 800, 1280)
        val old = listOf(line("到手价：¥680"))
        val oldOutcome = evaluator.evaluate(old, "sig-680", "salary:s1", 1000)
        evaluator.remember(oldOutcome.outcome, old, "sig-680", "salary:s1", 1000)

        val low = listOf(line("到手价：¥100"))
        val lowResult = evaluator.evaluate(low, "sig-100", "salary:s1", 1200)
        assertFalse(lowResult.fromCache)
        assertEquals(PriceOutcomeType.PRICE, lowResult.outcome.type)
        assertEquals(100.0, lowResult.outcome.price ?: 0.0, 0.0)
        evaluator.remember(lowResult.outcome, low, "sig-100", "salary:s1", 1200)
    }

    @Test fun confirmedNewPriceRetiresOldPriceWithinTtlAndReturning680IsReevaluated() {
        val evaluator = TrustedPriceEvaluator(VerifiedPriceCache(ttlMs = 5000), PriceParser, 800, 1280)
        val high = listOf(line("到手价：¥680", top = 360))
        val low = listOf(line("到手价：¥100", top = 360))
        val first = evaluator.evaluate(high, "sig", "s1", 1000)
        evaluator.remember(first.outcome, high, "sig", "s1", 1000)
        val lowFirst = evaluator.evaluate(low, "sig", "s1", 1100)
        assertEquals(100.0, lowFirst.outcome.price ?: 0.0, 0.0)
        evaluator.remember(lowFirst.outcome, low, "sig", "s1", 1100)

        // Old 680 mapping must be gone even though the TTL is still active.
        val back = evaluator.evaluate(high, "sig", "s1", 1300)
        assertFalse(back.fromCache)
        assertEquals(PriceOutcomeType.PRICE, back.outcome.type)
        assertEquals(680.0, back.outcome.price ?: 0.0, 0.0)
    }

    @Test fun smallRegionCacheHitRequiresSameStrongLabelAndRejectsBareLowAmount() {
        val cache = VerifiedPriceCache(ttlMs = 3000)
        val evaluator = TrustedPriceEvaluator(cache, PriceParser, 800, 1280)
        val full = listOf(line("到手价：¥100"))
        val first = evaluator.evaluate(full, "frame-a", "s1", 1000)
        val known = evaluator.remember(first.outcome, full, "frame-a", "s1", 1000)!!
        val reused = evaluator.reuseConfirmed(known, "frame-b", "s1", 1200)
        assertEquals(100.0, reused?.outcome?.price ?: 0.0, 0.0)
        assertNull(evaluator.reuseConfirmed(known, "frame-b", "s2", 1200))
        assertNull(VerifiedPriceProbe.match(known, listOf(line("¥100"))))
        assertNull(VerifiedPriceProbe.match(known, listOf(line("100"))))
    }

    @Test fun ambiguousEvaluateReturnsCandidatesAndNeverEntersCache() {
        val cache = VerifiedPriceCache(ttlMs = 3000)
        val evaluator = TrustedPriceEvaluator(cache, PriceParser, 800, 1280)
        val ambiguous = listOf(line("活动价：¥199", 360, 170, 480), line("会员价：¥168", 460, 170, 480))
        val result = evaluator.evaluate(ambiguous, "sig", "s1", 1000)
        assertFalse(result.fromCache)
        assertEquals(PriceOutcomeType.UNCERTAIN, result.outcome.type)
        assertEquals(PriceDecision.AMBIGUOUS, result.outcome.decision)
        assertEquals(listOf(199.0, 168.0), result.outcome.ambiguousCandidates.map { it.value })
        assertNull(evaluator.remember(result.outcome, ambiguous, "sig", "s1", 1000))
        assertEquals(0, cache.size())
    }

    @Test fun missingAccessibilityEventExpiresOldSnapshotWithinBoundedMaxAge() {
        assertTrue(AccessibilitySnapshotPolicy.isFresh(1000, 2000, 3000, 2500))
        assertFalse(AccessibilitySnapshotPolicy.isFresh(1000, 2000, 4501, 2500))
        assertFalse(AccessibilitySnapshotPolicy.isFresh(1000, 900, 4501, 2500))
        assertFalse(AccessibilitySnapshotPolicy.isFresh(1000, 0, 1000, 2500))
    }
}
