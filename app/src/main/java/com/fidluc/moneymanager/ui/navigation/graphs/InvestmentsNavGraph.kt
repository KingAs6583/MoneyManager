package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.investments.InvestmentsScreen
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.feature.investments.brokers.BrokerDetailScreen
import com.fidluc.moneymanager.feature.investments.brokers.BrokerDetailViewModel
import com.fidluc.moneymanager.feature.investments.capitalassets.AddCapitalizedAssetScreen
import com.fidluc.moneymanager.feature.investments.capitalassets.AssetHistoryScreen
import com.fidluc.moneymanager.feature.investments.capitalassets.LiquidateAssetScreen
import com.fidluc.moneymanager.feature.investments.portfolio.AddSecurityPositionScreen
import com.fidluc.moneymanager.feature.investments.portfolio.FixedIncomeDetailScreen
import com.fidluc.moneymanager.feature.investments.portfolio.ImportPortfolioScreen
import com.fidluc.moneymanager.feature.investments.portfolio.LiquidateFixedIncomeScreen
import com.fidluc.moneymanager.feature.investments.portfolio.RecordCorporateActionScreen
import com.fidluc.moneymanager.feature.investments.portfolio.StockDetailScreen
import com.fidluc.moneymanager.feature.investments.portfolio.StockDetailViewModel
import com.fidluc.moneymanager.feature.investments.trading.CloseSwingTradeScreen
import com.fidluc.moneymanager.feature.investments.trading.RecordTradeScreen
import com.fidluc.moneymanager.feature.investments.trading.TradeContractNoteScreen
import com.fidluc.moneymanager.feature.investments.trading.TradingHistoryScreen
import com.fidluc.moneymanager.ui.navigation.AppRoutes
import kotlinx.coroutines.launch

/**
 * Navigation graph extension for Investments, Securities, Capital Assets, and Debts/Loans.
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
        var canEditPurchaseDate by remember(route.assetId) { mutableStateOf(false) }
        var linkedLoanId by remember(route.assetId) { mutableStateOf<Long?>(null) }
        LaunchedEffect(route.assetId) {
            if (isEditAssetRoute) {
                val resolved = investmentsViewModel.getAssetById(route.assetId)
                    ?: investmentsViewModel.getAssetByAccountId(route.assetId)
                existingAsset = resolved
                canEditCost =
                    resolved != null && investmentsViewModel.canEditPurchaseCost(resolved.id)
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
            onUpdate = { name, category, purchaseCost, salvage, months, method, qty, unit, purity, incInNetWorth, reserveEnvId, notes, purchaseDate, expectedReturnRate, opportunityCostRate ->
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

    // 5. Add Security Position
    composable<AppRoutes.AddSecurityPositionRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.AddSecurityPositionRoute>()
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
        val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        var editingPosition by remember(route.editPositionId) {
            mutableStateOf<InvestmentPositionEntity?>(null)
        }
        var isLoadingEdit by remember(route.editPositionId) {
            mutableStateOf(route.editPositionId != null)
        }
        LaunchedEffect(route.editPositionId) {
            if (route.editPositionId != null) {
                editingPosition = app.investmentRepository.getPositionById(route.editPositionId)
                isLoadingEdit = false
            }
        }
        LaunchedEffect(investmentsViewModel) {
            investmentsViewModel.userMessage.collect { msg ->
                snackbarHostState.showSnackbar(msg)
            }
        }
        if (isLoadingEdit) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        } else if (route.editPositionId != null && editingPosition == null) {
            EntityMissingState(
                title = "Edit Position",
                message = "This fixed-income position is no longer available.",
                actionLabel = "Go Back",
                onAction = { navController.popBackStack() },
                onNavigateBack = { navController.popBackStack() }
            )
        } else {
        AddSecurityPositionScreen(
            brokerageAccounts = auxState.brokerageAccounts,
            brokerBalances = auxState.brokerBalances,
            bankAccounts = auxState.bankAccounts,
            onCreateBrokerageAccount = { name ->
                investmentsViewModel.createDefaultBrokerageAccount(name)
            },
            viewModel = investmentsViewModel,
            snackbarHostState = snackbarHostState,
            initialAssetType = route.initialAssetType,
            initialSymbol = route.initialSymbol,
            initialCompanyName = route.initialCompanyName,
            initialPrice = route.initialPrice,
            editingPosition = editingPosition,
            onUpdateFixedIncome = { positionId, symbol, name, assetType, interestRate, startDate, maturityDate, compoundingFreq, isCumulative, faceValue, payoutBankAccId ->
                coroutineScope.launch {
                    try {
                        app.investmentRepository.updateFixedIncomePositionDetails(
                            positionId = positionId,
                            newSymbol = symbol,
                            newName = name,
                            newAssetType = assetType,
                            interestRate = interestRate,
                            startDate = startDate,
                            maturityDate = maturityDate,
                            compoundingFrequency = compoundingFreq,
                            isCumulative = isCumulative,
                            faceValue = faceValue,
                            payoutBankAccountId = payoutBankAccId
                        )
                        navController.popBackStack()
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar(
                            e.message ?: "Failed to update fixed income position."
                        )
                    }
                }
            },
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
                    payoutBankAccountId = payoutBankAccId,
                    onSuccess = { navController.popBackStack() }
                )
            },
            onNavigateBack = { navController.popBackStack() }
        )
        }
    }

    // 5a-2. Import Portfolio Holdings (CSV)
    composable<AppRoutes.ImportPortfolioRoute> {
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
        val equityHoldings by investmentsViewModel.equityHoldingsState.collectAsStateWithLifecycle()
        val mutualFunds by investmentsViewModel.mutualFundsState.collectAsStateWithLifecycle()
        val existingSymbolsByBroker = remember(equityHoldings, mutualFunds) {
            val map = mutableMapOf<Long, MutableSet<String>>()
            (equityHoldings + mutualFunds).forEach { h ->
                h.brokerBadges.forEach { lot ->
                    map.getOrPut(lot.accountId) { mutableSetOf() }.add(h.symbol.uppercase())
                }
            }
            map
        }
        val isImportingHoldings by investmentsViewModel.isImportingHoldings.collectAsStateWithLifecycle()
        ImportPortfolioScreen(
            brokerageAccounts = auxState.brokerageAccounts,
            existingSymbolsByBroker = existingSymbolsByBroker,
            isImporting = isImportingHoldings,
            onCreateBrokerageAccount = { name ->
                investmentsViewModel.createDefaultBrokerageAccount(name)
            },
            onImportHoldings = { brokerId, rows, mode, intentTag, isOpeningBalance ->
                investmentsViewModel.importPortfolioHoldings(
                    brokerageAccountId = brokerId,
                    rows = rows,
                    mode = mode,
                    intentTag = intentTag,
                    isOpeningBalance = isOpeningBalance,
                    onComplete = { navController.popBackStack() }
                )
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 5b. Record Trade Execution (Full Screen)
    composable<AppRoutes.RecordTradeRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.RecordTradeRoute>()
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
        val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
        LaunchedEffect(investmentsViewModel) {
            investmentsViewModel.userMessage.collect { msg ->
                snackbarHostState.showSnackbar(msg)
            }
        }
        val equityHoldings by investmentsViewModel.equityHoldingsState.collectAsStateWithLifecycle()
        val mutualFunds by investmentsViewModel.mutualFundsState.collectAsStateWithLifecycle()
        var editingTrade by remember(route.editTradeId) {
            mutableStateOf<InvestmentTradeEntity?>(null)
        }
        var editOriginalBrokerOutflow by remember(route.editTradeId) {
            mutableStateOf<Double?>(null)
        }
        LaunchedEffect(route.editTradeId) {
            val id = route.editTradeId
            if (id != null) {
                val trade = investmentsViewModel.getTradeById(id)
                editingTrade = trade
                val journalId = trade?.journalId
                editOriginalBrokerOutflow = if (trade != null && journalId != null) {
                    val tx = app.transactionRepository.getTransactionById(journalId)
                    tx?.legs
                        ?.filter {
                            it.accountId == trade.accountId &&
                                    it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                        }
                        ?.sumOf { it.amount }
                        ?: 0.0
                } else {
                    0.0
                }
            }
        }

        RecordTradeScreen(
            brokerAccounts = auxState.brokerageAccounts,
            brokerBalances = auxState.brokerBalances,
            physicalAssets = auxState.physicalAssets,
            existingHoldings = remember(
                equityHoldings,
                mutualFunds
            ) { equityHoldings + mutualFunds },
            initialBrokerId = route.initialBrokerId,
            initialSymbol = route.initialSymbol,
            initialCompanyName = route.initialCompanyName,
            initialAssetType = route.initialAssetType,
            initialPrice = route.initialPrice,
            initialSinkingFundAssetId = route.initialSinkingFundAssetId,
            editingTrade = editingTrade,
            editOriginalBrokerOutflow = editOriginalBrokerOutflow,
            snackbarHostState = snackbarHostState,
            onVoidTrade = { tradeId ->
                investmentsViewModel.voidTrade(tradeId) {
                    navController.popBackStack()
                }
            },
            onSaveTrade = { brokerId, symbol, companyName, assetType, mode, qty, price, exitPrice, fee, stt, stamp, exch, gst, dp, notes, sinkingFundAssetId ->
                val editId = route.editTradeId
                if (editId != null) {
                    investmentsViewModel.editTradeFromMode(
                        editTradeId = editId,
                        brokerId = brokerId,
                        symbol = symbol,
                        companyName = companyName,
                        assetType = assetType,
                        mode = mode,
                        quantity = qty,
                        price = price,
                        brokerage = fee,
                        stt = stt,
                        stampDuty = stamp,
                        exchangeCharges = exch,
                        gst = gst,
                        dpCharges = dp,
                        notes = notes,
                        sinkingFundAssetId = sinkingFundAssetId,
                        onSuccess = { navController.popBackStack() }
                    )
                } else {
                    investmentsViewModel.recordTradeFromMode(
                        brokerId = brokerId,
                        symbol = symbol,
                        companyName = companyName,
                        assetType = assetType,
                        mode = mode,
                        quantity = qty,
                        price = price,
                        exitPrice = exitPrice,
                        brokerage = fee,
                        stt = stt,
                        stampDuty = stamp,
                        exchangeCharges = exch,
                        gst = gst,
                        dpCharges = dp,
                        notes = notes,
                        sinkingFundAssetId = sinkingFundAssetId,
                        onSuccess = { navController.popBackStack() }
                    )
                }
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 6. Stock / Security Detail
    composable<AppRoutes.StockDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.StockDetailRoute>()
        val isFixedIncomeRoute = route.assetType.equals("FIXED_DEPOSIT", ignoreCase = true) ||
                route.assetType.equals("BOND", ignoreCase = true) ||
                route.assetType.equals("SGB", ignoreCase = true)
        val allPositions by app.investmentRepository.observeAllPositions()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        var pinnedPositionId by rememberSaveable(route.symbol, route.assetType) {
            mutableStateOf<Long?>(null)
        }
        val matchingPositions =
            remember(allPositions, route.symbol, route.assetType, pinnedPositionId) {
                val pinnedId = pinnedPositionId
                if (pinnedId != null) {
                    allPositions.filter { it.id == pinnedId }
                } else {
                    allPositions.filter { pos ->
                        pos.symbol.equals(route.symbol, ignoreCase = true) &&
                                pos.assetType.equals(route.assetType, ignoreCase = true)
                    }
                }
            }
        val matchedPos = matchingPositions.singleOrNull()
        LaunchedEffect(matchedPos?.id) {
            if (pinnedPositionId == null && matchedPos != null) {
                pinnedPositionId = matchedPos.id
            }
        }
        val effectiveAssetType = matchedPos?.assetType ?: route.assetType
        val isEffectiveFixedIncome =
            effectiveAssetType.equals("FIXED_DEPOSIT", ignoreCase = true) ||
                    effectiveAssetType.equals("BOND", ignoreCase = true) ||
                    effectiveAssetType.equals("SGB", ignoreCase = true)
        if (isFixedIncomeRoute && (isEffectiveFixedIncome || matchedPos == null)) {
            val allAccounts by app.accountRepository.observeAllActiveAccounts()
                .collectAsStateWithLifecycle(initialValue = emptyList())
            if (matchedPos != null) {
                val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
                val payoutBankName = matchedPos.payoutBankAccountId?.let { bankId ->
                    allAccounts.firstOrNull { it.id == bankId }?.name
                }
                FixedIncomeDetailScreen(
                    position = matchedPos,
                    payoutBankName = payoutBankName,
                    onNavigateBack = { navController.popBackStack() },
                    onEditClick = {
                        navController.navigate(
                            AppRoutes.AddSecurityPositionRoute(
                                initialAssetType = matchedPos.assetType,
                                editPositionId = matchedPos.id
                            )
                        )
                    },
                    onLiquidateClick = { posId ->
                        navController.navigate(AppRoutes.LiquidateFixedIncomeRoute(holdingId = posId))
                    },
                    snackbarHostState = snackbarHostState
                )
            } else {
                EntityMissingState(
                    title = "Position Details",
                    message = "This fixed-income position is no longer available.",
                    actionLabel = "Go Back",
                    onAction = { navController.popBackStack() },
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            return@composable
        }
        val effectiveSymbol = matchedPos?.symbol ?: route.symbol
        val stockDetailViewModel: StockDetailViewModel = viewModel(
            key = "stock_detail_${effectiveSymbol}_${effectiveAssetType}",
            factory = StockDetailViewModel.Factory(
                symbol = effectiveSymbol,
                investmentRepository = app.investmentRepository,
                accountRepository = app.accountRepository,
                assetType = effectiveAssetType
            )
        )
        StockDetailScreen(
            viewModel = stockDetailViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToRecordTrade = { symbol, name, price, assetType ->
                navController.navigate(
                    AppRoutes.RecordTradeRoute(
                        initialSymbol = symbol,
                        initialCompanyName = name,
                        initialPrice = price,
                        initialAssetType = assetType ?: effectiveAssetType?.ifBlank { "EQUITY" }
                        ?: "EQUITY"
                    )
                )
            },
            onNavigateToCorporateAction = { symbol, assetType ->
                navController.navigate(
                    AppRoutes.RecordCorporateActionRoute(
                        symbol = symbol,
                        assetType = assetType
                    )
                )
            },
            onNavigateToContractNote = { tradeId ->
                navController.navigate(AppRoutes.TradeContractNoteRoute(tradeId = tradeId))
            }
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

    // 9. Trading History & Comprehensive P&L
    composable<AppRoutes.TradingPnLRoute> {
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
        TradingHistoryScreen(
            viewModel = investmentsViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToCloseSwingTrade = { tradeId ->
                navController.navigate(AppRoutes.CloseSwingTradeRoute(tradeId = tradeId))
            },
            onNavigateToContractNote = { tradeId ->
                navController.navigate(AppRoutes.TradeContractNoteRoute(tradeId = tradeId))
            }
        )
    }

    // 9b. Close Swing Trade (Full Screen)
    composable<AppRoutes.CloseSwingTradeRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CloseSwingTradeRoute>()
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
        CloseSwingTradeScreen(
            tradeId = route.tradeId,
            viewModel = investmentsViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 10. Broker & Demat Detail Drilldown
    composable<AppRoutes.BrokerDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.BrokerDetailRoute>()
        val brokerViewModel: BrokerDetailViewModel = viewModel(
            factory = BrokerDetailViewModel.Factory(
                brokerId = route.brokerId,
                accountRepository = app.accountRepository,
                investmentRepository = app.investmentRepository,
                transactionRepository = app.transactionRepository
            )
        )
        BrokerDetailScreen(
            viewModel = brokerViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToRecordTrade = { brokerId ->
                navController.navigate(AppRoutes.RecordTradeRoute(initialBrokerId = brokerId))
            },
            onNavigateToStockDetail = { symbol, assetType ->
                navController.navigate(
                    AppRoutes.StockDetailRoute(symbol = symbol, assetType = assetType)
                )
            },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId = journalId))
            },
            onNavigateToEditBroker = { brokerId ->
                navController.navigate(AppRoutes.CreateAccountRoute(accountId = brokerId))
            }
        )
    }

    // 11. Record Corporate Action (Dividend / Split / Bonus - Full Screen)
    composable<AppRoutes.RecordCorporateActionRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.RecordCorporateActionRoute>()
        val stockViewModel: StockDetailViewModel = viewModel(
            factory = StockDetailViewModel.Factory(
                symbol = route.symbol,
                investmentRepository = app.investmentRepository,
                accountRepository = app.accountRepository,
                assetType = route.assetType
            )
        )
        val uiState by stockViewModel.uiState.collectAsStateWithLifecycle()
        val currentQty = uiState.holding?.totalQuantity ?: 0.0
        val brokerQuantities = remember(uiState.holding?.brokerBadges) {
            uiState.holding?.brokerBadges
                ?.groupBy { it.accountId }
                ?.mapValues { (_, badges) -> badges.sumOf { it.quantity } }
                .orEmpty()
        }
        val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
        var submissionResetKey by remember { mutableIntStateOf(0) }
        LaunchedEffect(stockViewModel) {
            stockViewModel.corporateActionCompletedEvent.collect {
                navController.popBackStack()
            }
        }
        LaunchedEffect(stockViewModel) {
            stockViewModel.userMessage.collect { msg ->
                submissionResetKey++
                snackbarHostState.showSnackbar(msg)
            }
        }
        RecordCorporateActionScreen(
            symbol = route.symbol,
            brokerAccounts = uiState.brokerAccounts,
            bankAccounts = uiState.bankAccounts,
            currentQuantity = currentQty,
            onNavigateBack = { navController.popBackStack() },
            onRecordDividend = { brokerId, destBankId, gross, tax, notes ->
                stockViewModel.recordDividend(brokerId, destBankId, gross, tax, notes)
            },
            onRecordSplit = { brokerId, num, den, notes ->
                stockViewModel.recordStockSplit(brokerId, num, den, notes)
            },
            onRecordBonus = { brokerId, num, den, notes ->
                stockViewModel.recordBonusShares(brokerId, num, den, notes)
            },
            snackbarHostState = snackbarHostState,
            submissionResetKey = submissionResetKey,
            brokerQuantities = brokerQuantities
        )
    }

    // 12. Trade Contract Note (Full Screen)
    composable<AppRoutes.TradeContractNoteRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.TradeContractNoteRoute>()
        var loadedTrade by remember(route.tradeId) { mutableStateOf<InvestmentTradeEntity?>(null) }
        var isLoadingTrade by remember(route.tradeId) { mutableStateOf(true) }
        var brokerName by remember(route.tradeId) { mutableStateOf("Brokerage") }
        LaunchedEffect(route.tradeId) {
            val trade = app.investmentRepository.getTradeById(route.tradeId)
            loadedTrade = trade
            if (trade != null) {
                brokerName = app.accountRepository.getAccountById(trade.accountId)?.name
                    ?: "Broker #${trade.accountId}"
            }
            isLoadingTrade = false
        }
        val trade = loadedTrade
        if (trade != null) {
            TradeContractNoteScreen(
                trade = trade,
                brokerName = brokerName,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToTradingPnL = {
                    navController.navigate(AppRoutes.TradingPnLRoute)
                },
                onEditTrade = { target ->
                    navController.navigate(AppRoutes.RecordTradeRoute(editTradeId = target.id))
                }
            )
        } else if (isLoadingTrade) {
            LoadingContractNoteState(onNavigateBack = { navController.popBackStack() })
        } else {
            EntityMissingState(
                title = "Contract Note",
                message = "This trade contract note is no longer available.",
                actionLabel = "Go Back",
                onAction = { navController.popBackStack() },
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }

    // 13. Liquidate Fixed Income (FD / RD / Bond - Full Screen)
    composable<AppRoutes.LiquidateFixedIncomeRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.LiquidateFixedIncomeRoute>()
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
        val auxiliaryState by investmentsViewModel.auxiliaryUiState.collectAsStateWithLifecycle()
        val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
        LaunchedEffect(investmentsViewModel) {
            investmentsViewModel.userMessage.collect { msg ->
                snackbarHostState.showSnackbar(msg)
            }
        }
        var loadedPosition by remember(route.holdingId) {
            mutableStateOf<InvestmentPositionEntity?>(
                null
            )
        }
        var isLoadingPosition by remember(route.holdingId) { mutableStateOf(true) }
        LaunchedEffect(route.holdingId) {
            loadedPosition = app.investmentRepository.getPositionById(route.holdingId)
            isLoadingPosition = false
        }
        val pos = loadedPosition
        if (pos != null) {
            val anchoredNow = remember(route.holdingId) { System.currentTimeMillis() }
            val totalCost = pos.quantity * pos.averageBuyPrice
            val isFixedIncome =
                pos.assetType == "FIXED_DEPOSIT" || pos.assetType == "BOND"
            val accrued = remember(pos, totalCost, isFixedIncome, anchoredNow) {
                if (isFixedIncome) {
                    if (pos.assetType == "BOND" || !pos.isCumulative) {
                        val principal = if (pos.faceValue > 0.0) {
                            pos.faceValue * pos.quantity
                        } else {
                            totalCost
                        }
                        com.fidluc.moneymanager.core.utils.FixedIncomeCalculator.calculateSimpleAccruedInterest(
                            principal = principal,
                            annualRatePercent = pos.interestRate,
                            startDate = pos.startDate,
                            currentDate = anchoredNow
                        )
                    } else {
                        val compoundingPerYear =
                            com.fidluc.moneymanager.core.utils.FixedIncomeCalculator.parseCompoundingPerYear(
                                pos.compoundingFrequency
                            )
                        com.fidluc.moneymanager.core.utils.FixedIncomeCalculator.calculateAccruedInterest(
                            principal = totalCost,
                            annualRatePercent = pos.interestRate,
                            startDate = pos.startDate,
                            currentDate = anchoredNow,
                            compoundingPerYear = compoundingPerYear
                        )
                    }
                } else 0.0
            }
            val marketValue = when {
                pos.assetType == "BOND" -> {
                    val liveBondValue = pos.quantity * pos.currentPrice
                    if (liveBondValue > 0.0) liveBondValue else totalCost + accrued
                }

                isFixedIncome -> totalCost + accrued
                else -> pos.quantity * pos.currentPrice
            }
            val unrealized = when {
                pos.assetType == "BOND" -> marketValue - totalCost
                isFixedIncome -> accrued
                else -> marketValue - totalCost
            }
            val returnPct = if (totalCost > 0.0) (unrealized / totalCost) * 100.0 else 0.0
            val holding = remember(pos, marketValue, unrealized, returnPct) {
                com.fidluc.moneymanager.data.database.model.AggregatedHolding(
                    symbol = pos.symbol,
                    name = pos.name,
                    assetType = pos.assetType,
                    totalQuantity = pos.quantity,
                    weightedAveragePrice = pos.averageBuyPrice,
                    currentPrice = pos.currentPrice,
                    totalInvestedAmount = totalCost,
                    currentMarketValue = marketValue,
                    unrealizedPnl = unrealized,
                    returnPercentage = returnPct,
                    brokerBadges = emptyList(),
                    positionId = pos.id,
                    interestRate = pos.interestRate,
                    maturityDate = pos.maturityDate,
                    accruedInterest = accrued,
                    isCumulative = pos.isCumulative,
                    compoundingFrequency = pos.compoundingFrequency,
                    payoutBankAccountId = pos.payoutBankAccountId,
                    startDate = pos.startDate
                )
            }
            LiquidateFixedIncomeScreen(
                holding = holding,
                bankAccounts = auxiliaryState.bankAccounts,
                onNavigateBack = { navController.popBackStack() },
                onConfirm = { posId, bankId, amount, isEarlyBreak, penaltyAmount ->
                    investmentsViewModel.liquidateFixedIncomePosition(
                        positionId = posId,
                        destinationBankAccountId = bankId,
                        finalSettlementAmount = amount,
                        isEarlyBreak = isEarlyBreak,
                        penaltyAmount = penaltyAmount,
                        onSuccess = { navController.popBackStack() }
                    )
                },
                snackbarHostState = snackbarHostState
            )
        } else if (!isLoadingPosition) {
            EntityMissingState(
                title = "Liquidate Position",
                message = "This fixed-income position is no longer available.",
                actionLabel = "Go Back",
                onAction = { navController.popBackStack() },
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }

    // 14. Dedicated Fixed Income Detail (FD / Bond / SGB)
    composable<AppRoutes.FixedIncomeDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.FixedIncomeDetailRoute>()
        val allAccounts by app.accountRepository.observeAllActiveAccounts()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        var loadedPosition by remember(route.holdingId) {
            mutableStateOf<InvestmentPositionEntity?>(null)
        }
        var isLoading by remember(route.holdingId) { mutableStateOf(true) }
        LaunchedEffect(route.holdingId) {
            loadedPosition = app.investmentRepository.getPositionById(route.holdingId)
            isLoading = false
        }
        val pos = loadedPosition
        if (pos != null) {
            val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
            val payoutBankName = pos.payoutBankAccountId?.let { bankId ->
                allAccounts.firstOrNull { it.id == bankId }?.name
            }
            FixedIncomeDetailScreen(
                position = pos,
                payoutBankName = payoutBankName,
                onNavigateBack = { navController.popBackStack() },
                onEditClick = {
                    navController.navigate(
                        AppRoutes.AddSecurityPositionRoute(
                            initialAssetType = pos.assetType,
                            editPositionId = pos.id
                        )
                    )
                },
                onLiquidateClick = { posId ->
                    navController.navigate(AppRoutes.LiquidateFixedIncomeRoute(holdingId = posId))
                },
                snackbarHostState = snackbarHostState
            )
        } else if (!isLoading) {
            EntityMissingState(
                title = "Position Details",
                message = "This fixed-income position is no longer available.",
                actionLabel = "Go Back",
                onAction = { navController.popBackStack() },
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@androidx.compose.runtime.Composable
private fun LoadingContractNoteState(onNavigateBack: () -> Unit) {
    com.fidluc.moneymanager.core.ui.components.AppScreenContainer(
        topBar = {
            com.fidluc.moneymanager.core.ui.components.DrilldownTopBar(
                title = "Contract Note",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = false
            )
        },
        isStandalone = true
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.CircularProgressIndicator()
        }
    }
}

