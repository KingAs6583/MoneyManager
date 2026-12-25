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
        val editPrincipal = remember(loadedJournal, selectedLoan) {
            val jwl = loadedJournal ?: return@remember null
            val loanAccId = selectedLoan?.accountId ?: return@remember null
            jwl.legs.filter { it.accountId == loanAccId && it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.DEBIT }
                .sumOf { it.amount }
        }
        val editInterest = remember(loadedJournal, selectedLoan, expenseCategories) {
            val jwl = loadedJournal ?: return@remember null
            if (selectedLoan == null) return@remember null
            val expIds = expenseCategories.map { it.id }.toSet()
            jwl.legs.filter {
                it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.DEBIT &&
                        it.accountId in expIds &&
                        !it.notes.contains("Foreclosure", ignoreCase = true)
            }.sumOf { it.amount }
        }
        val editForeclosure = remember(loadedJournal, selectedLoan, expenseCategories) {
            val jwl = loadedJournal ?: return@remember null
            if (selectedLoan == null) return@remember null
            val expIds = expenseCategories.map { it.id }.toSet()
            jwl.legs.filter {
                it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.DEBIT &&
                        it.accountId in expIds &&
                        it.notes.contains("Foreclosure", ignoreCase = true)
            }.sumOf { it.amount }
        }
        val editBankId = remember(loadedJournal) {
            loadedJournal?.legs?.firstOrNull {
                it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
            }?.accountId
        }
        val editInterestExpenseAccId = remember(loadedJournal, expenseCategories) {
            val expIds = expenseCategories.map { it.id }.toSet()
            loadedJournal?.legs?.firstOrNull {
                it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.DEBIT &&
                        it.accountId in expIds &&
                        !it.notes.contains("Foreclosure", ignoreCase = true)
            }?.accountId
        }
        val editTab = if ((editForeclosure ?: 0.0) > 0.0) 1 else 0
        LoanTransactionScreen(
            initialLoanId = route.debtLoanId,
            editJournalId = editJournalId,
            initialPrincipal = editPrincipal,
            initialInterest = editInterest,
            initialForeclosureCharges = editForeclosure,
            initialBankAccountId = editBankId,
            initialInterestExpenseAccountId = editInterestExpenseAccId,
            initialNotes = loadedJournal?.legs?.firstOrNull {
                it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
            }?.notes,
            initialTimestamp = loadedJournal?.journal?.timestamp,
            initialTab = editTab,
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
