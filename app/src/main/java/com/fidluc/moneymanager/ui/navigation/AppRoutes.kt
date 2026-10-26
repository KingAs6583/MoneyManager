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
    data object EnvelopesRoute : AppRoutes

    @Serializable
    data object InvestmentsRoute : AppRoutes

    @Serializable
    data object SettingsRoute : AppRoutes

    // Full-Screen Creation & Detail Routes (Zero Popups Rule)
    @Serializable
    data class AddTransactionRoute(
        val transactionType: String = "EXPENSE",
        val prefilledAssetId: Long? = null,
        val prefilledTimestamp: Long? = null,
        val prefillJournalId: Long? = null
    ) : AppRoutes

    @Serializable
    data class TransactionDetailRoute(val journalId: Long) : AppRoutes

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
    data object EnvelopeRulesRoute : AppRoutes

    @Serializable
    data class CreateEnvelopeRuleRoute(
        val categoryId: Long? = null,
        val ruleId: Long? = null
    ) : AppRoutes

    @Serializable
    data object CreateGoalRoute : AppRoutes

    @Serializable
    data object CreateRecurringTransactionRoute : AppRoutes

    @Serializable
    data object ScheduledRulesRoute : AppRoutes

    @Serializable
    data class AccountDetailRoute(val accountId: Long) : AppRoutes

    @Serializable
    data class CategoryDetailRoute(val categoryId: Long) : AppRoutes

    @Serializable
    data class CalculatorRoute(val initialExpression: String = "") : AppRoutes

    @Serializable
    data object DebtLoanRoute : AppRoutes

    @Serializable
    data object SavedTemplatesRoute : AppRoutes

    @Serializable
    data class CreateTemplateRoute(
        val templateId: Long? = null,
        val prefillJournalId: Long? = null
    ) : AppRoutes

    @Serializable
    data object DataPortabilityRoute : AppRoutes

    // First-Run Multi-Step Onboarding Walkthrough
    @Serializable
    data object OnboardingRoute : AppRoutes

    // Full-Screen Creation Routes: Investments
    @Serializable
    data object AddCapitalizedAssetRoute : AppRoutes

    @Serializable
    data object AddSecurityPositionRoute : AppRoutes
}
