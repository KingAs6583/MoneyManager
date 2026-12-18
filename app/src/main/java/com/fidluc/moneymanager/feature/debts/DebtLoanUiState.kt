package com.fidluc.moneymanager.feature.debts

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Sliced UI State for Bank Accounts (Used by Create Loan & Record Repayment sheets)
 */
@Immutable
data class DebtLoanBankAccountsUiState(
    val bankAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val isLoading: Boolean = false
)


