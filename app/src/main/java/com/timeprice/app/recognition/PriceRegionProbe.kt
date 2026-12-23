package com.timeprice.app.recognition

import android.graphics.Bitmap

/** Small binary descriptor of the glyph/background pattern inside a known price band. */
data class RegionFingerprint(val bits: Long, val cellCount: Int) {
    fun similarity(other: RegionFingerprint): Double {
        if (cellCount <= 0 || cellCount != other.cellCount) return 0.0
        val mask = if (cellCount >= 64) -1L else (1L shl cellCount) - 1L
        val different = java.lang.Long.bitCount((bits xor other.bits) and mask)
        return 1.0 - different.toDouble() / cellCount
    }

    companion object {
        private const val CELL_COUNT = 36

        fun fromLuma(lumas: IntArray): RegionFingerprint? {
            if (lumas.size != CELL_COUNT) return null
            val sorted = lumas.sortedArray()
            val threshold = (sorted[CELL_COUNT / 4] + sorted[CELL_COUNT * 3 / 4]) / 2
            var bits = 0L
            for (i in lumas.indices) if (lumas[i] > threshold) bits = bits or (1L shl i)
            return RegionFingerprint(bits, CELL_COUNT)
        }
    }
}

/**
 * A pre-OCR gate, not a price recognizer. It only says whether the already
 * verified amount region still looks like the same glyph raster. OCR then
 * re-reads the small region; the cache is consulted only with its semantic text.
 */
object PriceRegionProbe {
    const val DEFAULT_SIMILARITY = 0.89
    const val CELLS = 36

    fun fingerprint(bitmap: Bitmap, bounds: com.timeprice.app.domain.parser.Bounds): RegionFingerprint? {
        if (bounds.width <= 0 || bounds.height <= 0 || bitmap.width <= 0 || bitmap.height <= 0) return null
        val left = bounds.left.coerceIn(0, bitmap.width - 1)
        val top = bounds.top.coerceIn(0, bitmap.height - 1)
        val right = bounds.right.coerceIn(left + 1, bitmap.width)
        val bottom = bounds.bottom.coerceIn(top + 1, bitmap.height)
        val lumas = IntArray(CELLS)
        for (cy in 0 until 6) {
            for (cx in 0 until 6) {
                val px = left + ((cx + 0.5f) * (right - left) / 6).toInt().coerceIn(left, right - 1)
                val py = top + ((cy + 0.5f) * (bottom - top) / 6).toInt().coerceIn(top, bottom - 1)
                val color = bitmap.getPixel(px, py)
                val r = (color ushr 16) and 0xFF
                val g = (color ushr 8) and 0xFF
                val b = color and 0xFF
                lumas[cy * 6 + cx] = (r * 77 + g * 150 + b * 29) ushr 8
            }
        }
        return RegionFingerprint.fromLuma(lumas)
    }

    fun looksUnchanged(previous: RegionFingerprint, bitmap: Bitmap, bounds: com.timeprice.app.domain.parser.Bounds, minimum: Double = DEFAULT_SIMILARITY): Boolean {
        val current = fingerprint(bitmap, bounds) ?: return false
        return previous.similarity(current) >= minimum
    }
}
