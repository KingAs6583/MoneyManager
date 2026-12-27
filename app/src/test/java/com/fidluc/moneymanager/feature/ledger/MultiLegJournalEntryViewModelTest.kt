package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MultiLegJournalEntryViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var transactionRepo: TransactionRepository
    private val activeViewModels = mutableListOf<MultiLegJournalEntryViewModel>()

    private var hdfcBankId: Long = 0L
    private var foodId: Long = 0L
    private var gstId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        transactionRepo = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ioDispatcher = Dispatchers.Unconfined,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )

        runBlocking {
            hdfcBankId =
                accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            foodId = accountRepo.createAccount(
                "Food",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            gstId = accountRepo.createAccount(
                "GST / Taxes",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
        }
    }

    @After
    override fun tearDown() {
        activeViewModels.forEach { it.viewModelScope.cancel() }
        activeViewModels.clear()
        super.tearDown()
    }

    private fun createViewModel(editJournalId: Long? = null): MultiLegJournalEntryViewModel {
        return MultiLegJournalEntryViewModel(
            transactionRepository = transactionRepo,
            accountRepository = accountRepo,
            editJournalId = editJournalId
        ).also { activeViewModels.add(it) }
    }

    @Test
    fun unbalancedEntry_disablesSaveAndRejectsSubmission() = runTest {
        val vm = createViewModel()
        val initial = vm.uiState.first { it.accounts.isNotEmpty() }
        val drRow = initial.legs[0].id
        val crRow = initial.legs[1].id

        vm.updateDescription("Dinner test")
        vm.updateLegAccount(drRow, foodId)
        vm.updateLegAmount(drRow, "100")
        vm.updateLegAccount(crRow, hdfcBankId)
        vm.updateLegAmount(crRow, "90")

        val state = vm.uiState.value
        assertFalse(state.isBalanced)
        assertFalse(state.canSave)
        assertEquals(10.0, state.difference, 0.001)

        vm.save()
        val msg = vm.userMessage.first()
        assertTrue(msg.contains("equal", ignoreCase = true))
    }

    @Test
    fun balancedThreeLegEntry_savesAtomicallyWithAllLegsAndMultiLegRef() = runTest {
        val vm = createViewModel()
        val initial = vm.uiState.first { it.accounts.isNotEmpty() }
        val row1 = initial.legs[0].id
        val row2 = initial.legs[1].id

        vm.updateDescription("Restaurant dinner with GST")
        vm.updateLegAccount(row1, foodId)
        vm.updateLegEntryType(row1, EntryType.DEBIT)
        vm.updateLegAmount(row1, "100")
        vm.updateLegNotes(row1, "Food base")

        vm.updateLegAccount(row2, hdfcBankId)
        vm.updateLegEntryType(row2, EntryType.CREDIT)
        vm.updateLegAmount(row2, "118")
        vm.updateLegNotes(row2, "Card paid")

        vm.addLeg(EntryType.DEBIT)
        val row3 = vm.uiState.value.legs[2].id
        vm.updateLegAccount(row3, gstId)
        vm.updateLegAmount(row3, "18")
        vm.updateLegNotes(row3, "GST 18%")

        val ready = vm.uiState.value
        assertTrue(ready.isBalanced)
        assertTrue(ready.canSave)
        assertEquals(118.0, ready.totalDebits, 0.001)
        assertEquals(118.0, ready.totalCredits, 0.001)

        vm.save()
        val savedId = vm.saveSuccessEvent.first()
        assertTrue(savedId > 0L)

        val persisted = ledgerDao.getJournalWithLegsById(savedId)
        assertNotNull(persisted)
        assertEquals(TransactionRepository.MULTI_LEG_JOURNAL_REF, persisted!!.journal.referenceNo)
        assertEquals(3, persisted.legs.size)
        assertEquals(
            118.0,
            persisted.legs.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount },
            0.001
        )
        assertEquals(
            118.0,
            persisted.legs.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount },
            0.001
        )
    }

    @Test
    fun editMode_prefillsExistingLegsAndUpdatesInPlace() = runTest {
        val createVm = createViewModel()
        val initial = createVm.uiState.first { it.accounts.isNotEmpty() }
        createVm.updateDescription("Original dinner")
        createVm.updateLegAccount(initial.legs[0].id, foodId)
        createVm.updateLegAmount(initial.legs[0].id, "100")
        createVm.updateLegAccount(initial.legs[1].id, hdfcBankId)
        createVm.updateLegAmount(initial.legs[1].id, "118")
        createVm.addLeg(EntryType.DEBIT)
        val row3Id = createVm.uiState.first { it.legs.size == 3 }.legs[2].id
        createVm.updateLegAccount(row3Id, gstId)
        createVm.updateLegAmount(row3Id, "18")
        createVm.save()
        val originalId = createVm.saveSuccessEvent.first()

        val editVm = createViewModel(editJournalId = originalId)
        val loaded = editVm.uiState.first { !it.isLoading && it.accounts.isNotEmpty() }
        assertEquals("Original dinner", loaded.description)
        assertEquals(3, loaded.legs.size)

        editVm.updateDescription("Updated dinner")
        val foodLeg = loaded.legs.first { it.accountId == foodId }
        val bankLeg = loaded.legs.first { it.accountId == hdfcBankId }
        val gstLeg = loaded.legs.first { it.accountId == gstId }
        editVm.updateLegAmount(foodLeg.id, "200")
        editVm.updateLegAmount(bankLeg.id, "236")
        editVm.updateLegAmount(gstLeg.id, "36")

        editVm.save()
        val updatedId = editVm.saveSuccessEvent.first()
        assertEquals(originalId, updatedId)

        val persisted = ledgerDao.getJournalWithLegsById(originalId)!!
        assertEquals("Updated dinner", persisted.journal.description)
        assertEquals(
            236.0,
            persisted.legs.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount },
            0.001
        )
        assertEquals(
            236.0,
            persisted.legs.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount },
            0.001
        )
    }

    @Test
    fun advanceEstimatedTaxReceivable_remainsSelectableAndSaveableInCreateMode() = runTest {
        val advTaxId = accountRepo.createAccount(
            "Advance / Estimated Tax",
            AccountType.ASSET,
            AccountSubType.RECEIVABLE
        )
        val personalReceivableId = accountRepo.createAccount(
            "Lent: Friend",
            AccountType.ASSET,
            AccountSubType.RECEIVABLE
        )
        assertTrue(
            "Test must exercise name exemption, not hardcoded IDs 8/9",
            advTaxId != 8L && advTaxId != 9L
        )

        val vm = createViewModel()
        val state = vm.uiState.first { list -> list.accounts.any { it.id == advTaxId } }
        assertTrue(
            "Expected 'Advance / Estimated Tax' receivable to remain selectable in create mode",
            state.accounts.any { it.id == advTaxId }
        )
        assertFalse(
            "Expected non-exempt personal receivable to be excluded in create mode",
            state.accounts.any { it.id == personalReceivableId }
        )

        val drRow = state.legs[0].id
        val crRow = state.legs[1].id
        vm.updateDescription("Q3 Advance Tax Payment")
        vm.updateLegAccount(drRow, advTaxId)
        vm.updateLegEntryType(drRow, EntryType.DEBIT)
        vm.updateLegAmount(drRow, "15000")
        vm.updateLegAccount(crRow, hdfcBankId)
        vm.updateLegEntryType(crRow, EntryType.CREDIT)
        vm.updateLegAmount(crRow, "15000")

        vm.save()
        val savedId = vm.saveSuccessEvent.first()
        assertTrue(savedId > 0L)
        val persisted = ledgerDao.getJournalWithLegsById(savedId)!!
        assertTrue(persisted.legs.any { it.accountId == advTaxId && it.entryType == EntryType.DEBIT })
    }
}
