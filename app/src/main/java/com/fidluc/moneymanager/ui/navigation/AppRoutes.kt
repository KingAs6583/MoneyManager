package com.fidluc.moneymanager.ui.navigation

import kotlinx.serialization.Serializable

/**
 * Compile-time safe navigation route definitions using Kotlin Serialization.
 * Guarantees zero runtime string route crashes and memory-safe backstack management.
 */
sealed interface AppRoutes {

    // Top-Level Bottom Navigation Destinations
    @Serializable
    data object DashboardRoute : AppRoutes

    @Serializable
    data object LedgerRoute : AppRoutes

    @Serializable
    data class InvestmentsRoute(
        val initialBrokerId: Long? = null,
        val initialTab: Int = 0
    ) : AppRoutes

    @Serializable
    data object SettingsRoute : AppRoutes

    // Full-Screen Creation & Detail Routes (Zero Popups Rule)
    @Serializable
    data class AddTransactionRoute(
        val transactionType: String = "EXPENSE",
        val prefilledAssetId: Long? = null,
        val prefilledTimestamp: Long? = null,
        val prefillJournalId: Long? = null,
        val prefilledAmount: Double? = null,
        val prefilledToAccountId: Long? = null
    ) : AppRoutes

    @Serializable
    data class TransactionDetailRoute(val journalId: Long) : AppRoutes

    @Serializable
    data class MultiLegJournalEntryRoute(
        val editJournalId: Long? = null,
        val lockedBankAccountId: Long? = null
    ) : AppRoutes

    @Serializable
    data object UncategorizedClearingRoute : AppRoutes

    @Serializable
    data class CalendarRoute(val initialYearMonthMillis: Long? = null) : AppRoutes

    @Serializable
    data object AccountCategoryHubRoute : AppRoutes

    @Serializable
    data class CreateAccountRoute(val accountId: Long? = null) : AppRoutes

    @Serializable
    data class CreateCategoryRoute(
        val parentId: Long? = null,
        val categoryId: Long? = null
    ) : AppRoutes

    @Serializable
    data class CreateEnvelopeRoute(val envelopeId: Long? = null) : AppRoutes

    @Serializable
    data class EnvelopeDetailRoute(val envelopeId: Long) : AppRoutes

    @Serializable
    data class EnvelopeRulesRoute(val filterCategoryId: Long? = null) : AppRoutes

    @Serializable
    data class CreateEnvelopeRuleRoute(
        val categoryId: Long? = null,
        val ruleId: Long? = null,
        val envelopeId: Long? = null
    ) : AppRoutes

    @Serializable
    data class CreateRecurringTransactionRoute(val ruleId: Long? = null) : AppRoutes

    @Serializable
    data object ScheduledRulesRoute : AppRoutes

    @Serializable
    data class AccountDetailRoute(val accountId: Long) : AppRoutes

    @Serializable
    data class BrokerDetailRoute(val brokerId: Long) : AppRoutes

    @Serializable
    data class BrokerExitSimulatorRoute(val brokerId: Long) : AppRoutes

    @Serializable
    data class CategoryDetailRoute(
        val categoryId: Long,
        val initialPeriod: String = "MONTH",
        val initialMonthOffset: Int = 0
    ) : AppRoutes

    @Serializable
    data class CalculatorRoute(
        val initialExpression: String = "",
        val isStandaloneUtility: Boolean = false
    ) : AppRoutes

    @Serializable
    data class DebtDetailRoute(
        val debtLoanId: Long? = null,
        val accountId: Long? = null
    ) : AppRoutes

    @Serializable
    data class LoanDetailRoute(val debtLoanId: Long) : AppRoutes

    @Serializable
    data class LoanTransactionRoute(
        val debtLoanId: Long? = null,
        val editJournalId: Long? = null,
        val initialTab: Int = 0
    ) : AppRoutes

    @Serializable
    data class PersonalDebtTransactionRoute(
        val initialMode: String = "LENT_TO_OTHER",
        val debtLoanId: Long? = null,
        val editingJournalId: Long? = null
    ) : AppRoutes

    @Serializable
    data object WealthActionsRoute : AppRoutes

    @Serializable
    data class CreateDebtLoanRoute(
        val initialType: String = "LENT_TO_OTHER",
        val prefilledCounterpartyName: String? = null,
        val debtLoanId: Long? = null
    ) : AppRoutes

    @Serializable
    data object SavedTemplatesRoute : AppRoutes

    @Serializable
    data class CreateTemplateRoute(
        val templateId: Long? = null,
        val prefillJournalId: Long? = null
    ) : AppRoutes

    @Serializable
    data object DataPortabilityRoute : AppRoutes

    @Serializable
    data object FinancialReportsRoute : AppRoutes

    @Serializable
    data class StatementImportRoute(
        val targetAccountId: Long? = null,
        val openSandbox: Boolean = false
    ) : AppRoutes

    // First-Run Multi-Step Onboarding Walkthrough
    @Serializable
    data object OnboardingRoute : AppRoutes

    // Full-Screen Creation Routes: Investments
    @Serializable
    data class AddCapitalizedAssetRoute(
        val initialName: String = "",
        val initialCost: Double? = null,
        val initialNotes: String = "",
        val initialIncludeInNetWorth: Boolean = true,
        val assetId: Long? = null,
        val initialPaymentOption: String? = null,
        val initialLoanCounterpartyName: String = "",
        val initialFinancedAmount: Double? = null,
        val initialInterestRate: Double? = null,
        val initialInterestType: String? = null,
        val initialTenureMonths: Int? = null,
        val initialPaymentDueDay: Int? = null,
        val initialEmiAmount: Double? = null,
        val returnPastCreateDebtLoan: Boolean = false
    ) : AppRoutes

    @Serializable
    data class AddSecurityPositionRoute(
        val initialAssetType: String = "EQUITY",
        val initialSymbol: String = "",
        val initialCompanyName: String = "",
        val initialPrice: Double? = null,
        val editPositionId: Long? = null
    ) : AppRoutes

    @Serializable
    data object ImportPortfolioRoute : AppRoutes

    @Serializable
    data class RecordTradeRoute(
        val initialSymbol: String = "",
        val initialCompanyName: String = "",
        val initialAssetType: String = "EQUITY",
        val initialPrice: Double? = null,
        val initialBrokerId: Long? = null,
        val initialSinkingFundAssetId: Long? = null,
        val editTradeId: Long? = null
    ) : AppRoutes

    @Serializable
    data class CloseSwingTradeRoute(val tradeId: Long) : AppRoutes

    // Full-Screen Detail Route: Stock / Security
    @Serializable
    data class StockDetailRoute(
        val symbol: String,
        val assetType: String? = null
    ) : AppRoutes

    @Serializable
    data class RecordCorporateActionRoute(
        val symbol: String,
        val assetType: String? = null
    ) : AppRoutes

    @Serializable
    data class TradeContractNoteRoute(val tradeId: Long) : AppRoutes

    @Serializable
    data class LiquidateFixedIncomeRoute(val holdingId: Long) : AppRoutes

    // Full-Screen Detail Routes: Physical Capital Assets
    @Serializable
    data class AssetHistoryRoute(val assetId: Long) : AppRoutes

    @Serializable
    data class LiquidateAssetRoute(val assetId: Long) : AppRoutes

    // Full-Screen Trading History & Comprehensive P&L Route
    @Serializable
    data object TradingPnLRoute : AppRoutes

    // Full-Screen Taxation & Annual Profit/Loss Route
    @Serializable
    data class TaxAndPnlRoute(val initialFiscalYear: String? = null) : AppRoutes

    // Full-Screen Tax Profile & Slab Template Builder Route
    @Serializable
    data class TaxTemplateEditorRoute(val templateId: String? = null) : AppRoutes

    // Full-Screen Achievements & Milestones Trophy Cabinet Route
    @Serializable
    data object AchievementsRoute : AppRoutes

    // Full-Screen Debug Milestone Test Lab Route (DEBUG ONLY)
    @Serializable
    data object AchievementTestLabRoute : AppRoutes

    @Serializable
    data object CapitalTestLabRoute : AppRoutes

    // Full-Screen Developer & QA Test Settings Route (DEBUG ONLY)
    @Serializable
    data object TestSettingsRoute : AppRoutes

    // Full-Screen Help & Financial Glossary
    @Serializable
    data object HelpGlossaryRoute : AppRoutes

    // Full-Screen Archived Accounts, Categories & Envelopes
    @Serializable
    data object ArchivedItemsRoute : AppRoutes
}
