package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.feature.accounts.AccountCategoryHubViewModel
import com.fidluc.moneymanager.feature.envelopes.CreateEnvelopeRuleScreen
import com.fidluc.moneymanager.feature.envelopes.CreateEnvelopeRuleViewModel
import com.fidluc.moneymanager.feature.envelopes.CreateEnvelopeScreen
import com.fidluc.moneymanager.feature.envelopes.EnvelopeDetailScreen
import com.fidluc.moneymanager.feature.envelopes.EnvelopeDetailViewModel
import com.fidluc.moneymanager.feature.envelopes.EnvelopeRulesScreen
import com.fidluc.moneymanager.feature.envelopes.EnvelopeRulesViewModel
import com.fidluc.moneymanager.ui.navigation.AppRoutes

/**
 * Navigation graph extension for Virtual Envelopes, Rules, and Envelopes drilldown.
 */
fun NavGraphBuilder.envelopesNavGraph(
    navController: NavController,
    app: MoneyManagerApplication
) {
    // 1. Virtual Envelopes Hub (Redirect to Accounts Hub)
    composable<AppRoutes.EnvelopesRoute> {
        LaunchedEffect(Unit) {
            navController.navigate(AppRoutes.AccountCategoryHubRoute) {
                popUpTo(navController.graph.findStartDestination().id)
                launchSingleTop = true
            }
        }
    }

    // 2. Create / Edit Envelope
    composable<AppRoutes.CreateEnvelopeRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CreateEnvelopeRoute>()
        val hubViewModel: AccountCategoryHubViewModel = viewModel(
            factory = AccountCategoryHubViewModel.Factory(
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository
            )
        )
        CreateEnvelopeScreen(
            envelopeId = route.envelopeId,
            viewModel = hubViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 3. Envelope Detail / Drilldown Movement Ledger
    composable<AppRoutes.EnvelopeDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.EnvelopeDetailRoute>()
        val detailViewModel: EnvelopeDetailViewModel = viewModel(
            factory = EnvelopeDetailViewModel.Factory(
                envelopeId = route.envelopeId,
                envelopeRepository = app.envelopeRepository,
                assetRepository = app.assetRepository,
                accountRepository = app.accountRepository,
                debtLoanRepository = app.debtLoanRepository
            )
        )
        EnvelopeDetailScreen(
            viewModel = detailViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToEditEnvelope = { envId ->
                navController.navigate(AppRoutes.CreateEnvelopeRoute(envelopeId = envId))
            },
            onNavigateToCreateRule = {
                navController.navigate(
                    AppRoutes.CreateEnvelopeRuleRoute(envelopeId = route.envelopeId)
                )
            },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId = journalId))
            }
        )
    }

    // 4. Envelope Allocation Rules Management
    composable<AppRoutes.EnvelopeRulesRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.EnvelopeRulesRoute>()
        val rulesViewModel: EnvelopeRulesViewModel = viewModel(
            factory = EnvelopeRulesViewModel.Factory(
                envelopeRepository = app.envelopeRepository,
                accountRepository = app.accountRepository
            )
        )
        EnvelopeRulesScreen(
            viewModel = rulesViewModel,
            initialExpandedCategoryId = route.filterCategoryId,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToCreateRule = { categoryId, ruleId ->
                navController.navigate(
                    AppRoutes.CreateEnvelopeRuleRoute(
                        categoryId = categoryId,
                        ruleId = ruleId
                    )
                )
            }
        )
    }

    // 5. Create / Edit Envelope Allocation Rule
    composable<AppRoutes.CreateEnvelopeRuleRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CreateEnvelopeRuleRoute>()
        val createRuleViewModel: CreateEnvelopeRuleViewModel = viewModel(
            factory = CreateEnvelopeRuleViewModel.Factory(
                initialCategoryId = route.categoryId,
                initialRuleId = route.ruleId,
                initialEnvelopeId = route.envelopeId,
                envelopeRepository = app.envelopeRepository,
                accountRepository = app.accountRepository
            )
        )
        CreateEnvelopeRuleScreen(
            viewModel = createRuleViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }
}

