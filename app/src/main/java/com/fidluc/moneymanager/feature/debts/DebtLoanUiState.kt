package com.fidluc.moneymanager.feature.debts

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.DebtArchiveFilter
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple

/**
 * Sliced UI State for Debt/Loan KPI metrics summary card
 */
@Immutable
data class DebtLoanKpiUiState(
    val totalLentAmount: Double = 0.0,
    val totalBorrowedAmount: Double = 0.0,
    val netLentBalance: Double = 0.0,
    val activeLentCount: Int = 0,
    val settledLentCount: Int = 0,
    val activeBorrowedCount: Int = 0,
    val settledBorrowedCount: Int = 0,
    val urgentDebts: List<DebtLoanSummaryTuple> = emptyList(),
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Lent Tab List
 */
@Immutable
data class DebtLoanLentTabUiState(
    val lentDebts: List<DebtLoanSummaryTuple> = emptyList(),
    val archiveFilter: DebtArchiveFilter = DebtArchiveFilter.ACTIVE,
    val searchQuery: String = "",
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Borrowed Tab List
 */
@Immutable
data class DebtLoanBorrowedTabUiState(
    val borrowedDebts: List<DebtLoanSummaryTuple> = emptyList(),
    val archiveFilter: DebtArchiveFilter = DebtArchiveFilter.ACTIVE,
    val searchQuery: String = "",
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

