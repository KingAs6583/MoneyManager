package com.fidluc.moneymanager.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter

private val DarkColorScheme = darkColorScheme(
    primary = Emerald500,
    onPrimary = Color.Black,
    primaryContainer = EmeraldDarkContainer,
    onPrimaryContainer = EmeraldOnContainerDark,

    secondary = WalletBlue500,
    onSecondary = Color.White,
    secondaryContainer = WalletBlueDarkContainer,
    onSecondaryContainer = WalletBlueOnContainerDark,

    tertiary = Amber500,
    onTertiary = Color.Black,
    tertiaryContainer = AmberDarkContainer,
    onTertiaryContainer = AmberOnContainerDark,

    error = Rose500,
    onError = Color.White,
    errorContainer = RoseDarkContainer,
    onErrorContainer = RoseOnContainerDark,

    background = ForestDarkBackground,
    onBackground = ForestDarkOnSurface,
    surface = ForestDarkSurface,
    onSurface = ForestDarkOnSurface,
    surfaceVariant = ForestDarkSurfaceVariant,
    onSurfaceVariant = ForestDarkOnSurfaceVariant,
    surfaceContainer = ForestDarkSurfaceContainer,
    outline = ForestDarkOutline
)

private val LightColorScheme = lightColorScheme(
    primary = Emerald600,
    onPrimary = Color.White,
    primaryContainer = EmeraldLightContainer,
    onPrimaryContainer = EmeraldOnContainerLight,

    secondary = WalletBlue600,
    onSecondary = Color.White,
    secondaryContainer = WalletBlueLightContainer,
    onSecondaryContainer = WalletBlueOnContainerLight,

    tertiary = Amber600,
    onTertiary = Color.White,
    tertiaryContainer = AmberLightContainer,
    onTertiaryContainer = AmberOnContainerLight,

    error = Rose600,
    onError = Color.White,
    errorContainer = RoseLightContainer,
    onErrorContainer = RoseOnContainerLight,

    background = ForestLightBackground,
    onBackground = ForestLightOnSurface,
    surface = ForestLightSurface,
    onSurface = ForestLightOnSurface,
    surfaceVariant = ForestLightSurfaceVariant,
    onSurfaceVariant = ForestLightOnSurfaceVariant,
    surfaceContainer = ForestLightSurfaceContainer,
    outline = ForestLightOutline
)

/**
 * MoneyManagerTheme provides Material 3 theming harmonized with the app icon & color theory:
 * - Cream / Warm Ivory surfaces in Light Mode (`#FAF7F2` background, `#FFFFFF` surface)
 * - Obsidian & Satin Gold surfaces in Dark Mode (`#0A0D0C` background, `#121B19` surface)
 * - [LocalFinancialColors] for domain semantics (income/emerald, expense/rose, alert/coral, asset/gold, bank/walletBlue, transfer, debt, chartLine)
 * - [LocalFinancialTypography] for tabular lining figures
 * - [LocalFinancialPrivacyFormatter] for dynamic public privacy scaling & masking
 */
@Composable
fun MoneyManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    privacyFormatter: FinancialPrivacyFormatter = FinancialPrivacyFormatter(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.surface.toArgb()
        }
    }

    val financialColors = if (darkTheme) DarkFinancialColors else LightFinancialColors

    CompositionLocalProvider(
        LocalFinancialColors provides financialColors,
        LocalFinancialTypography provides FinancialTypography(),
        LocalFinancialPrivacyFormatter provides privacyFormatter
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
