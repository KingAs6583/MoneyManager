package com.fidluc.moneymanager.feature.debts

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.entity.AccountEntity

/**
 * Sliced UI State for Bank Accounts (Used by Create Loan & Record Repayment sheets)
 */
@Immutable
data class DebtLoanBankAccountsUiState(
    val bankAccounts: List<AccountEntity> = emptyList(),
    val isLoading: Boolean = false
)


