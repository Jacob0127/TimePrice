package com.timeprice.app.domain.overlay

import com.timeprice.app.domain.parser.Bounds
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
        val alternateFit = InlinePriceTextFitter.fit(alternateText, preferredSizePx, maxWidthPx, maxHeightPx, minReadablePx)
        if (alternateFit.textSizePx <= fullFit.textSizePx * 1.06f) return fullPlan
        return InlineTextPlan(
            alternateText,
            InlineTimeForm.COLON,
            alternateFit,
            alternateFit.textSizePx * CJK_INK_HEIGHT_RATIO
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
