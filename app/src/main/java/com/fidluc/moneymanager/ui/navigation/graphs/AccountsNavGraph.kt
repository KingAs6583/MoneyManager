package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.accounts.AccountCategoryHubScreen
import com.fidluc.moneymanager.feature.accounts.AccountCategoryHubViewModel
import com.fidluc.moneymanager.feature.accounts.AccountDetailScreen
import com.fidluc.moneymanager.feature.accounts.AccountDetailViewModel
import com.fidluc.moneymanager.feature.accounts.CategoryDetailScreen
import com.fidluc.moneymanager.feature.accounts.CategoryDetailViewModel
import com.fidluc.moneymanager.feature.accounts.CreateAccountScreen
import com.fidluc.moneymanager.feature.accounts.CreateCategoryScreen
import com.fidluc.moneymanager.ui.navigation.AppRoutes
import com.fidluc.moneymanager.ui.navigation.navigateToTopLevel
import kotlinx.coroutines.launch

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
        val coroutineScope = rememberCoroutineScope()
        var isLookupNavigating by remember { mutableStateOf(false) }
        val hubViewModel: AccountCategoryHubViewModel = viewModel(
            factory = AccountCategoryHubViewModel.Factory(
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository
            )
        )
        AccountCategoryHubScreen(
            viewModel = hubViewModel,
            onNavigateToImportStatement = { accountId ->
                navController.navigate(AppRoutes.StatementImportRoute(targetAccountId = accountId))
            },
            onNavigateBack = { navController.popBackStack() },
            onNavigateToFilteredLedger = { accountId ->
                navController.navigate(AppRoutes.AccountDetailRoute(accountId))
            },
            onNavigateToAccountDetail = { accountId ->
                if (!isLookupNavigating) {
                    isLookupNavigating = true
                    coroutineScope.launch {
                        try {
                            val account =
                                app.accountRepository.getAccountById(accountId) ?: return@launch
                            when (account.subType) {
                                AccountSubType.PHYSICAL_ASSET -> {
                                    val asset = app.assetRepository.getAssetByAccountId(accountId)
                                    if (asset != null) {
                                        navController.navigate(AppRoutes.AssetHistoryRoute(assetId = asset.id)) {
                                            launchSingleTop = true
                                        }
                                    } else {
                                        navController.navigate(
                                            AppRoutes.AddCapitalizedAssetRoute(
                                                initialName = account.name,
                                                initialNotes = account.notes,
                                                initialIncludeInNetWorth = account.includeInNetWorth
                                            )
                                        ) { launchSingleTop = true }
                                    }
                                }

                                AccountSubType.BROKERAGE -> {
                                    navController.navigate(AppRoutes.BrokerDetailRoute(brokerId = accountId)) {
                                        launchSingleTop = true
                                    }
                                }

                                AccountSubType.RECEIVABLE,
                                AccountSubType.PAYABLE -> {
                                    val debt =
                                        app.debtLoanRepository.getDebtLoanByAccountId(accountId)
                                    navController.navigate(
                                        AppRoutes.DebtDetailRoute(
                                            debtLoanId = debt?.id,
                                            accountId = accountId
                                        )
                                    ) { launchSingleTop = true }
                                }

                                AccountSubType.LOAN -> {
                                    val debt =
                                        app.debtLoanRepository.getDebtLoanByAccountId(accountId)
                                    when {
                                        debt != null && debt.debtType == DebtType.FORMAL_LOAN -> {
                                            navController.navigate(
                                                AppRoutes.LoanDetailRoute(
                                                    debtLoanId = debt.id
                                                )
                                            ) {
                                                launchSingleTop = true
                                            }
                                        }

                                        debt != null -> {
                                            navController.navigate(
                                                AppRoutes.DebtDetailRoute(
                                                    debtLoanId = debt.id,
                                                    accountId = accountId
                                                )
                                            ) { launchSingleTop = true }
                                        }

                                        else -> {
                                            navController.navigate(
                                                AppRoutes.AccountDetailRoute(
                                                    accountId
                                                )
                                            ) {
                                                launchSingleTop = true
                                            }
                                        }
                                    }
                                }

                                else -> {
                                    navController.navigate(AppRoutes.AccountDetailRoute(accountId)) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        } finally {
                            isLookupNavigating = false
                        }
                    }
                }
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
                if (!isLookupNavigating) {
                    isLookupNavigating = true
                    coroutineScope.launch {
                        try {
                            val account =
                                app.accountRepository.getAccountById(accountId) ?: return@launch
                            when (account.subType) {
                                AccountSubType.PHYSICAL_ASSET -> {
                                    val asset = app.assetRepository.getAssetByAccountId(accountId)
                                    if (asset != null) {
                                        navController.navigate(
                                            AppRoutes.AddCapitalizedAssetRoute(
                                                assetId = asset.id
                                            )
                                        ) {
                                            launchSingleTop = true
                                        }
                                    } else {
                                        navController.navigate(
                                            AppRoutes.AddCapitalizedAssetRoute(
                                                initialName = account.name,
                                                initialNotes = account.notes,
                                                initialIncludeInNetWorth = account.includeInNetWorth
                                            )
                                        ) { launchSingleTop = true }
                                    }
                                }

                                AccountSubType.RECEIVABLE,
                                AccountSubType.PAYABLE,
                                AccountSubType.LOAN -> {
                                    val debt =
                                        app.debtLoanRepository.getDebtLoanByAccountId(accountId)
                                    if (debt != null) {
                                        navController.navigate(
                                            AppRoutes.CreateDebtLoanRoute(
                                                debtLoanId = debt.id
                                            )
                                        ) {
                                            launchSingleTop = true
                                        }
                                    } else {
                                        val isReceivable =
                                            account.subType == AccountSubType.RECEIVABLE
                                        val cleanName = account.name
                                            .removePrefix("Lent: ")
                                            .removePrefix("Owe: ")
                                            .removePrefix("Receivable: ")
                                            .removePrefix("Payable: ")
                                        navController.navigate(
                                            AppRoutes.CreateDebtLoanRoute(
                                                initialType = if (isReceivable) "LENT_TO_OTHER" else "BORROWED_FROM_OTHER",
                                                prefilledCounterpartyName = cleanName
                                            )
                                        ) { launchSingleTop = true }
                                    }
                                }

                                AccountSubType.BROKERAGE -> {
                                    navController.navigate(AppRoutes.CreateAccountRoute(accountId = accountId)) {
                                        launchSingleTop = true
                                    }
                                }

                                else -> {
                                    navController.navigate(AppRoutes.CreateAccountRoute(accountId = accountId)) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        } finally {
                            isLookupNavigating = false
                        }
                    }
                }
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
                navController.navigate(AppRoutes.EnvelopeRulesRoute())
            },
            onNavigateToDebtLoans = {
                navController.navigateToTopLevel(AppRoutes.InvestmentsRoute(initialTab = 2))
            },
            onNavigateToTransfer = {
                navController.navigate(AppRoutes.AddTransactionRoute(transactionType = "TRANSFER"))
            },
            onNavigateToPayBill = { accountId, amount ->
                navController.navigate(
                    AppRoutes.AddTransactionRoute(
                        transactionType = "TRANSFER",
                        prefilledToAccountId = accountId,
                        prefilledAmount = amount
                    )
                )
            },
            onNavigateToArchivedItems = {
                navController.navigate(AppRoutes.ArchivedItemsRoute)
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
                envelopeRepository = app.envelopeRepository,
                assetRepository = app.assetRepository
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
                envelopeRepository = app.envelopeRepository,
                assetRepository = app.assetRepository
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
        val coroutineScope = rememberCoroutineScope()
        var isLookupNavigating by remember { mutableStateOf(false) }
        val route = backStackEntry.toRoute<AppRoutes.AccountDetailRoute>()
        val accountDetailViewModel: AccountDetailViewModel = viewModel(
            factory = AccountDetailViewModel.Factory(
                accountId = route.accountId,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository
            )
        )
        AccountDetailScreen(
            viewModel = accountDetailViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToEditAccount = { accountId ->
                if (!isLookupNavigating) {
                    isLookupNavigating = true
                    coroutineScope.launch {
                        try {
                            val account =
                                app.accountRepository.getAccountById(accountId) ?: return@launch
                            when (account.subType) {
                                AccountSubType.PHYSICAL_ASSET -> {
                                    val asset = app.assetRepository.getAssetByAccountId(accountId)
                                    if (asset != null) {
                                        navController.navigate(
                                            AppRoutes.AddCapitalizedAssetRoute(
                                                assetId = asset.id
                                            )
                                        ) {
                                            launchSingleTop = true
                                        }
                                    } else {
                                        navController.navigate(
                                            AppRoutes.AddCapitalizedAssetRoute(
                                                initialName = account.name,
                                                initialNotes = account.notes,
                                                initialIncludeInNetWorth = account.includeInNetWorth
                                            )
                                        ) { launchSingleTop = true }
                                    }
                                }

                                AccountSubType.RECEIVABLE,
                                AccountSubType.PAYABLE,
                                AccountSubType.LOAN -> {
                                    val debt =
                                        app.debtLoanRepository.getDebtLoanByAccountId(accountId)
                                    if (debt != null) {
                                        navController.navigate(
                                            AppRoutes.CreateDebtLoanRoute(
                                                debtLoanId = debt.id
                                            )
                                        ) {
                                            launchSingleTop = true
                                        }
                                    } else {
                                        val isReceivable =
                                            account.subType == AccountSubType.RECEIVABLE
                                        val cleanName = account.name
                                            .removePrefix("Lent: ")
                                            .removePrefix("Owe: ")
                                            .removePrefix("Receivable: ")
                                            .removePrefix("Payable: ")
                                        navController.navigate(
                                            AppRoutes.CreateDebtLoanRoute(
                                                initialType = if (isReceivable) "LENT_TO_OTHER" else "BORROWED_FROM_OTHER",
                                                prefilledCounterpartyName = cleanName
                                            )
                                        ) { launchSingleTop = true }
                                    }
                                }

                                AccountSubType.BROKERAGE -> {
                                    navController.navigate(AppRoutes.CreateAccountRoute(accountId = accountId)) {
                                        launchSingleTop = true
                                    }
                                }

                                else -> {
                                    navController.navigate(AppRoutes.CreateAccountRoute(accountId = accountId)) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        } finally {
                            isLookupNavigating = false
                        }
                    }
                }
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
            onNavigateToImportStatement = { targetAccId ->
                navController.navigate(AppRoutes.StatementImportRoute(targetAccountId = targetAccId))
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
                envelopeRepository = app.envelopeRepository,
                initialPeriod = com.fidluc.moneymanager.feature.accounts.CategoryPeriodScope.fromNameOrDefault(
                    route.initialPeriod
                ),
                initialMonthOffset = route.initialMonthOffset,
                fiscalYearStartMonthFlow = app.appSettingsDataStore.fiscalYearStartMonthEnumFlow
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
            onNavigateToCategoryDetail = { subId, period, monthOffset ->
                navController.navigate(
                    AppRoutes.CategoryDetailRoute(
                        categoryId = subId,
                        initialPeriod = period,
                        initialMonthOffset = monthOffset
                    )
                )
            },
            onNavigateToCreateSubcategory = { parentId ->
                navController.navigate(AppRoutes.CreateCategoryRoute(parentId = parentId))
            },
            onNavigateToEnvelopeRules = {
                navController.navigate(AppRoutes.EnvelopeRulesRoute(filterCategoryId = route.categoryId))
            }
        )
    }
}

