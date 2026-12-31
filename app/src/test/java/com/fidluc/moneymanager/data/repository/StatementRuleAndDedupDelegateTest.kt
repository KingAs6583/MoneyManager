package com.fidluc.moneymanager.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.data.portability.ExistingLedgerCandidate
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedRowStatus
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StatementRuleAndDedupDelegateTest {

    private lateinit var db: MoneyManagerDatabase
    private lateinit var delegate: StatementRuleAndDedupDelegate

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MoneyManagerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        delegate = StatementRuleAndDedupDelegate(db, Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun recheckPendingDuplicates_nonTransferLedgerExpenseWithinTwoDays_isNotFlaggedAsTransfer() =
        runBlocking {
            val baseTs = 1_700_000_000_000L
            val oneDayMs = 86_400_000L
            db.stagedImportDao().insertStagedBatch(
                listOf(
                    StagedTransactionEntity(
                        batchId = 1L,
                        targetAccountId = 1L,
                        timestamp = baseTs + oneDayMs,
                        debitAmount = 100.0,
                        creditAmount = 0.0,
                        description = "Bakery Pastry",
                        fingerprint = "fp-bakery",
                        status = StagedRowStatus.PENDING
                    )
                )
            )

            delegate.recheckPendingDuplicates(batchId = 1L) { _, _, _ ->
                listOf(
                    ExistingLedgerCandidate(
                        journalId = 99L,
                        timestamp = baseTs,
                        amount = 100.0,
                        description = "Metro Rail Pass",
                        fingerprint = "fp-metro",
                        isDebit = true,
                        isTransferLeg = false
                    )
                )
            }

            val rows = db.stagedImportDao().getPendingByBatch(1L)
            assertEquals(StagedDuplicateStatus.NONE, rows.single().duplicateStatus)
            assertTrue(rows.single().isSelectedForMove)
        }

    @Test
    fun recheckPendingDuplicates_transferLegLedgerWithinTwoDays_isFlaggedPossibleDuplicate() =
        runBlocking {
            val baseTs = 1_700_000_000_000L
            val oneDayMs = 86_400_000L
            db.stagedImportDao().insertStagedBatch(
                listOf(
                    StagedTransactionEntity(
                        batchId = 1L,
                        targetAccountId = 1L,
                        timestamp = baseTs + oneDayMs,
                        debitAmount = 5_000.0,
                        creditAmount = 0.0,
                        description = "NEFT TO SAVINGS",
                        fingerprint = "fp-neft-out",
                        status = StagedRowStatus.PENDING
                    )
                )
            )

            delegate.recheckPendingDuplicates(batchId = 1L) { _, _, _ ->
                listOf(
                    ExistingLedgerCandidate(
                        journalId = 42L,
                        timestamp = baseTs,
                        amount = 5_000.0,
                        description = "Transfer to Savings",
                        fingerprint = "fp-ledger-xfer",
                        isDebit = true,
                        isTransferLeg = true
                    )
                )
            }

            val row = db.stagedImportDao().getPendingByBatch(1L).single()
            assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, row.duplicateStatus)
            assertEquals(42L, row.matchedJournalId)
            assertTrue(row.isSelectedForMove)
        }

    @Test
    fun recheckPendingDuplicates_symmetricPendingSandboxTransfer_flagsPossibleDuplicate() =
        runBlocking {
            val baseTs = 1_700_000_000_000L
            val oneDayMs = 86_400_000L
            db.stagedImportDao().insertStagedBatch(
                listOf(
                    StagedTransactionEntity(
                        batchId = 1L,
                        targetAccountId = 1L,
                        suggestedCategoryId = 2L,
                        timestamp = baseTs,
                        debitAmount = 2_500.0,
                        creditAmount = 0.0,
                        description = "IMPS TO HDFC",
                        fingerprint = "fp-imps-out",
                        status = StagedRowStatus.PENDING
                    ),
                    StagedTransactionEntity(
                        batchId = 2L,
                        targetAccountId = 2L,
                        suggestedCategoryId = null,
                        timestamp = baseTs + oneDayMs,
                        debitAmount = 0.0,
                        creditAmount = 2_500.0,
                        description = "IMPS FROM SBI",
                        fingerprint = "fp-imps-in",
                        status = StagedRowStatus.PENDING
                    )
                )
            )

            delegate.recheckPendingDuplicates(batchId = null) { _, _, _ -> emptyList() }

            val rows = db.stagedImportDao().getAllPending().associateBy { it.targetAccountId }
            assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, rows[1L]?.duplicateStatus)
            assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, rows[2L]?.duplicateStatus)
        }
}
