package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.feature.achievements.AchievementTestLabScreen
import com.fidluc.moneymanager.feature.achievements.AchievementsScreen
import com.fidluc.moneymanager.feature.analytics.DashboardScreen
import com.fidluc.moneymanager.feature.analytics.StatsViewModel
import com.fidluc.moneymanager.feature.settings.SettingsScreen
import com.fidluc.moneymanager.feature.settings.SettingsViewModel
import com.fidluc.moneymanager.feature.tax.TaxAndPnlScreen
import com.fidluc.moneymanager.feature.tax.TaxAndPnlViewModel
import com.fidluc.moneymanager.ui.navigation.AppRoutes

/**
 * Navigation graph extension for Settings, Analytics Dashboard, and Taxation & PnL.
 */
fun NavGraphBuilder.settingsNavGraph(
    navController: NavController,
    app: MoneyManagerApplication,
    innerPadding: PaddingValues
) {
    // 1. Settings Screen (Top-Level)
    composable<AppRoutes.SettingsRoute> {
        val settingsViewModel: SettingsViewModel = viewModel(
            factory = SettingsViewModel.Factory(
                appSettingsDataStore = app.appSettingsDataStore,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                database = app.database,
                biometricAuthManager = app.biometricAuthManager
            )
        )
        SettingsScreen(
            viewModel = settingsViewModel,
            onNavigateToOnboarding = {
                navController.navigate(AppRoutes.OnboardingRoute)
            },
            onNavigateToScheduledRules = {
                navController.navigate(AppRoutes.ScheduledRulesRoute)
            },
            onNavigateToSavedTemplates = {
                navController.navigate(AppRoutes.SavedTemplatesRoute)
            },
            onNavigateToDataPortability = {
                navController.navigate(AppRoutes.DataPortabilityRoute)
            },
            onNavigateToDebtLoans = {
                navController.navigate(AppRoutes.DebtLoanRoute())
            },
            onNavigateToEnvelopeRules = {
                navController.navigate(AppRoutes.EnvelopeRulesRoute)
            },
            onNavigateToTaxAndPnl = {
                navController.navigate(AppRoutes.TaxAndPnlRoute())
            },
            onNavigateToCalculator = {
                navController.navigate(AppRoutes.CalculatorRoute())
            },
            onNavigateToTradingPnL = {
                navController.navigate(AppRoutes.TradingPnLRoute)
            },
            onNavigateToAchievements = {
                navController.navigate(AppRoutes.AchievementsRoute)
            },
            onNavigateToTestLab = {
                navController.navigate(AppRoutes.AchievementTestLabRoute)
            },
            contentPadding = innerPadding
        )
    }

    // 2. Dashboard Screen (Top-Level)
    composable<AppRoutes.DashboardRoute> {
        val dashboardViewModel: StatsViewModel = viewModel(
            factory = StatsViewModel.Factory(
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                assetRepository = app.assetRepository,
                investmentRepository = app.investmentRepository
            )
        )

        DashboardScreen(
            viewModel = dashboardViewModel,
            onNavigateToAddTransaction = { type ->
                navController.navigate(AppRoutes.AddTransactionRoute(transactionType = type))
            },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToCategoryHub = {
                navController.navigate(AppRoutes.AccountCategoryHubRoute)
            },
            onNavigateToCreateAccount = {
                navController.navigate(AppRoutes.CreateAccountRoute())
            },
            onNavigateToTaxAndPnl = {
                navController.navigate(AppRoutes.TaxAndPnlRoute())
            },
            onNavigateToTradingPnL = {
                navController.navigate(AppRoutes.TradingPnLRoute)
            },
            contentPadding = innerPadding
        )
    }

    // 3. Taxation & Annual Profit/Loss
    composable<AppRoutes.TaxAndPnlRoute> {
        val taxViewModel: TaxAndPnlViewModel = viewModel(
            factory = TaxAndPnlViewModel.Factory(
                transactionRepository = app.transactionRepository,
                accountRepository = app.accountRepository,
                investmentRepository = app.investmentRepository,
                assetRepository = app.assetRepository,
                appSettingsDataStore = app.appSettingsDataStore
            )
        )
        TaxAndPnlScreen(
            viewModel = taxViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 4. Achievements & Milestones (Trophy Cabinet)
    composable<AppRoutes.AchievementsRoute> {
        val streakDays by app.appConfigDataStore.currentStreakDaysFlow
            .collectAsStateWithLifecycle(initialValue = 1)
        val longestStreak by app.appConfigDataStore.longestStreakDaysFlow
            .collectAsStateWithLifecycle(initialValue = 1)

        AchievementsScreen(
            achievementEngine = app.achievementEngine,
            currentStreakDays = streakDays,
            longestStreakDays = longestStreak,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToTestLab = { navController.navigate(AppRoutes.AchievementTestLabRoute) }
        )
    }

    // 5. Milestone Test Lab (Debug Only)
    composable<AppRoutes.AchievementTestLabRoute> {
        AchievementTestLabScreen(
            achievementEngine = app.achievementEngine,
            onNavigateBack = { navController.popBackStack() }
        )
    }
}

