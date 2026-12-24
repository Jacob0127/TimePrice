package com.timeprice.app.domain.overlay

import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.OcrBlock
import com.timeprice.app.domain.parser.PriceOutcome
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Horizontal room on the amount's own row, measured relative to the amount token. */
data class InlineRowSpace(val leftExtraPx: Int, val rightExtraPx: Int) {
    fun scaled(scale: Float): InlineRowSpace = InlineRowSpace(
        (leftExtraPx * scale).roundToInt().coerceAtLeast(0),
        (rightExtraPx * scale).roundToInt().coerceAtLeast(0)
    )
}

/** Decides which OCR bounds can actually block horizontal cover expansion. */
object InlineCoverBlockerPolicy {
    private val inlinePriceLabelHint = Regex("(?:预估到手价|到手价|券后价|券后|活动价|会员专享价|会员优惠价|超级会员价|会员价|VIP专享价|VIP会员价|SVIP专享价|SVIP会员价|VIP价|SVIP价|粉丝价|专享价|尊享价|黑卡价|秒杀价|直播价|折后价|促销价|现价|售价|价格|特价|优惠价|一口价|拍下价|补贴价|原价|划线价|市场价|运费)")

    fun resolve(blocks: List<OcrBlock>, outcome: PriceOutcome, anchor: Bounds?): List<Bounds> {
        val amount = anchor ?: return blocks.map { it.bounds }
        val result = mutableListOf<Bounds>()
        val priceLine = outcome.priceBounds
        val lineBlock = blocks.firstOrNull { it.bounds == priceLine }
        // A padded currency-only line is not a label barrier. Only a text line
        // that really carries a sale/negative label owns its non-amount side.
        val lineHasLabel = inlinePriceLabelHint.containsMatchIn(outcome.rawText)
        if (priceLine != null && lineHasLabel) {
            if (priceLine.left < amount.left - 2) {
                result += Bounds(priceLine.left, priceLine.top, amount.left, priceLine.bottom)
            }
            val rawCompact = outcome.rawText.filterNot { it.isWhitespace() }
            val blockCompact = lineBlock?.text?.filterNot { it.isWhitespace() }.orEmpty()
            val hasTrailingText = lineBlock != null && blockCompact.isNotEmpty() && !blockCompact.endsWith(rawCompact)
            if (priceLine.right > amount.right + 2 && hasTrailingText) {
                result += Bounds(amount.right, priceLine.top, priceLine.right, priceLine.bottom)
            }
        }
        val amountArea = (amount.width.toLong() * amount.height.toLong()).coerceAtLeast(1L)
        for (block in blocks) {
            val bounds = block.bounds
            if (priceLine != null && bounds == priceLine) continue
            if (bounds.intersectionArea(amount) * 2 >= amountArea) continue
            result += bounds
        }
        return result
    }
}

enum class InlineTimeForm { FULL_UNITS, COLON }

data class InlineTextPlan(
    val text: String,
    val form: InlineTimeForm,
    val fitted: FittedInlineText,
    val predictedInkHeightPx: Float
)

/**
 * Chooses the largest readable form for the original price row. Normal space
 * keeps explicit 时/分; when the row is genuinely constrained, a duration-style
 * H:MM form avoids shrinking glyph height below the price.
 */
object InlineTextLayoutPolicy {
    const val TARGET_INK_RATIO = 0.90f
    // Calibrated from the M3 v0.4.1 crop: 55px original digits vs 37px ink at
    // a fitted ~41.3px CJK text size (Android sans-serif bold).
    const val CJK_INK_HEIGHT_RATIO = 0.90f
    const val DIGIT_INK_HEIGHT_RATIO = 0.72f
    const val FULL_FORM_ACCEPT_RATIO = 0.88f

    fun preferredTextSizePx(style: PriceVisualStyle, maxHeightPx: Float): Float {
        val targetInk = style.inkHeightPx * TARGET_INK_RATIO
        val fromInk = targetInk / CJK_INK_HEIGHT_RATIO
        val fromHeight = maxHeightPx * 0.94f
        return minOf(style.textSizePx.coerceAtLeast(1f), fromInk, fromHeight).coerceAtLeast(1f)
    }

    fun choose(
        fullText: String,
        alternateText: String,
        preferredSizePx: Float,
        maxWidthPx: Float,
        maxHeightPx: Float,
        minReadablePx: Float
    ): InlineTextPlan {
        val fullFit = InlinePriceTextFitter.fit(fullText, preferredSizePx, maxWidthPx, maxHeightPx, minReadablePx)
        val fullPlan = InlineTextPlan(
            fullText,
            InlineTimeForm.FULL_UNITS,
            fullFit,
            fullFit.textSizePx * CJK_INK_HEIGHT_RATIO
        )
        if (alternateText == fullText || fullFit.textSizePx >= preferredSizePx * FULL_FORM_ACCEPT_RATIO) return fullPlan
        // H:MM contains digits/colon rather than CJK glyphs. Its visible ink is
        // shorter at the same font size, so it needs a proportionally larger
        // font (bounded by the same cover height) to retain target ink height.
        val alternatePreferred = min(
            preferredSizePx * CJK_INK_HEIGHT_RATIO / DIGIT_INK_HEIGHT_RATIO,
            maxHeightPx * 0.94f
        )
        val alternateFit = InlinePriceTextFitter.fit(alternateText, alternatePreferred, maxWidthPx, maxHeightPx, minReadablePx)
        if (alternateFit.textSizePx <= fullFit.textSizePx * 1.06f) return fullPlan
        return InlineTextPlan(
            alternateText,
            InlineTimeForm.COLON,
            alternateFit,
            alternateFit.textSizePx * DIGIT_INK_HEIGHT_RATIO
        )
    }

    fun coverBounds(
        anchor: Bounds,
        verticalCover: Bounds,
        rowSpace: InlineRowSpace?,
        fullDisplayText: String,
        preferredSizePx: Float
    ): Bounds {
        if (rowSpace == null) return verticalCover
        // Either side may be blocked by a label while the other side still has
        // ample background. Use whatever safe width is actually available.
        val baseLeftExtra = min(rowSpace.leftExtraPx, (anchor.left - verticalCover.left).coerceAtLeast(0))
        val baseRightExtra = min(rowSpace.rightExtraPx, (verticalCover.right - anchor.right).coerceAtLeast(0))
        val baseLeft = anchor.left - baseLeftExtra
        val baseRight = anchor.right + baseRightExtra
        val availableBeyondBaseLeft = (rowSpace.leftExtraPx - baseLeftExtra).coerceAtLeast(0)
        val availableBeyondBaseRight = (rowSpace.rightExtraPx - baseRightExtra).coerceAtLeast(0)
        val desiredWidth = ceil(InlinePriceTextFitter.widthUnits(fullDisplayText) * preferredSizePx + 2.0).toInt()
        val addTotal = (desiredWidth - (baseRight - baseLeft)).coerceAtLeast(0)
            .coerceAtMost(availableBeyondBaseLeft + availableBeyondBaseRight)
        var addLeft = min(availableBeyondBaseLeft, addTotal / 2)
        var addRight = min(availableBeyondBaseRight, addTotal - addLeft)
        val remaining = addTotal - addLeft - addRight
        if (remaining > 0) {
            val moreLeft = min(availableBeyondBaseLeft - addLeft, remaining)
            addLeft += moreLeft
            val stillRemaining = remaining - moreLeft
            if (stillRemaining > 0) addRight += min(availableBeyondBaseRight - addRight, stillRemaining)
        }
        return Bounds(baseLeft - addLeft, verticalCover.top, baseRight + addRight, verticalCover.bottom)
    }
}

/**
 * Extends an opaque amount cover horizontally only across contiguous pixels
 * matching the sampled solid background and never past same-row OCR/semantic
 * barriers. Gradient and degraded styles keep the original token-only box.
 */
object InlineRowSpaceAnalyzer {
    private const val HORIZONTAL_PADDING_PX = 3
    private const val COLOR_TOLERANCE = 34.0
    private const val MIN_COLUMN_BACKGROUND_RATIO = 0.86

    fun analyze(
        region: PricePixelRegion,
        anchor: Bounds,
        style: PriceVisualStyle,
        blockers: List<Bounds>,
        maxExpandPerSide: Int,
        verticalPaddingPx: Int = 3
    ): InlineRowSpace? {
        if (style.isDegraded || style.backgroundKind != PriceBackgroundKind.SOLID) return null
        if (region.width <= 0 || region.height <= 0 || anchor.width <= 0 || anchor.height <= 0) return null
        val bg = style.backgroundArgb
        val bgR = (bg ushr 16) and 0xFF
        val bgG = (bg ushr 8) and 0xFF
        val bgB = bg and 0xFF
        val gap = 4

        var leftLimit = max(0, anchor.left - maxExpandPerSide)
        var rightLimit = min(region.width, anchor.right + maxExpandPerSide)
        for (blocker in blockers) {
            if (blocker.width <= 0 || blocker.height <= 0) continue
            val overlapY = min(anchor.bottom, blocker.bottom) - max(anchor.top, blocker.top)
            val sameRow = overlapY >= min(anchor.height, blocker.height) * 0.35f ||
                abs(anchor.centerY - blocker.centerY) <= min(anchor.height, blocker.height) * 0.55f
            if (!sameRow) continue
            if (blocker.right <= anchor.left) leftLimit = max(leftLimit, blocker.right + gap)
            if (blocker.left >= anchor.right) rightLimit = min(rightLimit, blocker.left - gap)
        }

        val safePadLeft = min(HORIZONTAL_PADDING_PX, (anchor.left - leftLimit).coerceAtLeast(0))
        val safePadRight = min(HORIZONTAL_PADDING_PX, (rightLimit - anchor.right).coerceAtLeast(0))
        var finalLeft = anchor.left - safePadLeft
        var finalRight = anchor.right + safePadRight
        val top = (anchor.top - verticalPaddingPx).coerceIn(0, region.height - 1)
        val bottom = (anchor.bottom + verticalPaddingPx).coerceIn(top + 1, region.height)
        val rowCount = bottom - top

        var x = finalLeft - 1
        while (x >= leftLimit && columnMatchesBackground(region, x, top, bottom, bgR, bgG, bgB, rowCount)) {
            finalLeft = x
            x -= 1
        }
        x = finalRight
        while (x < rightLimit && columnMatchesBackground(region, x, top, bottom, bgR, bgG, bgB, rowCount)) {
            finalRight = x + 1
            x += 1
        }
        return InlineRowSpace(
            leftExtraPx = (anchor.left - finalLeft).coerceAtLeast(0),
            rightExtraPx = (finalRight - anchor.right).coerceAtLeast(0)
        )
    }

    private fun columnMatchesBackground(
        region: PricePixelRegion,
        x: Int,
        top: Int,
        bottom: Int,
        bgR: Int,
        bgG: Int,
        bgB: Int,
        rowCount: Int
    ): Boolean {
        var matching = 0
        for (y in top until bottom) {
            val color = region.pixels[y * region.width + x]
            val dr = ((color ushr 16) and 0xFF) - bgR
            val dg = ((color ushr 8) and 0xFF) - bgG
            val db = (color and 0xFF) - bgB
            if (dr * dr + dg * dg + db * db <= COLOR_TOLERANCE * COLOR_TOLERANCE) matching += 1
        }
        return matching.toDouble() / rowCount >= MIN_COLUMN_BACKGROUND_RATIO
    }
}
