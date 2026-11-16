package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.onboarding.OnboardingScreen
import com.fidluc.moneymanager.ui.navigation.AppRoutes
import kotlinx.coroutines.launch

/**
 * Navigation graph extension for Onboarding flow.
 */
fun NavGraphBuilder.onboardingNavGraph(
    navController: NavController,
    app: MoneyManagerApplication
) {
    composable<AppRoutes.OnboardingRoute> {
        val scope = rememberCoroutineScope()
        OnboardingScreen(
            onFinish = {
                navController.navigate(AppRoutes.LedgerRoute) {
                    popUpTo<AppRoutes.OnboardingRoute> { inclusive = true }
                }
                scope.launch {
                    app.appConfigDataStore.setOnboardingCompleted(true)
                    app.achievementEngine.evaluateDailyStreak()
                    app.achievementEngine.evaluateFinancialMilestones()
                }
            },
            onCompleteSetup = { currencySymbol, bankName, bankBalance, cashBalance, enableBiometrics ->
                navController.navigate(AppRoutes.LedgerRoute) {
                    popUpTo<AppRoutes.OnboardingRoute> { inclusive = true }
                }
                scope.launch {
                    if (currencySymbol.isNotBlank()) {
                        app.appSettingsDataStore.setCurrencySymbol(currencySymbol)
                    }
                    if (enableBiometrics) {
                        app.appSettingsDataStore.setBiometricLockEnabled(true)
                    }
                    if (bankName.isNotBlank() && bankName != "Primary Bank Account") {
                        val existingBank = app.accountRepository.getAccountById(10)
                        if (existingBank != null) {
                            app.accountRepository.updateAccount(existingBank.copy(name = bankName.trim()))
                        }
                    }
                    if (bankBalance > 0.0) {
                        val bankAccount = app.accountRepository.getAccountById(10)
                        val resolvedBankName =
                            bankAccount?.name ?: bankName.ifBlank { "Primary Bank Account" }
                        app.transactionRepository.setOrUpdateOpeningBalance(
                            accountId = 10,
                            amount = bankBalance,
                            openingEquityAccountId = 1,
                            accountName = resolvedBankName,
                            accountType = AccountType.ASSET
                        )
                    }
                    if (cashBalance > 0.0) {
                        val cashAccount = app.accountRepository.getAccountById(7)
                        val resolvedCashName = cashAccount?.name ?: "Cash Wallet"
                        app.transactionRepository.setOrUpdateOpeningBalance(
                            accountId = 7,
                            amount = cashBalance,
                            openingEquityAccountId = 1,
                            accountName = resolvedCashName,
                            accountType = AccountType.ASSET
                        )
                    }
                    app.appConfigDataStore.setOnboardingCompleted(true)
                    app.achievementEngine.evaluateDailyStreak()
                    app.achievementEngine.evaluateFinancialMilestones()
                }
            }
        )
    }
}
