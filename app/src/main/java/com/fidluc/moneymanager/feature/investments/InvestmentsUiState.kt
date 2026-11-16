package com.fidluc.moneymanager.feature.investments

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.repository.AccountTreeNode

/**
 * Sliced UI State for Overview Tab (Hero card, wealth breakdown, pending depreciation approvals)
 */
@Immutable
data class InvestmentsOverviewTabUiState(
    val netWorth: Double = 0.0,
    val totalAssets: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val totalPortfolioValue: Double = 0.0,
    val capitalizedAssets: List<AssetBookValueTuple> = emptyList(),
    val pendingDepreciationReviews: List<DepreciationScheduleEntity> = emptyList(),
    val totalPhysicalAssetValue: Double = 0.0,
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Capital Assets Tab (Physical Capital Assets & Liquid Assets)
 */
@Immutable
data class CapitalAssetsTabUiState(
    val capitalizedAssets: List<AssetBookValueTuple> = emptyList(),
    val assetAccounts: List<AccountTreeNode> = emptyList(),
    val isLoading: Boolean = false
)

enum class UrgentObligationType {
    CREDIT_CARD,
    BORROWED_DEBT,
    LENT_DEBT
}

@Immutable
data class UrgentObligationItem(
    val id: String,
    val targetId: Long,
    val type: UrgentObligationType,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val isOverdue: Boolean,
    val badgeText: String
)

/**
 * Sliced UI State for Debts Tab (Credit Card Utilization, Liabilities & Personal Lending/Borrowing)
 */
@Immutable
data class DebtsTabUiState(
    val totalDebt: Double = 0.0,
    val totalReceivables: Double = 0.0,
    val netDebt: Double = 0.0,
    val totalAssets: Double = 0.0,
    val creditCards: List<CreditCardUtilizationTuple> = emptyList(),
    val borrowedDebts: List<DebtLoanSummaryTuple> = emptyList(),
    val lentDebts: List<DebtLoanSummaryTuple> = emptyList(),
    val liabilityAccounts: List<AccountTreeNode> = emptyList(),
    val urgentObligations: List<UrgentObligationItem> = emptyList(),
    val isLoading: Boolean = false
) {
    val leverageRatio: Double
        get() = when {
            totalDebt <= 0.0 -> 0.0
            totalAssets <= 0.0 -> 100.0
            else -> ((totalDebt / totalAssets) * 100.0).coerceAtLeast(0.0)
        }
}

/**
 * Segmented sub-chips within the Portfolio / Investments tab.
 */
enum class PortfolioChip {
    HOLDINGS,
    MUTUAL_FUNDS,
    FIXED_INCOME,
    TRADING,
    ORDER_BOOK
}

/**
 * Discrete UI State for Hero Card Portfolio & Swing Metrics
 */
@Immutable
data class PortfolioMetricsUiState(
    val totalPortfolioValue: Double = 0.0,
    val totalInvestedAmount: Double = 0.0,
    val totalUnrealizedPnl: Double = 0.0,
    val tradingNetPnl: Double = 0.0,
    val tradingChargesPaid: Double = 0.0,
    val winningTradesCount: Int = 0,
    val losingTradesCount: Int = 0,
    val openSwingTradesCount: Int = 0,
    val isLoading: Boolean = false
) {
    val overallReturnPercentage: Double
        get() = if (totalInvestedAmount > 0.0) ((totalUnrealizedPnl / totalInvestedAmount) * 100.0) else 0.0
}

/**
 * Sliced UI State for Market Securities & Portfolio Tab
 */
@Immutable
data class SecuritiesPortfolioTabUiState(
    val selectedBrokerId: Long? = null,
    val selectedChip: PortfolioChip = PortfolioChip.HOLDINGS,
    val aggregatedHoldings: List<AggregatedHolding> = emptyList(),
    val mutualFundHoldings: List<AggregatedHolding> = emptyList(),
    val fixedIncomeHoldings: List<AggregatedHolding> = emptyList(),
    val swingTrades: List<InvestmentTradeEntity> = emptyList(),
    val orderBookTrades: List<InvestmentTradeEntity> = emptyList(),
    val totalPortfolioValue: Double = 0.0,
    val totalInvestedAmount: Double = 0.0,
    val totalUnrealizedPnl: Double = 0.0,
    val daysPnl: Double = 0.0,
    val daysPnlPercentage: Double = 0.0,
    val tradingNetPnl: Double = 0.0,
    val tradingChargesPaid: Double = 0.0,
    val winningTradesCount: Int = 0,
    val losingTradesCount: Int = 0,
    val openSwingTradesCount: Int = 0,
    val longTermPositions: List<InvestmentPositionEntity> = emptyList(),
    val tradingPositions: List<InvestmentPositionEntity> = emptyList(),
    val isLoading: Boolean = false
)

/**
 * Auxiliary Modal/Sheet UI State (Loaded lazily for dialogs & sheets)
 */
@Immutable
data class InvestmentsAuxiliaryUiState(
    val bankAccounts: List<AccountEntity> = emptyList(),
    val brokerageAccounts: List<AccountEntity> = emptyList(),
    val loanAccounts: List<AccountEntity> = emptyList(),
    val assetAccounts: List<AccountEntity> = emptyList(),
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val physicalAssets: List<AssetHoldingEntity> = emptyList()
)
