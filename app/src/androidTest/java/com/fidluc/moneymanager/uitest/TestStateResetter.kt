package com.fidluc.moneymanager.uitest

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.preferences.AutoLockTimeout
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import kotlinx.coroutines.runBlocking

/**
 * Resets Room DB + DataStores cleanly inside the isolated `com.fidluc.moneymanager.uitest` app.
 * Never touches real user data in `com.fidluc.moneymanager`.
 */
object TestStateResetter {

    val app: MoneyManagerApplication
        get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
                as MoneyManagerApplication

    val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * Full clean fresh-install state:
     * - Resets SQLite database to production defaults
     * - Clears AppConfigDataStore & commits `onboarding_completed = false` synchronously
     * - Clears AppSettingsDataStore & disables milestone celebration popups and biometric lock
     */
    fun resetFreshInstall() = runBlocking {
        val targetApp = app
        targetApp.database.resetToProductionDefaults()
        targetApp.appConfigDataStore.clear()
        // Synchronous commit prevents startup race with AppConfigDataStore.isOnboardingCompletedSync
        targetApp.getSharedPreferences("app_config_sync", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .putBoolean("onboarding_completed", false)
            .commit()
        targetApp.appConfigDataStore.setOnboardingCompleted(false)

        targetApp.appSettingsDataStore.setBiometricLockEnabled(false)
        targetApp.appSettingsDataStore.setAutoLockTimeout(AutoLockTimeout.IMMEDIATELY)
        targetApp.appSettingsDataStore.setMilestoneCelebrationsEnabled(false)
        targetApp.biometricSecurityManager.unlock()
    }

    /**
     * Headless onboarding seed for Phase 2+ tests so sections after Onboarding start fast
     * with deterministic, double-entry-balanced opening accounts.
     */
    fun seedCompletedOnboarding(
        currencySymbol: String = "₹",
        currencyCode: String = "INR",
        bankName: String = "HDFC Test",
        bankBalance: Double = 50_000.0,
        cashBalance: Double = 5_000.0
    ) = runBlocking {
        resetFreshInstall()
        val targetApp = app
        targetApp.appSettingsDataStore.setCurrencySymbol(currencySymbol)
        targetApp.database.openHelper.writableDatabase.execSQL(
            "UPDATE accounts SET currency = ?",
            arrayOf(currencyCode)
        )

        val allAccounts = targetApp.database.accountDao().getAllAccounts()
        val openingEquity = allAccounts.firstOrNull {
            it.type == AccountType.EQUITY && it.subType == AccountSubType.CAPITAL
        } ?: targetApp.accountRepository.getAccountById(1)
        val openingEquityId = openingEquity?.id ?: 1L

        val existingBank = allAccounts.firstOrNull {
            it.type == AccountType.ASSET && it.subType == AccountSubType.BANK
        }
        val bankId = if (existingBank != null) {
            targetApp.accountRepository.updateAccount(
                existingBank.copy(name = bankName, currency = currencyCode)
            )
            existingBank.id
        } else {
            targetApp.accountRepository.createAccount(
                name = bankName,
                type = AccountType.ASSET,
                subType = AccountSubType.BANK,
                currency = currencyCode
            )
        }
        if (bankBalance > 0.0) {
            targetApp.transactionRepository.setOrUpdateOpeningBalance(
                accountId = bankId,
                amount = bankBalance,
                openingEquityAccountId = openingEquityId,
                accountName = bankName,
                accountType = AccountType.ASSET
            )
        }

        val existingCash = allAccounts.firstOrNull {
            it.type == AccountType.ASSET && it.subType == AccountSubType.CASH
        }
        val cashName = existingCash?.name ?: "Cash Wallet"
        val cashId = existingCash?.id ?: targetApp.accountRepository.createAccount(
            name = cashName,
            type = AccountType.ASSET,
            subType = AccountSubType.CASH,
            currency = currencyCode
        )
        if (cashBalance > 0.0) {
            targetApp.transactionRepository.setOrUpdateOpeningBalance(
                accountId = cashId,
                amount = cashBalance,
                openingEquityAccountId = openingEquityId,
                accountName = cashName,
                accountType = AccountType.ASSET
            )
        }

        targetApp.appConfigDataStore.setOnboardingCompleted(true)
    }
}
