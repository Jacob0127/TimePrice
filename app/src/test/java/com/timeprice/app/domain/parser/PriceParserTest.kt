package com.timeprice.app.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceParserTest {
    private val width = 1080
    private val height = 2400

    private fun block(text: String, top: Int = 700, left: Int = 100, bottom: Int = 770, right: Int = 480) =
        OcrBlock(text, Bounds(left, top, right, bottom))

    private fun parse(vararg blocks: OcrBlock, overlay: Bounds? = null) =
        PriceParser.parse(blocks.toList(), width, height, overlay)

    @Test
    fun allDocumentedPositiveExamplesAreRecognised() {
        val examples = listOf("¥680", "￥680", "680元", "价格：680", "到手价：680", "活动价：680", "到手价：¥680")
        examples.forEach { text ->
            val result = parse(block(text))
            assertEquals("failed for " + text, PriceOutcomeType.PRICE, result.type)
            assertEquals("wrong price for " + text, 680.0, result.price!!, 0.0)
        }
    }

    @Test
    fun decimalAndGroupedCurrencyPricesAreParsedExactly() {
        assertEquals(68.5, parse(block("¥68.50")).price!!, 0.0)
        assertEquals(1680.0, parse(block("¥1,680")).price!!, 0.0)
        assertEquals(199.9, parse(block("券后价：¥199.90")).price!!, 0.0)
    }

    @Test
    fun originalShippingCouponAndSalesContextsAreRejected() {
        val noises = listOf(
            "原价 ¥299",
            "划线价：¥299",
            "运费 ¥8",
            "优惠券 ¥10",
            "满300元减50元",
            "月供 ¥30",
            "每期 ¥30",
            "定金 ¥50",
            "已售 999+",
            "商品编号 885520"
        )
        noises.forEach { noise ->
            assertEquals("noise was accepted: " + noise, PriceOutcomeType.NO_PRICE, parse(block(noise)).type)
        }
    }

    @Test
    fun adjacentOriginalOrShippingLabelCannotOwnFollowingAmount() {
        val label = block("原价", top = 690, bottom = 740)
        val amount = block("¥299", top = 755, bottom = 825)
        assertEquals(PriceOutcomeType.NO_PRICE, parse(label, amount).type)

        val ship = block("运费", top = 690, bottom = 740)
        val fee = block("¥8", top = 755, bottom = 825)
        assertEquals(PriceOutcomeType.NO_PRICE, parse(ship, fee).type)
    }

    @Test
    fun crossedOutOriginalDoesNotBeatNearbyDealPrice() {
        val result = parse(block("原价 ¥299 到手价 ¥199", top = 900, right = 900))
        assertEquals(PriceOutcomeType.PRICE, result.type)
        assertEquals(199.0, result.price!!, 0.0)
    }

    @Test
    fun explicitDealLabelWinsOverWeakerCompetingPrice() {
        val ordinary = block("¥219", top = 780, right = 360)
        val deal = block("到手价：¥199", top = 700, right = 520)
        val result = parse(ordinary, deal)
        assertEquals(PriceOutcomeType.PRICE, result.type)
        assertEquals(199.0, result.price!!, 0.0)
    }

    @Test
    fun twoSimilarlyScoredPricesAreUncertain() {
        val first = block("¥199", top = 700, left = 100, right = 330)
        val second = block("¥219", top = 900, left = 600, right = 830)
        val result = parse(first, second)
        assertEquals(PriceOutcomeType.UNCERTAIN, result.type)
        assertNull(result.price)
        assertTrue(result.reason.contains("多个"))
    }

    @Test
    fun statusBarAmountOutsidePrimaryRegionIsIgnored() {
        val status = block("¥680", top = 20, bottom = 70, left = 40, right = 250)
        assertEquals(PriceOutcomeType.NO_PRICE, parse(status).type)
    }

    @Test
    fun overlayBoundsAndTextAreNeverParsedAsMerchandise() {
        val overlay = Bounds(500, 500, 950, 850)
        val inside = block("¥680", top = 600, left = 560, right = 850, bottom = 670)
        assertEquals(PriceOutcomeType.NO_PRICE, parse(inside, overlay = overlay).type)
        val below = block("商品价格 ¥123", top = 1150, left = 100, right = 700, bottom = 1220)
        assertTrue(PriceParser.parse(listOf(below), width, height, overlay).type != PriceOutcomeType.UNCERTAIN)
    }

    @Test
    fun nearbyProductNameIsReturnedForLocalHistory() {
        val title = block("轻量缓震通勤跑鞋 男女同款", top = 420, bottom = 470, left = 80, right = 1000)
        val price = block("到手价：¥399", top = 700, bottom = 770, right = 550)
        val result = parse(title, price)
        assertEquals(PriceOutcomeType.PRICE, result.type)
        assertEquals(399.0, result.price!!, 0.0)
        assertEquals("轻量缓震通勤跑鞋 男女同款", result.productName)
    }

    @Test
    fun emptyOrBelowThresholdFragmentsReturnNoPrice() {
        assertEquals(PriceOutcomeType.NO_PRICE, PriceParser.parse(emptyList(), width, height).type)
        assertEquals(PriceOutcomeType.NO_PRICE, parse(block("只想买")).type)
        assertEquals(PriceOutcomeType.NO_PRICE, parse(block("¥0")).type)
    }
}
