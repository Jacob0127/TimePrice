package com.timeprice.app.service

import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.CacheGate
import com.timeprice.app.domain.parser.FastCacheState
import com.timeprice.app.domain.parser.OcrBlock
import com.timeprice.app.domain.parser.PriceDecision
import com.timeprice.app.domain.parser.PriceOutcomeType
import com.timeprice.app.domain.parser.PriceParser
import com.timeprice.app.domain.parser.TrustedPriceEvaluator
import com.timeprice.app.domain.parser.VerifiedPriceCache
import com.timeprice.app.domain.parser.VerifiedPriceProbe
import com.timeprice.app.recognition.LumaChangeDetector
import com.timeprice.app.recognition.OcrLine
import com.timeprice.app.recognition.ScreenChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenCaptureFastCacheRegressionTest {
    private val width = 1080
    private val height = 2400
    private val settings = "salary:12000:22:8:v1"
    private val app = "com.taobao.taobao"
    private val verifiedAt = 10_000L
    private val now = 10_700L
    private val recheckMs = 650L

    private fun line(text: String, top: Int) =
        OcrLine(text, Bounds(130, top, 650, top + 80), emptyList())

    private fun blocks(lines: List<OcrLine>) = lines.map { OcrBlock(it.text, it.bounds) }

    private data class Fixture(
        val oldFullFrame: List<OcrLine>,
        val currentCrop: List<OcrLine>,
        val currentFullFrame: List<OcrLine>,
        val evaluator: TrustedPriceEvaluator,
        val known: com.timeprice.app.domain.parser.SemanticPrice,
        val state: FastCacheState
    )

    private fun fixture(): Fixture {
        val oldFullFrame = listOf(line("到手价：¥680", 320), line("已售 3000+", 420))
        val currentCrop = listOf(line("到手价：¥680", 320))
        val currentFullFrame = oldFullFrame + line("活动价：¥699", 520)
        val evaluator = TrustedPriceEvaluator(VerifiedPriceCache(ttlMs = 2200), PriceParser, width, height)
        val first = evaluator.evaluate(oldFullFrame, "sig-old", settings, verifiedAt)
        assertFalse(first.fromCache)
        assertEquals(PriceOutcomeType.PRICE, first.outcome.type)
        val known = evaluator.remember(first.outcome, oldFullFrame, "sig-old", settings, verifiedAt)
        assertNotNull(known)
        val state = FastCacheState(
            hitsSinceFullCheck = 0,
            lastFullCheckAtMs = verifiedAt,
            lastVerifiedAtMs = verifiedAt,
            appIdentity = app,
            settingsVersion = settings,
            accepting = true
        )
        return Fixture(oldFullFrame, currentCrop, currentFullFrame, evaluator, known!!, state)
    }

    private fun nonMajorChange(): com.timeprice.app.recognition.ScreenChangeDetails {
        val detector = LumaChangeDetector()
        val before = IntArray(LumaChangeDetector.WIDTH * LumaChangeDetector.HEIGHT) { 100 }
        val after = before.copyOf().also { it[0] = 200 }
        assertEquals(ScreenChange.FIRST, detector.observeDetailed(before).change)
        val details = detector.observeDetailed(after)
        assertEquals(ScreenChange.CHANGED, details.change)
        assertFalse(details.majorPageChange)
        return details
    }

    @Test fun nonMajorChangedFrameRejectsFastPathAndCurrentFullFrameIsAmbiguous() {
        val fixture = fixture()
        val change = nonMajorChange()
        val decision = FastCachePathPolicy.decide(
            change = change.change,
            state = fixture.state,
            hasStrongSemanticCandidate = true,
            appIdentity = app,
            appIdentityKnown = true,
            settingsVersion = settings,
            nowMs = now,
            elapsedSinceLastProbeMs = now - verifiedAt,
            recheckMs = recheckMs
        )

        assertEquals(CacheGate.MISS, decision.gate)
        assertFalse(decision.mayProbeCurrentFrame)
        assertFalse(decision.mayUseFrozenFullFrameContext)

        // The crop itself still matches the old line; only the change-aware
        // production gate prevents that from becoming a cache hit.
        val observed = VerifiedPriceProbe.match(fixture.known, fixture.currentCrop)
        assertNotNull(observed)
        val cached = fixture.evaluator.reuseConfirmed(observed!!, "sig-new", settings, now)
        assertNotNull(cached)
        assertTrue(cached!!.fromCache)
        assertNull(
            FastCachePathPolicy.restoreFrozenContext(
                change = change.change,
                frozenFullFrameLines = fixture.oldFullFrame,
                cachedOutcome = cached.outcome,
                parser = PriceParser,
                frameWidth = width,
                frameHeight = height
            )
        )

        // Full-frame OCR sees the second strong price outside the crop and
        // returns a conservative, ambiguous result that cannot enter the cache.
        val fullOutcome = PriceParser.parse(blocks(fixture.currentFullFrame), width, height)
        assertEquals(PriceOutcomeType.UNCERTAIN, fullOutcome.type)
        assertEquals(PriceDecision.AMBIGUOUS, fullOutcome.decision)
        assertTrue(fullOutcome.isAmbiguous)
        assertEquals(setOf(680.0, 699.0), fullOutcome.ambiguousCandidates.map { it.value }.toSet())
        assertNull(fullOutcome.price)
        assertNull(fixture.evaluator.remember(fullOutcome, fixture.currentFullFrame, "sig-new", settings, now))
    }

    @Test fun sameFrameStillUsesVerifiedCropAndFrozenContextFastPath() {
        val fixture = fixture()
        val detector = LumaChangeDetector()
        val samples = IntArray(LumaChangeDetector.WIDTH * LumaChangeDetector.HEIGHT) { 100 }
        assertEquals(ScreenChange.FIRST, detector.observeDetailed(samples).change)
        val change = detector.observeDetailed(samples)
        assertEquals(ScreenChange.SAME, change.change)

        val decision = FastCachePathPolicy.decide(
            change = change.change,
            state = fixture.state,
            hasStrongSemanticCandidate = true,
            appIdentity = app,
            appIdentityKnown = true,
            settingsVersion = settings,
            nowMs = now,
            elapsedSinceLastProbeMs = now - verifiedAt,
            recheckMs = recheckMs
        )
        assertEquals(CacheGate.HIT, decision.gate)
        assertTrue(decision.mayProbeCurrentFrame)
        assertTrue(decision.mayUseFrozenFullFrameContext)

        val observed = VerifiedPriceProbe.match(fixture.known, fixture.currentCrop)
        assertNotNull(observed)
        val cached = fixture.evaluator.reuseConfirmed(observed!!, "sig-same", settings, now)
        assertNotNull(cached)
        assertTrue(cached!!.fromCache)
        assertEquals(680.0, cached.outcome.price ?: 0.0, 0.0)
        val restored = FastCachePathPolicy.restoreFrozenContext(
            change = change.change,
            frozenFullFrameLines = fixture.oldFullFrame,
            cachedOutcome = cached.outcome,
            parser = PriceParser,
            frameWidth = width,
            frameHeight = height
        )
        assertNotNull(restored)
        assertEquals(fixture.oldFullFrame, restored)
        val full = PriceParser.parse(blocks(fixture.oldFullFrame), width, height)
        assertEquals(PriceOutcomeType.PRICE, full.type)
        assertEquals(680.0, full.price ?: 0.0, 0.0)
    }

    @Test fun fastPathRetainsRecheckCadenceHitBudgetAndTtlBounds() {
        val fixture = fixture()
        fun decide(state: FastCacheState = fixture.state, elapsed: Long = now - verifiedAt) =
            FastCachePathPolicy.decide(
                change = ScreenChange.SAME,
                state = state,
                hasStrongSemanticCandidate = true,
                appIdentity = app,
                appIdentityKnown = true,
                settingsVersion = settings,
                nowMs = now,
                elapsedSinceLastProbeMs = elapsed,
                recheckMs = recheckMs
            )

        assertFalse(decide(elapsed = recheckMs - 1).mayProbeCurrentFrame)
        val budgetExhausted = decide(
            state = fixture.state.copy(
                hitsSinceFullCheck = com.timeprice.app.domain.recognition.AdaptiveSamplingPolicy.MAX_CACHE_HITS_BEFORE_FULL
            )
        )
        assertEquals(CacheGate.FULL_CHECK_REQUIRED, budgetExhausted.gate)
        assertFalse(budgetExhausted.mayProbeCurrentFrame)
        assertFalse(decide(state = fixture.state.copy(accepting = false)).mayProbeCurrentFrame)

        assertNotNull(fixture.evaluator.reuseConfirmed(fixture.known, "sig-same", settings, now))
        assertNull(fixture.evaluator.reuseConfirmed(fixture.known, "sig-same", settings, now + 2201))
    }
}
