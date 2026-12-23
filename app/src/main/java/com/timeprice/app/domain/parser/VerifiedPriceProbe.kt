package com.timeprice.app.domain.parser

import com.timeprice.app.recognition.OcrLine

/**
 * Pure verification of OCR text re-read from the neighbourhood of the verified
 * price. It never accepts a numeric-only hit: the visible sale label, normalized
 * amount and source text must all be the same. Coordinates returned by a cropped
 * OCR call are deliberately not reused as cover bounds; the last measured full
 * frame bounds remain the anchor.
 */
object VerifiedPriceProbe {
    fun match(confirmed: SemanticPrice, observedLines: List<OcrLine>): SemanticPrice? {
        if (!confirmed.strong) return null
        val observed = PriceSemanticClassifier.classify(observedLines).filter { it.strong }
        if (observed.size != 1) return null
        val found = observed.single()
        if (PriceSemanticClassifier.normalized(found.value) != PriceSemanticClassifier.normalized(confirmed.value)) return null
        if (compact(found.line.text) != compact(confirmed.line.text)) return null
        return confirmed
    }

    private fun compact(value: String): String = value.replace(Regex("\\s+"), "")
}
