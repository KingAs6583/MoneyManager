package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.feature.debts.CreateDebtLoanScreen
import com.fidluc.moneymanager.feature.debts.DebtLoanViewModel
import com.fidluc.moneymanager.feature.debts.LoanDetailScreen
import com.fidluc.moneymanager.feature.debts.LoanDetailViewModel
import com.fidluc.moneymanager.feature.debts.LoanTransactionScreen
import com.fidluc.moneymanager.feature.debts.LoanTransactionViewModel
import com.fidluc.moneymanager.feature.debts.PersonDebtDetailScreen
import com.fidluc.moneymanager.feature.debts.PersonDebtDetailViewModel
import com.fidluc.moneymanager.feature.debts.PersonalDebtTransactionScreen
import com.fidluc.moneymanager.feature.debts.PersonalDebtTransactionViewModel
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
        val editJournalId = route.editJournalId
        val txViewModel: LoanTransactionViewModel = viewModel(
            factory = LoanTransactionViewModel.Factory(
                initialLoanId = route.debtLoanId,
                editJournalId = editJournalId,
                initialTab = route.initialTab,
                debtLoanRepository = app.debtLoanRepository,
                accountRepository = app.accountRepository
            )
        )
        val formState by txViewModel.formState.collectAsStateWithLifecycle()
        val editPrefill by txViewModel.editPrefill.collectAsStateWithLifecycle()
        val calculatorResult by backStackEntry.savedStateHandle
            .getStateFlow<Double?>("calculator_result", null)
            .collectAsStateWithLifecycle()

        LoanTransactionScreen(
            initialLoanId = route.debtLoanId,
            editJournalId = editJournalId,
            initialPrincipal = editPrefill?.principal,
            initialInterest = editPrefill?.interest,
            initialForeclosureCharges = editPrefill?.foreclosureCharges,
            initialBankAccountId = editPrefill?.bankAccountId,
            initialInterestExpenseAccountId = editPrefill?.interestExpenseAccountId,
            initialForeclosureExpenseAccountId = editPrefill?.foreclosureExpenseAccountId,
            initialNotes = editPrefill?.notes,
            initialTimestamp = editPrefill?.timestamp,
            initialTab = editPrefill?.tab ?: route.initialTab,
            isEditDataReady = formState.isEditDataReady,
            isSaving = formState.isSaving,
            externalMessages = txViewModel.userMessage,
            activeLoans = formState.activeLoans,
            loanRemainingBalances = formState.loanRemainingBalances,
            bankAccounts = formState.bankAccounts,
            bankAccountBalances = formState.bankAccountBalances,
            expenseCategories = formState.expenseCategories,
            onSaveEmiOrPrepay = { debtId, loanAccId, principal, interest, foreclosureCharges, bankId, interestExpenseAccountId, foreclosureExpenseAccountId, notes, timestamp ->
                txViewModel.saveEmiOrPrepay(
                    debtId = debtId,
                    loanAccountId = loanAccId,
                    principal = principal,
                    interest = interest,
                    foreclosureCharges = foreclosureCharges,
                    bankAccountId = bankId,
                    interestExpenseAccountId = interestExpenseAccountId,
                    foreclosureExpenseAccountId = foreclosureExpenseAccountId,
                    notes = notes,
                    timestamp = timestamp,
                    onSuccess = {
                        navController.popBackStack<AppRoutes.LoanTransactionRoute>(inclusive = true)
                    }
                )
            },
            onSaveTopUp = { debtId, amount, bankId, notes, timestamp ->
                txViewModel.saveTopUp(
                    debtId = debtId,
                    amount = amount,
                    bankAccountId = bankId,
                    notes = notes,
                    timestamp = timestamp,
                    onSuccess = {
                        navController.popBackStack<AppRoutes.LoanTransactionRoute>(inclusive = true)
                    }
                )
            },
            onCreateNewLoan = {
                navController.navigate(AppRoutes.CreateDebtLoanRoute(initialType = "FORMAL_LOAN")) {
                    launchSingleTop = true
                }
            },
            onNavigateToCalculator = { currentAmount ->
                navController.navigate(AppRoutes.CalculatorRoute(initialExpression = currentAmount)) {
                    launchSingleTop = true
                }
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
        val personalDebtVm: PersonalDebtTransactionViewModel = viewModel(
            factory = PersonalDebtTransactionViewModel.Factory(
                editingJournalId = route.editingJournalId,
                debtLoanRepository = app.debtLoanRepository,
                accountRepository = app.accountRepository
            )
        )
        val formState by personalDebtVm.formState.collectAsStateWithLifecycle()
        val calculatorResult by backStackEntry.savedStateHandle
            .getStateFlow<Double?>("calculator_result", null)
            .collectAsStateWithLifecycle()
        PersonalDebtTransactionScreen(
            initialMode = route.initialMode,
            initialDebtId = route.debtLoanId,
            editingJournal = formState.editingJournal,
            isEditDataReady = formState.isEditDataReady,
            isSaving = formState.isSaving,
            personalSummaries = formState.personalSummaries,
            bankAccounts = formState.bankAccounts,
            bankAccountBalances = formState.bankAccountBalances,
            onSavePersonalIou = { counterpartyName, action, amount, bankId, notes, timestamp, dueDate, onSuccess ->
                personalDebtVm.savePersonalIou(
                    counterpartyName = counterpartyName,
                    action = action,
                    amount = amount,
                    bankAccountId = bankId,
                    notes = notes,
                    timestamp = timestamp,
                    dueDate = dueDate,
                    onSuccess = {
                        navController.popBackStack<AppRoutes.PersonalDebtTransactionRoute>(inclusive = true)
                    }
                )
            },
            userMessageFlow = personalDebtVm.userMessage,
            onCreateNewContactDebt = { debtType ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(initialType = debtType)) {
                    launchSingleTop = true
                }
            },
            onNavigateToCalculator = { currentAmount ->
                navController.navigate(AppRoutes.CalculatorRoute(initialExpression = currentAmount)) {
                    launchSingleTop = true
                }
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
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId)) {
                    launchSingleTop = true
                }
            },
            onNavigateToEditDebt = { debtId ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(debtLoanId = debtId)) {
                    launchSingleTop = true
                }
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
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId)) {
                    launchSingleTop = true
                }
            },
            onNavigateToEditLoan = { debtId ->
                navController.navigate(AppRoutes.CreateDebtLoanRoute(debtLoanId = debtId)) {
                    launchSingleTop = true
                }
            },
            onNavigateToAssetDetail = { assetId ->
                navController.navigate(AppRoutes.AssetHistoryRoute(assetId = assetId)) {
                    launchSingleTop = true
                }
            },
            onNavigateToRecordEmi = { debtId ->
                navController.navigate(AppRoutes.LoanTransactionRoute(debtLoanId = debtId)) {
                    launchSingleTop = true
                }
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
                ) {
                    launchSingleTop = true
                }
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }
}
