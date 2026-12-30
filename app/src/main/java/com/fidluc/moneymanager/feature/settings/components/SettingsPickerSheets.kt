package com.fidluc.moneymanager.feature.settings.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.fidluc.moneymanager.core.preferences.AutoLockTimeout
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.preferences.ThemeMode
import com.fidluc.moneymanager.core.ui.components.OptionSelectionSheet
import com.fidluc.moneymanager.core.ui.components.SelectionOption
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.feature.settings.DisplayPreferencesUiState
import com.fidluc.moneymanager.feature.settings.SecurityPreferencesUiState
import com.fidluc.moneymanager.feature.settings.SettingsViewModel

internal enum class SettingsSheetType {
    THEME_MODE,
    BASE_CURRENCY,
    NUMBER_SCALE,
    DATE_FORMAT,
    FIRST_DAY_OF_WEEK,
    FISCAL_YEAR,
    AUTO_LOCK_TIMEOUT,
    PRIVACY_SCALER
}

private val SUPPORTED_CURRENCIES = listOf("₹", "$", "€", "£", "¥", "C$", "A$", "CHF")
private val SUPPORTED_DATE_FORMATS = listOf(
    "EEE, dd MMMM yyyy",
    "EEE, dd MMM yyyy",
    "dd MMM yyyy",
    "yyyy-MM-dd"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsPickerSheetDispatcher(
    activeSheet: SettingsSheetType?,
    displayPrefs: DisplayPreferencesUiState,
    securityPrefs: SecurityPreferencesUiState,
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit
) {
    when (activeSheet) {
        SettingsSheetType.THEME_MODE -> {
            OptionSelectionSheet(
                title = "Select Theme Mode",
                options = ThemeMode.entries.map { mode ->
                    SelectionOption(
                        value = mode,
                        title = mode.title,
                        subtitle = when (mode) {
                            ThemeMode.SYSTEM -> "Follows system daylight and night mode settings"
                            ThemeMode.LIGHT -> "Always use high-contrast light theme"
                            ThemeMode.DARK -> "Always use battery-efficient dark theme"
                        }
                    )
                },
                selectedOption = displayPrefs.themeMode,
                onOptionSelected = { viewModel.setThemeMode(it) },
                onDismissRequest = onDismiss
            )
        }

        SettingsSheetType.BASE_CURRENCY -> {
            OptionSelectionSheet(
                title = "Select Base Currency",
                subtitle = "Used across all accounting calculations and reports",
                options = SUPPORTED_CURRENCIES.map { symbol ->
                    SelectionOption(
                        value = symbol,
                        title = when (symbol) {
                            "₹" -> "INR (₹) - Indian Rupee"
                            "$" -> "USD ($) - United States Dollar"
                            "€" -> "EUR (€) - Euro"
                            "£" -> "GBP (£) - British Pound"
                            "¥" -> "JPY (¥) - Japanese Yen"
                            "C$" -> "CAD (C$) - Canadian Dollar"
                            "A$" -> "AUD (A$) - Australian Dollar"
                            "CHF" -> "CHF - Swiss Franc"
                            else -> symbol
                        }
                    )
                },
                selectedOption = displayPrefs.currencySymbol,
                onOptionSelected = { viewModel.setCurrencySymbol(it) },
                onDismissRequest = onDismiss
            )
        }

        SettingsSheetType.NUMBER_SCALE -> {
            val sym = displayPrefs.currencySymbol
            OptionSelectionSheet(
                title = "Select Number Scale System",
                options = NumberScaleSystem.entries.map { system ->
                    SelectionOption(
                        value = system,
                        title = system.displayName,
                        subtitle = when (system) {
                            NumberScaleSystem.INDIAN -> "Thousands (k), Lakhs (L), Crores (Cr) • e.g. ${sym}10k, ${sym}1.50L, ${sym}2.40Cr"
                            NumberScaleSystem.INTERNATIONAL -> "Thousands (k), Millions (M), Billions (B) • e.g. ${sym}10k, ${sym}1.50M, ${sym}2.40B"
                        }
                    )
                },
                selectedOption = displayPrefs.numberScaleSystem,
                onOptionSelected = { viewModel.setNumberScaleSystem(it) },
                onDismissRequest = onDismiss
            )
        }

        SettingsSheetType.DATE_FORMAT -> {
            val now = remember(activeSheet) { System.currentTimeMillis() }
            OptionSelectionSheet(
                title = "Select Date Format",
                options = SUPPORTED_DATE_FORMATS.map { format ->
                    SelectionOption(
                        value = format,
                        title = DateUtils.formatDate(now, format),
                        subtitle = "Pattern: $format"
                    )
                },
                selectedOption = displayPrefs.dateFormat,
                onOptionSelected = { viewModel.setDateFormat(it) },
                onDismissRequest = onDismiss
            )
        }

        SettingsSheetType.FIRST_DAY_OF_WEEK -> {
            OptionSelectionSheet(
                title = "First Day of the Week",
                options = FirstDayOfWeek.entries.map { day ->
                    SelectionOption(
                        value = day,
                        title = day.title,
                        subtitle = when (day) {
                            FirstDayOfWeek.MONDAY -> "Standard ISO work-week alignment (Mon - Sun)"
                            FirstDayOfWeek.SUNDAY -> "Traditional calendar alignment (Sun - Sat)"
                        }
                    )
                },
                selectedOption = displayPrefs.firstDayOfWeek,
                onOptionSelected = { viewModel.setFirstDayOfWeek(it) },
                onDismissRequest = onDismiss
            )
        }

        SettingsSheetType.FISCAL_YEAR -> {
            OptionSelectionSheet(
                title = "Fiscal Year Start Month",
                options = FiscalYearStartMonth.entries.map { month ->
                    SelectionOption(
                        value = month,
                        title = month.displayName,
                        subtitle = when (month) {
                            FiscalYearStartMonth.APRIL -> "April 1 - March 31 • Standard in India & UK"
                            FiscalYearStartMonth.JANUARY -> "January 1 - December 31 • Calendar year"
                            FiscalYearStartMonth.JULY -> "July 1 - June 30 • Common in Australia & NZ"
                            FiscalYearStartMonth.OCTOBER -> "October 1 - September 30 • US Federal period"
                        }
                    )
                },
                selectedOption = displayPrefs.fiscalYearStartMonthEnum,
                onOptionSelected = { viewModel.setFiscalYearStartMonth(it) },
                onDismissRequest = onDismiss
            )
        }

        SettingsSheetType.AUTO_LOCK_TIMEOUT -> {
            OptionSelectionSheet(
                title = "Inactivity Lock Timeout",
                options = AutoLockTimeout.entries.map { timeout ->
                    SelectionOption(
                        value = timeout,
                        title = timeout.title,
                        subtitle = when (timeout) {
                            AutoLockTimeout.IMMEDIATELY -> "Require fingerprint or PIN immediately upon leaving the app"
                            AutoLockTimeout.THIRTY_SECONDS -> "Allow 30 seconds to copy OTP or read messages before locking"
                            AutoLockTimeout.ONE_MINUTE -> "Allow 1 minute of background multi-tasking before locking"
                            AutoLockTimeout.FIVE_MINUTES -> "Allow up to 5 minutes before locking"
                        }
                    )
                },
                selectedOption = securityPrefs.autoLockTimeout,
                onOptionSelected = { viewModel.setAutoLockTimeout(it) },
                onDismissRequest = onDismiss
            )
        }

        SettingsSheetType.PRIVACY_SCALER -> {
            OptionSelectionSheet(
                title = "Default Privacy Scaler",
                options = PrivacyScalerMode.entries.map { mode ->
                    SelectionOption(
                        value = mode,
                        title = when (mode) {
                            PrivacyScalerMode.NORMAL -> "Normal (1x)"
                            PrivacyScalerMode.SCALE_10X -> "Public Scaled (10x)"
                            PrivacyScalerMode.SCALE_100X -> "Public Scaled (100x)"
                            PrivacyScalerMode.MASKED -> "Hidden (••••••)"
                        },
                        subtitle = when (mode) {
                            PrivacyScalerMode.NORMAL -> "Exact actual amounts displayed everywhere"
                            PrivacyScalerMode.SCALE_10X -> "Balances scaled down by 10 for casual public browsing"
                            PrivacyScalerMode.SCALE_100X -> "Balances scaled down by 100"
                            PrivacyScalerMode.MASKED -> "Fully masked bullet points concealing all balances"
                        }
                    )
                },
                selectedOption = securityPrefs.privacyMode,
                onOptionSelected = { viewModel.setPrivacyMode(it) },
                onDismissRequest = onDismiss
            )
        }

        null -> Unit
    }
}
