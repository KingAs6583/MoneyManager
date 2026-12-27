package com.fidluc.moneymanager.data.database.dao

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType

/**
 * Shared lookup-or-create resolver for system/ledger accounts so repositories and domain
 * engines never duplicate fallback-name chains or account creation boilerplate.
 */
object SystemAccountResolver {

    suspend fun getOrCreateAccount(
        accountDao: AccountDao,
        name: String,
        type: AccountType,
        subType: AccountSubType,
        includeInNetWorth: Boolean = true,
        currency: String = "INR",
        timestamp: Long = System.currentTimeMillis()
    ): Long {
        val existing = accountDao.getAccountByNameAndTypeIncludingArchived(name, type)
        if (existing != null) {
            if (!existing.isActive) {
                accountDao.updateAccount(
                    existing.copy(
                        isActive = true,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            return existing.id
        }
        return accountDao.insertAccount(
            AccountEntity(
                name = name,
                type = type,
                subType = subType,
                includeInNetWorth = includeInNetWorth,
                currency = currency,
                createdAt = timestamp,
                updatedAt = timestamp
            )
        )
    }

    suspend fun getOrCreateTdsReceivableAccountId(accountDao: AccountDao): Long {
        val isTaxReceivable: (AccountEntity) -> Boolean = {
            it.type == AccountType.ASSET && it.subType == AccountSubType.RECEIVABLE
        }
        val existing =
            accountDao.getAccountById(9L)?.takeIf(isTaxReceivable)
                ?: accountDao.getAccountByNameAndTypeIncludingArchived(
                    "Tax Withholding / Receivable",
                    AccountType.ASSET
                )
                ?: accountDao.getAccountByNameAndTypeIncludingArchived(
                    "Tax Withholding",
                    AccountType.ASSET
                )
                ?: accountDao.getAccountByNameAndTypeIncludingArchived(
                    "TDS Receivable",
                    AccountType.ASSET
                )
                ?: accountDao.getAccountByNameAndTypeIncludingArchived(
                    "Tax Deducted at Source (TDS)",
                    AccountType.ASSET
                )
        if (existing != null) {
            if (!existing.isActive) {
                accountDao.updateAccount(
                    existing.copy(
                        isActive = true,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            return existing.id
        }
        return accountDao.insertAccount(
            AccountEntity(
                name = "Tax Withholding / Receivable",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE,
                includeInNetWorth = true
            )
        )
    }

    suspend fun getOrCreateBankingChargesAccountId(accountDao: AccountDao): Long {
        return getOrCreateAccount(
            accountDao = accountDao,
            name = "Banking & Transaction Charges",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
    }
}
