package com.timeprice.app.domain.parser

import java.math.BigDecimal

/** The single visible line of text that a cache hit would represent. */
data class SemanticPriceLine(
    val text: String,
    val bounds: Bounds
)

/** A number the screen visibly presents as a price, before temporal confirmation. */
data class SemanticPrice(
    val value: Double,
    val rawText: String,
    val line: SemanticPriceLine,
    val positiveLabel: Boolean,
    val strong: Boolean
)

/**
 * Narrow pre-classifier for low-latency paths. It is deliberately strict:
 * a bare number, original price, coupon, shipping or sold count is never
 * admitted. The full parser still checks competing prices and screen layout.
 */
object PriceSemanticClassifier {
    private val decimal = "(?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d{1,2})?"
    private val positive = "(?:预估到手价|到手价|券后价|券后|活动价|会员专享价|会员优惠价|会员价|超级会员价|VIP专享价|VIP会员价|SVIP专享价|SVIP会员价|VIP价|SVIP价|粉丝价|专享价|尊享价|黑卡价|秒杀价|直播价|折后价|促销价|现价|售价|价格|特价|优惠价|一口价|拍下价|补贴价)"
    private val positiveLabelRegex = Regex("$positive\\s*[:：]?\\s*(?:只需|仅需|只要|低至)?\\s*(?:¥|￥|CN¥|CNY|RMB)?\\s*($decimal)", RegexOption.IGNORE_CASE)
    private val anchoredCurrency = Regex("(?<![0-9])(?:¥|￥|CN¥|CNY|RMB)\\s*($decimal)", RegexOption.IGNORE_CASE)
    private val yuanSuffix = Regex("(?<![0-9.,])($decimal)\\s*(元|块)(?:起)?")
    private val negativePrefix = Regex(
        "(?:原售价|原价|划线价|划线价格?|市场价|专柜价|吊牌价|参考价格?|指导价|日常价|运费|邮费|配送费|快递费|优惠券(?:金额|面额|额度)?|代金券|购物券|店铺券|优惠(?:金额|额度|力度|幅度|券|了|掉|去了|掉了)|领券|用券|券额|满减|立减|直减|直降|降价|立省|返现|红包|积分抵|抵扣|减免|定金|订金|尾款|押金|首付|月供|每期|分期|已售|销量|月销|人付款|人收货|评价|评论|收藏|关注|商品编号|货号|商品ID)(?:约|大约|为|是|低至|仅需|仅售|仅要|仅|只需|只要)?(?:[:：]|[¥￥])?$"
    )

    fun classify(lines: List<com.timeprice.app.recognition.OcrLine>): List<SemanticPrice> {
        val out = mutableListOf<SemanticPrice>()
        for (line in lines) {
            val raw = line.text.trim()
            if (raw.isEmpty() || raw.length > 120) continue
            val compact = raw.replace(Regex("\\s+"), " ")
            val consumed = mutableListOf<IntRange>()

            fun emit(number: String, rawMatch: String, labeled: Boolean) {
                val value = number.replace(",", "").toDoubleOrNull() ?: return
                if (!value.isFinite() || value <= 0.0 || value > 9_999_999.0) return
                out += SemanticPrice(
                    value = value,
                    rawText = rawMatch.trim(),
                    line = SemanticPriceLine(compact, line.bounds),
                    positiveLabel = labeled,
                    // Only an explicit, same-line sale label is strong enough
                    // for the low-latency cache. A currency sign or a bare
                    // number can still be recognized by the full parser.
                    strong = labeled
                )
            }

            positiveLabelRegex.findAll(compact).forEach { match ->
                val labelStart = match.range.first
                val before = compact.substring(0, labelStart).trimEnd()
                val label = match.value.takeWhile { it !in "0123456789¥￥" }
                val badCompound = (label.startsWith("售价") || label.startsWith("价格")) &&
                    before.lastOrNull() in setOf('原', '日', '常', '划', '线', '考', '柜', '牌', '导', '场')
                if (badCompound) return@forEach
                // A qualified original/reference price in the same line is a
                // negative candidate. The foreground sale label may follow it.
                val originalLabel = Regex("(?:原价|原售价|划线价|参考价|参考价格|市场价|专柜价|吊牌价|指导价|日常价)：?¥?$")
                if (originalLabel.containsMatchIn(before.replace(Regex("\\s+"), ""))) {
                    consumed += match.range
                    return@forEach
                }
                consumed += match.range
                emit(match.groups[1]!!.value, match.value, labeled = true)
            }
            anchoredCurrency.findAll(compact).forEach { match ->
                if (consumed.any { match.range.first in it || match.groups[1]!!.range.first in it }) return@forEach
                if (hasNegativePrefix(compact, match.groups[1]!!.range.first, stripCurrency = false)) return@forEach
                emit(match.groups[1]!!.value, match.value, labeled = false)
            }
            yuanSuffix.findAll(compact).forEach { match ->
                if (consumed.any { match.range.first in it || match.groups[1]!!.range.first in it }) return@forEach
                if (hasNegativePrefix(compact, match.groups[1]!!.range.first, stripCurrency = true)) return@forEach
                emit(match.groups[1]!!.value, match.value, labeled = false)
            }
        }
        return out.distinctBy { normalized(it.value) + "@" + it.line.bounds }
    }

    fun normalized(value: Double): String =
        BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

    private fun hasNegativePrefix(text: String, numberStart: Int, stripCurrency: Boolean): Boolean {
        if (numberStart <= 0) return false
        var prefix = text.substring(maxOf(0, numberStart - 44), numberStart).trimEnd()
        // Remove one sign immediately before the amount. Further signs and
        // clauses stay intact so "到手价¥680 优惠券¥50" keeps the sale price.
        val sign = Regex("(?:¥|￥|CN¥|CNY|RMB)$", RegexOption.IGNORE_CASE)
        var removed = 1
        while (removed > 0) {
            val next = prefix.replace(sign, "").trimEnd()
            removed = prefix.length - next.length
            prefix = next
        }
        if (stripCurrency) prefix = prefix.trimEnd(':', '：')
        // The nearest clause ends at whitespace or a comma; an earlier original
        // price must not veto a later positive amount in the same OCR line.
        val lastClause = prefix.split(Regex("[，,；;。]|\\s{2,}")).lastOrNull().orEmpty()
        val attached = lastClause.replace(Regex("[\\s¥￥:：]"), "").takeLast(28)
        if (attached.isEmpty()) return false
        if (attached.last() in "-−﹣－–—+减" || attached.endsWith("满")) return true
        if (negativePrefix.containsMatchIn(attached)) return true
        return Regex("(?:满|减|券|省|返|补贴?)\\d+(?:\\.\\d+)?(?:元|块)?$").containsMatchIn(attached)
    }
}

/**
 * Binds a visible amount to the layout around it. The compact frame signature
 * lets a hit require the same page composition, not just the same number.
 */
object SemanticContextKey {
    fun of(candidate: SemanticPrice, frameSignature: String, otherVisiblePrices: List<SemanticPrice>): String {
        val neighbors = otherVisiblePrices
            .filter { it.line.bounds != candidate.line.bounds }
            .map { normalizedValue(it.value) + "@" + it.line.bounds }
            .sorted()
            .take(3)
        return normalizedValue(candidate.value) + "|" + candidate.rawText + "|" +
            candidate.line.bounds + "|" + frameSignature + "|" + neighbors.joinToString(",")
    }

    private fun normalizedValue(value: Double): String = PriceSemanticClassifier.normalized(value)
}

/** A confirmed mapping that may be reused only when its entire semantic key still matches. */
data class VerifiedPriceCacheEntry(
    val key: String,
    val price: Double,
    val outcome: PriceOutcome,
    val line: SemanticPriceLine,
    val confirmedAtMs: Long
)

enum class CacheRejectReason { MISS, STALE, NOT_STRONG }

data class CacheLookup(val entry: VerifiedPriceCacheEntry? = null, val reason: CacheRejectReason = CacheRejectReason.MISS) {
    val hit: Boolean get() = entry != null
}

/**
 * Bounded short-lived memory cache. It never stores screenshots or salary data.
 * Its key binds the normalized amount, exact visible text, exact bounds and a
 * settings/app/page generation. A number in another role or another place will
 * not hit even when it happens to have the same numeric value.
 */
class VerifiedPriceCache(
    private val ttlMs: Long = 2500L,
    private val maxEntries: Int = 8
) {
    private val entries = LinkedHashMap<String, VerifiedPriceCacheEntry>()

    @Synchronized fun clear() = entries.clear()
    @Synchronized fun size(): Int = entries.size

    /** A newly confirmed live price retires mappings for other values on the previous page. */
    @Synchronized fun discardOtherPrices(confirmedPrice: Double) {
        val keep = PriceSemanticClassifier.normalized(confirmedPrice)
        entries.entries.removeAll { entry -> PriceSemanticClassifier.normalized(entry.value.price) != keep }
    }

    @Synchronized fun put(outcome: PriceOutcome, line: SemanticPriceLine, settingsVersion: String, nowMs: Long) {
        if (outcome.type != PriceOutcomeType.PRICE || outcome.price == null || outcome.price <= 0.0) return
        val key = keyFor(outcome.price, line, settingsVersion)
        entries.remove(key)
        entries[key] = VerifiedPriceCacheEntry(key, outcome.price, outcome, line, nowMs)
        while (entries.size > maxEntries) entries.remove(entries.keys.first())
    }

    @Synchronized fun put(outcome: PriceOutcome, line: SemanticPriceLine, contextKey: String, settingsVersion: String, nowMs: Long) {
        if (outcome.type != PriceOutcomeType.PRICE || outcome.price == null || outcome.price <= 0.0) return
        val key = keyFor(outcome.price, line, contextKey, settingsVersion)
        entries.remove(key)
        entries[key] = VerifiedPriceCacheEntry(key, outcome.price, outcome, line, nowMs)
        while (entries.size > maxEntries) entries.remove(entries.keys.first())
    }

    @Synchronized fun lookup(candidate: SemanticPrice, settingsVersion: String, nowMs: Long): CacheLookup {
        if (!candidate.strong) return CacheLookup(reason = CacheRejectReason.NOT_STRONG)
        val exact = keyFor(candidate.value, candidate.line, settingsVersion)
        val entry = entries[exact]
        if (entry == null) return CacheLookup(reason = CacheRejectReason.MISS)
        if (nowMs - entry.confirmedAtMs > ttlMs) {
            entries.remove(exact)
            return CacheLookup(reason = CacheRejectReason.STALE)
        }
        return CacheLookup(entry)
    }

    @Synchronized fun lookup(candidate: SemanticPrice, contextKey: String, settingsVersion: String, nowMs: Long): CacheLookup {
        if (!candidate.strong) return CacheLookup(reason = CacheRejectReason.NOT_STRONG)
        val exact = keyFor(candidate.value, candidate.line, contextKey, settingsVersion)
        val entry = entries[exact]
        if (entry == null) return CacheLookup(reason = CacheRejectReason.MISS)
        if (nowMs - entry.confirmedAtMs > ttlMs) {
            entries.remove(exact)
            return CacheLookup(reason = CacheRejectReason.STALE)
        }
        return CacheLookup(entry)
    }

    /** Extends a trusted mapping only after the caller re-read its visible semantic price. */
    @Synchronized fun refresh(entry: VerifiedPriceCacheEntry, nowMs: Long): Boolean {
        if (entries[entry.key] !== entry || nowMs < entry.confirmedAtMs) return false
        entries[entry.key] = entry.copy(confirmedAtMs = nowMs)
        return true
    }

    /** Extends a mapping only after its exact context was verified in this frame. */
    @Synchronized fun refreshMatching(candidate: SemanticPrice, contextKey: String, settingsVersion: String, nowMs: Long): VerifiedPriceCacheEntry? {
        if (!candidate.strong) return null
        val exact = keyFor(candidate.value, candidate.line, contextKey, settingsVersion)
        val entry = entries[exact] ?: return null
        if (nowMs < entry.confirmedAtMs || nowMs - entry.confirmedAtMs > ttlMs) return null
        val refreshed = entry.copy(confirmedAtMs = nowMs)
        entries[exact] = refreshed
        return refreshed
    }

    fun cachedOutcome(candidate: SemanticPrice, settingsVersion: String, nowMs: Long): PriceOutcome? =
        lookup(candidate, settingsVersion, nowMs).entry?.outcome?.copy(
            priceBounds = candidate.line.bounds,
            amountBounds = null
        )

    fun keyFor(candidate: SemanticPrice, settingsVersion: String): String = keyFor(candidate.value, candidate.line, settingsVersion)

    private fun keyFor(price: Double, line: SemanticPriceLine, settingsVersion: String): String =
        BigDecimal.valueOf(price).stripTrailingZeros().toPlainString() + "|" +
            line.bounds + "|" + line.text.replace(Regex("\\s+"), "") + "|" + settingsVersion

    private fun keyFor(price: Double, line: SemanticPriceLine, contextKey: String, settingsVersion: String): String =
        BigDecimal.valueOf(price).stripTrailingZeros().toPlainString() + "|" + contextKey + "|" + settingsVersion
}
