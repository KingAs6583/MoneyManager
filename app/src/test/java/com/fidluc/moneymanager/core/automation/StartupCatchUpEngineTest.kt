package com.fidluc.moneymanager.core.automation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class StartupCatchUpEngineTest : BaseDatabaseTest() {

    private lateinit var appConfigDataStore: AppConfigDataStore
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var engine: StartupCatchUpEngine
    private val testDispatcher = UnconfinedTestDispatcher()

    private var bankAccountId: Long = 0
    private var expenseCategoryId: Long = 0

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        appConfigDataStore = AppConfigDataStore(context)

        transactionRepository = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao
        )

        engine = StartupCatchUpEngine(
            appConfigDataStore = appConfigDataStore,
            envelopeDao = envelopeDao,
            accountDao = accountDao,
            recurringTransactionDao = recurringTransactionDao,
            transactionRepository = transactionRepository,
            defaultDispatcher = testDispatcher
        )

        runTest(testDispatcher) {
            appConfigDataStore.clear()
            bankAccountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Bank Account",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            expenseCategoryId = accountDao.insertAccount(
                AccountEntity(
                    name = "Utilities Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
        }
    }

    @Test
    fun catchUpIfNecessary_onFirstLaunch_setsBaselineWithoutPosting() = runTest(testDispatcher) {
        assertEquals(0L, appConfigDataStore.lastCatchUpTimestampFlow.first())

        engine.catchUpIfNecessary()

        val baseline = appConfigDataStore.lastCatchUpTimestampFlow.first()
        assertTrue("Baseline timestamp should be initialized on first launch", baseline > 0L)

        // No transactions should be created on baseline setup
        val journals = ledgerDao.observeRecentTransactions(10).first()
        assertTrue(journals.isEmpty())
    }

    @Test
    fun catchUpIfNecessary_dueRecurringTransaction_autoPostsAndAdvancesNextDate() =
        runTest(testDispatcher) {
            val now = System.currentTimeMillis()
            val twoDaysAgo = now - TimeUnit.DAYS.toMillis(2)

            // Set last catch up timestamp to 3 days ago
            appConfigDataStore.setLastCatchUpTimestamp(now - TimeUnit.DAYS.toMillis(3))

            // Recurring subscription due 2 days ago
            val recurringId = recurringTransactionDao.insertRecurring(
                RecurringTransactionEntity(
                    title = "Monthly Internet Bill",
                    amount = 1200.0,
                    fromAccountId = bankAccountId,
                    toAccountId = expenseCategoryId,
                    frequency = RecurrenceFrequency.MONTHLY,
                    nextDueDate = twoDaysAgo,
                    autoPost = true,
                    isActive = true
                )
            )

            engine.catchUpIfNecessary()

            // Transaction should be posted in ledger
            val journals = ledgerDao.observeRecentTransactions(10).first()
            assertEquals(1, journals.size)
            assertEquals("Monthly Internet Bill", journals[0].journal.description)

            // Next due date on recurring rule should have advanced into the future
            val updatedRecurring = recurringTransactionDao.getRecurringById(recurringId)
            assertTrue(
                "Next due date must advance after auto-post",
                (updatedRecurring?.nextDueDate ?: 0L) > twoDaysAgo
            )
        }

    @Test
    fun catchUpIfNecessary_idempotentWhenRunAgainSameDay_skipsDuplicatePosting() =
        runTest(testDispatcher) {
            val now = System.currentTimeMillis()
            appConfigDataStore.setLastCatchUpTimestamp(now)

            engine.catchUpIfNecessary()

            val journals = ledgerDao.observeRecentTransactions(10).first()
            assertTrue(journals.isEmpty())
        }

    @Test
    fun catchUpIfNecessary_nonMonthlyLoanLinkedRule_doesNotPost() = runTest(testDispatcher) {
        val debtLoanRepo = com.fidluc.moneymanager.data.repository.DebtLoanRepository(
            debtLoanDao = debtLoanDao,
            accountDao = accountDao,
            ledgerDao = ledgerDao,
            ioDispatcher = testDispatcher
        )
        val loanId = debtLoanRepo.createLoanWithLedgerEntry(
            counterpartyName = "ICICI Car Loan",
            debtType = com.fidluc.moneymanager.data.database.model.DebtType.FORMAL_LOAN,
            amount = 300_000.0,
            bankAccountId = bankAccountId
        )
        val loanAccountId = debtLoanRepo.getDebtLoanById(loanId)!!.accountId
        val engineWithLoans = StartupCatchUpEngine(
            appConfigDataStore = appConfigDataStore,
            envelopeDao = envelopeDao,
            accountDao = accountDao,
            recurringTransactionDao = recurringTransactionDao,
            transactionRepository = transactionRepository,
            debtLoanRepository = debtLoanRepo,
            defaultDispatcher = testDispatcher
        )

        val now = System.currentTimeMillis()
        val twoDaysAgo = now - TimeUnit.DAYS.toMillis(2)
        appConfigDataStore.setLastCatchUpTimestamp(now - TimeUnit.DAYS.toMillis(3))

        val recurringId = recurringTransactionDao.insertRecurring(
            RecurringTransactionEntity(
                title = "Weekly Loan EMI",
                amount = 5000.0,
                fromAccountId = bankAccountId,
                toAccountId = loanAccountId,
                debtLoanId = loanId,
                frequency = RecurrenceFrequency.WEEKLY,
                nextDueDate = twoDaysAgo,
                autoPost = true,
                isActive = true
            )
        )
        val validRuleId = recurringTransactionDao.insertRecurring(
            RecurringTransactionEntity(
                title = "Valid Monthly Subscription",
                amount = 999.0,
                fromAccountId = bankAccountId,
                toAccountId = expenseCategoryId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = twoDaysAgo,
                autoPost = true,
                isActive = true
            )
        )

        val journalsBefore = ledgerDao.observeRecentTransactions(10).first().size
        engineWithLoans.catchUpIfNecessary()
        val journalsAfter = ledgerDao.observeRecentTransactions(10).first()

        // Only the valid rule should post; the invalid weekly loan rule is deactivated safely.
        assertEquals(journalsBefore + 1, journalsAfter.size)
        assertTrue(journalsAfter.any { it.journal.description == "Valid Monthly Subscription" })
        val unchangedRule = recurringTransactionDao.getRecurringById(recurringId)
        assertEquals(twoDaysAgo, unchangedRule?.nextDueDate)
        assertEquals(false, unchangedRule?.isActive)
        val executedValidRule = recurringTransactionDao.getRecurringById(validRuleId)
        assertTrue((executedValidRule?.nextDueDate ?: 0L) > twoDaysAgo)
    }

    @Test
    fun catchUp_creditCardExpenseRule_postsExpenseWithEnvelopeAllocation() =
        runTest(testDispatcher) {
            val ccAccountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Test Credit Card",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.CREDIT_CARD
                )
            )
            val envelopeId = envelopeDao.insertEnvelope(
                com.fidluc.moneymanager.data.database.entity.EnvelopeEntity(name = "Subscriptions")
            )
            val now = System.currentTimeMillis()
            val twoDaysAgo = now - TimeUnit.DAYS.toMillis(2)
            appConfigDataStore.setLastCatchUpTimestamp(now - TimeUnit.DAYS.toMillis(3))

            recurringTransactionDao.insertRecurring(
                RecurringTransactionEntity(
                    title = "Card Streaming Bill",
                    amount = 499.0,
                    fromAccountId = ccAccountId,
                    toAccountId = expenseCategoryId,
                    envelopeId = envelopeId,
                    frequency = RecurrenceFrequency.MONTHLY,
                    nextDueDate = twoDaysAgo,
                    autoPost = true,
                    isActive = true
                )
            )

            engine.catchUpIfNecessary()

            val posted = ledgerDao.observeRecentTransactions(10).first()
                .firstOrNull { it.journal.description == "Card Streaming Bill" }
            assertTrue("Expected credit-card expense journal to be posted", posted != null)
            val expenseLeg = posted!!.legs.firstOrNull { it.accountId == expenseCategoryId }
            assertEquals(envelopeId, expenseLeg?.envelopeId)
        }
}
