package com.timeprice.app.domain.parser

import com.timeprice.app.recognition.OcrEngine
import com.timeprice.app.recognition.OcrLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VerifiedPriceProbeTest {
    private fun line(text: String, top: Int = 420, left: Int = 100, right: Int = 620, h: Int = 68) =
        OcrLine(text, Bounds(left, top, right, top + h), emptyList())

    private fun semantic(text: String, top: Int = 420): SemanticPrice {
        val candidate = PriceSemanticClassifier.classify(listOf(line(text, top))).first()
        assertTrue("expected strong semantic price for " + text, candidate.strong)
        return candidate
    }

    @Test fun sameVisibleSaleLineAmountAndLabelMatches() {
        val known = semantic("到手价：¥680")
        val observed = listOf(line("原价：¥1280", 350), line("到手价：¥680", 420), line("已售3000+", 520))
        val matched = VerifiedPriceProbe.match(known, observed)
        assertNotNull(matched)
        assertEquals(680.0, matched!!.value, 0.0)
    }

    @Test fun changedValueOrLabelNeverMatchesEvenIfAmountIsSame() {
        val known = semantic("到手价：¥680")
        assertNull(VerifiedPriceProbe.match(known, listOf(line("到手价：¥1080", 424))))
        assertNull(VerifiedPriceProbe.match(known, listOf(line("原价：¥680", 420))))
        assertNull(VerifiedPriceProbe.match(known, listOf(line("到手价：¥68.0", 420))))
        assertNull(VerifiedPriceProbe.match(known, listOf(line("680", 420))))
        assertNull(VerifiedPriceProbe.match(known, listOf(line("活动价：¥680", 420))))
    }

    @Test fun bareNumbersAndNegativeAmountsAreNeverStrongCandidates() {
        val rejected = listOf(
            "680", "¥680", "680元",
            "原价¥680", "原价：¥1280", "划线价￥880", "日常价¥890",
            "运费：¥12", "优惠券：满100元减20元", "满300减50", "减680元",
            "已售680", "月销680", "优惠¥50", "预估优惠50元", "补贴后¥680",
            "680元押金", "月供680元", "优惠金额¥20"
        )
        for (text in rejected) {
            assertTrue("must reject low-latency candidate: " + text,
                PriceSemanticClassifier.classify(listOf(line(text))).none { it.strong })
        }
    }

    @Test fun explicitSaleLabelsRemainEligibleWithOriginalOrCouponInSameLine() {
        val accepted = mapOf(
            "到手价：¥680" to 680.0,
            "活动价：680元" to 680.0,
            "现价 ¥1,299.90" to 1299.9,
            "优惠价¥680" to 680.0,
            "会员优惠价¥168" to 168.0,
            "券后价¥680" to 680.0,
            "券后680元" to 680.0,
            "原价¥800 到手价¥680" to 680.0,
            "原价6,800 优惠价¥680.00" to 680.0,
            "到手价¥680 优惠券¥50" to 680.0,
            "运费¥12 到手价¥680" to 680.0,
            "满300减50 到手价¥680" to 680.0
        )
        for ((text, amount) in accepted) {
            val strong = PriceSemanticClassifier.classify(listOf(line(text))).filter { it.strong }
            assertEquals("only foreground price may enter cache: " + text, listOf(amount), strong.map { it.value })
        }
    }

    @Test fun onlyAStrongSingleCandidateInCropIsReused() {
        val known = semantic("到手价：¥680")
        val original = line("原价：¥1280", 350)
        assertEquals(680.0, VerifiedPriceProbe.match(known, listOf(line("到手价：¥680"), original))!!.value, 0.0)
        assertNull(VerifiedPriceProbe.match(known, listOf(line("到手价：¥680"), line("活动价：¥699", 530))))
        assertNull(VerifiedPriceProbe.match(known.copy(strong = false), listOf(line("到手价：¥680"))))
    }

    @Test fun regionVerifiedHitIsBoundToAmountTextPositionSettingsAndTtl() {
        val cache = VerifiedPriceCache(ttlMs = 3000)
        val evaluator = TrustedPriceEvaluator(cache, PriceParser, 1080, 2400)
        val full = listOf(line("静音保温杯", 100), line("到手价：¥680", 420), line("已售3000+", 520))
        val first = evaluator.evaluate(full, "frame-old", "s1", 1000)
        assertFalse(first.fromCache)
        val saved = evaluator.remember(first.outcome, full, "frame-old", "s1", 1000)
        assertNotNull(saved)
        // A status-bar ticker can alter the global frame hash. The fast path
        // still requires OCR of the same visible semantic line and exact bounds.
        val reused = evaluator.reuseConfirmed(saved!!, "frame-new", "s1", 1200)
        assertEquals(680.0, reused!!.outcome.price!!, 0.0)
        assertNull(evaluator.reuseConfirmed(saved, "frame-new", "s2", 1200))
        val moved = saved.copy(line = saved.line.copy(bounds = Bounds(100, 620, 620, 688)))
        assertNull(evaluator.reuseConfirmed(moved, "frame-new", "s1", 1200))
        assertNull(evaluator.reuseConfirmed(saved.copy(value = 681.0), "frame-new", "s1", 1200))
        assertNull(evaluator.reuseConfirmed(saved.copy(strong = false), "frame-new", "s1", 1200))
        val unrefreshed = TrustedPriceEvaluator(VerifiedPriceCache(ttlMs = 3000), PriceParser, 1080, 2400)
        val baseline = unrefreshed.remember(first.outcome, full, "frame-old", "s1", 1000)!!
        assertNull(unrefreshed.reuseConfirmed(baseline, "frame-new", "s1", 4001))
    }

    @Test fun regionCropCoordinatesMapBackToOriginalFrame() {
        val original = Bounds(300, 250, 860, 330)
        val region = OcrEngine.expandedRegion(1280, 800, original)
        assertTrue(region.left in 0 until original.left)
        assertTrue(region.top in 0 until original.top)
        assertTrue(region.right in original.right..1280)
        assertTrue(region.bottom in original.bottom..800)
        val amount = OcrLine("¥680", Bounds(340 - region.left, 280 - region.top, 480 - region.left, 318 - region.top), emptyList())
        val restored = OcrEngine.mergeOverlappingLines(listOf(amount), region)
        assertEquals(Bounds(340, 280, 480, 318), restored.single().bounds)
    }

    @Test fun sameBaselineSplitFragmentsMergeWithoutLosingNearbyOriginalPrice() {
        val region = Bounds(100, 340, 790, 602)
        fun cropped(text: String, l: Int, r: Int, top: Int) = OcrLine(text, Bounds(l - region.left, top - region.top, r - region.left, top + 40 - region.top), emptyList())
        val split = listOf(cropped("到手价", 420, 500, 420), cropped("¥680", 504, 560, 422))
        val merged = OcrEngine.mergeOverlappingLines(split, region)
        assertEquals(1, merged.size)
        assertEquals("到手价¥680", merged.single().text)
        assertEquals(680.0, PriceSemanticClassifier.classify(merged).single { it.strong }.value, 0.0)
        val lines = listOf(cropped("原价:¥1280", 180, 400, 430), cropped("到手价:¥680", 520, 740, 424))
        val restored = OcrEngine.mergeOverlappingLines(lines, region)
        assertEquals(2, restored.size)
        assertEquals(Bounds(180, 430, 400, 470), restored.single { it.text.contains("1280") }.bounds)
        assertEquals(Bounds(520, 424, 740, 464), restored.single { it.text.contains("680") }.bounds)
    }

    @Test fun fullFrameContextRestoresOnlyWhenWholeContextRemainsUnambiguous() {
        val full = listOf(
            OcrLine("原价：¥1280", Bounds(80, 420, 360, 460), emptyList()),
            OcrLine("到手价：¥680", Bounds(380, 420, 760, 460), emptyList()),
            OcrLine("已售 3000+", Bounds(380, 510, 650, 548), emptyList())
        )
        val confirms: (List<OcrLine>) -> Boolean = { lines ->
            PriceSemanticClassifier.classify(lines).filter { it.strong }.size == 1
        }
        val restored = OcrEngine.restoreContext(full, confirms)
        assertNotNull(restored)
        assertTrue(restored!!.any { it.text.contains("1280") })
        assertTrue(restored.any { it.text.contains("680") })
        val conflicting = full + OcrLine("活动价：¥699", Bounds(380, 330, 760, 370), emptyList())
        assertNull(OcrEngine.restoreContext(conflicting, confirms))
    }
}
