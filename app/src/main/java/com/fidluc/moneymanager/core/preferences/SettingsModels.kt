package com.fidluc.moneymanager.core.preferences

/**
 * Modern 3-state application theme mode.
 */
enum class ThemeMode(val title: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromName(name: String?): ThemeMode {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SYSTEM
        }
    }
}

/**
 * Biometric / security inactivity lock timeout options.
 */
enum class AutoLockTimeout(val millis: Long, val title: String) {
    IMMEDIATELY(0L, "Immediately"),
    THIRTY_SECONDS(30_000L, "30 seconds"),
    ONE_MINUTE(60_000L, "1 minute"),
    FIVE_MINUTES(300_000L, "5 minutes");

    companion object {
        fun fromMillis(millis: Long?): AutoLockTimeout {
            return entries.firstOrNull { it.millis == millis } ?: IMMEDIATELY
        }
    }
}

/**
 * First day of week customization for calendar rollups and ledger summaries.
 */
enum class FirstDayOfWeek(val title: String, val dayOfWeekIndex: Int) {
    MONDAY("Monday (ISO)", 0),
    SUNDAY("Sunday", 6);

    companion object {
        fun fromName(name: String?): FirstDayOfWeek {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MONDAY
        }
    }
}
