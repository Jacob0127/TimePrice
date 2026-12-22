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

    @Test
    fun realFixtureOcrLayoutSelectsExplicitProductNameAndKeeps680() {
        val blocks = listOf(
            OcrBlock("时价", Bounds(20, 26, 72, 56)),
            OcrBlock("TIMEPRICE", Bounds(74, 30, 150, 50)),
            OcrBlock("需要工作", Bounds(21, 74, 88, 95)),
            OcrBlock("约9小时52分钟", Bounds(20, 102, 296, 144)),
            OcrBlock("商品价格￥680", Bounds(21, 167, 154, 191)),
            OcrBlock("TIMEPRICE·QAFIXTURE", Bounds(431, 58, 671, 81)),
            OcrBlock("场景A·普通商品", Bounds(429, 88, 627, 121)),
            OcrBlock("商品名称：静音保温杯", Bounds(433, 148, 804, 187)),
            OcrBlock("到手价：", Bounds(492, 245, 749, 323)),
            OcrBlock("暂停", Bounds(145, 283, 186, 309)),
            OcrBlock("关闭", Bounds(338, 283, 378, 309)),
            OcrBlock("¥680", Bounds(554, 346, 725, 412)),
            OcrBlock("QA场景控制", Bounds(431, 478, 535, 502)),
            OcrBlock("普通商品", Bounds(454, 529, 549, 563))
        )
        // The overlay window is masked during real processing; fixture text to its right stays visible.
        val outcome = PriceParser.parse(blocks, 1280, 1920, Bounds(0, 0, 410, 330))
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals(680.0, outcome.price ?: -1.0, 0.0)
        assertEquals("静音保温杯", outcome.productName)
        // M3 fixture screenshots are actually 1280x800 landscape. The explicit
        // title sits ~212px above the price and must still be associated.
        val landscape = PriceParser.parse(blocks, 1280, 800, Bounds(0, 0, 410, 330))
        assertEquals(PriceOutcomeType.PRICE, landscape.type)
        assertEquals(680.0, landscape.price ?: -1.0, 0.0)
        assertEquals("静音保温杯", landscape.productName)
    }

    @Test
    fun promoLabelsCurrencyFragmentsAndUiWordsNeverBecomeProductNames() {
        listOf(
            "到手价:",
            "到手价：",
            "活动价：",
            "会员价：",
            "会员专享价：",
            "VIP价：",
            "券后价",
            "预估到手价",
            "价格：",
            "¥",
            "￥",
            "暂停",
            "换工作日",
            "约9小时52分钟",
            "商品名称："
        ).forEach { label ->
            val outcome = PriceParser.parse(
                listOf(
                    OcrBlock(label, Bounds(100, 690, 700, 740)),
                    OcrBlock("¥680", Bounds(100, 755, 450, 825))
                ),
                1280,
                1920
            )
            assertEquals("price must remain 680 with label " + label, PriceOutcomeType.PRICE, outcome.type)
            assertEquals(680.0, outcome.price ?: -1.0, 0.0)
            assertNull("label was mistaken for product name: " + label, outcome.productName)
        }
    }

    @Test
    fun explicitProductNameWinsOverNearerNoiseAndGenericTitleStillWorksWithoutLabel() {
        val explicitLayout = listOf(
            OcrBlock("活动价：", Bounds(100, 690, 500, 740)),
            OcrBlock("商品名称： 静音保温杯 500ml", Bounds(100, 800, 700, 850)),
            OcrBlock("¥680", Bounds(100, 900, 500, 970))
        )
        val explicit = PriceParser.parse(explicitLayout, 1280, 1920)
        assertEquals(PriceOutcomeType.PRICE, explicit.type)
        assertEquals("静音保温杯 500ml", explicit.productName)

        val generic = PriceParser.parse(
            listOf(
                OcrBlock("轻量缓震通勤跑鞋 男女同款", Bounds(80, 420, 1000, 470)),
                OcrBlock("到手价：¥399", Bounds(100, 700, 550, 770))
            ),
            1080,
            2400
        )
        assertEquals("轻量缓震通勤跑鞋 男女同款", generic.productName)
    }

    @Test
    fun fixtureDEqualActivityAndMemberPricesAreUncertainInsteadOfPicking199() {
        val blocks = listOf(
            OcrBlock("时价", Bounds(19, 26, 72, 56)),
            OcrBlock("TIMEPRICE", Bounds(74, 30, 150, 50)),
            OcrBlock("需要工作", Bounds(20, 73, 89, 97)),
            OcrBlock("约2小时53分钟", Bounds(22, 105, 294, 142)),
            OcrBlock("商品价格￥199", Bounds(21, 167, 154, 191)),
            OcrBlock("TIMEPRICE·QA FIXTURE", Bounds(430, 58, 671, 81)),
            OcrBlock("场景D·价格并列", Bounds(430, 90, 627, 120)),
            OcrBlock("商品名称：静音保温杯", Bounds(433, 148, 804, 187)),
            OcrBlock("活动价：", Bounds(498, 245, 746, 320)),
            OcrBlock("关闭", Bounds(338, 283, 378, 309)),
            OcrBlock("换工作日", Bounds(34, 284, 102, 308)),
            OcrBlock("暂停", Bounds(146, 284, 185, 307)),
            OcrBlock("隐藏", Bounds(242, 284, 281, 307)),
            OcrBlock("￥199", Bounds(556, 341, 721, 404)),
            OcrBlock("会员价：", Bounds(493, 449, 750, 531)),
            OcrBlock("￥168", Bounds(554, 552, 725, 618)),
            OcrBlock("原价：￥299", Bounds(431, 671, 617, 711)),
            OcrBlock("QA场景控制", Bounds(430, 740, 535, 763))
        )
        val outcome = PriceParser.parse(blocks, 1280, 1920, Bounds(0, 0, 410, 330))
        assertEquals(PriceOutcomeType.UNCERTAIN, outcome.type)
        assertNull(outcome.price)
        assertTrue(outcome.reason.contains("多个"))
    }

    @Test
    fun membershipPricesAreValidCurrentCandidatesOnlyWhenUnambiguous() {
        mapOf(
            "会员价：¥168" to 168.0,
            "会员专享价：￥168" to 168.0,
            "会员优惠价¥168" to 168.0,
            "超级会员价 ¥168" to 168.0,
            "VIP价：¥168" to 168.0,
            "SVIP专享价￥168" to 168.0,
            "粉丝价¥168" to 168.0,
            "会员价只需168元" to 168.0
        ).forEach { (text, expected) -> assertPrice(expected, text) }

        val separateLabel = PriceParser.parse(
            listOf(
                OcrBlock("会员价：", Bounds(100, 600, 500, 670)),
                OcrBlock("￥168", Bounds(100, 700, 500, 770))
            ),
            1080,
            2400
        )
        assertEquals(PriceOutcomeType.PRICE, separateLabel.type)
        assertEquals(168.0, separateLabel.price ?: -1.0, 0.0)

        val explicitMember = PriceParser.parse(
            listOf(
                OcrBlock("商品名称：静音保温杯", Bounds(433, 148, 804, 187)),
                OcrBlock("会员专享价：￥168", Bounds(100, 300, 800, 380))
            ),
            1280,
            800
        )
        assertEquals(PriceOutcomeType.PRICE, explicitMember.type)
        assertEquals(168.0, explicitMember.price ?: -1.0, 0.0)
        assertEquals("静音保温杯", explicitMember.productName)
    }

    @Test
    fun equalCurrentPriceLabelsConflictWhileOriginalDoesNotCompete() {
        val conflict = PriceParser.parse(
            listOf(
                OcrBlock("原价：￥299", Bounds(430, 671, 617, 711)),
                OcrBlock("活动价：", Bounds(498, 245, 746, 320)),
                OcrBlock("￥199", Bounds(556, 341, 721, 404)),
                OcrBlock("会员价：", Bounds(493, 449, 750, 531)),
                OcrBlock("￥168", Bounds(554, 552, 725, 618))
            ),
            1280,
            1920
        )
        assertEquals(PriceOutcomeType.UNCERTAIN, conflict.type)
        assertNull(conflict.price)

        assertPrice(680.0, "原价¥800 到手价¥680")
        assertPrice(699.0, "活动价¥699 包邮")
        assertPrice(699.0, "活动价¥699, 包邮")
    }

    @Test
    fun landscapeProductNameWindowDoesNotCrossUnrelatedProductOrFarHorizontalColumn() {
        val farAbove = PriceParser.parse(
            listOf(
                OcrBlock("商品名称：另一个商品", Bounds(433, 40, 800, 80)),
                OcrBlock("到手价：¥680", Bounds(556, 680, 900, 740))
            ),
            1280,
            800
        )
        assertEquals(PriceOutcomeType.PRICE, farAbove.type)
        assertNull(farAbove.productName)

        val farSideColumn = PriceParser.parse(
            listOf(
                OcrBlock("商品名称：左侧无关推荐", Bounds(20, 140, 240, 180)),
                OcrBlock("到手价：¥680", Bounds(950, 300, 1240, 370))
            ),
            1280,
            800
        )
        assertEquals(PriceOutcomeType.PRICE, farSideColumn.type)
        assertNull(farSideColumn.productName)
    }
}
