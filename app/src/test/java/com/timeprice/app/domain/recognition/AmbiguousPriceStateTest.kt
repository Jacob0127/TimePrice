package com.timeprice.app.domain.recognition

import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.OcrBlock
import com.timeprice.app.domain.parser.PriceDecision
import com.timeprice.app.domain.parser.PriceOutcomeType
import com.timeprice.app.domain.parser.PriceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbiguousPriceStateTest {
    private val blocks = listOf(
        OcrBlock("活动价：¥199", Bounds(170, 360, 480, 434)),
        OcrBlock("会员价：¥168", Bounds(170, 460, 480, 534)),
        OcrBlock("原价：¥299", Bounds(170, 560, 420, 610))
    )

    @Test fun disagreementBecomesFormalAmbiguousDecisionWithCandidatesAndPositions() {
        val input = listOf(OcrBlock("商品名称：静音保温杯", Bounds(100, 120, 600, 170))) + blocks
        val outcome = PriceParser.parse(input, 800, 1280)
        assertEquals(PriceOutcomeType.UNCERTAIN, outcome.type)
        assertEquals(PriceDecision.AMBIGUOUS, outcome.decision)
        assertTrue(outcome.isAmbiguous)
        assertNull(outcome.price)
        assertEquals(listOf(199.0, 168.0), outcome.ambiguousCandidates.map { it.value })
        assertEquals(listOf("活动价", "会员价"), outcome.ambiguousCandidates.map { it.label })
        assertTrue(outcome.ambiguousCandidates.all { it.bounds != null })
        assertFalse(outcome.ambiguousCandidates.any { it.value == 299.0 })
    }

    @Test fun statusDetailListsEachCandidateAndTheReasonToChooseNone() {
        val outcome = PriceParser.parse(blocks, 800, 1280)
        val presentation = StatusPresentationPolicy.conflict(outcome.ambiguousCandidates, outcome.reason)
        assertEquals(LiveRecognitionState.AMBIGUOUS, presentation.state)
        assertEquals("多个价格待确认", presentation.label)
        assertEquals("检测到活动价 ¥199、会员价 ¥168，无法确定实付价", presentation.detail)
        assertEquals(StatusTone.WARNING, presentation.tone)
        assertEquals("多个价格待确认", StatusPresentationPolicy.notificationText(presentation))
        assertTrue(outcome.reason.contains("多个"))
        assertTrue(outcome.reason.contains("活动价 ¥199、会员价 ¥168"))
    }

    @Test fun singleClearPriceAfterAmbiguityIsNoLongerAmbiguous() {
        val recovered = PriceParser.parse(
            listOf(OcrBlock("到手价：¥100", Bounds(170, 360, 480, 434))), 800, 1280
        )
        assertEquals(PriceDecision.CONFIRMED, recovered.decision)
        assertEquals(100.0, recovered.price ?: 0.0, 0.0)
        assertTrue(recovered.ambiguousCandidates.isEmpty())
    }

    @Test fun m3SeparatedLabelAndAmountRowsBecomeLabeledCandidates() {
        val splitRows = listOf(
            OcrBlock("活动价：", Bounds(498, 245, 746, 320)),
            OcrBlock("￥199", Bounds(556, 341, 721, 404)),
            OcrBlock("会员价：", Bounds(493, 449, 750, 531)),
            OcrBlock("￥168", Bounds(554, 552, 725, 618)),
            OcrBlock("原价：￥299", Bounds(431, 671, 617, 711))
        )
        val outcome = PriceParser.parse(splitRows, 1280, 800)
        assertEquals(PriceOutcomeType.UNCERTAIN, outcome.type)
        assertEquals(PriceDecision.AMBIGUOUS, outcome.decision)
        assertEquals(listOf(199.0, 168.0), outcome.ambiguousCandidates.map { it.value })
        assertEquals(listOf("活动价", "会员价"), outcome.ambiguousCandidates.map { it.label })
    }

    @Test fun twoStrongPositiveLabelsStayAmbiguousEvenWhenLayoutBonusesCreateScoreGap() {
        val blocks = listOf(
            OcrBlock("商品名称：静音保温杯", Bounds(100, 100, 800, 150)),
            OcrBlock("活动价：", Bounds(300, 200, 500, 255)),
            OcrBlock("¥199", Bounds(300, 265, 460, 325)),
            OcrBlock("会员价：", Bounds(1170, 400, 1279, 455)),
            OcrBlock("¥168", Bounds(1200, 470, 1280, 530))
        )
        val outcome = PriceParser.parse(blocks, 1280, 800)
        assertEquals(PriceOutcomeType.UNCERTAIN, outcome.type)
        assertEquals(PriceDecision.AMBIGUOUS, outcome.decision)
        assertEquals(setOf(199.0, 168.0), outcome.ambiguousCandidates.map { it.value }.toSet())
        assertEquals(setOf("活动价", "会员价"), outcome.ambiguousCandidates.map { it.label }.toSet())
    }

    @Test fun serviceWithdrawsCoverAndSkipsCalculationOrHistoryOnAmbiguity() {
        val service = java.io.File("src/main/java/com/timeprice/app/service/ScreenCaptureService.kt").readText()
        val ambiguousHandler = service.indexOf("if (outcome.isAmbiguous)")
        val calculation = service.indexOf("val calculation = WorkTimeCalculator.calculate(price, settings)", ambiguousHandler)
        assertTrue(ambiguousHandler > 0 && calculation > ambiguousHandler)
        val branch = service.substring(ambiguousHandler, calculation)
        assertTrue(branch.contains("clearActivePrice()"))
        assertTrue(branch.contains("overlay.showUnknown()"))
        assertTrue(branch.contains("activePrice = null"))
        assertTrue(branch.contains("activeWorkMinutes = null"))
        assertTrue(branch.contains("return"))
        assertFalse(branch.contains("addHistory"))
        assertTrue(branch.contains("StatusPresentationPolicy.conflict(outcome.ambiguousCandidates"))
    }

    @Test fun statusBallConflictTapExpandsCandidatesInsteadOfOpeningHome() {
        val source = java.io.File("src/main/java/com/timeprice/app/service/StatusBallController.kt").readText()
        assertTrue(source.contains("currentPresentation.state == LiveRecognitionState.AMBIGUOUS"))
        assertTrue(source.contains("expanded = !expanded"))
        assertTrue(source.contains("detailText.maxLines = 5"))
        assertTrue(source.contains("点按展开候选和原因"))
    }
}
