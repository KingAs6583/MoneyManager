package com.fidluc.moneymanager.feature.accounts

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoin
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoinSuspend

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDetailViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var envelopeRepository: EnvelopeRepository
    private lateinit var viewModel: AccountDetailViewModel
    private var accountId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        accountRepository = AccountRepository(accountDao)
        transactionRepository =
            TransactionRepository(
                ledgerDao,
                accountDao,
                investmentTradeDao,
                investmentDao,
                ledgerAnalyticsDao = ledgerAnalyticsDao
            )
        envelopeRepository = EnvelopeRepository(envelopeDao)

        runBlocking {
            accountId = accountRepository.createAccount(
                name = "HDFC Checking",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        }

        viewModel = AccountDetailViewModel(
            accountId = accountId,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository
        )
    }

    @After
    fun tearDownViewModel() {
        cancelViewModelsAndJoin(viewModel)
    }

    @Test
    fun headerUiState_observesAccountDetailsCorrectly() = runTest {
        val state = viewModel.headerUiState.first { it.account != null }
        assertNotNull(state.account)
        assertEquals("HDFC Checking", state.account?.name)
        assertEquals(0.0, state.balance, 0.001)
    }

    @Test
    fun headerUiState_computesOpeningAndClosingCarryOverInMonthAndHidesInAllTime() = runTest {
        val foodId = accountRepository.createAccount(
            name = "Food",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val salaryId = accountRepository.createAccount(
            name = "Salary",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )

        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.DAY_OF_MONTH, 10)
        val currentMonthTs = cal.timeInMillis
        cal.add(java.util.Calendar.MONTH, -1)
        val prevMonthTs = cal.timeInMillis

        // Previous month: +10,000 income
        transactionRepository.recordIncome(
            amount = 10000.0,
            toAccountId = accountId,
            categoryAccountId = salaryId,
            description = "Last Month Salary",
            timestamp = prevMonthTs
        )
        // Current month: -2,500 expense
        transactionRepository.recordExpense(
            amount = 2500.0,
            fromAccountId = accountId,
            categoryAccountId = foodId,
            envelopeId = null,
            description = "Groceries",
            timestamp = currentMonthTs
        )

        viewModel.setViewMode(AccountDetailViewMode.MONTH)
        val monthState = viewModel.headerUiState.first {
            it.viewMode == AccountDetailViewMode.MONTH && it.openingBalance > 0.0
        }
        assertEquals(true, monthState.showCarryOver)
        assertEquals(10000.0, monthState.openingBalance, 0.01)
        assertEquals(7500.0, monthState.closingBalance, 0.01)

        viewModel.setViewMode(AccountDetailViewMode.ALL_TIME)
        val allTimeState = viewModel.headerUiState.first {
            it.viewMode == AccountDetailViewMode.ALL_TIME
        }
        assertEquals(false, allTimeState.showCarryOver)
    }

    @Test
    fun payablePersonAccount_defaultsToMonthAndShowsYouOweInShareText() = runTest {
        val payableId = accountRepository.createAccount(
            name = "Rahul",
            type = AccountType.LIABILITY,
            subType = AccountSubType.PAYABLE
        )
        val cashId = accountRepository.createAccount(
            name = "Cash",
            type = AccountType.ASSET,
            subType = AccountSubType.CASH
        )
        transactionRepository.recordTransfer(
            amount = 1500.0,
            fromAccountId = payableId,
            toAccountId = cashId,
            description = "Borrowed from Rahul"
        )

        val personVm = AccountDetailViewModel(
            accountId = payableId,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository
        )
        try {
            val state = personVm.headerUiState.first {
                it.account != null && it.viewMode == AccountDetailViewMode.MONTH && it.balance > 0.0
            }
            assertEquals(true, state.isPersonAccount)
            assertEquals(AccountDetailViewMode.MONTH, state.viewMode)
            val shareText = personVm.buildShareableStatementText("₹")
            org.junit.Assert.assertTrue(
                "Expected 'You Owe' in share text for positive PAYABLE balance, got:\n$shareText",
                shareText.contains("You Owe: ₹1,500.00")
            )
        } finally {
            cancelViewModelsAndJoinSuspend(personVm)
        }
    }

    @Test
    fun payCreditCardBill_validatesAccountAndNonFiniteAmount() = runTest {
        viewModel.payCreditCardBill(fromBankAccountId = 0L, amount = 100.0, notes = "")
        assertEquals(
            "Please select a source bank or cash account.",
            viewModel.userMessage.first()
        )

        viewModel.payCreditCardBill(
            fromBankAccountId = accountId,
            amount = Double.POSITIVE_INFINITY,
            notes = ""
        )
        assertEquals(
            "Payment amount must be greater than zero.",
            viewModel.userMessage.first()
        )
    }

    @Test
    fun dayModeLabel_respectsSettingsDateFormatFlow() = runTest {
        val patternFlow = MutableStateFlow("yyyy-MM-dd")
        val formattedVm = AccountDetailViewModel(
            accountId = accountId,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository,
            dateFormatPatternFlow = patternFlow
        )
        try {
            val state = formattedVm.headerUiState.first {
                it.selectedDateLabel.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))
            }
            assertEquals(AccountDetailViewMode.DAY, state.viewMode)
        } finally {
            cancelViewModelsAndJoinSuspend(formattedVm)
        }
    }

    @Test
    fun categorySlicesTabUiState_groupsIntoFourSectionsWithPerSectionPercentages() = runTest {
        val foodId = accountRepository.createAccount(
            name = "Food",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val salaryId = accountRepository.createAccount(
            name = "Salary",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )
        val friendId = accountRepository.createAccount(
            name = "Asha",
            type = AccountType.ASSET,
            subType = AccountSubType.RECEIVABLE
        )
        val savingsId = accountRepository.createAccount(
            name = "Savings",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )

        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 12)
        }
        val ts = cal.timeInMillis

        transactionRepository.recordExpense(
            amount = 500.0,
            fromAccountId = accountId,
            categoryAccountId = foodId,
            envelopeId = null,
            description = "Dinner",
            timestamp = ts
        )
        transactionRepository.recordIncome(
            amount = 2000.0,
            toAccountId = accountId,
            categoryAccountId = salaryId,
            description = "Salary",
            timestamp = ts
        )
        transactionRepository.recordTransfer(
            amount = 750.0,
            fromAccountId = accountId,
            toAccountId = friendId,
            description = "Lent to Asha",
            timestamp = ts
        )
        transactionRepository.recordTransfer(
            amount = 1000.0,
            fromAccountId = accountId,
            toAccountId = savingsId,
            description = "Move to Savings",
            timestamp = ts
        )

        viewModel.setViewMode(AccountDetailViewMode.MONTH)
        val state = viewModel.categorySlicesTabUiState.first { it.sections.size == 4 }

        assertEquals(
            listOf(
                AccountSliceGroup.EXPENSES,
                AccountSliceGroup.INCOME,
                AccountSliceGroup.PEOPLE_P2P,
                AccountSliceGroup.TRANSFERS_AND_LOANS
            ),
            state.sections.map { it.group }
        )
        state.sections.forEach { section ->
            assertEquals(100.0, section.items.sumOf { it.percentageOfTotal }, 0.01)
        }
        val p2pItem =
            state.sections.first { it.group == AccountSliceGroup.PEOPLE_P2P }.items.single()
        assertEquals("Receivable", p2pItem.subTypeLabel)
        assertEquals("Paid to", p2pItem.directionLabel)
        assertEquals(true, p2pItem.isOutflow)
    }

    @Test
    fun categorySlicesTabUiState_liabilityAccountLabelsBankRepaymentAsPaidFrom() = runTest {
        val cardId = accountRepository.createAccount(
            name = "Visa Signature",
            type = AccountType.LIABILITY,
            subType = AccountSubType.CREDIT_CARD
        )
        val foodId = accountRepository.createAccount(
            name = "Dining",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 15)
        }
        val ts = cal.timeInMillis

        // Expense charged to credit card (DEBIT Expense, CREDIT Card)
        transactionRepository.recordExpense(
            amount = 1200.0,
            fromAccountId = cardId,
            categoryAccountId = foodId,
            envelopeId = null,
            description = "Card Dinner",
            timestamp = ts
        )
        // Bank repayment to credit card (DEBIT Card, CREDIT Bank)
        transactionRepository.recordTransfer(
            amount = 800.0,
            fromAccountId = accountId,
            toAccountId = cardId,
            description = "Card Bill Payment",
            timestamp = ts
        )

        val cardVm = AccountDetailViewModel(
            accountId = cardId,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository
        )
        try {
            cardVm.setViewMode(AccountDetailViewMode.MONTH)
            val state = cardVm.categorySlicesTabUiState.first { it.sections.size == 2 }
            val expenseItem =
                state.sections.first { it.group == AccountSliceGroup.EXPENSES }.items.single()
            assertEquals(true, expenseItem.isOutflow)
            assertEquals("", expenseItem.directionLabel)

            val transferItem =
                state.sections.first { it.group == AccountSliceGroup.TRANSFERS_AND_LOANS }.items.single()
            assertEquals(false, transferItem.isOutflow)
            assertEquals("Paid from", transferItem.directionLabel)
            assertEquals("Bank", transferItem.subTypeLabel)
        } finally {
            cancelViewModelsAndJoinSuspend(cardVm)
        }
    }

    @Test
    fun categorySlicesTabUiState_twoWayTransfersComputePerDirectionPercentages() = runTest {
        val iciciId = accountRepository.createAccount(
            name = "ICICI Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val sbiId = accountRepository.createAccount(
            name = "SBI Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val ts = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 15)
        }.timeInMillis

        // Inflows into HDFC: ICICI 750 + SBI 250 = 1000
        transactionRepository.recordTransfer(
            amount = 750.0,
            fromAccountId = iciciId,
            toAccountId = accountId,
            description = "ICICI In",
            timestamp = ts
        )
        transactionRepository.recordTransfer(
            amount = 250.0,
            fromAccountId = sbiId,
            toAccountId = accountId,
            description = "SBI In",
            timestamp = ts
        )
        // Outflows from HDFC: ICICI 400 + SBI 100 = 500
        transactionRepository.recordTransfer(
            amount = 400.0,
            fromAccountId = accountId,
            toAccountId = iciciId,
            description = "ICICI Out",
            timestamp = ts
        )
        transactionRepository.recordTransfer(
            amount = 100.0,
            fromAccountId = accountId,
            toAccountId = sbiId,
            description = "SBI Out",
            timestamp = ts
        )

        viewModel.setViewMode(AccountDetailViewMode.MONTH)
        val state = viewModel.categorySlicesTabUiState.first { state ->
            state.sections.any { it.group == AccountSliceGroup.TRANSFERS_AND_LOANS && it.items.size == 4 }
        }
        val section = state.sections.first { it.group == AccountSliceGroup.TRANSFERS_AND_LOANS }
        assertEquals(1000.0, section.totalIn, 0.001)
        assertEquals(500.0, section.totalOut, 0.001)
        assertEquals(
            100.0,
            section.items.filter { it.directionKey == "IN" }.sumOf { it.percentageOfTotal },
            0.01
        )
        assertEquals(
            100.0,
            section.items.filter { it.directionKey == "OUT" }.sumOf { it.percentageOfTotal },
            0.01
        )
        assertEquals(
            75.0,
            section.items.first { it.categoryId == iciciId && it.directionKey == "IN" }.percentageOfTotal,
            0.01
        )
        assertEquals(
            80.0,
            section.items.first { it.categoryId == iciciId && it.directionKey == "OUT" }.percentageOfTotal,
            0.01
        )
    }

    @Test
    fun monthlyFlowTabUiState_accumulatesChronologicalBalancesAndRespectsFyVsAllMonths() = runTest {
        val salaryId = accountRepository.createAccount(
            name = "Salary",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )
        val foodId = accountRepository.createAccount(
            name = "Food",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val fyContext = com.fidluc.moneymanager.core.utils.FiscalYearContext(
            com.fidluc.moneymanager.core.utils.FiscalYearStartMonth.APRIL
        )
        val (fyStart, _) = fyContext.getFiscalYearRange(System.currentTimeMillis())

        val prevFyTs = fyStart - 10L * 24L * 60L * 60L * 1000L
        val m1Ts = fyStart + 5L * 24L * 60L * 60L * 1000L
        val m2Ts = fyStart + 40L * 24L * 60L * 60L * 1000L

        transactionRepository.recordIncome(
            amount = 10_000.0,
            toAccountId = accountId,
            categoryAccountId = salaryId,
            description = "Prev FY",
            timestamp = prevFyTs
        )
        transactionRepository.recordIncome(
            amount = 5_000.0,
            toAccountId = accountId,
            categoryAccountId = salaryId,
            description = "Month 1 In",
            timestamp = m1Ts
        )
        transactionRepository.recordExpense(
            amount = 2_000.0,
            fromAccountId = accountId,
            categoryAccountId = foodId,
            envelopeId = null,
            description = "Month 2 Out",
            timestamp = m2Ts
        )

        val fyState = viewModel.monthlyFlowTabUiState.first { !it.isLoading && it.rows.size == 2 }
        assertEquals(AccountFlowRange.FY, fyState.range)
        // Newest month first: Month 2 closing = 10k (opening) + 5k - 2k = 13k; Month 1 closing = 15k
        assertEquals(13_000.0, fyState.rows[0].closingBalance, 0.001)
        assertEquals(-2_000.0, fyState.rows[0].netDelta, 0.001)
        assertEquals(15_000.0, fyState.rows[1].closingBalance, 0.001)
        assertEquals(5_000.0, fyState.rows[1].netDelta, 0.001)

        viewModel.setFlowRange(AccountFlowRange.ALL_MONTHS)
        val allState =
            viewModel.monthlyFlowTabUiState.first { it.range == AccountFlowRange.ALL_MONTHS && it.rows.size == 3 }
        assertEquals(13_000.0, allState.rows[0].closingBalance, 0.001)
        assertEquals(10_000.0, allState.rows[2].closingBalance, 0.001)
    }

    @Test
    fun monthlyFlowTabUiState_creditCardMapsChargesPaymentsAndBalDelta() = runTest {
        val cardId = accountRepository.createAccount(
            name = "Axis Card",
            type = AccountType.LIABILITY,
            subType = AccountSubType.CREDIT_CARD
        )
        val diningId = accountRepository.createAccount(
            name = "Dining",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val fyContext = com.fidluc.moneymanager.core.utils.FiscalYearContext(
            com.fidluc.moneymanager.core.utils.FiscalYearStartMonth.APRIL
        )
        val (fyStart, _) = fyContext.getFiscalYearRange(System.currentTimeMillis())
        val ts = fyStart + 10L * 24L * 60L * 60L * 1000L

        transactionRepository.recordExpense(
            amount = 3_000.0,
            fromAccountId = cardId,
            categoryAccountId = diningId,
            envelopeId = null,
            description = "Card Charge",
            timestamp = ts
        )
        transactionRepository.recordTransfer(
            amount = 1_200.0,
            fromAccountId = accountId,
            toAccountId = cardId,
            description = "Card Bill Payment",
            timestamp = ts + 1000
        )

        val cardVm = AccountDetailViewModel(
            accountId = cardId,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository
        )
        try {
            val state = cardVm.monthlyFlowTabUiState.first { !it.isLoading && it.rows.size == 1 }
            assertEquals(true, state.isLiability)
            val row = state.rows.single()
            assertEquals(3_000.0, row.primaryIn, 0.001)
            assertEquals(1_200.0, row.primaryOut, 0.001)
            assertEquals(1_800.0, row.netDelta, 0.001)
            assertEquals(1_800.0, row.closingBalance, 0.001)
        } finally {
            cancelViewModelsAndJoinSuspend(cardVm)
        }
    }

    @Test
    fun jumpToMonth_setsMonthModeAndMovesCalendar() = runTest {
        viewModel.jumpToMonth("2026-11")
        val header = viewModel.headerUiState.first {
            it.viewMode == AccountDetailViewMode.MONTH && it.selectedDateLabel.contains("2026")
        }
        assertEquals(AccountDetailViewMode.MONTH, header.viewMode)
        val cal =
            java.util.Calendar.getInstance().apply { timeInMillis = header.selectedDateMillis }
        assertEquals(2026, cal.get(java.util.Calendar.YEAR))
        assertEquals(java.util.Calendar.NOVEMBER, cal.get(java.util.Calendar.MONTH))
        assertEquals(1, cal.get(java.util.Calendar.DAY_OF_MONTH))
    }

    @Test
    fun categorySlicesTabUiState_expensesSectionNetsOutRefundWhileKeepingGrossPercentages() =
        runTest {
            val foodId = accountRepository.createAccount(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
            val shoppingId = accountRepository.createAccount(
                name = "Shopping",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
            val ts = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.DAY_OF_MONTH, 15)
            }.timeInMillis

            // Expense 1000 + net refund -200 => net total 800, gross abs denominator 1200
            transactionRepository.recordExpense(
                amount = 1_000.0,
                fromAccountId = accountId,
                categoryAccountId = foodId,
                envelopeId = null,
                description = "Groceries",
                timestamp = ts
            )
            transactionRepository.recordTransfer(
                amount = 200.0,
                fromAccountId = shoppingId,
                toAccountId = accountId,
                description = "Item Refund",
                timestamp = ts
            )

            viewModel.setViewMode(AccountDetailViewMode.MONTH)
            val state = viewModel.categorySlicesTabUiState.first { ui ->
                ui.sections.any { it.group == AccountSliceGroup.EXPENSES && it.items.size == 2 }
            }
            val section = state.sections.first { it.group == AccountSliceGroup.EXPENSES }
            assertEquals(800.0, section.totalAmount, 0.001)
            assertEquals(100.0, section.items.sumOf { it.percentageOfTotal }, 0.01)
            val refundItem = section.items.first { it.categoryId == shoppingId }
            assertEquals("Refund", refundItem.directionLabel)
            assertEquals(false, refundItem.isOutflow)
            assertEquals((200.0 / 1200.0) * 100.0, refundItem.percentageOfTotal, 0.01)
        }
}
