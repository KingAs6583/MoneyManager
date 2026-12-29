package com.fidluc.moneymanager.feature.envelopes

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EnvelopeDetailViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var envelopeRepo: EnvelopeRepository
    private lateinit var viewModel: EnvelopeDetailViewModel

    private var envId: Long = 0L
    private var otherEnvId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        envelopeRepo = EnvelopeRepository(envelopeDao, Dispatchers.Unconfined)

        runBlocking {
            val bankId =
                accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            val equityId = accountRepo.createAccount(
                "Opening Equity",
                AccountType.EQUITY,
                AccountSubType.CAPITAL
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(description = "Opening Cash", timestamp = 1_000L),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 10_000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = equityId,
                        amount = 10_000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            envId = envelopeRepo.createEnvelope(
                "Groceries",
                "#4CAF50",
                "shopping_cart",
                initialBalance = 3_000.0
            )
            otherEnvId = envelopeRepo.createEnvelope("Dining", "#FF9800", "restaurant")
        }

        viewModel = EnvelopeDetailViewModel(
            envelopeId = envId,
            envelopeRepository = envelopeRepo,
            accountRepository = accountRepo
        )
    }

    @After
    override fun tearDown() {
        viewModel.viewModelScope.cancel()
        super.tearDown()
    }

    @Test
    fun fundReleaseAndTransfer_updateBalancesAndValidateLimits() = runTest {
        assertEquals(7_000.0, viewModel.unallocatedCash.first { it == 7_000.0 }, 0.001)
        assertEquals(
            3_000.0,
            viewModel.envelopeBalance.first { it != null }!!.currentBalance,
            0.001
        )

        // Over-funding rejected atomically by DAO
        viewModel.fundEnvelope(9_000.0, "Too much")
        assertTrue(viewModel.userMessage.first().contains("Insufficient", ignoreCase = true))

        // Valid funding
        viewModel.fundEnvelope(2_000.0, "Top up")
        assertTrue(viewModel.userMessage.first().contains("Funded", ignoreCase = true))
        assertEquals(
            5_000.0,
            viewModel.envelopeBalance.first { it?.currentBalance == 5_000.0 }!!.currentBalance,
            0.001
        )

        // Valid transfer
        viewModel.transferBetweenEnvelopes(envId, otherEnvId, 1_000.0, "Dinner buffer")
        assertTrue(viewModel.userMessage.first().contains("Transferred", ignoreCase = true))
        assertEquals(
            4_000.0,
            viewModel.envelopeBalance.first { it?.currentBalance == 4_000.0 }!!.currentBalance,
            0.001
        )

        // Over-release rejected atomically by DAO
        viewModel.releaseToPool(5_000.0, "Too high")
        assertTrue(viewModel.userMessage.first().contains("Insufficient", ignoreCase = true))

        // Valid release
        viewModel.releaseToPool(500.0, "Back to pool")
        assertTrue(viewModel.userMessage.first().contains("Released", ignoreCase = true))
        assertEquals(
            3_500.0,
            viewModel.envelopeBalance.first { it?.currentBalance == 3_500.0 }!!.currentBalance,
            0.001
        )
    }

    @Test
    fun archiveEnvelope_invokesOnSuccessAndArchives() = runTest {
        var succeeded = false
        viewModel.archiveEnvelope { succeeded = true }
        val msg = viewModel.userMessage.first()
        assertTrue(msg.contains("archived", ignoreCase = true))
        assertTrue(succeeded)
        assertTrue(envelopeRepo.observeActiveEnvelopes().first().none { it.id == envId })
    }

    @Test
    fun backfillPreview_clearAndApplyStateFlowCleanly() = runTest {
        viewModel.computeBackfillPreview(
            accountId = 9999L,
            startTime = 0L,
            endTime = Long.MAX_VALUE,
            isFill = true,
            isFixedAmount = true,
            value = 500.0,
            skipExistingLinked = true
        )
        val preview = viewModel.backfillPreview.first { it != null }
        assertEquals(0, preview!!.matchedCount)

        viewModel.clearBackfillPreview()
        assertEquals(null, viewModel.backfillPreview.value)
    }

    @Test
    fun avgMonthlyInflow_updatesReactivelyAfterFunding() = runTest {
        val before = viewModel.avgMonthlyInflow.first { it > 0.0 }
        envelopeRepo.allocateFunds(envId, 900.0, "Reactive inflow test")
        val after = viewModel.avgMonthlyInflow.first { it > before }
        // New envelope (< 1 month old) divides by elapsed months clamped to 1.0
        assertEquals(before + 900.0, after, 0.01)
    }

    @Test
    fun deleteManualMovement_deletesManualAndRejectsLinked() = runTest {
        val manualId = envelopeDao.insertEnvelopeTransaction(
            com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity(
                envelopeId = envId,
                amount = 250.0,
                timestamp = 2_000L,
                notes = "Manual top-up"
            )
        )
        val journalId = ledgerDao.insertJournalEntry(
            JournalEntryEntity(description = "Linked ledger", timestamp = 3_000L)
        )
        val linkedId = envelopeDao.insertEnvelopeTransaction(
            com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity(
                envelopeId = envId,
                journalEntryId = journalId,
                amount = 500.0,
                timestamp = 3_000L,
                notes = "Linked allocation"
            )
        )

        viewModel.deleteManualMovement(linkedId)
        assertTrue(viewModel.userMessage.first().contains("Only manual", ignoreCase = true))

        viewModel.deleteManualMovement(manualId)
        assertTrue(viewModel.userMessage.first().contains("deleted", ignoreCase = true))
        val txns = envelopeDao.observeEnvelopeMovementLedger(envId).first()
        assertTrue(txns.none { it.id == manualId })
        assertTrue(txns.any { it.id == linkedId })
    }

    @Test
    fun fundAndRelease_rejectNonFiniteAndNonPositiveAmounts() = runTest {
        for (bad in listOf(0.0, -50.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFalse(viewModel.fundEnvelope(bad, "bad fund"))
            assertTrue(
                viewModel.userMessage.first().contains("greater than zero", ignoreCase = true)
            )

            assertFalse(viewModel.releaseToPool(bad, "bad release"))
            assertTrue(
                viewModel.userMessage.first().contains("greater than zero", ignoreCase = true)
            )
        }
    }

    @Test
    fun computeBackfillPreview_reversedDatesEmitsErrorAndClearsPreview() = runTest {
        viewModel.computeBackfillPreview(
            accountId = 1L,
            startTime = 5_000L,
            endTime = 1_000L,
            isFill = true,
            isFixedAmount = true,
            value = 100.0,
            skipExistingLinked = true
        )
        assertTrue(viewModel.userMessage.first().contains("Start date", ignoreCase = true))
        assertEquals(null, viewModel.backfillPreview.value)
    }
}
