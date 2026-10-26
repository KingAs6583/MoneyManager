package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.dao.TransactionBookmarkDao
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Repository managing 1-Tap entry bookmarks and recurring templates.
 * Enforces manual drag-to-reorder ordering and atomic double-entry execution.
 */
class TransactionBookmarkRepository(
    private val bookmarkDao: TransactionBookmarkDao,
    private val ledgerDao: LedgerDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeAllBookmarks(): Flow<List<TransactionBookmarkEntity>> =
        bookmarkDao.observeAllBookmarks()

    suspend fun getBookmarkById(id: Long): TransactionBookmarkEntity? = withContext(ioDispatcher) {
        bookmarkDao.getBookmarkById(id)
    }

    suspend fun createBookmark(bookmark: TransactionBookmarkEntity): Long = withContext(ioDispatcher) {
        bookmarkDao.insertBookmark(bookmark)
    }

    suspend fun updateBookmark(bookmark: TransactionBookmarkEntity) = withContext(ioDispatcher) {
        bookmarkDao.updateBookmark(bookmark)
    }

    suspend fun deleteBookmark(id: Long) = withContext(ioDispatcher) {
        bookmarkDao.deleteBookmarkById(id)
    }

    suspend fun reorderBookmarks(orderedIds: List<Long>) = withContext(ioDispatcher) {
        orderedIds.forEachIndexed { index, id ->
            bookmarkDao.updateOrderIndex(id, index)
        }
    }

    /**
     * Executes 1-tap template booking, constructing balanced double-entry legs.
     */
    suspend fun bookTemplate(
        templateId: Long,
        customAmount: Double? = null,
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        val template = bookmarkDao.getBookmarkById(templateId)
            ?: throw IllegalArgumentException("Template $templateId not found")

        val effectiveAmount = customAmount ?: template.amount
        require(effectiveAmount > 0.0) { "Transaction amount must be strictly greater than 0" }

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = template.title,
            referenceNo = "",
            sourceType = SourceType.MANUAL
        )

        val legs = when (template.transactionType.uppercase()) {
            "INCOME" -> {
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = template.toAccountId, // Destination liquid account (Debit)
                        amount = effectiveAmount,
                        entryType = EntryType.DEBIT,
                        notes = template.notes
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = template.fromAccountId, // Source income category (Credit)
                        amount = effectiveAmount,
                        entryType = EntryType.CREDIT,
                        notes = template.notes
                    )
                )
            }
            "TRANSFER" -> {
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = template.toAccountId, // Destination account (Debit)
                        amount = effectiveAmount,
                        entryType = EntryType.DEBIT,
                        notes = template.notes
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = template.fromAccountId, // Source account (Credit)
                        amount = effectiveAmount,
                        entryType = EntryType.CREDIT,
                        notes = template.notes
                    )
                )
            }
            else -> { // "EXPENSE"
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = template.toAccountId, // Expense category account (Debit)
                        amount = effectiveAmount,
                        entryType = EntryType.DEBIT,
                        notes = template.notes
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = template.fromAccountId, // Source liquid account (Credit)
                        amount = effectiveAmount,
                        entryType = EntryType.CREDIT,
                        notes = template.notes
                    )
                )
            }
        }

        val envelopeAllocations = if (template.envelopeId != null) {
            listOf(
                EnvelopeTransactionEntity(
                    envelopeId = template.envelopeId,
                    journalEntryId = 0,
                    amount = if (template.transactionType.uppercase() == "INCOME") effectiveAmount else -effectiveAmount,
                    timestamp = timestamp,
                    notes = template.notes
                )
            )
        } else {
            emptyList()
        }

        ledgerDao.insertBalancedTransaction(journal, legs, envelopeAllocations)
    }
}
