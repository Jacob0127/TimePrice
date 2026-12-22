package com.timeprice.app.domain.history

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryWriteGateTest {
    @Test
    fun samePageAndSameConfirmedResultIsWrittenOnlyOnceEvenAfterLongTime() {
        val gate = HistoryWriteGate()
        assertTrue(gate.shouldRecord(pageRevision = 7L, identity = "680.00|静音保温杯"))
        repeat(100) {
            assertFalse(gate.shouldRecord(pageRevision = 7L, identity = "680.00|静音保温杯"))
        }
    }

    @Test
    fun confirmedPriceOrProductChangeOnSamePageCreatesNewRecord() {
        val gate = HistoryWriteGate()
        assertTrue(gate.shouldRecord(3L, "680.00|静音保温杯"))
        assertTrue(gate.shouldRecord(3L, "100.00|静音保温杯"))
        assertTrue(gate.shouldRecord(3L, "100.00|低价商品"))
        assertFalse(gate.shouldRecord(3L, "100.00|低价商品"))
    }

    @Test
    fun realPageChangeAllowsDifferentProductWithSamePriceAndMissingName() {
        val gate = HistoryWriteGate()
        assertTrue(gate.shouldRecord(1L, "680.00|"))
        assertFalse(gate.shouldRecord(1L, "680.00|"))
        assertTrue(gate.shouldRecord(2L, "680.00|"))
        assertFalse(gate.shouldRecord(2L, "680.00|"))
    }

    @Test
    fun resetStartsANewRecognitionSession() {
        val gate = HistoryWriteGate()
        assertTrue(gate.shouldRecord(0L, "680.00|静音保温杯"))
        gate.reset()
        assertTrue(gate.shouldRecord(0L, "680.00|静音保温杯"))
    }

    @Test
    fun blankFirstRowIsUpdatedInPlaceWhenTrustedNameArrivesOnSamePage() {
        val gate = HistoryWriteGate()
        assertEquals(HistoryWriteAction.INSERT, gate.decide(5L, "price:680", ""))
        assertEquals(HistoryWriteAction.UPDATE_NAME, gate.decide(5L, "price:680", "静音保温杯"))
        repeat(20) {
            assertEquals(HistoryWriteAction.IGNORE, gate.decide(5L, "price:680", "静音保温杯"))
        }
        // A later OCR miss must not erase the name or insert another row.
        assertEquals(HistoryWriteAction.IGNORE, gate.decide(5L, "price:680", ""))
    }

    @Test
    fun priceChangeOrRealPageChangeStillInsertsNewRowAfterNameUpdate() {
        val gate = HistoryWriteGate()
        assertEquals(HistoryWriteAction.INSERT, gate.decide(5L, "price:680", ""))
        assertEquals(HistoryWriteAction.UPDATE_NAME, gate.decide(5L, "price:680", "静音保温杯"))
        assertEquals(HistoryWriteAction.INSERT, gate.decide(5L, "price:100", "静音保温杯"))
        assertEquals(HistoryWriteAction.INSERT, gate.decide(6L, "price:100", "静音保温杯"))
    }

    @Test
    fun nonEmptyNameCorrectionUpdatesSameRowInsteadOfDuplicating() {
        val gate = HistoryWriteGate()
        assertEquals(HistoryWriteAction.INSERT, gate.decide(2L, "price:680", ""))
        assertEquals(HistoryWriteAction.UPDATE_NAME, gate.decide(2L, "price:680", "商品各祢:静音保温杯"))
        assertEquals(HistoryWriteAction.UPDATE_NAME, gate.decide(2L, "price:680", "静音保温杯"))
        assertEquals(HistoryWriteAction.IGNORE, gate.decide(2L, "price:680", "静音保温杯"))
    }
}
