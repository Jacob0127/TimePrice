package com.timeprice.app.domain.overlay

import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.OcrBlock
import com.timeprice.app.domain.parser.PriceOutcome
import com.timeprice.app.domain.parser.PriceOutcomeType
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class OverlayPoint(val x: Int, val y: Int)

/** Geometry for the opaque time block that replaces a confirmed price line. */
object CoverLayout {
    /**
     * Expands the OCR line box just enough to hide anti-aliased glyph edges.
     * The result never extends beyond the physical screen.
     */
    fun bounds(
        anchor: Bounds,
        screenWidth: Int,
        screenHeight: Int,
        paddingX: Int,
        paddingY: Int
    ): Bounds? {
        if (screenWidth <= 0 || screenHeight <= 0 || anchor.width <= 0 || anchor.height <= 0) return null
        val left = (anchor.left - paddingX).coerceIn(0, screenWidth)
        val top = (anchor.top - paddingY).coerceIn(0, screenHeight)
        val right = (anchor.right + paddingX).coerceIn(0, screenWidth)
        val bottom = (anchor.bottom + paddingY).coerceIn(0, screenHeight)
        if (right - left < 2 || bottom - top < 2) return null
        return Bounds(left, top, right, bottom)
    }
}

/**
 * Pure screen-space placement for the compact time label. The original price
 * must stay readable: a candidate that touches the price is never returned.
 */
object FloatingLabelLayout {
    fun place(
        anchor: Bounds,
        labelWidth: Int,
        labelHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        gap: Int,
        edge: Int,
        topInset: Int = 0
    ): OverlayPoint? {
        if (labelWidth <= 0 || labelHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) return null
        val safeLeft = edge.coerceAtLeast(0)
        val safeTop = (edge + topInset).coerceAtLeast(0)
        val maxX = screenWidth - edge - labelWidth
        val maxY = screenHeight - edge - labelHeight
        if (maxX < safeLeft || maxY < safeTop) return null
        val candidates = listOf(
            // Beside the amount, centred on the same baseline area.
            OverlayPoint(anchor.right + gap, anchor.centerY - labelHeight / 2),
            // On the left if the price is close to the right edge.
            OverlayPoint(anchor.left - gap - labelWidth, anchor.centerY - labelHeight / 2),
            // Under the amount, aligned to its left edge.
            OverlayPoint(anchor.left, anchor.bottom + gap),
            // Above only as a last safe resort.
            OverlayPoint(anchor.left, anchor.top - gap - labelHeight)
        )
        for (candidate in candidates) {
            if (candidate.x !in safeLeft..maxX || candidate.y !in safeTop..maxY) continue
            val label = Bounds(candidate.x, candidate.y, candidate.x + labelWidth, candidate.y + labelHeight)
            if (label.intersects(anchor)) continue
            return candidate
        }
        return null
    }

    private fun Bounds.intersects(other: Bounds): Boolean =
        left < other.right && right > other.left && top < other.bottom && bottom > other.top
}

/** Converts OCR coordinates back to physical screen pixels after capture scaling. */
object CaptureCoordinateMapper {
    fun toScreen(
        bounds: Bounds,
        frameWidth: Int,
        frameHeight: Int,
        screenWidth: Int,
        screenHeight: Int
    ): Bounds? {
        if (frameWidth <= 0 || frameHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) return null
        val sx = screenWidth.toDouble() / frameWidth
        val sy = screenHeight.toDouble() / frameHeight
        val mapped = Bounds(
            (bounds.left * sx).roundToInt().coerceIn(0, screenWidth),
            (bounds.top * sy).roundToInt().coerceIn(0, screenHeight),
            (bounds.right * sx).roundToInt().coerceIn(0, screenWidth),
            (bounds.bottom * sy).roundToInt().coerceIn(0, screenHeight)
        )
        return mapped.takeIf { it.width > 0 && it.height > 0 }
    }
}

/**
 * A confirmed result is kept while it still describes the screen. Background
 * OCR misses do not erase it; a different price or a vanished anchor does.
 */
data class ConfirmedPriceView(
    val price: Double,
    val frameAnchor: Bounds,
    val screenAnchor: Bounds,
    val frameWidth: Int,
    val frameHeight: Int
)

/** What a frame tells us about the previously confirmed label. */
enum class LiveDisplayDecision { KEEP, FOLLOW, HIDE }

object LiveDisplayTransition {
    /** A new price must be confirmed before it replaces the readable result. */
    fun onCandidate(previousPrice: Double?, candidatePrice: Double, candidateConfirmed: Boolean): LiveDisplayDecision {
        if (previousPrice == null) return LiveDisplayDecision.HIDE
        if (candidateConfirmed && previousPrice != candidatePrice) return LiveDisplayDecision.HIDE
        return LiveDisplayDecision.KEEP
    }

    /** Never let an invisible or changed amount keep an obsolete label. */
    fun onAnchor(anchorVisible: Boolean, missingForMs: Long, differentPriceVisible: Boolean, graceMs: Long): LiveDisplayDecision {
        if (anchorVisible) return LiveDisplayDecision.KEEP
        if (differentPriceVisible) return LiveDisplayDecision.HIDE
        return if (missingForMs >= graceMs) LiveDisplayDecision.HIDE else LiveDisplayDecision.KEEP
    }
}

object LivePricePolicy {
    private val numeric = Regex("""(?<![0-9])(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\.[0-9]{1,2})?(?![0-9])""")

    /**
     * Returns true when the previous confirmed amount is still present near its
     * confirmed OCR anchor. This guards against leaving an old label over a
     * different product while scrolling or changing specifications.
     */
    fun locateAnchor(previous: ConfirmedPriceView, blocks: List<OcrBlock>): Bounds? {
        if (blocks.isEmpty()) return null
        val anchor = previous.frameAnchor
        val padX = max(16, anchor.width / 2)
        val padY = max(12, anchor.height)
        val zone = Bounds(anchor.left - padX, anchor.top - padY, anchor.right + padX, anchor.bottom + padY)
        val expected = BigDecimal.valueOf(previous.price).stripTrailingZeros().toPlainString()
        val anchored = blocks.filter { block ->
            val b = block.bounds
            val overlaps = b.left <= zone.right && b.right >= zone.left && b.top <= zone.bottom && b.bottom >= zone.top
            overlaps && numeric.findAll(block.text.replace(" ", "")).any { token ->
                val normalized = token.value.replace(",", "")
                val decimal = normalized.toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString()
                decimal == expected
            }
        }.minByOrNull { block ->
            val dx = block.bounds.centerX - anchor.centerX
            val dy = block.bounds.centerY - anchor.centerY
            dx.toLong() * dx + dy.toLong() * dy
        }?.bounds ?: return null
        val distance = abs(anchored.centerX - anchor.centerX) + abs(anchored.centerY - anchor.centerY)
        return anchored.takeIf { distance <= max(previous.frameHeight, previous.frameWidth) * 0.28 }
    }

    fun isAnchorSupported(previous: ConfirmedPriceView, blocks: List<OcrBlock>): Boolean =
        locateAnchor(previous, blocks) != null

    /** Whether a different confirmed amount occupies the previous price's position. */
    fun isNearAnchor(anchor: Bounds, candidate: Bounds): Boolean {
        val dx = abs(candidate.centerX - anchor.centerX)
        val dy = abs(candidate.centerY - anchor.centerY)
        // A different amount anywhere in the same price band (including a
        // shorter replacement such as ¥680 -> ¥100) invalidates the old cover.
        return dx <= max(24, anchor.width) && dy <= max(18, anchor.height)
    }

    /**
     * Accessibility exposes the whole text node (label + amount), which is too
     * wide to use as a cover. Reuse a previously OCR-measured amount box only
     * when it still lies on the same node row and the new amount has the same
     * digit count. Otherwise the caller should remove the cover and re-measure
     * via OCR instead of covering the label.
     */
    fun canReuseAmountAnchor(previous: ConfirmedPriceView, newPrice: Double, accessibilityLine: Bounds): Boolean {
        val old = previous.frameAnchor
        val sameRow = old.centerY >= accessibilityLine.top - max(12, accessibilityLine.height)
            && old.centerY <= accessibilityLine.bottom + max(12, accessibilityLine.height)
        val insideLine = old.left >= accessibilityLine.left && old.right <= accessibilityLine.right
        if (!sameRow || !insideLine) return false
        return digitCount(previous.price) == digitCount(newPrice)
    }

    /**
     * A new amount can be wider, narrower or have more digits. With an opaque
     * cover active accessibility cannot supply character-level boxes, so the
     * cover must be withdrawn and OCR must re-measure from the exposed frame.
     */
    fun needsAccessibilityRemeasure(previousPrice: Double?, newPrice: Double): Boolean =
        previousPrice == null || previousPrice != newPrice

    private fun digitCount(price: Double): Int =
        BigDecimal.valueOf(price).stripTrailingZeros().toPlainString().count { it.isDigit() }

    /** Follow the actual price while scrolling. A different amount is never followed. */
    fun followAnchor(previous: ConfirmedPriceView, located: Bounds, blocks: List<OcrBlock>): Bounds? {
        if (!isAnchorSupported(previous.copy(frameAnchor = located), blocks)) return null
        val dx = abs(located.centerX - previous.frameAnchor.centerX)
        val dy = abs(located.centerY - previous.frameAnchor.centerY)
        // Small OCR noise stays still; a larger coherent movement is a scroll.
        if (dx <= max(10, located.width / 4) && dy <= max(10, located.height / 4)) return previous.frameAnchor
        return located
    }

    /** Small OCR coordinate jitter should not make a readable label jump around. */
    fun chooseAnchor(previous: ConfirmedPriceView?, price: Double, newAnchor: Bounds, frameWidth: Int, frameHeight: Int): Bounds {
        if (previous == null || previous.price != price || previous.frameWidth != frameWidth || previous.frameHeight != frameHeight) {
            return newAnchor
        }
        val old = previous.frameAnchor
        val dx = abs(old.centerX - newAnchor.centerX)
        val dy = abs(old.centerY - newAnchor.centerY)
        val toleranceX = max(12, old.width / 3)
        val toleranceY = max(12, old.height)
        return if (dx <= toleranceX && dy <= toleranceY) old else newAnchor
    }

    fun shouldReplaceDisplayed(previous: ConfirmedPriceView?, outcome: PriceOutcome, blocks: List<OcrBlock>, frameWidth: Int, frameHeight: Int): Boolean {
        if (outcome.type != PriceOutcomeType.PRICE || outcome.price == null || outcome.priceBounds == null) return false
        val previousPrice = previous?.price
        return previousPrice == null || previousPrice != outcome.price || !isAnchorSupported(previous, blocks)
    }
}

/** Short, high-contrast wording for the price-adjacent label. */
object CompactWorkTimeFormatter {
    /** In-place typography: no spaces and explicit 时/分 units, e.g. 9时58分 / 48分 / 10时. */
    fun inlineDuration(minutes: Long): String {
        if (minutes <= 0L) return "不足1分"
        if (minutes < 60L) return "${minutes}分"
        val hours = minutes / 60L
        val rest = minutes % 60L
        return if (rest == 0L) "${hours}时" else "${hours}时${rest}分"
    }

    /** Short duration-style fallback used only when an amount row is extremely narrow. */
    fun inlineAlternateDuration(minutes: Long): String {
        if (minutes < 60L || minutes % 60L == 0L) return inlineDuration(minutes)
        val hours = minutes / 60L
        val rest = minutes % 60L
        return "$hours:${rest.toString().padStart(2, '0')}"
    }

    fun inlineWorkDays(days: Double): String {
        if (!days.isFinite() || days <= 0.0) return "不足0.01天"
        val rounded = BigDecimal.valueOf(days).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros()
        if (rounded.signum() == 0) return "不足0.01天"
        return rounded.toPlainString() + "天"
    }

    fun duration(minutes: Long): String {
        if (minutes <= 0L) return "不足1分钟"
        if (minutes < 60L) return "$minutes 分钟"
        val hours = minutes / 60L
        val rest = minutes % 60L
        return if (rest == 0L) "$hours 小时" else "$hours 小时 $rest 分"
    }

    fun workDays(days: Double): String {
        if (!days.isFinite() || days <= 0.0) return "不足 0.01 天"
        val rounded = BigDecimal.valueOf(days).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros()
        if (rounded.signum() == 0) return "不足 0.01 天"
        return rounded.toPlainString() + " 个工作日"
    }
}

