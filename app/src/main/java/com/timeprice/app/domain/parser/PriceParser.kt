package com.timeprice.app.domain.parser

import com.timeprice.app.recognition.OcrLine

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

enum class PriceLabelKind { POSITIVE, NEGATIVE }

/** One visible current-price candidate retained when the page is ambiguous. */
data class PriceCandidate(
    val value: Double,
    val label: String?,
    val rawText: String,
    val bounds: Bounds?
)

/** Formal decision used by live state/presentation; UNCERTAIN remains the legacy parser tag. */
enum class PriceDecision { CONFIRMED, AMBIGUOUS, NO_PRICE }

data class PriceOutcome(
    val type: PriceOutcomeType,
    val price: Double? = null,
    val score: Int = 0,
    val productName: String? = null,
    val rawText: String = "",
    val reason: String = "",
    /** Bounds of the whole OCR line containing the confirmed price; null unless uniquely confirmed. */
    val priceBounds: Bounds? = null,
    /** Narrow amount-only bounds (symbol + digits + suffix) when the OCR engine provides symbols. */
    val amountBounds: Bounds? = null,
    /** Structured sale-price candidates for an AMBIGUOUS/UNCERTAIN page. */
    val ambiguousCandidates: List<PriceCandidate> = emptyList()
) {
    val decision: PriceDecision
        get() = when (type) {
            PriceOutcomeType.PRICE -> PriceDecision.CONFIRMED
            PriceOutcomeType.UNCERTAIN -> PriceDecision.AMBIGUOUS
            PriceOutcomeType.NO_PRICE -> PriceDecision.NO_PRICE
        }

    val isAmbiguous: Boolean get() = type == PriceOutcomeType.UNCERTAIN
}

/**
 * Finds the narrow box for the chosen match within its OCR line. It uses the
 * actual symbol boxes from the OCR engine, so labels such as 到手价 stay visible.
 * Returns null when the symbol layout is unavailable or inconsistent.
 */
object AmountBoundsResolver {
    fun resolve(line: OcrLine, outcome: PriceOutcome): Bounds? {
        if (outcome.type != PriceOutcomeType.PRICE || outcome.price == null) return null
        val symbols = line.symbols
        if (symbols.isEmpty()) return null
        val compact = line.text.filterNot { it.isWhitespace() }
        if (compact.isEmpty()) return null
        val matched = symbols.joinToString("") { it.text }.filterNot { it.isWhitespace() }
        if (matched.isEmpty()) return null
        // rawText can legitimately include the label (e.g. 到手价：¥680).
        // Locate the numeric token whose value equals the confirmed amount,
        // then include its immediately attached currency symbol/unit only.
        val expected = BigDecimal.valueOf(outcome.price).stripTrailingZeros().toPlainString()
        val number = NUMBER_TOKEN.find(matched)?.takeIf {
            it.value.replace(",", "").toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString() == expected
        } ?: return null
        var start = number.range.first
        var end = number.range.last
        if (start > 0 && matched[start - 1] in "¥￥") start -= 1
        if (end + 1 < matched.length && matched[end + 1] in "元块") end += 1
        // Map compact character indexes back to symbol boxes. A symbol can be
        // more than one character in some scripts, so walk its text length.
        var cursor = 0
        var left: Int? = null
        var top: Int? = null
        var right: Int? = null
        var bottom: Int? = null
        for (symbol in symbols) {
            val len = symbol.text.filterNot { it.isWhitespace() }.length
            if (len == 0) continue
            val symbolStart = cursor
            val symbolEnd = cursor + len - 1
            if (symbolEnd >= start && symbolStart <= end) {
                left = if (left == null) symbol.bounds.left else minOf(left!!, symbol.bounds.left)
                top = if (top == null) symbol.bounds.top else minOf(top!!, symbol.bounds.top)
                right = if (right == null) symbol.bounds.right else maxOf(right!!, symbol.bounds.right)
                bottom = if (bottom == null) symbol.bounds.bottom else maxOf(bottom!!, symbol.bounds.bottom)
            }
            cursor += len
        }
        if (left == null || top == null || right == null || bottom == null) return null
        val resolved = Bounds(left!!, top!!, right!!, bottom!!)
        return resolved.takeIf { it.width > 0 && it.height > 0 && it.intersectionArea(line.bounds) > 0 }
    }

    private val NUMBER_TOKEN = Regex("(?<![0-9])(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]{1,2})?(?![0-9])")
}

/**
 * Converts OCR lines into a conservative current-price decision. Every amount
 * keeps its own numeric boundaries and local context, so shipping/coupon text
 * after a real price cannot erase that price, and discounts cannot look like a
 * positive sale price.
 */
object PriceParser {
    private const val MIN_SCORE = 50
    private const val MIN_SCORE_GAP = 15
    private const val MAX_AMBIGUOUS_CANDIDATES = 6
    private const val CURRENCY_TOKEN = """(?:CN¥|CNY|RMB|¥|￥)"""
    private const val NUMBER = """(?:(?:\d{1,3}(?:,\d{3})+|\d+)(?:\.\d{1,2})?)"""
    // A comma is a thousands separator only when another digit follows it.
    // Otherwise it can be punctuation between clauses, as in "¥680, 包邮".
    private const val RIGHT_BOUNDARY = """(?!\d|\.|,\d)"""

    private val currencyRegex = Regex(
        """$CURRENCY_TOKEN\s*[:：]?\s*($NUMBER)$RIGHT_BOUNDARY""",
        RegexOption.IGNORE_CASE
    )
    private val yuanSuffixRegex = Regex("""(?<![\d.,])($NUMBER)$RIGHT_BOUNDARY\s*(?:元|块)""")
    private val priceKeywordRegex = Regex(
        """(?:预估到手价|到手价|券后价|券后|活动价|会员专享价|会员优惠价|会员价|超级会员价|VIP专享价|VIP会员价|SVIP专享价|SVIP会员价|VIP价|SVIP价|粉丝价|专享价|尊享价|黑卡价|秒杀价|直播价|折后价|促销价|现价|售价|价格|特价|优惠价|一口价|拍下价|补贴价)\s*[:：]?\s*(?:只需|仅需|只要|低至)?\s*(?:$CURRENCY_TOKEN)?\s*($NUMBER)$RIGHT_BOUNDARY""",
        RegexOption.IGNORE_CASE
    )

    private val trailingCurrency = Regex("""(?:CN¥|CNY|RMB|¥|￥|[:：]|\s)+$""", RegexOption.IGNORE_CASE)
    private val negativeSuffix = Regex(
        """(?:原售价|原价|划线价|市场价|专柜价|吊牌价|参考价格?|指导价|日常价|划线|运费|邮费|配送费|快递费|优惠券(?:金额|面额|额度)?|代金券|购物券|店铺券|优惠(?:了|掉|去了|掉了|金额|额度|力度|幅度|券)?|领券|用券|券额|满减|满|立减|直减|直降|降价(?:了)?|立省|省(?:了|下)?|返现|返|红包|积分抵|抵扣|减免(?:了|金额|额度|掉)?|减(?:免|了|掉|少|去)?|定金|订金|尾款|押金|首付|月供|每期|分期|已售|销量|月销|人付款|人收货|评价|评论|收藏|关注|商品编号|货号|编号|商品ID)(?:约|大约|为|是|低至|仅需|仅售|仅要|仅|只需|只要)?$""",
        RegexOption.IGNORE_CASE
    )
    private val positiveLabelOnly = Regex(
        """^(?:预估到手价|到手价|券后价|券后|活动价|会员专享价|会员优惠价|会员价|超级会员价|VIP专享价|VIP会员价|SVIP专享价|SVIP会员价|VIP价|SVIP价|粉丝价|专享价|尊享价|黑卡价|秒杀价|直播价|折后价|促销价|现价|售价|价格|特价|优惠价|一口价|拍下价|补贴价|到手)(?:只需|仅需|只要|低至)?:?$""",
        RegexOption.IGNORE_CASE
    )
    private val negativeLabelOnly = Regex(
        """^(?:原售价|原价|划线价|市场价|专柜价|吊牌价|参考价格?|指导价|日常价|划线|运费|邮费|配送费|快递费|优惠券(?:金额|面额|额度)?|代金券|购物券|店铺券|优惠(?:了|掉|去了|掉了|金额|额度|力度|幅度|券)?|领券|用券|券额|满减|满|立减|直减|直降|降价(?:了)?|立省|省(?:了|下)?|返现|返|红包|积分抵|抵扣|减免(?:了|金额|额度|掉)?|减(?:免|了|掉|少|去)?|定金|订金|尾款|押金|首付|月供|每期|分期|已售|销量|月销|人付款|人收货|评价|评论|收藏|关注|商品编号|货号|编号|商品ID)(?:约|大约|为|是|低至|仅需|仅售|仅要|仅|只需|只要)?:?$"""
    )
    private val noiseName = Regex(
        """(?:淘宝|天猫|京东|拼多多|抖音|唯品会|购物车|加入购物车|立即购买|领券|分享|收藏|客服|店铺|首页|搜索|评价|包邮|运费险|七天无理由|退货|保障|规格|数量|已选|请选择|时价|TIMEPRICE|需要工作|个人时薪|商品价格|正在识别|暂未识别|换工作日|换工时|拖动|收起|展开|暂停|继续|隐藏|关闭|重置|夹具|仅用于本地|QA场景控制|普通商品|低价商品|混合干扰|低价高品|混合千扰|动态变化|空白页面|不明确页?|禁止截屏|无网络权限|折算工作日|折算工时|商品名称|商品名|品名|商品[名称各祢称你]{1,4}|商品[^:：\s]{1,6}[:：]|场景[^ ]{0,4}[·•.]|\d+\s*(?:小时|分钟)|个工作日)""",
        RegexOption.IGNORE_CASE
    )
    // ML Kit commonly confuses the short “名称” label (e.g. 商品各祢/商品各称).
    // Accept only a short 商品+confusable-glyph prefix followed by an explicit colon.
    private val explicitProductName = Regex("""^(?:(?:商品[名称各祢称你]{0,4})|品名)\s*[:：]\s*(.*)$""")
    private val explicitProductLabelOnly = Regex("""^(?:(?:商品[名称各祢称你]{0,4})|品名)\s*[:：]?\s*$""")
    private val hasWord = Regex("""[\p{IsHan}A-Za-z]{2,}""")
    private const val SIGN_CHARS = "-−﹣－–—+"
    private val candidateLabelRegex = Regex(
        "预估到手价|到手价|券后价|券后|会员专享价|会员优惠价|超级会员价|会员价|VIP专享价|VIP会员价|SVIP专享价|SVIP会员价|VIP价|SVIP价|活动价|粉丝价|专享价|尊享价|黑卡价|秒杀价|直播价|折后价|促销价|现价|售价|价格|特价|优惠价|一口价|拍下价|补贴价",
        RegexOption.IGNORE_CASE
    )

    private data class RawMatch(
        val value: Double,
        val raw: String,
        val blockIndex: Int,
        val numberStart: Int,
        val numberEnd: Int,
        val fullStart: Int,
        val fullEnd: Int,
        val hasCurrency: Boolean,
        val explicitPriceKeyword: Boolean,
        val unitSuffix: Boolean
    )

    private data class ScoredCandidate(
        val match: RawMatch,
        val score: Int,
        val productName: String?,
        val positiveEvidence: Boolean,
        val semanticLabel: String?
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
                score(match, index, ordered, screenWidth, screenHeight)?.let { candidates += it }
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
        val strongPositive = grouped.filter { it.positiveEvidence && it.score >= MIN_SCORE }
        val competingPositive = competingPositiveCandidates(strongPositive, ordered, screenWidth, screenHeight)
        val ambiguityPool = when {
            // Only prices with same-product evidence (same product name, local
            // row/panel, or a member-vs-sale pricing pair) compete. Multiple
            // ordinary 到手价 cards in a product list stay on the normal ranking
            // path instead of turning every multi-item page into ambiguity.
            strongPositive.size >= 2 -> if (competingPositive.size >= 2) competingPositive else emptyList()
            second != null && second.score >= MIN_SCORE && best.score - second.score < MIN_SCORE_GAP -> grouped.filter {
                it.score >= MIN_SCORE && best.score - it.score < MIN_SCORE_GAP
            }
            else -> emptyList()
        }.take(MAX_AMBIGUOUS_CANDIDATES)
        if (ambiguityPool.size >= 2) {
            val publicCandidates = ambiguityPool.map { candidate ->
                val raw = candidate.match.raw.trim()
                PriceCandidate(
                    value = candidate.match.value,
                    label = candidate.semanticLabel ?: candidateLabelRegex.find(raw)?.value,
                    rawText = raw,
                    bounds = ordered.getOrNull(candidate.match.blockIndex)?.bounds
                )
            }
            return PriceOutcome(
                PriceOutcomeType.UNCERTAIN,
                score = best.score,
                rawText = ambiguityPool[0].match.raw + " / " + ambiguityPool[1].match.raw,
                reason = ambiguousReason(publicCandidates),
                ambiguousCandidates = publicCandidates
            )
        }
        return PriceOutcome(
            PriceOutcomeType.PRICE,
            price = best.match.value,
            score = best.score,
            productName = best.productName,
            rawText = best.match.raw,
            priceBounds = ordered.getOrNull(best.match.blockIndex)?.bounds,
            amountBounds = null
        )
    }

    private fun overlapsOverlay(block: Bounds, overlay: Bounds?): Boolean {
        if (overlay == null) return false
        if (overlay.contains(block.centerX, block.centerY)) return true
        val area = block.width.toLong() * block.height.toLong()
        return area > 0 && block.intersectionArea(overlay) * 2 >= area
    }

    private fun ambiguousReason(candidates: List<PriceCandidate>): String {
        if (candidates.size < 2) return "页面上有多个难以区分的主价格，无法确定实付价"
        val described = candidates.joinToString("、") { candidate ->
            val label = candidate.label?.takeIf { it.isNotBlank() } ?: "候选价"
            val amount = BigDecimal.valueOf(candidate.value).stripTrailingZeros().toPlainString()
            "$label ¥$amount"
        }
        return "检测到多个售价：$described，无法确定实付价"
    }

    private val memberPriceLabels = setOf(
        "会员价", "会员专享价", "会员优惠价", "超级会员价",
        "VIP价", "VIP专享价", "VIP会员价", "SVIP价", "SVIP专享价", "SVIP会员价"
    )
    private val ordinarySaleLabels = setOf(
        "预估到手价", "到手价", "券后价", "券后", "活动价", "秒杀价",
        "直播价", "折后价", "促销价", "现价", "售价", "特价", "优惠价",
        "一口价", "拍下价", "补贴价"
    )

    /** Keeps the connected competing-price group attached to the strongest candidate. */
    private fun competingPositiveCandidates(
        strongPositive: List<ScoredCandidate>,
        ordered: List<OcrBlock>,
        screenWidth: Int,
        screenHeight: Int
    ): List<ScoredCandidate> {
        if (strongPositive.size < 2) return emptyList()
        val connected = BooleanArray(strongPositive.size)
        val queue = ArrayDeque<Int>()
        queue += 0
        connected[0] = true
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (other in strongPositive.indices) {
                if (connected[other]) continue
                if (sameProductCompetition(strongPositive[current], strongPositive[other], ordered, screenWidth, screenHeight)) {
                    connected[other] = true
                    queue += other
                }
            }
        }
        return strongPositive.filterIndexed { index, _ -> connected[index] }
    }

    private fun sameProductCompetition(
        first: ScoredCandidate,
        second: ScoredCandidate,
        ordered: List<OcrBlock>,
        screenWidth: Int,
        screenHeight: Int
    ): Boolean {
        val firstName = first.productName?.filterNot { it.isWhitespace() }
        val secondName = second.productName?.filterNot { it.isWhitespace() }
        if (!firstName.isNullOrEmpty() && !secondName.isNullOrEmpty()) {
            return firstName == secondName
        }
        val firstBounds = ordered.getOrNull(first.match.blockIndex)?.bounds
        val secondBounds = ordered.getOrNull(second.match.blockIndex)?.bounds
        val nearby = firstBounds != null && secondBounds != null &&
            isNearSamePricePanel(firstBounds, secondBounds, screenWidth, screenHeight)
        if (nearby) return true
        val firstLabel = first.semanticLabel
        val secondLabel = second.semanticLabel
        return isCompetingPricingRolePair(firstLabel, secondLabel)
    }

    private fun isNearSamePricePanel(a: Bounds, b: Bounds, width: Int, height: Int): Boolean {
        val horizontalGap = when {
            a.right < b.left -> b.left - a.right
            b.right < a.left -> a.left - b.right
            else -> 0
        }
        val verticalGap = when {
            a.bottom < b.top -> b.top - a.bottom
            b.bottom < a.top -> a.top - b.bottom
            else -> 0
        }
        return horizontalGap <= max(140, (width * 0.30f).toInt()) &&
            verticalGap <= max(140, (height * 0.22f).toInt())
    }

    private fun isCompetingPricingRolePair(first: String?, second: String?): Boolean {
        if (first == null || second == null || first == second) return false
        val firstMember = first in memberPriceLabels
        val secondMember = second in memberPriceLabels
        return (firstMember && second in ordinarySaleLabels) ||
            (secondMember && first in ordinarySaleLabels)
    }

    private fun extractMatches(block: OcrBlock, blockIndex: Int): List<RawMatch> {
        val original = block.text
        val merged = linkedMapOf<Pair<Int, Int>, RawMatch>()

        fun addCandidate(
            match: MatchResult,
            hasCurrency: Boolean,
            explicitPriceKeyword: Boolean,
            unitSuffix: Boolean
        ) {
            val numberGroup = match.groups[1] ?: return
            val numeric = numberGroup.value
            val value = numeric.replace(",", "").toDoubleOrNull() ?: return
            if (!value.isFinite() || value <= 0.0) return
            val numberStart = numberGroup.range.first
            val numberEnd = numberGroup.range.last + 1
            val fullStart = match.range.first
            val fullEnd = match.range.last + 1
            val key = numberStart to numberEnd
            val previous = merged[key]
            if (previous == null) {
                merged[key] = RawMatch(
                    value = value,
                    raw = original.substring(fullStart, fullEnd).trim(),
                    blockIndex = blockIndex,
                    numberStart = numberStart,
                    numberEnd = numberEnd,
                    fullStart = fullStart,
                    fullEnd = fullEnd,
                    hasCurrency = hasCurrency,
                    explicitPriceKeyword = explicitPriceKeyword,
                    unitSuffix = unitSuffix
                )
            } else {
                val start = minOf(previous.fullStart, fullStart)
                val end = maxOf(previous.fullEnd, fullEnd)
                merged[key] = previous.copy(
                    raw = original.substring(start, end).trim(),
                    fullStart = start,
                    fullEnd = end,
                    hasCurrency = previous.hasCurrency || hasCurrency,
                    explicitPriceKeyword = previous.explicitPriceKeyword || explicitPriceKeyword,
                    unitSuffix = previous.unitSuffix || unitSuffix
                )
            }
        }

        currencyRegex.findAll(original).forEach { match ->
            val raw = match.value
            val hasSymbol = raw.contains('¥') || raw.contains('￥') || raw.contains("CNY", true) ||
                raw.contains("RMB", true) || raw.contains("CN¥", true)
            addCandidate(match, hasCurrency = hasSymbol, explicitPriceKeyword = false, unitSuffix = false)
        }
        priceKeywordRegex.findAll(original).forEach { match ->
            val raw = match.value
            val hasSymbol = raw.contains('¥') || raw.contains('￥') || raw.contains("CNY", true) ||
                raw.contains("RMB", true) || raw.contains("CN¥", true)
            addCandidate(match, hasCurrency = hasSymbol, explicitPriceKeyword = true, unitSuffix = false)
        }
        yuanSuffixRegex.findAll(original).forEach { match ->
            addCandidate(match, hasCurrency = false, explicitPriceKeyword = false, unitSuffix = true)
        }
        return merged.values.toList()
    }

    private fun score(
        match: RawMatch,
        index: Int,
        ordered: List<OcrBlock>,
        width: Int,
        height: Int
    ): ScoredCandidate? {
        val block = ordered[index]
        if (hasNegativePrefix(block.text, match.numberStart)) return null

        val neighbours = neighbourIndices(index, ordered, height)
        val labelNeighbours = neighbours.filter { isStandaloneLabel(ordered[it].text) }
        val negativeNeighbour = labelNeighbours.any { negativeLabelOnly.matches(normalizeLabel(ordered[it].text)) }
        if (negativeNeighbour && !match.explicitPriceKeyword) return null
        val positiveNeighbourBlock = labelNeighbours.map { ordered[it] }
            .firstOrNull { positiveLabelOnly.matches(normalizeLabel(it.text)) }
        val positiveNeighbour = positiveNeighbourBlock != null
        val nearbyDeal = match.explicitPriceKeyword || positiveNeighbour

        var score = 0
        if (match.hasCurrency || match.unitSuffix) score += 30
        val cy = block.bounds.centerY.toFloat() / height
        val cx = block.bounds.centerX.toFloat() / width
        if (cx in 0.05f..0.95f && cy in 0.08f..0.86f) score += 25
        if (nearbyDeal) score += 25
        val productName = findProductName(index, ordered, width, height)
        if (productName != null) score += 10
        val semanticLabel = candidateLabelRegex.find(match.raw)?.value
            ?: positiveNeighbourBlock?.let { candidateLabelRegex.find(normalizeLabel(it.text))?.value }
        return ScoredCandidate(
            match = match,
            score = score,
            productName = productName,
            positiveEvidence = nearbyDeal,
            semanticLabel = semanticLabel
        )
    }

    /**
     * Only text immediately attached to this number's prefix can label it as a
     * discount or another non-sale amount. Negative text later in the same OCR
     * line belongs to its own amount or is an unrelated sales badge.
     */
    private fun hasNegativePrefix(text: String, numberStart: Int): Boolean {
        if (numberStart <= 0) return false
        val rawBefore = text.substring(max(0, numberStart - 40), numberStart)
        val stripped = rawBefore.replace(trailingCurrency, "").trimEnd()
        if (stripped.isEmpty()) return false
        if (stripped.last() in SIGN_CHARS) return true
        val compact = stripped
            .filterNot { it.isWhitespace() || it == '¥' || it == '￥' || it == ':' || it == '：' }
            .takeLast(28)
        return negativeSuffix.containsMatchIn(compact)
    }

    private fun normalizeLabel(text: String): String =
        text.trim().replace('：', ':').replace(Regex("""\s+"""), "")

    fun standaloneLabelKind(text: String): PriceLabelKind? {
        val normalized = normalizeLabel(text)
        return when {
            positiveLabelOnly.matches(normalized) -> PriceLabelKind.POSITIVE
            negativeLabelOnly.matches(normalized) -> PriceLabelKind.NEGATIVE
            else -> null
        }
    }

    private fun isStandaloneLabel(text: String): Boolean = standaloneLabelKind(text) != null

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
        val maxDistance = maxOf(160, (height * 0.16).toInt(), (width * 0.18).toInt())
        val maxHorizontalGap = maxOf(120, (width * 0.22).toInt())
        var inlineExplicitName: String? = null
        var inlineExplicitDistance = Int.MAX_VALUE
        var splitExplicitName: String? = null
        var splitExplicitDistance = Int.MAX_VALUE
        var genericName: String? = null
        var genericDistance = Int.MAX_VALUE
        for (i in ordered.indices) {
            if (i == index) continue
            val block = ordered[i]
            val distance = abs(block.bounds.centerY - origin.bounds.centerY)
            if (distance > maxDistance || block.bounds.centerY.toFloat() / height !in 0.07f..0.9f) continue
            // Product titles/name labels live above the price, or at most very
            // close on the same row. Anything below is controls, scene labels,
            // recommendations or other non-product text and is never eligible.
            if (!isNamePositionAllowed(block.bounds, origin.bounds, height)) continue
            val horizontalGap = when {
                block.bounds.right < origin.bounds.left -> origin.bounds.left - block.bounds.right
                origin.bounds.right < block.bounds.left -> block.bounds.left - origin.bounds.right
                else -> 0
            }
            if (horizontalGap > maxHorizontalGap) continue
            val raw = block.text.trim().replace(Regex("""\s+"""), " ")
            val explicit = explicitProductName.matchEntire(raw)?.groupValues?.getOrNull(1)
            if (explicit != null) {
                val cleaned = cleanProductValue(explicit)
                if (cleaned.isNotEmpty()) {
                    if (distance < inlineExplicitDistance && isPlausibleName(cleaned, minLength = 2)) {
                        inlineExplicitDistance = distance
                        inlineExplicitName = cleaned
                    }
                    continue
                }
            }
            if (explicitProductLabelOnly.matches(raw)) {
                val rebuilt = reconstructExplicitName(i, index, ordered, height, maxHorizontalGap)
                if (rebuilt != null && distance < splitExplicitDistance) {
                    splitExplicitDistance = distance
                    splitExplicitName = rebuilt
                }
                continue
            }
            val cleanedGeneric = cleanProductValue(raw)
            if (distance < genericDistance && isPlausibleName(cleanedGeneric, minLength = 3)) {
                genericDistance = distance
                genericName = cleanedGeneric
            }
        }
        return (inlineExplicitName ?: splitExplicitName ?: genericName)?.take(60)
    }

    private fun isNamePositionAllowed(candidate: Bounds, price: Bounds, height: Int): Boolean {
        val aboveMargin = max(24, (height * 0.04).toInt())
        val sameRowMargin = max(16, (height * 0.025).toInt())
        val clearlyAbove = candidate.centerY <= price.centerY - aboveMargin
        val extremelyNearSameRow = abs(candidate.centerY - price.centerY) <= sameRowMargin
        return clearlyAbove || extremelyNearSameRow
    }

    private fun reconstructExplicitName(
        labelIndex: Int,
        priceIndex: Int,
        ordered: List<OcrBlock>,
        height: Int,
        maxHorizontalGap: Int
    ): String? {
        val label = ordered[labelIndex]
        val price = ordered[priceIndex]
        val sameRowMargin = max(16, (height * 0.025).toInt())
        val nextRowMaxGap = max(24, (height * 0.04).toInt())
        var sameRowName: String? = null
        var sameRowDistance = Int.MAX_VALUE
        var nextRowName: String? = null
        var nextRowScore = Int.MAX_VALUE
        for (j in ordered.indices) {
            if (j == labelIndex || j == priceIndex) continue
            val block = ordered[j]
            val candidate = cleanProductValue(block.text)
            if (!isPlausibleName(candidate, minLength = 2)) continue
            val horizontalGap = when {
                block.bounds.right < label.bounds.left -> label.bounds.left - block.bounds.right
                label.bounds.right < block.bounds.left -> block.bounds.left - label.bounds.right
                else -> 0
            }
            if (horizontalGap > maxHorizontalGap) continue

            val sameRowRight = abs(block.bounds.centerY - label.bounds.centerY) <= sameRowMargin &&
                block.bounds.centerX > label.bounds.centerX &&
                block.bounds.left >= label.bounds.right - 12
            if (sameRowRight && horizontalGap < sameRowDistance) {
                sameRowDistance = horizontalGap
                sameRowName = candidate
            }

            val gapBelow = block.bounds.top - label.bounds.bottom
            val nextAdjacentRow = gapBelow in -8..nextRowMaxGap && block.bounds.centerY < price.bounds.centerY
            if (nextAdjacentRow) {
                val score = max(0, gapBelow) * 1000 + horizontalGap
                if (score < nextRowScore) {
                    nextRowScore = score
                    nextRowName = candidate
                }
            }
        }
        return sameRowName ?: nextRowName
    }

    private fun cleanProductValue(text: String): String {
        return text.trim()
            .replace(Regex("""\s+"""), " ")
            .trimStart(':', '：', '·', '•', '-', '—', ' ')
            .trim()
    }

    private fun isPlausibleName(text: String, minLength: Int): Boolean {
        if (text.length !in minLength..60 || !hasWord.containsMatchIn(text)) return false
        if (isStandaloneLabel(text)) return false
        if (noiseName.containsMatchIn(text)) return false
        val compact = text.filterNot { it.isWhitespace() }
        if (negativeSuffix.containsMatchIn(compact)) return false
        if (text.contains('¥') || text.contains('￥')) return false
        if (priceKeywordRegex.containsMatchIn(text) || currencyRegex.containsMatchIn(text) || yuanSuffixRegex.containsMatchIn(text)) {
            return false
        }
        return true
    }
}
