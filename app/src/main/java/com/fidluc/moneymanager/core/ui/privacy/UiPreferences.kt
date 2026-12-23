package com.fidluc.moneymanager.core.ui.privacy

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem

/**
 * Immutable data class encapsulating presentation-level display preferences.
 */
@Immutable
data class UiPreferences(
    val numberScaleSystem: NumberScaleSystem = NumberScaleSystem.INDIAN,
    val compactCardNumbers: Boolean = true,
    val wrapListItemText: Boolean = false,
    val stealthModeEnabled: Boolean = true
)

/**
 * Dynamic CompositionLocal providing [UiPreferences]. Only composables reading this local
 * will recompose when any preference changes.
 */
val LocalUiPreferences = compositionLocalOf {
    UiPreferences()
}

