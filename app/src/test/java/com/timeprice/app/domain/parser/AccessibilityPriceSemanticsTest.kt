package com.timeprice.app.domain.parser

import com.timeprice.app.domain.overlay.LivePricePolicy
import com.timeprice.app.recognition.OcrLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityPriceSemanticsTest {
    private fun block(text: String, left: Int, top: Int, right: Int, bottom: Int = top + 58) =
        OcrBlock(text, Bounds(left, top, right, bottom))

    @Test fun splitLabelAndLowAmountAssembleAndNegativeOriginalIsExcluded() {
        val raw = listOf(
            block("原价：", 120, 300, 220),
            block("¥680", 230, 300, 350),
            block("到手价：", 120, 430, 240),
            block("¥100", 250, 430, 370)
        )
        val assembled = AccessibilityPriceLineAssembler.assemble(raw)
        assertEquals(listOf("原价：¥680", "到手价：¥100"), assembled.map { it.text })
        val outcome = PriceParser.parse(assembled, 800, 1280)
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals(100.0, outcome.price ?: 0.0, 0.0)
    }

    @Test fun splitCurrencyAndNumericSiblingsAssembleInsideLabelContext() {
        val raw = listOf(
            block("到手价：", 150, 420, 270),
            block("¥", 278, 424, 302),
            block("100", 304, 424, 390)
        )
        val assembled = AccessibilityPriceLineAssembler.assemble(raw)
        assertEquals(listOf("到手价：¥100"), assembled.map { it.text })
        assertEquals(100.0, PriceParser.parse(assembled, 800, 1280).price ?: 0.0, 0.0)
    }

    @Test fun splitSaleLabelsOnOneRowRemainTwoSemanticCandidates() {
        val raw = listOf(
            block("活动价：", 80, 400, 200),
            block("¥199", 208, 400, 328),
            block("会员价：", 380, 400, 500),
            block("¥168", 508, 400, 630),
            block("原价：", 200, 500, 320),
            block("¥299", 330, 500, 450)
        )
        val assembled = AccessibilityPriceLineAssembler.assemble(raw)
        assertEquals(listOf("活动价：¥199", "会员价：¥168", "原价：¥299"), assembled.map { it.text })
        assertEquals(PriceOutcomeType.UNCERTAIN, PriceParser.parse(assembled, 800, 1280).type)
    }

    @Test fun distantLabelIsNeverAttachedToAnUnrelatedAmount() {
        val raw = listOf(
            block("到手价：", 20, 400, 140),
            block("¥100", 610, 400, 730)
        )
        val assembled = AccessibilityPriceLineAssembler.assemble(raw)
        assertEquals(listOf("¥100"), assembled.map { it.text })
        assertFalse(assembled.any { it.text.contains("到手价") })
    }

    @Test fun bareNumbersAloneNeverBecomeAccessibilityPrices() {
        val assembled = AccessibilityPriceLineAssembler.assemble(
            listOf(block("100", 250, 430, 370), block("680", 250, 520, 370))
        )
        assertTrue(assembled.isEmpty())
        assertEquals(PriceOutcomeType.NO_PRICE, PriceParser.parse(assembled, 800, 1280).type)
    }

    @Test fun confirmedPriceChangeAlwaysRequiresExposedFrameRemeasurement() {
        assertTrue(LivePricePolicy.needsAccessibilityRemeasure(680.0, 100.0))
        assertTrue(LivePricePolicy.needsAccessibilityRemeasure(100.0, 680.0))
        assertTrue(LivePricePolicy.needsAccessibilityRemeasure(680.0, 1999.0))
        assertTrue(LivePricePolicy.needsAccessibilityRemeasure(null, 100.0))
        assertFalse(LivePricePolicy.needsAccessibilityRemeasure(100.0, 100.0))
    }

    @Test fun tightProbeWithOnlyCurrencyAmountCannotHitStrongCache() {
        val full = OcrLine("到手价：¥100", Bounds(170, 240, 630, 315), emptyList())
        val strong = PriceSemanticClassifier.classify(listOf(full)).single { it.strong }
        assertNull(VerifiedPriceProbe.match(strong, listOf(OcrLine("¥100", Bounds(462, 240, 630, 315), emptyList()))))
        assertNull(VerifiedPriceProbe.match(strong, listOf(OcrLine("100", Bounds(510, 240, 630, 315), emptyList()))))
    }

    @Test fun serviceProbesFullSemanticLineAndWithdrawsOldCoverBeforeRemeasure() {
        val source = java.io.File("src/main/java/com/timeprice/app/service/ScreenCaptureService.kt").readText()
        assertTrue(source.contains("val semanticLine = known.line.bounds"))
        assertTrue(source.contains("recognizeLinesInRegion(bitmap, probeRegion)"))
        assertTrue(source.contains("needsAccessibilityRemeasure(previous.price, price)"))
        val remeasure = source.substringAfter("val canKeepSameAnchor =").substringBefore("if (fromAccessibility) lastAccessibilityLine")
        assertTrue(remeasure.contains("clearActivePrice()"))
        assertTrue(remeasure.contains("overlay.showSearching()"))
        val reader = java.io.File("src/main/java/com/timeprice/app/recognition/PriceAccessibilityReader.kt").readText()
        assertTrue(reader.contains("AccessibilityPriceLineAssembler.assemble(raw)"))
        assertTrue(reader.contains("DEFAULT_MAX_AGE_MS = 2500L"))
        assertTrue(reader.contains("AccessibilitySnapshotPolicy.isFresh(attachedAt, s.at, System.currentTimeMillis(), maxAgeMs)"))
    }
}
