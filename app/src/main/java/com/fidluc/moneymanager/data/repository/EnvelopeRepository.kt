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

    fun observeEnvelopeTransactionsForJournal(journalId: Long): Flow<List<EnvelopeTransactionEntity>> =
        envelopeDao.observeEnvelopeTransactionsByJournalId(journalId).distinctUntilChanged()

    suspend fun getEnvelopeTransactionsByJournalId(journalId: Long): List<EnvelopeTransactionEntity> =
        withContext(ioDispatcher) {
            envelopeDao.getEnvelopeTransactionsByJournalId(journalId)
        }

    fun observeActiveRules(): Flow<List<EnvelopeRuleEntity>> =
        envelopeDao.observeAllActiveRules().distinctUntilChanged()

    fun observeRulesForEnvelope(envelopeId: Long): Flow<List<EnvelopeRuleEntity>> =
        envelopeDao.observeRulesForEnvelope(envelopeId).distinctUntilChanged()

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
        require(initialBalance.isFinite() && initialBalance >= 0.0) {
            "Initial balance must be finite and non-negative: $initialBalance"
        }
        try {
            envelopeDao.createEnvelopeWithOpeningBalance(
                envelope = EnvelopeEntity(
                    name = name.toStandardizedName(),
                    colorHex = colorHex,
                    iconName = iconName,
                    targetMonthlyBudget = targetMonthlyBudget,
                    capAmount = capAmount,
                    rolloverMode = rolloverMode,
                    envelopeType = envelopeType,
                    isProtected = isProtected,
                    orderIndex = orderIndex
                ),
                initialBalance = initialBalance
            )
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
                    name = envelope.name.toStandardizedName(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        } catch (_: SQLiteConstraintException) {
            throw IllegalArgumentException("An envelope with this name already exists.")
        }
    }

    suspend fun archiveEnvelope(envelope: EnvelopeEntity) = withContext(ioDispatcher) {
        envelopeDao.archiveEnvelopeAndReleaseBalance(envelope.id, System.currentTimeMillis())
    }

    suspend fun restoreEnvelope(envelope: EnvelopeEntity) = withContext(ioDispatcher) {
        envelopeDao.updateEnvelope(
            envelope.copy(
                isArchived = false,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    /**
     * Allocate income or unallocated cash into a specific virtual envelope.
     */
    suspend fun allocateFunds(
        envelopeId: Long,
        amount: Double,
        notes: String = "Manual allocation",
        timestamp: Long = System.currentTimeMillis(),
        enforcePoolLimit: Boolean = true
    ): Long = withContext(ioDispatcher) {
        require(amount.isFinite() && amount > 0.0) { "Allocation amount must be positive: $amount" }
        val roundedAmount = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(amount)
        require(roundedAmount > 0.0) { "Allocation amount must be at least 0.01: $amount" }
        if (enforcePoolLimit) {
            envelopeDao.allocateFundsIfAvailable(
                envelopeId = envelopeId,
                amount = roundedAmount,
                notes = notes,
                timestamp = timestamp
            )
            0L
        } else {
            envelopeDao.insertEnvelopeTransaction(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    amount = roundedAmount,
                    timestamp = timestamp,
                    notes = notes
                )
            )
        }
    }

    suspend fun replaceIncomeAllocationsForJournal(
        journalId: Long,
        allocations: List<Pair<Long, Double>>,
        timestamp: Long,
        notes: String = "Auto-allocated from edited income"
    ) = withContext(ioDispatcher) {
        val rows = allocations.mapNotNull { (envelopeId, amount) ->
            require(amount.isFinite() && amount >= 0.0) {
                "Allocation amount must be finite and non-negative: $amount"
            }
            val rounded = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(amount)
            if (rounded > 0.0) {
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    journalEntryId = journalId,
                    amount = rounded,
                    timestamp = timestamp,
                    notes = notes
                )
            } else {
                null
            }
        }
        envelopeDao.replaceIncomeAllocations(journalId, rows)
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
        require(amount.isFinite() && amount > 0.0) { "Release amount must be positive: $amount" }
        val roundedAmount = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(amount)
        require(roundedAmount > 0.0) { "Release amount must be at least 0.01: $amount" }
        envelopeDao.releaseToPoolIfAvailable(
            envelopeId = envelopeId,
            amount = roundedAmount,
            notes = notes,
            timestamp = timestamp
        )
        0L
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
        if (rule.id == 0L && rule.isActive) {
            val existing = envelopeDao.getAllEnvelopeRules().firstOrNull {
                it.isActive &&
                        it.incomeCategoryId == rule.incomeCategoryId &&
                        it.envelopeId == rule.envelopeId
            }
            if (existing != null) {
                envelopeDao.updateEnvelopeRule(
                    existing.copy(
                        ruleType = rule.ruleType,
                        allocationValue = rule.allocationValue,
                        priority = rule.priority,
                        spilloverEnvelopeId = rule.spilloverEnvelopeId,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                return@withContext existing.id
            }
        }
        envelopeDao.insertEnvelopeRule(rule)
    }

    suspend fun updateRule(rule: EnvelopeRuleEntity) = withContext(ioDispatcher) {
        envelopeDao.updateEnvelopeRule(rule.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteRule(rule: EnvelopeRuleEntity) = withContext(ioDispatcher) {
        envelopeDao.deleteEnvelopeRule(rule)
    }
}
