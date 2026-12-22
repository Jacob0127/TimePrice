package com.timeprice.app.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression cases from independent review R1 (BUG-F-001..003). */
class PriceParserRegressionR1Test {
    private fun block(text: String) = OcrBlock(text, Bounds(100, 700, 800, 770))

    private fun parse(text: String) = PriceParser.parse(listOf(block(text)), 1080, 2400)

    @Test
    fun validPriceSurvivesIndependentNegativeAmountsOrTextInSameOcrBlock() {
        val cases = listOf(
            "¥680 运费¥12 优惠券¥50",
            "到手价¥680 运费¥12",
            "¥680 已售1000+",
            "¥680 优惠券¥50",
            "¥680 领券",
            "¥680 满300减50",
            "¥680 包邮",
            "¥680运费¥12优惠券¥50",
            "到手价 ¥680 运费 ¥12 优惠券 ¥50",
            "活动价¥680 领券 立减¥20"
        )
        cases.forEach { text ->
            val outcome = parse(text)
            assertEquals("should keep the actual sale price: " + text, PriceOutcomeType.PRICE, outcome.type)
            assertEquals("wrong price: " + text, 680.0, outcome.price ?: -1.0, 0.0)
        }
    }

    @Test
    fun rawTwoCandidateBlockKeepsOnlyPositivePrice() {
        val outcome = parse("原价¥800 到手价¥680 运费¥12 优惠券¥50")
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals(680.0, outcome.price ?: -1.0, 0.0)
        assertEquals("到手价¥680", outcome.rawText)
    }

    @Test
    fun negativeSignAndDiscountLanguageNeverProducePositivePrice() {
        val cases = listOf(
            "-¥50",
            "-￥50",
            "优惠 -¥50",
            "-680元",
            "省680元",
            "优惠680元",
            "立减680元",
            "立省￥50",
            "优惠券 ¥50",
            "优惠券¥50",
            "返现680元",
            "满300元减50元"
        )
        cases.forEach { text ->
            val outcome = parse(text)
            assertTrue("discount must not become sale price: " + text + " => " + outcome.type, outcome.type != PriceOutcomeType.PRICE)
            assertNull("discount must not expose a price: " + text, outcome.price)
        }
    }

    @Test
    fun tokensWithExtraDecimalsOrMalformedGroupingAreRejectedWhole() {
        val invalid = listOf(
            "¥12.345",
            "¥12.999",
            "¥1,23",
            "¥680.000",
            "到手价¥12.345",
            "活动价：￥680.000",
            "12.345元",
            "680.000元",
            "¥1,23.45",
            "¥12,34,567",
            "¥12,3456"
        )
        invalid.forEach { text ->
            val outcome = parse(text)
            assertTrue("malformed amount must be rejected: " + text + " => " + outcome.type, outcome.type != PriceOutcomeType.PRICE)
            assertNull("must not retain a truncated prefix: " + text, outcome.price)
        }
    }

    @Test
    fun malformedOrDiscountAmountsAlsoCannotBorrowAnotherClauseAsValidPrice() {
        val cases = listOf(
            "¥12.345 运费¥8",
            "¥99.999 优惠券¥5",
            "¥1,23 满300减50",
            "-¥50 优惠券¥5",
            "¥680.000 领券"
        )
        cases.forEach { text ->
            val outcome = parse(text)
            assertTrue("unexpected positive price: " + text + " => " + outcome.type + ":" + outcome.price, outcome.type != PriceOutcomeType.PRICE)
            assertNull(outcome.price)
        }
    }

    @Test
    fun validBoundariesAndClassicSaleFormsRemainAccepted() {
        mapOf(
            "¥12.34" to 12.34,
            "¥12.99" to 12.99,
            "¥1,234" to 1234.0,
            "¥680.00" to 680.0,
            "¥1,234.56" to 1234.56,
            "￥ 680 元" to 680.0,
            "到手价 ¥680" to 680.0,
            "活动价:¥699" to 699.0,
            "券后价：¥199.90" to 199.9
        ).forEach { (text, expected) ->
            val outcome = parse(text)
            assertEquals("positive form regressed: " + text, PriceOutcomeType.PRICE, outcome.type)
            assertEquals(expected, outcome.price ?: -1.0, 0.00001)
        }
    }

    @Test
    fun discountSignAfterExplicitPriceDoesNotEraseActualPrice() {
        // The sign belongs to a later coupon amount, not the earlier sale price.
        val outcome = parse("¥680 立减 -¥50")
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals(680.0, outcome.price ?: -1.0, 0.0)
    }
}
