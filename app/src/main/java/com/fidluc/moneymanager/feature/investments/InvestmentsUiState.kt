package com.fidluc.moneymanager.feature.investments

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding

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

/**
 * Sliced UI State for Debts Tab (Credit Card Utilization & Liabilities)
 */
@Immutable
data class DebtsTabUiState(
    val creditCards: List<CreditCardUtilizationTuple> = emptyList(),
    val liabilityAccounts: List<AccountTreeNode> = emptyList(),
    val isLoading: Boolean = false
)

/**
 * Segmented sub-chips within the Portfolio / Investments tab.
 */
enum class PortfolioChip {
    HOLDINGS,
    MUTUAL_FUNDS,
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
    val envelopes: List<EnvelopeEntity> = emptyList()
)
