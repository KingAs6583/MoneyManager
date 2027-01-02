package com.fidluc.moneymanager.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.achievements.components.MilestoneCelebrationDialog
import com.fidluc.moneymanager.core.preferences.ThemeMode
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.SettingsActions
import com.fidluc.moneymanager.core.ui.privacy.UiPreferences
import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.ui.navigation.AppBottomNavBar
import com.fidluc.moneymanager.ui.navigation.AppRoutes
import com.fidluc.moneymanager.ui.navigation.graphs.accountsNavGraph
import com.fidluc.moneymanager.ui.navigation.graphs.envelopesNavGraph
import com.fidluc.moneymanager.ui.navigation.graphs.investmentsNavGraph
import com.fidluc.moneymanager.ui.navigation.graphs.ledgerNavGraph
import com.fidluc.moneymanager.ui.navigation.graphs.onboardingNavGraph
import com.fidluc.moneymanager.ui.navigation.graphs.portabilityNavGraph
import com.fidluc.moneymanager.ui.navigation.graphs.settingsNavGraph
import com.fidluc.moneymanager.ui.security.BiometricLockOverlay
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private fun NavDestination?.isTopLevelDestination(): Boolean = this?.let { dest ->
    dest.hasRoute<AppRoutes.LedgerRoute>() ||
            dest.hasRoute<AppRoutes.AccountCategoryHubRoute>() ||
            dest.hasRoute<AppRoutes.InvestmentsRoute>() ||
            dest.hasRoute<AppRoutes.SettingsRoute>() ||
            dest.hasRoute<AppRoutes.DashboardRoute>()
} ?: false

private const val TAB_TRANSITION_MS = 150
private const val DRILLDOWN_TRANSITION_MS = 180
private const val DRILLDOWN_SLIDE_DIVISOR = 12

/**
 * Root Application Composable with Type-Safe Jetpack Compose Navigation,
 * Single Root Scaffold, AppBottomNavBar, and BiometricLockOverlay.
 *
 * Child route definitions are encapsulated into modular NavGraphBuilder extensions
 * under `ui.navigation.graphs` to eliminate bracket nesting and prevent recompilation cascades.
 */
@Composable
fun App(
    modifier: Modifier = Modifier,
    isLocked: Boolean = false,
    onUnlockRequested: () -> Unit = {},
    lockErrorMessage: String? = null,
    canDisableLockToRecover: Boolean = false,
    onDisableLockAndRecover: () -> Unit = {},
    canUseDevicePinToRecover: Boolean = false,
    onUseDevicePinRequested: () -> Unit = {},
    canOpenSecuritySettings: Boolean = false,
    onOpenSecuritySettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = context.applicationContext as MoneyManagerApplication

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val isOnboardingCompletedSync = remember { app.appConfigDataStore.isOnboardingCompletedSync }
    val isOnboardingCompleted by app.appConfigDataStore.isOnboardingCompletedFlow
        .collectAsStateWithLifecycle(initialValue = isOnboardingCompletedSync)

    val systemDark = isSystemInDarkTheme()
    val initialThemeMode = remember { app.appSettingsDataStore.getThemeModeSync() }
    val themeMode by app.appSettingsDataStore.themeModeFlow
        .collectAsStateWithLifecycle(initialValue = initialThemeMode)

    val resolvedDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val defaultCurrencySymbol = remember { LocaleCurrencyHelper.getDefaultCurrencySymbol() }
    val defaultNumberScaleSystem = remember { LocaleCurrencyHelper.getDefaultNumberScaleSystem() }
    val defaultFiscalYearStartMonth =
        remember { LocaleCurrencyHelper.getDefaultFiscalYearStartMonth() }

    val privacyMode by app.appSettingsDataStore.privacyModeFlow
        .collectAsStateWithLifecycle(initialValue = PrivacyScalerMode.NORMAL)

    val currencySymbol by app.appSettingsDataStore.currencySymbolFlow
        .collectAsStateWithLifecycle(initialValue = defaultCurrencySymbol)

    val dateFormat by app.appSettingsDataStore.dateFormatFlow
        .collectAsStateWithLifecycle(initialValue = "EEE, dd MMM yyyy")

    val numberScaleSystem by app.appSettingsDataStore.numberScaleSystemFlow
        .collectAsStateWithLifecycle(initialValue = defaultNumberScaleSystem)

    val compactCardNumbers by app.appSettingsDataStore.compactCardNumbersFlow
        .collectAsStateWithLifecycle(initialValue = true)

    val wrapListItemText by app.appSettingsDataStore.wrapListItemTextFlow
        .collectAsStateWithLifecycle(initialValue = false)

    val stealthModeEnabled by app.appSettingsDataStore.stealthModeEnabledFlow
        .collectAsStateWithLifecycle(initialValue = true)

    val fiscalYearStartMonth by app.appSettingsDataStore.fiscalYearStartMonthEnumFlow
        .collectAsStateWithLifecycle(initialValue = defaultFiscalYearStartMonth)

    val pendingCelebration by app.achievementEngine.pendingCelebrationState
        .collectAsStateWithLifecycle()

    val privacyFormatter = remember(
        privacyMode,
        currencySymbol,
        numberScaleSystem,
        compactCardNumbers,
        wrapListItemText,
        stealthModeEnabled
    ) {
        FinancialPrivacyFormatter(
            mode = privacyMode,
            currencySymbol = currencySymbol,
            numberScaleSystem = numberScaleSystem,
            useCompactOnCards = compactCardNumbers,
            wrapListItemText = wrapListItemText,
            isStealthModeEnabled = stealthModeEnabled
        )
    }

    val fiscalYearContext = remember(fiscalYearStartMonth) {
        FiscalYearContext(startMonth = fiscalYearStartMonth)
    }

    val coroutineScope = rememberCoroutineScope()
    val settingsActions = remember(app.appSettingsDataStore) {
        object : SettingsActions {
            override fun togglePrivacyMode() {
                coroutineScope.launch {
                    val currentMode = app.appSettingsDataStore.privacyModeFlow.first()
                    val nextMode = if (currentMode == PrivacyScalerMode.NORMAL) {
                        PrivacyScalerMode.MASKED
                    } else {
                        PrivacyScalerMode.NORMAL
                    }
                    app.appSettingsDataStore.setPrivacyMode(nextMode)
                }
            }

            override fun setPrivacyMode(mode: PrivacyScalerMode) {
                coroutineScope.launch {
                    app.appSettingsDataStore.setPrivacyMode(mode)
                }
            }

            override fun setCurrencySymbol(symbol: String) {
                coroutineScope.launch {
                    app.appSettingsDataStore.setCurrencySymbol(symbol)
                }
            }

            override fun setDateFormat(format: String) {
                coroutineScope.launch {
                    app.appSettingsDataStore.setDateFormat(format)
                }
            }

            override fun setDarkTheme(enabled: Boolean) {
                coroutineScope.launch {
                    app.appSettingsDataStore.setDarkTheme(enabled)
                }
            }
        }
    }

    val uiPreferences =
        remember(numberScaleSystem, compactCardNumbers, wrapListItemText, stealthModeEnabled) {
            UiPreferences(
                numberScaleSystem = numberScaleSystem,
                compactCardNumbers = compactCardNumbers,
                wrapListItemText = wrapListItemText,
                stealthModeEnabled = stealthModeEnabled
            )
        }

    MoneyManagerTheme(
        darkTheme = resolvedDarkTheme,
        privacyFormatter = privacyFormatter,
        dateFormat = dateFormat,
        currencySymbol = currencySymbol,
        fiscalYearContext = fiscalYearContext,
        uiPreferences = uiPreferences,
        settingsActions = settingsActions
    ) {
        // Show bottom navigation bar only on top-level routes
        val isTopLevelRoute = currentDestination.isTopLevelDestination()

        val startDestination: AppRoutes = remember {
            if (isOnboardingCompletedSync) {
                AppRoutes.LedgerRoute
            } else {
                AppRoutes.OnboardingRoute
            }
        }

        Box(modifier = modifier.fillMaxSize()) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (isTopLevelRoute) {
                        AppBottomNavBar(navController = navController)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isLocked) Modifier.clearAndSetSemantics {} else Modifier)
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    enterTransition = {
                        if (initialState.destination.isTopLevelDestination() &&
                            targetState.destination.isTopLevelDestination()
                        ) {
                            fadeIn(tween(TAB_TRANSITION_MS))
                        } else {
                            slideInHorizontally(tween(DRILLDOWN_TRANSITION_MS)) {
                                it / DRILLDOWN_SLIDE_DIVISOR
                            } + fadeIn(tween(DRILLDOWN_TRANSITION_MS))
                        }
                    },
                    exitTransition = {
                        if (initialState.destination.isTopLevelDestination() &&
                            targetState.destination.isTopLevelDestination()
                        ) {
                            fadeOut(tween(TAB_TRANSITION_MS))
                        } else {
                            fadeOut(tween(DRILLDOWN_TRANSITION_MS))
                        }
                    },
                    popEnterTransition = {
                        if (initialState.destination.isTopLevelDestination() &&
                            targetState.destination.isTopLevelDestination()
                        ) {
                            fadeIn(tween(TAB_TRANSITION_MS))
                        } else {
                            fadeIn(tween(DRILLDOWN_TRANSITION_MS))
                        }
                    },
                    popExitTransition = {
                        if (initialState.destination.isTopLevelDestination() &&
                            targetState.destination.isTopLevelDestination()
                        ) {
                            fadeOut(tween(TAB_TRANSITION_MS))
                        } else {
                            slideOutHorizontally(tween(DRILLDOWN_TRANSITION_MS)) {
                                it / DRILLDOWN_SLIDE_DIVISOR
                            } + fadeOut(tween(DRILLDOWN_TRANSITION_MS))
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    onboardingNavGraph(navController = navController, app = app)
                    ledgerNavGraph(
                        navController = navController,
                        app = app,
                        innerPadding = innerPadding
                    )
                    accountsNavGraph(
                        navController = navController,
                        app = app,
                        innerPadding = innerPadding
                    )
                    investmentsNavGraph(
                        navController = navController,
                        app = app,
                        innerPadding = innerPadding
                    )
                    envelopesNavGraph(
                        navController = navController,
                        app = app
                    )
                    portabilityNavGraph(navController = navController, app = app)
                    settingsNavGraph(
                        navController = navController,
                        app = app,
                        innerPadding = innerPadding
                    )
                }
            }

            // Full-screen biometric security barrier overlay
            if (isLocked) {
                BiometricLockOverlay(
                    onUnlockRequested = onUnlockRequested,
                    errorMessage = lockErrorMessage,
                    canDisableLockToRecover = canDisableLockToRecover,
                    onDisableLockAndRecover = onDisableLockAndRecover,
                    canUseDevicePinToRecover = canUseDevicePinToRecover,
                    onUseDevicePinRequested = onUseDevicePinRequested,
                    canOpenSecuritySettings = canOpenSecuritySettings,
                    onOpenSecuritySettings = onOpenSecuritySettings
                )
            }

            // Root-level milestone celebration modal (suppressed during onboarding and while locked)
            val isNotOnboarding =
                isOnboardingCompleted && currentDestination?.hasRoute<AppRoutes.OnboardingRoute>() != true
            val celebration = pendingCelebration
            if (celebration != null && isNotOnboarding && !isLocked) {
                MilestoneCelebrationDialog(
                    badge = celebration,
                    onDismiss = {
                        coroutineScope.launch {
                            app.achievementEngine.dismissCelebration(celebration)
                        }
                    },
                    onViewTrophy = {
                        coroutineScope.launch {
                            app.achievementEngine.dismissCelebration(celebration)
                        }
                        navController.navigate(AppRoutes.AchievementsRoute) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }
    }
}
