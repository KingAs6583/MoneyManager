package com.fidluc.moneymanager.feature.debts

import com.fidluc.moneymanager.database.entity.AccountEntity
import com.fidluc.moneymanager.database.model.DebtLoanSummaryTuple

/**
 * Immutable UI state for Personal Lending & Borrowing hub.
 */
data class DebtLoanUiState(
    val lentDebts: List<DebtLoanSummaryTuple> = emptyList(),
    val borrowedDebts: List<DebtLoanSummaryTuple> = emptyList(),
    val bankAccounts: List<AccountEntity> = emptyList(),
    val totalLentAmount: Double = 0.0,
    val totalBorrowedAmount: Double = 0.0,
    val netLentBalance: Double = 0.0,
    val isLoading: Boolean = false,
    val userMessage: String? = null
)
