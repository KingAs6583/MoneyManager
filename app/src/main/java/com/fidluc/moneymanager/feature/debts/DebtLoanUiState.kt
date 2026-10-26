package com.fidluc.moneymanager.feature.debts

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple

/**
 * Sliced UI State for Debt/Loan KPI metrics summary card
 */
@Immutable
data class DebtLoanKpiUiState(
    val totalLentAmount: Double = 0.0,
    val totalBorrowedAmount: Double = 0.0,
    val netLentBalance: Double = 0.0,
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Lent Tab List
 */
@Immutable
data class DebtLoanLentTabUiState(
    val lentDebts: List<DebtLoanSummaryTuple> = emptyList(),
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Borrowed Tab List
 */
@Immutable
data class DebtLoanBorrowedTabUiState(
    val borrowedDebts: List<DebtLoanSummaryTuple> = emptyList(),
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Bank Accounts (Used by Create Loan & Record Repayment sheets)
 */
@Immutable
data class DebtLoanBankAccountsUiState(
    val bankAccounts: List<AccountEntity> = emptyList(),
    val isLoading: Boolean = false
)

