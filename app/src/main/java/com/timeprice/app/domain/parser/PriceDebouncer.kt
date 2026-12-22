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
    private var pendingStableIdentity: String? = null
    private var committedStableIdentity: String? = null

    fun reset() {
        pendingKey = null
        committedKey = null
        pendingStableIdentity = null
        committedStableIdentity = null
    }

    fun submit(outcome: PriceOutcome): DebounceUpdate {
        return submit(outcome, identity = null)
    }

    /**
     * Confirms a price from a second, independent view of the same page.
     * Without [identity], the existing OCR debounce semantics are unchanged.
     */
    fun submit(outcome: PriceOutcome, identity: String?): DebounceUpdate {
        val key = keyOf(outcome)
        if (identity != null) {
            val stable = priceKeyOf(outcome) + "|page:" + identity
            if (stable == committedStableIdentity && outcome.type == PriceOutcomeType.PRICE) {
                pendingKey = null
                return DebounceUpdate(pendingConfirmation = false)
            }
            if (stable == pendingStableIdentity) {
                pendingKey = null
                return DebounceUpdate(pendingConfirmation = false)
            }
            val pendingIdentity = pendingStableIdentity
            if (pendingIdentity != null && pendingIdentity.startsWith(priceKeyOf(outcome) + "|")) {
                // Two different snapshots of the same foreground page agree.
                pendingStableIdentity = null
                committedStableIdentity = stable
                pendingKey = null
                committedKey = key
                return DebounceUpdate(committed = outcome, pendingConfirmation = false)
            } else {
                pendingStableIdentity = stable
                pendingKey = key
                return DebounceUpdate(pendingConfirmation = true)
            }
        }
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
