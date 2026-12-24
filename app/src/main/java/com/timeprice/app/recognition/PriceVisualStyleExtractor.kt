package com.timeprice.app.recognition

import android.graphics.Bitmap
import com.timeprice.app.domain.overlay.PricePixelRegion
import com.timeprice.app.domain.overlay.PriceVisualStyle
import com.timeprice.app.domain.overlay.PriceVisualStyleAnalyzer
import com.timeprice.app.domain.parser.Bounds
import kotlin.math.max

/** Reads only the small amount neighborhood into a transient IntArray; nothing is saved. */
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
}
