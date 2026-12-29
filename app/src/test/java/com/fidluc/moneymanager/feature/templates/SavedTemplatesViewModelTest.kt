package com.fidluc.moneymanager.feature.templates

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.feature.qalab.QaIntegrityAuditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SavedTemplatesViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var bookmarkRepo: TransactionBookmarkRepository
    private lateinit var accountRepo: AccountRepository
    private lateinit var envelopeRepo: EnvelopeRepository
    private lateinit var viewModel: SavedTemplatesViewModel

    private var bankId: Long = 0L
    private var coffeeId: Long = 0L
    private var templateId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        bookmarkRepo = TransactionBookmarkRepository(
            bookmarkDao = transactionBookmarkDao,
            ledgerDao = ledgerDao,
            ioDispatcher = Dispatchers.Unconfined
        )
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        envelopeRepo = EnvelopeRepository(envelopeDao, Dispatchers.Unconfined)

        runBlocking {
            bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            coffeeId = accountRepo.createAccount(
                "Coffee",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            templateId = bookmarkRepo.createBookmark(
                TransactionBookmarkEntity(
                    title = "Morning Coffee",
                    amount = 250.0,
                    transactionType = "EXPENSE",
                    fromAccountId = bankId,
                    toAccountId = coffeeId
                )
            )
        }

        viewModel = SavedTemplatesViewModel(
            bookmarkRepository = bookmarkRepo,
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
    fun templatesUiState_loadsTemplatesAndAccountMap() = runTest {
        val state = viewModel.templatesUiState.first { it.templates.isNotEmpty() }
        assertEquals(1, state.templates.size)
        assertEquals("Morning Coffee", state.templates.first().title)

        val accountMap = viewModel.accountMapState.first { it.isNotEmpty() }
        assertEquals("HDFC Bank", accountMap[bankId])
    }

    @Test
    fun onBookTemplateClickedAndConfirmBooking_postsBalancedJournal() = runTest {
        val template = bookmarkRepo.getBookmarkById(templateId)!!
        viewModel.onBookTemplateClicked(template)
        viewModel.onUpdateBookingAmount("300,50")
        viewModel.onConfirmBooking()

        val msg = viewModel.userMessage.first()
        assertTrue(msg.contains("Booked"))

        val audit = QaIntegrityAuditor.runLedgerParityAudit(db)
        assertTrue("Ledger parity failed: ${audit.summary}", audit.passed)
    }

    @Test
    fun onConfirmBooking_rejectsNonFiniteAndNonPositiveAmounts() = runTest {
        val template = bookmarkRepo.getBookmarkById(templateId)!!
        viewModel.onBookTemplateClicked(template)

        viewModel.onUpdateBookingAmount("0")
        viewModel.onConfirmBooking()
        assertTrue(viewModel.userMessage.first().contains("greater than 0"))

        viewModel.onUpdateBookingAmount("-50")
        viewModel.onConfirmBooking()
        assertTrue(viewModel.userMessage.first().contains("greater than 0"))

        viewModel.onUpdateBookingAmount("Infinity")
        viewModel.onConfirmBooking()
        assertTrue(viewModel.userMessage.first().contains("greater than 0"))

        viewModel.onUpdateBookingAmount("NaN")
        viewModel.onConfirmBooking()
        assertTrue(viewModel.userMessage.first().contains("greater than 0"))
    }

    @Test
    fun onDeleteTemplate_removesBookmark() = runTest {
        viewModel.onDeleteTemplate(templateId)
        val msg = viewModel.userMessage.first()
        assertTrue(msg.contains("deleted", ignoreCase = true))
        assertTrue(bookmarkRepo.observeAllBookmarks().first().isEmpty())
    }
}
