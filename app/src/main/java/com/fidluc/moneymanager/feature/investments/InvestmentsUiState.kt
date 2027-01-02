package com.fidluc.moneymanager.feature.investments

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

/**
 * Sliced UI State for Overview Tab (Hero card, wealth breakdown, pending depreciation approvals)
 */
@Immutable
data class InvestmentsOverviewTabUiState(
    val netWorth: Double = 0.0,
    val totalAssets: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val totalLiquidCash: Double = 0.0,
    val totalPortfolioValue: Double = 0.0,
    val capitalizedAssets: ImmutableList<AssetBookValueTuple> = persistentListOf(),
    val pendingDepreciationReviews: ImmutableList<DepreciationScheduleEntity> = persistentListOf(),
    val totalPhysicalAssetValue: Double = 0.0,
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Capital Assets Tab (Physical Capital Assets & Liquid Assets)
 */
@Immutable
data class CapitalAssetsTabUiState(
    val capitalizedAssets: ImmutableList<AssetBookValueTuple> = persistentListOf(),
    val goldAssets: ImmutableList<AssetBookValueTuple> = persistentListOf(),
    val realEstateAssets: ImmutableList<AssetBookValueTuple> = persistentListOf(),
    val vehicleAssets: ImmutableList<AssetBookValueTuple> = persistentListOf(),
    val electronicsAssets: ImmutableList<AssetBookValueTuple> = persistentListOf(),
    val otherAssets: ImmutableList<AssetBookValueTuple> = persistentListOf(),
    val totalGoldValue: Double = 0.0,
    val totalRealEstateValue: Double = 0.0,
    val totalVehicleValue: Double = 0.0,
    val totalElectronicsValue: Double = 0.0,
    val totalOtherValue: Double = 0.0,
    val assetAccounts: ImmutableList<AccountTreeNode> = persistentListOf(),
    val disposedAssets: ImmutableList<AssetHoldingEntity> = persistentListOf(),
    val isLoading: Boolean = false
)

enum class UrgentObligationType {
    CREDIT_CARD,
    FORMAL_LOAN,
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
    val creditCards: ImmutableList<CreditCardUtilizationTuple> = persistentListOf(),
    val borrowedDebts: ImmutableList<DebtLoanSummaryTuple> = persistentListOf(),
    val lentDebts: ImmutableList<DebtLoanSummaryTuple> = persistentListOf(),
    val settledDebts: ImmutableList<DebtLoanSummaryTuple> = persistentListOf(),
    val liabilityAccounts: ImmutableList<AccountTreeNode> = persistentListOf(),
    val urgentObligations: ImmutableList<UrgentObligationItem> = persistentListOf(),
    val isLoading: Boolean = false
)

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
    val closedSwingTradesCount: Int = 0,
    val openSwingTradesCount: Int = 0,
    val isLoading: Boolean = false
) {
    val overallReturnPercentage: Double
        get() = if (totalInvestedAmount > 0.0) ((totalUnrealizedPnl / totalInvestedAmount) * 100.0) else 0.0
}

enum class HoldingFilter(val label: String) {
    ALL("All"),
    GAINERS("Gainers"),
    LOSERS("Losers")
}

enum class HoldingSort(val label: String) {
    VALUE_DESC("Value"),
    PNL_DESC("P&L"),
    PNL_PCT_DESC("P&L %"),
    NAME_ASC("Name")
}

/**
 * Auxiliary Modal/Sheet UI State (Loaded lazily for dialogs & sheets)
 */
@Immutable
data class InvestmentsAuxiliaryUiState(
    val bankAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val brokerageAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val loanAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val assetAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val envelopes: ImmutableList<EnvelopeEntity> = persistentListOf(),
    val physicalAssets: ImmutableList<AssetHoldingEntity> = persistentListOf(),
    val brokerBalances: ImmutableMap<Long, Double> = persistentMapOf()
)
