package com.timeprice.app.recognition

import android.graphics.Bitmap
import kotlin.math.abs

enum class ScreenChange { FIRST, CHANGED, SAME }

data class ScreenChangeDetails(
    val change: ScreenChange,
    val meanDifference: Double,
    val changedFraction: Double
) {
    /** Large layout/content transition, as opposed to a tiny clock/digit tweak. */
    val majorPageChange: Boolean
        get() = change == ScreenChange.CHANGED &&
            (meanDifference >= MAJOR_MEAN_DIFFERENCE || changedFraction >= MAJOR_CHANGED_FRACTION)

    companion object {
        const val MAJOR_MEAN_DIFFERENCE = 3.0
        const val MAJOR_CHANGED_FRACTION = 0.18
    }
}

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
        return observeDetailed(samples).change
    }

    fun observeDetailed(samples: IntArray): ScreenChangeDetails {
        require(samples.size == gridWidth * gridHeight)
        val old = previous
        previous = samples.copyOf()
        if (old == null) return ScreenChangeDetails(ScreenChange.FIRST, 0.0, 0.0)
        var sum = 0L
        var max = 0
        var changedCells = 0
        for (i in samples.indices) {
            val difference = abs(samples[i] - old[i])
            sum += difference
            if (difference > max) max = difference
            if (difference >= MAJOR_CELL_DELTA) changedCells += 1
        }
        val mean = sum.toDouble() / samples.size
        val change = if (mean >= 0.02 && max >= 32) ScreenChange.CHANGED else ScreenChange.SAME
        return ScreenChangeDetails(
            change = change,
            meanDifference = mean,
            changedFraction = changedCells.toDouble() / samples.size
        )
    }

    companion object {
        const val WIDTH = 48
        const val HEIGHT = 72
        private const val MAJOR_CELL_DELTA = 16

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
