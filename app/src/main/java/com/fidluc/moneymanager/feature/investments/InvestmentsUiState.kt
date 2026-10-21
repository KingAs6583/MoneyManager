package com.fidluc.moneymanager.feature.investments

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.database.model.CreditCardUtilizationTuple

/**
 * Immutable UI state for the Assets & Liabilities (Investments) portfolio screen.
 * Encapsulates Net Worth = Total Assets - Total Liabilities.
 */
@Immutable
data class InvestmentsUiState(
    val netWorth: Double = 0.0,
    val totalAssets: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val creditCards: List<CreditCardUtilizationTuple> = emptyList(),
    val liabilityAccounts: List<AccountTreeNode> = emptyList(),
    val assetAccounts: List<AccountTreeNode> = emptyList(),
    val longTermPositions: List<InvestmentPositionEntity> = emptyList(),
    val tradingPositions: List<InvestmentPositionEntity> = emptyList(),
    val totalPortfolioValue: Double = 0.0,
    val totalUnrealizedPnl: Double = 0.0,
    val capitalizedAssets: List<AssetBookValueTuple> = emptyList(),
    val pendingDepreciationReviews: List<DepreciationScheduleEntity> = emptyList(),
    val selectedTab: Int = 0,
    val isLoading: Boolean = true,
    val userMessage: String? = null
)
