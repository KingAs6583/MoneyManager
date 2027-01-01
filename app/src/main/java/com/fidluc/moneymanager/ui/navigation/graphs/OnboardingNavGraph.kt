package com.fidluc.moneymanager.ui.navigation.graphs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.data.portability.DatabaseRestoreResult
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.security.BiometricStatus
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.onboarding.OnboardingScreen
import com.fidluc.moneymanager.ui.navigation.AppRoutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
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
        var restoreErrorMessage by remember { mutableStateOf<String?>(null) }
        var isSubmitting by remember { mutableStateOf(false) }
        var isRestoring by remember { mutableStateOf(false) }
        var biometricStatus by remember {
            mutableStateOf(app.biometricAuthManager.checkBiometricAvailability())
        }

        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            biometricStatus = app.biometricAuthManager.checkBiometricAvailability()
        }

        OnboardingScreen(
            isSubmitting = isSubmitting,
            isRestoring = isRestoring,
            biometricStatus = biometricStatus,
            onNavigateToDriveRestore = {
                if (!isSubmitting && !isRestoring) {
                    navController.navigate(AppRoutes.DataPortabilityRoute)
                }
            },
            restoreErrorMessage = restoreErrorMessage,
            onDismissRestoreError = { restoreErrorMessage = null },
            onRestoreLocalBackup = { treeUri, backupUri, password ->
                if (isRestoring || isSubmitting) return@OnboardingScreen
                isRestoring = true
                restoreErrorMessage = null
                scope.launch {
                    val prevUri = app.appSettingsDataStore.userWorkspaceTreeUriFlow.first()
                    val prevDisplay = app.appSettingsDataStore.userWorkspaceDisplayPathFlow.first()
                    val newDisplayPath = UserWorkspaceFolders.extractDisplayPath(treeUri)
                    var wroteNewFolder = false
                    var dbRestored = false
                    try {
                        val result = try {
                            withContext(Dispatchers.IO) {
                                val stream = app.contentResolver.openInputStream(backupUri)
                                    ?: return@withContext DatabaseRestoreResult(
                                        isSuccess = false,
                                        message = "Unable to open the selected backup file."
                                    )
                                // Persist workspace folder before restore can trigger process restart.
                                app.appSettingsDataStore.setUserWorkspaceFolder(
                                    treeUri.toString(),
                                    newDisplayPath
                                )
                                wroteNewFolder = true
                                stream.use { input ->
                                    app.dataPortabilityRepository.restoreDatabaseFromStream(
                                        app,
                                        input,
                                        password
                                    )
                                }.also { restoreResult ->
                                    if (restoreResult.isSuccess) {
                                        dbRestored = true
                                        runCatching {
                                            UserWorkspaceFolders.ensureWorkspaceSubfolders(
                                                app,
                                                treeUri
                                            )
                                        }
                                    } else {
                                        app.appSettingsDataStore.setUserWorkspaceFolder(
                                            prevUri,
                                            prevDisplay
                                        )
                                        wroteNewFolder = false
                                    }
                                }
                            }
                        } catch (e: CancellationException) {
                            if (wroteNewFolder && !dbRestored) {
                                withContext(NonCancellable + Dispatchers.IO) {
                                    runCatching {
                                        app.appSettingsDataStore.setUserWorkspaceFolder(
                                            prevUri,
                                            prevDisplay
                                        )
                                    }
                                }
                                wroteNewFolder = false
                            }
                            throw e
                        } catch (e: Exception) {
                            if (wroteNewFolder && !dbRestored) {
                                withContext(NonCancellable + Dispatchers.IO) {
                                    runCatching {
                                        app.appSettingsDataStore.setUserWorkspaceFolder(
                                            prevUri,
                                            prevDisplay
                                        )
                                    }
                                }
                                wroteNewFolder = false
                            }
                            AppLogger.e("OnboardingNavGraph", "Local backup restore failed", e)
                            DatabaseRestoreResult(
                                isSuccess = false,
                                message = e.message
                                    ?: "Backup restore failed. Please check the file and password."
                            )
                        }
                        if (result.isSuccess) {
                            app.appConfigDataStore.setOnboardingCompleted(true)
                        } else {
                            isRestoring = false
                            restoreErrorMessage = result.message.ifBlank {
                                "Backup restore failed. Please check the file and password."
                            }
                        }
                    } catch (e: CancellationException) {
                        if (wroteNewFolder && !dbRestored) {
                            withContext(NonCancellable + Dispatchers.IO) {
                                runCatching {
                                    app.appSettingsDataStore.setUserWorkspaceFolder(
                                        prevUri,
                                        prevDisplay
                                    )
                                }
                            }
                            wroteNewFolder = false
                        }
                        throw e
                    } catch (e: Exception) {
                        if (wroteNewFolder && !dbRestored) {
                            withContext(NonCancellable + Dispatchers.IO) {
                                runCatching {
                                    app.appSettingsDataStore.setUserWorkspaceFolder(
                                        prevUri,
                                        prevDisplay
                                    )
                                }
                            }
                            wroteNewFolder = false
                        }
                        AppLogger.e("OnboardingNavGraph", "Unexpected restore error", e)
                        isRestoring = false
                        restoreErrorMessage = e.message
                            ?: "Backup restore failed. Please check the file and password."
                    }
                }
            },
            onFinish = {
                if (isSubmitting || isRestoring) return@OnboardingScreen
                isSubmitting = true
                scope.launch {
                    try {
                        val detectedSymbol = LocaleCurrencyHelper.getDefaultCurrencySymbol()
                        val detectedCode = LocaleCurrencyHelper.getDefaultCurrencyCode()
                        app.appSettingsDataStore.setCurrencySymbol(detectedSymbol, detectedCode)
                        app.database.accountDao().updateAllAccountsCurrency(detectedCode)
                        app.appConfigDataStore.setOnboardingCompleted(true)
                        withContext(Dispatchers.Main) {
                            navController.navigate(AppRoutes.LedgerRoute) {
                                popUpTo<AppRoutes.OnboardingRoute> { inclusive = true }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppLogger.e("OnboardingNavGraph", "Onboarding completion failed", e)
                        isSubmitting = false
                    }
                }
            },
            onCompleteSetup = { currencySymbol, bankAccountName, bankBalance, cashBalance, enableBiometrics ->
                if (isSubmitting || isRestoring) return@OnboardingScreen
                isSubmitting = true
                scope.launch {
                    try {
                        val resolvedSymbol =
                            currencySymbol.ifBlank { LocaleCurrencyHelper.getDefaultCurrencySymbol() }
                        val resolvedCurrencyCode =
                            LocaleCurrencyHelper.getCurrencyCodeForSymbol(resolvedSymbol)
                        app.appSettingsDataStore.setCurrencySymbol(
                            resolvedSymbol,
                            resolvedCurrencyCode
                        )
                        if (enableBiometrics &&
                            app.biometricAuthManager.checkBiometricAvailability() == BiometricStatus.AVAILABLE
                        ) {
                            app.appSettingsDataStore.setBiometricLockEnabled(true)
                        }

                        // Synchronize default accounts with user-selected currency
                        app.database.accountDao().updateAllAccountsCurrency(resolvedCurrencyCode)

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
                        withContext(Dispatchers.Main) {
                            navController.navigate(AppRoutes.LedgerRoute) {
                                popUpTo<AppRoutes.OnboardingRoute> { inclusive = true }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppLogger.e("OnboardingNavGraph", "Onboarding completion failed", e)
                        isSubmitting = false
                    }
                }
            }
        )
    }
}
