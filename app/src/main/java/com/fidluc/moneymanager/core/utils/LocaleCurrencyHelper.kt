package com.fidluc.moneymanager.core.utils

import com.fidluc.moneymanager.core.ui.privacy.NumberScaleSystem
import java.text.DecimalFormatSymbols
import java.util.Currency
import java.util.Locale
import java.util.TimeZone

/**
 * Utility for resolving localized currency codes, symbols, number scale systems,
 * and fiscal year boundaries based on the user's system locale and timezone.
 * Provides safe, robust handling for devices where OEM format locales (e.g., ColorOS
 * defaulting Category.FORMAT to en_IE for metric formatting) differ from the user's
 * physical country or timezone.
 */
object LocaleCurrencyHelper {

    /**
     * Checks if the active device timezone belongs to India Standard Time (IST / UTC+05:30).
     */
    fun isIndianTimeZone(): Boolean {
        val tz = runCatching { TimeZone.getDefault() }.getOrNull() ?: return false
        val tzId = tz.id
        val rawOffset = tz.rawOffset
        return tzId.equals("Asia/Kolkata", ignoreCase = true) ||
                tzId.equals("Asia/Calcutta", ignoreCase = true) ||
                tzId.equals("IST", ignoreCase = true) ||
                rawOffset == 19_800_000 // UTC+05:30 (5 hours, 30 minutes)
    }

    /**
     * Checks if the active device timezone belongs to Ireland (UTC / Europe/Dublin).
     */
    fun isIrishTimeZone(): Boolean {
        val tz = runCatching { TimeZone.getDefault() }.getOrNull() ?: return false
        val tzId = tz.id.lowercase()
        val rawOffset = tz.rawOffset
        return tzId.contains("dublin") || tzId.contains("ireland") ||
                ((rawOffset == 0 || rawOffset == 3_600_000) && tzId.startsWith("europe/"))
    }

    /**
     * Resolves the ISO-3166-1 alpha-2 country code (e.g., "IN", "US", "GB", "DE").
     * Disambiguates OEM formatting defaults (such as Oppo/Realme ColorOS setting
     * Category.FORMAT to "en_IE" in India for metric/date formatting) using TimeZone.
     */
    fun resolveCountryCode(): String {
        // 1. Timezone heuristic: Indian cellular & network time is definitive for India
        if (isIndianTimeZone()) {
            return "IN"
        }

        // 2. User-configured display locale
        val defaultLocale = runCatching { Locale.getDefault() }.getOrNull()
        val defaultCountry = defaultLocale?.country?.uppercase()?.trim() ?: ""
        if (defaultCountry.isNotBlank() && defaultCountry.length == 2) {
            // Disambiguate if default country is IE but timezone is clearly not Irish
            if (defaultCountry != "IE" || isIrishTimeZone()) {
                return defaultCountry
            }
        }

        // 3. Category.FORMAT locale (used for numbers and dates)
        val formatLocale = runCatching { Locale.getDefault(Locale.Category.FORMAT) }.getOrNull()
        val formatCountry = formatLocale?.country?.uppercase()?.trim() ?: ""
        if (formatCountry.isNotBlank() && formatCountry.length == 2) {
            // If Category.FORMAT is IE (common on Oppo/Realme for DD/MM/YYYY formatting),
            // only treat it as Ireland if the timezone is actually Ireland/UK
            if (formatCountry != "IE" || isIrishTimeZone()) {
                return formatCountry
            }
        }

        // 4. Language-based heuristic when country code is omitted
        val lang = (defaultLocale?.language ?: "").lowercase()
        if (lang in setOf("hi", "ta", "te", "kn", "ml", "mr", "gu", "pa", "bn")) {
            return "IN"
        }

        return defaultCountry.ifBlank { "US" }
    }

    /**
     * Resolves the best available user locale with country or formatting context.
     */
    fun resolveUserLocale(): Locale {
        val country = resolveCountryCode()
        val defaultLocale = Locale.getDefault()

        if (defaultLocale.country.equals(country, ignoreCase = true)) {
            return defaultLocale
        }

        return runCatching {
            Locale.Builder()
                .setLanguage(defaultLocale.language.ifBlank { "en" })
                .setRegion(country)
                .build()
        }.getOrElse { defaultLocale }
    }

    /**
     * Resolves the 3-letter ISO-4217 currency code (e.g., "USD", "EUR", "GBP", "INR")
     * based on the resolved country code and system locale.
     */
    fun getDefaultCurrencyCode(): String {
        val country = resolveCountryCode()

        if (country == "IN") {
            return "INR"
        }

        val locale = resolveUserLocale()

        // 1. Direct Currency lookup if country code is present (2 letters)
        val fromCountry = runCatching {
            if (locale.country.length == 2) {
                Currency.getInstance(locale)?.currencyCode
            } else null
        }.getOrNull()

        if (!fromCountry.isNullOrBlank() && fromCountry != "XXX") {
            return fromCountry
        }

        // 2. DecimalFormatSymbols currency lookup
        val fromSymbols = runCatching {
            DecimalFormatSymbols.getInstance(locale).currency?.currencyCode
        }.getOrNull()

        if (!fromSymbols.isNullOrBlank() && fromSymbols != "XXX") {
            return fromSymbols
        }

        // 3. Language-based fallback
        val lang = locale.language.lowercase()
        return when (lang) {
            "hi", "ta", "te", "kn", "ml", "mr", "gu", "pa", "bn" -> "INR"
            "en" -> "USD"
            "de", "fr", "es", "it", "nl", "pt", "el" -> "EUR"
            "ja" -> "JPY"
            "zh" -> "CNY"
            "ko" -> "KRW"
            "ru" -> "RUB"
            "ar" -> "SAR"
            else -> "USD"
        }
    }

    /**
     * Resolves the localized currency symbol (e.g., "$", "€", "£", "₹")
     * based on the resolved currency code.
     */
    fun getDefaultCurrencySymbol(): String {
        val code = getDefaultCurrencyCode()
        return getSymbolForCurrencyCode(code)
    }

    /**
     * Maps an ISO-4217 currency code to its standard user-facing symbol.
     */
    fun getSymbolForCurrencyCode(currencyCode: String): String {
        return when (currencyCode.uppercase().trim()) {
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            "INR" -> "₹"
            "JPY", "CNY" -> "¥"
            "CAD" -> "C$"
            "AUD" -> "A$"
            "CHF" -> "CHF"
            else -> runCatching {
                val curr = Currency.getInstance(currencyCode.uppercase().trim())
                val symbol = curr.getSymbol(Locale.getDefault())
                if (symbol.isNotBlank() && symbol != "XXX") symbol else "$"
            }.getOrDefault("$")
        }
    }

    /**
     * Maps a currency symbol back to its ISO-4217 currency code.
     */
    fun getCurrencyCodeForSymbol(symbol: String): String {
        return when (symbol.trim()) {
            "$" -> "USD"
            "€" -> "EUR"
            "£" -> "GBP"
            "₹" -> "INR"
            "¥" -> "JPY"
            "C$" -> "CAD"
            "A$" -> "AUD"
            "CHF" -> "CHF"
            else -> getDefaultCurrencyCode()
        }
    }

    /**
     * Resolves the default number scaling system based on user locale and country.
     * India ("IN") uses INDIAN (Lakhs & Crores: 10k, 1.50L, 2.40Cr).
     * All other countries use INTERNATIONAL (Millions & Billions: 10k, 1.50M, 2.40B).
     */
    fun getDefaultNumberScaleSystem(): NumberScaleSystem {
        val country = resolveCountryCode()
        return if (country == "IN") {
            NumberScaleSystem.INDIAN
        } else {
            NumberScaleSystem.INTERNATIONAL
        }
    }

    /**
     * Resolves the statutory fiscal year start month based on user locale and country.
     * India ("IN"), United Kingdom ("GB"), New Zealand ("NZ") -> APRIL
     * Australia ("AU") -> JULY
     * All others (USA, Europe, Canada, Global) -> JANUARY (Calendar Year)
     */
    fun getDefaultFiscalYearStartMonth(): FiscalYearStartMonth {
        val country = resolveCountryCode()
        return when (country) {
            "IN", "GB", "NZ" -> FiscalYearStartMonth.APRIL
            "AU" -> FiscalYearStartMonth.JULY
            else -> FiscalYearStartMonth.JANUARY
        }
    }
}
