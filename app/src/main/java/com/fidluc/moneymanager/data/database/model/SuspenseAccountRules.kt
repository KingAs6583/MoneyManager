package com.fidluc.moneymanager.data.database.model

import com.fidluc.moneymanager.data.database.entity.AccountEntity

const val SUSPENSE_EXPENSE_ACCOUNT_NAME = "Uncategorized"
const val SUSPENSE_INCOME_ACCOUNT_NAME = "Uncategorized Income"

/**
 * Single source of truth identifying bank-import suspense clearing accounts.
 * Allowed inside Statement Import (Sandbox), Journal Editor, and the Uncategorized Clearing Queue,
 * but hidden from normal manual Add/Edit transaction category pickers.
 */
fun AccountEntity.isSuspenseUncategorizedAccount(): Boolean =
    isSuspenseUncategorizedAccount(type, name)

fun isSuspenseUncategorizedAccount(type: AccountType, name: String): Boolean =
    (type == AccountType.EXPENSE && name.equals(
        SUSPENSE_EXPENSE_ACCOUNT_NAME,
        ignoreCase = true
    )) ||
            (type == AccountType.INCOME && name.equals(
                SUSPENSE_INCOME_ACCOUNT_NAME,
                ignoreCase = true
            ))
