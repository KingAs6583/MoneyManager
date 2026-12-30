package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.feature.qalab.AchievementTestLabScreen
import com.fidluc.moneymanager.feature.qalab.CapitalTestLabScreen
import com.fidluc.moneymanager.feature.qalab.CapitalTestLabViewModel
import com.fidluc.moneymanager.feature.qalab.TestSettingsScreen
import com.fidluc.moneymanager.feature.qalab.TestSettingsViewModel
import com.fidluc.moneymanager.ui.navigation.AppRoutes

/**
 * Debug & uitest destination registrar for all QA Lab screens.
 * Never compiled into release or benchmark builds.
 */
internal fun NavGraphBuilder.registerDebugQaDestinations(
    app: MoneyManagerApplication,
    navController: NavController
) {
    composable<AppRoutes.AchievementTestLabRoute> {
        AchievementTestLabScreen(
            achievementEngine = app.achievementEngine,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<AppRoutes.TestSettingsRoute> {
        val testViewModel: TestSettingsViewModel = viewModel(
            factory = TestSettingsViewModel.Factory(
                database = app.database,
                appConfigDataStore = app.appConfigDataStore,
                achievementEngine = app.achievementEngine,
                startupCatchUpEngine = app.startupCatchUpEngine,
                appContext = app.applicationContext,
                appSettingsDataStore = app.appSettingsDataStore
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
            onNavigateToCreateAsset = { navController.navigate(AppRoutes.AddCapitalizedAssetRoute()) },
            onNavigateToTaxAndPnl = { navController.navigate(AppRoutes.TaxAndPnlRoute()) },
            onNavigateToEnvelopes = { navController.navigate(AppRoutes.AccountCategoryHubRoute) },
            onNavigateToSettings = { navController.navigate(AppRoutes.SettingsRoute) }
        )
    }

    composable<AppRoutes.CapitalTestLabRoute> {
        val capitalViewModel: CapitalTestLabViewModel = viewModel(
            factory = CapitalTestLabViewModel.Factory(
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                assetRepository = app.assetRepository,
                debtLoanRepository = app.debtLoanRepository,
                investmentRepository = app.investmentRepository,
                envelopeRepository = app.envelopeRepository,
                achievementEngine = app.achievementEngine,
                database = app.database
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
