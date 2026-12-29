package com.fidluc.moneymanager.feature.investments

import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class InvestmentsDebtsMapperTest {

    private fun sampleDebt(
        id: Long,
        name: String,
        dueDate: Long?,
        currentBalance: Double = 1_000.0,
        status: DebtStatus = DebtStatus.ACTIVE,
        debtType: DebtType = DebtType.BORROWED_FROM_OTHER
    ) = DebtLoanSummaryTuple(
        id = id,
        accountId = id + 100L,
        counterpartyName = name,
        debtType = debtType,
        principalAmount = currentBalance,
        interestRate = 0.0,
        startDate = 0L,
        dueDate = dueDate,
        status = status,
        notes = "",
        currentBalance = currentBalance
    )

    @Test
    fun buildDebtsTabUiState_debtDueEarlierTodayMatchesUrgentBadgeAndIsNotSortedAsOverdue() {
        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 1)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val yesterday = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -1)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val inThreeDays = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 3)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Higher balance on dueToday so raw tie-breaking would have put it ahead if treated overdue
        val dueTodayDebt = sampleDebt(
            id = 1L,
            name = "Due Today",
            dueDate = startOfToday,
            currentBalance = 5_000.0
        )
        val overdueDebt = sampleDebt(
            id = 2L,
            name = "Yesterday Overdue",
            dueDate = yesterday,
            currentBalance = 500.0
        )
        val upcomingDebt = sampleDebt(
            id = 3L,
            name = "In Three Days",
            dueDate = inThreeDays,
            currentBalance = 2_000.0
        )

        val state = InvestmentsMappers.buildDebtsTabUiState(
            cards = emptyList(),
            liabilities = emptyList(),
            debtSummaries = listOf(upcomingDebt, dueTodayDebt, overdueDebt),
            query = "",
            totalAssets = 0.0
        )

        val urgentToday = state.urgentObligations.first { it.targetId == 1L }
        assertFalse(urgentToday.isOverdue)
        assertEquals("Due Today", urgentToday.badgeText)

        val urgentYesterday = state.urgentObligations.first { it.targetId == 2L }
        assertTrue(urgentYesterday.isOverdue)

        // Ordering: overdue (yesterday) must come before Due Today, which comes before in-3-days
        assertEquals(listOf(2L, 1L, 3L), state.borrowedDebts.map { it.id })
    }
}
