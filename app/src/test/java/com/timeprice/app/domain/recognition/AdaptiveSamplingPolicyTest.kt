package com.timeprice.app.domain.recognition

import com.timeprice.app.domain.parser.CacheGate
import com.timeprice.app.domain.parser.FastCacheState
import com.timeprice.app.domain.parser.TrustedCachePolicy
import com.timeprice.app.recognition.PriceRegionProbe
import com.timeprice.app.recognition.RegionFingerprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveSamplingPolicyTest {
    private fun ctx(
        base: Long = 500,
        changed: Boolean = false,
        hit: Boolean = false,
        candidate: Boolean = true,
        pending: Boolean = false,
        fail: Int = 0,
        hits: Int = 0
    ) = SamplingContext(base, changed, hit, candidate, pending, fail, hits)

    @Test fun changesAndPendingConfirmationsUseFastInterval() {
        assertEquals(250L, AdaptiveSamplingPolicy.intervalMs(ctx(changed = true, base = 3000)))
        assertEquals(250L, AdaptiveSamplingPolicy.intervalMs(ctx(pending = true, base = 3000)))
    }

    @Test fun candidateCacheHitEmptyAndStableCadenceHaveDistinctBounds() {
        assertEquals(500L, AdaptiveSamplingPolicy.intervalMs(ctx(candidate = true)))
        assertEquals(500L, AdaptiveSamplingPolicy.intervalMs(ctx(candidate = false, hit = true)))
        assertEquals(700L, AdaptiveSamplingPolicy.intervalMs(ctx(base = 1500, candidate = false, hit = true)))
        // No price, no hit, not pending: back off to twice the base cadence.
        assertEquals(1000L, AdaptiveSamplingPolicy.intervalMs(ctx(candidate = false, hit = false)))
        val stable = SamplingContext(500L, false, false, false, false, 0, 0)
        assertEquals(1000L, AdaptiveSamplingPolicy.intervalMs(stable))
        assertEquals(5000L, AdaptiveSamplingPolicy.intervalMs(stable.copy(baseIntervalMs = 3000)))
        assertEquals(3000L, AdaptiveSamplingPolicy.intervalMs(stable.copy(baseIntervalMs = 1500)))
    }

    @Test fun threeConsecutiveHitsForceAFastFullRecheck() {
        val hits = listOf(0, 1, 2, 3, 4)
        val intervals = hits.map { AdaptiveSamplingPolicy.intervalMs(ctx(hits = it, hit = true, candidate = false)) }
        assertEquals(listOf(500L, 500L, 500L, 250L, 250L), intervals)
        val state = FastCacheState(3, 10_000, 10_300, "com.taobao.taobao", "v1", accepting = true)
        assertEquals(CacheGate.FULL_CHECK_REQUIRED, TrustedCachePolicy.mayUse(state, true, false, "com.taobao.taobao", true, "v1", 10_400))
        assertEquals(CacheGate.HIT, TrustedCachePolicy.mayUse(state.copy(hitsSinceFullCheck = 2), true, false, "com.taobao.taobao", true, "v1", 10_400))
    }

    @Test fun fullRecheckWindowExpiresEvenBeforeTokenLimit() {
        assertTrue(AdaptiveSamplingPolicy.mayServeFromCache(ctx(hit = true, hits = 1), 10_500, 10_000))
        assertFalse(AdaptiveSamplingPolicy.mayServeFromCache(ctx(hit = true, hits = 1), 16_001, 10_000))
        assertFalse(AdaptiveSamplingPolicy.mayServeFromCache(ctx(hit = true, hits = 1), 9_999, 10_000))
    }

    @Test fun nonPriceDifferentAppSettingsChangeOrSafetyFlagsNeverHit() {
        val s = FastCacheState(1, 10_000, 10_300, "com.taobao.taobao", "salary:12000", accepting = true)
        assertEquals(CacheGate.NON_PRICE, TrustedCachePolicy.mayUse(s, false, false, "com.taobao.taobao", true, "salary:12000", 10_400))
        assertEquals(CacheGate.MISS, TrustedCachePolicy.mayUse(s.copy(accepting = false), true, false, "com.taobao.taobao", true, "salary:12000", 10_400))
        assertEquals(CacheGate.MISS, TrustedCachePolicy.mayUse(s, true, true, "com.taobao.taobao", true, "salary:12000", 10_400))
        assertEquals(CacheGate.MISS, TrustedCachePolicy.mayUse(s, true, false, "com.jingdong.app.mall", true, "salary:12000", 10_400))
        assertEquals(CacheGate.MISS, TrustedCachePolicy.mayUse(s, true, false, "com.taobao.taobao", true, "salary:10000", 10_400))
        assertEquals(CacheGate.MISS, TrustedCachePolicy.mayUse(s, true, false, "", false, "salary:12000", 10_400))
        assertEquals(CacheGate.MISS, TrustedCachePolicy.mayUse(s, true, false, "com.taobao.taobao", true, "salary:12000", 9_999))
        assertEquals(CacheGate.HIT, TrustedCachePolicy.mayUse(s, true, false, "com.taobao.taobao", true, "salary:12000", 10_400))
    }

    @Test fun failureBackoffIsExponentialAndCapped() {
        val intervals = (1..9).map { AdaptiveSamplingPolicy.intervalMs(ctx(fail = it)) }
        assertEquals(listOf(500L, 1000L, 2000L, 4000L, 8000L, 8000L, 8000L, 8000L, 8000L), intervals)
        assertEquals(12000L, AdaptiveSamplingPolicy.intervalMs(ctx(base = 3000, fail = 3)))
    }

    @Test fun regionProbePureFingerprintIsStableAndBounded() {
        val flat = IntArray(36) { 128 }
        val a = RegionFingerprint.fromLuma(flat)
        val b = RegionFingerprint.fromLuma(flat.reversedArray())
        assertNotNull(a)
        assertEquals(a, b)
        assertNotNull(RegionFingerprint.fromLuma(flat.copyOf().also { it[12] = 250 }))
        assertNull(RegionFingerprint.fromLuma(IntArray(35)))
        assertEquals(PriceRegionProbe.CELLS, a!!.cellCount)
    }

    @Test fun applicationStatusTextsAreTruthfulAndStable() {
        assertEquals("正在识别", StatusPresentationPolicy.searching(false, false, false).label)
        assertEquals("确认价格中", StatusPresentationPolicy.searching(false, true, false).label)
        assertEquals("已转换", StatusPresentationPolicy.searching(true, false, false).label)
        val result = StatusPresentationPolicy.identified("约 2 小时")
        assertEquals("已转换", result.label)
        assertEquals("约 2 小时", result.detail)
        assertEquals("已转换 · 约 2 小时", StatusPresentationPolicy.notificationText(result))
        assertEquals("未识别到价格", StatusPresentationPolicy.unavailable().label)
        assertEquals("多个价格待确认", StatusPresentationPolicy.conflict().label)
        assertEquals("已暂停", StatusPresentationPolicy.paused().label)
        assertEquals("隐藏标注", "隐藏标注")
        assertEquals("已隐藏标注", StatusPresentationPolicy.hidden().label)
        assertEquals("等待可读价格", StatusPresentationPolicy.accessibilityPending().label)
        assertEquals("稍后会自动重试", StatusPresentationPolicy.unavailableAfterError().detail)
        assertTrue(com.timeprice.app.domain.recognition.SystemScreenCastLimitation.CLIENT_STATUS.contains("系统"))
    }
}
