package com.fidluc.moneymanager.feature.tax

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.TopExpenseDriverTuple
import com.fidluc.moneymanager.feature.tax.engine.AdvanceTaxMilestone
import com.fidluc.moneymanager.feature.tax.engine.CapitalGainsSummary
import com.fidluc.moneymanager.feature.tax.engine.RegimeComparison
import com.fidluc.moneymanager.feature.tax.engine.TaxDeductions
import com.fidluc.moneymanager.feature.tax.engine.TaxRegime
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

enum class TaxpayerType {
    SALARIED,
    BUSINESS
}

@Immutable
data class TaxProfileSummaryUiState(
    val profileName: String = "",
    val countryCode: String = "",
    val effectiveRatePct: Double = 0.0,
    val marginalRatePct: Double = 0.0,
    val taxFreeHeadroom: Double = 0.0,
    val projectedGrossIncome: Double = 0.0,
    val estimatedTotalTax: Double = 0.0,
    val isOngoingFy: Boolean = false,
    val isAnnualized: Boolean = true,
    val taxpayerType: TaxpayerType = TaxpayerType.SALARIED,
    val isLoading: Boolean = true
)

/**
 * High-level Executive P&L Financial Performance KPI State.
 */
@Immutable
data class PnlSummaryUiState(
    val fiscalYearLabel: String = "",
    val periodDescription: String = "",
    val grossIncome: Double = 0.0,
    val operatingExpenses: Double = 0.0,
    val depreciationCost: Double = 0.0,
    val profitBeforeTax: Double = 0.0,
    val taxProvision: Double = 0.0,
    val profitAfterTax: Double = 0.0,
    val savingsRate: Double = 0.0,
    val isLoading: Boolean = false
)

/**
 * Side-by-side New vs Old Regime Tax Comparison State.
 */
@Immutable
data class RegimeComparisonUiState(
    val selectedRegime: TaxRegime = TaxRegime.NEW,
    val comparison: RegimeComparison? = null,
    val deductions: TaxDeductions = TaxDeductions(),
    val isCustomComparison: Boolean = false,
    val isLoading: Boolean = false
)

/**
 * Capital Gains (STCG, LTCG, Bullion, Trading) Assessment State.
 */
@Immutable
data class CapitalGainsUiState(
    val summary: CapitalGainsSummary = CapitalGainsSummary(),
    val totalClosedTradesCount: Int = 0,
    val ltcgExemptionLimit: Double = 125_000.0,
    val isLoading: Boolean = false
)

/**
 * Advance Tax & Statutory Milestone Tracking State.
 */
@Immutable
data class AdvanceTaxUiState(
    val milestones: ImmutableList<AdvanceTaxMilestone> = persistentListOf(),
    val totalTaxLiability: Double = 0.0,
    val tdsWithheld: Double = 0.0,
    val advanceTaxPaid: Double = 0.0,
    val netTaxPayableOrRefund: Double = 0.0,
    val nextDueMilestone: AdvanceTaxMilestone? = null,
    val daysUntilNextDue: Int = 0,
    val recentPayments: ImmutableList<TopExpenseDriverTuple> = persistentListOf(),
    val showAdvanceTaxNotice: Boolean = true,
    val isLoading: Boolean = false
)

/**
 * Detailed Categorical Operating Income and Outflows Breakdown.
 */
@Immutable
data class TaxCategoryBreakdownUiState(
    val incomeCategories: ImmutableList<CategorySpendingTuple> = persistentListOf(),
    val expenseCategories: ImmutableList<CategorySpendingTuple> = persistentListOf(),
    val isLoading: Boolean = false
)

/**
 * Tax-Loss & Section 112A Exemption Harvesting Opportunities State.
 */
@Immutable
data class TaxHarvestingUiState(
    val summary: com.fidluc.moneymanager.feature.tax.engine.TaxHarvestingSummary = com.fidluc.moneymanager.feature.tax.engine.TaxHarvestingSummary(),
    val isLoading: Boolean = false
)
