package com.timeprice.app.domain.parser

import com.timeprice.app.domain.calculator.WorkTimeCalculator
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.max

data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = max(0, right - left)
    val height: Int get() = max(0, bottom - top)
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2

    fun contains(x: Int, y: Int): Boolean = x in left..right && y in top..bottom

    fun intersectionArea(other: Bounds): Long {
        val w = max(0, minOf(right, other.right) - maxOf(left, other.left))
        val h = max(0, minOf(bottom, other.bottom) - maxOf(top, other.top))
        return w.toLong() * h.toLong()
    }
}

/** OCR text with its bounding box in screen pixels. */
data class OcrBlock(val text: String, val bounds: Bounds)

enum class PriceOutcomeType { PRICE, NO_PRICE, UNCERTAIN }

data class PriceOutcome(
    val type: PriceOutcomeType,
    val price: Double? = null,
    val score: Int = 0,
    val productName: String? = null,
    val rawText: String = "",
    val reason: String = ""
)

/**
 * Converts OCR blocks into a conservative current-price decision. The parser is
 * deliberately pure so that every scoring and exclusion rule can be audited.
 */
object PriceParser {
    private const val MIN_SCORE = 50
    private const val MIN_SCORE_GAP = 15
    private const val NUMBER = """(?:\d{1,3}(?:,\d{3})+|\d+)(?:\.\d{1,2})?"""
    private val currencyRegex = Regex("""(?:CN¥|CNY|RMB|¥|￥)\s*[:：]?\s*($NUMBER)""", RegexOption.IGNORE_CASE)
    private val yuanSuffixRegex = Regex("""($NUMBER)\s*(?:元|块)""")
    private val priceKeywordRegex = Regex(
        """(?:预估到手价|到手价|券后价|活动价|秒杀价|直播价|折后价|促销价|现价|售价|价格|特价|优惠价|一口价|拍下价|补贴价)\s*[:：]?\s*(?:¥|￥|CNY|RMB)?\s*($NUMBER)""",
        RegexOption.IGNORE_CASE
    )
    private val clauseBreak = Regex("""[\s,，;；|/、]+""")
    private val negativeLocal = Regex(
        """(?:原价|原售价|划线价|市场价|专柜价|吊牌价|参考价|日常价|划线|运费|邮费|配送费|快递费|优惠券|代金券|购物券|店铺券|领券|用券|券额|满减|满\s*\d.*减|立减|直减|直降|立省|省\s*¥|返现|红包|积分抵|定金|订金|尾款|押金|首付|月供|每期|分期|已售|销量|月销|人付款|人收货|评价|评论|收藏|关注|商品编号|货号|编号|商品ID)"""
    )
    private val dealPositive = Regex(
        """(?:预估到手价|到手价|券后价|券后|活动价|秒杀价|直播价|折后价|促销价|现价|售价|价格|特价|优惠价|一口价|拍下价|补贴价|到手|现售)"""
    )
    private val labelOnly = Regex(
        """^(?:预估到手价|到手价|券后价|券后|活动价|秒杀价|直播价|折后价|促销价|现价|售价|价格|特价|优惠价|一口价|拍下价|补贴价|原价|划线价|市场价|参考价|运费|邮费|优惠券|满减|月销|已售)\s*[:：]?$"""
    )
    private val noiseName = Regex(
        """(?:淘宝|天猫|京东|拼多多|抖音|唯品会|购物车|加入购物车|立即购买|领券|分享|收藏|客服|店铺|首页|搜索|评价|包邮|运费险|七天无理由|退货|保障|规格|数量|已选|请选择|时价|TIMEPRICE|需要工作|个人时薪|商品价格|正在识别|暂未识别)""",
        RegexOption.IGNORE_CASE
    )
    private val hasWord = Regex("""[\p{IsHan}A-Za-z]{2,}""")

    private data class RawMatch(
        val value: Double,
        val raw: String,
        val blockIndex: Int,
        val start: Int,
        val end: Int,
        val hasCurrency: Boolean
    )

    private data class ScoredCandidate(
        val match: RawMatch,
        val score: Int,
        val productName: String?
    )

    fun parse(
        blocks: List<OcrBlock>,
        screenWidth: Int,
        screenHeight: Int,
        overlayBounds: Bounds? = null
    ): PriceOutcome {
        if (blocks.isEmpty()) return PriceOutcome(PriceOutcomeType.NO_PRICE, reason = "未识别到文字")
        require(screenWidth > 0 && screenHeight > 0)
        val visible = blocks.filterNot { overlapsOverlay(it.bounds, overlayBounds) }
        if (visible.isEmpty()) {
            return PriceOutcome(PriceOutcomeType.NO_PRICE, reason = "画面被悬浮窗遮挡或未识别到文字")
        }
        val ordered = visible.sortedWith(compareBy<OcrBlock> { it.bounds.top }.thenBy { it.bounds.left })
        val candidates = mutableListOf<ScoredCandidate>()
        ordered.forEachIndexed { index, block ->
            extractMatches(block, index).forEach { match ->
                val scored = score(match, index, ordered, screenWidth, screenHeight)
                if (scored != null) candidates += scored
            }
        }
        if (candidates.isEmpty()) {
            return PriceOutcome(PriceOutcomeType.NO_PRICE, reason = "没有找到明确且可信的当前售价")
        }
        val grouped = candidates
            .groupBy { BigDecimal.valueOf(it.match.value).stripTrailingZeros().toPlainString() }
            .mapValues { (_, values) -> values.maxByOrNull { it.score }!! }
            .values.sortedByDescending { it.score }
        val best = grouped.first()
        if (best.score < MIN_SCORE) {
            return PriceOutcome(
                PriceOutcomeType.NO_PRICE,
                rawText = best.match.raw,
                score = best.score,
                reason = "价格证据不足"
            )
        }
        val second = grouped.getOrNull(1)
        if (second != null && second.score >= MIN_SCORE && best.score - second.score < MIN_SCORE_GAP) {
            return PriceOutcome(
                PriceOutcomeType.UNCERTAIN,
                score = best.score,
                rawText = "${best.match.raw} / ${second.match.raw}",
                reason = "页面上有多个难以区分的主价格"
            )
        }
        return PriceOutcome(
            PriceOutcomeType.PRICE,
            price = best.match.value,
            score = best.score,
            productName = best.productName,
            rawText = best.match.raw
        )
    }

    private fun overlapsOverlay(block: Bounds, overlay: Bounds?): Boolean {
        if (overlay == null) return false
        if (overlay.contains(block.centerX, block.centerY)) return true
        val area = block.width.toLong() * block.height.toLong()
        return area > 0 && block.intersectionArea(overlay) * 2 >= area
    }

    private fun extractMatches(block: OcrBlock, blockIndex: Int): List<RawMatch> {
        val text = block.text.replace('，', ',').replace('：', ':')
        // Restore commas used as punctuation: prices only have commas inside digits.
        val original = block.text
        val found = mutableListOf<RawMatch>()
        fun collect(regex: Regex, currency: Boolean) {
            regex.findAll(original).forEach { m ->
                val number = m.groupValues[1]
                val value = number.replace(",", "").toDoubleOrNull() ?: return@forEach
                if (value > 0.0 && value.isFinite()) {
                    found += RawMatch(value, m.value.trim(), blockIndex, m.range.first, m.range.last + 1, currency)
                }
            }
        }
        collect(currencyRegex, true)
        collect(priceKeywordRegex, false)
        collect(yuanSuffixRegex, false)
        // A match including a currency symbol dominates an overlapping suffix match.
        val unique = found.distinctBy { it.start to it.end }
        return unique.sortedWith(compareBy<RawMatch> { it.start }.thenByDescending { it.end - it.start })
            .filter { current ->
                if (current.hasCurrency) return@filter true
                unique.none { other ->
                    other.hasCurrency && other.start >= current.start && other.end <= current.end
                }
            }
    }

    private fun score(
        match: RawMatch,
        index: Int,
        ordered: List<OcrBlock>,
        width: Int,
        height: Int
    ): ScoredCandidate? {
        val block = ordered[index]
        val text = block.text
        val rawBefore = text.substring(0, match.start.coerceIn(0, text.length))
        val rawAfter = text.substring(match.end.coerceIn(0, text.length))
        val beforeClause = rawBefore.split(clauseBreak).lastOrNull { it.isNotBlank() }.orEmpty()
        val afterClause = rawAfter.split(clauseBreak).firstOrNull { it.isNotBlank() }.orEmpty()
        val local = beforeClause + match.raw + afterClause
        val ownPositive = dealPositive.containsMatchIn(
            (if (dealPositive.containsMatchIn(match.raw)) match.raw else "") + beforeClause + afterClause
        )
        val ownNegative = negativeLocal.containsMatchIn(local)
        if (ownNegative) return null

        val neighbours = neighbourIndices(index, ordered, height)
        val labelNeighbours = neighbours.filter {
            labelOnly.matches(ordered[it].text.trim().replace('：', ':').replace(" ", "")) ||
                labelOnly.matches(ordered[it].text.trim())
        }
        val negativeNeighbour = labelNeighbours.any { negativeLocal.containsMatchIn(ordered[it].text) }
        if (negativeNeighbour && !ownPositive) return null
        val positiveNeighbour = labelNeighbours.any { dealPositive.containsMatchIn(ordered[it].text) }
        val nearbyDeal = ownPositive || positiveNeighbour || dealPositive.containsMatchIn(beforeClause)

        var score = 0
        if (match.hasCurrency || Regex("""元|块|¥|￥""").containsMatchIn(match.raw + local)) score += 30
        val cy = block.bounds.centerY.toFloat() / height
        val cx = block.bounds.centerX.toFloat() / width
        val primaryRegion = cx in 0.05f..0.95f && cy in 0.08f..0.86f
        if (primaryRegion) score += 25
        if (nearbyDeal) score += 25
        val productName = findProductName(index, ordered, width, height)
        if (productName != null) score += 10
        return ScoredCandidate(match, score, productName)
    }

    private fun neighbourIndices(index: Int, ordered: List<OcrBlock>, height: Int): List<Int> {
        val current = ordered[index]
        val result = mutableListOf<Int>()
        for (j in intArrayOf(index - 1, index + 1)) {
            if (j !in ordered.indices) continue
            val other = ordered[j]
            val verticalGap = when {
                other.bounds.top >= current.bounds.bottom -> other.bounds.top - current.bounds.bottom
                current.bounds.top >= other.bounds.bottom -> current.bounds.top - other.bounds.bottom
                else -> 0
            }
            val horizontalOverlap = current.bounds.left <= other.bounds.right + 80 &&
                other.bounds.left <= current.bounds.right + 80
            if (verticalGap <= max(72, (height * 0.055).toInt()) && horizontalOverlap) result += j
        }
        return result
    }

    private fun findProductName(index: Int, ordered: List<OcrBlock>, width: Int, height: Int): String? {
        val origin = ordered[index]
        var bestBlock: OcrBlock? = null
        var bestDistance = Int.MAX_VALUE
        for (i in ordered.indices) {
            if (i == index) continue
            val block = ordered[i]
            val distance = abs(block.bounds.centerY - origin.bounds.centerY)
            if (distance <= max(160, (height * 0.16).toInt()) &&
                block.bounds.centerY.toFloat() / height in 0.07f..0.9f &&
                distance < bestDistance
            ) {
                bestDistance = distance
                bestBlock = block
            }
        }
        if (bestBlock != null) {
            val block = bestBlock
            val text = block.text.trim().replace(Regex("""\s+"""), " ")
            if (text.length in 3..60 &&
                hasWord.containsMatchIn(text) &&
                !noiseName.containsMatchIn(text) &&
                !negativeLocal.containsMatchIn(text) &&
                !dealPositive.containsMatchIn(text) &&
                !currencyRegex.containsMatchIn(text) &&
                !yuanSuffixRegex.containsMatchIn(text)
            ) {
                return text.take(60)
            }
        }
        return null
    }
}
