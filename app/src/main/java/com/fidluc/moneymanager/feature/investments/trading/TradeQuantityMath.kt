package com.fidluc.moneymanager.feature.investments.trading

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.formatFixed
import java.util.Locale

/**
 * Shared bidirectional calculator and formatter for trade/position Quantity, Price, and Total.
 * Strips locale grouping commas via [FinancialMathUtils.parseDecimalInput] and rejects non-finite values.
 */
object TradeQuantityMath {

    fun formatTotal(quantity: Double, price: Double): String {
        if (!quantity.isFinite() || !price.isFinite() || quantity <= 0.0 || price <= 0.0) return ""
        val total = quantity * price
        return if (total.isFinite()) formatFixed(total, 2) else ""
    }

    fun formatPrice(value: Double): String {
        if (!value.isFinite() || value <= 0.0) return ""
        return formatFixed(value, 2)
    }

    fun formatQuantity(quantity: Double): String {
        if (!quantity.isFinite() || quantity <= 0.0) return ""
        return if (quantity % 1.0 == 0.0) {
            quantity.toLong().toString()
        } else {
            String.format(Locale.US, "%.4f", quantity).trimEnd('0').trimEnd('.')
        }
    }

    fun computeTotalFromInputs(qtyText: String, priceText: String): String? {
        val q = FinancialMathUtils.parseDecimalInput(qtyText) ?: return null
        val p = FinancialMathUtils.parseDecimalInput(priceText) ?: return null
        return if (q.isFinite() && p.isFinite() && q > 0.0 && p > 0.0) {
            formatTotal(q, p)
        } else null
    }

    fun computeQtyFromTotalAndPrice(totalText: String, priceText: String): String? {
        val total = FinancialMathUtils.parseDecimalInput(totalText) ?: return null
        val price = FinancialMathUtils.parseDecimalInput(priceText) ?: return null
        return if (total.isFinite() && price.isFinite() && total > 0.0 && price > 0.0) {
            formatQuantity(total / price)
        } else null
    }

    fun computeQtyFromTotalAndPrice(totalText: String, price: Double): String? {
        if (!price.isFinite() || price <= 0.0) return null
        val total = FinancialMathUtils.parseDecimalInput(totalText) ?: return null
        return if (total.isFinite() && total > 0.0) {
            formatQuantity(total / price)
        } else null
    }

    fun computePriceFromTotalAndQty(totalText: String, qtyText: String): String? {
        val total = FinancialMathUtils.parseDecimalInput(totalText) ?: return null
        val qty = FinancialMathUtils.parseDecimalInput(qtyText) ?: return null
        return if (total.isFinite() && qty.isFinite() && total > 0.0 && qty > 0.0) {
            formatPrice(total / qty)
        } else null
    }
}
