package com.timeprice.app.recognition

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.OcrBlock
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One OCR text line plus its character boxes in the same frame coordinates. */
data class OcrLine(
    val text: String,
    val bounds: Bounds,
    val symbols: List<SymbolBox>
)

data class SymbolBox(val text: String, val bounds: Bounds)

/** Bundled, on-device Chinese OCR. Frames never leave the process. */
class OcrEngine : AutoCloseable {
    private val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

    suspend fun recognize(bitmap: Bitmap): List<OcrBlock> = recognizeLines(bitmap).map { OcrBlock(it.text, it.bounds) }

    suspend fun recognizeLines(bitmap: Bitmap, maxEdge: Int = Int.MAX_VALUE): List<OcrLine> {
        if (bitmap.width <= 0 || bitmap.height <= 0) return emptyList()
        val longest = max(bitmap.width, bitmap.height)
        val scale = if (maxEdge < longest) maxEdge.toFloat() / longest else 1f
        val working = if (scale < 1f) Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).roundToInt().coerceAtLeast(1),
            (bitmap.height * scale).roundToInt().coerceAtLeast(1),
            true
        ) else bitmap
        val image = InputImage.fromBitmap(working, 0)
        val result = suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { text ->
                    if (continuation.isActive) continuation.resume(text)
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
        }
        try {
            return result.textBlocks.flatMap { block ->
                block.lines.mapNotNull { line ->
                    val box = line.boundingBox ?: return@mapNotNull null
                    val content = line.text.trim()
                    if (content.isEmpty()) null
                    else OcrLine(
                        text = content,
                        bounds = restore(box.left, box.top, box.right, box.bottom, 1f / scale, bitmap.width, bitmap.height),
                        symbols = line.elements.flatMap { element ->
                            element.symbols.mapNotNull { symbol ->
                                val rect = symbol.boundingBox ?: return@mapNotNull null
                                val value = symbol.text.trim()
                                if (value.isEmpty()) null else SymbolBox(
                                    value,
                                    restore(rect.left, rect.top, rect.right, rect.bottom, 1f / scale, bitmap.width, bitmap.height)
                                )
                            }
                        }
                    )
                }
            }
        } finally {
            if (working !== bitmap && !working.isRecycled) working.recycle()
        }
    }

    private fun restore(left: Int, top: Int, right: Int, bottom: Int, factor: Float, width: Int, height: Int): Bounds = Bounds(
        (left * factor).roundToInt().coerceIn(0, width),
        (top * factor).roundToInt().coerceIn(0, height),
        (right * factor).roundToInt().coerceIn(0, width),
        (bottom * factor).roundToInt().coerceIn(0, height)
    )

    /**
     * Re-reads only a previously confirmed price band. This returns line/symbol
     * boxes in the original bitmap coordinate space. It is used only as a cache
     * probe; a miss/uncertain result falls back to the full-screen OCR path.
     */
    suspend fun recognizeLinesInRegion(bitmap: Bitmap, region: Bounds): List<OcrLine> {
        if (bitmap.width <= 0 || bitmap.height <= 0) return emptyList()
        val cropBounds = expandedRegion(bitmap.width, bitmap.height, region)
        val left = cropBounds.left
        val top = cropBounds.top
        val width = cropBounds.width
        val height = cropBounds.height
        val crop = Bitmap.createBitmap(bitmap, left, top, width, height)
        try {
            return mergeOverlappingLines(recognizeLines(crop), cropBounds)
        } finally {
            if (!crop.isRecycled) crop.recycle()
        }
    }

    private fun shift(bounds: Bounds, dx: Int, dy: Int, width: Int, height: Int): Bounds = Bounds(
        (bounds.left + dx).coerceIn(0, width),
        (bounds.top + dy).coerceIn(0, height),
        (bounds.right + dx).coerceIn(0, width),
        (bounds.bottom + dy).coerceIn(0, height)
    )

    override fun close() {
        recognizer.close()
    }

    companion object {
        /**
         * A narrow crop may return only the confirmed amount or only a nearby
         * original-price fragment. Put its lines back in full-frame coordinates
         * and merge a single overlapping split at the same baseline. The full
         * parser then still sees competing prices instead of treating a crop as
         * proof of uniqueness.
         */
        fun mergeOverlappingLines(cropLines: List<OcrLine>, cropRegion: Bounds): List<OcrLine> {
            val inFrame = cropLines.map { line ->
                line.copy(
                    bounds = Bounds(
                        line.bounds.left + cropRegion.left, line.bounds.top + cropRegion.top,
                        line.bounds.right + cropRegion.left, line.bounds.bottom + cropRegion.top
                    ),
                    symbols = line.symbols.map { symbol ->
                        SymbolBox(
                            symbol.text,
                            Bounds(
                                symbol.bounds.left + cropRegion.left, symbol.bounds.top + cropRegion.top,
                                symbol.bounds.right + cropRegion.left, symbol.bounds.bottom + cropRegion.top
                            )
                        )
                    }
                )
            }.sortedWith(compareBy<OcrLine> { it.bounds.top }.thenBy { it.bounds.left })
            if (inFrame.size < 2) return inFrame
            val merged = mutableListOf<OcrLine>()
            var current = inFrame.first()
            for (next in inFrame.drop(1)) {
                val shorter = min(current.bounds.height, next.bounds.height)
                val sameBaseline = shorter > 0 && abs(current.bounds.centerY - next.bounds.centerY) <= max(3, shorter / 2)
                val gap = maxOf(0, next.bounds.left - current.bounds.right, current.bounds.left - next.bounds.right)
                val overlaps = current.bounds.intersectionArea(next.bounds) > 0
                if (sameBaseline && (overlaps || gap <= max(12, shorter / 3))) {
                    val left = min(current.bounds.left, next.bounds.left)
                    val top = min(current.bounds.top, next.bounds.top)
                    val right = max(current.bounds.right, next.bounds.right)
                    val bottom = max(current.bounds.bottom, next.bounds.bottom)
                    current = OcrLine(
                        text = if (current.bounds.left <= next.bounds.left) current.text + next.text else next.text + current.text,
                        bounds = Bounds(left, top, right, bottom),
                        symbols = if (current.bounds.left <= next.bounds.left) current.symbols + next.symbols else next.symbols + current.symbols
                    )
                } else {
                    merged += current
                    current = next
                }
            }
            merged += current
            return merged
        }

        /**
         * Replaces the echoed amount in a crop with the full-width line from the
         * last full frame, keeping nearby lines such as an original-price label.
         * No screenshot, OCR text, or bound is persisted.
         */
        fun restoreContext(
            fullFrame: List<OcrLine>,
            confirms: (List<OcrLine>) -> Boolean
        ): List<OcrLine>? = fullFrame.takeIf { it.isNotEmpty() && confirms(it) }

        fun compactPriceText(value: String): String = value.replace(Regex("\\\\s+"), "")

        /** Shared by the OCR crop and the merge step, both in full-bitmap coordinates. */
        fun expandedRegion(bitmapWidth: Int, bitmapHeight: Int, region: Bounds): Bounds {
            val pad = max(18, max(region.height, region.width / 6) / 4)
            val left = (region.left - pad).coerceIn(0, max(0, bitmapWidth - 1))
            val top = (region.top - pad).coerceIn(0, max(0, bitmapHeight - 1))
            val right = (region.right + pad).coerceIn(left + 1, max(left + 1, bitmapWidth))
            val bottom = (region.bottom + pad).coerceIn(top + 1, max(top + 1, bitmapHeight))
            return Bounds(left, top, right, bottom)
        }
    }
}

