package com.timeprice.app.domain.history

/**
 * Prevents repeated local history rows for the same confirmed result on one
 * page generation. A real page-generation change or a newly confirmed
 * price/product identity opens the gate again.
 */
class HistoryWriteGate {
    private var recordedRevision: Long? = null
    private var recordedIdentity: String? = null

    fun shouldRecord(pageRevision: Long, identity: String): Boolean {
        if (recordedRevision == pageRevision && recordedIdentity == identity) return false
        recordedRevision = pageRevision
        recordedIdentity = identity
        return true
    }

    fun reset() {
        recordedRevision = null
        recordedIdentity = null
    }
}
