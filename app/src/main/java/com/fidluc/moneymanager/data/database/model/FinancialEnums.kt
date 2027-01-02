package com.fidluc.moneymanager.data.database.model

/**
 * Direction of a ledger line item leg.
 */
enum class EntryType {
    DEBIT,
    CREDIT
}

/**
 * Investment intent tag distinguishing long-term holdings from daily/swing trading.
 */
enum class IntentTag {
    LONG_TERM,
    TRADING
}

/**
 * Physical asset classifications for capitalization and depreciation rules.
 */
enum class AssetCategory {
    ELECTRONICS,
    VEHICLE,
    GOLD,
    REAL_ESTATE,
    OTHER
}

/**
 * Depreciation amortization method.
 */
enum class DepreciationMethod {
    STRAIGHT_LINE,
    REDUCING_BALANCE,
    SINKING_FUND,
    ANNUITY,
    NONE
}

/**
 * Lifecycle status of an asset holding.
 */
enum class AssetStatus {
    ACTIVE,
    DEPRECIATED,
    SOLD
}

/**
 * Debt, loan, and lending classification.
 */
enum class DebtType {
    LENT_TO_OTHER,       // Accounts Receivable (Asset)
    BORROWED_FROM_OTHER, // Accounts Payable (Liability)
    FORMAL_LOAN,         // Personal Loan / EMI / Mortgage (Liability)
    CREDIT_CARD          // Revolving credit debt (Liability)
}

/**
 * Interest calculation method for institutional loans.
 */
enum class InterestCalculationType {
    REDUCING,            // Reducing Balance (interest on remaining principal)
    FLAT                 // Flat Rate (interest on original principal for full tenure)
}

/**
 * Status of debt or loan obligation.
 */
enum class DebtStatus {
    ACTIVE,
    SETTLED,
    DEFAULTED
}

/**
 * Virtual envelope allocation formula rule type.
 */
enum class RuleType {
    PERCENTAGE,
    FIXED_AMOUNT
}

/**
 * Origin of a journal transaction.
 */
enum class SourceType {
    MANUAL,
    STATEMENT_IMPORT,
    RECURRING_RULE,
    DEPRECIATION
}

/**
 * Explains how an imported statement row received its suggested category or account.
 */
enum class StatementMatchSource {
    NONE,
    LEARNED_RULE,
    HISTORY,
    LOAN_EMI,
    TRANSFER_GUARD,
    USER_TOKEN,
    KEYWORD
}

/**
 * Indicates whether a readable merchant/counterparty could be extracted from a bank narration.
 */
enum class NarrationQuality {
    CLEAR,
    UNCLEAR
}

/**
 * Corporate action type for stock and equity investments.
 */
enum class CorporateActionType {
    DIVIDEND,
    STOCK_SPLIT,
    BONUS_SHARES,
    RIGHTS_ISSUE
}

/**
 * Status of on-device statement file import batch.
 */
enum class ImportStatus {
    SUCCESS,
    REVERTED
}

/**
 * Frequency of recurring transactions and scheduled bill reminders.
 */
enum class RecurrenceFrequency {
    DAILY,
    WEEKLY,
    BI_WEEKLY,
    MONTHLY,
    QUARTERLY,
    YEARLY
}

/**
 * Rollover behavior for virtual envelopes at the end of a monthly cycle.
 */
enum class RolloverMode {
    ACCUMULATE,
    SWEEP_TO_POOL
}

/**
 * Functional classification of virtual budget and reserve envelopes.
 */
enum class EnvelopeType {
    SPENDING,
    SAVINGS_GOAL,
    ASSET_RESERVE,
    DEBT_PAYOFF,
    RESERVE
}

/**
 * Trade execution type.
 */
enum class TradeType {
    BUY,
    SELL,
    SWING
}

/**
 * Status of a swing or positional trade.
 */
enum class TradeStatus {
    OPEN,
    CLOSED,
    CANCELLED
}

