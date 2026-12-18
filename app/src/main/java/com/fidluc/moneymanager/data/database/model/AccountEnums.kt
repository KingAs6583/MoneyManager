package com.fidluc.moneymanager.data.database.model

/**
 * The 5 fundamental root classes of the double-entry chart of accounts.
 */
enum class AccountType {
    ASSET,
    LIABILITY,
    EQUITY,
    INCOME,
    EXPENSE
}

/**
 * Granular subtype classification for accounts and categories.
 */
enum class AccountSubType {
    // Liquid & Investment Assets
    BANK,
    CASH,
    BROKERAGE,
    SECURITY_HOLDING,
    RECEIVABLE,
    PHYSICAL_ASSET,

    // Liabilities
    CREDIT_CARD,
    LOAN,
    PAYABLE,

    // Equity
    CAPITAL,

    // Categories
    EXPENSE_CATEGORY,
    INCOME_CATEGORY
}

fun AccountSubType.displayName(): String = when (this) {
    AccountSubType.BANK -> "Bank Account"
    AccountSubType.CASH -> "Cash / Wallet"
    AccountSubType.BROKERAGE -> "Brokerage Investment"
    AccountSubType.SECURITY_HOLDING -> "Security Cost Basis"
    AccountSubType.RECEIVABLE -> "Accounts Receivable"
    AccountSubType.PHYSICAL_ASSET -> "Physical Asset"
    AccountSubType.CREDIT_CARD -> "Credit Card"
    AccountSubType.LOAN -> "Personal Loan"
    AccountSubType.PAYABLE -> "Accounts Payable"
    AccountSubType.CAPITAL -> "Capital Equity"
    AccountSubType.EXPENSE_CATEGORY -> "Expense Category"
    AccountSubType.INCOME_CATEGORY -> "Income Source"
}

/**
 * Returns true for internal security cost-basis accounts ("Portfolio: <SYMBOL>" or
 * "Trading Asset: <SYMBOL>"), including legacy rows created under BROKERAGE.
 */
fun isInternalSecurityAccount(subType: AccountSubType, name: String): Boolean =
    subType == AccountSubType.SECURITY_HOLDING ||
            (subType == AccountSubType.BROKERAGE && (
                    name.startsWith("Portfolio: ", ignoreCase = true) ||
                            name.startsWith("Trading Asset: ", ignoreCase = true)
                    ))
