package com.timeprice.app.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** R4 real-MLKit-style product-name layout regressions on 1280x800 landscape. */
class PriceParserRegressionR4ProductNameTest {
    private val width = 1280
    private val height = 800

    private fun parse(vararg blocks: OcrBlock): PriceOutcome =
        PriceParser.parse(blocks.toList(), width, height)

    private fun price680() = OcrBlock("¥680", Bounds(554, 346, 725, 412))

    @Test
    fun explicitLabelAndValueSplitIntoSameRowBlocksAreReconstructed() {
        val outcome = parse(
            OcrBlock("商品名称：", Bounds(433, 148, 595, 187)),
            OcrBlock("静音保温杯", Bounds(608, 148, 804, 187)),
            price680()
        )
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals(680.0, outcome.price ?: -1.0, 0.0)
        assertEquals("静音保温杯", outcome.productName)
    }

    @Test
    fun explicitLabelAndValueOnAdjacentNextRowAreReconstructed() {
        val outcome = parse(
            OcrBlock("商品名称", Bounds(433, 128, 560, 168)),
            OcrBlock("静音保温杯", Bounds(433, 176, 660, 214)),
            price680()
        )
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals("静音保温杯", outcome.productName)
    }

    @Test
    fun leadingColonsAndSpacesAreRemovedFromSplitValue() {
        val outcome = parse(
            OcrBlock("商品名称：", Bounds(433, 148, 595, 187)),
            OcrBlock("：  静音保温杯", Bounds(608, 148, 804, 187)),
            price680()
        )
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals("静音保温杯", outcome.productName)
    }

    @Test
    fun belowPriceMisreadControlsAreNeverGenericProductNames() {
        val outcome = parse(
            OcrBlock("QA场景控制", Bounds(431, 478, 535, 502)),
            OcrBlock("低价高品", Bounds(454, 529, 549, 563)),
            OcrBlock("混合千扰", Bounds(592, 530, 687, 564)),
            price680()
        )
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals(680.0, outcome.price ?: -1.0, 0.0)
        assertNull(outcome.productName)
    }

    @Test
    fun explicitSplitNameAbovePriceWinsOverBelowControlMisreads() {
        val outcome = parse(
            OcrBlock("场景A·普通商品", Bounds(429, 88, 627, 121)),
            OcrBlock("商品名称：", Bounds(433, 148, 595, 187)),
            OcrBlock("静音保温杯", Bounds(608, 148, 804, 187)),
            price680(),
            OcrBlock("低价高品", Bounds(454, 529, 549, 563)),
            OcrBlock("混合千扰", Bounds(592, 530, 687, 564))
        )
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals("静音保温杯", outcome.productName)
    }

    @Test
    fun explicitLabelBelowPriceIsNotEligibleAsProductName() {
        val outcome = parse(
            price680(),
            OcrBlock("商品名称：", Bounds(454, 480, 600, 520)),
            OcrBlock("低价高品", Bounds(608, 480, 760, 520))
        )
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertNull(outcome.productName)
    }

    @Test
    fun genericTitleExtremelyNearSameRowCanStillBeUsed() {
        val outcome = parse(
            OcrBlock("静音保温杯", Bounds(80, 340, 400, 400)),
            price680()
        )
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertEquals("静音保温杯", outcome.productName)
    }

    @Test
    fun mlKitConfusedProductNameLabelStillExtractsCleanValue() {
        listOf(
            "商品各祢:静音保温杯",
            "商品各称：静音保温杯",
            "商品称:静音保温杯",
            "商品祢：静音保温杯",
            "商品各名称:静音保温杯"
        ).forEach { labelLine ->
            val outcome = parse(
                OcrBlock(labelLine, Bounds(433, 148, 804, 187)),
                price680()
            )
            assertEquals(PriceOutcomeType.PRICE, outcome.type)
            assertEquals("confused label: " + labelLine, "静音保温杯", outcome.productName)
        }
    }

    @Test
    fun mlKitConfusedLabelCanAlsoBeRebuiltAcrossBlocks() {
        listOf("商品各祢：", "商品各称:", "商品称：").forEach { labelLine ->
            val outcome = parse(
                OcrBlock(labelLine, Bounds(433, 148, 595, 187)),
                OcrBlock("静音保温杯", Bounds(608, 148, 804, 187)),
                price680()
            )
            assertEquals(PriceOutcomeType.PRICE, outcome.type)
            assertEquals("split confused label: " + labelLine, "静音保温杯", outcome.productName)
        }
    }

    @Test
    fun nonLabelProductPrefixWithColonIsNotMistakenForNameLabel() {
        val outcome = parse(
            OcrBlock("商品推荐:静音保温杯", Bounds(433, 148, 804, 187)),
            price680()
        )
        assertEquals(PriceOutcomeType.PRICE, outcome.type)
        assertNull(outcome.productName)
    }
}
