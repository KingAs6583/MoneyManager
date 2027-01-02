package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.ui.components.EntityMissingState
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.feature.investments.capitalassets.AddCapitalizedAssetScreen
import com.fidluc.moneymanager.feature.investments.capitalassets.AssetHistoryScreen
import com.fidluc.moneymanager.feature.investments.capitalassets.LiquidateAssetScreen
import com.fidluc.moneymanager.ui.navigation.AppRoutes

/**
 * Navigation graph extension for Physical Capital Assets (Add/Edit, History, Liquidate).
 */
internal fun NavGraphBuilder.capitalAssetsNavGraph(
    navController: NavController,
    app: MoneyManagerApplication
) {
    // Capitalize / Edit Physical Asset
    composable<AppRoutes.AddCapitalizedAssetRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.AddCapitalizedAssetRoute>()
        val investmentsViewModel: InvestmentsViewModel = viewModel(
            factory = InvestmentsViewModel.Factory(
                investmentRepository = app.investmentRepository,
                assetRepository = app.assetRepository,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                debtLoanRepository = app.debtLoanRepository,
                achievementEngine = app.achievementEngine
            )
        )
        val auxState by investmentsViewModel.auxiliaryUiState.collectAsStateWithLifecycle()
        val isSubmittingAsset by investmentsViewModel.isSubmittingAsset.collectAsStateWithLifecycle()
        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(investmentsViewModel) {
            investmentsViewModel.userMessage.collect { msg ->
                snackbarHostState.showSnackbar(msg)
            }
        }
        val isEditAssetRoute = route.assetId != null && route.assetId > 0L
        var existingAsset by remember(route.assetId) { mutableStateOf<AssetHoldingEntity?>(null) }
        var isLoadingExistingAsset by remember(route.assetId) { mutableStateOf(isEditAssetRoute) }
        var canEditCost by remember(route.assetId) { mutableStateOf(false) }
        var canEditFrictionalCost by remember(route.assetId) { mutableStateOf(false) }
        var hasCapitalizationJournal by remember(route.assetId) { mutableStateOf(true) }
        var canEditPurchaseDate by remember(route.assetId) { mutableStateOf(false) }
        var linkedLoanId by remember(route.assetId) { mutableStateOf<Long?>(null) }
        LaunchedEffect(route.assetId) {
            if (isEditAssetRoute) {
                val resolved = investmentsViewModel.getAssetById(route.assetId)
                    ?: investmentsViewModel.getAssetByAccountId(route.assetId)
                existingAsset = resolved
                canEditCost =
                    resolved != null && investmentsViewModel.canEditPurchaseCost(resolved.id)
                canEditFrictionalCost =
                    resolved != null && investmentsViewModel.canEditFrictionalCost(resolved.id)
                hasCapitalizationJournal =
                    resolved != null && investmentsViewModel.hasCapitalizationJournal(resolved.id)
                canEditPurchaseDate =
                    resolved != null && investmentsViewModel.canEditPurchaseDate(resolved.id)
                linkedLoanId = resolved?.let { investmentsViewModel.getLinkedLoanIdForAsset(it.id) }
            }
            isLoadingExistingAsset = false
        }

        if (isEditAssetRoute && isLoadingExistingAsset) {
            EntityMissingState(
                title = "Edit Physical Asset",
                subtitle = "Loading",
                message = "Loading asset details...",
                isLoading = true,
                onNavigateBack = { navController.popBackStack() }
            )
            return@composable
        }
        if (isEditAssetRoute && existingAsset == null) {
            EntityMissingState(
                title = "Edit Physical Asset",
                message = "This physical asset is no longer available.",
                actionLabel = "Go Back",
                onAction = { navController.popBackStack() },
                onNavigateBack = { navController.popBackStack() }
            )
            return@composable
        }

        AddCapitalizedAssetScreen(
            initialName = route.initialName,
            initialCost = route.initialCost,
            initialNotes = route.initialNotes,
            initialIncludeInNetWorth = route.initialIncludeInNetWorth,
            initialPaymentOption = route.initialPaymentOption,
            initialLoanCounterpartyName = route.initialLoanCounterpartyName,
            initialFinancedAmount = route.initialFinancedAmount,
            initialInterestRate = route.initialInterestRate,
            initialInterestType = route.initialInterestType,
            initialTenureMonths = route.initialTenureMonths,
            initialPaymentDueDay = route.initialPaymentDueDay,
            initialEmiAmount = route.initialEmiAmount,
            assetId = route.assetId,
            existingAsset = existingAsset,
            canEditCost = canEditCost,
            canEditFrictionalCost = canEditFrictionalCost,
            hasCapitalizationJournal = hasCapitalizationJournal,
            canEditPurchaseDate = canEditPurchaseDate,
            linkedLoanId = linkedLoanId,
            isSubmitting = isSubmittingAsset,
            onNavigateToEditLoan = { loanId ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(debtLoanId = loanId)) {
                    launchSingleTop = true
                }
            },
            snackbarHostState = snackbarHostState,
            bankAccounts = auxState.bankAccounts,
            loanAccounts = auxState.loanAccounts,
            envelopes = auxState.envelopes,
            onUpdate = { name, category, purchaseCost, salvage, months, method, qty, unit, purity, incInNetWorth, reserveEnvId, notes, purchaseDate, expectedReturnRate, opportunityCostRate, frictionalCost ->
                val targetId = existingAsset?.id ?: route.assetId
                if (targetId != null) {
                    investmentsViewModel.updateCapitalizedAsset(
                        assetId = targetId,
                        name = name,
                        category = category,
                        purchaseCost = purchaseCost,
                        salvageValue = salvage,
                        usefulLifeMonths = months,
                        depreciationMethod = method,
                        quantity = qty,
                        unit = unit,
                        purity = purity,
                        includeInNetWorth = incInNetWorth,
                        reserveEnvelopeId = reserveEnvId,
                        notes = notes,
                        purchaseDate = purchaseDate,
                        expectedReturnRate = expectedReturnRate,
                        opportunityCostRate = opportunityCostRate,
                        frictionalCost = frictionalCost,
                        onSuccess = { navController.popBackStack() }
                    )
                }
            },
            onConfirm = { name, category, baseCost, frictional, months, salvage, quantity, unit, purity, includeInNetWorth, reserveEnvelopeId, isOpeningBalance, downPayment, downPaymentAccId, financed, loanAccId, loanName, loanInterestRate, loanInterestType, loanTenureMonths, loanPaymentDueDay, loanEmiAmount, depreciationMethod, expectedReturnRate, opportunityCostRate, notes, purchaseDate ->
                investmentsViewModel.registerCapitalizedAsset(
                    name = name,
                    category = category,
                    baseCost = baseCost,
                    frictionalCost = frictional,
                    usefulLifeMonths = months,
                    salvageValue = salvage,
                    quantity = quantity,
                    unit = unit,
                    purity = purity,
                    includeInNetWorth = includeInNetWorth,
                    reserveEnvelopeId = reserveEnvelopeId,
                    isOpeningBalance = isOpeningBalance,
                    downPaymentAmount = downPayment,
                    downPaymentAccountId = downPaymentAccId,
                    financedAmount = financed,
                    loanAccountId = loanAccId,
                    loanCounterpartyName = loanName,
                    loanInterestRate = loanInterestRate,
                    loanInterestType = loanInterestType,
                    loanTenureMonths = loanTenureMonths,
                    loanPaymentDueDay = loanPaymentDueDay,
                    loanEmiAmount = loanEmiAmount,
                    depreciationMethod = depreciationMethod,
                    expectedReturnRate = expectedReturnRate,
                    opportunityCostRate = opportunityCostRate,
                    notes = notes,
                    purchaseDate = purchaseDate,
                    onSuccess = {
                        if (route.returnPastCreateDebtLoan) {
                            val poppedLoan =
                                navController.popBackStack<AppRoutes.CreateDebtLoanRoute>(inclusive = true)
                            if (!poppedLoan) {
                                navController.popBackStack()
                            }
                            return@registerCapitalizedAsset
                        }
                        val poppedCreate =
                            navController.popBackStack<AppRoutes.CreateAccountRoute>(inclusive = true)
                        if (poppedCreate) {
                            val isAtAccountHub =
                                navController.currentBackStackEntry?.destination?.hasRoute<AppRoutes.AccountCategoryHubRoute>() == true
                            if (!isAtAccountHub) {
                                navController.navigate(AppRoutes.AccountCategoryHubRoute) {
                                    launchSingleTop = true
                                }
                            }
                        } else {
                            navController.popBackStack()
                        }
                    }
                )
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // Asset History (Depreciation Schedule & Maintenance)
    composable<AppRoutes.AssetHistoryRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.AssetHistoryRoute>()
        val investmentsViewModel: InvestmentsViewModel = viewModel(
            factory = InvestmentsViewModel.Factory(
                investmentRepository = app.investmentRepository,
                assetRepository = app.assetRepository,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                debtLoanRepository = app.debtLoanRepository,
                achievementEngine = app.achievementEngine
            )
        )
        AssetHistoryScreen(
            assetId = route.assetId,
            viewModel = investmentsViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId)) {
                    launchSingleTop = true
                }
            },
            onNavigateToEditAsset = { assetId ->
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute(assetId = assetId)) {
                    launchSingleTop = true
                }
            },
            onNavigateToRepair = { assetId ->
                navController.navigate(
                    AppRoutes.AddTransactionRoute(
                        transactionType = "EXPENSE",
                        prefilledAssetId = assetId
                    )
                ) { launchSingleTop = true }
            },
            onNavigateToLiquidate = { assetId ->
                navController.navigate(AppRoutes.LiquidateAssetRoute(assetId = assetId)) {
                    launchSingleTop = true
                }
            },
            onNavigateToLinkedLoan = { loanId ->
                navController.navigate(AppRoutes.LoanDetailRoute(debtLoanId = loanId)) {
                    launchSingleTop = true
                }
            }
        )
    }

    // Liquidate / Dispose Asset
    composable<AppRoutes.LiquidateAssetRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.LiquidateAssetRoute>()
        val investmentsViewModel: InvestmentsViewModel = viewModel(
            factory = InvestmentsViewModel.Factory(
                investmentRepository = app.investmentRepository,
                assetRepository = app.assetRepository,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                debtLoanRepository = app.debtLoanRepository,
                achievementEngine = app.achievementEngine
            )
        )
        LiquidateAssetScreen(
            assetId = route.assetId,
            viewModel = investmentsViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }
}
