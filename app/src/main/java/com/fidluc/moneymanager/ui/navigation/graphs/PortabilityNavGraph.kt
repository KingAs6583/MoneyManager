package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.feature.portability.DataPortabilityScreen
import com.fidluc.moneymanager.feature.portability.DataPortabilityViewModel
import com.fidluc.moneymanager.feature.reports.FinancialReportsScreen
import com.fidluc.moneymanager.feature.reports.FinancialReportsViewModel
import com.fidluc.moneymanager.feature.statements.StatementImportScreen
import com.fidluc.moneymanager.feature.statements.StatementImportViewModel
import com.fidluc.moneymanager.ui.navigation.AppRoutes

/**
 * Navigation graph extension for Data Portability, Financial Reports, and Bank Statement Ingestion.
 */
fun NavGraphBuilder.portabilityNavGraph(
    navController: NavController,
    app: MoneyManagerApplication
) {
    composable<AppRoutes.DataPortabilityRoute> {
        val portabilityViewModel: DataPortabilityViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    DataPortabilityViewModel(
                        application = app,
                        dataPortabilityRepository = app.dataPortabilityRepository,
                        accountRepository = app.accountRepository,
                        transactionRepository = app.transactionRepository,
                        appSettingsDataStore = app.appSettingsDataStore,
                        googleDriveBackupManager = app.googleDriveBackupManager,
                        appConfigDataStore = app.appConfigDataStore
                    )
                }
            }
        )
        DataPortabilityScreen(
            viewModel = portabilityViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<AppRoutes.FinancialReportsRoute> {
        val reportsViewModel: FinancialReportsViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    FinancialReportsViewModel(
                        application = app,
                        dataPortabilityRepository = app.dataPortabilityRepository,
                        appSettingsDataStore = app.appSettingsDataStore,
                        taxTemplateRepository = app.taxTemplateRepository
                    )
                }
            }
        )
        FinancialReportsScreen(
            viewModel = reportsViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<AppRoutes.StatementImportRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.StatementImportRoute>()
        val importViewModel: StatementImportViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    StatementImportViewModel(
                        application = app,
                        sandboxRepository = app.statementSandboxRepository,
                        accountRepository = app.accountRepository,
                        appSettingsDataStore = app.appSettingsDataStore,
                        initialTargetAccountId = route.targetAccountId,
                        initialOpenSandbox = route.openSandbox
                    )
                }
            }
        )
        StatementImportScreen(
            viewModel = importViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }
}

