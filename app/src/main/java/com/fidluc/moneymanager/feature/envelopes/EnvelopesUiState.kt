package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.database.model.EnvelopeBalanceTuple

/**
 * Immutable UI state for the Virtual Envelopes budgeting screen.
 */
@Immutable
data class EnvelopesUiState(
    val netWorth: Double = 0.0,
    val totalAssets: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val privacyMode: PrivacyScalerMode = PrivacyScalerMode.NORMAL,
    val envelopes: List<EnvelopeBalanceTuple> = emptyList(),
    val totalAvailable: Double = 0.0,
    val totalAllocated: Double = 0.0,
    val totalSpent: Double = 0.0,
    val rules: List<EnvelopeRuleEntity> = emptyList(),
    val trendsData: MonthTrendsData = MonthTrendsData(),
    val isLoading: Boolean = true,
    val userMessage: String? = null
)
