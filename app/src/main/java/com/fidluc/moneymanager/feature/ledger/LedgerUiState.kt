package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.database.entity.AccountEntity
import com.fidluc.moneymanager.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.database.model.JournalWithLegs

enum class LedgerViewMode {
    DAY,
    MONTH
}

/**
 * Immutable UI state for the Ledger transaction history and search screen.
 */
@Immutable
data class LedgerUiState(
    val viewMode: LedgerViewMode = LedgerViewMode.DAY,
    val dateFormat: String = "dd MMM yyyy",
    val selectedMonthLabel: String = "21 Oct 26",
    val isSearchVisible: Boolean = false,
    val isFilterVisible: Boolean = false,
    val searchQuery: String = "",
    val selectedAccountId: Long? = null,
    val selectedTransactionType: String? = null,
    val accounts: List<AccountEntity> = emptyList(),
    val accountNameMap: Map<Long, String> = emptyMap(),
    val accountMap: Map<Long, AccountEntity> = emptyMap(),
    val transactions: List<JournalWithLegs> = emptyList(),
    val isCalendarView: Boolean = false,
    val selectedDateKey: String = "",
    val selectedDateMillis: Long = System.currentTimeMillis(),
    val dailyCashFlow: Map<String, DailyCashFlowTuple> = emptyMap(),
    val monthTotalIncome: Double = 0.0,
    val monthTotalExpense: Double = 0.0,
    val monthNetFlow: Double = 0.0,
    val isLoading: Boolean = true,
    val userMessage: String? = null
)
