package com.timeprice.app.domain.history

enum class HistoryWriteAction { IGNORE, INSERT, UPDATE_NAME }

/**
 * Prevents repeated local history rows for the same confirmed result on one
 * page generation. A real page-generation change or a newly confirmed
 * price/product identity opens the gate again.
 */
class HistoryWriteGate {
    private var recordedRevision: Long? = null
    private var recordedIdentity: String? = null
    private var recordedPriceKey: String? = null
    private var recordedName: String? = null

    /**
     * A first confirmation can arrive before OCR resolves the product name.
     * On the same page revision and price, a later non-empty trusted name
     * updates that existing row. It never inserts a duplicate and never
     * downgrades a known name back to empty.
     */
    fun decide(pageRevision: Long, priceKey: String, productName: String): HistoryWriteAction {
        val name = productName.trim()
        if (pageRevision == recordedRevision && recordedPriceKey == priceKey) {
            if (name == recordedName || name.isEmpty()) return HistoryWriteAction.IGNORE
            recordedName = name
            recordedIdentity = priceKey + "|" + name
            return HistoryWriteAction.UPDATE_NAME
        }
        recordedRevision = pageRevision
        recordedPriceKey = priceKey
        recordedName = name
        recordedIdentity = priceKey + "|" + name
        return HistoryWriteAction.INSERT
    }

    fun shouldRecord(pageRevision: Long, identity: String): Boolean {
        if (recordedRevision == pageRevision && recordedIdentity == identity) return false
        recordedRevision = pageRevision
        recordedIdentity = identity
        recordedPriceKey = null
        recordedName = null
        return true
    }

    fun reset() {
        recordedRevision = null
        recordedIdentity = null
        recordedPriceKey = null
        recordedName = null
    }
}
