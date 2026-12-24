package com.timeprice.app.domain.parser

/**
 * Rebuilds price lines from accessibility nodes that expose a sale label and
 * its amount as separate siblings (for example "到手价：" + "¥100"). The
 * operation is deliberately geometric and local: nodes are combined only when
 * they share a baseline, sit inside the same compact row gap and are a label /
 * amount pair. Bare numbers are never promoted to prices by themselves.
 */
object AccessibilityPriceLineAssembler {
    private val currencyOnly = Regex("^(?:¥|￥|CN¥|CNY|RMB)$", RegexOption.IGNORE_CASE)
    private val numericOnly = Regex("^(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]{1,2})?$")
    private val numberWithCurrencyOrUnit = Regex(
        "^(?:(?:¥|￥|CN¥|CNY|RMB)\\s*(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]{1,2})?|(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]{1,2})?\\s*(?:元|块))$",
        RegexOption.IGNORE_CASE
    )
    private val embeddedPrice = Regex(
        "(?:¥|￥|CN¥|CNY|RMB|元|块|到手价|活动价|现价|售价|券后|会员价|价格|原价|划线价|运费|优惠券|优惠价|促销价|特价)",
        RegexOption.IGNORE_CASE
    )
    private val hasDigit = Regex("[0-9]")

    private data class ResolvedAmount(val text: String, val bounds: Bounds, val indices: Set<Int>, val standaloneSafe: Boolean)

    fun assemble(rawBlocks: List<OcrBlock>): List<OcrBlock> {
        val blocks = rawBlocks.mapNotNull { block ->
            val text = block.text.trim().replace(Regex("\\s+"), " ")
            if (text.isEmpty() || text.length > 140 || block.bounds.width <= 0 || block.bounds.height <= 0) null
            else OcrBlock(text, block.bounds)
        }
        if (blocks.isEmpty()) return emptyList()

        val labelIndices = blocks.indices.filter { PriceParser.standaloneLabelKind(blocks[it].text) != null }
        val amountIndices = blocks.indices.filter { it !in labelIndices && looksLikeAmountNode(blocks[it].text) }
        if (labelIndices.isEmpty()) {
            return blocks.filter { it.isStandalonePriceValue() }.distinctBy { normalized(it.text) + "@" + it.bounds }
        }

        val resolvedAmounts = amountIndices.map { resolveAmount(it, blocks, amountIndices) }
            .distinctBy { normalized(it.text) + "@" + it.bounds }
        val pairs = pairMutuallyNearest(labelIndices, blocks, resolvedAmounts)

        val consumed = mutableSetOf<Int>()
        val out = mutableListOf<OcrBlock>()
        pairs.forEach { (labelIndex, amount) ->
            consumed += labelIndex
            consumed += amount.indices
            val label = blocks[labelIndex]
            val text = label.text.trim() + (if (amount.text.startsWith("¥") || amount.text.startsWith("￥")) "" else " ") + amount.text
            out += OcrBlock(text, union(label.bounds, amount.bounds))
        }
        for (index in blocks.indices) {
            if (index in consumed) continue
            val block = blocks[index]
            if (PriceParser.standaloneLabelKind(block.text) != null) continue
            if (block.isStandalonePriceValue()) out += block
        }
        return out.distinctBy { normalized(it.text) + "@" + it.bounds }
    }

    private fun pairMutuallyNearest(
        labelIndices: List<Int>,
        blocks: List<OcrBlock>,
        amounts: List<ResolvedAmount>
    ): List<Pair<Int, ResolvedAmount>> {
        if (amounts.isEmpty()) return emptyList()
        val labelBest = mutableMapOf<Int, Pair<Int, Double>>()
        val amountBest = mutableMapOf<Int, Pair<Int, Double>>()
        for (li in labelIndices) {
            val label = blocks[li]
            for ((ai, amount) in amounts.withIndex()) {
                val score = pairScore(label.bounds, amount.bounds) ?: continue
                if (score < (labelBest[li]?.second ?: Double.MAX_VALUE)) labelBest[li] = ai to score
                if (score < (amountBest[ai]?.second ?: Double.MAX_VALUE)) amountBest[ai] = li to score
            }
        }
        return labelBest.mapNotNull { (labelIndex, best) ->
            val (amountIndex, _) = best
            val reverse = amountBest[amountIndex]?.first
            if (reverse == labelIndex) labelIndex to amounts[amountIndex] else null
        }.sortedBy { it.first }
    }

    /** Scores only same-row, compact neighbours; ties are broken conservatively. */
    private fun pairScore(label: Bounds, amount: Bounds): Double? {
        val rowTolerance = maxOf(6, minOf(label.height, amount.height) / 2)
        val dy = kotlin.math.abs(label.centerY - amount.centerY)
        if (dy > rowTolerance) return null
        val horizontalGap = when {
            label.right <= amount.left -> amount.left - label.right
            amount.right <= label.left -> label.left - amount.right
            else -> 0
        }
        val maxGap = maxOf(42, maxOf(label.height, amount.height))
        if (horizontalGap > maxGap) return null
        return dy * 4.0 + horizontalGap
    }

    private fun resolveAmount(index: Int, blocks: List<OcrBlock>, amountIndices: List<Int>): ResolvedAmount {
        val block = blocks[index]
        if (!currencyOnly.matches(block.text)) {
            return ResolvedAmount(block.text, block.bounds, setOf(index), block.isStandalonePriceValue())
        }
        val numeric = amountIndices.asSequence()
            .filter { it != index && numericOnly.matches(blocks[it].text) }
            .filter { kotlin.math.abs(blocks[it].bounds.centerY - block.bounds.centerY) <= maxOf(6, block.bounds.height / 2) }
            .map { it to horizontalGap(block.bounds, blocks[it].bounds) }
            .filter { it.second <= maxOf(16, block.bounds.height) }
            .minByOrNull { it.second }
        if (numeric != null) {
            val other = blocks[numeric.first]
            val symbolFirst = block.bounds.left <= other.bounds.left
            return ResolvedAmount(
                if (symbolFirst) block.text + other.text else other.text + block.text,
                union(block.bounds, other.bounds),
                setOf(index, numeric.first),
                standaloneSafe = true
            )
        }
        return ResolvedAmount(block.text, block.bounds, setOf(index), standaloneSafe = false)
    }

    private fun horizontalGap(a: Bounds, b: Bounds): Int = when {
        a.right <= b.left -> b.left - a.right
        b.right <= a.left -> a.left - b.right
        else -> 0
    }

    private fun looksLikeAmountNode(text: String): Boolean =
        currencyOnly.matches(text) || numericOnly.matches(text) || numberWithCurrencyOrUnit.matches(text)

    private fun OcrBlock.isStandalonePriceValue(): Boolean {
        if (!hasDigit.containsMatchIn(text)) return false
        if (numberWithCurrencyOrUnit.matches(text)) return true
        return embeddedPrice.containsMatchIn(text)
    }

    private fun union(a: Bounds, b: Bounds): Bounds =
        Bounds(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))

    private fun normalized(value: String): String = value.replace(Regex("\\s+"), "")
}
