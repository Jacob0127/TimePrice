package com.timeprice.app.domain.overlay

import com.timeprice.app.domain.parser.Bounds
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

enum class PriceBackgroundKind { SOLID, GRADIENT, ADAPTIVE_FALLBACK }

enum class PriceFontWeight { NORMAL, MEDIUM, BOLD }

enum class PriceFontWidth { CONDENSED, NORMAL, WIDE }

data class PricePixelRegion(
    val width: Int,
    val height: Int,
    val pixels: IntArray
) {
    init {
        require(width >= 0 && height >= 0 && pixels.size >= width * height) {
            "pixel buffer is smaller than its dimensions"
        }
    }
}

/**
 * In-memory style sampled from a confirmed amount's current authorized frame.
 * Never persisted. A degraded style still carries opaque adaptive colors so
 * the original amount is completely covered.
 */
data class PriceVisualStyle(
    val foregroundArgb: Int,
    val backgroundArgb: Int,
    val backgroundEndArgb: Int? = null,
    val gradientVertical: Boolean = false,
    val backgroundKind: PriceBackgroundKind,
    val textSizePx: Float,
    val inkHeightPx: Int,
    val baselineOffsetPx: Float,
    val horizontalScale: Float = 1f,
    val fontWeight: PriceFontWeight,
    val fontWidth: PriceFontWidth,
    val fontFamily: String,
    val cornerRadiusPx: Float = 0f,
    val confidence: Float,
    val fallbackReason: String? = null
) {
    val isDegraded: Boolean get() = backgroundKind == PriceBackgroundKind.ADAPTIVE_FALLBACK
}

data class FittedInlineText(
    val textSizePx: Float,
    val horizontalScale: Float
) 

/** Keeps compact work-time text fully inside the original amount token. */
object InlinePriceTextFitter {
    fun fit(
        text: String,
        preferredSizePx: Float,
        maxWidthPx: Float,
        maxHeightPx: Float,
        minReadablePx: Float = 12f
    ): FittedInlineText {
        if (preferredSizePx <= 0f || maxWidthPx <= 0f || maxHeightPx <= 0f || text.isEmpty()) {
            return FittedInlineText(preferredSizePx.coerceAtLeast(minReadablePx), 1f)
        }
        val units = widthUnits(text).coerceAtLeast(0.5)
        val heightCap = maxHeightPx * 0.94f
        val preferred = min(preferredSizePx, heightCap)
        val widthIdeal = maxWidthPx / units.toFloat()
        if (widthIdeal >= preferred) return FittedInlineText(preferred, 1f)
        if (widthIdeal >= minReadablePx) return FittedInlineText(widthIdeal, 1f)
        val minimumSize = minReadablePx.coerceAtMost(preferred)
        val rawScale = maxWidthPx / (units.toFloat() * minimumSize)
        if (rawScale >= MIN_HORIZONTAL_SCALE) return FittedInlineText(minimumSize, rawScale.coerceAtMost(1f))
        // Extremely narrow token: keep the readable vertical floor and squeeze
        // horizontally only as much as the actual geometry requires. Never
        // clamp to a wider scale that would overflow into labels or neighbours.
        return FittedInlineText(minimumSize, rawScale.coerceIn(MIN_POSITIVE_HORIZONTAL_SCALE, 1f))
    }

    fun widthUnits(text: String): Double {
        // Duration-style H:MM renders with the system condensed sans family;
        // use its narrower digit/colon advances so the height target is not
        // sacrificed merely because the amount token is narrow.
        val condensedDuration = text.length in 3..8 && ':' in text && text.all { it.isDigit() || it == ':' }
        return text.sumOf { ch ->
            when {
                ch == ' ' -> 0.32
                ch.code >= 0x2E80 -> 1.0
                condensedDuration && ch.isDigit() -> 0.50
                condensedDuration && ch == ':' -> 0.32
                ch in ".,:：，。·" -> 0.42
                ch in "¥￥" -> 0.62
                ch in "0123456789" -> 0.56
                ch.isLetter() -> 0.58
                else -> 0.56
            }
        }
    }

    private const val MIN_HORIZONTAL_SCALE = 0.86f
    private const val MIN_POSITIVE_HORIZONTAL_SCALE = 0.001f
}

/**
 * Pure pixel analyzer for a small amount-token neighborhood. It estimates the
 * nearest matching system sans-serif look without knowing the shopping app's
 * private font. All pixels are supplied by the caller in memory only.
 */
object PriceVisualStyleAnalyzer {
    private data class Rgb(val r: Double, val g: Double, val b: Double)
    private data class BackgroundModel(
        val kind: PriceBackgroundKind,
        val start: Rgb,
        val end: Rgb?,
        val coverage: Double,
        val vertical: Boolean = false
    )
    private data class GradientCandidate(val start: Rgb, val end: Rgb, val distance: Double, val vertical: Boolean)

    fun analyze(region: PricePixelRegion, tokenBounds: Bounds, amountText: String): PriceVisualStyle {
        val token = clampToken(region, tokenBounds)
            ?: return fallbackStyle(tokenBounds, "缺少足够金额像素")
        if (token.width < 4 || token.height < 4) return fallbackStyle(token, "字号过小，无法可靠提取样式")
        val padX = max(3, min(10, token.width / 10))
        val padY = max(3, min(8, token.height / 8))
        val left = (token.left - padX).coerceIn(0, region.width - 1)
        val top = (token.top - padY).coerceIn(0, region.height - 1)
        val right = (token.right + padX).coerceIn(left + 1, region.width)
        val bottom = (token.bottom + padY).coerceIn(top + 1, region.height)

        val dominant = dominantColor(region, left, top, right, bottom)
        val model = estimateBackground(region, left, top, right, bottom, dominant)
        val maxContrastDistance = maxModelDistance(region, left, top, right, bottom, model)

        val fgThreshold = max(30.0, maxContrastDistance * 0.45)
        var fgR = 0.0; var fgG = 0.0; var fgB = 0.0; var weightSum = 0.0
        for (y in top until bottom) for (x in left until right) {
            val pixel = rgb(region.pixels[y * region.width + x])
            val distance = colorDistance(pixel, backgroundAt(model, left, top, right, bottom, x, y))
            if (distance <= fgThreshold) continue
            val weight = (distance - fgThreshold).pow(2)
            fgR += pixel.r * weight; fgG += pixel.g * weight; fgB += pixel.b * weight
            weightSum += weight
        }
        val estimatedForeground = if (weightSum > 0.0) Rgb(fgR / weightSum, fgG / weightSum, fgB / weightSum) else null

        val inkThreshold = max(24.0, maxContrastDistance * 0.32)
        val mask = BooleanArray(token.width * token.height)
        var inkPixels = 0
        var inkLeft = token.width; var inkRight = -1
        var inkTop = token.height; var inkBottom = -1
        for (y in token.top until token.bottom) {
            val row = (y - token.top) * token.width
            for (x in token.left until token.right) {
                val pixel = rgb(region.pixels[y * region.width + x])
                val distance = colorDistance(pixel, backgroundAt(model, left, top, right, bottom, x, y))
                if (distance > inkThreshold) {
                    mask[row + (x - token.left)] = true
                    inkPixels += 1
                    inkLeft = min(inkLeft, x - token.left); inkRight = max(inkRight, x - token.left)
                    inkTop = min(inkTop, y - token.top); inkBottom = max(inkBottom, y - token.top)
                }
            }
        }
        val inkWidth = inkRight - inkLeft + 1
        val inkHeight = inkBottom - inkTop + 1
        val foreground = estimatedForeground
        val backgroundStart = model.start
        val backgroundEnd = model.end
        val contrast = worstContrast(foreground ?: idealForegroundBackground(backgroundStart, backgroundEnd).first, backgroundStart, backgroundEnd)

        if (foreground == null || inkPixels < MIN_INK_PIXELS || inkWidth < 3 || inkHeight < MIN_INK_HEIGHT) {
            return fallbackStyle(
                token = token,
                reason = if (foreground == null || contrast < MIN_READABLE_CONTRAST) "前景背景对比不足"
                else "缺少足够字符像素",
                dominant = backgroundStart,
                textSizePx = if (inkHeight >= 2) inkHeight.toFloat() / DIGIT_INK_HEIGHT_RATIO.toFloat() else token.height / 0.72f,
                baselineOffsetPx = if (inkBottom >= 0) (inkBottom + 1).toFloat() else token.height * 0.82f,
                inkHeight = inkHeight.coerceAtLeast(1)
            )
        }

        val density = inkPixels.toDouble() / max(1, inkWidth * inkHeight)
        var runs = 0
        var row = 0
        while (row < token.height) {
            var column = 0
            while (column < token.width) {
                if (mask[row * token.width + column]) {
                    runs += 1
                    while (column < token.width && mask[row * token.width + column]) column += 1
                } else column += 1
            }
            row += 1
        }
        val strokeRatio = if (runs > 0) inkPixels.toDouble() / runs / inkHeight else 0.0
        val fontWeight = when {
            density >= 0.24 || strokeRatio >= 0.085 -> PriceFontWeight.BOLD
            density >= 0.12 || strokeRatio >= 0.050 -> PriceFontWeight.MEDIUM
            else -> PriceFontWeight.NORMAL
        }
        val glyphCount = max(1, amountText.count { it.isDigit() || it in "¥￥.,元块" })
        val widthRatio = inkWidth.toDouble() / inkHeight
        val expectedRatio = glyphCount * 0.68
        val fontWidth = when {
            widthRatio < expectedRatio * 0.86 -> PriceFontWidth.CONDENSED
            widthRatio > expectedRatio * 1.18 -> PriceFontWidth.WIDE
            else -> PriceFontWidth.NORMAL
        }
        val fontFamily = if (fontWidth == PriceFontWidth.CONDENSED) "sans-serif-condensed" else "sans-serif"
        val textSizePx = (inkHeight.toFloat() / DIGIT_INK_HEIGHT_RATIO.toFloat()).coerceIn(10f, 256f)
        val baselineOffset = (inkBottom + 1).toFloat().coerceIn(1f, token.height.toFloat())
        // Contrast is a hard readability gate above (contrastUnreliable). Once
        // it reaches that gate, it must not push an otherwise clean style below
        // MIN_STYLE_CONFIDENCE: saturated red/orange on white has WCAG contrast
        // near 3.3 but is still a normal, intentional price style.
        val contrastConfidence = (0.40 + (contrast - MIN_READABLE_CONTRAST) / 5.0).coerceIn(0.0, 1.0)
        val confidence = minOf(
            ((model.coverage - 0.50) / 0.38).coerceIn(0.0, 1.0),
            contrastConfidence,
            (inkPixels / 90.0).coerceIn(0.0, 1.0),
            (inkHeight / 16.0).coerceIn(0.0, 1.0)
        )
        val backgroundUnreliable = model.coverage < MIN_BACKGROUND_COVERAGE
        val contrastUnreliable = contrast < MIN_READABLE_CONTRAST
        if (backgroundUnreliable || contrastUnreliable || confidence < MIN_STYLE_CONFIDENCE) {
            val reason = when {
                backgroundUnreliable -> "背景复杂（主色覆盖 ${(model.coverage * 100).toInt()}%）"
                contrastUnreliable -> "前景背景对比不足"
                else -> "样式拟合置信度低"
            }
            // Degraded style returns a solid block using only backgroundStart.
            val adaptiveForeground = ensureContrast(foreground, backgroundStart, null, ADAPTIVE_CONTRAST)
            return PriceVisualStyle(
                foregroundArgb = rgbArgb(adaptiveForeground),
                backgroundArgb = rgbArgb(backgroundStart),
                backgroundEndArgb = null,
                backgroundKind = PriceBackgroundKind.ADAPTIVE_FALLBACK,
                textSizePx = textSizePx,
                inkHeightPx = inkHeight,
                baselineOffsetPx = baselineOffset,
                horizontalScale = 1f,
                fontWeight = fontWeight,
                fontWidth = fontWidth,
                fontFamily = fontFamily,
                cornerRadiusPx = 0f,
                confidence = confidence.toFloat(),
                fallbackReason = reason
            )
        }
        return PriceVisualStyle(
            foregroundArgb = rgbArgb(foreground),
            backgroundArgb = rgbArgb(backgroundStart),
            backgroundEndArgb = backgroundEnd?.let(::rgbArgb),
            gradientVertical = model.vertical,
            backgroundKind = if (model.kind == PriceBackgroundKind.GRADIENT) PriceBackgroundKind.GRADIENT else PriceBackgroundKind.SOLID,
            textSizePx = textSizePx,
            inkHeightPx = inkHeight,
            baselineOffsetPx = baselineOffset,
            horizontalScale = 1f,
            fontWeight = fontWeight,
            fontWidth = fontWidth,
            fontFamily = fontFamily,
            cornerRadiusPx = 0f,
            confidence = confidence.toFloat(),
            fallbackReason = null
        )
    }

    fun fallbackStyle(tokenBounds: Bounds, reason: String): PriceVisualStyle {
        val height = tokenBounds.height.coerceAtLeast(12)
        return PriceVisualStyle(
            foregroundArgb = 0xFFFFF9EA.toInt(),
            backgroundArgb = 0xFF17312B.toInt(),
            backgroundEndArgb = null,
            backgroundKind = PriceBackgroundKind.ADAPTIVE_FALLBACK,
            textSizePx = (height * 0.72f).coerceIn(12f, 96f),
            inkHeightPx = (height * 0.62f).toInt().coerceAtLeast(1),
            baselineOffsetPx = height * 0.82f,
            horizontalScale = 1f,
            fontWeight = PriceFontWeight.MEDIUM,
            fontWidth = PriceFontWidth.NORMAL,
            fontFamily = "sans-serif",
            cornerRadiusPx = 0f,
            confidence = 0f,
            fallbackReason = reason
        )
    }

    private fun fallbackStyle(
        token: Bounds,
        reason: String,
        dominant: Rgb,
        textSizePx: Float,
        baselineOffsetPx: Float,
        inkHeight: Int
    ): PriceVisualStyle {
        val (foreground, _) = idealForegroundBackground(dominant, null)
        return PriceVisualStyle(
            foregroundArgb = rgbArgb(foreground),
            backgroundArgb = rgbArgb(dominant),
            backgroundEndArgb = null,
            backgroundKind = PriceBackgroundKind.ADAPTIVE_FALLBACK,
            textSizePx = textSizePx.coerceIn(10f, 256f),
            inkHeightPx = inkHeight,
            baselineOffsetPx = baselineOffsetPx.coerceIn(1f, token.height.toFloat()),
            horizontalScale = 1f,
            fontWeight = PriceFontWeight.MEDIUM,
            fontWidth = PriceFontWidth.NORMAL,
            fontFamily = "sans-serif",
            cornerRadiusPx = 0f,
            confidence = 0f,
            fallbackReason = reason
        )
    }

    private fun clampToken(region: PricePixelRegion, bounds: Bounds): Bounds? {
        if (region.width <= 0 || region.height <= 0) return null
        val left = bounds.left.coerceIn(0, region.width - 1)
        val top = bounds.top.coerceIn(0, region.height - 1)
        val right = bounds.right.coerceIn(left + 1, region.width)
        val bottom = bounds.bottom.coerceIn(top + 1, region.height)
        return Bounds(left, top, right, bottom).takeIf { it.width > 0 && it.height > 0 }
    }

    private fun dominantColor(region: PricePixelRegion, left: Int, top: Int, right: Int, bottom: Int): Rgb {
        val buckets = HashMap<Int, DoubleArray>()
        for (y in top until bottom) for (x in left until right) {
            val c = rgb(region.pixels[y * region.width + x])
            val key = ((c.r.toInt() ushr 4) shl 8) or ((c.g.toInt() ushr 4) shl 4) or (c.b.toInt() ushr 4)
            val sum = buckets.getOrPut(key) { DoubleArray(4) }
            sum[0] += c.r; sum[1] += c.g; sum[2] += c.b; sum[3] += 1.0
        }
        val best = buckets.values.maxByOrNull { it[3] } ?: return Rgb(255.0, 255.0, 255.0)
        return Rgb(best[0] / best[3], best[1] / best[3], best[2] / best[3])
    }

    private fun estimateBackground(
        region: PricePixelRegion,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        dominant: Rgb
    ): BackgroundModel {
        val distances = ArrayList<Double>((right - left) * (bottom - top))
        for (y in top until bottom) for (x in left until right) {
            distances += colorDistance(rgb(region.pixels[y * region.width + x]), dominant)
        }
        distances.sort()
        val median = distances.getOrElse(distances.size / 2) { 0.0 }
        val backgroundTolerance = max(24.0, median * 1.65 + 8.0)
        val total = distances.size.coerceAtLeast(1)
        val solidCoverage = distances.count { it <= SOLID_BG_TOLERANCE }.toDouble() / total

        val width = right - left; val height = bottom - top
        val bands = Array(4) { DoubleArray(4) }
        for (y in top until bottom) for (x in left until right) {
            val pixel = rgb(region.pixels[y * region.width + x])
            if (colorDistance(pixel, dominant) > backgroundTolerance) continue
            val nx = (x - left).toDouble() / max(1, width - 1)
            val ny = (y - top).toDouble() / max(1, height - 1)
            val band = if (nx < 0.22) 0 else if (nx > 0.78) 1 else if (ny < 0.22) 2 else if (ny > 0.78) 3 else -1
            if (band >= 0) {
                val sum = bands[band]; sum[0] += pixel.r; sum[1] += pixel.g; sum[2] += pixel.b; sum[3] += 1.0
            }
        }
        fun mean(band: Int, fallback: Rgb): Rgb {
            val s = bands[band]
            return if (s[3] > 0.0) Rgb(s[0] / s[3], s[1] / s[3], s[2] / s[3]) else fallback
        }
        val leftColor = mean(0, dominant)
        val rightColor = mean(1, dominant)
        val topColor = mean(2, dominant)
        val bottomColor = mean(3, dominant)
        val horizontal = Rgb((leftColor.r + rightColor.r) / 2, (leftColor.g + rightColor.g) / 2, (leftColor.b + rightColor.b) / 2)
        val vertical = Rgb((topColor.r + bottomColor.r) / 2, (topColor.g + bottomColor.g) / 2, (topColor.b + bottomColor.b) / 2)
        val gradientCandidates = listOf(
            GradientCandidate(leftColor, rightColor, colorDistance(leftColor, rightColor), vertical = false),
            GradientCandidate(topColor, bottomColor, colorDistance(topColor, bottomColor), vertical = true)
        ).filter { it.distance >= 14.0 }
        var bestGradient: BackgroundModel? = null
        for (candidate in gradientCandidates) {
            val start = candidate.start
            val end = candidate.end
            var close = 0
            for (y in top until bottom) for (x in left until right) {
                val nx = ((x - left) + 0.5) / max(1, width)
                val ny = ((y - top) + 0.5) / max(1, height)
                val expected = mix(start, end, if (candidate.vertical) ny else nx)
                val pixel = rgb(region.pixels[y * region.width + x])
                if (colorDistance(pixel, expected) <= 30.0) close += 1
            }
            val coverage = close.toDouble() / total
            if (bestGradient == null || coverage > bestGradient.coverage) {
                bestGradient = BackgroundModel(PriceBackgroundKind.GRADIENT, start, end, coverage, candidate.vertical)
            }
        }
        if (bestGradient != null && bestGradient.coverage >= solidCoverage + 0.025 && bestGradient.coverage >= 0.64) {
            return bestGradient
        }
        return BackgroundModel(PriceBackgroundKind.SOLID, dominant, null, solidCoverage)
    }

    private fun backgroundAt(model: BackgroundModel, left: Int, top: Int, right: Int, bottom: Int, x: Int, y: Int): Rgb {
        if (model.kind != PriceBackgroundKind.GRADIENT || model.end == null) return model.start
        val nx = ((x - left) + 0.5) / max(1, right - left)
        val ny = ((y - top) + 0.5) / max(1, bottom - top)
        return mix(model.start, model.end, if (model.vertical) ny else nx)
    }

    private fun maxModelDistance(region: PricePixelRegion, left: Int, top: Int, right: Int, bottom: Int, model: BackgroundModel): Double {
        var maxValue = 0.0
        for (y in top until bottom) for (x in left until right) {
            val pixel = rgb(region.pixels[y * region.width + x])
            maxValue = max(maxValue, colorDistance(pixel, backgroundAt(model, left, top, right, bottom, x, y)))
        }
        return maxValue
    }

    private fun worstContrast(foreground: Rgb, start: Rgb, end: Rgb?): Double =
        min(contrastRatio(foreground, start), if (end != null) contrastRatio(foreground, end) else Double.MAX_VALUE)

    private fun ensureContrast(foreground: Rgb, start: Rgb, end: Rgb?, target: Double): Rgb {
        // ARGB is integer-quantized before rendering. Always verify contrast on
        // those exact rounded colors, not on pre-quantization doubles.
        val roundedBackground = rgb(rgbArgb(start))
        val roundedEnd = end?.let { rgb(rgbArgb(it)) }
        val roundedForeground = rgb(rgbArgb(foreground))
        fun meets(candidate: Rgb): Boolean = worstContrast(candidate, roundedBackground, roundedEnd) >= target
        if (meets(roundedForeground)) return roundedForeground

        val black = Rgb(0.0, 0.0, 0.0)
        val white = Rgb(255.0, 255.0, 255.0)
        val blackContrast = worstContrast(black, roundedBackground, roundedEnd)
        val whiteContrast = worstContrast(white, roundedBackground, roundedEnd)
        val targetColor = if (blackContrast >= whiteContrast) black else white
        for (step in 1..40) {
            val t = step / 40.0
            val candidate = rgb(rgbArgb(mix(roundedForeground, targetColor, t)))
            if (meets(candidate)) return candidate
        }
        return if (meets(targetColor)) targetColor else if (blackContrast >= whiteContrast) black else white
    }

    private fun idealForegroundBackground(start: Rgb, end: Rgb?): Pair<Rgb, Rgb> {
        val roundedStart = rgb(rgbArgb(start))
        val roundedEnd = end?.let { rgb(rgbArgb(it)) }
        val black = Rgb(0.0, 0.0, 0.0)
        val white = Rgb(255.0, 255.0, 255.0)
        val foreground = if (worstContrast(black, roundedStart, roundedEnd) >= worstContrast(white, roundedStart, roundedEnd)) {
            black
        } else white
        return foreground to start
    }

    private fun rgb(argb: Int): Rgb = Rgb(
        ((argb ushr 16) and 0xFF).toDouble(),
        ((argb ushr 8) and 0xFF).toDouble(),
        (argb and 0xFF).toDouble()
    )

    private fun rgbArgb(c: Rgb): Int = (0xFF shl 24) or
        ((c.r.coerceIn(0.0, 255.0).toInt() and 0xFF) shl 16) or
        ((c.g.coerceIn(0.0, 255.0).toInt() and 0xFF) shl 8) or
        (c.b.coerceIn(0.0, 255.0).toInt() and 0xFF)

    private fun mix(a: Rgb, b: Rgb, t: Double): Rgb = Rgb(
        a.r * (1 - t) + b.r * t, a.g * (1 - t) + b.g * t, a.b * (1 - t) + b.b * t
    )

    private fun colorDistance(a: Rgb, b: Rgb): Double {
        val dr = a.r - b.r; val dg = a.g - b.g; val db = a.b - b.b
        return sqrt(dr * dr + dg * dg + db * db)
    }

    private fun luminance(c: Rgb): Double {
        fun channel(v: Double): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.r) + 0.7152 * channel(c.g) + 0.0722 * channel(c.b)
    }

    private fun contrastRatio(a: Rgb, b: Rgb): Double {
        val la = luminance(a); val lb = luminance(b)
        val high = max(la, lb); val low = min(la, lb)
        return (high + 0.05) / (low + 0.05)
    }

    fun contrastRatioArgb(firstArgb: Int, secondArgb: Int): Double =
        contrastRatio(rgb(firstArgb), rgb(secondArgb))

    private const val DIGIT_INK_HEIGHT_RATIO = 0.72
    private const val MIN_INK_PIXELS = 18
    private const val MIN_INK_HEIGHT = 5
    private const val MIN_BACKGROUND_COVERAGE = 0.70
    private const val MIN_READABLE_CONTRAST = 3.0
    private const val ADAPTIVE_CONTRAST = 4.5
    private const val MIN_STYLE_CONFIDENCE = 0.32
    private const val SOLID_BG_TOLERANCE = 28.0
}
