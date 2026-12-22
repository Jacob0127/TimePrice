package com.timeprice.app.recognition
import kotlin.math.abs

data class FrameInformation(
    val meanLuma: Double,
    val variance: Double,
    val maxLuma: Int,
    val brightFraction: Double,
    val edgeFraction: Double
)

data class ProtectedFrameAssessment(
    val suspicious: Boolean,
    val shouldStop: Boolean,
    val consecutive: Int,
    val information: FrameInformation
)

/**
 * Detects consecutive near-black, low-information frames such as the black
 * output produced for a FLAG_SECURE window by MediaProjection.
 *
 * Normal light blank pages are bright. Normal dark UIs still contain enough
 * luminance or bright/edge pixels to be informative. A single dark transition
 * frame is never enough; the service requires three sampled frames in a row.
 * This inspects already-authorized projection pixels only and never attempts
 * to bypass or reveal protected content.
 */
class ProtectedFrameDetector(
    private val requiredConsecutive: Int = DEFAULT_CONSECUTIVE,
    private val gridWidth: Int = LumaChangeDetector.WIDTH,
    private val gridHeight: Int = LumaChangeDetector.HEIGHT
) {
    private var consecutive = 0

    fun reset() {
        consecutive = 0
    }

    fun observe(samples: IntArray): ProtectedFrameAssessment {
        val info = analyze(samples, gridWidth, gridHeight)
        val suspicious = info.meanLuma <= MAX_BLACK_MEAN &&
            info.brightFraction <= MAX_BRIGHT_FRACTION &&
            info.edgeFraction <= MAX_EDGE_FRACTION
        consecutive = if (suspicious) consecutive + 1 else 0
        return ProtectedFrameAssessment(
            suspicious = suspicious,
            shouldStop = suspicious && consecutive >= requiredConsecutive,
            consecutive = consecutive,
            information = info
        )
    }

    companion object {
        const val DEFAULT_CONSECUTIVE = 3
        private const val MAX_BLACK_MEAN = 6.0
        private const val MAX_BRIGHT_FRACTION = 0.02
        private const val MAX_EDGE_FRACTION = 0.03
        private const val BRIGHT_LUMA = 48
        private const val EDGE_DELTA = 28

        fun analyze(
            samples: IntArray,
            width: Int = LumaChangeDetector.WIDTH,
            height: Int = LumaChangeDetector.HEIGHT
        ): FrameInformation {
            require(width > 0 && height > 0 && samples.size == width * height)
            var sum = 0L
            var sumSquares = 0L
            var maxLuma = 0
            var bright = 0
            for (value in samples) {
                val luma = value.coerceIn(0, 255)
                sum += luma
                sumSquares += luma.toLong() * luma.toLong()
                if (luma > maxLuma) maxLuma = luma
                if (luma >= BRIGHT_LUMA) bright += 1
            }
            val mean = sum.toDouble() / samples.size
            val variance = (sumSquares.toDouble() / samples.size - mean * mean).coerceAtLeast(0.0)
            return FrameInformation(
                meanLuma = mean,
                variance = variance,
                maxLuma = maxLuma,
                brightFraction = bright.toDouble() / samples.size,
                edgeFraction = edgeFraction(samples, width, height)
            )
        }

        private fun edgeFraction(samples: IntArray, width: Int, height: Int): Double {
            var edges = 0
            var comparisons = 0
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val i = y * width + x
                    if (x + 1 < width) {
                        comparisons++
                        if (abs(samples[i] - samples[i + 1]) >= EDGE_DELTA) edges++
                    }
                    if (y + 1 < height) {
                        comparisons++
                        if (abs(samples[i] - samples[i + width]) >= EDGE_DELTA) edges++
                    }
                }
            }
            return edges.toDouble() / comparisons.coerceAtLeast(1)
        }
    }
}
