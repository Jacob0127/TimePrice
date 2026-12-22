package com.timeprice.app.recognition

import android.graphics.Bitmap
import kotlin.math.abs

enum class ScreenChange { FIRST, CHANGED, SAME }

/**
 * Compares a tiny luminance grid. The threshold is intentionally sensitive to a
 * changed digit; unrelated clocks can trigger at most a cheap OCR retry.
 */
class LumaChangeDetector(
    private val gridWidth: Int = 48,
    private val gridHeight: Int = 72
) {
    private var previous: IntArray? = null

    fun reset() {
        previous = null
    }

    fun observe(samples: IntArray): ScreenChange {
        require(samples.size == gridWidth * gridHeight)
        val old = previous
        previous = samples.copyOf()
        if (old == null) return ScreenChange.FIRST
        var sum = 0L
        var max = 0
        for (i in samples.indices) {
            val difference = abs(samples[i] - old[i])
            sum += difference
            if (difference > max) max = difference
        }
        val mean = sum.toDouble() / samples.size
        return if (mean >= 0.02 && max >= 32) ScreenChange.CHANGED else ScreenChange.SAME
    }

    companion object {
        const val WIDTH = 48
        const val HEIGHT = 72

        fun sample(bitmap: Bitmap): IntArray {
            val result = IntArray(WIDTH * HEIGHT)
            for (y in 0 until HEIGHT) {
                val py = ((y + 0.5f) * bitmap.height / HEIGHT).toInt().coerceIn(0, bitmap.height - 1)
                for (x in 0 until WIDTH) {
                    val px = ((x + 0.5f) * bitmap.width / WIDTH).toInt().coerceIn(0, bitmap.width - 1)
                    val color = bitmap.getPixel(px, py)
                    val r = (color ushr 16) and 0xff
                    val g = (color ushr 8) and 0xff
                    val b = color and 0xff
                    result[y * WIDTH + x] = (r * 77 + g * 150 + b * 29) ushr 8
                }
            }
            return result
        }
    }
}
