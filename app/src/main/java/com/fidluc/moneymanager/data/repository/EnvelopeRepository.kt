package com.fidluc.moneymanager.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.dao.EnvelopeDao
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeMovementLedgerItem
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * Clean, lightweight repository for virtual envelopes, allocation rules, and inter-bucket transfers.
 */
class EnvelopeRepository(
    private val envelopeDao: EnvelopeDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeActiveEnvelopes(): Flow<List<EnvelopeEntity>> =
        envelopeDao.observeAllActiveEnvelopes().distinctUntilChanged()

    fun observeArchivedEnvelopes(): Flow<List<EnvelopeEntity>> =
        envelopeDao.observeArchivedEnvelopes().distinctUntilChanged()

    fun observeEnvelopeBalances(): Flow<List<EnvelopeBalanceTuple>> =
        envelopeDao.observeAllEnvelopeBalances().distinctUntilChanged()

    fun observeEnvelopeBalance(envelopeId: Long): Flow<EnvelopeBalanceTuple?> =
        envelopeDao.observeEnvelopeBalanceById(envelopeId).distinctUntilChanged()

    fun observeTotalEnvelopeAllocatedCash(): Flow<Double> =
        envelopeDao.observeTotalEnvelopeAllocatedCash().distinctUntilChanged()

    fun observeEnvelopeTransactions(
        envelopeId: Long,
        limit: Int = 50,
        offset: Int = 0
    ): Flow<List<EnvelopeTransactionEntity>> =
        envelopeDao.observeEnvelopeTransactions(envelopeId, limit, offset).distinctUntilChanged()

    fun observeEnvelopeTransactionsForJournal(journalId: Long): Flow<List<EnvelopeTransactionEntity>> =
        envelopeDao.observeEnvelopeTransactionsByJournalId(journalId).distinctUntilChanged()

    fun observeActiveRules(): Flow<List<EnvelopeRuleEntity>> =
        envelopeDao.observeAllActiveRules().distinctUntilChanged()

    fun observeRulesForEnvelope(envelopeId: Long): Flow<List<EnvelopeRuleEntity>> =
        envelopeDao.observeRulesForEnvelope(envelopeId).distinctUntilChanged()

    fun observeRulesForIncomeCategory(categoryId: Long): Flow<List<EnvelopeRuleEntity>> =
        envelopeDao.observeRulesForIncomeCategory(categoryId).distinctUntilChanged()

    suspend fun getRulesForIncomeCategorySync(categoryId: Long): List<EnvelopeRuleEntity> =
        withContext(ioDispatcher) {
            envelopeDao.getRulesForIncomeCategorySync(categoryId)
        }

    suspend fun createEnvelope(
        name: String,
        colorHex: String,
        iconName: String,
        targetMonthlyBudget: Double = 0.0,
        capAmount: Double = 0.0,
        rolloverMode: RolloverMode = RolloverMode.ACCUMULATE,
        envelopeType: EnvelopeType = EnvelopeType.SPENDING,
        isProtected: Boolean = false,
        initialBalance: Double = 0.0,
        orderIndex: Int = 0
    ): Long = withContext(ioDispatcher) {
        try {
            val envelopeId = envelopeDao.insertEnvelope(
                EnvelopeEntity(
                    name = name.toStandardizedName(),
                    colorHex = colorHex,
                    iconName = iconName,
                    targetMonthlyBudget = targetMonthlyBudget,
                    capAmount = capAmount,
                    rolloverMode = rolloverMode,
                    envelopeType = envelopeType,
                    isProtected = isProtected,
                    orderIndex = orderIndex
                )
            )

            if (initialBalance > 0.0) {
                envelopeDao.insertEnvelopeTransaction(
                    EnvelopeTransactionEntity(
                        envelopeId = envelopeId,
                        amount = initialBalance,
                        timestamp = System.currentTimeMillis(),
                        notes = "Opening balance"
                    )
                )
            }

            envelopeId
        } catch (_: SQLiteConstraintException) {
            throw IllegalArgumentException("An envelope with this name already exists.")
        }
    }

    suspend fun getEnvelopeById(id: Long): EnvelopeEntity? = withContext(ioDispatcher) {
        envelopeDao.getEnvelopeById(id)
    }

    suspend fun updateEnvelope(envelope: EnvelopeEntity) = withContext(ioDispatcher) {
        try {
            envelopeDao.updateEnvelope(
                envelope.copy(
                    name = envelope.name.toStandardizedName()
                )
            )
        } catch (_: SQLiteConstraintException) {
            throw IllegalArgumentException("An envelope with this name already exists.")
        }
    }

    suspend fun archiveEnvelope(envelope: EnvelopeEntity) = withContext(ioDispatcher) {
        envelopeDao.updateEnvelope(envelope.copy(isArchived = true))
    }

    suspend fun restoreEnvelope(envelope: EnvelopeEntity) = withContext(ioDispatcher) {
        envelopeDao.updateEnvelope(envelope.copy(isArchived = false))
    }

    /**
     * Allocate income or unallocated cash into a specific virtual envelope.
     */
    suspend fun allocateFunds(
        envelopeId: Long,
        amount: Double,
        notes: String = "Manual allocation",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount > 0.0) { "Allocation amount must be positive: $amount" }
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = envelopeId,
                amount = amount,
                timestamp = timestamp,
                notes = notes
            )
        )
    }

    /**
     * Release funds from a virtual envelope back to the unallocated liquid cash pool.
     */
    suspend fun releaseToPool(
        envelopeId: Long,
        amount: Double,
        notes: String = "Released to unallocated pool",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount > 0.0) { "Release amount must be positive: $amount" }
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = envelopeId,
                amount = -amount,
                timestamp = timestamp,
                notes = notes
            )
        )
    }

    /**
     * Move funds between two envelopes without affecting physical bank account balances.
     */
    suspend fun transferBetweenEnvelopes(
        fromEnvelopeId: Long,
        toEnvelopeId: Long,
        amount: Double,
        notes: String = "Inter-envelope transfer",
        timestamp: Long = System.currentTimeMillis()
    ) = withContext(ioDispatcher) {
        envelopeDao.transferBetweenEnvelopes(
            fromEnvelopeId = fromEnvelopeId,
            toEnvelopeId = toEnvelopeId,
            amount = amount,
            timestamp = timestamp,
            notes = notes
        )
    }

    fun observeEnvelopeTransactions(
        envelopeId: Long,
        limit: Int = 100
    ): Flow<List<EnvelopeTransactionEntity>> =
        envelopeDao.observeEnvelopeTransactions(envelopeId, limit = limit).distinctUntilChanged()

    fun observeEnvelopeMovementLedger(
        envelopeId: Long,
        limit: Int = 100
    ): Flow<List<EnvelopeMovementLedgerItem>> =
        envelopeDao.observeEnvelopeMovementLedger(envelopeId, limit = limit).distinctUntilChanged()

    fun observeAllRules(): Flow<List<EnvelopeRuleEntity>> =
        envelopeDao.observeAllActiveRules().distinctUntilChanged()

    suspend fun getRuleById(id: Long): EnvelopeRuleEntity? = withContext(ioDispatcher) {
        envelopeDao.getRuleById(id)
    }

    suspend fun saveRule(rule: EnvelopeRuleEntity): Long = withContext(ioDispatcher) {
        envelopeDao.insertEnvelopeRule(rule)
    }

    suspend fun updateRule(rule: EnvelopeRuleEntity) = withContext(ioDispatcher) {
        envelopeDao.updateEnvelopeRule(rule)
    }

    suspend fun deleteRule(rule: EnvelopeRuleEntity) = withContext(ioDispatcher) {
        envelopeDao.deleteEnvelopeRule(rule)
    }
}
