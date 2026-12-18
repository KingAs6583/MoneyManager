package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class CalendarRecurringOccurrence(
    val ruleId: Long,
    val title: String,
    val amount: Double,
    val isIncome: Boolean,
    val isTransfer: Boolean,
    val occurrenceMillis: Long
)

@Immutable
data class CalendarDueEvent(
    val id: Long,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val isCreditCard: Boolean,
    val isReceivable: Boolean,
    val debtLoanId: Long? = null,
    val accountId: Long? = null
)

@Immutable
data class CalendarDayCell(
    val dayOfMonth: Int,
    val year: Int,
    val monthIndex: Int,
    val dateKey: String,
    val dayStartMillis: Long,
    val isCurrentMonth: Boolean,
    val isToday: Boolean,
    val incomeAmount: Double = 0.0,
    val expenseAmount: Double = 0.0,
    val recurringCount: Int = 0,
    val dueCount: Int = 0
)

@Immutable
data class CalendarHeaderUiState(
    val monthLabel: String = "",
    val monthMillis: Long = System.currentTimeMillis(),
    val firstDayOfWeek: FirstDayOfWeek = FirstDayOfWeek.MONDAY,
    val monthTotalIncome: Double = 0.0,
    val monthTotalExpense: Double = 0.0,
    val monthNetFlow: Double = 0.0,
    val showTransactions: Boolean = true,
    val showRecurring: Boolean = false,
    val showDueDates: Boolean = false
) {
    val isAllEnabled: Boolean
        get() = showTransactions && showRecurring && showDueDates
}

@Immutable
data class CalendarGridUiState(
    val cells: ImmutableList<CalendarDayCell> = persistentListOf(),
    val selectedDateKey: String? = null,
    val isLoading: Boolean = true
)

@Immutable
data class CalendarDaySheetUiState(
    val dateKey: String = "",
    val dateMillis: Long = 0L,
    val transactions: ImmutableList<JournalWithLegs> = persistentListOf(),
    val accountMap: Map<Long, AccountEntity> = emptyMap(),
    val recurringItems: ImmutableList<CalendarRecurringOccurrence> = persistentListOf(),
    val dueEvents: ImmutableList<CalendarDueEvent> = persistentListOf(),
    val isLoading: Boolean = false
)
