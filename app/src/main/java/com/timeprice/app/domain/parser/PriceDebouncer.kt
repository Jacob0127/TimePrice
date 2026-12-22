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
        if (outcome.type == PriceOutcomeType.PRICE && outcome.productName.isNullOrBlank()) {
            val committed = committedKey
            if (committed != null && committed.startsWith(priceKeyOf(outcome) + "|name:")) {
                // A previously confirmed trusted product name must not be
                // downgraded by a later OCR pass that merely missed the label.
                pendingKey = null
                return DebounceUpdate(pendingConfirmation = false)
            }
        }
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
        fun priceKeyOf(outcome: PriceOutcome): String =
            "price:" + BigDecimal.valueOf(outcome.price ?: 0.0).stripTrailingZeros().toPlainString()

        fun keyOf(outcome: PriceOutcome): String = when (outcome.type) {
            PriceOutcomeType.PRICE -> {
                val price = priceKeyOf(outcome)
                val name = outcome.productName?.trim().orEmpty()
                if (name.isEmpty()) price else price + "|name:" + name
            }
            PriceOutcomeType.NO_PRICE -> "no_price"
            PriceOutcomeType.UNCERTAIN -> "uncertain"
        }
    }
}
