package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.database.dao.EnvelopeDao
import com.fidluc.moneymanager.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.database.model.EnvelopeBalanceTuple
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Clean, lightweight repository for virtual envelopes, allocation rules, and inter-bucket transfers.
 */
class EnvelopeRepository(
    private val envelopeDao: EnvelopeDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeActiveEnvelopes(): Flow<List<EnvelopeEntity>> =
        envelopeDao.observeAllActiveEnvelopes()

    fun observeEnvelopeBalances(): Flow<List<EnvelopeBalanceTuple>> =
        envelopeDao.observeAllEnvelopeBalances()

    fun observeEnvelopeBalance(envelopeId: Long): Flow<EnvelopeBalanceTuple?> =
        envelopeDao.observeEnvelopeBalanceById(envelopeId)

    fun observeEnvelopeTransactions(
        envelopeId: Long,
        limit: Int = 50,
        offset: Int = 0
    ): Flow<List<EnvelopeTransactionEntity>> =
        envelopeDao.observeEnvelopeTransactions(envelopeId, limit, offset)

    fun observeActiveRules(): Flow<List<EnvelopeRuleEntity>> =
        envelopeDao.observeAllActiveRules()

    fun observeRulesForEnvelope(envelopeId: Long): Flow<List<EnvelopeRuleEntity>> =
        envelopeDao.observeRulesForEnvelope(envelopeId)

    suspend fun createEnvelope(
        name: String,
        colorHex: String,
        iconName: String,
        targetMonthlyBudget: Double = 0.0,
        capAmount: Double = 0.0,
        orderIndex: Int = 0
    ): Long = withContext(ioDispatcher) {
        envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = name.trim(),
                colorHex = colorHex,
                iconName = iconName,
                targetMonthlyBudget = targetMonthlyBudget,
                capAmount = capAmount,
                orderIndex = orderIndex
            )
        )
    }

    suspend fun updateEnvelope(envelope: EnvelopeEntity) = withContext(ioDispatcher) {
        envelopeDao.updateEnvelope(envelope)
    }

    suspend fun archiveEnvelope(envelope: EnvelopeEntity) = withContext(ioDispatcher) {
        envelopeDao.updateEnvelope(envelope.copy(isArchived = true))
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

    suspend fun saveRule(rule: EnvelopeRuleEntity): Long = withContext(ioDispatcher) {
        envelopeDao.insertEnvelopeRule(rule)
    }

    suspend fun deleteRule(rule: EnvelopeRuleEntity) = withContext(ioDispatcher) {
        envelopeDao.deleteEnvelopeRule(rule)
    }
}
