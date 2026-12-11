package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.foundation.layout.PaddingValues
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
import com.fidluc.moneymanager.feature.qalab.AchievementTestLabScreen
import com.fidluc.moneymanager.feature.qalab.CapitalTestLabScreen
import com.fidluc.moneymanager.feature.qalab.CapitalTestLabViewModel
import com.fidluc.moneymanager.feature.qalab.TestSettingsScreen
import com.fidluc.moneymanager.feature.qalab.TestSettingsViewModel
import com.fidluc.moneymanager.feature.settings.ArchivedItemsScreen
import com.fidluc.moneymanager.feature.settings.AuditArchiveScreen
import com.fidluc.moneymanager.feature.settings.AuditArchiveViewModel
import com.fidluc.moneymanager.feature.settings.HelpGlossaryScreen
import com.fidluc.moneymanager.feature.settings.SettingsScreen
import com.fidluc.moneymanager.feature.settings.SettingsViewModel
import com.fidluc.moneymanager.feature.tax.TaxAndPnlScreen
import com.fidluc.moneymanager.feature.tax.TaxPnlFlowsViewModel
import com.fidluc.moneymanager.feature.tax.TaxRegimesViewModel
import com.fidluc.moneymanager.feature.tax.TaxTemplateEditorScreen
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
                envelopeRepository = app.envelopeRepository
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
                navController.navigate(AppRoutes.EnvelopeRulesRoute)
            },
            onNavigateToTaxAndPnl = {
                navController.navigate(AppRoutes.TaxAndPnlRoute())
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
                navController.navigate(AppRoutes.TestSettingsRoute)
            },
            onNavigateToAuditArchive = { uriString ->
                navController.navigate(AppRoutes.AuditArchiveRoute(uriString = uriString))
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
                investmentRepository = app.investmentRepository
            )
        )
        val splitViewModel: StatsSplitViewModel = viewModel(
            factory = StatsSplitViewModel.Factory(
                transactionRepository = app.transactionRepository
            )
        )
        val trendsViewModel: StatsTrendsViewModel = viewModel(
            factory = StatsTrendsViewModel.Factory(
                transactionRepository = app.transactionRepository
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
                navController.navigate(AppRoutes.TaxAndPnlRoute())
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
        val regimesViewModel: TaxRegimesViewModel = viewModel(
            factory = TaxRegimesViewModel.Factory(
                transactionRepository = app.transactionRepository,
                accountRepository = app.accountRepository,
                investmentRepository = app.investmentRepository,
                appSettingsDataStore = app.appSettingsDataStore,
                taxTemplateRepository = app.taxTemplateRepository
            )
        )
        val pnlFlowsViewModel: TaxPnlFlowsViewModel = viewModel(
            factory = TaxPnlFlowsViewModel.Factory(
                transactionRepository = app.transactionRepository,
                investmentRepository = app.investmentRepository,
                taxTemplateRepository = app.taxTemplateRepository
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
        val route = backStackEntry.toRoute<AppRoutes.TaxTemplateEditorRoute>()
        TaxTemplateEditorScreen(
            templateId = route.templateId,
            taxTemplateRepository = app.taxTemplateRepository,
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
            onNavigateToTestLab = { navController.navigate(AppRoutes.AchievementTestLabRoute) }
        )
    }

    if (BuildConfig.DEBUG) {
        // 5. Milestone Test Lab (Debug Only)
        composable<AppRoutes.AchievementTestLabRoute> {
            AchievementTestLabScreen(
                achievementEngine = app.achievementEngine,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // 6. Developer & Testing Lab (Debug Only)
        composable<AppRoutes.TestSettingsRoute> {
            val testViewModel: TestSettingsViewModel = viewModel(
                factory = TestSettingsViewModel.Factory(
                    database = app.database,
                    appConfigDataStore = app.appConfigDataStore,
                    achievementEngine = app.achievementEngine,
                    startupCatchUpEngine = app.startupCatchUpEngine,
                    appContext = app.applicationContext
                )
            )
            TestSettingsScreen(
                viewModel = testViewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToTestLab = { navController.navigate(AppRoutes.AchievementTestLabRoute) },
                onNavigateToCapitalLab = { navController.navigate(AppRoutes.CapitalTestLabRoute) },
                onNavigateToOnboarding = { navController.navigate(AppRoutes.OnboardingRoute) },
                onNavigateToFinancialReports = { navController.navigate(AppRoutes.FinancialReportsRoute) },
                onNavigateToStatementImport = { navController.navigate(AppRoutes.StatementImportRoute()) },
                onNavigateToRecordTrade = { navController.navigate(AppRoutes.RecordTradeRoute()) },
                onNavigateToTaxTemplateEditor = { navController.navigate(AppRoutes.TaxTemplateEditorRoute()) },
                onNavigateToCreateAccount = { navController.navigate(AppRoutes.CreateAccountRoute()) },
                onNavigateToCreateDebtLoan = { navController.navigate(AppRoutes.CreateDebtLoanRoute()) },
                onNavigateToCreateAsset = { navController.navigate(AppRoutes.AddCapitalizedAssetRoute()) }
            )
        }

        // 7. Capital & Equity Inspector Lab (Debug Only)
        composable<AppRoutes.CapitalTestLabRoute> {
            val capitalViewModel: CapitalTestLabViewModel = viewModel(
                factory = CapitalTestLabViewModel.Factory(
                    accountRepository = app.accountRepository,
                    transactionRepository = app.transactionRepository,
                    assetRepository = app.assetRepository,
                    debtLoanRepository = app.debtLoanRepository,
                    investmentRepository = app.investmentRepository,
                    envelopeRepository = app.envelopeRepository,
                    achievementEngine = app.achievementEngine
                )
            )
            CapitalTestLabScreen(
                viewModel = capitalViewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToTransactionDetail = { journalId ->
                    navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
                },
                onNavigateToAssetHistory = { assetId ->
                    navController.navigate(AppRoutes.AssetHistoryRoute(assetId = assetId))
                }
            )
        }
    }

    // 8. Read-Only FY Audit Archive Viewer
    composable<AppRoutes.AuditArchiveRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.AuditArchiveRoute>()
        val auditViewModel: AuditArchiveViewModel = viewModel(
            factory = AuditArchiveViewModel.Factory(
                appContext = app,
                uriString = route.uriString
            )
        )
        AuditArchiveScreen(
            viewModel = auditViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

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
                envelopeRepository = app.envelopeRepository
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

