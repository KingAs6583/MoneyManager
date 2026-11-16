package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple

/**
 * Sliced UI State for Trends Analytics Tab
 */
@Immutable
data class TrendsTabUiState(
    val trendsData: MonthTrendsData = MonthTrendsData(),
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Envelopes Budgeting Tab
 */
@Immutable
data class EnvelopesTabUiState(
    val envelopes: List<EnvelopeBalanceTuple> = emptyList(),
    val totalAvailable: Double = 0.0,
    val totalAllocated: Double = 0.0,
    val totalSpent: Double = 0.0,
    val totalLiquidCash: Double = 0.0,
    val unallocatedCash: Double = 0.0,
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Income Allocation Rules Tab
 */
@Immutable
data class RulesTabUiState(
    val rules: List<EnvelopeRuleEntity> = emptyList(),
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Financial Goals Tab
 */
@Immutable
data class GoalsTabUiState(
    val goals: List<GoalEntity> = emptyList(),
    val isLoading: Boolean = false
)

/**
 * Immutable UI state for the Virtual Envelopes budgeting screen.
 */
@Immutable
data class EnvelopesUiState(
    val netWorth: Double = 0.0,
    val totalAssets: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val envelopes: List<EnvelopeBalanceTuple> = emptyList(),
    val totalAvailable: Double = 0.0,
    val totalAllocated: Double = 0.0,
    val totalSpent: Double = 0.0,
    val rules: List<EnvelopeRuleEntity> = emptyList(),
    val trendsData: MonthTrendsData = MonthTrendsData(),
    val isLoading: Boolean = true,
    val userMessage: String? = null
)
