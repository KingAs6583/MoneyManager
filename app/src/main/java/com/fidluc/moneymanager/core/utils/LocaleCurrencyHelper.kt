package com.fidluc.moneymanager.core.utils

import com.fidluc.moneymanager.core.ui.privacy.NumberScaleSystem
import java.util.Currency
import java.util.Locale

/**
 * Utility for resolving localized currency codes, symbols, number scale systems,
 * and fiscal year boundaries based on the user's system locale.
 * Provides safe fallbacks when the device locale does not specify a valid ISO-4217 country.
 */
object LocaleCurrencyHelper {

    /**
     * Resolves the 3-letter ISO-4217 currency code (e.g., "USD", "INR", "EUR", "GBP")
     * based on the default system locale, safely falling back to "INR".
     */
    fun getDefaultCurrencyCode(): String {
        return runCatching {
            Currency.getInstance(Locale.getDefault())?.currencyCode
        }.getOrNull() ?: "INR"
    }

    /**
     * Resolves the localized currency symbol (e.g., "$", "₹", "€", "£")
     * based on the default system locale, safely falling back to "₹".
     */
    fun getDefaultCurrencySymbol(): String {
        val locale = Locale.getDefault()
        return runCatching {
            Currency.getInstance(locale)?.getSymbol(locale)
        }.getOrNull() ?: "₹"
    }

    /**
     * Resolves the default number scaling system based on user locale.
     * India ("IN") uses INDIAN (Lakhs & Crores: 10k, 1.50L, 2.40Cr).
     * All other countries (US, UK, EU, Australia, Canada, etc.) use INTERNATIONAL (Millions & Billions: 10k, 1.50M, 2.40B).
     */
    fun getDefaultNumberScaleSystem(): NumberScaleSystem {
        val country = runCatching { Locale.getDefault().country.uppercase() }.getOrNull() ?: "IN"
        return if (country == "IN") {
            NumberScaleSystem.INDIAN
        } else {
            NumberScaleSystem.INTERNATIONAL
        }
    }

    /**
     * Resolves the statutory fiscal year start month based on user locale.
     * India ("IN"), United Kingdom ("GB"), New Zealand ("NZ") -> APRIL
     * Australia ("AU") -> JULY
     * All others (USA, Europe, Canada, Global) -> JANUARY (Calendar Year)
     */
    fun getDefaultFiscalYearStartMonth(): FiscalYearStartMonth {
        val country = runCatching { Locale.getDefault().country.uppercase() }.getOrNull() ?: "IN"
        return when (country) {
            "IN", "GB", "NZ" -> FiscalYearStartMonth.APRIL
            "AU" -> FiscalYearStartMonth.JULY
            else -> FiscalYearStartMonth.JANUARY
        }
    }
}
