package com.timeprice.app.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceDebouncerTest {
    private fun price(value: Double) = PriceOutcome(PriceOutcomeType.PRICE, price = value)
    private val unknown = PriceOutcome(PriceOutcomeType.NO_PRICE)

    @Test
    fun samePriceTwiceCommitsExactlyOnce() {
        val debouncer = PriceDebouncer()
        val first = debouncer.submit(price(680.0))
        assertNull(first.committed)
        assertTrue(first.pendingConfirmation)
        val second = debouncer.submit(price(680.0))
        assertEquals(680.0, second.committed!!.price!!, 0.0)
        assertFalse(second.pendingConfirmation)
        val third = debouncer.submit(price(680.0))
        assertNull(third.committed)
        assertFalse(third.pendingConfirmation)
        val fourth = debouncer.submit(price(680.0))
        assertNull(fourth.committed)
        val fifth = debouncer.submit(price(680.0))
        assertNull(fifth.committed)
    }

    @Test
    fun singleErroneousReadingNeverFlashes() {
        val debouncer = PriceDebouncer()
        debouncer.submit(price(680.0))
        assertEquals(680.0, debouncer.submit(price(680.0)).committed!!.price!!, 0.0)
        assertNull(debouncer.submit(price(68.0)).committed)
        assertNull(debouncer.submit(price(680.0)).committed)
        assertNull(debouncer.submit(price(68.0)).committed)
        assertEquals(68.0, debouncer.submit(price(68.0)).committed!!.price!!, 0.0)
    }

    @Test
    fun uncertainAndNoPriceRequireConfirmationAndKeepDistinctKeys() {
        val debouncer = PriceDebouncer()
        val uncertain = PriceOutcome(PriceOutcomeType.UNCERTAIN)
        assertTrue(debouncer.submit(uncertain).pendingConfirmation)
        assertNull(debouncer.submit(unknown).committed)
        assertEquals(PriceOutcomeType.NO_PRICE, debouncer.submit(unknown).committed!!.type)
    }

    @Test
    fun resetRequiresTwoNewObservationsAfterPageChange() {
        val debouncer = PriceDebouncer()
        debouncer.submit(price(199.0))
        assertEquals(199.0, debouncer.submit(price(199.0)).committed!!.price!!, 0.0)
        debouncer.reset()
        assertNull(debouncer.committedKey())
        val first = debouncer.submit(price(299.0))
        assertNull(first.committed)
        assertTrue(first.pendingConfirmation)
        assertEquals(299.0, debouncer.submit(price(299.0)).committed!!.price!!, 0.0)
    }

    @Test
    fun productNameEnrichmentCommitsAfterTwoObservationsAndNeverDowngradesToNull() {
        val debouncer = PriceDebouncer()
        val unnamed = PriceOutcome(PriceOutcomeType.PRICE, price = 680.0, productName = null)
        val named = unnamed.copy(productName = "静音保温杯")
        assertNull(debouncer.submit(unnamed).committed)
        val first = debouncer.submit(unnamed)
        assertEquals(680.0, first.committed!!.price!!, 0.0)
        assertNull(first.committed!!.productName)
        assertEquals("price:680", debouncer.committedKey())

        assertNull(debouncer.submit(named).committed)
        val enriched = debouncer.submit(named)
        assertEquals("静音保温杯", enriched.committed!!.productName)
        assertEquals("price:680|name:静音保温杯", debouncer.committedKey())

        // Later misses of the label cannot erase a confirmed trusted name.
        assertNull(debouncer.submit(unnamed).committed)
        assertNull(debouncer.submit(unnamed).committed)
        assertEquals("price:680|name:静音保温杯", debouncer.committedKey())
    }
}
