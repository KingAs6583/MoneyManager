package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

enum class LedgerViewMode {
    DAY,
    MONTH
}

/**
 * Sliced UI State for Ledger Header, Date Switcher, and View Mode controls
 */
@Immutable
data class LedgerHeaderUiState(
    val viewMode: LedgerViewMode = LedgerViewMode.DAY,
    val selectedMonthLabel: String = "21 Oct 26",
    val selectedDateMillis: Long = System.currentTimeMillis(),
    val selectedDateKey: String = "",
    val isSearchVisible: Boolean = false,
    val isFilterVisible: Boolean = false,
    val firstDayOfWeek: FirstDayOfWeek = FirstDayOfWeek.MONDAY
)

/**
 * Sliced UI State for Ledger Search & Filtering
 */
@Immutable
data class LedgerFilterUiState(
    val searchQuery: String = "",
    val selectedAccountId: Long? = null,
    val selectedTransactionType: String? = null,
    val accountMap: Map<Long, AccountEntity> = emptyMap()
)

/**
 * Sliced UI State for Ledger Cash Flow KPI Summary
 */
@Immutable
data class LedgerKpiUiState(
    val monthTotalIncome: Double = 0.0,
    val monthTotalExpense: Double = 0.0,
    val monthNetFlow: Double = 0.0,
    val dailyCashFlow: Map<String, DailyCashFlowTuple> = emptyMap()
)

/**
 * Pre-grouped, immutable day section for the Ledger LazyColumn stream.
 * Computed on Dispatchers.Default in [LedgerViewModel] to avoid UI-thread grouping
 * and extra produceState layout passes.
 */
@Immutable
data class LedgerDayGroup(
    val dayKey: String,
    val dayTimestamp: Long,
    val dayHeaderTitle: String,
    val dayIncome: Double,
    val dayExpense: Double,
    val transactions: ImmutableList<JournalWithLegs>
)

/**
 * Sliced UI State for Ledger Transactions Journal Stream
 */
@Immutable
data class LedgerTransactionsUiState(
    val transactions: ImmutableList<JournalWithLegs> = persistentListOf(),
    val dayGroups: ImmutableList<LedgerDayGroup> = persistentListOf(),
    val accountMap: Map<Long, AccountEntity> = emptyMap(),
    val hasMore: Boolean = false,
    val isLoading: Boolean = true
)

