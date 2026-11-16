package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.feature.portability.DataPortabilityScreen
import com.fidluc.moneymanager.feature.portability.DataPortabilityViewModel
import com.fidluc.moneymanager.ui.navigation.AppRoutes

/**
 * Navigation graph extension for Data Portability (Export, Backup/Restore, Statement Import, FY Archive).
 */
fun NavGraphBuilder.portabilityNavGraph(
    navController: NavController,
    app: MoneyManagerApplication
) {
    composable<AppRoutes.DataPortabilityRoute> {
        val portabilityViewModel: DataPortabilityViewModel = viewModel(
            factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return DataPortabilityViewModel(
                        dataPortabilityRepository = app.dataPortabilityRepository,
                        accountRepository = app.accountRepository,
                        transactionRepository = app.transactionRepository,
                        appSettingsDataStore = app.appSettingsDataStore
                    ) as T
                }
            }
        )
        DataPortabilityScreen(
            viewModel = portabilityViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }
}

