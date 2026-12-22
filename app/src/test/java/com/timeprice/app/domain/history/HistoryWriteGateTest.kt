package com.timeprice.app.domain.history

import org.junit.Assert.assertFalse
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
}
