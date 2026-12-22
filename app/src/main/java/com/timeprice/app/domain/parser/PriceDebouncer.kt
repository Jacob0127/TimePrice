package com.timeprice.app.domain.parser

import java.math.BigDecimal

data class DebounceUpdate(
    val committed: PriceOutcome? = null,
    val pendingConfirmation: Boolean = false
)

/**
 * A confirmed result must be observed twice in succession. A different reading in
 * between resets the pending value, which prevents short OCR errors from flashing.
 */
class PriceDebouncer {
    private var pendingKey: String? = null
    private var committedKey: String? = null

    fun reset() {
        pendingKey = null
        committedKey = null
    }

    fun submit(outcome: PriceOutcome): DebounceUpdate {
        val key = keyOf(outcome)
        if (key == committedKey) {
            pendingKey = null
            return DebounceUpdate(pendingConfirmation = false)
        }
        if (key != pendingKey) {
            pendingKey = key
            return DebounceUpdate(pendingConfirmation = true)
        }
        pendingKey = null
        committedKey = key
        return DebounceUpdate(committed = outcome, pendingConfirmation = false)
    }

    fun committedKey(): String? = committedKey

    companion object {
        fun keyOf(outcome: PriceOutcome): String = when (outcome.type) {
            PriceOutcomeType.PRICE -> "price:" + BigDecimal.valueOf(outcome.price ?: 0.0).stripTrailingZeros().toPlainString()
            PriceOutcomeType.NO_PRICE -> "no_price"
            PriceOutcomeType.UNCERTAIN -> "uncertain"
        }
    }
}
