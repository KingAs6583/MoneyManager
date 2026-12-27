package com.fidluc.moneymanager.domain.privacy

/**
 * Number scaling system for compact financial amounts.
 */
enum class NumberScaleSystem(val displayName: String, val example: String) {
    /** Indian numbering system: Thousands (k), Lakhs (L), Crores (Cr). */
    INDIAN("Indian (Lakhs / Crores)", "10k, 1.50L, 2.40Cr"),

    /** International numbering system: Thousands (k), Millions (M), Billions (B). */
    INTERNATIONAL("International (Millions / Billions)", "10k, 1.50M, 2.40B");

    companion object {
        fun fromName(name: String?): NumberScaleSystem {
            if (name.isNullOrBlank()) return INDIAN
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: INDIAN
        }
    }
}

/**
 * Privacy scaler modes for viewing financial balances in public environments.
 */
enum class PrivacyScalerMode {
    /** Full, exact financial values (e.g., ₹1,24,500.00). */
    NORMAL,

    /** Values scaled down 10x for subtle privacy (e.g., ₹12,450.00). */
    SCALE_10X,

    /** Values scaled down 100x (e.g., ₹1,245.00). */
    SCALE_100X,

    /** Fully masked bullets concealing numerical data (e.g., ₹ ••••••). */
    MASKED
}