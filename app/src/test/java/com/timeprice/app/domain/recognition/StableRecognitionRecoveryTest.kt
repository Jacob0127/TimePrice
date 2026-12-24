package com.timeprice.app.domain.recognition

import com.timeprice.app.domain.parser.AmbiguityObservation
import com.timeprice.app.domain.parser.AmbiguousPriceConfirmationTracker
import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.OcrBlock
import com.timeprice.app.domain.parser.PriceDebouncer
import com.timeprice.app.domain.parser.PriceDecision
import com.timeprice.app.domain.parser.PriceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StableRecognitionRecoveryTest {
    private val ambiguousBlocks = listOf(
        OcrBlock("活动价：", Bounds(498, 245, 746, 320)),
        OcrBlock("￥199", Bounds(556, 341, 721, 404)),
        OcrBlock("会员价：", Bounds(493, 449, 750, 531)),
        OcrBlock("￥168", Bounds(554, 552, 725, 618)),
        OcrBlock("原价：￥299", Bounds(431, 671, 617, 711))
    )

    @Test fun scrolledClearSinglePageAfterAmbiguityReconfirmsAtItsNewCoordinates() {
        val scrolledNormal = listOf(
            OcrBlock("TIMEPRICE·QA FIXTURE", Bounds(431, 34, 670, 54)),
            OcrBlock("场景A·普通商品", Bounds(431, 65, 627, 95)),
            OcrBlock("商品名称：静音保温杯", Bounds(433, 120, 804, 162)),
            OcrBlock("到手价：", Bounds(492, 217, 750, 299)),
            OcrBlock("¥680", Bounds(553, 319, 724, 385)),
            OcrBlock("QA场景控制", Bounds(429, 452, 536, 479))
        )
        val outcome = PriceParser.parse(scrolledNormal, 1280, 800)
        assertEquals(PriceDecision.CONFIRMED, outcome.decision)
        assertEquals(680.0, outcome.price ?: 0.0, 0.0)
        assertEquals(Bounds(553, 319, 724, 385), outcome.priceBounds)

        val ambiguous = PriceParser.parse(ambiguousBlocks, 1280, 800)
        assertEquals(PriceDecision.AMBIGUOUS, ambiguous.decision)
        val tracker = AmbiguousPriceConfirmationTracker(650L)
        assertEquals(AmbiguityObservation.PENDING, tracker.observe(ambiguous, 1000L))
        assertEquals(AmbiguityObservation.CONFIRMED, tracker.observe(ambiguous, 1650L))
        val debouncer = PriceDebouncer()
        assertEquals(AmbiguityObservation.HOLD_PRICE, tracker.observe(outcome, 1700L))
        debouncer.reset()
        assertEquals(AmbiguityObservation.HOLD_PRICE, tracker.observe(outcome, 2000L))
        debouncer.reset()
        assertEquals(AmbiguityObservation.NONE, tracker.observe(outcome, 3151L))
        val first = debouncer.submit(outcome)
        assertTrue(first.pendingConfirmation)
        val second = debouncer.submit(outcome)
        assertEquals(680.0, second.committed?.price ?: 0.0, 0.0)
    }

    @Test fun stableNoPricePageIsRetriedOnBoundedCadenceWithoutAnyScreenChange() {
        val retry = StablePageRetryPolicy(1000L)
        assertTrue(retry.shouldAttempt(1000L))
        assertEquals(1000L, retry.onNoPrice(0L))
        assertEquals(2000L, retry.onNoPrice(1000L))
        assertEquals(3000L, retry.onNoPrice(2000L))
        assertEquals(5000L, retry.onNoPrice(3000L))
        assertEquals(9000L, retry.onNoPrice(5000L))
        assertEquals(17000L, retry.onNoPrice(9000L))
        assertEquals(29000L, retry.onNoPrice(17000L))
        assertFalse(retry.shouldAttempt(28999L))
        assertTrue(retry.shouldAttempt(29000L))
        assertEquals(41000L, retry.onNoPrice(29000L))
        retry.onSignificantChange(42500L)
        assertTrue(retry.shouldAttempt(42500L))
        assertEquals(43500L, retry.onNoPrice(42500L))
        retry.clear()
        assertEquals(0L, retry.nextAttemptAtMs())
        assertTrue(retry.shouldAttempt(6501L))
    }

    @Test fun serviceKeepsAwaitingAfterNoPriceInsteadOfStoppingOnUnchangedFrame() {
        val service = java.io.File("src/main/java/com/timeprice/app/service/ScreenCaptureService.kt").readText()
        assertTrue(service.contains("StablePageRetryPolicy(NO_PRICE_RETRY_MS)"))
        assertTrue(service.contains("NO_PRICE_RETRY_MS = 1000L"))
        val branch = service.substringAfter("if (outcome.type == PriceOutcomeType.NO_PRICE) {")
            .substringBefore("} else {")
        assertTrue(branch.contains("awaitingConfirmation = true"))
        assertTrue(branch.contains("stablePageRetry.onNoPrice(SystemClock.elapsedRealtime())"))
        assertTrue(branch.contains("lastSamplingChange = true"))
        assertTrue(service.contains("quickChangeDetector"))
        assertTrue(service.contains("sampleImageForChange(image)"))
        assertTrue(service.contains("stablePageRetry.onSignificantChange(now)"))
        assertTrue(service.contains("QUICK_CHANGE_PROBE_MS = 500L"))
    }
}
