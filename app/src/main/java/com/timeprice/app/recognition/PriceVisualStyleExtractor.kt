package com.timeprice.app.recognition

import android.graphics.Bitmap
import com.timeprice.app.domain.overlay.PricePixelRegion
import com.timeprice.app.domain.overlay.InlineRowSpace
import com.timeprice.app.domain.overlay.InlineRowSpaceAnalyzer
import com.timeprice.app.domain.overlay.PriceVisualStyle
import com.timeprice.app.domain.overlay.PriceVisualStyleAnalyzer
import com.timeprice.app.domain.parser.Bounds
import kotlin.math.max

/** Reads only the small amount neighborhood into a transient IntArray; nothing is saved. */
data class PriceVisualSample(val style: PriceVisualStyle, val rowSpace: InlineRowSpace?)

object PriceVisualStyleExtractor {
    fun extract(bitmap: Bitmap, amountBounds: Bounds?, amountText: String): PriceVisualStyle {
        val anchor = amountBounds ?: return PriceVisualStyleAnalyzer.fallbackStyle(Bounds(0, 0, 1, 1), "缺少金额位置")
        if (bitmap.width <= 0 || bitmap.height <= 0 || anchor.width <= 0 || anchor.height <= 0) {
            return PriceVisualStyleAnalyzer.fallbackStyle(anchor, "缺少足够金额像素")
        }
        return runCatching {
            val pad = max(10, anchor.height / 5)
            val left = (anchor.left - pad).coerceIn(0, bitmap.width - 1)
            val top = (anchor.top - pad).coerceIn(0, bitmap.height - 1)
            val right = (anchor.right + pad).coerceIn(left + 1, bitmap.width)
            val bottom = (anchor.bottom + pad).coerceIn(top + 1, bitmap.height)
            val width = right - left
            val height = bottom - top
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, left, top, width, height)
            val localToken = Bounds(anchor.left - left, anchor.top - top, anchor.right - left, anchor.bottom - top)
            PriceVisualStyleAnalyzer.analyze(PricePixelRegion(width, height, pixels), localToken, amountText)
        }.getOrElse {
            PriceVisualStyleAnalyzer.fallbackStyle(anchor, "像素采样失败，使用自适应实色块")
        }
    }

    /** Adds same-row horizontal background room to the transient in-memory style sample. */
    fun extractSample(
        bitmap: Bitmap,
        amountBounds: Bounds?,
        amountText: String,
        blockers: List<Bounds>
    ): PriceVisualSample {
        val style = extract(bitmap, amountBounds, amountText)
        val anchor = amountBounds ?: return PriceVisualSample(style, null)
        val rowSpace = runCatching {
            if (style.isDegraded || bitmap.width <= 0 || bitmap.height <= 0) return@runCatching null
            val padY = max(3, kotlin.math.min(8, anchor.height / 8))
            val top = (anchor.top - padY).coerceIn(0, bitmap.height - 1)
            val bottom = (anchor.bottom + padY).coerceIn(top + 1, bitmap.height)
            val height = bottom - top
            val pixels = IntArray(bitmap.width * height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, top, bitmap.width, height)
            val localAnchor = Bounds(anchor.left, anchor.top - top, anchor.right, anchor.bottom - top)
            val localBlockers = blockers.map { b ->
                Bounds(b.left, b.top - top, b.right, b.bottom - top)
            }
            InlineRowSpaceAnalyzer.analyze(
                region = PricePixelRegion(bitmap.width, height, pixels),
                anchor = localAnchor,
                style = style,
                blockers = localBlockers,
                maxExpandPerSide = max(anchor.width, anchor.height * 2),
                verticalPaddingPx = padY
            )
        }.getOrNull()
        return PriceVisualSample(style, rowSpace)
    }
}
