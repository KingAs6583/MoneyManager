package com.fidluc.moneymanager.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.feature.accounts.AccountCategoryHubScreen
import com.fidluc.moneymanager.feature.accounts.AccountCategoryHubViewModel
import com.fidluc.moneymanager.feature.accounts.AccountDetailScreen
import com.fidluc.moneymanager.feature.accounts.AccountDetailViewModel
import com.fidluc.moneymanager.feature.accounts.CategoryDetailScreen
import com.fidluc.moneymanager.feature.accounts.CategoryDetailViewModel
import com.fidluc.moneymanager.feature.accounts.CreateAccountScreen
import com.fidluc.moneymanager.feature.accounts.CreateCategoryScreen
import com.fidluc.moneymanager.feature.analytics.DashboardScreen
import com.fidluc.moneymanager.feature.analytics.StatsViewModel
import com.fidluc.moneymanager.feature.calculator.CalculatorScreen
import com.fidluc.moneymanager.feature.debts.DebtLoanScreen
import com.fidluc.moneymanager.feature.debts.DebtLoanViewModel
import com.fidluc.moneymanager.feature.envelopes.CreateEnvelopeRuleScreen
import com.fidluc.moneymanager.feature.envelopes.CreateEnvelopeRuleViewModel
import com.fidluc.moneymanager.feature.envelopes.CreateEnvelopeScreen
import com.fidluc.moneymanager.feature.envelopes.CreateGoalScreen
import com.fidluc.moneymanager.feature.envelopes.EnvelopeDetailScreen
import com.fidluc.moneymanager.feature.envelopes.EnvelopeDetailViewModel
import com.fidluc.moneymanager.feature.envelopes.EnvelopeRulesScreen
import com.fidluc.moneymanager.feature.envelopes.EnvelopeRulesViewModel
import com.fidluc.moneymanager.feature.envelopes.EnvelopesScreen
import com.fidluc.moneymanager.feature.envelopes.EnvelopesViewModel
import com.fidluc.moneymanager.feature.investments.AddCapitalizedAssetScreen
import com.fidluc.moneymanager.feature.investments.AddSecurityPositionScreen
import com.fidluc.moneymanager.feature.investments.InvestmentsScreen
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.feature.ledger.AddTransactionScreen
import com.fidluc.moneymanager.feature.ledger.AddTransactionViewModel
import com.fidluc.moneymanager.feature.ledger.CreateRecurringTransactionScreen
import com.fidluc.moneymanager.feature.ledger.LedgerScreen
import com.fidluc.moneymanager.feature.ledger.LedgerViewModel
import com.fidluc.moneymanager.feature.ledger.ScheduledRulesScreen
import com.fidluc.moneymanager.feature.ledger.ScheduledRulesViewModel
import com.fidluc.moneymanager.feature.ledger.TransactionDetailScreen
import com.fidluc.moneymanager.feature.ledger.TransactionDetailViewModel
import com.fidluc.moneymanager.feature.onboarding.OnboardingScreen
import com.fidluc.moneymanager.feature.portability.DataPortabilityScreen
import com.fidluc.moneymanager.feature.portability.DataPortabilityViewModel
import com.fidluc.moneymanager.feature.settings.SettingsScreen
import com.fidluc.moneymanager.feature.settings.SettingsViewModel
import com.fidluc.moneymanager.feature.templates.CreateTemplateScreen
import com.fidluc.moneymanager.feature.templates.CreateTemplateViewModel
import com.fidluc.moneymanager.feature.templates.SavedTemplatesScreen
import com.fidluc.moneymanager.feature.templates.SavedTemplatesViewModel
import com.fidluc.moneymanager.ui.navigation.AppBottomNavBar
import com.fidluc.moneymanager.ui.navigation.AppRoutes
import com.fidluc.moneymanager.ui.security.BiometricLockOverlay
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme

/**
 * Root Application Composable with Type-Safe Jetpack Compose Navigation,
 * Single Root Scaffold, AppBottomNavBar, and BiometricLockOverlay.
 */
@Composable
fun App(
    isLocked: Boolean = false,
    onUnlockRequested: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = context.applicationContext as MoneyManagerApplication

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val isOnboardingCompleted by app.appConfigDataStore.isOnboardingCompletedFlow
        .collectAsStateWithLifecycle(initialValue = null)

    val systemDark = isSystemInDarkTheme()
    val isDarkTheme by app.appSettingsDataStore.darkThemeFlow
        .collectAsStateWithLifecycle(initialValue = systemDark)

    val privacyMode by app.appSettingsDataStore.privacyModeFlow
        .collectAsStateWithLifecycle(initialValue = PrivacyScalerMode.NORMAL)

    val currencySymbol by app.appSettingsDataStore.currencySymbolFlow
        .collectAsStateWithLifecycle(initialValue = "₹")

    val dateFormat by app.appSettingsDataStore.dateFormatFlow
        .collectAsStateWithLifecycle(initialValue = "EEE, dd MMM yyyy")

    val privacyFormatter = remember(privacyMode, currencySymbol) {
        FinancialPrivacyFormatter(
            mode = privacyMode,
            currencySymbol = currencySymbol
        )
    }

    MoneyManagerTheme(
        darkTheme = isDarkTheme,
        privacyFormatter = privacyFormatter,
        dateFormat = dateFormat,
        currencySymbol = currencySymbol
    ) {
        if (isOnboardingCompleted == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
            return@MoneyManagerTheme
        }

        // Show bottom navigation bar only on top-level routes
        val isTopLevelRoute = currentDestination?.let { dest ->
            (dest.hasRoute<AppRoutes.LedgerRoute>() ||
                dest.hasRoute<AppRoutes.EnvelopesRoute>() ||
                dest.hasRoute<AppRoutes.AccountCategoryHubRoute>() ||
                dest.hasRoute<AppRoutes.InvestmentsRoute>() ||
                dest.hasRoute<AppRoutes.SettingsRoute>() ||
                dest.hasRoute<AppRoutes.DashboardRoute>()) &&
                !dest.hasRoute<AppRoutes.OnboardingRoute>() &&
                !dest.hasRoute<AppRoutes.AddTransactionRoute>() &&
                !dest.hasRoute<AppRoutes.TransactionDetailRoute>() &&
                !dest.hasRoute<AppRoutes.CreateAccountRoute>() &&
                !dest.hasRoute<AppRoutes.CreateCategoryRoute>() &&
                !dest.hasRoute<AppRoutes.CreateEnvelopeRoute>() &&
                !dest.hasRoute<AppRoutes.CreateGoalRoute>() &&
                !dest.hasRoute<AppRoutes.CreateRecurringTransactionRoute>() &&
                !dest.hasRoute<AppRoutes.ScheduledRulesRoute>() &&
                !dest.hasRoute<AppRoutes.AccountDetailRoute>() &&
                !dest.hasRoute<AppRoutes.CategoryDetailRoute>() &&
                !dest.hasRoute<AppRoutes.CalculatorRoute>() &&
                !dest.hasRoute<AppRoutes.DebtLoanRoute>() &&
                !dest.hasRoute<AppRoutes.SavedTemplatesRoute>() &&
                !dest.hasRoute<AppRoutes.CreateTemplateRoute>() &&
                    !dest.hasRoute<AppRoutes.DataPortabilityRoute>() &&
                    !dest.hasRoute<AppRoutes.EnvelopeDetailRoute>() &&
                    !dest.hasRoute<AppRoutes.EnvelopeRulesRoute>() &&
                    !dest.hasRoute<AppRoutes.CreateEnvelopeRuleRoute>()
        } ?: false

        val startDestination: AppRoutes = if (isOnboardingCompleted == true) {
            AppRoutes.LedgerRoute
        } else {
            AppRoutes.OnboardingRoute
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (isTopLevelRoute) {
                        AppBottomNavBar(navController = navController)
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    modifier = Modifier.fillMaxSize()
                ) {
                    // 0. Onboarding Walkthrough
                    composable<AppRoutes.OnboardingRoute> {
                        val scope = rememberCoroutineScope()
                        OnboardingScreen(
                            onFinish = {
                                scope.launch {
                                    app.appConfigDataStore.setOnboardingCompleted(true)
                                }
                                navController.navigate(AppRoutes.LedgerRoute) {
                                    popUpTo<AppRoutes.OnboardingRoute> { inclusive = true }
                                }
                            }
                        )
                    }
                    // 1. Dashboard
                    composable<AppRoutes.DashboardRoute> {
                        val dashboardViewModel: StatsViewModel = viewModel(
                            factory = StatsViewModel.Factory(
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository,
                                appSettingsDataStore = app.appSettingsDataStore,
                                biometricSecurityManager = app.biometricSecurityManager
                            )
                        )
                        DashboardScreen(
                            viewModel = dashboardViewModel,
                            onNavigateToAddTransaction = { type ->
                                navController.navigate(AppRoutes.AddTransactionRoute(transactionType = type))
                            },
                            onNavigateToTransactionDetail = { journalId ->
                                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
                            },
                            onNavigateToCategoryHub = {
                                navController.navigate(AppRoutes.AccountCategoryHubRoute)
                            },
                            onNavigateToCreateAccount = {
                                navController.navigate(AppRoutes.CreateAccountRoute)
                            },
                            contentPadding = innerPadding
                        )
                    }

                    // 2. Ledger (Transaction Journal)
                    composable<AppRoutes.LedgerRoute> {
                        val ledgerViewModel: LedgerViewModel = viewModel(
                            factory = LedgerViewModel.Factory(
                                transactionRepository = app.transactionRepository,
                                accountRepository = app.accountRepository
                            )
                        )
                        LedgerScreen(
                            viewModel = ledgerViewModel,
                            onNavigateToAddTransaction = { timestamp ->
                                navController.navigate(
                                    AppRoutes.AddTransactionRoute(
                                        transactionType = "EXPENSE",
                                        prefilledTimestamp = timestamp
                                    )
                                )
                            },
                            onNavigateToTransactionDetail = { journalId ->
                                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
                            },
                            onNavigateToCreateRecurring = {
                                navController.navigate(AppRoutes.CreateRecurringTransactionRoute)
                            },
                            contentPadding = innerPadding
                        )
                    }

                    // 3. Virtual Envelopes
                    composable<AppRoutes.EnvelopesRoute> {
                        val envelopesViewModel: EnvelopesViewModel = viewModel(
                            factory = EnvelopesViewModel.Factory(
                                envelopeRepository = app.envelopeRepository,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                appSettingsDataStore = app.appSettingsDataStore
                            )
                        )
                        EnvelopesScreen(
                            viewModel = envelopesViewModel,
                            contentPadding = innerPadding,
                            onNavigateToEnvelopeDetail = { envelopeId ->
                                navController.navigate(AppRoutes.EnvelopeDetailRoute(envelopeId))
                            },
                            onNavigateToEnvelopeRules = {
                                navController.navigate(AppRoutes.EnvelopeRulesRoute)
                            }
                        )
                    }

                    // 4. Investments Portfolio
                    composable<AppRoutes.InvestmentsRoute> {
                        val investmentsViewModel: InvestmentsViewModel = viewModel(
                            factory = InvestmentsViewModel.Factory(
                                investmentRepository = app.investmentRepository,
                                assetRepository = app.assetRepository,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository
                            )
                        )
                        InvestmentsScreen(
                            viewModel = investmentsViewModel,
                            onNavigateToAddMaintenance = { assetId ->
                                navController.navigate(
                                    AppRoutes.AddTransactionRoute(
                                        transactionType = "EXPENSE",
                                        prefilledAssetId = assetId
                                    )
                                )
                            },
                            onNavigateToTransactionDetail = { journalId ->
                                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
                            },
                            onNavigateToAccountDetail = { accountId ->
                                navController.navigate(AppRoutes.AccountDetailRoute(accountId))
                            },
                            onNavigateToAddAsset = {
                                navController.navigate(AppRoutes.AddCapitalizedAssetRoute)
                            },
                            onNavigateToAddSecurity = {
                                navController.navigate(AppRoutes.AddSecurityPositionRoute)
                            },
                            onNavigateToDebtLoan = {
                                navController.navigate(AppRoutes.DebtLoanRoute)
                            },
                            contentPadding = innerPadding
                        )
                    }

                    // 5. Settings
                    composable<AppRoutes.SettingsRoute> {
                        val settingsViewModel: SettingsViewModel = viewModel(
                            factory = SettingsViewModel.Factory(
                                appSettingsDataStore = app.appSettingsDataStore,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                database = app.database,
                                envelopeRepository = app.envelopeRepository,
                                biometricAuthManager = app.biometricAuthManager
                            )
                        )
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onNavigateToOnboarding = {
                                navController.navigate(AppRoutes.OnboardingRoute)
                            },
                            onNavigateToScheduledRules = {
                                navController.navigate(AppRoutes.ScheduledRulesRoute)
                            },
                            onNavigateToSavedTemplates = {
                                navController.navigate(AppRoutes.SavedTemplatesRoute)
                            },
                            onNavigateToDataPortability = {
                                navController.navigate(AppRoutes.DataPortabilityRoute)
                            },
                            onNavigateToDebtLoans = {
                                navController.navigate(AppRoutes.DebtLoanRoute)
                            },
                            onNavigateToEnvelopeRules = {
                                navController.navigate(AppRoutes.EnvelopeRulesRoute)
                            }
                        )
                    }

                    // Full-Screen Creation Route: Add Transaction
                    composable<AppRoutes.AddTransactionRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.AddTransactionRoute>()
                        val calcResult by backStackEntry.savedStateHandle.getStateFlow<Double?>("calculator_result", null).collectAsStateWithLifecycle()
                        val addTxViewModel: AddTransactionViewModel = viewModel(
                            factory = AddTransactionViewModel.Factory(
                                transactionRepository = app.transactionRepository,
                                accountRepository = app.accountRepository,
                                envelopeRepository = app.envelopeRepository,
                                assetRepository = app.assetRepository,
                                bookmarkRepository = app.transactionBookmarkRepository
                            )
                        )
                        AddTransactionScreen(
                            initialType = route.transactionType,
                            prefilledAssetId = route.prefilledAssetId,
                            prefilledTimestamp = route.prefilledTimestamp,
                            prefillJournalId = route.prefillJournalId,
                            viewModel = addTxViewModel,
                            calculatorResult = calcResult,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToCalculator = { currentAmount ->
                                navController.navigate(AppRoutes.CalculatorRoute(initialExpression = currentAmount))
                            }
                        )
                    }

                    // Full-Screen Detail Route: Transaction Details (Zero Popup Alerts)
                    composable<AppRoutes.TransactionDetailRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.TransactionDetailRoute>()
                        val detailViewModel: TransactionDetailViewModel = viewModel(
                            factory = TransactionDetailViewModel.Factory(
                                journalId = route.journalId,
                                transactionRepository = app.transactionRepository,
                                accountRepository = app.accountRepository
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
                            onSaveAsTemplate = { journalId ->
                                navController.navigate(AppRoutes.CreateTemplateRoute(prefillJournalId = journalId))
                            }
                        )
                    }

                    // Full-Screen Route: Accounts, Categories & Envelopes Hub
                    composable<AppRoutes.AccountCategoryHubRoute> {
                        val hubViewModel: AccountCategoryHubViewModel = viewModel(
                            factory = AccountCategoryHubViewModel.Factory(
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository,
                                appSettingsDataStore = app.appSettingsDataStore
                            )
                        )
                        AccountCategoryHubScreen(
                            viewModel = hubViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToFilteredLedger = { accountId ->
                                navController.navigate(AppRoutes.AccountDetailRoute(accountId))
                            },
                            onNavigateToAccountDetail = { accountId ->
                                navController.navigate(AppRoutes.AccountDetailRoute(accountId))
                            },
                            onNavigateToCategoryDetail = { categoryId ->
                                navController.navigate(AppRoutes.CategoryDetailRoute(categoryId))
                            },
                            onNavigateToCreateAccount = {
                                navController.navigate(AppRoutes.CreateAccountRoute())
                            },
                            onNavigateToCreateCategory = { parentId ->
                                navController.navigate(AppRoutes.CreateCategoryRoute(parentId = parentId))
                            },
                            onNavigateToCreateEnvelope = {
                                navController.navigate(AppRoutes.CreateEnvelopeRoute())
                            },
                            onNavigateToEditAccount = { accountId ->
                                navController.navigate(AppRoutes.CreateAccountRoute(accountId = accountId))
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
                                navController.navigate(AppRoutes.EnvelopeRulesRoute)
                            },
                            onNavigateToCreateGoal = {
                                navController.navigate(AppRoutes.CreateGoalRoute)
                            },
                            onNavigateToDebtLoans = {
                                navController.navigate(AppRoutes.DebtLoanRoute)
                            },
                            onNavigateToTransfer = {
                                navController.navigate(AppRoutes.AddTransactionRoute(transactionType = "TRANSFER"))
                            },
                            showBackButton = false,
                            contentPadding = innerPadding
                        )
                    }

                    // Full-Screen Creation Route: Create / Edit Account
                    composable<AppRoutes.CreateAccountRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.CreateAccountRoute>()
                        val hubViewModel: AccountCategoryHubViewModel = viewModel(
                            factory = AccountCategoryHubViewModel.Factory(
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository,
                                appSettingsDataStore = app.appSettingsDataStore
                            )
                        )
                        CreateAccountScreen(
                            accountId = route.accountId,
                            viewModel = hubViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToCreateAsset = {
                                navController.navigate(AppRoutes.AddCapitalizedAssetRoute)
                            }
                        )
                    }

                    // Full-Screen Creation Route: Create Category / Sub-Category
                    composable<AppRoutes.CreateCategoryRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.CreateCategoryRoute>()
                        val hubViewModel: AccountCategoryHubViewModel = viewModel(
                            factory = AccountCategoryHubViewModel.Factory(
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository,
                                appSettingsDataStore = app.appSettingsDataStore
                            )
                        )
                        CreateCategoryScreen(
                            parentId = route.parentId,
                            categoryId = route.categoryId,
                            viewModel = hubViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Creation Route: Create Envelope
                    composable<AppRoutes.CreateEnvelopeRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.CreateEnvelopeRoute>()
                        val hubViewModel: AccountCategoryHubViewModel = viewModel(
                            factory = AccountCategoryHubViewModel.Factory(
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository,
                                appSettingsDataStore = app.appSettingsDataStore
                            )
                        )
                        CreateEnvelopeScreen(
                            envelopeId = route.envelopeId,
                            viewModel = hubViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Route: Envelope Detail / Drilldown Movement Ledger
                    composable<AppRoutes.EnvelopeDetailRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.EnvelopeDetailRoute>()
                        val detailViewModel: EnvelopeDetailViewModel = viewModel(
                            factory = EnvelopeDetailViewModel.Factory(
                                envelopeId = route.envelopeId,
                                envelopeRepository = app.envelopeRepository
                            )
                        )
                        EnvelopeDetailScreen(
                            viewModel = detailViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToEditEnvelope = { envId ->
                                navController.navigate(AppRoutes.CreateEnvelopeRoute(envelopeId = envId))
                            }
                        )
                    }

                    // Full-Screen Route: Envelope Allocation Rules Management
                    composable<AppRoutes.EnvelopeRulesRoute> {
                        val rulesViewModel: EnvelopeRulesViewModel = viewModel(
                            factory = EnvelopeRulesViewModel.Factory(
                                envelopeRepository = app.envelopeRepository,
                                accountRepository = app.accountRepository
                            )
                        )
                        EnvelopeRulesScreen(
                            viewModel = rulesViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToCreateRule = { categoryId, ruleId ->
                                navController.navigate(
                                    AppRoutes.CreateEnvelopeRuleRoute(
                                        categoryId = categoryId,
                                        ruleId = ruleId
                                    )
                                )
                            }
                        )
                    }

                    // Full-Screen Route: Create / Edit Envelope Allocation Rule
                    composable<AppRoutes.CreateEnvelopeRuleRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.CreateEnvelopeRuleRoute>()
                        val createRuleViewModel: CreateEnvelopeRuleViewModel = viewModel(
                            factory = CreateEnvelopeRuleViewModel.Factory(
                                initialCategoryId = route.categoryId,
                                initialRuleId = route.ruleId,
                                envelopeRepository = app.envelopeRepository,
                                accountRepository = app.accountRepository
                            )
                        )
                        CreateEnvelopeRuleScreen(
                            viewModel = createRuleViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Creation Route: Create Financial Goal
                    composable<AppRoutes.CreateGoalRoute> {
                        CreateGoalScreen(
                            onConfirm = { name, targetAmount ->
                                // Save goal
                            },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Creation Route: Create Recurring Task
                    composable<AppRoutes.CreateRecurringTransactionRoute> {
                        CreateRecurringTransactionScreen(
                            onConfirm = { title, amount, frequency, autoPost ->
                                // Save recurring task
                            },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Route: Scheduled Rules List
                    composable<AppRoutes.ScheduledRulesRoute> {
                        val scheduledViewModel: ScheduledRulesViewModel = viewModel(
                            factory = ScheduledRulesViewModel.Factory(
                                recurringRepo = app.recurringTransactionRepository,
                                accountRepo = app.accountRepository,
                                appSettingsDataStore = app.appSettingsDataStore
                            )
                        )
                        ScheduledRulesScreen(
                            viewModel = scheduledViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToCreateRule = { navController.navigate(AppRoutes.CreateRecurringTransactionRoute) }
                        )
                    }

                    // Full-Screen Calculator Route
                    composable<AppRoutes.CalculatorRoute> { backStackEntry ->
                        val calcRoute = backStackEntry.toRoute<AppRoutes.CalculatorRoute>()
                        CalculatorScreen(
                            initialExpression = calcRoute.initialExpression,
                            onConfirmResult = { result ->
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set("calculator_result", result)
                                navController.popBackStack()
                            },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Route: Personal Lending & Debts Hub
                    composable<AppRoutes.DebtLoanRoute> {
                        val debtViewModel: DebtLoanViewModel = viewModel(
                            factory = DebtLoanViewModel.Factory(
                                debtLoanRepository = app.debtLoanRepository,
                                accountRepository = app.accountRepository
                            )
                        )
                        DebtLoanScreen(
                            viewModel = debtViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Route: Saved Templates Management & 1-Tap Booking
                    composable<AppRoutes.SavedTemplatesRoute> {
                        val templatesViewModel: SavedTemplatesViewModel = viewModel(
                            factory = SavedTemplatesViewModel.provideFactory(
                                bookmarkRepository = app.transactionBookmarkRepository,
                                accountRepository = app.accountRepository,
                                envelopeRepository = app.envelopeRepository
                            )
                        )
                        SavedTemplatesScreen(
                            viewModel = templatesViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToCreateTemplate = { navController.navigate(AppRoutes.CreateTemplateRoute()) },
                            onNavigateToEditTemplate = { id -> navController.navigate(AppRoutes.CreateTemplateRoute(templateId = id)) }
                        )
                    }

                    // Full-Screen Creation/Edit Route: Create or Edit Template
                    composable<AppRoutes.CreateTemplateRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.CreateTemplateRoute>()
                        val createTemplateViewModel: CreateTemplateViewModel = viewModel(
                            factory = CreateTemplateViewModel.provideFactory(
                                templateId = route.templateId,
                                prefillJournalId = route.prefillJournalId,
                                bookmarkRepository = app.transactionBookmarkRepository,
                                accountRepository = app.accountRepository,
                                envelopeRepository = app.envelopeRepository,
                                ledgerDao = app.database.ledgerDao()
                            )
                        )
                        CreateTemplateScreen(
                            viewModel = createTemplateViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Route: Data Portability Hub
                    composable<AppRoutes.DataPortabilityRoute> {
                        val portabilityViewModel: DataPortabilityViewModel = viewModel(
                            factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    return DataPortabilityViewModel(
                                        dataPortabilityRepository = app.dataPortabilityRepository,
                                        accountRepository = app.accountRepository,
                                        transactionRepository = app.transactionRepository,
                                        appSettingsDataStore = app.appSettingsDataStore
                                    ) as T
                                }
                            }
                        )
                        DataPortabilityScreen(
                            viewModel = portabilityViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Route: Account Detail
                    composable<AppRoutes.AccountDetailRoute> { backStackEntry ->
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
                                navController.navigate(AppRoutes.CreateAccountRoute(accountId = accountId))
                            },
                            onNavigateToCreateAsset = {
                                navController.navigate(AppRoutes.AddCapitalizedAssetRoute)
                            }
                        )
                    }

                    // Full-Screen Route: Category Detail
                    composable<AppRoutes.CategoryDetailRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.CategoryDetailRoute>()
                        val categoryDetailViewModel: CategoryDetailViewModel = viewModel(
                            factory = CategoryDetailViewModel.Factory(
                                categoryId = route.categoryId,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository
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
                            onNavigateToCategoryDetail = { subId ->
                                navController.navigate(AppRoutes.CategoryDetailRoute(subId))
                            },
                            onNavigateToCreateSubcategory = { parentId ->
                                navController.navigate(AppRoutes.CreateCategoryRoute(parentId = parentId))
                            }
                        )
                    }

                    // Full-Screen Creation Route: Capitalize Physical Asset
                    composable<AppRoutes.AddCapitalizedAssetRoute> {
                        val investmentsViewModel: InvestmentsViewModel = viewModel(
                            factory = InvestmentsViewModel.Factory(
                                investmentRepository = app.investmentRepository,
                                assetRepository = app.assetRepository,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository
                            )
                        )
                        val auxState by investmentsViewModel.auxiliaryUiState.collectAsStateWithLifecycle()
                        AddCapitalizedAssetScreen(
                            bankAccounts = auxState.bankAccounts,
                            loanAccounts = auxState.loanAccounts,
                            envelopes = auxState.envelopes,
                            onConfirm = { name, category, baseCost, frictional, months, salvage, quantity, unit, purity, includeInNetWorth, reserveEnvelopeId, isOpeningBalance, downPayment, downPaymentAccId, financed, loanAccId, loanName ->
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
                                    loanCounterpartyName = loanName
                                )
                                navController.popBackStack()
                            },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Creation Route: Add Security Position
                    composable<AppRoutes.AddSecurityPositionRoute> {
                        val investmentsViewModel: InvestmentsViewModel = viewModel(
                            factory = InvestmentsViewModel.Factory(
                                investmentRepository = app.investmentRepository,
                                assetRepository = app.assetRepository,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository
                            )
                        )
                        val auxState by investmentsViewModel.auxiliaryUiState.collectAsStateWithLifecycle()
                        AddSecurityPositionScreen(
                            brokerageAccounts = auxState.brokerageAccounts,
                            onCreateBrokerageAccount = { name ->
                                investmentsViewModel.createDefaultBrokerageAccount(name)
                            },
                            viewModel = investmentsViewModel,
                            onConfirm = { symbol, name, type, intent, qty, buyPrice, currPrice, brokerAccId, fee, taxes, isOpeningBalance ->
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
                                    isOpeningBalance = isOpeningBalance
                                )
                                navController.popBackStack()
                            },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }
            }

            // Full-screen biometric security barrier overlay
            if (isLocked) {
                BiometricLockOverlay(
                    onUnlockRequested = onUnlockRequested
                )
            }
        }
    }
}

@Composable
fun PlaceholderScreen(title: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$title Coming Soon",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
