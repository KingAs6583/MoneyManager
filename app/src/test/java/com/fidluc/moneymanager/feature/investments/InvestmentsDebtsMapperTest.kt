package com.fidluc.moneymanager.feature.investments

import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.investments.UrgentObligationType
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
        debtType: DebtType = DebtType.BORROWED_FROM_OTHER,
        paymentDueDay: Int? = null,
        emiAmount: Double? = null,
        lastPaymentTimestamp: Long? = null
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
        currentBalance = currentBalance,
        paymentDueDay = paymentDueDay,
        emiAmount = emiAmount,
        lastPaymentTimestamp = lastPaymentTimestamp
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

    @Test
    fun buildDebtsTabUiState_activeFormalLoanDueWithin7Days_emitsUrgentObligation() {
        val todayDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
        val inThreeDaysDay = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 3)
        }.get(Calendar.DAY_OF_MONTH)

        val loanDueToday = sampleDebt(
            id = 10L,
            name = "HDFC Home Loan",
            dueDate = null,
            currentBalance = 500_000.0,
            status = DebtStatus.ACTIVE,
            debtType = DebtType.FORMAL_LOAN,
            paymentDueDay = todayDay,
            emiAmount = 18_500.0
        )
        val loanWithoutEmiFallback = sampleDebt(
            id = 11L,
            name = "Axis Personal Loan",
            dueDate = null,
            currentBalance = 42_000.0,
            status = DebtStatus.ACTIVE,
            debtType = DebtType.FORMAL_LOAN,
            paymentDueDay = inThreeDaysDay,
            emiAmount = null
        )

        val state = InvestmentsMappers.buildDebtsTabUiState(
            cards = emptyList(),
            liabilities = emptyList(),
            debtSummaries = listOf(loanDueToday, loanWithoutEmiFallback),
            query = "",
            totalAssets = 0.0
        )

        val urgentToday = state.urgentObligations.first { it.id == "loan_10" }
        assertEquals(UrgentObligationType.FORMAL_LOAN, urgentToday.type)
        assertEquals("Due Today", urgentToday.badgeText)
        assertEquals(18_500.0, urgentToday.amount, 0.001)
        assertFalse(urgentToday.isOverdue)

        val urgentFallback = state.urgentObligations.first { it.id == "loan_11" }
        assertEquals(UrgentObligationType.FORMAL_LOAN, urgentFallback.type)
        assertEquals("Due in 3d", urgentFallback.badgeText)
        assertEquals("Loan EMI • Amount not set", urgentFallback.subtitle)
        assertEquals(0.0, urgentFallback.amount, 0.001)
    }

    @Test
    fun buildDebtsTabUiState_formalLoanSettledOrZeroBalanceOrFarDueDay_omittedFromUrgent() {
        val todayDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
        val farDueDay = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 15)
        }.get(Calendar.DAY_OF_MONTH)

        val settledLoan = sampleDebt(
            id = 20L,
            name = "Settled Auto Loan",
            dueDate = null,
            currentBalance = 25_000.0,
            status = DebtStatus.SETTLED,
            debtType = DebtType.FORMAL_LOAN,
            paymentDueDay = todayDay,
            emiAmount = 5_000.0
        )
        val zeroBalanceLoan = sampleDebt(
            id = 21L,
            name = "Paid Off Loan",
            dueDate = null,
            currentBalance = 0.0,
            status = DebtStatus.ACTIVE,
            debtType = DebtType.FORMAL_LOAN,
            paymentDueDay = todayDay,
            emiAmount = 5_000.0
        )
        val farDueLoan = sampleDebt(
            id = 22L,
            name = "Far Due Loan",
            dueDate = null,
            currentBalance = 100_000.0,
            status = DebtStatus.ACTIVE,
            debtType = DebtType.FORMAL_LOAN,
            paymentDueDay = farDueDay,
            emiAmount = 10_000.0
        )

        val state = InvestmentsMappers.buildDebtsTabUiState(
            cards = emptyList(),
            liabilities = emptyList(),
            debtSummaries = listOf(settledLoan, zeroBalanceLoan, farDueLoan),
            query = "",
            totalAssets = 0.0
        )

        assertTrue(state.urgentObligations.none { it.type == UrgentObligationType.FORMAL_LOAN })
    }

    @Test
    fun buildDebtsTabUiState_formalLoanAlreadyPaidThisMonth_omittedFromUrgent() {
        val todayDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
        val paidThisMonthTs = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val paidLoan = sampleDebt(
            id = 30L,
            name = "HDFC Home Loan",
            dueDate = null,
            currentBalance = 1_500_000.0,
            status = DebtStatus.ACTIVE,
            debtType = DebtType.FORMAL_LOAN,
            paymentDueDay = todayDay,
            emiAmount = 25_000.0,
            lastPaymentTimestamp = paidThisMonthTs
        )

        val state = InvestmentsMappers.buildDebtsTabUiState(
            cards = emptyList(),
            liabilities = emptyList(),
            debtSummaries = listOf(paidLoan),
            query = "",
            totalAssets = 0.0
        )

        assertTrue(state.urgentObligations.none { it.id == "loan_30" })
    }
}
