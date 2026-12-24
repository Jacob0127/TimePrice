package com.timeprice.app.domain.overlay

import com.timeprice.app.domain.parser.AmbiguityObservation
import com.timeprice.app.domain.parser.AmbiguousPriceConfirmationTracker
import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.OcrBlock
import com.timeprice.app.domain.parser.PriceCandidate
import com.timeprice.app.domain.parser.PriceOutcome
import com.timeprice.app.domain.parser.PriceOutcomeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineVisualMatchingTest {
    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun darkOnWhiteStyle(inkHeight: Int = 55): PriceVisualStyle = PriceVisualStyle(
        foregroundArgb = argb(12, 24, 29),
        backgroundArgb = argb(255, 255, 255),
        backgroundKind = PriceBackgroundKind.SOLID,
        textSizePx = inkHeight / 0.72f,
        inkHeightPx = inkHeight,
        baselineOffsetPx = 60f,
        fontWeight = PriceFontWeight.BOLD,
        fontWidth = PriceFontWidth.NORMAL,
        fontFamily = "sans-serif",
        confidence = 1f
    )

    @Test fun m3Normal680WithRightSideRoomKeepsFullUnitsAtNinetyPercentInk() {
        val style = darkOnWhiteStyle(55)
        val anchor = Bounds(557, 346, 721, 412)
        val vertical = CoverLayout.bounds(anchor, 1280, 800, 3, 3)!!
        val preferred = InlineTextLayoutPolicy.preferredTextSizePx(style, vertical.height.toFloat())
        assertEquals(55f, preferred, 0.05f)
        val cover = InlineTextLayoutPolicy.coverBounds(
            anchor = anchor,
            verticalCover = vertical,
            rowSpace = InlineRowSpace(leftExtraPx = 0, rightExtraPx = 150),
            fullDisplayText = "38时53分",
            preferredSizePx = preferred
        )
        assertTrue("right side should absorb all extra width", cover.width >= 236)
        assertEquals(anchor.left, cover.left)
        val plan = InlineTextLayoutPolicy.choose(
            fullText = "38时53分",
            alternateText = "38:53",
            preferredSizePx = preferred,
            maxWidthPx = cover.width - 1f,
            maxHeightPx = cover.height.toFloat(),
            minReadablePx = 32f
        )
        assertEquals(InlineTimeForm.FULL_UNITS, plan.form)
        assertEquals("38时53分", plan.text)
        assertTrue(plan.fitted.horizontalScale == 1f)
        assertTrue("predicted ink ratio=${plan.predictedInkHeightPx / 55f}", plan.predictedInkHeightPx >= 55f * 0.895f)
    }

    @Test fun leftOnlyRoomCanAlsoKeepFullUnitsWhenLabelIsAbove() {
        val style = darkOnWhiteStyle(55)
        val anchor = Bounds(557, 346, 721, 412)
        val vertical = CoverLayout.bounds(anchor, 1280, 800, 3, 3)!!
        val preferred = InlineTextLayoutPolicy.preferredTextSizePx(style, vertical.height.toFloat())
        val cover = InlineTextLayoutPolicy.coverBounds(
            anchor, vertical, InlineRowSpace(leftExtraPx = 150, rightExtraPx = 0), "38时53分", preferred
        )
        assertTrue(cover.width >= 236)
        assertEquals(anchor.right, cover.right)
        val plan = InlineTextLayoutPolicy.choose(
            "38时53分", "38:53", preferred, cover.width - 1f, cover.height.toFloat(), 32f
        )
        assertEquals(InlineTimeForm.FULL_UNITS, plan.form)
        assertTrue(plan.predictedInkHeightPx >= 49.2f)
    }

    @Test fun low100RowAlsoReachesTargetInkWithoutChangingFullUnits() {
        val style = darkOnWhiteStyle(55)
        val anchor = Bounds(557, 346, 721, 412)
        val vertical = CoverLayout.bounds(anchor, 1280, 800, 3, 3)!!
        val preferred = InlineTextLayoutPolicy.preferredTextSizePx(style, vertical.height.toFloat())
        val cover = InlineTextLayoutPolicy.coverBounds(
            anchor, vertical, InlineRowSpace(0, 80), "5时43分", preferred
        )
        val plan = InlineTextLayoutPolicy.choose(
            "5时43分", "5:43", preferred, cover.width - 1f, cover.height.toFloat(), 32f
        )
        assertEquals("5时43分", plan.text)
        assertEquals(InlineTimeForm.FULL_UNITS, plan.form)
        assertTrue(plan.predictedInkHeightPx / 55f >= 0.89f)
    }

    @Test fun constrainedBaseBoxUsesDurationStyleColonInsteadOfShrinkingBelowPriceHeight() {
        val style = darkOnWhiteStyle(55)
        val anchor = Bounds(557, 346, 721, 412)
        val vertical = CoverLayout.bounds(anchor, 1280, 800, 3, 3)!!
        val preferred = InlineTextLayoutPolicy.preferredTextSizePx(style, vertical.height.toFloat())
        val plan = InlineTextLayoutPolicy.choose(
            fullText = "38时53分",
            alternateText = CompactWorkTimeFormatter.inlineAlternateDuration(38 * 60 + 53),
            preferredSizePx = preferred,
            maxWidthPx = vertical.width - 1f,
            maxHeightPx = vertical.height.toFloat(),
            minReadablePx = 32f
        )
        assertEquals("38:53", plan.text)
        assertEquals(InlineTimeForm.COLON, plan.form)
        assertTrue("H:MM must still keep at least 80% ink: ${plan.predictedInkHeightPx}", plan.predictedInkHeightPx >= 55f * 0.80f)
        assertEquals("48分", CompactWorkTimeFormatter.inlineAlternateDuration(48))
        assertEquals("10时", CompactWorkTimeFormatter.inlineAlternateDuration(600))
        assertEquals("9:58", CompactWorkTimeFormatter.inlineAlternateDuration(598))
    }

    @Test fun extremelyNarrowPlanKeepsUnitsAndNeverOverflows() {
        val style = darkOnWhiteStyle(55)
        val preferred = InlineTextLayoutPolicy.preferredTextSizePx(style, 30f)
        val plan = InlineTextLayoutPolicy.choose(
            "38时53分", "38:53", preferred, maxWidthPx = 20f, maxHeightPx = 30f, minReadablePx = 12f
        )
        val estimated = InlinePriceTextFitter.widthUnits(plan.text) * plan.fitted.textSizePx * plan.fitted.horizontalScale
        assertTrue("estimated=$estimated plan=$plan", estimated <= 20.01f)
        assertTrue(plan.fitted.textSizePx >= 12f)
        assertEquals(InlineTimeForm.FULL_UNITS, plan.form)
    }

    @Test fun rowAnalyzerExpandsOnlyAcrossMatchingBackgroundAndStopsAtLabelOrNeighbor() {
        val width = 800
        val height = 80
        val pixels = IntArray(width * height) { argb(255, 255, 255) }
        val region = PricePixelRegion(width, height, pixels)
        val anchor = Bounds(300, 10, 464, 76)
        val blockers = listOf(
            Bounds(180, 10, 300, 76), // same-row protected label touching the amount
            Bounds(620, 12, 700, 74)  // adjacent price/control on the right
        )
        val space = InlineRowSpaceAnalyzer.analyze(region, anchor, darkOnWhiteStyle(), blockers, 164)
        assertNotNull(space)
        assertEquals(0, space!!.leftExtraPx)
        assertTrue("right extra=${space.rightExtraPx}", space.rightExtraPx >= 150 && space.rightExtraPx <= 152)

        val bothOpen = InlineRowSpaceAnalyzer.analyze(region, anchor, darkOnWhiteStyle(), emptyList(), 164)!!
        assertEquals(164, bothOpen.leftExtraPx)
        assertEquals(164, bothOpen.rightExtraPx)
        assertNull(InlineRowSpaceAnalyzer.analyze(
            region, anchor, darkOnWhiteStyle().copy(backgroundKind = PriceBackgroundKind.GRADIENT), emptyList(), 164
        ))
        assertNull(InlineRowSpaceAnalyzer.analyze(
            region, anchor, darkOnWhiteStyle().copy(backgroundKind = PriceBackgroundKind.ADAPTIVE_FALLBACK), emptyList(), 164
        ))
    }

    @Test fun paddedCurrencyOnlyLineDoesNotBlockRowButInlineLabelStillProtectsLabelSide() {
        val width = 800
        val height = 90
        val region = PricePixelRegion(width, height, IntArray(width * height) { argb(255, 255, 255) })
        val amount = Bounds(300, 20, 464, 80)
        val paddedAmountLine = OcrBlock("¥680", Bounds(292, 14, 472, 86))
        val currencyOnlyOutcome = PriceOutcome(
            PriceOutcomeType.PRICE,
            price = 680.0,
            rawText = "¥680",
            priceBounds = paddedAmountLine.bounds
        )
        val currencyOnlyBlockers = InlineCoverBlockerPolicy.resolve(
            listOf(OcrBlock("商品名称", Bounds(100, 100, 300, 140)), paddedAmountLine),
            currencyOnlyOutcome,
            amount
        )
        assertTrue(currencyOnlyBlockers.none { it.intersectionArea(amount) > 0 || kotlin.math.abs(it.centerY - amount.centerY) < 20 })
        val currencyOnlySpace = InlineRowSpaceAnalyzer.analyze(
            region, amount, darkOnWhiteStyle(55), currencyOnlyBlockers, 164
        )!!
        assertEquals(164, currencyOnlySpace.leftExtraPx)
        assertEquals(164, currencyOnlySpace.rightExtraPx)

        val inlineLine = OcrBlock("到手价：¥680", Bounds(220, 14, 472, 86))
        val inlineOutcome = PriceOutcome(
            PriceOutcomeType.PRICE,
            price = 680.0,
            rawText = "到手价：¥680",
            priceBounds = inlineLine.bounds
        )
        val inlineBlockers = InlineCoverBlockerPolicy.resolve(listOf(inlineLine), inlineOutcome, amount)
        assertTrue(inlineBlockers.any { it.right == amount.left })
        val inlineSpace = InlineRowSpaceAnalyzer.analyze(region, amount, darkOnWhiteStyle(55), inlineBlockers, 164)!!
        assertEquals(0, inlineSpace.leftExtraPx)
        assertTrue("right side must remain usable", inlineSpace.rightExtraPx >= 160)

        val trailingLine = OcrBlock("到手价：¥680 包邮", Bounds(220, 14, 520, 86))
        val trailingOutcome = inlineOutcome.copy(rawText = "到手价：¥680", priceBounds = trailingLine.bounds)
        val trailingBlockers = InlineCoverBlockerPolicy.resolve(listOf(trailingLine), trailingOutcome, amount)
        assertTrue("real trailing text must still block expansion", trailingBlockers.any { it.left == amount.right })
    }

    @Test fun ambiguousConfirmationSurvivesGenericFrameChurnAndRequiresStableCandidates() {
        fun ambiguous(a: Double, b: Double) = PriceOutcome(
            PriceOutcomeType.UNCERTAIN,
            ambiguousCandidates = listOf(
                PriceCandidate(a, "活动价", "活动价：¥$a", Bounds(10, 20, 100, 80)),
                PriceCandidate(b, "会员价", "会员价：¥$b", Bounds(10, 100, 100, 160))
            )
        )
        val tracker = AmbiguousPriceConfirmationTracker(650L)
        val first = ambiguous(199.0, 168.0)
        assertEquals(AmbiguityObservation.PENDING, tracker.observe(first, 1000L))
        assertEquals(AmbiguityObservation.PENDING, tracker.observe(first, 1300L))
        assertEquals(AmbiguityObservation.PENDING, tracker.observe(first, 1649L))
        assertEquals(AmbiguityObservation.CONFIRMED, tracker.observe(first, 1650L))
        assertEquals(AmbiguityObservation.CONFIRMED, tracker.observe(first, 2000L))

        val changed = ambiguous(209.0, 158.0)
        assertEquals(AmbiguityObservation.PENDING, tracker.observe(changed, 2100L))
        assertEquals(AmbiguityObservation.CONFIRMED, tracker.observe(changed, 2750L))

        val single = PriceOutcome(PriceOutcomeType.PRICE, price = 100.0)
        assertEquals(AmbiguityObservation.HOLD_PRICE, tracker.observe(single, 3000L))
        assertEquals(AmbiguityObservation.HOLD_PRICE, tracker.observe(single, 4200L))
        assertEquals(AmbiguityObservation.NONE, tracker.observe(single, 4251L))
        assertEquals(AmbiguityObservation.PENDING, tracker.observe(first, 4500L))
        // One transient frame cannot clear an already pending ambiguity.
        assertEquals(AmbiguityObservation.HOLD_PRICE, tracker.observe(single, 4600L))
        assertEquals(AmbiguityObservation.PENDING, tracker.observe(first, 4700L))
        assertEquals(AmbiguityObservation.CONFIRMED, tracker.observe(first, 5350L))
    }

    @Test fun serviceUsesDedicatedAmbiguityConfirmationAndFreezesCoverWhileDetailsOpen() {
        val service = java.io.File("src/main/java/com/timeprice/app/service/ScreenCaptureService.kt").readText()
        val overlay = java.io.File("src/main/java/com/timeprice/app/service/OverlayController.kt").readText()
        val tracker = service.indexOf("ambiguousConfirmation.observe(ambiguityEvidence ?: outcome, SystemClock.elapsedRealtime())")
        val generic = service.indexOf("val update = debouncer.submit(outcome)")
        assertTrue(tracker > 0 && generic > tracker)
        assertTrue(service.contains("if (ambiguityObservation == AmbiguityObservation.CONFIRMED)"))
        assertTrue(service.contains("handleCommitted(ambiguityEvidence, blocks, generation)"))
        assertTrue(service.contains("val accessibleAmbiguity = if (accessible != null"))
        val freeze = service.indexOf("if (overlay.isOpaqueCoverAllocated() && overlay.isDetailsExpanded)")
        val mask = service.indexOf("maskOverlay(bitmap, overlayBounds, statusBounds)")
        assertTrue(freeze > 0 && mask > freeze)
        assertTrue(overlay.contains("fun isOpaqueCoverAllocated()"))
        assertTrue(overlay.contains("val isDetailsExpanded: Boolean"))
        assertTrue(overlay.contains("InlineTextLayoutPolicy.coverBounds("))
        assertTrue(overlay.contains("InlineTextLayoutPolicy.choose("))
    }
}
