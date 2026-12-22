package com.timeprice.app.recognition

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.OcrBlock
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

    suspend fun recognizeLines(bitmap: Bitmap): List<OcrLine> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { text ->
                    if (continuation.isActive) continuation.resume(text)
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
        }
        return result.textBlocks.flatMap { block ->
            block.lines.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                val content = line.text.trim()
                if (content.isEmpty()) null
                else OcrLine(
                    text = content,
                    bounds = Bounds(box.left, box.top, box.right, box.bottom),
                    symbols = line.elements.flatMap { element ->
                        element.symbols.mapNotNull { symbol ->
                            val rect = symbol.boundingBox ?: return@mapNotNull null
                            val value = symbol.text.trim()
                            if (value.isEmpty()) null else SymbolBox(value, Bounds(rect.left, rect.top, rect.right, rect.bottom))
                        }
                    }
                )
            }
        }
    }

    override fun close() {
        recognizer.close()
    }
}

