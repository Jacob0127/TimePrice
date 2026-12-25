package com.timeprice.app.domain.parser

/** One OCR text line plus its character boxes in the same frame coordinates. */
data class OcrLine(
    val text: String,
    val bounds: Bounds,
    val symbols: List<SymbolBox>
)

data class SymbolBox(val text: String, val bounds: Bounds)
