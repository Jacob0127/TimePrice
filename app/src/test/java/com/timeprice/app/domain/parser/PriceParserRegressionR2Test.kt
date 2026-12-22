package com.timeprice.app.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** R2 independent extended-boundary regressions. */
class PriceParserRegressionR2Test {
    private fun block(text: String, top: Int = 700) = OcrBlock(text, Bounds(100, top, 900, top + 70))

    private fun parse(vararg texts: String): PriceOutcome =
        PriceParser.parse(texts.map { block(it) }, 1080, 2400)

    private fun assertNoPositive(text: String) {
        val outcome = parse(text)
        assertTrue("must not be a sale price: " + text + " => " + outcome.type + ":" + outcome.price, outcome.type != PriceOutcomeType.PRICE)
        assertNull("must not expose amount: " + text, outcome.price)
    }

    private fun assertPrice(expected: Double, text: String) {
        val outcome = parse(text)
        assertEquals("wrong outcome: " + text + " => " + outcome.type + ":" + outcome.price, PriceOutcomeType.PRICE, outcome.type)
        assertEquals("wrong price: " + text, expected, outcome.price ?: -1.0, 0.000001)
    }

    @Test
    fun discountMorphologyIsRejectedAsWholeAmount() {
        listOf(
            "优惠了680元",
            "优惠金额680元",
            "减免680元",
            "优惠了¥680",
            "优惠金额¥680",
            "优惠额度680元",
            "优惠力度680元",
            "优惠幅度680元",
            "优惠掉了680元",
            "优惠去了680元",
            "减免了680元",
            "减免金额680元",
            "减免额度680元",
            "减了680元",
            "减掉680元",
            "降价了680元",
            "优惠券金额680元",
            "优惠金额为680元"
        ).forEach(::assertNoPositive)
    }

    @Test
    fun legitimateSalePriceVocabularyIsPreserved() {
        mapOf(
            "优惠价¥199" to 199.0,
            "优惠价680元" to 680.0,
            "优惠价为680元" to 680.0,
            "券后价¥199.90" to 199.9,
            "券后680元" to 680.0,
            "活动价¥699" to 699.0,
            "到手价¥680" to 680.0,
            "到手价只需680元" to 680.0,
            "活动价仅需680元" to 680.0,
            "优惠价只需680元" to 680.0
        ).forEach { (text, expected) -> assertPrice(expected, text) }
    }

    @Test
    fun laterDiscountAmountDoesNotEraseEarlierPositivePrice() {
        assertPrice(680.0, "¥680 优惠了50元")
        assertPrice(680.0, "到手价¥680 优惠金额¥50")
        assertPrice(699.0, "活动价¥699 减免¥50")
        assertPrice(680.0, "原价¥800 优惠价¥680")
        assertPrice(680.0, "原价¥800 优惠券金额¥50 到手价¥680")
    }

    @Test
    fun originalAndReferenceLabelsWithQualifiersAreExcluded() {
        val labels = listOf("原价", "划线价", "市场价", "专柜价", "吊牌价", "参考价", "参考价格")
        val qualifiers = listOf("只需", "只要", "仅需", "低至", "仅售", "约")
        labels.forEach { label ->
            qualifiers.forEach { qualifier ->
                assertNoPositive(label + qualifier + "680元")
                assertNoPositive(label + qualifier + " ¥680")
            }
        }
    }

    @Test
    fun originalWithQualifierDoesNotPoisonSeparateDealPrice() {
        assertPrice(680.0, "原价只需800元 到手价680元")
        assertPrice(680.0, "划线价低至900元 活动价¥680")
        val twoBlocks = parse("原价只需800元", "到手价¥680")
        assertEquals(PriceOutcomeType.PRICE, twoBlocks.type)
        assertEquals(680.0, twoBlocks.price ?: -1.0, 0.0)
    }

    @Test
    fun asciiCommaAsPunctuationDoesNotInvalidatePrecedingPrice() {
        assertPrice(680.0, "到手价¥680, 运费¥12")
        assertPrice(699.0, "活动价¥699, 包邮")
        assertPrice(680.0, "¥680, 优惠券¥50")
        assertPrice(680.0, "¥680, 运费¥12")
        assertPrice(680.0, "到手价¥680,运费¥12")
        assertPrice(680.0, "¥680,包邮")
        assertPrice(680.0, "¥680,")
        assertPrice(12.34, "¥12.34, 运费¥12")
        assertPrice(680.0, "680元, 包邮")
    }

    @Test
    fun commaFollowedByDigitsStillUsesStrictThousandsGrouping() {
        listOf(
            "¥1,23",
            "¥12,34元",
            "¥680,12",
            "¥680,1234",
            "¥1,234,56",
            "¥1,23,456",
            "¥12,34.56",
            "¥1234,567.89"
        ).forEach(::assertNoPositive)
    }

    @Test
    fun validGroupedAmountsRemainAcceptedWithAndWithoutPunctuation() {
        mapOf(
            "¥1,234" to 1234.0,
            "¥12,345" to 12345.0,
            "¥123,456" to 123456.0,
            "¥1,234.56" to 1234.56,
            "¥1,234,567.89" to 1234567.89,
            "¥680,000" to 680000.0,
            "¥1,234.56, 包邮" to 1234.56,
            "到手价¥1,234.56, 运费¥12" to 1234.56
        ).forEach { (text, expected) -> assertPrice(expected, text) }
    }

    @Test
    fun commaSeparatedPositivePricesStillRequireDebounceEvidenceAndConflictRules() {
        val outcome = parse("¥680, ¥699")
        assertEquals(PriceOutcomeType.UNCERTAIN, outcome.type)
        assertNull(outcome.price)
    }
}
