package com.timeprice.app.domain.parser

import com.timeprice.app.recognition.OcrLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A repeated verified price can be reused; ambiguous/negative numbers never can. */
class TrustedPriceEvaluatorTest {
    private fun line(text: String, top: Int = 320): OcrLine =
        OcrLine(text, Bounds(130, top, 650, top + 80), emptyList())

    private fun evaluator() = TrustedPriceEvaluator(VerifiedPriceCache(ttlMs = 2200), PriceParser, 1080, 2400)

    @Test fun firstPriceMissesThenMatchingSemanticPageHits() {
        val evaluator = evaluator()
        val lines = listOf(line("静音保温杯", 100), line("到手价：¥680", 320))
        val first = evaluator.evaluate(lines, "signature-a", "salary:12000:22:8", 1000)
        assertFalse(first.fromCache)
        assertEquals(PriceOutcomeType.PRICE, first.outcome.type)
        assertEquals(680.0, first.outcome.price ?: 0.0, 0.0)
        evaluator.remember(first.outcome, lines, "signature-a", "salary:12000:22:8", 1000)
        val hit = evaluator.evaluate(lines, "signature-a", "salary:12000:22:8", 1200)
        assertTrue(hit.fromCache)
        assertEquals(680.0, hit.outcome.price ?: 0.0, 0.0)
    }

    @Test fun contextLocationTextAndSettingsMustAllMatchForAHit() {
        val evaluator = evaluator()
        val lines = listOf(line("到手价：¥680", 320))
        val first = evaluator.evaluate(lines, "sig-a", "s1", 1000)
        evaluator.remember(first.outcome, lines, "sig-a", "s1", 1000)
        assertFalse(evaluator.evaluate(listOf(line("到手价：¥680", 470)), "sig-a", "s1", 1200).fromCache)
        assertFalse(evaluator.evaluate(lines, "sig-b", "s1", 1200).fromCache)
        assertFalse(evaluator.evaluate(lines, "sig-a", "s2", 1200).fromCache)
        assertFalse(evaluator.evaluate(listOf(line("活动价：¥680", 320)), "sig-a", "s1", 1200).fromCache)
    }

    @Test fun negativeOrBareNumbersAreNotCacheCandidates() {
        val evaluator = evaluator()
        val good = listOf(line("到手价：¥680", 320))
        val first = evaluator.evaluate(good, "sig", "s1", 1000)
        evaluator.remember(first.outcome, good, "sig", "s1", 1000)
        val badLines = listOf(line("原价：¥680", 320))
        val bad = evaluator.evaluate(badLines, "sig", "s1", 1100)
        assertFalse(bad.fromCache)
        assertTrue(bad.outcome.type != PriceOutcomeType.PRICE)
        val bare = evaluator.evaluate(listOf(line("680", 320)), "sig", "s1", 1100)
        assertFalse(bare.fromCache)
        assertEquals(PriceOutcomeType.NO_PRICE, bare.outcome.type)
    }

    @Test fun cacheExpiresAndNeverUsesStalePrice() {
        val evaluator = evaluator()
        val lines = listOf(line("到手价：¥680", 320))
        evaluator.remember(evaluator.evaluate(lines, "sig", "s1", 1000).outcome, lines, "sig", "s1", 1000)
        assertTrue(evaluator.evaluate(lines, "sig", "s1", 3000).fromCache)
        assertFalse(evaluator.evaluate(lines, "sig", "s1", 3300).fromCache)
    }

    @Test fun multipleCompetingPricesDoNotUseSinglePriceCache() {
        val evaluator = evaluator()
        val one = listOf(line("到手价：¥680", 300))
        evaluator.remember(evaluator.evaluate(one, "sig", "s1", 1000).outcome, one, "sig", "s1", 1000)
        val both = listOf(line("到手价：¥680", 300), line("活动价：¥699", 500))
        val result = evaluator.evaluate(both, "sig", "s1", 1100)
        assertFalse(result.fromCache)
        assertEquals(PriceOutcomeType.UNCERTAIN, result.outcome.type)
    }
}
