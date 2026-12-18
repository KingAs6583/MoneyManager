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
        includeInNetWorth: Boolean = true
    ): Long {
        return accountDao.getAccountByName(name)?.id
            ?: accountDao.insertAccount(
                AccountEntity(
                    name = name,
                    type = type,
                    subType = subType,
                    includeInNetWorth = includeInNetWorth
                )
            )
    }

    suspend fun getOrCreateTdsReceivableAccountId(accountDao: AccountDao): Long {
        return accountDao.getAccountById(9L)?.id
            ?: accountDao.getAccountByName("Tax Withholding / Receivable")?.id
            ?: accountDao.getAccountByName("TDS Receivable")?.id
            ?: accountDao.getAccountByName("Tax Deducted at Source (TDS)")?.id
            ?: accountDao.insertAccount(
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
