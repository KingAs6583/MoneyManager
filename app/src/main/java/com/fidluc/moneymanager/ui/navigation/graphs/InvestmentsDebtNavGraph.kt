package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.feature.debts.CreateDebtLoanScreen
import com.fidluc.moneymanager.feature.debts.DebtLoanViewModel
import com.fidluc.moneymanager.feature.debts.LoanDetailScreen
import com.fidluc.moneymanager.feature.debts.LoanDetailViewModel
import com.fidluc.moneymanager.feature.debts.LoanTransactionScreen
import com.fidluc.moneymanager.feature.debts.PersonDebtDetailScreen
import com.fidluc.moneymanager.feature.debts.PersonDebtDetailViewModel
import com.fidluc.moneymanager.feature.debts.PersonalDebtTransactionScreen
import com.fidluc.moneymanager.ui.navigation.AppRoutes

/**
 * Debt & Loan routes extracted from [InvestmentsNavGraph.kt] to keep nav graphs modular.
 */
internal fun NavGraphBuilder.debtLoanRoutes(
    navController: NavController,
    app: MoneyManagerApplication
) {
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
        val expenseCategories by app.accountRepository
            .observeAccountsByType(AccountType.EXPENSE)
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val allAccountsIncludingArchived by app.accountRepository
            .observeAllAccountsIncludingArchived()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val allExpenseCategoryIds = remember(allAccountsIncludingArchived) {
            allAccountsIncludingArchived
                .filter { it.type == AccountType.EXPENSE }
                .map { it.id }
                .toSet()
        }
        val editJournalId = route.editJournalId
        var loadedJournal by remember(editJournalId) {
            mutableStateOf<com.fidluc.moneymanager.data.database.model.JournalWithLegs?>(null)
        }
        var editLoanEntity by remember(route.debtLoanId, editJournalId) {
            mutableStateOf<com.fidluc.moneymanager.data.database.entity.DebtLoanEntity?>(null)
        }
        LaunchedEffect(editJournalId, route.debtLoanId) {
            if (editJournalId != null && editJournalId > 0L) {
                loadedJournal = app.debtLoanRepository.getJournalWithLegsById(editJournalId)
                if (route.debtLoanId != null && route.debtLoanId > 0L) {
                    editLoanEntity = app.debtLoanRepository.getDebtLoanById(route.debtLoanId)
                }
            }
        }
        val loanOptions = remember(activeLoans, editLoanEntity) {
            val extra = editLoanEntity
            if (extra != null && activeLoans.none { it.id == extra.id }) {
                activeLoans + extra
            } else {
                activeLoans
            }
        }
        val selectedLoan = remember(loanOptions, editLoanEntity, route.debtLoanId) {
            editLoanEntity ?: loanOptions.firstOrNull { it.id == route.debtLoanId }
        }
        val isEditingTopUp = remember(loadedJournal, selectedLoan, route.initialTab) {
            val jwl = loadedJournal
            val loanAccId = selectedLoan?.accountId
            route.initialTab == 2 || (jwl != null && loanAccId != null &&
                    com.fidluc.moneymanager.data.repository.isFormalLoanTopUpJournal(
                        jwl,
                        loanAccId
                    ))
        }
        val editPrincipal = remember(loadedJournal, selectedLoan, isEditingTopUp) {
            val jwl = loadedJournal ?: return@remember null
            val loanAccId = selectedLoan?.accountId ?: return@remember null
            val targetEntryType = if (isEditingTopUp) {
                com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
            } else {
                com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
            }
            jwl.legs.filter { it.accountId == loanAccId && it.entryType == targetEntryType }
                .sumOf { it.amount }
        }
        val editInterest =
            remember(loadedJournal, selectedLoan, allExpenseCategoryIds, isEditingTopUp) {
                if (isEditingTopUp) return@remember 0.0
                val jwl = loadedJournal ?: return@remember null
                if (selectedLoan == null) return@remember null
                jwl.legs.filter {
                    val tag = it.postingTag
                    val isTaggedInterest =
                        tag == com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_INTEREST
                    val isLegacyInterest = tag == null &&
                            it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.DEBIT &&
                            it.accountId in allExpenseCategoryIds &&
                            !it.notes.contains("Foreclosure", ignoreCase = true)
                    isTaggedInterest || isLegacyInterest
                }.sumOf { it.amount }
            }
        val editForeclosure =
            remember(loadedJournal, selectedLoan, allExpenseCategoryIds, isEditingTopUp) {
                if (isEditingTopUp) return@remember 0.0
                val jwl = loadedJournal ?: return@remember null
                if (selectedLoan == null) return@remember null
                jwl.legs.filter {
                    val tag = it.postingTag
                    val isTaggedForeclosure =
                        tag == com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_FORECLOSURE_CHARGE
                    val isLegacyForeclosure = tag == null &&
                            it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.DEBIT &&
                            it.accountId in allExpenseCategoryIds &&
                            it.notes.contains("Foreclosure", ignoreCase = true)
                    isTaggedForeclosure || isLegacyForeclosure
                }.sumOf { it.amount }
            }
        val editBankId = remember(loadedJournal, isEditingTopUp) {
            val targetEntryType = if (isEditingTopUp) {
                com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
            } else {
                com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
            }
            loadedJournal?.legs?.firstOrNull { it.entryType == targetEntryType }?.accountId
        }
        val editInterestExpenseAccId =
            remember(loadedJournal, allExpenseCategoryIds, isEditingTopUp) {
                if (isEditingTopUp) return@remember null
                loadedJournal?.legs?.firstOrNull {
                    val tag = it.postingTag
                    val isTaggedInterest =
                        tag == com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_INTEREST
                    val isLegacyInterest = tag == null &&
                            it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.DEBIT &&
                            it.accountId in allExpenseCategoryIds &&
                            !it.notes.contains("Foreclosure", ignoreCase = true)
                    isTaggedInterest || isLegacyInterest
                }?.accountId
            }
        val editTab = when {
            isEditingTopUp -> 2
            (editForeclosure ?: 0.0) > 0.0 -> 1
            else -> 0
        }
        val isEditDataReady = editJournalId == null || editJournalId <= 0L ||
                (loadedJournal != null && selectedLoan != null && allAccountsIncludingArchived.isNotEmpty())
        val calculatorResult by backStackEntry.savedStateHandle
            .getStateFlow<Double?>("calculator_result", null)
            .collectAsStateWithLifecycle()
        LoanTransactionScreen(
            initialLoanId = route.debtLoanId,
            editJournalId = editJournalId,
            initialPrincipal = editPrincipal,
            initialInterest = editInterest,
            initialForeclosureCharges = editForeclosure,
            initialBankAccountId = editBankId,
            initialInterestExpenseAccountId = editInterestExpenseAccId,
            initialNotes = loadedJournal?.legs?.firstOrNull {
                it.entryType == if (isEditingTopUp) {
                    com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                } else {
                    com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                }
            }?.notes,
            initialTimestamp = loadedJournal?.journal?.timestamp,
            initialTab = editTab,
            isEditDataReady = isEditDataReady,
            activeLoans = loanOptions,
            loanRemainingBalances = loanRemainingBalances,
            bankAccounts = bankAccounts,
            bankAccountBalances = bankBalanceMap,
            expenseCategories = expenseCategories,
            onSaveEmiOrPrepay = { debtId, loanAccId, principal, interest, foreclosureCharges, bankId, interestExpenseAccountId, notes, timestamp ->
                if (editJournalId != null && editJournalId > 0L) {
                    app.debtLoanRepository.updateLoanEmiRepayment(
                        journalId = editJournalId,
                        debtId = debtId,
                        loanAccountId = loanAccId,
                        principalAmount = principal,
                        interestAmount = interest,
                        interestExpenseAccountId = interestExpenseAccountId,
                        bankAccountId = bankId,
                        notes = notes,
                        timestamp = timestamp,
                        foreclosureCharges = foreclosureCharges
                    )
                } else {
                    app.debtLoanRepository.recordLoanEmiRepayment(
                        debtId = debtId,
                        loanAccountId = loanAccId,
                        principalAmount = principal,
                        interestAmount = interest,
                        interestExpenseAccountId = interestExpenseAccountId,
                        bankAccountId = bankId,
                        notes = notes,
                        timestamp = timestamp,
                        foreclosureCharges = foreclosureCharges
                    )
                }
            },
            onSaveTopUp = { debtId, amount, bankId, notes, timestamp ->
                if (editJournalId != null && editJournalId > 0L) {
                    app.debtLoanRepository.updateLoanTopUp(
                        journalId = editJournalId,
                        debtId = debtId,
                        amount = amount,
                        bankAccountId = bankId,
                        notes = notes,
                        timestamp = timestamp
                    )
                } else {
                    app.debtLoanRepository.recordLoanTopUp(
                        debtId = debtId,
                        amount = amount,
                        bankAccountId = bankId,
                        notes = notes,
                        timestamp = timestamp
                    )
                }
            },
            onCreateNewLoan = {
                navController.navigate(AppRoutes.CreateDebtLoanRoute(initialType = "FORMAL_LOAN"))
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
        var editingJournal by remember { mutableStateOf<JournalWithLegs?>(null) }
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
            onUpdatePersonalIou = { journalId, counterpartyName, action, amount, bankId, notes, timestamp, dueDate ->
                app.debtLoanRepository.updatePersonalIouTransaction(
                    journalId = journalId,
                    counterpartyName = counterpartyName,
                    action = action,
                    amount = amount,
                    bankAccountId = bankId,
                    notes = notes,
                    timestamp = timestamp,
                    dueDate = dueDate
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
            },
            onNavigateToRecordEmi = { debtId ->
                navController.navigate(AppRoutes.LoanTransactionRoute(debtLoanId = debtId))
            }
        )
    }

    // 3. Create / Edit Personal Loan or Debt
    composable<AppRoutes.CreateDebtLoanRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CreateDebtLoanRoute>()
        val debtViewModel: DebtLoanViewModel = viewModel(
            factory = DebtLoanViewModel.Factory(
                debtLoanRepository = app.debtLoanRepository,
                accountRepository = app.accountRepository,
                assetRepository = app.assetRepository
            )
        )
        CreateDebtLoanScreen(
            viewModel = debtViewModel,
            initialType = route.initialType,
            prefilledCounterpartyName = route.prefilledCounterpartyName,
            debtLoanId = route.debtLoanId,
            onNavigateToCreateAsset = { lenderName, amount, interestRate, interestType, tenureMonths, paymentDueDay, emiAmount ->
                navController.navigate(
                    AppRoutes.AddCapitalizedAssetRoute(
                        initialPaymentOption = "LOAN",
                        initialLoanCounterpartyName = lenderName,
                        initialFinancedAmount = amount,
                        initialInterestRate = interestRate,
                        initialInterestType = interestType,
                        initialTenureMonths = tenureMonths,
                        initialPaymentDueDay = paymentDueDay,
                        initialEmiAmount = emiAmount,
                        returnPastCreateDebtLoan = true
                    )
                )
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }
}
