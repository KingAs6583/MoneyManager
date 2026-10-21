package com.fidluc.moneymanager.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
import com.fidluc.moneymanager.feature.dashboard.AccountCategoryHubScreen
import com.fidluc.moneymanager.feature.dashboard.AccountCategoryHubViewModel
import com.fidluc.moneymanager.feature.dashboard.CreateAccountScreen
import com.fidluc.moneymanager.feature.dashboard.CreateCategoryScreen
import com.fidluc.moneymanager.feature.dashboard.CreateEnvelopeScreen
import com.fidluc.moneymanager.feature.dashboard.DashboardScreen
import com.fidluc.moneymanager.feature.dashboard.DashboardViewModel
import com.fidluc.moneymanager.feature.envelopes.CreateGoalScreen
import com.fidluc.moneymanager.feature.ledger.AddTransactionScreen
import com.fidluc.moneymanager.feature.ledger.AddTransactionViewModel
import com.fidluc.moneymanager.feature.ledger.CreateRecurringTransactionScreen
import com.fidluc.moneymanager.feature.ledger.TransactionDetailScreen
import com.fidluc.moneymanager.feature.ledger.TransactionDetailViewModel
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

    val isDarkTheme = androidx.compose.foundation.isSystemInDarkTheme()

    MoneyManagerTheme(darkTheme = isDarkTheme) {
        if (isOnboardingCompleted == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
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
                !dest.hasRoute<AppRoutes.DataPortabilityRoute>()
        } ?: false

        val startDestination: AppRoutes = if (isOnboardingCompleted == true) {
            AppRoutes.LedgerRoute
        } else {
            AppRoutes.OnboardingRoute
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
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
                        com.fidluc.moneymanager.feature.onboarding.OnboardingScreen(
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
                        val dashboardViewModel: DashboardViewModel = viewModel(
                            factory = DashboardViewModel.Factory(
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
                        val ledgerViewModel: com.fidluc.moneymanager.feature.ledger.LedgerViewModel = viewModel(
                            factory = com.fidluc.moneymanager.feature.ledger.LedgerViewModel.Factory(
                                transactionRepository = app.transactionRepository,
                                accountRepository = app.accountRepository
                            )
                        )
                        com.fidluc.moneymanager.feature.ledger.LedgerScreen(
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
                        val envelopesViewModel: com.fidluc.moneymanager.feature.envelopes.EnvelopesViewModel = viewModel(
                            factory = com.fidluc.moneymanager.feature.envelopes.EnvelopesViewModel.Factory(
                                envelopeRepository = app.envelopeRepository,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                appSettingsDataStore = app.appSettingsDataStore
                            )
                        )
                        com.fidluc.moneymanager.feature.envelopes.EnvelopesScreen(
                            viewModel = envelopesViewModel,
                            contentPadding = innerPadding
                        )
                    }

                    // 4. Investments Portfolio
                    composable<AppRoutes.InvestmentsRoute> {
                        val investmentsViewModel: com.fidluc.moneymanager.feature.investments.InvestmentsViewModel = viewModel(
                            factory = com.fidluc.moneymanager.feature.investments.InvestmentsViewModel.Factory(
                                investmentRepository = app.investmentRepository,
                                assetRepository = app.assetRepository,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository
                            )
                        )
                        com.fidluc.moneymanager.feature.investments.InvestmentsScreen(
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
                            contentPadding = innerPadding
                        )
                    }

                    // 5. Settings
                    composable<AppRoutes.SettingsRoute> {
                        val settingsViewModel: com.fidluc.moneymanager.feature.settings.SettingsViewModel = viewModel(
                            factory = com.fidluc.moneymanager.feature.settings.SettingsViewModel.Factory(
                                appSettingsDataStore = app.appSettingsDataStore,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                database = app.database,
                                biometricAuthManager = app.biometricAuthManager
                            )
                        )
                        com.fidluc.moneymanager.feature.settings.SettingsScreen(
                            viewModel = settingsViewModel,
                            contentPadding = innerPadding,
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
                                navController.navigate(AppRoutes.CreateEnvelopeRoute)
                            },
                            onNavigateToCreateGoal = {
                                navController.navigate(AppRoutes.CreateGoalRoute)
                            },
                            onNavigateToDebtLoans = {
                                navController.navigate(AppRoutes.DebtLoanRoute)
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
                            onNavigateBack = { navController.popBackStack() }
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
                                appSettingsDataStore =app.appSettingsDataStore
                            )
                        )
                        CreateCategoryScreen(
                            parentId = route.parentId,
                            viewModel = hubViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Creation Route: Create Envelope
                    composable<AppRoutes.CreateEnvelopeRoute> {
                        val hubViewModel: AccountCategoryHubViewModel = viewModel(
                            factory = AccountCategoryHubViewModel.Factory(
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository,
                                appSettingsDataStore = app.appSettingsDataStore
                            )
                        )
                        CreateEnvelopeScreen(
                            viewModel = hubViewModel,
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
                        val scheduledViewModel: com.fidluc.moneymanager.feature.ledger.ScheduledRulesViewModel = viewModel(
                            factory = com.fidluc.moneymanager.feature.ledger.ScheduledRulesViewModel.Factory(
                                recurringRepo = app.recurringTransactionRepository,
                                accountRepo = app.accountRepository,
                                appSettingsDataStore = app.appSettingsDataStore
                            )
                        )
                        com.fidluc.moneymanager.feature.ledger.ScheduledRulesScreen(
                            viewModel = scheduledViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToCreateRule = { navController.navigate(AppRoutes.CreateRecurringTransactionRoute) }
                        )
                    }

                    // Full-Screen Calculator Route
                    composable<AppRoutes.CalculatorRoute> { backStackEntry ->
                        val calcRoute = backStackEntry.toRoute<AppRoutes.CalculatorRoute>()
                        com.fidluc.moneymanager.feature.calculator.CalculatorScreen(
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
                        val debtViewModel: com.fidluc.moneymanager.feature.debts.DebtLoanViewModel = viewModel(
                            factory = com.fidluc.moneymanager.feature.debts.DebtLoanViewModel.Factory(
                                debtLoanRepository = app.debtLoanRepository,
                                accountRepository = app.accountRepository
                            )
                        )
                        com.fidluc.moneymanager.feature.debts.DebtLoanScreen(
                            viewModel = debtViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Route: Saved Templates Management & 1-Tap Booking
                    composable<AppRoutes.SavedTemplatesRoute> {
                        val templatesViewModel: com.fidluc.moneymanager.feature.templates.SavedTemplatesViewModel = viewModel(
                            factory = com.fidluc.moneymanager.feature.templates.SavedTemplatesViewModel.provideFactory(
                                bookmarkRepository = app.transactionBookmarkRepository,
                                accountRepository = app.accountRepository,
                                envelopeRepository = app.envelopeRepository
                            )
                        )
                        com.fidluc.moneymanager.feature.templates.SavedTemplatesScreen(
                            viewModel = templatesViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToCreateTemplate = { navController.navigate(AppRoutes.CreateTemplateRoute()) },
                            onNavigateToEditTemplate = { id -> navController.navigate(AppRoutes.CreateTemplateRoute(templateId = id)) }
                        )
                    }

                    // Full-Screen Creation/Edit Route: Create or Edit Template
                    composable<AppRoutes.CreateTemplateRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.CreateTemplateRoute>()
                        val createTemplateViewModel: com.fidluc.moneymanager.feature.templates.CreateTemplateViewModel = viewModel(
                            factory = com.fidluc.moneymanager.feature.templates.CreateTemplateViewModel.provideFactory(
                                templateId = route.templateId,
                                prefillJournalId = route.prefillJournalId,
                                bookmarkRepository = app.transactionBookmarkRepository,
                                accountRepository = app.accountRepository,
                                envelopeRepository = app.envelopeRepository,
                                ledgerDao = app.database.ledgerDao()
                            )
                        )
                        com.fidluc.moneymanager.feature.templates.CreateTemplateScreen(
                            viewModel = createTemplateViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Route: Data Portability Hub
                    composable<AppRoutes.DataPortabilityRoute> {
                        val portabilityViewModel: com.fidluc.moneymanager.feature.portability.DataPortabilityViewModel = viewModel(
                            factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                                    return com.fidluc.moneymanager.feature.portability.DataPortabilityViewModel(
                                        dataPortabilityRepository = app.dataPortabilityRepository,
                                        accountRepository = app.accountRepository,
                                        transactionRepository = app.transactionRepository,
                                        appSettingsDataStore = app.appSettingsDataStore
                                    ) as T
                                }
                            }
                        )
                        com.fidluc.moneymanager.feature.portability.DataPortabilityScreen(
                            viewModel = portabilityViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Full-Screen Route: Account Detail
                    composable<AppRoutes.AccountDetailRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.AccountDetailRoute>()
                        val accountDetailViewModel: com.fidluc.moneymanager.feature.dashboard.AccountDetailViewModel = viewModel(
                            factory = com.fidluc.moneymanager.feature.dashboard.AccountDetailViewModel.Factory(
                                accountId = route.accountId,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository
                            )
                        )
                        com.fidluc.moneymanager.feature.dashboard.AccountDetailScreen(
                            viewModel = accountDetailViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToTransactionDetail = { journalId ->
                                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
                            }
                        )
                    }

                    // Full-Screen Route: Category Detail
                    composable<AppRoutes.CategoryDetailRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AppRoutes.CategoryDetailRoute>()
                        val categoryDetailViewModel: com.fidluc.moneymanager.feature.dashboard.CategoryDetailViewModel = viewModel(
                            factory = com.fidluc.moneymanager.feature.dashboard.CategoryDetailViewModel.Factory(
                                categoryId = route.categoryId,
                                accountRepository = app.accountRepository,
                                transactionRepository = app.transactionRepository,
                                envelopeRepository = app.envelopeRepository
                            )
                        )
                        com.fidluc.moneymanager.feature.dashboard.CategoryDetailScreen(
                            viewModel = categoryDetailViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToTransactionDetail = { journalId ->
                                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
                            }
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
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Text(
            text = "$title Coming Soon",
            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
