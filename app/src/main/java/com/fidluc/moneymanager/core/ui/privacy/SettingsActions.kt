package com.fidluc.moneymanager.core.ui.privacy

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode

/**
 * Stable interface exposing action callbacks to update application settings and toggle privacy mode.
 * Functions are bound to app-level coroutine scopes, incurring zero recomposition cost when read.
 */
@Stable
interface SettingsActions {
    fun togglePrivacyMode()
    fun setPrivacyMode(mode: PrivacyScalerMode)
    fun setCurrencySymbol(symbol: String)
    fun setDateFormat(format: String)
    fun setDarkTheme(enabled: Boolean)
}

/**
 * Static CompositionLocal providing [SettingsActions] at the root of the Compose hierarchy.
 */
val LocalSettingsActions = staticCompositionLocalOf<SettingsActions> {
    error("No SettingsActions provided. Ensure MoneyManagerTheme or CompositionLocalProvider wraps your hierarchy.")
}

