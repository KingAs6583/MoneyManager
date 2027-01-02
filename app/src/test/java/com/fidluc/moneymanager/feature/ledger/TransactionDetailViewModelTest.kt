package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.testutil.assertNoEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoin
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoinSuspend

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionDetailViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var envelopeRepo: EnvelopeRepository
    private lateinit var transactionRepo: TransactionRepository
    private lateinit var viewModel: TransactionDetailViewModel

    private var bankId: Long = 0L
    private var diningId: Long = 0L
    private var journalId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        envelopeRepo = EnvelopeRepository(envelopeDao, Dispatchers.Unconfined)
        transactionRepo = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )

        runBlocking {
            bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            diningId = accountRepo.createAccount(
                "Dining",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            journalId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(description = "Lunch", timestamp = 1_000L),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = diningId,
                        amount = 450.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 450.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
        }

        viewModel = TransactionDetailViewModel(
            journalId = journalId,
            transactionRepository = transactionRepo,
            accountRepository = accountRepo,
            envelopeRepository = envelopeRepo
        )
    }

    @After
    override fun tearDown() {
        cancelViewModelsAndJoin(viewModel)
        super.tearDown()
    }

    @Test
    fun uiState_loadsTransactionAndAccountMap() = runTest {
        val state = viewModel.uiState.first { !it.isLoading }
        assertNotNull(state.transaction)
        assertEquals("Lunch", state.transaction?.journal?.description)
        assertEquals(2, state.accountMap.size)
        assertEquals("Dining", state.accountMap[diningId]?.name)
    }

    @Test
    fun voidTransaction_marksJournalVoidedAndEmitsSuccessMessage() = runTest {
        viewModel.voidTransaction("Duplicate entry")
        val msg = viewModel.userMessage.first()
        assertTrue(msg.contains("voided", ignoreCase = true))

        val updated = ledgerDao.observeJournalWithLegs(journalId).first()
        assertNotNull(updated)
        assertTrue(updated!!.journal.isVoided)
    }

    @Test
    fun deleteTransaction_removesJournalAndEmitsMessage() = runTest {
        viewModel.deleteTransaction()
        val msg = viewModel.userMessage.first()
        assertTrue(msg.contains("deleted", ignoreCase = true))

        val deleted = ledgerDao.observeJournalWithLegs(journalId).first()
        assertNull(deleted)
    }

    @Test
    fun resolveTransactionEditTarget_incomeWithTds_routesToStandardTransaction() {
        val bank = AccountEntity(
            id = 1L,
            name = "HDFC Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val salary = AccountEntity(
            id = 2L,
            name = "Salary",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )
        val tds = AccountEntity(
            id = 9L,
            name = "Tax Withholding / Receivable",
            type = AccountType.ASSET,
            subType = AccountSubType.RECEIVABLE
        )
        val tx = JournalWithLegs(
            journal = JournalEntryEntity(
                id = 10L,
                description = "Monthly Salary",
                timestamp = 1_000L
            ),
            legs = listOf(
                LedgerEntryEntity(
                    journalId = 10L,
                    accountId = 1L,
                    amount = 900.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 10L,
                    accountId = 9L,
                    amount = 100.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 10L,
                    accountId = 2L,
                    amount = 1000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val target = resolveTransactionEditTarget(tx, mapOf(1L to bank, 2L to salary, 9L to tds))
        assertEquals(TransactionEditTarget.StandardTransaction, target)
    }

    @Test
    fun resolveTransactionEditTarget_emiWithInterestExpense_routesToFormalLoan() {
        val bank = AccountEntity(
            id = 1L,
            name = "HDFC Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val loan = AccountEntity(
            id = 3L,
            name = "Loan: Car Loan",
            type = AccountType.LIABILITY,
            subType = AccountSubType.LOAN
        )
        val interest = AccountEntity(
            id = 4L,
            name = "Loan Interest",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val tx = JournalWithLegs(
            journal = JournalEntryEntity(
                id = 20L,
                description = "Car Loan EMI",
                timestamp = 2_000L
            ),
            legs = listOf(
                LedgerEntryEntity(
                    journalId = 20L,
                    accountId = 3L,
                    amount = 8000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 20L,
                    accountId = 4L,
                    amount = 2000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 20L,
                    accountId = 1L,
                    amount = 10000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val target = resolveTransactionEditTarget(tx, mapOf(1L to bank, 3L to loan, 4L to interest))
        assertEquals(
            TransactionEditTarget.DebtOrLoan(accountId = 3L, isOpeningBalance = false),
            target
        )
    }

    @Test
    fun resolveTransactionEditTarget_openingBalance_routesToAccount() {
        val bank = AccountEntity(
            id = 1L,
            name = "HDFC Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val equity = AccountEntity(
            id = 5L,
            name = "Opening Balances Equity",
            type = AccountType.EQUITY,
            subType = AccountSubType.CAPITAL
        )
        val tx = JournalWithLegs(
            journal = JournalEntryEntity(
                id = 30L,
                description = "Opening Balance: HDFC Bank",
                timestamp = 3_000L
            ),
            legs = listOf(
                LedgerEntryEntity(
                    journalId = 30L,
                    accountId = 1L,
                    amount = 5000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 30L,
                    accountId = 5L,
                    amount = 5000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val target = resolveTransactionEditTarget(tx, mapOf(1L to bank, 5L to equity))
        assertEquals(TransactionEditTarget.Account(accountId = 1L), target)
    }

    @Test
    fun resolveTransactionEditTarget_equityLegWithExpense_doesNotMisrouteToAccount() {
        val bank = AccountEntity(
            id = 1L,
            name = "HDFC Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val equity = AccountEntity(
            id = 5L,
            name = "Capital",
            type = AccountType.EQUITY,
            subType = AccountSubType.CAPITAL
        )
        val expense = AccountEntity(
            id = 6L,
            name = "Fees",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val tx = JournalWithLegs(
            journal = JournalEntryEntity(
                id = 40L,
                description = "Adjustment with fee",
                timestamp = 4_000L
            ),
            legs = listOf(
                LedgerEntryEntity(
                    journalId = 40L,
                    accountId = 5L,
                    amount = 90.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 40L,
                    accountId = 6L,
                    amount = 10.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 40L,
                    accountId = 1L,
                    amount = 100.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val target =
            resolveTransactionEditTarget(tx, mapOf(1L to bank, 5L to equity, 6L to expense))
        assertEquals(TransactionEditTarget.StandardTransaction, target)
    }

    @Test
    fun isLoanOriginationDescription_matchesDisbursalAndOpeningOnly() {
        assertTrue(isLoanOriginationDescription("Loan disbursed from HDFC Bank"))
        assertTrue(isLoanOriginationDescription("Opening Balance: Loan: HDFC Bank"))
        assertFalse(isLoanOriginationDescription("EMI Payment #3"))
    }

    @Test
    fun resolveTransactionEditTarget_multiLegJournalRef_routesToMultiLegJournal() {
        val bank = AccountEntity(
            id = 1L,
            name = "HDFC Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val food = AccountEntity(
            id = 2L,
            name = "Food",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val gst = AccountEntity(
            id = 3L,
            name = "GST",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val tx = JournalWithLegs(
            journal = JournalEntryEntity(
                id = 50L,
                description = "Dinner with GST",
                referenceNo = TransactionRepository.MULTI_LEG_JOURNAL_REF,
                timestamp = 5_000L
            ),
            legs = listOf(
                LedgerEntryEntity(
                    journalId = 50L,
                    accountId = 2L,
                    amount = 100.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 50L,
                    accountId = 3L,
                    amount = 18.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 50L,
                    accountId = 1L,
                    amount = 118.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val target = resolveTransactionEditTarget(tx, mapOf(1L to bank, 2L to food, 3L to gst))
        assertEquals(TransactionEditTarget.MultiLegJournal, target)
    }

    @Test
    fun uiState_splitExpenseSingleJournal_surfacesFriendDebitLegsAsNonNavigableSplits() = runTest {
        val aliceId = accountRepo.createAccount(
            "Lent: Alice",
            AccountType.ASSET,
            AccountSubType.RECEIVABLE
        )
        val bobId = accountRepo.createAccount(
            "Receivable: Bob",
            AccountType.ASSET,
            AccountSubType.RECEIVABLE
        )
        val splitJournalId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                description = "Team Dinner",
                referenceNo = TransactionRepository.SPLIT_EXPENSE_REF,
                timestamp = 6_000L
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = diningId,
                    amount = 400.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = aliceId,
                    amount = 300.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bobId,
                    amount = 300.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 1000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        val splitVm = TransactionDetailViewModel(
            journalId = splitJournalId,
            transactionRepository = transactionRepo,
            accountRepository = accountRepo,
            envelopeRepository = envelopeRepo
        )
        try {
            val state = splitVm.uiState.first { !it.isLoading }
            assertEquals(2, state.linkedSplits.size)
            assertEquals("Alice", state.linkedSplits[0].description)
            assertEquals(300.0, state.linkedSplits[0].amount, 0.001)
            assertFalse(state.linkedSplits[0].isNavigable)
            assertEquals("Bob", state.linkedSplits[1].description)
            assertEquals(300.0, state.linkedSplits[1].amount, 0.001)
            assertFalse(state.linkedSplits[1].isNavigable)
        } finally {
            cancelViewModelsAndJoinSuspend(splitVm)
        }
    }

    @Test
    fun updateImportedTransactionAndRule_returnsFalseWhenSandboxRepositoryMissing() = runTest {
        val accepted = viewModel.updateImportedTransactionAndRule(
            newTitle = "Renamed",
            newCategoryId = diningId,
            isExpense = true,
            saveRule = false,
            rulePattern = ""
        )
        assertFalse(accepted)
    }

    @Test
    fun resolveTransactionEditTarget_statementImportP2p_routesToDebtOrLoan() {
        val bank = AccountEntity(
            id = 1L,
            name = "Main Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val receivable = AccountEntity(
            id = 42L,
            name = "Receivable: Alex",
            type = AccountType.ASSET,
            subType = AccountSubType.RECEIVABLE
        )
        val tx = JournalWithLegs(
            journal = JournalEntryEntity(
                id = 55L,
                timestamp = 1_720_000_000_000L,
                description = "UPI Alex",
                sourceType = com.fidluc.moneymanager.data.database.model.SourceType.STATEMENT_IMPORT
            ),
            legs = listOf(
                LedgerEntryEntity(
                    journalId = 55L,
                    accountId = 42L,
                    amount = 1500.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 55L,
                    accountId = 1L,
                    amount = 1500.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val target = resolveTransactionEditTarget(tx, mapOf(1L to bank, 42L to receivable))
        assertEquals(
            TransactionEditTarget.DebtOrLoan(accountId = 42L, isOpeningBalance = false),
            target
        )
    }

    @Test
    fun isLoanOriginationDescription_recognizesDirectToSellerDisbursal() {
        assertTrue(
            isLoanOriginationDescription("Loan disbursed to seller from Apex Bank")
        )
        assertTrue(
            isLoanOriginationDescription("Loan disbursed from HDFC Bank")
        )
    }

    @Test
    fun voidTransaction_emitsActionSuccessEvent() = runTest {
        viewModel.voidTransaction("Duplicate")
        val msg = viewModel.userMessage.first()
        assertTrue(msg.contains("voided", ignoreCase = true))
        val event = viewModel.actionSuccessEvent.first()
        assertEquals(Unit, event)
    }

    @Test
    fun deleteTransaction_emitsActionSuccessEvent() = runTest {
        viewModel.deleteTransaction()
        val msg = viewModel.userMessage.first()
        assertTrue(msg.contains("deleted", ignoreCase = true))
        val event = viewModel.actionSuccessEvent.first()
        assertEquals(Unit, event)
    }

    @Test
    fun voidTransaction_doubleTap_ignoredWhileInFlight() = runTest {
        val ioDispatcher = StandardTestDispatcher(testScheduler)
        val slowRepo = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ioDispatcher = ioDispatcher,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )
        val vm = TransactionDetailViewModel(
            journalId = journalId,
            transactionRepository = slowRepo,
            accountRepository = accountRepo,
            envelopeRepository = envelopeRepo
        )
        try {
            // Queue two rapid void calls before ioDispatcher runs the first
            vm.voidTransaction("First tap")
            vm.voidTransaction("Second tap")

            advanceUntilIdle()
            assertEquals(Unit, vm.actionSuccessEvent.first())
            assertTrue(vm.userMessage.first().contains("voided", ignoreCase = true))
            vm.userMessage.assertNoEvent(
                "Second rapid void must be rejected by guard without emitting a second message"
            )
            vm.actionSuccessEvent.assertNoEvent(
                "Second rapid void must not emit a second success event"
            )

            val original = ledgerDao.getJournalEntryById(journalId)
            assertTrue(original?.isVoided == true)
            val allJournals = ledgerDao.getAllJournalEntries()
            val reversals = allJournals.filter { it.reversalOfId == journalId }
            assertEquals("Only one reversal journal should be created", 1, reversals.size)
        } finally {
            cancelViewModelsAndJoinSuspend(vm)
        }
    }

    @Test
    fun voidTransaction_cancellationException_notSwallowedAndResetsGuard() = runTest {
        val ioDispatcher = StandardTestDispatcher(testScheduler)
        val slowRepo = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ioDispatcher = ioDispatcher,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )
        val vm = TransactionDetailViewModel(
            journalId = journalId,
            transactionRepository = slowRepo,
            accountRepository = accountRepo,
            envelopeRepository = envelopeRepo
        )
        try {
            vm.voidTransaction("Cancel while queued")
            // Cancel only the in-flight child job so viewModelScope stays alive for guard-reuse verification.
            vm.viewModelScope.coroutineContext[Job]!!.children.last().cancel()
            advanceUntilIdle()

            vm.userMessage.assertNoEvent("Cancelled void must not emit an error message")
            vm.actionSuccessEvent.assertNoEvent("Cancelled void must not emit a success event")
            assertFalse(
                "Cancelled void must not void the journal",
                ledgerDao.getJournalEntryById(journalId)?.isVoided == true
            )
            assertTrue(
                "Cancelled void must not create reversal journals",
                ledgerDao.getAllJournalEntries().none { it.reversalOfId == journalId }
            )

            // Guard must be released after cancellation so a follow-up void succeeds.
            vm.voidTransaction("Retry after cancel")
            advanceUntilIdle()
            assertEquals(Unit, vm.actionSuccessEvent.first())
            assertTrue(vm.userMessage.first().contains("voided", ignoreCase = true))
            assertTrue(ledgerDao.getJournalEntryById(journalId)?.isVoided == true)
        } finally {
            cancelViewModelsAndJoinSuspend(vm)
        }
    }

    @Test
    fun envelopeState_slicesEnvelopeAllocationsSeparatelyFromUiState() = runTest {
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Dining Bucket", targetMonthlyBudget = 5000.0)
        )
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = envId,
                journalEntryId = journalId,
                amount = -450.0,
                notes = "Lunch spend",
                timestamp = 1_000L,
                movementSource = EnvelopeTransactionEntity.SOURCE_EXPENSE_LINK
            )
        )

        val coreState = viewModel.uiState.first { !it.isLoading }
        val envState = viewModel.envelopeState.first { it.envelopeTransactions.isNotEmpty() }

        assertEquals("Lunch", coreState.transaction?.journal?.description)
        assertEquals(1, envState.envelopeTransactions.size)
        assertEquals("Dining Bucket", envState.envelopeMap[envId]?.name)
    }
}
