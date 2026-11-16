package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.foundation.layout.PaddingValues
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.feature.accounts.AccountCategoryHubScreen
import com.fidluc.moneymanager.feature.accounts.AccountCategoryHubViewModel
import com.fidluc.moneymanager.feature.accounts.AccountDetailScreen
import com.fidluc.moneymanager.feature.accounts.AccountDetailViewModel
import com.fidluc.moneymanager.feature.accounts.CategoryDetailScreen
import com.fidluc.moneymanager.feature.accounts.CategoryDetailViewModel
import com.fidluc.moneymanager.feature.accounts.CreateAccountScreen
import com.fidluc.moneymanager.feature.accounts.CreateCategoryScreen
import com.fidluc.moneymanager.ui.navigation.AppRoutes

/**
 * Navigation graph extension for Accounts, Categories, and drilldowns.
 */
fun NavGraphBuilder.accountsNavGraph(
    navController: NavController,
    app: MoneyManagerApplication,
    innerPadding: PaddingValues
) {
    // 1. Account & Category Hub
    composable<AppRoutes.AccountCategoryHubRoute> {
        val hubViewModel: AccountCategoryHubViewModel = viewModel(
            factory = AccountCategoryHubViewModel.Factory(
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                goalRepository = app.goalRepository
            )
        )
        AccountCategoryHubScreen(
            viewModel = hubViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToFilteredLedger = { accountId ->
                navController.navigate(AppRoutes.AccountDetailRoute(accountId))
            },
            onNavigateToAccountDetail = { accountId ->
                navController.navigate(AppRoutes.AccountDetailRoute(accountId))
            },
            onNavigateToCategoryDetail = { categoryId ->
                navController.navigate(AppRoutes.CategoryDetailRoute(categoryId))
            },
            onNavigateToCreateAccount = {
                navController.navigate(AppRoutes.CreateAccountRoute())
            },
            onNavigateToCreateAsset = {
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute())
            },
            onNavigateToCreateDebtLoan = {
                navController.navigate(AppRoutes.CreateDebtLoanRoute())
            },
            onNavigateToCreateCategory = { parentId ->
                navController.navigate(AppRoutes.CreateCategoryRoute(parentId = parentId))
            },
            onNavigateToCreateEnvelope = {
                navController.navigate(AppRoutes.CreateEnvelopeRoute())
            },
            onNavigateToEditAccount = { accountId ->
                navController.navigate(AppRoutes.CreateAccountRoute(accountId = accountId))
            },
            onNavigateToEditCategory = { categoryId ->
                navController.navigate(AppRoutes.CreateCategoryRoute(categoryId = categoryId))
            },
            onNavigateToEditEnvelope = { envelopeId ->
                navController.navigate(AppRoutes.CreateEnvelopeRoute(envelopeId = envelopeId))
            },
            onNavigateToEnvelopeDetail = { envelopeId ->
                navController.navigate(AppRoutes.EnvelopeDetailRoute(envelopeId = envelopeId))
            },
            onNavigateToEnvelopeRules = {
                navController.navigate(AppRoutes.EnvelopeRulesRoute)
            },
            onNavigateToCreateGoal = {
                navController.navigate(AppRoutes.CreateGoalRoute)
            },
            onNavigateToDebtLoans = {
                navController.navigate(AppRoutes.DebtLoanRoute())
            },
            onNavigateToTransfer = {
                navController.navigate(AppRoutes.AddTransactionRoute(transactionType = "TRANSFER"))
            },
            onNavigateToEnvelopesHub = {
                navController.navigate(AppRoutes.EnvelopesRoute)
            },
            showBackButton = false,
            contentPadding = innerPadding
        )
    }

    // 2. Create / Edit Account
    composable<AppRoutes.CreateAccountRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CreateAccountRoute>()
        val hubViewModel: AccountCategoryHubViewModel = viewModel(
            factory = AccountCategoryHubViewModel.Factory(
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository
            )
        )
        CreateAccountScreen(
            accountId = route.accountId,
            viewModel = hubViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToCreateAsset = { name, initialCost, notes, includeInNetWorth ->
                navController.navigate(
                    AppRoutes.AddCapitalizedAssetRoute(
                        initialName = name,
                        initialCost = initialCost,
                        initialNotes = notes,
                        initialIncludeInNetWorth = includeInNetWorth
                    )
                )
            },
            onNavigateToInvestments = {
                navController.navigate(AppRoutes.InvestmentsRoute) { launchSingleTop = true }
            },
            onNavigateToDebtLoan = { type, prefillName ->
                navController.navigate(
                    AppRoutes.CreateDebtLoanRoute(
                        initialType = type,
                        prefilledCounterpartyName = prefillName
                    )
                )
            }
        )
    }

    // 3. Create / Edit Category
    composable<AppRoutes.CreateCategoryRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CreateCategoryRoute>()
        val hubViewModel: AccountCategoryHubViewModel = viewModel(
            factory = AccountCategoryHubViewModel.Factory(
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository
            )
        )
        CreateCategoryScreen(
            parentId = route.parentId,
            categoryId = route.categoryId,
            viewModel = hubViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 4. Account Detail (Drilldown)
    composable<AppRoutes.AccountDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.AccountDetailRoute>()
        val accountDetailViewModel: AccountDetailViewModel = viewModel(
            factory = AccountDetailViewModel.Factory(
                accountId = route.accountId,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                assetRepository = app.assetRepository
            )
        )
        AccountDetailScreen(
            viewModel = accountDetailViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToEditAccount = { accountId ->
                navController.navigate(AppRoutes.CreateAccountRoute(accountId = accountId))
            },
            onNavigateToCreateAsset = { name, cost, notes, includeInNetWorth ->
                navController.navigate(
                    AppRoutes.AddCapitalizedAssetRoute(
                        initialName = name,
                        initialCost = cost,
                        initialNotes = notes,
                        initialIncludeInNetWorth = includeInNetWorth
                    )
                )
            },
            onNavigateToAssetHistory = { assetId ->
                navController.navigate(AppRoutes.AssetHistoryRoute(assetId = assetId))
            }
        )
    }

    // 5. Category Detail (Drilldown)
    composable<AppRoutes.CategoryDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CategoryDetailRoute>()
        val categoryDetailViewModel: CategoryDetailViewModel = viewModel(
            factory = CategoryDetailViewModel.Factory(
                categoryId = route.categoryId,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository
            )
        )
        CategoryDetailScreen(
            viewModel = categoryDetailViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToEditCategory = { categoryId ->
                navController.navigate(AppRoutes.CreateCategoryRoute(categoryId = categoryId))
            },
            onNavigateToCategoryDetail = { subId ->
                navController.navigate(AppRoutes.CategoryDetailRoute(subId))
            },
            onNavigateToCreateSubcategory = { parentId ->
                navController.navigate(AppRoutes.CreateCategoryRoute(parentId = parentId))
            },
            onNavigateToEnvelopeRules = {
                navController.navigate(AppRoutes.EnvelopeRulesRoute)
            }
        )
    }
}

