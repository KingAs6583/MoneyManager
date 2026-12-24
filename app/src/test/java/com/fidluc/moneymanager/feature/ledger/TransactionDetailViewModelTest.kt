package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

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
        viewModel.viewModelScope.cancel()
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
}
