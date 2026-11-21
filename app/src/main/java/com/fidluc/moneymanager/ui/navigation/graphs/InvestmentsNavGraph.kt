package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.foundation.layout.PaddingValues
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
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.feature.debts.CreateDebtLoanScreen
import com.fidluc.moneymanager.feature.debts.DebtLoanScreen
import com.fidluc.moneymanager.feature.debts.DebtLoanViewModel
import com.fidluc.moneymanager.feature.investments.AddCapitalizedAssetScreen
import com.fidluc.moneymanager.feature.investments.AddSecurityPositionScreen
import com.fidluc.moneymanager.feature.investments.AssetHistoryScreen
import com.fidluc.moneymanager.feature.investments.InvestmentsScreen
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.feature.investments.LiquidateAssetScreen
import com.fidluc.moneymanager.feature.investments.StockDetailScreen
import com.fidluc.moneymanager.feature.investments.StockDetailViewModel
import com.fidluc.moneymanager.feature.investments.TradingHistoryScreen
import com.fidluc.moneymanager.ui.navigation.AppRoutes

/**
 * Navigation graph extension for Investments, Securities, Capital Assets, and Debts/Loans.
 */
fun NavGraphBuilder.investmentsNavGraph(
    navController: NavController,
    app: MoneyManagerApplication,
    innerPadding: PaddingValues
) {
    // 1. Investments Hub (Top-Level)
    composable<AppRoutes.InvestmentsRoute> {
        val investmentsViewModel: InvestmentsViewModel = viewModel(
            factory = InvestmentsViewModel.Factory(
                investmentRepository = app.investmentRepository,
                assetRepository = app.assetRepository,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                debtLoanRepository = app.debtLoanRepository
            )
        )
        InvestmentsScreen(
            viewModel = investmentsViewModel,
            onNavigateToAchievements = { navController.navigate(AppRoutes.AchievementsRoute) },
            onNavigateToAddMaintenance = { assetId ->
                navController.navigate(
                    AppRoutes.AddTransactionRoute(
                        transactionType = "EXPENSE",
                        prefilledAssetId = assetId
                    )
                )
            },
            onNavigateToAssetHistory = { assetId ->
                navController.navigate(AppRoutes.AssetHistoryRoute(assetId = assetId))
            },
            onNavigateToLiquidateAsset = { assetId ->
                navController.navigate(AppRoutes.LiquidateAssetRoute(assetId = assetId))
            },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToAccountDetail = { accountId ->
                navController.navigate(AppRoutes.AccountDetailRoute(accountId))
            },
            onNavigateToAddAsset = {
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute())
            },
            onNavigateToEditAsset = { assetId ->
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute(assetId = assetId))
            },
            onNavigateToAddSecurity = {
                navController.navigate(AppRoutes.AddSecurityPositionRoute)
            },
            onNavigateToDebtLoan = {
                navController.navigate(AppRoutes.DebtLoanRoute())
            },
            onNavigateToCreateDebtLoan = { initialType ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(initialType = initialType))
            },
            onNavigateToStockDetail = { symbol ->
                navController.navigate(AppRoutes.StockDetailRoute(symbol))
            },
            onNavigateToTradingPnL = {
                navController.navigate(AppRoutes.TradingPnLRoute)
            },
            contentPadding = innerPadding
        )
    }

    // 2. Personal Lending & Debts Hub
    composable<AppRoutes.DebtLoanRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.DebtLoanRoute>()
        val debtViewModel: DebtLoanViewModel = viewModel(
            factory = DebtLoanViewModel.Factory(
                debtLoanRepository = app.debtLoanRepository,
                accountRepository = app.accountRepository
            )
        )
        DebtLoanScreen(
            viewModel = debtViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToCreateDebtLoan = { initialType ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(initialType = initialType))
            },
            onNavigateToEditDebtLoan = { debtId ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(debtLoanId = debtId))
            },
            autoOpenCreate = route.autoOpenCreate
        )
    }

    // 3. Create / Edit Personal Loan or Debt
    composable<AppRoutes.CreateDebtLoanRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CreateDebtLoanRoute>()
        val debtViewModel: DebtLoanViewModel = viewModel(
            factory = DebtLoanViewModel.Factory(
                debtLoanRepository = app.debtLoanRepository,
                accountRepository = app.accountRepository
            )
        )
        CreateDebtLoanScreen(
            viewModel = debtViewModel,
            initialType = route.initialType,
            prefilledCounterpartyName = route.prefilledCounterpartyName,
            debtLoanId = route.debtLoanId,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 4. Capitalize / Edit Physical Asset
    composable<AppRoutes.AddCapitalizedAssetRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.AddCapitalizedAssetRoute>()
        val investmentsViewModel: InvestmentsViewModel = viewModel(
            factory = InvestmentsViewModel.Factory(
                investmentRepository = app.investmentRepository,
                assetRepository = app.assetRepository,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                debtLoanRepository = app.debtLoanRepository
            )
        )
        val auxState by investmentsViewModel.auxiliaryUiState.collectAsStateWithLifecycle()
        var existingAsset by remember { mutableStateOf<AssetHoldingEntity?>(null) }
        LaunchedEffect(route.assetId) {
            if (route.assetId != null && route.assetId > 0L) {
                existingAsset = investmentsViewModel.getAssetById(route.assetId)
                    ?: investmentsViewModel.getAssetByAccountId(route.assetId)
            }
        }

        AddCapitalizedAssetScreen(
            initialName = route.initialName,
            initialCost = route.initialCost,
            initialNotes = route.initialNotes,
            initialIncludeInNetWorth = route.initialIncludeInNetWorth,
            assetId = route.assetId,
            existingAsset = existingAsset,
            bankAccounts = auxState.bankAccounts,
            loanAccounts = auxState.loanAccounts,
            envelopes = auxState.envelopes,
            onUpdate = { name, category, salvage, months, method, qty, unit, purity, incInNetWorth, reserveEnvId, notes ->
                if (route.assetId != null) {
                    investmentsViewModel.updateCapitalizedAsset(
                        assetId = route.assetId,
                        name = name,
                        category = category,
                        salvageValue = salvage,
                        usefulLifeMonths = months,
                        depreciationMethod = method,
                        quantity = qty,
                        unit = unit,
                        purity = purity,
                        includeInNetWorth = incInNetWorth,
                        reserveEnvelopeId = reserveEnvId,
                        notes = notes,
                        onSuccess = { navController.popBackStack() }
                    )
                }
            },
            onConfirm = { name, category, baseCost, frictional, months, salvage, quantity, unit, purity, includeInNetWorth, reserveEnvelopeId, isOpeningBalance, downPayment, downPaymentAccId, financed, loanAccId, loanName, depreciationMethod, expectedReturnRate, opportunityCostRate, notes ->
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
                    depreciationMethod = depreciationMethod,
                    expectedReturnRate = expectedReturnRate,
                    opportunityCostRate = opportunityCostRate,
                    notes = notes
                )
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
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 5. Add Security Position
    composable<AppRoutes.AddSecurityPositionRoute> {
        val investmentsViewModel: InvestmentsViewModel = viewModel(
            factory = InvestmentsViewModel.Factory(
                investmentRepository = app.investmentRepository,
                assetRepository = app.assetRepository,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                debtLoanRepository = app.debtLoanRepository
            )
        )
        val auxState by investmentsViewModel.auxiliaryUiState.collectAsStateWithLifecycle()
        AddSecurityPositionScreen(
            brokerageAccounts = auxState.brokerageAccounts,
            bankAccounts = auxState.bankAccounts,
            onCreateBrokerageAccount = { name ->
                investmentsViewModel.createDefaultBrokerageAccount(name)
            },
            viewModel = investmentsViewModel,
            onConfirm = { symbol, name, type, intent, qty, buyPrice, currPrice, brokerAccId, fee, taxes, isOpeningBalance, interestRate, maturityDate, startDate, compoundingFreq, isCumulative, faceValue, payoutBankAccId ->
                investmentsViewModel.addSecurityPosition(
                    symbol = symbol,
                    name = name,
                    assetType = type,
                    intentTag = intent,
                    quantity = qty,
                    buyPrice = buyPrice,
                    currentPrice = currPrice,
                    brokerageAccountId = brokerAccId,
                    brokerageFee = fee,
                    taxes = taxes,
                    isOpeningBalance = isOpeningBalance,
                    interestRate = interestRate,
                    maturityDate = maturityDate,
                    startDate = startDate,
                    compoundingFrequency = compoundingFreq,
                    isCumulative = isCumulative,
                    faceValue = faceValue,
                    payoutBankAccountId = payoutBankAccId
                )
                navController.popBackStack()
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 6. Stock / Security Detail
    composable<AppRoutes.StockDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.StockDetailRoute>()
        val stockDetailViewModel: StockDetailViewModel = viewModel(
            factory = StockDetailViewModel.Factory(
                symbol = route.symbol,
                investmentRepository = app.investmentRepository,
                accountRepository = app.accountRepository
            )
        )
        StockDetailScreen(
            viewModel = stockDetailViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 7. Asset History (Depreciation Schedule & Maintenance)
    composable<AppRoutes.AssetHistoryRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.AssetHistoryRoute>()
        val investmentsViewModel: InvestmentsViewModel = viewModel(
            factory = InvestmentsViewModel.Factory(
                investmentRepository = app.investmentRepository,
                assetRepository = app.assetRepository,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                debtLoanRepository = app.debtLoanRepository
            )
        )
        AssetHistoryScreen(
            assetId = route.assetId,
            viewModel = investmentsViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToEditAsset = { assetId ->
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute(assetId = assetId))
            }
        )
    }

    // 8. Liquidate / Dispose Asset
    composable<AppRoutes.LiquidateAssetRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.LiquidateAssetRoute>()
        val investmentsViewModel: InvestmentsViewModel = viewModel(
            factory = InvestmentsViewModel.Factory(
                investmentRepository = app.investmentRepository,
                assetRepository = app.assetRepository,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                debtLoanRepository = app.debtLoanRepository
            )
        )
        LiquidateAssetScreen(
            assetId = route.assetId,
            viewModel = investmentsViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 9. Trading History & Comprehensive P&L
    composable<AppRoutes.TradingPnLRoute> {
        val investmentsViewModel: InvestmentsViewModel = viewModel(
            factory = InvestmentsViewModel.Factory(
                investmentRepository = app.investmentRepository,
                assetRepository = app.assetRepository,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository,
                envelopeRepository = app.envelopeRepository,
                debtLoanRepository = app.debtLoanRepository
            )
        )
        TradingHistoryScreen(
            viewModel = investmentsViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }
}

