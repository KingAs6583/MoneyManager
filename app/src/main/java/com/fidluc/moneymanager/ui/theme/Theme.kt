package com.fidluc.moneymanager.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalCurrencySymbol
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalSettingsActions
import com.fidluc.moneymanager.core.ui.privacy.LocalUiPreferences
import com.fidluc.moneymanager.core.ui.privacy.SettingsActions
import com.fidluc.moneymanager.core.ui.privacy.UiPreferences
import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.core.utils.LocalFiscalYearContext
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode

private object NoOpSettingsActions : SettingsActions {
    override fun togglePrivacyMode() {}
    override fun setPrivacyMode(mode: PrivacyScalerMode) {}
    override fun setCurrencySymbol(symbol: String) {}
    override fun setDateFormat(format: String) {}
    override fun setDarkTheme(enabled: Boolean) {}
}

private val DefaultFinancialTypography = FinancialTypography()

private val DarkColorScheme = darkColorScheme(
    primary = Petrol500,
    onPrimary = Color(0xFF001F24),
    primaryContainer = PetrolDarkContainer,
    onPrimaryContainer = PetrolOnContainerDark,

    secondary = WalletBlue400,
    onSecondary = WalletBlueOnDark,
    secondaryContainer = WalletBlueDarkContainer,
    onSecondaryContainer = WalletBlueOnContainerDark,

    tertiary = Amber500,
    onTertiary = Color.Black,
    tertiaryContainer = AmberDarkContainer,
    onTertiaryContainer = AmberOnContainerDark,

    error = Rose500,
    onError = RoseOnDark,
    errorContainer = RoseDarkContainer,
    onErrorContainer = RoseOnContainerDark,

    background = PetrolDarkBackground,
    onBackground = PetrolDarkOnSurface,
    surface = PetrolDarkSurface,
    onSurface = PetrolDarkOnSurface,
    surfaceVariant = PetrolDarkSurfaceVariant,
    onSurfaceVariant = PetrolDarkOnSurfaceVariant,
    surfaceContainerLowest = PetrolDarkSurfaceContainerLowest,
    surfaceContainerLow = PetrolDarkSurface,
    surfaceContainer = PetrolDarkSurfaceContainer,
    surfaceContainerHigh = PetrolDarkSurfaceVariant,
    surfaceContainerHighest = PetrolDarkSurfaceContainerHighest,
    outline = PetrolDarkOutline
)

private val LightColorScheme = lightColorScheme(
    primary = Petrol600,
    onPrimary = Color.White,
    primaryContainer = PetrolLightContainer,
    onPrimaryContainer = PetrolOnContainerLight,

    secondary = WalletBlue600,
    onSecondary = Color.White,
    secondaryContainer = WalletBlueLightContainer,
    onSecondaryContainer = WalletBlueOnContainerLight,

    tertiary = Amber700,
    onTertiary = Color.White,
    tertiaryContainer = AmberLightContainer,
    onTertiaryContainer = AmberOnContainerLight,

    error = Rose700,
    onError = Color.White,
    errorContainer = RoseLightContainer,
    onErrorContainer = RoseOnContainerLight,

    background = PetrolLightBackground,
    onBackground = PetrolLightOnSurface,
    surface = PetrolLightSurface,
    onSurface = PetrolLightOnSurface,
    surfaceVariant = PetrolLightSurfaceVariant,
    onSurfaceVariant = PetrolLightOnSurfaceVariant,
    surfaceContainerLowest = PetrolLightBackground,
    surfaceContainerLow = PetrolLightSurface,
    surfaceContainer = PetrolLightSurfaceContainer,
    surfaceContainerHigh = PetrolLightSurfaceContainerHigh,
    surfaceContainerHighest = PetrolLightSurfaceContainerHighest,
    outline = PetrolLightOutline
)

/**
 * Returns `true` when the active MaterialTheme surface color is dark (luminance < 0.5).
 * Prefer this over `isSystemInDarkTheme()` so in-app theme overrides are respected.
 */
@Composable
@ReadOnlyComposable
fun isAppInDarkTheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/**
 * MoneyManagerTheme provides Material 3 theming harmonized with color theory (Deep Petrol / Peacock Teal):
 * - Glacial Mist & Pure White surfaces in Light Mode (`#FFFFFF` background, `#F5FBFC` surface, `#00838F` primary)
 * - Deep Petrol Abyss surfaces in Dark Mode (`#060E11` background, `#0B171B` surface, `#00BCD4` primary)
 * - Decoupled primary brand action color from financial income green (#10B981)
 * - [LocalFinancialColors] for domain semantics (income/emerald, expense/rose, alert/coral, asset/gold, bank/walletBlue, transfer, debt, chartLine)
 * - [LocalFinancialTypography] for tabular lining figures
 * - [LocalFinancialPrivacyFormatter] for dynamic public privacy scaling & masking
 */
@Composable
fun MoneyManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    privacyFormatter: FinancialPrivacyFormatter = FinancialPrivacyFormatter(),
    dateFormat: String = "EEE, dd MMM yyyy",
    currencySymbol: String = privacyFormatter.currencySymbol,
    fiscalYearContext: FiscalYearContext = FiscalYearContext(),
    uiPreferences: UiPreferences = UiPreferences(),
    settingsActions: SettingsActions = NoOpSettingsActions,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val financialColors = if (darkTheme) DarkFinancialColors else LightFinancialColors

    CompositionLocalProvider(
        LocalFinancialColors provides financialColors,
        LocalFinancialTypography provides DefaultFinancialTypography,
        LocalFinancialPrivacyFormatter provides privacyFormatter,
        LocalDateFormat provides dateFormat,
        LocalCurrencySymbol provides currencySymbol,
        LocalFiscalYearContext provides fiscalYearContext,
        LocalUiPreferences provides uiPreferences,
        LocalSettingsActions provides settingsActions
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
