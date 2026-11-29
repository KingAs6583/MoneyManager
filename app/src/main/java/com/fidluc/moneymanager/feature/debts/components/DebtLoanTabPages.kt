package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.utils.emptyStateCentered
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.feature.debts.DebtLoanBankLoansTabUiState
import com.fidluc.moneymanager.feature.debts.DebtLoanBorrowedTabUiState
import com.fidluc.moneymanager.feature.debts.DebtLoanLentTabUiState

/**
 * Tab content for personal loans given to others.
 */
@Composable
fun LentTabContent(
    state: DebtLoanLentTabUiState,
    onRepayClick: (DebtLoanSummaryTuple) -> Unit,
    onCardClick: (Long) -> Unit,
    onEditClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.lentDebts.isEmpty()) {
        Box(
            modifier = modifier.emptyStateCentered(
                hasTopHeader = true,
                hasFab = true
            )
        ) {
            Text(
                text = "No loans given to others.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = screenListContentPadding(hasFab = true),
            modifier = modifier.fillMaxSize()
        ) {
            items(
                items = state.lentDebts,
                key = { it.id },
                contentType = { "debt_card" }
            ) { debt ->
                DebtCard(
                    debt = debt,
                    onRepayClick = { onRepayClick(debt) },
                    onCardClick = { onCardClick(debt.id) },
                    onEditClick = { onEditClick(debt.id) }
                )
            }
        }
    }
}

/**
 * Tab content for personal debts borrowed from others.
 */
@Composable
fun BorrowedTabContent(
    state: DebtLoanBorrowedTabUiState,
    onRepayClick: (DebtLoanSummaryTuple) -> Unit,
    onCardClick: (Long) -> Unit,
    onEditClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.borrowedDebts.isEmpty()) {
        Box(
            modifier = modifier.emptyStateCentered(
                hasTopHeader = true,
                hasFab = true
            )
        ) {
            Text(
                text = "No borrowings from others.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = screenListContentPadding(hasFab = true),
            modifier = modifier.fillMaxSize()
        ) {
            items(
                items = state.borrowedDebts,
                key = { it.id },
                contentType = { "debt_card" }
            ) { debt ->
                DebtCard(
                    debt = debt,
                    onRepayClick = { onRepayClick(debt) },
                    onCardClick = { onCardClick(debt.id) },
                    onEditClick = { onEditClick(debt.id) }
                )
            }
        }
    }
}

/**
 * Tab content for institutional bank loans.
 */
@Composable
fun BankLoansTabContent(
    state: DebtLoanBankLoansTabUiState,
    onPayEmiClick: (DebtLoanSummaryTuple) -> Unit,
    onCardClick: (Long) -> Unit,
    onEditClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.bankLoans.isEmpty()) {
        Box(
            modifier = modifier.emptyStateCentered(
                hasTopHeader = true,
                hasFab = true
            )
        ) {
            Text(
                text = "No institutional bank loans recorded.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = screenListContentPadding(hasFab = true),
            modifier = modifier.fillMaxSize()
        ) {
            items(
                items = state.bankLoans,
                key = { it.id },
                contentType = { "bank_loan_card" }
            ) { loan ->
                BankLoanCard(
                    loan = loan,
                    onPayEmiClick = { onPayEmiClick(loan) },
                    onCardClick = { onCardClick(loan.id) },
                    onEditClick = { onEditClick(loan.id) }
                )
            }
        }
    }
}
