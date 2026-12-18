package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.security.BiometricStatus
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.onboarding.OnboardingScreen
import com.fidluc.moneymanager.ui.navigation.AppRoutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
            onNavigateToDriveRestore = {
                navController.navigate(AppRoutes.DataPortabilityRoute)
            },
            onRestoreLocalBackup = { treeUri, backupUri, password ->
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        UserWorkspaceFolders.ensureWorkspaceSubfolders(app, treeUri)
                        val displayPath = UserWorkspaceFolders.extractDisplayPath(treeUri)
                        app.appSettingsDataStore.setUserWorkspaceFolder(
                            treeUri.toString(),
                            displayPath
                        )
                        app.contentResolver.openInputStream(backupUri)?.use { stream ->
                            app.dataPortabilityRepository.restoreDatabaseFromStream(
                                app,
                                stream,
                                password
                            )
                        }
                    }
                    if (result?.isSuccess == true) {
                        app.appConfigDataStore.setOnboardingCompleted(true)
                        val launchIntent =
                            app.packageManager.getLaunchIntentForPackage(app.packageName)
                        if (launchIntent != null) {
                            val restartIntent =
                                android.content.Intent.makeRestartActivityTask(launchIntent.component)
                            restartIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            app.startActivity(restartIntent)
                            Runtime.getRuntime().exit(0)
                        }
                    }
                }
            },
            onFinish = {
                scope.launch {
                    val detectedSymbol = LocaleCurrencyHelper.getDefaultCurrencySymbol()
                    val detectedCode = LocaleCurrencyHelper.getDefaultCurrencyCode()
                    app.appSettingsDataStore.setCurrencySymbol(detectedSymbol)
                    app.database.openHelper.writableDatabase.execSQL(
                        "UPDATE accounts SET currency = ?",
                        arrayOf(detectedCode)
                    )
                    app.appConfigDataStore.setOnboardingCompleted(true)
                    navController.navigate(AppRoutes.LedgerRoute) {
                        popUpTo<AppRoutes.OnboardingRoute> { inclusive = true }
                    }
                }
            },
            onCompleteSetup = { currencySymbol, bankAccountName, bankBalance, cashBalance, enableBiometrics ->
                scope.launch {
                    val resolvedSymbol =
                        currencySymbol.ifBlank { LocaleCurrencyHelper.getDefaultCurrencySymbol() }
                    val resolvedCurrencyCode =
                        LocaleCurrencyHelper.getCurrencyCodeForSymbol(resolvedSymbol)
                    app.appSettingsDataStore.setCurrencySymbol(resolvedSymbol)
                    if (enableBiometrics &&
                        app.biometricAuthManager.checkBiometricAvailability() == BiometricStatus.AVAILABLE
                    ) {
                        app.appSettingsDataStore.setBiometricLockEnabled(true)
                    }

                    // Synchronize default accounts with user-selected currency
                    app.database.openHelper.writableDatabase.execSQL(
                        "UPDATE accounts SET currency = ?",
                        arrayOf(resolvedCurrencyCode)
                    )

                    // Dynamically resolve accounts without hardcoded magic IDs
                    val allAccounts = app.database.accountDao().getAllAccounts()
                    val openingEquity = allAccounts.firstOrNull {
                        it.type == AccountType.EQUITY && it.subType == AccountSubType.CAPITAL
                    } ?: app.accountRepository.getAccountById(1)

                    val openingEquityId = openingEquity?.id ?: 1L

                    // 1. Process Bank Account ONLY IF user entered a bank name or entered a bank balance
                    val trimmedBankName = bankAccountName.trim()
                    val hasBank = trimmedBankName.isNotBlank() || bankBalance > 0.0
                    if (hasBank) {
                        val finalBankName = trimmedBankName.ifBlank { "Bank Account" }
                        val existingBank = allAccounts.firstOrNull {
                            it.type == AccountType.ASSET && it.subType == AccountSubType.BANK
                        }

                        val targetBankId = if (existingBank != null) {
                            if (existingBank.name != finalBankName) {
                                app.accountRepository.updateAccount(
                                    existingBank.copy(
                                        name = finalBankName,
                                        currency = resolvedCurrencyCode
                                    )
                                )
                            }
                            existingBank.id
                        } else {
                            app.accountRepository.createAccount(
                                name = finalBankName,
                                type = AccountType.ASSET,
                                subType = AccountSubType.BANK,
                                currency = resolvedCurrencyCode
                            )
                        }

                        if (bankBalance > 0.0) {
                            app.transactionRepository.setOrUpdateOpeningBalance(
                                accountId = targetBankId,
                                amount = bankBalance,
                                openingEquityAccountId = openingEquityId,
                                accountName = finalBankName,
                                accountType = AccountType.ASSET
                            )
                        }
                    }

                    // 2. Process Cash in Hand Account
                    val existingCash = allAccounts.firstOrNull {
                        it.type == AccountType.ASSET && it.subType == AccountSubType.CASH
                    }
                    val resolvedCashName = existingCash?.name ?: "Cash Wallet"
                    val targetCashId = existingCash?.id ?: app.accountRepository.createAccount(
                        name = resolvedCashName,
                        type = AccountType.ASSET,
                        subType = AccountSubType.CASH,
                        currency = resolvedCurrencyCode
                    )

                    if (cashBalance > 0.0) {
                        app.transactionRepository.setOrUpdateOpeningBalance(
                            accountId = targetCashId,
                            amount = cashBalance,
                            openingEquityAccountId = openingEquityId,
                            accountName = resolvedCashName,
                            accountType = AccountType.ASSET
                        )
                    }

                    app.appConfigDataStore.setOnboardingCompleted(true)
                    navController.navigate(AppRoutes.LedgerRoute) {
                        popUpTo<AppRoutes.OnboardingRoute> { inclusive = true }
                    }
                }
            }
        )
    }
}
