package com.fidluc.moneymanager.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.dao.BackfillCandidateLegTuple
import com.fidluc.moneymanager.data.database.dao.EnvelopeDao
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeMovementLedgerItem
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.data.database.model.RuleType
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
        targetDate: Long? = null,
        floorAmount: Double = 0.0,
        linkedAccountId: Long? = null,
        rolloverMode: RolloverMode = RolloverMode.ACCUMULATE,
        envelopeType: EnvelopeType = EnvelopeType.SPENDING,
        isProtected: Boolean = false,
        initialBalance: Double = 0.0,
        orderIndex: Int = 0
    ): Long = withContext(ioDispatcher) {
        require(initialBalance.isFinite() && initialBalance >= 0.0) {
            "Initial balance must be finite and non-negative: $initialBalance"
        }
        val enforcedRollover = if (envelopeType == EnvelopeType.RESERVE) {
            RolloverMode.ACCUMULATE
        } else {
            rolloverMode
        }
        try {
            val stdName = name.toStandardizedName()
            val createdId = envelopeDao.createEnvelopeWithOpeningBalance(
                envelope = EnvelopeEntity(
                    name = stdName,
                    colorHex = colorHex,
                    iconName = iconName,
                    targetMonthlyBudget = targetMonthlyBudget,
                    capAmount = capAmount,
                    targetDate = targetDate,
                    floorAmount = floorAmount,
                    linkedAccountId = linkedAccountId,
                    rolloverMode = enforcedRollover,
                    envelopeType = envelopeType,
                    isProtected = isProtected,
                    orderIndex = orderIndex
                ),
                initialBalance = initialBalance
            )
            if (envelopeType == EnvelopeType.ASSET_RESERVE && linkedAccountId != null) {
                envelopeDao.syncAssetReserveEnvelopeLink(createdId, linkedAccountId)
            }
            createdId
        } catch (_: SQLiteConstraintException) {
            throw IllegalArgumentException("An envelope with this name already exists.")
        }
    }

    suspend fun getEnvelopeById(id: Long): EnvelopeEntity? = withContext(ioDispatcher) {
        envelopeDao.getEnvelopeById(id)
    }

    suspend fun updateEnvelope(envelope: EnvelopeEntity) = withContext(ioDispatcher) {
        val enforcedRollover = if (envelope.envelopeType == EnvelopeType.RESERVE) {
            RolloverMode.ACCUMULATE
        } else {
            envelope.rolloverMode
        }
        try {
            val existing = envelopeDao.getEnvelopeById(envelope.id)
            val updated = envelope.copy(
                name = envelope.name.toStandardizedName(),
                rolloverMode = enforcedRollover,
                updatedAt = System.currentTimeMillis()
            )
            envelopeDao.updateEnvelope(updated)
            val linkChanged = existing == null ||
                    existing.envelopeType != updated.envelopeType ||
                    existing.linkedAccountId != updated.linkedAccountId
            if (linkChanged) {
                envelopeDao.syncAssetReserveEnvelopeLink(
                    envelopeId = updated.id,
                    linkedAssetAccountId = if (updated.envelopeType == EnvelopeType.ASSET_RESERVE) {
                        updated.linkedAccountId
                    } else {
                        null
                    }
                )
            }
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
                    notes = notes,
                    movementSource = EnvelopeTransactionEntity.SOURCE_INCOME_RULE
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

    suspend fun getActivePercentageSumExcluding(
        incomeCategoryId: Long,
        excludeRuleId: Long = 0L
    ): Double = withContext(ioDispatcher) {
        envelopeDao.getActivePercentageSumExcluding(incomeCategoryId, excludeRuleId)
    }

    suspend fun deleteArchivedEnvelope(envelopeId: Long): Boolean = withContext(ioDispatcher) {
        envelopeDao.deleteArchivedEnvelopeById(envelopeId) > 0
    }

    suspend fun deleteManualEnvelopeTransaction(txId: Long): Boolean = withContext(ioDispatcher) {
        envelopeDao.deleteManualEnvelopeTransactionById(txId) > 0
    }

    private suspend fun enforcePercentageLimitIfNeeded(
        rule: EnvelopeRuleEntity,
        excludeRuleId: Long
    ) {
        if (!rule.isActive || rule.ruleType != RuleType.PERCENTAGE) return
        val existingSum = envelopeDao.getActivePercentageSumExcluding(
            categoryId = rule.incomeCategoryId,
            excludeRuleId = excludeRuleId
        )
        val remaining = (100.0 - existingSum).coerceAtLeast(0.0)
        if (existingSum + rule.allocationValue > 100.0 + 1e-6) {
            val formattedRemaining = String.format(java.util.Locale.US, "%.2f%%", remaining)
            val formattedExisting = String.format(java.util.Locale.US, "%.2f%%", existingSum)
            throw IllegalStateException(
                "Total allocation exceeds 100% (already allocated: $formattedExisting, remaining: $formattedRemaining)."
            )
        }
    }

    suspend fun saveRule(rule: EnvelopeRuleEntity): Long = withContext(ioDispatcher) {
        envelopeDao.saveRuleAtomic(rule) { r, excludeId ->
            enforcePercentageLimitIfNeeded(r, excludeRuleId = excludeId)
        }
    }

    suspend fun updateRule(rule: EnvelopeRuleEntity) = withContext(ioDispatcher) {
        envelopeDao.saveRuleAtomic(rule) { r, excludeId ->
            enforcePercentageLimitIfNeeded(r, excludeRuleId = excludeId)
        }
    }

    suspend fun deleteRule(rule: EnvelopeRuleEntity) = withContext(ioDispatcher) {
        envelopeDao.deleteEnvelopeRule(rule)
    }

    suspend fun getEnvelopeInflowSince(envelopeId: Long, startTime: Long): Double =
        withContext(ioDispatcher) {
            envelopeDao.getEnvelopeInflowSince(envelopeId, startTime)
        }

    data class BackfillPreview(
        val matchedCount: Int,
        val skippedCount: Int,
        val totalDelta: Double,
        val rowsToInsert: List<EnvelopeTransactionEntity>
    )

    /**
     * Pure preview calculation for one-time historical envelope backfill.
     * Uses run-time parameters only — persists zero rule configuration columns.
     */
    suspend fun computeBackfillPreview(
        envelopeId: Long,
        accountId: Long,
        startTime: Long,
        endTime: Long,
        isFill: Boolean,
        isFixedAmount: Boolean,
        value: Double,
        skipExistingLinked: Boolean
    ): BackfillPreview = withContext(ioDispatcher) {
        require(value.isFinite() && value > 0.0) { "Amount / percentage must be positive." }
        val candidates = envelopeDao.getBackfillCandidateLegs(accountId, startTime, endTime)
            .filter { leg ->
                when (leg.accountType) {
                    "INCOME" -> leg.entryType == "CREDIT"
                    "EXPENSE" -> leg.entryType == "DEBIT"
                    "ASSET" -> if (isFill) leg.entryType == "DEBIT" else leg.entryType == "CREDIT"
                    "LIABILITY" -> if (isFill) leg.entryType == "CREDIT" else leg.entryType == "DEBIT"
                    else -> true
                }
            }
            .groupBy { it.journalId }
            .values
            .map { legs ->
                val first = legs.first()
                BackfillCandidateLegTuple(
                    journalId = first.journalId,
                    timestamp = first.timestamp,
                    amount = legs.sumOf { kotlin.math.abs(it.amount) },
                    description = first.description
                )
            }
            .sortedWith(compareBy({ it.timestamp }, { it.journalId }))
        val existingIds = if (skipExistingLinked) {
            envelopeDao.getExistingEnvelopeJournalIds(envelopeId).toSet()
        } else {
            emptySet()
        }
        var skipped = 0
        val rows = mutableListOf<EnvelopeTransactionEntity>()
        var totalDelta = 0.0
        val sign = if (isFill) 1.0 else -1.0

        for (leg in candidates) {
            if (skipExistingLinked && leg.journalId in existingIds) {
                skipped++
                continue
            }
            val raw = if (isFixedAmount) {
                value
            } else {
                kotlin.math.abs(leg.amount) * (value / 100.0)
            }
            val rounded = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(raw)
            if (rounded <= 0.0) continue
            val signed = rounded * sign
            totalDelta =
                com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(totalDelta + signed)
            val label = if (isFill) "Backfill credit" else "Backfill debit"
            val note = if (leg.description.isNotBlank()) "$label: ${leg.description}" else label
            rows.add(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    journalEntryId = leg.journalId,
                    amount = signed,
                    timestamp = leg.timestamp,
                    notes = note,
                    movementSource = EnvelopeTransactionEntity.SOURCE_BACKFILL
                )
            )
        }

        BackfillPreview(
            matchedCount = rows.size,
            skippedCount = skipped,
            totalDelta = totalDelta,
            rowsToInsert = rows
        )
    }

    suspend fun applyBackfill(
        envelopeId: Long,
        rows: List<EnvelopeTransactionEntity>
    ) = withContext(ioDispatcher) {
        if (rows.isEmpty()) return@withContext
        val envelope = envelopeDao.getEnvelopeById(envelopeId)
            ?: throw IllegalArgumentException("Envelope not found.")
        val hasDebit = rows.any { it.amount < 0.0 }
        if (hasDebit && envelope.isProtected) {
            throw IllegalStateException("Cannot apply debit backfill to protected envelope '${envelope.name}'. Disable protection first.")
        }
        envelopeDao.applyBackfillRows(rows, enforcePoolLimit = true)
    }
}
