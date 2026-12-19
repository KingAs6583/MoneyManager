package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.debts.CreateDebtLoanScreen
import com.fidluc.moneymanager.feature.debts.DebtLoanViewModel
import com.fidluc.moneymanager.feature.debts.LoanDetailScreen
import com.fidluc.moneymanager.feature.debts.LoanDetailViewModel
import com.fidluc.moneymanager.feature.debts.LoanTransactionScreen
import com.fidluc.moneymanager.feature.debts.PersonDebtDetailScreen
import com.fidluc.moneymanager.feature.debts.PersonDebtDetailViewModel
import com.fidluc.moneymanager.feature.debts.PersonalDebtTransactionScreen
import com.fidluc.moneymanager.feature.investments.AddCapitalizedAssetScreen
import com.fidluc.moneymanager.feature.investments.AddSecurityPositionScreen
import com.fidluc.moneymanager.feature.investments.AssetHistoryScreen
import com.fidluc.moneymanager.feature.investments.BrokerDetailScreen
import com.fidluc.moneymanager.feature.investments.BrokerDetailViewModel
import com.fidluc.moneymanager.feature.investments.CloseSwingTradeScreen
import com.fidluc.moneymanager.feature.investments.ImportPortfolioScreen
import com.fidluc.moneymanager.feature.investments.InvestmentsScreen
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.feature.investments.LiquidateAssetScreen
import com.fidluc.moneymanager.feature.investments.LiquidateFixedIncomeScreen
import com.fidluc.moneymanager.feature.investments.RecordCorporateActionScreen
import com.fidluc.moneymanager.feature.investments.RecordTradeScreen
import com.fidluc.moneymanager.feature.investments.StockDetailScreen
import com.fidluc.moneymanager.feature.investments.StockDetailViewModel
import com.fidluc.moneymanager.feature.investments.TradeContractNoteScreen
import com.fidluc.moneymanager.feature.investments.TradingHistoryScreen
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
                )
            },
            onNavigateToAssetHistory = { assetId ->
                navController.navigate(AppRoutes.AssetHistoryRoute(assetId = assetId))
            },
            onNavigateToLiquidateAsset = { assetId ->
                navController.navigate(AppRoutes.LiquidateAssetRoute(assetId = assetId))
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
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute())
            },
            onNavigateToEditAsset = { assetId ->
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute(assetId = assetId))
            },
            onNavigateToAddSecurity = {
                navController.navigate(AppRoutes.AddSecurityPositionRoute)
            },
            onNavigateToRecordTrade = { initialAssetType, symbol, companyName, price ->
                navController.navigate(
                    AppRoutes.RecordTradeRoute(
                        initialAssetType = initialAssetType,
                        initialSymbol = symbol,
                        initialCompanyName = companyName,
                        initialPrice = price
                    )
                )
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
            onNavigateToStockDetail = { symbol ->
                navController.navigate(AppRoutes.StockDetailRoute(symbol))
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
            contentPadding = innerPadding
        )
    }

    // 2a. Clean Loan Transaction Screen (Pay EMI, Prepay, Top-Up)
    composable<AppRoutes.LoanTransactionRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.LoanTransactionRoute>()
        val activeLoans by app.debtLoanRepository
            .observeDebtsByType(DebtType.FORMAL_LOAN)
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val loanSummaries by app.debtLoanRepository
            .observeDebtLoanSummaries()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val loanRemainingBalances = remember(loanSummaries) {
            loanSummaries.associate { it.id to it.currentBalance }
        }
        val rawAssetAccounts by app.accountRepository
            .observeAccountsByType(AccountType.ASSET)
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val bankAccounts = remember(rawAssetAccounts) {
            rawAssetAccounts.filter {
                it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH
            }
        }
        val accountBalances by app.accountRepository
            .observeAccountBalances()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val bankBalanceMap = remember(accountBalances) {
            accountBalances.associate { it.accountId to it.currentBalance }
        }
        LoanTransactionScreen(
            initialLoanId = route.debtLoanId,
            activeLoans = activeLoans,
            loanRemainingBalances = loanRemainingBalances,
            bankAccounts = bankAccounts,
            bankAccountBalances = bankBalanceMap,
            onSaveEmiOrPrepay = { debtId, loanAccId, principal, interest, foreclosureCharges, bankId, notes, timestamp ->
                app.debtLoanRepository.recordLoanEmiRepayment(
                    debtId = debtId,
                    loanAccountId = loanAccId,
                    principalAmount = principal,
                    interestAmount = interest,
                    interestExpenseAccountId = null,
                    bankAccountId = bankId,
                    notes = notes,
                    timestamp = timestamp,
                    foreclosureCharges = foreclosureCharges
                )
            },
            onSaveTopUp = { debtId, amount, bankId, notes, timestamp ->
                app.debtLoanRepository.recordLoanTopUp(
                    debtId = debtId,
                    amount = amount,
                    bankAccountId = bankId,
                    notes = notes,
                    timestamp = timestamp
                )
            },
            onCreateNewLoan = {
                navController.navigate(AppRoutes.CreateDebtLoanRoute(initialType = "FORMAL_LOAN"))
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 2a-2. Clean Personal IOU Transaction Screen (Lend/Receive/Borrow/Pay Back)
    composable<AppRoutes.PersonalDebtTransactionRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.PersonalDebtTransactionRoute>()
        val debtSummaries by app.debtLoanRepository
            .observeDebtLoanSummaries()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val rawAssetAccounts by app.accountRepository
            .observeAccountsByType(AccountType.ASSET)
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val bankAccounts = remember(rawAssetAccounts) {
            rawAssetAccounts.filter {
                it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH
            }
        }
        val accountBalances by app.accountRepository
            .observeAccountBalances()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val bankBalanceMap = remember(accountBalances) {
            accountBalances.associate { it.accountId to it.currentBalance }
        }
        val calculatorResult by backStackEntry.savedStateHandle
            .getStateFlow<Double?>("calculator_result", null)
            .collectAsStateWithLifecycle()
        var editingJournal by remember {
            mutableStateOf<com.fidluc.moneymanager.data.database.model.JournalWithLegs?>(
                null
            )
        }
        LaunchedEffect(route.editingJournalId) {
            val jId = route.editingJournalId
            if (jId != null && jId > 0L) {
                editingJournal = app.debtLoanRepository.getJournalWithLegsById(jId)
            }
        }
        PersonalDebtTransactionScreen(
            initialMode = route.initialMode,
            initialDebtId = route.debtLoanId,
            editingJournal = editingJournal,
            personalSummaries = debtSummaries,
            bankAccounts = bankAccounts,
            bankAccountBalances = bankBalanceMap,
            onRecordPersonalIou = { counterpartyName, action, amount, bankId, notes, timestamp, dueDate ->
                app.debtLoanRepository.recordPersonalIouWithNetting(
                    counterpartyName = counterpartyName,
                    action = action,
                    amount = amount,
                    bankAccountId = bankId,
                    notes = notes,
                    timestamp = timestamp,
                    dueDate = dueDate
                )
            },
            onUpdatePersonalIou = { journalId, counterpartyName, action, amount, bankId, notes, timestamp ->
                app.debtLoanRepository.updatePersonalIouTransaction(
                    journalId = journalId,
                    counterpartyName = counterpartyName,
                    action = action,
                    amount = amount,
                    bankAccountId = bankId,
                    notes = notes,
                    timestamp = timestamp
                )
            },
            onCreateNewContactDebt = { debtType ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(initialType = debtType))
            },
            onNavigateToCalculator = { currentAmount ->
                navController.navigate(AppRoutes.CalculatorRoute(initialExpression = currentAmount))
            },
            calculatorResult = calculatorResult,
            onClearCalculatorResult = {
                backStackEntry.savedStateHandle.remove<Double?>("calculator_result")
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 2b. Person Debt Detail Screen (Drilldown)
    composable<AppRoutes.DebtDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.DebtDetailRoute>()
        val detailViewModel: PersonDebtDetailViewModel = viewModel(
            factory = PersonDebtDetailViewModel.Factory(
                debtLoanId = route.debtLoanId,
                accountId = route.accountId,
                debtLoanRepository = app.debtLoanRepository,
                accountRepository = app.accountRepository,
                transactionRepository = app.transactionRepository
            )
        )
        PersonDebtDetailScreen(
            viewModel = detailViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToEditDebt = { debtId ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(debtLoanId = debtId))
            }
        )
    }

    // 2c. Bank Loan Detail Screen (Drilldown)
    composable<AppRoutes.LoanDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.LoanDetailRoute>()
        val detailViewModel: LoanDetailViewModel = viewModel(
            factory = LoanDetailViewModel.Factory(
                debtLoanId = route.debtLoanId,
                debtLoanRepository = app.debtLoanRepository,
                accountRepository = app.accountRepository,
                assetRepository = app.assetRepository
            )
        )
        LoanDetailScreen(
            viewModel = detailViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToEditLoan = { debtId ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(debtLoanId = debtId))
            },
            onNavigateToAssetDetail = { assetId ->
                navController.navigate(AppRoutes.AssetHistoryRoute(assetId = assetId))
            }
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
                debtLoanRepository = app.debtLoanRepository,
                achievementEngine = app.achievementEngine
            )
        )
        val auxState by investmentsViewModel.auxiliaryUiState.collectAsStateWithLifecycle()
        var existingAsset by remember { mutableStateOf<AssetHoldingEntity?>(null) }
        var canEditCost by remember { mutableStateOf(false) }
        LaunchedEffect(route.assetId) {
            if (route.assetId != null && route.assetId > 0L) {
                val resolved = investmentsViewModel.getAssetById(route.assetId)
                    ?: investmentsViewModel.getAssetByAccountId(route.assetId)
                existingAsset = resolved
                canEditCost =
                    resolved != null && investmentsViewModel.canEditPurchaseCost(resolved.id)
            }
        }

        AddCapitalizedAssetScreen(
            initialName = route.initialName,
            initialCost = route.initialCost,
            initialNotes = route.initialNotes,
            initialIncludeInNetWorth = route.initialIncludeInNetWorth,
            assetId = route.assetId,
            existingAsset = existingAsset,
            canEditCost = canEditCost,
            bankAccounts = auxState.bankAccounts,
            loanAccounts = auxState.loanAccounts,
            envelopes = auxState.envelopes,
            onUpdate = { name, category, purchaseCost, salvage, months, method, qty, unit, purity, incInNetWorth, reserveEnvId, notes ->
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
                        onSuccess = { navController.popBackStack() }
                    )
                }
            },
            onConfirm = { name, category, baseCost, frictional, months, salvage, quantity, unit, purity, includeInNetWorth, reserveEnvelopeId, isOpeningBalance, downPayment, downPaymentAccId, financed, loanAccId, loanName, depreciationMethod, expectedReturnRate, opportunityCostRate, notes, purchaseDate ->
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
                    notes = notes,
                    purchaseDate = purchaseDate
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
                debtLoanRepository = app.debtLoanRepository,
                achievementEngine = app.achievementEngine
            )
        )
        val auxState by investmentsViewModel.auxiliaryUiState.collectAsStateWithLifecycle()
        AddSecurityPositionScreen(
            brokerageAccounts = auxState.brokerageAccounts,
            brokerBalances = auxState.brokerBalances,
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
        ImportPortfolioScreen(
            brokerageAccounts = auxState.brokerageAccounts,
            existingSymbolsByBroker = existingSymbolsByBroker,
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
        val equityHoldings by investmentsViewModel.equityHoldingsState.collectAsStateWithLifecycle()
        val mutualFunds by investmentsViewModel.mutualFundsState.collectAsStateWithLifecycle()
        var editingTrade by remember(route.editTradeId) {
            mutableStateOf<InvestmentTradeEntity?>(null)
        }
        LaunchedEffect(route.editTradeId) {
            val id = route.editTradeId
            if (id != null) {
                editingTrade = investmentsViewModel.getTradeById(id)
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
                        sinkingFundAssetId = sinkingFundAssetId
                    )
                    navController.popBackStack()
                }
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
            onNavigateBack = { navController.popBackStack() },
            onNavigateToRecordTrade = { symbol, name, price ->
                navController.navigate(
                    AppRoutes.RecordTradeRoute(
                        initialSymbol = symbol,
                        initialCompanyName = name,
                        initialPrice = price
                    )
                )
            },
            onNavigateToEditTrade = { tradeId ->
                navController.navigate(AppRoutes.RecordTradeRoute(editTradeId = tradeId))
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
            onNavigateToEditTrade = { tradeId ->
                navController.navigate(AppRoutes.RecordTradeRoute(editTradeId = tradeId))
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
            onNavigateToStockDetail = { symbol ->
                navController.navigate(AppRoutes.StockDetailRoute(symbol = symbol))
            },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId = journalId))
            },
            onNavigateToEditBroker = { brokerId ->
                navController.navigate(AppRoutes.CreateAccountRoute(accountId = brokerId))
            }
        )
    }

    // 11. Record Corporate Action (Dividend / Split / Bonus — Full Screen)
    composable<AppRoutes.RecordCorporateActionRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.RecordCorporateActionRoute>()
        val stockViewModel: StockDetailViewModel = viewModel(
            factory = StockDetailViewModel.Factory(
                symbol = route.symbol,
                investmentRepository = app.investmentRepository,
                accountRepository = app.accountRepository
            )
        )
        val uiState by stockViewModel.uiState.collectAsStateWithLifecycle()
        val currentQty = uiState.holding?.totalQuantity ?: 0.0
        RecordCorporateActionScreen(
            symbol = route.symbol,
            brokerAccounts = uiState.brokerAccounts,
            bankAccounts = uiState.bankAccounts,
            currentQuantity = currentQty,
            onNavigateBack = { navController.popBackStack() },
            onRecordDividend = { brokerId, destBankId, gross, tax, notes ->
                stockViewModel.recordDividend(brokerId, destBankId, gross, tax, notes)
                navController.popBackStack()
            },
            onRecordSplit = { brokerId, num, den, notes ->
                stockViewModel.recordStockSplit(brokerId, num, den, notes)
                navController.popBackStack()
            },
            onRecordBonus = { brokerId, num, den, notes ->
                stockViewModel.recordBonusShares(brokerId, num, den, notes)
                navController.popBackStack()
            }
        )
    }

    // 12. Trade Contract Note (Full Screen)
    composable<AppRoutes.TradeContractNoteRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.TradeContractNoteRoute>()
        var loadedTrade by remember { mutableStateOf<InvestmentTradeEntity?>(null) }
        var brokerName by remember { mutableStateOf("Brokerage") }
        LaunchedEffect(route.tradeId) {
            val trade = app.investmentRepository.getTradeById(route.tradeId)
            loadedTrade = trade
            if (trade != null) {
                brokerName = app.accountRepository.getAccountById(trade.accountId)?.name
                    ?: "Broker #${trade.accountId}"
            }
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
        }
    }

    // 13. Liquidate Fixed Income (FD / RD / Bond — Full Screen)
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
        val fixedIncomeHoldings by investmentsViewModel.fixedIncomeHoldingsState.collectAsStateWithLifecycle()
        val auxiliaryState by investmentsViewModel.auxiliaryUiState.collectAsStateWithLifecycle()
        val holding = remember(fixedIncomeHoldings, route.holdingId) {
            fixedIncomeHoldings.firstOrNull { it.positionId == route.holdingId }
        }
        if (holding != null) {
            LiquidateFixedIncomeScreen(
                holding = holding,
                bankAccounts = auxiliaryState.bankAccounts,
                onNavigateBack = { navController.popBackStack() },
                onConfirm = { posId, bankId, amount ->
                    investmentsViewModel.liquidateFixedIncomePosition(posId, bankId, amount)
                    navController.popBackStack()
                }
            )
        }
    }
}

