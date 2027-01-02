package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.feature.achievements.AchievementsScreen
import com.fidluc.moneymanager.feature.analytics.DashboardScreen
import com.fidluc.moneymanager.feature.analytics.StatsHealthViewModel
import com.fidluc.moneymanager.feature.analytics.StatsSplitViewModel
import com.fidluc.moneymanager.feature.analytics.StatsTrendsViewModel
import com.fidluc.moneymanager.feature.settings.ArchivedItemsScreen
import com.fidluc.moneymanager.feature.settings.HelpGlossaryScreen
import com.fidluc.moneymanager.feature.settings.SettingsScreen
import com.fidluc.moneymanager.feature.settings.SettingsViewModel
import com.fidluc.moneymanager.feature.tax.TaxAndPnlScreen
import com.fidluc.moneymanager.feature.tax.TaxPnlFlowsViewModel
import com.fidluc.moneymanager.feature.tax.TaxRegimesViewModel
import com.fidluc.moneymanager.feature.tax.TaxTemplateEditorScreen
import com.fidluc.moneymanager.feature.tax.TaxTemplateEditorViewModel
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
                database = app.database,
                biometricAuthManager = app.biometricAuthManager,
                achievementEngine = app.achievementEngine,
                accountRepository = app.accountRepository,
                envelopeRepository = app.envelopeRepository,
                appConfigDataStore = app.appConfigDataStore
            )
        )
        SettingsScreen(
            viewModel = settingsViewModel,
            onNavigateToScheduledRules = {
                navController.navigate(AppRoutes.ScheduledRulesRoute)
            },
            onNavigateToSavedTemplates = {
                navController.navigate(AppRoutes.SavedTemplatesRoute)
            },
            onNavigateToFinancialReports = {
                navController.navigate(AppRoutes.FinancialReportsRoute)
            },
            onNavigateToStatementImport = {
                navController.navigate(AppRoutes.StatementImportRoute())
            },
            onNavigateToDataPortability = {
                navController.navigate(AppRoutes.DataPortabilityRoute)
            },
            onNavigateToEnvelopeRules = {
                navController.navigate(AppRoutes.EnvelopeRulesRoute())
            },
            onNavigateToTaxAndPnl = {
                if (BuildConfig.DEBUG) {
                    navController.navigate(AppRoutes.TaxAndPnlRoute())
                }
            },
            onNavigateToCalculator = {
                navController.navigate(AppRoutes.CalculatorRoute(isStandaloneUtility = true))
            },
            onNavigateToTradingPnL = {
                navController.navigate(AppRoutes.TradingPnLRoute)
            },
            onNavigateToAchievements = {
                navController.navigate(AppRoutes.AchievementsRoute)
            },
            onNavigateToTestSettings = {
                if (BuildConfig.DEBUG) {
                    navController.navigate(AppRoutes.TestSettingsRoute)
                }
            },
            onNavigateToHelpGlossary = {
                navController.navigate(AppRoutes.HelpGlossaryRoute)
            },
            onNavigateToArchivedItems = {
                navController.navigate(AppRoutes.ArchivedItemsRoute)
            },
            contentPadding = innerPadding
        )
    }

    // 2. Dashboard Screen (Top-Level)
    composable<AppRoutes.DashboardRoute> {
        val healthViewModel: StatsHealthViewModel = viewModel(
            factory = StatsHealthViewModel.Factory(
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                investmentRepository = app.investmentRepository,
                fiscalYearStartMonthFlow = app.appSettingsDataStore.fiscalYearStartMonthEnumFlow
            )
        )
        val splitViewModel: StatsSplitViewModel = viewModel(
            factory = StatsSplitViewModel.Factory(
                transactionRepository = app.transactionRepository,
                fiscalYearStartMonthFlow = app.appSettingsDataStore.fiscalYearStartMonthEnumFlow
            )
        )
        val trendsViewModel: StatsTrendsViewModel = viewModel(
            factory = StatsTrendsViewModel.Factory(
                transactionRepository = app.transactionRepository,
                fiscalYearStartMonthFlow = app.appSettingsDataStore.fiscalYearStartMonthEnumFlow
            )
        )

        DashboardScreen(
            healthViewModel = healthViewModel,
            splitViewModel = splitViewModel,
            trendsViewModel = trendsViewModel,
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToTaxAndPnl = {
                if (BuildConfig.DEBUG) {
                    navController.navigate(AppRoutes.TaxAndPnlRoute())
                }
            },
            onNavigateToTradingPnL = {
                navController.navigate(AppRoutes.TradingPnLRoute)
            },
            onNavigateToFinancialReports = {
                navController.navigate(AppRoutes.FinancialReportsRoute)
            },
            contentPadding = innerPadding
        )
    }

    // 3. Taxation & Annual Profit/Loss
    composable<AppRoutes.TaxAndPnlRoute> {
        if (!BuildConfig.DEBUG) {
            LaunchedEffect(Unit) { navController.popBackStack() }
            return@composable
        }
        val regimesViewModel: TaxRegimesViewModel = viewModel(
            factory = TaxRegimesViewModel.Factory(
                transactionRepository = app.transactionRepository,
                accountRepository = app.accountRepository,
                investmentRepository = app.investmentRepository,
                appSettingsDataStore = app.appSettingsDataStore,
                taxTemplateRepository = app.taxTemplateRepository,
                application = app,
                dataPortabilityRepository = app.dataPortabilityRepository
            )
        )
        val pnlFlowsViewModel: TaxPnlFlowsViewModel = viewModel(
            factory = TaxPnlFlowsViewModel.Factory(
                transactionRepository = app.transactionRepository,
                investmentRepository = app.investmentRepository,
                taxTemplateRepository = app.taxTemplateRepository,
                appSettingsDataStore = app.appSettingsDataStore
            )
        )
        TaxAndPnlScreen(
            regimesViewModel = regimesViewModel,
            pnlFlowsViewModel = pnlFlowsViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToTemplateEditor = { templateId ->
                navController.navigate(AppRoutes.TaxTemplateEditorRoute(templateId))
            }
        )
    }

    // 3b. Universal Tax Profile & Slab Template Builder
    composable<AppRoutes.TaxTemplateEditorRoute> { backStackEntry ->
        if (!BuildConfig.DEBUG) {
            LaunchedEffect(Unit) { navController.popBackStack() }
            return@composable
        }
        val route = backStackEntry.toRoute<AppRoutes.TaxTemplateEditorRoute>()
        val editorViewModel: TaxTemplateEditorViewModel = viewModel(
            factory = TaxTemplateEditorViewModel.Factory(
                templateId = route.templateId,
                taxTemplateRepository = app.taxTemplateRepository
            )
        )
        TaxTemplateEditorScreen(
            viewModel = editorViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 4. Achievements & Milestones (Trophy Cabinet)
    composable<AppRoutes.AchievementsRoute> {
        val streakDays by app.appConfigDataStore.currentStreakDaysFlow
            .collectAsStateWithLifecycle(initialValue = 0)
        val longestStreak by app.appConfigDataStore.longestStreakDaysFlow
            .collectAsStateWithLifecycle(initialValue = 0)

        AchievementsScreen(
            achievementEngine = app.achievementEngine,
            currentStreakDays = streakDays,
            longestStreakDays = longestStreak,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToTestLab = {
                if (BuildConfig.DEBUG) {
                    navController.navigate(AppRoutes.AchievementTestLabRoute)
                }
            }
        )
    }

    registerDebugQaDestinations(app = app, navController = navController)

    // 9. Help & Financial Glossary
    composable<AppRoutes.HelpGlossaryRoute> {
        HelpGlossaryScreen(
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 10. Archived Items (Accounts, Categories, Envelopes)
    composable<AppRoutes.ArchivedItemsRoute> {
        val settingsViewModel: SettingsViewModel = viewModel(
            factory = SettingsViewModel.Factory(
                appSettingsDataStore = app.appSettingsDataStore,
                database = app.database,
                biometricAuthManager = app.biometricAuthManager,
                achievementEngine = app.achievementEngine,
                accountRepository = app.accountRepository,
                envelopeRepository = app.envelopeRepository,
                appConfigDataStore = app.appConfigDataStore
            )
        )
        ArchivedItemsScreen(
            viewModel = settingsViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToAccountDetail = { accountId ->
                navController.navigate(AppRoutes.AccountDetailRoute(accountId))
            },
            onNavigateToCategoryDetail = { categoryId ->
                navController.navigate(AppRoutes.CategoryDetailRoute(categoryId))
            },
            onNavigateToEnvelopeDetail = { envelopeId ->
                navController.navigate(AppRoutes.EnvelopeDetailRoute(envelopeId))
            }
        )
    }
}

