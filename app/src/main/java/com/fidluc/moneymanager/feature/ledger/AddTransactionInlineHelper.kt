package com.fidluc.moneymanager.feature.ledger

import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.flow.first

internal class AddTransactionInlineHelper(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository
) {

    suspend fun createInlineAccount(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        initialBalance: Double
    ): Long {
        require(initialBalance.isFinite() && initialBalance >= 0.0) {
            "Initial balance must be finite and non-negative"
        }
        val stdName = name.toStandardizedName()
        return transactionRepository.runInTransaction {
            val newId = accountRepository.createAccount(
                name = stdName,
                type = type,
                subType = subType
            )
            if (initialBalance > 0.0) {
                val allAccounts =
                    accountRepository.observeAllAccountsIncludingArchived().first()
                val accounts = allAccounts.filter { it.type == AccountType.EQUITY }
                val equityId = accounts.firstOrNull {
                    it.isActive && it.name.contains(
                        "Opening Balances Equity",
                        ignoreCase = true
                    )
                }?.id
                    ?: accounts.firstOrNull {
                        it.name.contains("Opening Balances Equity", ignoreCase = true)
                    }?.id
                    ?: accounts.firstOrNull { it.isActive }?.id
                    ?: accounts.firstOrNull()?.id
                    ?: accountRepository.createAccount(
                        name = "Opening Balances Equity",
                        type = AccountType.EQUITY,
                        subType = AccountSubType.CAPITAL
                    )
                transactionRepository.recordOpeningBalance(
                    amount = initialBalance,
                    accountId = newId,
                    openingEquityAccountId = equityId,
                    accountName = stdName,
                    accountType = type
                )
            }
            newId
        }
    }

    suspend fun createInlineCategory(
        name: String,
        type: AccountType,
        parentId: Long?
    ): Long {
        val stdName = name.toStandardizedName()
        return accountRepository.createAccount(
            name = stdName,
            type = type,
            subType = if (type == AccountType.INCOME) AccountSubType.INCOME_CATEGORY else AccountSubType.EXPENSE_CATEGORY,
            parentId = parentId
        )
    }
}
