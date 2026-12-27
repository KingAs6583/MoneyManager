package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType

/**
 * Shared provisioner for auto-created and seeded system categories.
 * Groups technical ledger categories (Bad Debt, Interest, Foreclosure, Asset Disposal, Tax)
 * under clean parent categories without polluting top-level pickers or Charts of Accounts.
 */
object SystemCategoryProvisioner {

    const val PARENT_FINANCE_DEBT_EXPENSE = "Finance & Debt"
    const val PARENT_ASSET_CAPITAL_EXPENSE = "Asset & Capital"
    const val PARENT_TAX_STATUTORY_EXPENSE = "Tax & Statutory"
    const val PARENT_BANK_CARD_CHARGES = "Bank & Card Charges"
    const val PARENT_HOUSING_UTILITIES = "Housing & Utilities"
    const val PARENT_FINANCE_DEBT_INCOME = "Finance & Debt Income"
    const val PARENT_ASSET_CAPITAL_INCOME = "Asset & Capital Gains"
    const val PARENT_SALARY_WAGES = "Salary & Wages"
    const val PARENT_PASSIVE_INCOME = "Investment & Passive Income"

    private data class SystemCategorySpec(
        val parentName: String,
        val childName: String,
        val type: AccountType,
        val subType: AccountSubType
    )

    private val KNOWN_SYSTEM_CATEGORIES = listOf(
        SystemCategorySpec(
            PARENT_FINANCE_DEBT_EXPENSE,
            "Bad Debt / Write-Off",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_FINANCE_DEBT_EXPENSE,
            "Interest Expense",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_FINANCE_DEBT_EXPENSE,
            "Loan Foreclosure Charges",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_FINANCE_DEBT_EXPENSE,
            "Loan Interest & Finance Charges",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_ASSET_CAPITAL_EXPENSE,
            "Frictional & Acquisition Expenses",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_ASSET_CAPITAL_EXPENSE,
            "Asset Disposal & Selling Fees",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_ASSET_CAPITAL_EXPENSE,
            "Loss on Asset Disposal",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_TAX_STATUTORY_EXPENSE,
            "Income Tax Expense",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_FINANCE_DEBT_INCOME,
            "Bad Debt Recovery",
            AccountType.INCOME,
            AccountSubType.INCOME_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_ASSET_CAPITAL_INCOME,
            "Gain on Asset Disposal",
            AccountType.INCOME,
            AccountSubType.INCOME_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_PASSIVE_INCOME,
            "Dividend Income",
            AccountType.INCOME,
            AccountSubType.INCOME_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_PASSIVE_INCOME,
            "Interest Income",
            AccountType.INCOME,
            AccountSubType.INCOME_CATEGORY
        ),
        SystemCategorySpec(
            PARENT_PASSIVE_INCOME,
            "Rewards & Cashback",
            AccountType.INCOME,
            AccountSubType.INCOME_CATEGORY
        )
    )

    suspend fun ensureBankChargeSubCategory(
        accountDao: AccountDao,
        targetAccountName: String,
        existingAccounts: List<AccountEntity>? = null
    ): Pair<Long, String> {
        val cleanBank = targetAccountName.trim().ifBlank { "Bank" }
        val childName = if (cleanBank.endsWith(
                "Charges",
                ignoreCase = true
            )
        ) cleanBank else "$cleanBank Charges"
        val id = ensureSystemCategory(
            accountDao = accountDao,
            parentName = PARENT_BANK_CARD_CHARGES,
            childName = childName,
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY,
            existingAccounts = existingAccounts
        )
        return id to childName
    }

    suspend fun ensureUtilitySubCategory(
        accountDao: AccountDao,
        subCategoryName: String,
        existingAccounts: List<AccountEntity>? = null
    ): Pair<Long, String> {
        val childName = subCategoryName.trim().ifBlank { "Utilities" }
        val id = ensureSystemCategory(
            accountDao = accountDao,
            parentName = PARENT_HOUSING_UTILITIES,
            childName = childName,
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY,
            existingAccounts = existingAccounts
        )
        return id to childName
    }

    suspend fun ensurePassiveIncomeSubCategory(
        accountDao: AccountDao,
        subCategoryName: String,
        existingAccounts: List<AccountEntity>? = null
    ): Pair<Long, String> {
        val childName = subCategoryName.trim().ifBlank { "Dividend Income" }
        val id = ensureSystemCategory(
            accountDao = accountDao,
            parentName = PARENT_PASSIVE_INCOME,
            childName = childName,
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY,
            existingAccounts = existingAccounts
        )
        return id to childName
    }

    suspend fun ensureSalarySubCategory(
        accountDao: AccountDao,
        employerOrLabel: String,
        existingAccounts: List<AccountEntity>? = null
    ): Pair<Long, String> {
        val cleanLabel = employerOrLabel.trim()
        if (cleanLabel.isEmpty() || cleanLabel.equals(PARENT_SALARY_WAGES, ignoreCase = true)) {
            val existing = (existingAccounts ?: accountDao.getAllAccounts()).firstOrNull {
                it.type == AccountType.INCOME && it.name.equals(
                    PARENT_SALARY_WAGES,
                    ignoreCase = true
                )
            }
            val id = if (existing != null) {
                if (!existing.isActive) {
                    accountDao.updateAccount(
                        existing.copy(
                            isActive = true,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                existing.id
            } else {
                accountDao.insertAccount(
                    AccountEntity(
                        name = PARENT_SALARY_WAGES,
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY,
                        parentId = null
                    )
                )
            }
            return id to (existing?.name ?: PARENT_SALARY_WAGES)
        }
        val id = ensureSystemCategory(
            accountDao = accountDao,
            parentName = PARENT_SALARY_WAGES,
            childName = cleanLabel,
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY,
            existingAccounts = existingAccounts
        )
        return id to cleanLabel
    }

    /**
     * Ensures [childName] exists under [parentName] (creating parent and/or child as needed).
     * If [childName] already exists as a flat top-level category (`parentId == null`), it is
     * cleanly re-parented under [parentName] while preserving its ID and ledger history.
     */
    suspend fun ensureSystemCategory(
        accountDao: AccountDao,
        parentName: String,
        childName: String,
        type: AccountType,
        subType: AccountSubType,
        existingAccounts: List<AccountEntity>? = null,
        reactivateIfArchived: Boolean = true
    ): Long {
        val accounts = existingAccounts ?: accountDao.getAllAccounts()
        val parentId = resolveOrCreateParent(
            accountDao = accountDao,
            accounts = accounts,
            parentName = parentName,
            type = type,
            subType = subType,
            reactivateIfArchived = reactivateIfArchived
        )

        val existingChild = accounts.firstOrNull {
            it.type == type && it.name.equals(childName, ignoreCase = true)
        }
        return if (existingChild != null) {
            val needsReparent = existingChild.parentId == null && existingChild.id != parentId
            val needsReactivate = reactivateIfArchived && !existingChild.isActive
            if (needsReparent || needsReactivate) {
                accountDao.updateAccount(
                    existingChild.copy(
                        parentId = if (needsReparent) parentId else existingChild.parentId,
                        isActive = if (needsReactivate) true else existingChild.isActive,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            existingChild.id
        } else {
            accountDao.insertAccount(
                AccountEntity(
                    name = childName,
                    type = type,
                    subType = subType,
                    parentId = parentId
                )
            )
        }
    }

    /**
     * Normalizes any already-existing flat system categories (`parentId == null`) under their
     * designated parent categories without creating unused categories on disk.
     */
    suspend fun normalizeExistingSystemCategories(accountDao: AccountDao) {
        val initialAccounts = accountDao.getAllAccounts()
        val pendingSpecs = KNOWN_SYSTEM_CATEGORIES.filter { spec ->
            initialAccounts.any {
                it.type == spec.type &&
                        it.name.equals(spec.childName, ignoreCase = true) &&
                        it.parentId == null
            }
        }
        if (pendingSpecs.isEmpty()) return

        for (spec in pendingSpecs) {
            ensureSystemCategory(
                accountDao = accountDao,
                parentName = spec.parentName,
                childName = spec.childName,
                type = spec.type,
                subType = spec.subType,
                reactivateIfArchived = false
            )
        }
    }

    private suspend fun resolveOrCreateParent(
        accountDao: AccountDao,
        accounts: List<AccountEntity>,
        parentName: String,
        type: AccountType,
        subType: AccountSubType,
        reactivateIfArchived: Boolean = true
    ): Long {
        val existingParent = accounts.firstOrNull {
            it.type == type && it.name.equals(parentName, ignoreCase = true)
        }
        if (existingParent != null) {
            if (reactivateIfArchived && !existingParent.isActive) {
                accountDao.updateAccount(
                    existingParent.copy(
                        isActive = true,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            return existingParent.id
        }
        return accountDao.insertAccount(
            AccountEntity(
                name = parentName,
                type = type,
                subType = subType,
                parentId = null
            )
        )
    }
}
