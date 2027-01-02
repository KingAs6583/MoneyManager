package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.domain.investment.TradeReversalAndEditEngine
import com.fidluc.moneymanager.feature.calculator.CalculatorScreen
import com.fidluc.moneymanager.feature.ledger.AddTransactionScreen
import com.fidluc.moneymanager.feature.ledger.AddTransactionViewModel
import com.fidluc.moneymanager.feature.ledger.CalendarScreen
import com.fidluc.moneymanager.feature.ledger.CalendarViewModel
import com.fidluc.moneymanager.feature.ledger.CreateRecurringTransactionScreen
import com.fidluc.moneymanager.feature.ledger.CreateRecurringTransactionViewModel
import com.fidluc.moneymanager.feature.ledger.LedgerScreen
import com.fidluc.moneymanager.feature.ledger.LedgerViewModel
import com.fidluc.moneymanager.feature.ledger.LoanDebtAssetHubScreen
import com.fidluc.moneymanager.feature.ledger.MultiLegJournalEntryScreen
import com.fidluc.moneymanager.feature.ledger.MultiLegJournalEntryViewModel
import com.fidluc.moneymanager.feature.ledger.ScheduledRulesScreen
import com.fidluc.moneymanager.feature.ledger.ScheduledRulesViewModel
import com.fidluc.moneymanager.feature.ledger.TransactionDetailScreen
import com.fidluc.moneymanager.feature.ledger.TransactionDetailViewModel
import com.fidluc.moneymanager.feature.ledger.UncategorizedClearingScreen
import com.fidluc.moneymanager.feature.ledger.UncategorizedClearingViewModel
import com.fidluc.moneymanager.feature.ledger.isLoanOriginationDescription
import com.fidluc.moneymanager.feature.templates.CreateTemplateScreen
import com.fidluc.moneymanager.feature.templates.CreateTemplateViewModel
import com.fidluc.moneymanager.feature.templates.SavedTemplatesScreen
import com.fidluc.moneymanager.feature.templates.SavedTemplatesViewModel
import com.fidluc.moneymanager.ui.navigation.AppRoutes
import com.fidluc.moneymanager.ui.navigation.navigateToTopLevel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Navigation graph extension for Ledger, Transactions, Rules, Templates, and Calculator.
 */
fun NavGraphBuilder.ledgerNavGraph(
    navController: NavController,
    app: MoneyManagerApplication,
    innerPadding: PaddingValues
) {
    // 1. Ledger Screen (Top-Level)
    composable<AppRoutes.LedgerRoute> {
        val ledgerViewModel: LedgerViewModel = viewModel(
            factory = LedgerViewModel.Factory(
                transactionRepository = app.transactionRepository,
                accountRepository = app.accountRepository,
                appSettingsDataStore = app.appSettingsDataStore
            )
        )
        val streakDays by app.appConfigDataStore.currentStreakDaysFlow
            .collectAsStateWithLifecycle(initialValue = 1)
        val isTodayLogged by app.achievementEngine.isTodayLoggedFlow
            .collectAsStateWithLifecycle(initialValue = false)
        val pendingSandboxCount by app.statementSandboxRepository.observePendingSandboxCount()
            .collectAsStateWithLifecycle(initialValue = 0)
        val uncategorizedBankCount by app.transactionRepository.observeBankUncategorizedCount()
            .collectAsStateWithLifecycle(initialValue = 0)
        val lifecycleOwner = LocalLifecycleOwner.current
        var remindersAnchorMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    remindersAnchorMillis = System.currentTimeMillis()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        val dueRemindersCountFlow =
            remember(app.recurringTransactionRepository, remindersAnchorMillis) {
                app.recurringTransactionRepository.observeDueReminders(remindersAnchorMillis)
                    .map { it.size }
                    .distinctUntilChanged()
            }
        val dueRemindersCount by dueRemindersCountFlow
            .collectAsStateWithLifecycle(initialValue = 0)

        LedgerScreen(
            viewModel = ledgerViewModel,
            streakDays = streakDays,
            isTodayLogged = isTodayLogged,
            pendingSandboxCount = pendingSandboxCount,
            dueRemindersCount = dueRemindersCount,
            uncategorizedBankCount = uncategorizedBankCount,
            onOpenSandbox = {
                navController.navigate(AppRoutes.StatementImportRoute(openSandbox = true))
            },
            onOpenUncategorizedQueue = {
                navController.navigate(AppRoutes.UncategorizedClearingRoute) {
                    launchSingleTop = true
                }
            },
            onNavigateToAchievements = {
                navController.navigate(AppRoutes.AchievementsRoute)
            },
            onNavigateToTemplates = {
                navController.navigate(AppRoutes.SavedTemplatesRoute)
            },
            onNavigateToScheduledRules = {
                navController.navigate(AppRoutes.ScheduledRulesRoute)
            },
            onNavigateToImportStatement = {
                navController.navigate(AppRoutes.StatementImportRoute())
            },
            onNavigateToWealthActions = {
                navController.navigate(AppRoutes.WealthActionsRoute)
            },
            onNavigateToAddTransaction = { type, timestamp ->
                navController.navigate(
                    AppRoutes.AddTransactionRoute(
                        transactionType = type,
                        prefilledTimestamp = timestamp
                    )
                )
            },
            onNavigateToTransactionDetail = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onNavigateToCalendar = { millis ->
                navController.navigate(AppRoutes.CalendarRoute(initialYearMonthMillis = millis))
            },
            contentPadding = innerPadding
        )
    }

    // 2. Add Transaction Screen
    composable<AppRoutes.AddTransactionRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.AddTransactionRoute>()
        val calcResult by backStackEntry.savedStateHandle.getStateFlow<Double?>(
            "calculator_result",
            null
        ).collectAsStateWithLifecycle()
        val addTxViewModel: AddTransactionViewModel = viewModel(
            factory = AddTransactionViewModel.Factory(
                transactionRepository = app.transactionRepository,
                accountRepository = app.accountRepository,
                envelopeRepository = app.envelopeRepository,
                assetRepository = app.assetRepository,
                bookmarkRepository = app.transactionBookmarkRepository,
                achievementEngine = app.achievementEngine,
                taxTemplateRepository = app.taxTemplateRepository,
                debtLoanRepository = app.debtLoanRepository
            )
        )
        AddTransactionScreen(
            initialType = route.transactionType,
            prefilledAssetId = route.prefilledAssetId,
            prefilledTimestamp = route.prefilledTimestamp,
            prefillJournalId = route.prefillJournalId,
            prefilledToAccountId = route.prefilledToAccountId,
            prefilledAmount = route.prefilledAmount,
            viewModel = addTxViewModel,
            calculatorResult = calcResult,
            onClearCalculatorResult = {
                backStackEntry.savedStateHandle.remove<Double?>("calculator_result")
            },
            onNavigateBack = { navController.popBackStack() },
            onNavigateToCalculator = { currentAmount ->
                navController.navigate(AppRoutes.CalculatorRoute(initialExpression = currentAmount))
            },
            onNavigateToSavedTemplates = {
                navController.navigate(AppRoutes.SavedTemplatesRoute)
            },
            onNavigateToMultiLegJournal = {
                navController.navigate(AppRoutes.MultiLegJournalEntryRoute())
            }
        )
    }

    // 2b. Multi-Leg Journal Entry Screen
    composable<AppRoutes.MultiLegJournalEntryRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.MultiLegJournalEntryRoute>()
        val multiLegViewModel: MultiLegJournalEntryViewModel = viewModel(
            factory = MultiLegJournalEntryViewModel.Factory(
                transactionRepository = app.transactionRepository,
                accountRepository = app.accountRepository,
                editJournalId = route.editJournalId,
                lockedBankAccountId = route.lockedBankAccountId,
                appSettingsDataStore = app.appSettingsDataStore
            )
        )
        MultiLegJournalEntryScreen(
            viewModel = multiLegViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 2c. Bank-only Uncategorized Clearing Queue
    composable<AppRoutes.UncategorizedClearingRoute> {
        val clearingViewModel: UncategorizedClearingViewModel = viewModel(
            factory = UncategorizedClearingViewModel.ViewModelFactory(
                transactionRepository = app.transactionRepository,
                accountRepository = app.accountRepository
            )
        )
        UncategorizedClearingScreen(
            viewModel = clearingViewModel,
            onNavigateBack = { navController.popBackStack() },
            onOpenInJournal = { journalId, lockedBankAccountId ->
                navController.navigate(
                    AppRoutes.MultiLegJournalEntryRoute(
                        editJournalId = journalId,
                        lockedBankAccountId = lockedBankAccountId
                    )
                )
            }
        )
    }

    // 3. Transaction Detail Screen
    composable<AppRoutes.TransactionDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.TransactionDetailRoute>()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        var isLookupNavigating by remember { mutableStateOf(false) }
        val detailViewModel: TransactionDetailViewModel = viewModel(
            factory = TransactionDetailViewModel.Factory(
                journalId = route.journalId,
                transactionRepository = app.transactionRepository,
                accountRepository = app.accountRepository,
                envelopeRepository = app.envelopeRepository,
                sandboxRepository = app.statementSandboxRepository
            )
        )
        TransactionDetailScreen(
            viewModel = detailViewModel,
            onNavigateBack = { navController.popBackStack() },
            onEditClick = { journalId ->
                navController.navigate(
                    AppRoutes.AddTransactionRoute(
                        prefillJournalId = journalId
                    )
                )
            },
            onNavigateToEditAccount = { accountId ->
                navController.navigate(AppRoutes.CreateAccountRoute(accountId = accountId))
            },
            onNavigateToEditAsset = { assetId ->
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute(assetId = assetId))
            },
            onNavigateToTransaction = { linkedJournalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId = linkedJournalId))
            },
            onNavigateToEditLoanByAccount = { accountId, isOpeningBalance, journalId ->
                if (!isLookupNavigating) {
                    isLookupNavigating = true
                    scope.launch {
                        try {
                            val existingDebtLoan =
                                app.debtLoanRepository.getDebtLoanByAccountId(accountId)
                            if (existingDebtLoan == null && isOpeningBalance) {
                                navController.navigate(AppRoutes.CreateAccountRoute(accountId = accountId)) {
                                    launchSingleTop = true
                                }
                                return@launch
                            }
                            val debtLoan = existingDebtLoan
                                ?: app.debtLoanRepository.ensurePersonalDebtLoanForAccount(accountId)
                            if (debtLoan != null) {
                                val journalWithLegs =
                                    app.debtLoanRepository.getJournalWithLegsById(journalId)
                                val isFormalLoanOrigination =
                                    debtLoan.debtType == DebtType.FORMAL_LOAN &&
                                            (isOpeningBalance || (journalWithLegs != null && isLoanOriginationDescription(
                                                journalWithLegs.journal.description
                                            )))
                                val isFormalLoanTopUp = debtLoan.debtType == DebtType.FORMAL_LOAN &&
                                        journalWithLegs != null &&
                                        com.fidluc.moneymanager.data.repository.isFormalLoanTopUpJournal(
                                            journalWithLegs,
                                            debtLoan.accountId
                                        )
                                val hasUnsupportedPersonalFundingAccount =
                                    debtLoan.debtType != DebtType.FORMAL_LOAN &&
                                            !isOpeningBalance &&
                                            journalWithLegs != null &&
                                            run {
                                                val otherLegAccountIds = journalWithLegs.legs
                                                    .filter { it.accountId != debtLoan.accountId }
                                                    .map { it.accountId }
                                                if (otherLegAccountIds.isEmpty()) {
                                                    true
                                                } else {
                                                    otherLegAccountIds.any { otherId ->
                                                        val acc =
                                                            app.accountRepository.getAccountById(
                                                                otherId
                                                            )
                                                        acc == null || (acc.subType != AccountSubType.BANK && acc.subType != AccountSubType.CASH)
                                                    }
                                                }
                                            }
                                when {
                                    isOpeningBalance || isFormalLoanOrigination -> navController.navigate(
                                        AppRoutes.CreateDebtLoanRoute(debtLoanId = debtLoan.id)
                                    ) { launchSingleTop = true }

                                    debtLoan.debtType == DebtType.FORMAL_LOAN -> navController.navigate(
                                        AppRoutes.LoanTransactionRoute(
                                            debtLoanId = debtLoan.id,
                                            editJournalId = journalId,
                                            initialTab = if (isFormalLoanTopUp) 2 else 0
                                        )
                                    ) { launchSingleTop = true }

                                    hasUnsupportedPersonalFundingAccount -> navController.navigate(
                                        AppRoutes.MultiLegJournalEntryRoute(
                                            editJournalId = journalId
                                        )
                                    ) { launchSingleTop = true }

                                    else -> navController.navigate(
                                        AppRoutes.PersonalDebtTransactionRoute(
                                            initialMode = debtLoan.debtType.name,
                                            debtLoanId = debtLoan.id,
                                            editingJournalId = journalId
                                        )
                                    ) { launchSingleTop = true }
                                }
                            } else {
                                navController.navigate(
                                    AppRoutes.MultiLegJournalEntryRoute(
                                        editJournalId = journalId
                                    )
                                ) {
                                    launchSingleTop = true
                                }
                            }
                        } finally {
                            isLookupNavigating = false
                        }
                    }
                }
            },
            onNavigateToEditSecurityTrade = { journalId, brokerId ->
                if (!isLookupNavigating) {
                    isLookupNavigating = true
                    scope.launch {
                        try {
                            val trade = app.investmentRepository.getTradeByJournalId(journalId)
                            if (trade != null && TradeReversalAndEditEngine.isTradeEditable(trade)) {
                                navController.navigate(AppRoutes.RecordTradeRoute(editTradeId = trade.id)) {
                                    launchSingleTop = true
                                }
                            } else if (brokerId != null) {
                                navController.navigate(AppRoutes.BrokerDetailRoute(brokerId = brokerId)) {
                                    launchSingleTop = true
                                }
                            } else {
                                navController.navigateToTopLevel(AppRoutes.InvestmentsRoute())
                            }
                        } finally {
                            isLookupNavigating = false
                        }
                    }
                }
            },
            onNavigateToEditMultiLegJournal = { journalId ->
                navController.navigate(AppRoutes.MultiLegJournalEntryRoute(editJournalId = journalId))
            },
            onSaveAsTemplate = { journalId ->
                navController.navigate(AppRoutes.CreateTemplateRoute(prefillJournalId = journalId))
            }
        )
    }

    // 4. Create / Edit Recurring Transaction Screen
    composable<AppRoutes.CreateRecurringTransactionRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CreateRecurringTransactionRoute>()
        val createRecurringViewModel: CreateRecurringTransactionViewModel = viewModel(
            factory = CreateRecurringTransactionViewModel.Factory(
                recurringRepo = app.recurringTransactionRepository,
                accountRepo = app.accountRepository,
                envelopeRepo = app.envelopeRepository,
                initialRuleId = route.ruleId,
                debtLoanRepo = app.debtLoanRepository
            )
        )
        CreateRecurringTransactionScreen(
            viewModel = createRecurringViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 5. Scheduled Rules Screen
    composable<AppRoutes.ScheduledRulesRoute> {
        val scheduledViewModel: ScheduledRulesViewModel = viewModel(
            factory = ScheduledRulesViewModel.Factory(
                recurringRepo = app.recurringTransactionRepository,
                accountRepo = app.accountRepository,
                startupCatchUpEngine = app.startupCatchUpEngine
            )
        )
        ScheduledRulesScreen(
            viewModel = scheduledViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToCreateRule = {
                navController.navigate(AppRoutes.CreateRecurringTransactionRoute())
            },
            onNavigateToEditRule = { ruleId ->
                navController.navigate(AppRoutes.CreateRecurringTransactionRoute(ruleId = ruleId))
            }
        )
    }

    // 6. Calculator Screen
    composable<AppRoutes.CalculatorRoute> { backStackEntry ->
        val calcRoute = backStackEntry.toRoute<AppRoutes.CalculatorRoute>()
        CalculatorScreen(
            initialExpression = calcRoute.initialExpression,
            isStandaloneUtility = calcRoute.isStandaloneUtility,
            onCreateTransaction = { amount ->
                navController.navigate(AppRoutes.AddTransactionRoute(prefilledAmount = amount))
            },
            onConfirmResult = { result ->
                navController.previousBackStackEntry
                    ?.savedStateHandle
                    ?.set("calculator_result", result)
                navController.popBackStack()
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 7. Saved Templates Screen
    composable<AppRoutes.SavedTemplatesRoute> {
        val templatesViewModel: SavedTemplatesViewModel = viewModel(
            factory = SavedTemplatesViewModel.provideFactory(
                bookmarkRepository = app.transactionBookmarkRepository,
                accountRepository = app.accountRepository,
                envelopeRepository = app.envelopeRepository,
                achievementEngine = app.achievementEngine
            )
        )
        SavedTemplatesScreen(
            viewModel = templatesViewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToCreateTemplate = { navController.navigate(AppRoutes.CreateTemplateRoute()) },
            onNavigateToEditTemplate = { id ->
                navController.navigate(
                    AppRoutes.CreateTemplateRoute(
                        templateId = id
                    )
                )
            }
        )
    }

    // 8. Create Template Screen
    composable<AppRoutes.CreateTemplateRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CreateTemplateRoute>()
        val createTemplateViewModel: CreateTemplateViewModel = viewModel(
            factory = CreateTemplateViewModel.provideFactory(
                templateId = route.templateId,
                prefillJournalId = route.prefillJournalId,
                bookmarkRepository = app.transactionBookmarkRepository,
                accountRepository = app.accountRepository,
                envelopeRepository = app.envelopeRepository,
                ledgerDao = app.database.ledgerDao(),
                taxTemplateRepository = app.taxTemplateRepository,
                debtLoanRepository = app.debtLoanRepository
            )
        )
        CreateTemplateScreen(
            viewModel = createTemplateViewModel,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    // 9. Loans, Debts & Assets Hub (from Ledger Speed Dial)
    composable<AppRoutes.WealthActionsRoute> {
        val activeLoans by app.debtLoanRepository
            .observeDebtsByType(DebtType.FORMAL_LOAN)
            .collectAsStateWithLifecycle(initialValue = emptyList())
        LoanDebtAssetHubScreen(
            activeLoans = activeLoans,
            onNavigateBack = { navController.popBackStack() },
            onPayLoanClick = {
                navController.navigate(AppRoutes.LoanTransactionRoute())
            },
            onPersonalIouClick = {
                navController.navigate(AppRoutes.PersonalDebtTransactionRoute())
            },
            onBuyAssetClick = {
                navController.navigate(AppRoutes.AddCapitalizedAssetRoute())
            },
            onRecordTradeClick = {
                navController.navigate(AppRoutes.RecordTradeRoute())
            }
        )
    }

    // 10. Full-Screen Calendar Route
    composable<AppRoutes.CalendarRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AppRoutes.CalendarRoute>()
        val calendarViewModel: CalendarViewModel = viewModel(
            factory = CalendarViewModel.Factory(
                initialYearMonthMillis = route.initialYearMonthMillis,
                transactionRepository = app.transactionRepository,
                accountRepository = app.accountRepository,
                recurringTransactionRepository = app.recurringTransactionRepository,
                debtLoanRepository = app.debtLoanRepository,
                appSettingsDataStore = app.appSettingsDataStore
            )
        )
        CalendarScreen(
            viewModel = calendarViewModel,
            onNavigateBack = { navController.popBackStack() },
            onAddTransaction = { dayMillis ->
                navController.navigate(
                    AppRoutes.AddTransactionRoute(
                        transactionType = "EXPENSE",
                        prefilledTimestamp = dayMillis
                    )
                )
            },
            onTransactionClick = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            },
            onRecurringClick = {
                navController.navigate(AppRoutes.ScheduledRulesRoute)
            },
            onDueEventClick = { event ->
                when {
                    event.isCreditCard && event.accountId != null -> {
                        navController.navigate(AppRoutes.AccountDetailRoute(event.accountId))
                    }

                    event.debtLoanId != null -> {
                        navController.navigate(AppRoutes.DebtDetailRoute(debtLoanId = event.debtLoanId))
                    }

                    event.accountId != null -> {
                        navController.navigate(AppRoutes.AccountDetailRoute(event.accountId))
                    }
                }
            }
        )
    }
}

