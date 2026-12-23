package com.timeprice.app.domain.parser

import com.timeprice.app.recognition.OcrLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceSemanticCacheTest {
    private fun line(text: String, top: Int = 420, left: Int = 130, right: Int = 650, height: Int = 72): OcrLine =
        OcrLine(text, Bounds(left, top, right, top + height), emptyList())

    private fun outcome(price: Double = 680.0, text: String = "到手价：¥680"): PriceOutcome =
        PriceOutcome(PriceOutcomeType.PRICE, price = price, rawText = text, score = 85)

    @Test fun visiblePositivePricesAreSemanticCandidates() {
        val candidates = PriceSemanticClassifier.classify(
            listOf(line("到手价：¥680"), line("活动价: ￥199.90", 560), line("价格：99元", 700), line("现价￥1,299.00", 840))
        )
        assertEquals(listOf(680.0, 199.9, 99.0, 1299.0), candidates.map { it.value })
        assertTrue(candidates.all { it.strong })
        assertTrue(candidates[0].positiveLabel)
    }

    @Test fun bareNumbersAndNegativePriceContextsAreNeverCandidates() {
        val lines = listOf(
            line("到手价：¥680"),
            line("680", 560),
            line("原价：¥1280", 700),
            line("划线价 ¥1280", 840),
            line("运费：¥12", 980),
            line("优惠券：满100元减20元", 1120),
            line("月销 3000+", 1260),
            line("商品编号 123456789012", 1400),
            line("已售 680", 1540),
            line("月销680", 1680)
        )
        val candidates = PriceSemanticClassifier.classify(lines)
        assertEquals(listOf(680.0), candidates.map { it.value })
        assertFalse(candidates.any { it.line.text == "680" })
    }

    @Test fun allPrdSaleFormsCanHitTheCacheAfterConfirmedPrice() {
        val cache = VerifiedPriceCache(ttlMs = 3000, maxEntries = 8)
        val values = listOf("到手价：¥680", "活动价：680元", "价格：680", "售价￥680", "现价：￥680")
        for ((i, text) in values.withIndex()) {
            val one = line(text, top = 360 + i * 160)
            val c = PriceSemanticClassifier.classify(listOf(one)).single()
            cache.put(outcome(c.value, c.rawText), c.line, "settings-v1", 1000)
            val hit = cache.lookup(c, "settings-v1", 1100)
            assertTrue("should hit: " + text, hit.hit)
            assertEquals(680.0, hit.entry!!.price, 0.0)
        }
    }

    @Test fun cacheKeyRequiresSameAmountRoleAndLocation() {
        val cache = VerifiedPriceCache(ttlMs = 3000)
        val originalLine = line("到手价：¥680", top = 420)
        cache.put(outcome(680.0, "到手价：¥680"), SemanticPriceLine(originalLine.text, originalLine.bounds), "v1", 1000)
        val same = PriceSemanticClassifier.classify(listOf(originalLine)).single()
        assertTrue(cache.lookup(same, "v1", 1200).hit)
        val moved = same.copy(line = same.line.copy(bounds = Bounds(130, 620, 650, 692)))
        assertEquals(CacheRejectReason.MISS, cache.lookup(moved, "v1", 1200).reason)
        val otherRole = same.copy(line = same.line.copy(text = "运费：¥680"))
        assertEquals(CacheRejectReason.MISS, cache.lookup(otherRole, "v1", 1200).reason)
        val otherValue = same.copy(value = 681.0)
        assertEquals(CacheRejectReason.MISS, cache.lookup(otherValue, "v1", 1200).reason)
    }

    @Test fun cacheExpiresAndDoesNotSurviveSettingsChange() {
        val cache = VerifiedPriceCache(ttlMs = 3000)
        val one = line("到手价：¥680")
        val candidate = PriceSemanticClassifier.classify(listOf(one)).single()
        cache.put(outcome(), candidate.line, "salary:12000:22:8:v1", 1000)
        assertTrue(cache.lookup(candidate, "salary:12000:22:8:v1", 1200).hit)
        assertEquals(CacheRejectReason.MISS, cache.lookup(candidate, "salary:10000:22:8:v2", 1200).reason)
        assertTrue(cache.lookup(candidate, "salary:12000:22:8:v1", 3999).hit)
        assertEquals(CacheRejectReason.STALE, cache.lookup(candidate, "salary:12000:22:8:v1", 4001).reason)
        assertEquals(CacheRejectReason.MISS, cache.lookup(candidate, "salary:12000:22:8:v1", 4002).reason)
    }

    @Test fun nonPriceOutcomesAndWeakNumbersNeverEnterOrHit() {
        val cache = VerifiedPriceCache(ttlMs = 5000)
        val one = line("到手价：¥680")
        val candidate = PriceSemanticClassifier.classify(listOf(one)).single()
        cache.put(PriceOutcome(PriceOutcomeType.UNCERTAIN, rawText = "¥680 / ¥699"), candidate.line, "v1", 1000)
        cache.put(PriceOutcome(PriceOutcomeType.NO_PRICE, rawText = "680"), candidate.line, "v1", 1000)
        assertFalse(cache.lookup(candidate, "v1", 1200).hit)
        assertEquals(0, cache.size())
        val weak = candidate.copy(strong = false)
        assertEquals(CacheRejectReason.NOT_STRONG, cache.lookup(weak, "v1", 1200).reason)
    }

    @Test fun boundedCacheDropsOldestEntryOnly() {
        val cache = VerifiedPriceCache(ttlMs = 5000, maxEntries = 2)
        val a = PriceSemanticClassifier.classify(listOf(line("到手价：¥680", top = 300))).single()
        val b = PriceSemanticClassifier.classify(listOf(line("活动价：¥100", top = 500))).single()
        val c = PriceSemanticClassifier.classify(listOf(line("现价：¥199", top = 700))).single()
        cache.put(outcome(680.0, "¥680"), a.line, "v1", 1000)
        cache.put(outcome(100.0, "¥100"), b.line, "v1", 1100)
        assertTrue(cache.lookup(a, "v1", 1200).hit)
        cache.put(outcome(199.0, "¥199"), c.line, "v1", 1300)
        assertFalse(cache.lookup(a, "v1", 1400).hit)
        assertTrue(cache.lookup(b, "v1", 1400).hit)
        assertTrue(cache.lookup(c, "v1", 1400).hit)
        assertEquals(2, cache.size())
    }
}
