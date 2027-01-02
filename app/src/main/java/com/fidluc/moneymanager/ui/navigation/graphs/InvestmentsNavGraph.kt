package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.investments.InvestmentsScreen
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.ui.navigation.AppRoutes
import kotlinx.coroutines.launch

/**
 * Navigation graph extension for the Wealth/Investments Hub and delegated sub-graphs
 * (Debts/Loans, Physical Capital Assets, and Securities/Swing Trading).
 */
fun NavGraphBuilder.investmentsNavGraph(
    navController: NavController,
    app: MoneyManagerApplication,
    innerPadding: PaddingValues
) {
    // 1. Investments Hub (Top-Level)
    composable<AppRoutes.InvestmentsRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.InvestmentsRoute>()
        val coroutineScope = rememberCoroutineScope()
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
        LaunchedEffect(route.initialBrokerId) {
            if (route.initialBrokerId != null) {
                investmentsViewModel.selectBrokerFilter(route.initialBrokerId)
            }
        }
        InvestmentsScreen(
            viewModel = investmentsViewModel,
            initialTab = route.initialTab,
            onNavigateToAddMaintenance = { assetId ->
                navController.navigate(
                    AppRoutes.AddTransactionRoute(
                        transactionType = "EXPENSE",
                        prefilledAssetId = assetId
                    )
                ) { launchSingleTop = true }
            },
            onNavigateToAssetHistory = { assetId ->
                navController.navigate(AppRoutes.AssetHistoryRoute(assetId = assetId)) {
                    launchSingleTop = true
                }
            },
            onNavigateToLiquidateAsset = { assetId ->
                navController.navigate(AppRoutes.LiquidateAssetRoute(assetId = assetId)) {
                    launchSingleTop = true
                }
            },
            onNavigateToAccountDetail = { accountId ->
                coroutineScope.launch {
                    val account = app.accountRepository.getAccountById(accountId)
                    if (account?.subType == AccountSubType.LOAN) {
                        val debt = app.debtLoanRepository.getDebtLoanByAccountId(accountId)
                        when {
                            debt != null && debt.debtType == DebtType.FORMAL_LOAN -> {
                                navController.navigate(AppRoutes.LoanDetailRoute(debtLoanId = debt.id))
                            }

                            debt != null -> {
                                navController.navigate(
                                    AppRoutes.DebtDetailRoute(
                                        debtLoanId = debt.id,
                                        accountId = accountId
                                    )
                                )
                            }

                            else -> {
                                navController.navigate(AppRoutes.AccountDetailRoute(accountId))
                            }
                        }
                    } else {
                        navController.navigate(AppRoutes.AccountDetailRoute(accountId))
                    }
                }
            },
            onNavigateToAddAsset = {
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute()) {
                    launchSingleTop = true
                }
            },
            onNavigateToEditAsset = { assetId ->
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute(assetId = assetId)) {
                    launchSingleTop = true
                }
            },
            onNavigateToAddSecurity = {
                navController.navigate(AppRoutes.AddSecurityPositionRoute())
            },
            onNavigateToRecordTrade = { initialAssetType, symbol, companyName, price ->
                if (initialAssetType.equals("FIXED_DEPOSIT", ignoreCase = true) ||
                    initialAssetType.equals("BOND", ignoreCase = true) ||
                    initialAssetType.equals("SGB", ignoreCase = true)
                ) {
                    navController.navigate(
                        AppRoutes.AddSecurityPositionRoute(
                            initialAssetType = initialAssetType,
                            initialSymbol = symbol,
                            initialCompanyName = companyName,
                            initialPrice = price
                        )
                    )
                } else {
                    navController.navigate(
                        AppRoutes.RecordTradeRoute(
                            initialAssetType = initialAssetType,
                            initialSymbol = symbol,
                            initialCompanyName = companyName,
                            initialPrice = price
                        )
                    )
                }
            },
            onNavigateToEditTrade = { tradeId ->
                navController.navigate(AppRoutes.RecordTradeRoute(editTradeId = tradeId))
            },
            onNavigateToDebtDetail = { debtId ->
                navController.navigate(AppRoutes.DebtDetailRoute(debtLoanId = debtId))
            },
            onNavigateToCreateDebtLoan = { initialType ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(initialType = initialType))
            },
            onNavigateToStockDetail = { symbol, assetType ->
                navController.navigate(
                    AppRoutes.StockDetailRoute(symbol = symbol, assetType = assetType)
                )
            },
            onNavigateToTradingPnL = {
                navController.navigate(AppRoutes.TradingPnLRoute)
            },
            onNavigateToImportPortfolio = {
                navController.navigate(AppRoutes.ImportPortfolioRoute)
            },
            onNavigateToCloseSwingTrade = { tradeId ->
                navController.navigate(AppRoutes.CloseSwingTradeRoute(tradeId = tradeId))
            },
            onNavigateToContractNote = { tradeId ->
                navController.navigate(AppRoutes.TradeContractNoteRoute(tradeId = tradeId))
            },
            onNavigateToLiquidateFixedIncome = { holdingId ->
                navController.navigate(AppRoutes.LiquidateFixedIncomeRoute(holdingId = holdingId))
            },
            contentPadding = innerPadding
        )
    }

    debtLoanRoutes(navController = navController, app = app)
    capitalAssetsNavGraph(navController = navController, app = app)
    securitiesTradingNavGraph(navController = navController, app = app)
}
