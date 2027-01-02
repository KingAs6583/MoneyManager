package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeMovementLedgerItem
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToLong

/**
 * Data Access Object for virtual envelopes, allocation rules, and inter-bucket transfers.
 * Native SQLite aggregation computes current balance, allocations, and expenditures.
 */
@Dao
interface EnvelopeDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEnvelope(envelope: EnvelopeEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEnvelopes(envelopes: List<EnvelopeEntity>): List<Long>

    @Update
    suspend fun updateEnvelope(envelope: EnvelopeEntity)

    @Query("SELECT * FROM envelopes WHERE id = :id LIMIT 1")
    suspend fun getEnvelopeById(id: Long): EnvelopeEntity?

    @Query("SELECT * FROM envelopes WHERE is_archived = 0 ORDER BY order_index ASC, name ASC")
    fun observeAllActiveEnvelopes(): Flow<List<EnvelopeEntity>>

    @Query("SELECT * FROM envelopes WHERE is_archived = 1 ORDER BY order_index ASC, name ASC")
    fun observeArchivedEnvelopes(): Flow<List<EnvelopeEntity>>

    @Query("SELECT * FROM envelopes WHERE is_archived = 0 ORDER BY order_index ASC, name ASC")
    suspend fun getActiveEnvelopesSync(): List<EnvelopeEntity>

    @Transaction
    @Query(
        """
        SELECT COALESCE(SUM(et.amount), 0.0) 
        FROM envelope_transactions et
        LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
        WHERE et.envelope_id = :envelopeId 
          AND et.timestamp < :timestamp
          AND (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL))
    """
    )
    suspend fun getEnvelopeBalanceBeforeTimestamp(envelopeId: Long, timestamp: Long): Double

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEnvelopeRule(rule: EnvelopeRuleEntity): Long

    @Update
    suspend fun updateEnvelopeRule(rule: EnvelopeRuleEntity)

    @Delete
    suspend fun deleteEnvelopeRule(rule: EnvelopeRuleEntity)

    @Query("SELECT * FROM envelope_rules WHERE envelope_id = :envelopeId")
    fun observeRulesForEnvelope(envelopeId: Long): Flow<List<EnvelopeRuleEntity>>

    @Query("SELECT * FROM envelope_rules WHERE income_category_id = :categoryId AND is_active = 1 ORDER BY priority ASC")
    suspend fun getRulesForIncomeCategorySync(categoryId: Long): List<EnvelopeRuleEntity>

    /**
     * Emits all allocation rules (both active and inactive) ordered by priority and envelope.
     */
    @Query("SELECT * FROM envelope_rules ORDER BY priority ASC, envelope_id ASC")
    fun observeAllRules(): Flow<List<EnvelopeRuleEntity>>

    @Query("SELECT * FROM envelope_rules WHERE id = :id")
    suspend fun getRuleById(id: Long): EnvelopeRuleEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEnvelopeTransaction(transaction: EnvelopeTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEnvelopeTransactions(transactions: List<EnvelopeTransactionEntity>): List<Long>

    /**
     * Rich audit ledger joining journal descriptions and counterparty transfer envelopes.
     */
    @Transaction
    @Query(
        """
        SELECT 
            et.id AS id,
            et.envelope_id AS envelope_id,
            et.journal_entry_id AS journal_entry_id,
            et.amount AS amount,
            et.transfer_to_envelope_id AS transfer_to_envelope_id,
            target_env.name AS transfer_envelope_name,
            et.timestamp AS timestamp,
            et.notes AS notes,
            j.description AS journal_description,
            j.source_type AS journal_source_type,
            et.movement_source AS movement_source
        FROM envelope_transactions et
        LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
        LEFT JOIN envelopes target_env ON et.transfer_to_envelope_id = target_env.id
        WHERE et.envelope_id = :envelopeId
          AND (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL))
        ORDER BY et.timestamp DESC, et.id DESC
        LIMIT :limit OFFSET :offset
    """
    )
    fun observeEnvelopeMovementLedger(
        envelopeId: Long,
        limit: Int = 100,
        offset: Int = 0
    ): Flow<List<EnvelopeMovementLedgerItem>>

    @Query("SELECT * FROM envelope_transactions WHERE journal_entry_id = :journalId")
    fun observeEnvelopeTransactionsByJournalId(journalId: Long): Flow<List<EnvelopeTransactionEntity>>

    @Query("SELECT * FROM envelope_transactions WHERE journal_entry_id = :journalId")
    suspend fun getEnvelopeTransactionsByJournalId(journalId: Long): List<EnvelopeTransactionEntity>

    @Query("DELETE FROM envelope_transactions WHERE journal_entry_id = :journalId AND transfer_to_envelope_id IS NULL AND amount > 0.0 AND movement_source != 'BACKFILL'")
    suspend fun deleteIncomeAllocationsByJournalId(journalId: Long)

    /**
     * Native balance aggregation across all active virtual envelopes.
     * Computes total allocated, total spent, and current balance directly in SQLite.
     */
    @Transaction
    @Query(
        """
        SELECT 
            e.id AS envelope_id,
            e.name AS envelope_name,
            e.color_hex AS color_hex,
            e.icon_name AS icon_name,
            e.target_monthly_budget AS monthly_target,
            e.cap_amount AS cap_amount,
            e.target_date AS target_date,
            e.floor_amount AS floor_amount,
            e.linked_account_id AS linked_account_id,
            e.rollover_mode AS rollover_mode,
            e.envelope_type AS envelope_type,
            e.is_protected AS is_protected,
            COALESCE(SUM(CASE WHEN j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL) THEN et.amount ELSE 0.0 END), 0.0) AS current_balance,
            COALESCE(SUM(CASE WHEN (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL)) AND et.amount > 0 THEN et.amount ELSE 0.0 END), 0.0) AS total_allocated,
            COALESCE(SUM(CASE WHEN (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL)) AND et.amount < 0 THEN ABS(et.amount) ELSE 0.0 END), 0.0) AS total_spent
        FROM envelopes e
        LEFT JOIN envelope_transactions et ON e.id = et.envelope_id
        LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
        WHERE e.is_archived = 0
        GROUP BY e.id
        ORDER BY e.order_index ASC, e.name ASC
    """
    )
    fun observeAllEnvelopeBalances(): Flow<List<EnvelopeBalanceTuple>>

    @Transaction
    @Query(
        """
        SELECT 
            e.id AS envelope_id,
            e.name AS envelope_name,
            e.color_hex AS color_hex,
            e.icon_name AS icon_name,
            e.target_monthly_budget AS monthly_target,
            e.cap_amount AS cap_amount,
            e.target_date AS target_date,
            e.floor_amount AS floor_amount,
            e.linked_account_id AS linked_account_id,
            e.rollover_mode AS rollover_mode,
            e.envelope_type AS envelope_type,
            e.is_protected AS is_protected,
            COALESCE(SUM(CASE WHEN j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL) THEN et.amount ELSE 0.0 END), 0.0) AS current_balance,
            COALESCE(SUM(CASE WHEN (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL)) AND et.amount > 0 THEN et.amount ELSE 0.0 END), 0.0) AS total_allocated,
            COALESCE(SUM(CASE WHEN (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL)) AND et.amount < 0 THEN ABS(et.amount) ELSE 0.0 END), 0.0) AS total_spent
        FROM envelopes e
        LEFT JOIN envelope_transactions et ON e.id = et.envelope_id
        LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
        WHERE e.is_archived = 0
        GROUP BY e.id
        ORDER BY e.order_index ASC, e.name ASC
    """
    )
    suspend fun getAllEnvelopeBalancesSync(): List<EnvelopeBalanceTuple>

    /**
     * Native balance calculation for a single specific virtual envelope.
     */
    @Transaction
    @Query(
        """
        SELECT 
            e.id AS envelope_id,
            e.name AS envelope_name,
            e.color_hex AS color_hex,
            e.icon_name AS icon_name,
            e.target_monthly_budget AS monthly_target,
            e.cap_amount AS cap_amount,
            e.target_date AS target_date,
            e.floor_amount AS floor_amount,
            e.linked_account_id AS linked_account_id,
            e.rollover_mode AS rollover_mode,
            e.envelope_type AS envelope_type,
            e.is_protected AS is_protected,
            COALESCE(SUM(CASE WHEN j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL) THEN et.amount ELSE 0.0 END), 0.0) AS current_balance,
            COALESCE(SUM(CASE WHEN (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL)) AND et.amount > 0 THEN et.amount ELSE 0.0 END), 0.0) AS total_allocated,
            COALESCE(SUM(CASE WHEN (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL)) AND et.amount < 0 THEN ABS(et.amount) ELSE 0.0 END), 0.0) AS total_spent
        FROM envelopes e
        LEFT JOIN envelope_transactions et ON e.id = et.envelope_id
        LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
        WHERE e.id = :envelopeId
        GROUP BY e.id
    """
    )
    fun observeEnvelopeBalanceById(envelopeId: Long): Flow<EnvelopeBalanceTuple?>

    /**
     * Native aggregation summing the current balances of all active envelopes.
     */
    @Transaction
    @Query(
        """
        SELECT COALESCE(SUM(et.amount), 0.0) 
        FROM envelopes e 
        LEFT JOIN envelope_transactions et ON e.id = et.envelope_id 
        LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
        WHERE e.is_archived = 0 AND (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL))
    """
    )
    fun observeTotalEnvelopeAllocatedCash(): Flow<Double>

    @Query(
        """
        SELECT 
            COALESCE(
                SUM(
                    CASE 
                        WHEN j.id IS NOT NULL THEN
                            CASE 
                                WHEN a.type = 'ASSET' THEN 
                                    CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                                WHEN a.type = 'LIABILITY' THEN 
                                    CASE WHEN l.entry_type = 'CREDIT' THEN -l.amount ELSE l.amount END
                                ELSE 0.0
                            END
                        ELSE 0.0
                    END
                ), 0.0
            )
        FROM accounts a
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        WHERE a.is_active = 1 
          AND a.sub_type IN ('CASH', 'BANK') 
          AND a.include_in_net_worth = 1
    """
    )
    suspend fun getLiquidCashTotalSync(): Double

    @Query(
        """
        SELECT COALESCE(SUM(et.amount), 0.0)
        FROM envelopes e
        LEFT JOIN envelope_transactions et ON e.id = et.envelope_id
        LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
        WHERE e.is_archived = 0 AND (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL))
    """
    )
    suspend fun getTotalEnvelopeAllocatedCashSync(): Double

    @Query(
        """
        SELECT COALESCE(SUM(et.amount), 0.0)
        FROM envelope_transactions et
        LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
        WHERE et.envelope_id = :envelopeId
          AND (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL))
    """
    )
    suspend fun getEnvelopeBalanceSync(envelopeId: Long): Double

    @Transaction
    suspend fun allocateFundsIfAvailable(
        envelopeId: Long,
        amount: Double,
        notes: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        require(amount.isFinite() && amount > 0.0) { "Allocation amount must be positive: $amount" }
        val targetEnvelope = getEnvelopeById(envelopeId)
            ?: throw IllegalArgumentException("Envelope not found.")
        if (targetEnvelope.isArchived) {
            throw IllegalStateException("Cannot allocate funds to archived envelope '${targetEnvelope.name}'.")
        }
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        val requestedMinor = (roundedAmount * 100.0).roundToLong()
        require(requestedMinor > 0L) { "Allocation amount must be at least 0.01: $amount" }
        val liquidCash = getLiquidCashTotalSync()
        val allocatedCash = getTotalEnvelopeAllocatedCashSync()
        val availablePool = liquidCash - allocatedCash
        val availableMinor = (FinancialMathUtils.roundFiat(availablePool) * 100.0).roundToLong()
        if (requestedMinor > availableMinor) {
            throw IllegalStateException(
                "Insufficient unallocated cash in pool (available: ${
                    FinancialMathUtils.formatCurrency(
                        availablePool
                    )
                }, requested: ${FinancialMathUtils.formatCurrency(roundedAmount)})"
            )
        }
        insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = envelopeId,
                amount = roundedAmount,
                timestamp = timestamp,
                notes = notes
            )
        )
    }

    @Transaction
    suspend fun releaseToPoolIfAvailable(
        envelopeId: Long,
        amount: Double,
        notes: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        require(amount.isFinite() && amount > 0.0) { "Release amount must be positive: $amount" }
        val sourceEnvelope = getEnvelopeById(envelopeId)
        if (sourceEnvelope?.isProtected == true) {
            throw IllegalStateException("Cannot release funds out of protected envelope '${sourceEnvelope.name}'.")
        }
        val currentBalance = getEnvelopeBalanceSync(envelopeId)
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        val requestedMinor = (roundedAmount * 100.0).roundToLong()
        val currentMinor = (FinancialMathUtils.roundFiat(currentBalance) * 100.0).roundToLong()
        if (requestedMinor > currentMinor) {
            throw IllegalStateException(
                "Insufficient envelope balance (available: $currentBalance, requested: $amount)"
            )
        }
        insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = envelopeId,
                amount = -roundedAmount,
                timestamp = timestamp,
                notes = notes
            )
        )
    }

    @Transaction
    suspend fun createEnvelopeWithOpeningBalance(
        envelope: EnvelopeEntity,
        initialBalance: Double
    ): Long {
        val roundedInitial = if (initialBalance > 0.0) {
            require(initialBalance.isFinite()) { "Opening balance must be finite: $initialBalance" }
            FinancialMathUtils.roundFiat(initialBalance)
        } else {
            0.0
        }
        val requestedMinor = (roundedInitial * 100.0).roundToLong()
        if (requestedMinor > 0L) {
            val liquidCash = getLiquidCashTotalSync()
            val allocatedCash = getTotalEnvelopeAllocatedCashSync()
            val availablePool = liquidCash - allocatedCash
            val availableMinor = (FinancialMathUtils.roundFiat(availablePool) * 100.0).roundToLong()
            if (requestedMinor > availableMinor) {
                throw IllegalStateException(
                    "Insufficient unallocated cash in pool (available: $availablePool, requested: $roundedInitial)"
                )
            }
        }
        val envelopeId = insertEnvelope(envelope)
        if (requestedMinor > 0L) {
            insertEnvelopeTransaction(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    amount = roundedInitial,
                    timestamp = System.currentTimeMillis(),
                    notes = "Opening balance"
                )
            )
        }
        return envelopeId
    }

    @Transaction
    suspend fun replaceIncomeAllocations(
        journalId: Long,
        rows: List<EnvelopeTransactionEntity>
    ) {
        deleteIncomeAllocationsByJournalId(journalId)
        for (row in rows) {
            insertEnvelopeTransaction(row)
        }
    }

    @Query("UPDATE envelopes SET is_archived = 1, updated_at = :now WHERE id = :envelopeId")
    suspend fun markEnvelopeArchived(envelopeId: Long, now: Long = System.currentTimeMillis())

    @Transaction
    suspend fun archiveEnvelopeAndReleaseBalance(
        envelopeId: Long,
        now: Long = System.currentTimeMillis()
    ) {
        val balance = getEnvelopeBalanceSync(envelopeId)
        val roundedBalance = FinancialMathUtils.roundFiat(balance)
        val balanceMinor = (roundedBalance * 100.0).roundToLong()
        if (balanceMinor != 0L) {
            insertEnvelopeTransaction(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    amount = -roundedBalance,
                    timestamp = now,
                    notes = if (balanceMinor > 0L) "Auto-released on archive" else "Auto-offset deficit on archive",
                    movementSource = EnvelopeTransactionEntity.SOURCE_SYSTEM
                )
            )
        }
        markEnvelopeArchived(envelopeId, now)
    }

    /**
     * Atomic inter-envelope transfer: moves funds between virtual buckets without altering
     * the physical bank account or core double-entry ledger.
     */
    @Transaction
    suspend fun transferBetweenEnvelopes(
        fromEnvelopeId: Long,
        toEnvelopeId: Long,
        amount: Double,
        timestamp: Long = System.currentTimeMillis(),
        notes: String = "Inter-envelope transfer"
    ) {
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        require(amount.isFinite() && roundedAmount > 0.0) { "Transfer amount must be strictly positive: $amount" }
        require(fromEnvelopeId != toEnvelopeId) { "Source and destination envelopes must be distinct." }

        val sourceEnvelope = getEnvelopeById(fromEnvelopeId)
            ?: throw IllegalArgumentException("Source envelope not found.")
        val destEnvelope = getEnvelopeById(toEnvelopeId)
            ?: throw IllegalArgumentException("Destination envelope not found.")
        if (sourceEnvelope.isArchived) {
            throw IllegalStateException("Cannot transfer funds out of archived envelope '${sourceEnvelope.name}'.")
        }
        if (destEnvelope.isArchived) {
            throw IllegalStateException("Cannot transfer funds into archived envelope '${destEnvelope.name}'.")
        }
        if (sourceEnvelope.isProtected) {
            throw IllegalStateException("Cannot transfer funds out of protected envelope '${sourceEnvelope.name}'.")
        }
        val requestedMinor = (roundedAmount * 100.0).roundToLong()
        val currentBalance = getEnvelopeBalanceSync(fromEnvelopeId)
        val currentMinor = (FinancialMathUtils.roundFiat(currentBalance) * 100.0).roundToLong()
        if (requestedMinor > currentMinor) {
            throw IllegalStateException(
                "Insufficient envelope balance (available: $currentBalance, requested: $roundedAmount)"
            )
        }

        insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = fromEnvelopeId,
                amount = -roundedAmount,
                transferToEnvelopeId = toEnvelopeId,
                timestamp = timestamp,
                notes = notes,
                movementSource = EnvelopeTransactionEntity.SOURCE_TRANSFER
            )
        )

        insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = toEnvelopeId,
                amount = roundedAmount,
                transferToEnvelopeId = fromEnvelopeId,
                timestamp = timestamp,
                notes = notes,
                movementSource = EnvelopeTransactionEntity.SOURCE_TRANSFER
            )
        )
    }

    @Query("SELECT COALESCE(SUM(allocation_value), 0.0) FROM envelope_rules WHERE income_category_id = :categoryId AND is_active = 1 AND rule_type = 'PERCENTAGE' AND id != :excludeRuleId")
    suspend fun getActivePercentageSumExcluding(categoryId: Long, excludeRuleId: Long): Double

    @Query("DELETE FROM envelopes WHERE id = :envelopeId AND is_archived = 1")
    suspend fun deleteArchivedEnvelopeById(envelopeId: Long): Int

    @Query("DELETE FROM envelope_transactions WHERE id = :txId AND movement_source = 'MANUAL' AND journal_entry_id IS NULL AND transfer_to_envelope_id IS NULL")
    suspend fun deleteManualEnvelopeTransactionById(txId: Long): Int

    @Query("UPDATE asset_holdings SET reserve_envelope_id = NULL WHERE reserve_envelope_id = :envelopeId")
    suspend fun clearAssetReserveEnvelopeLink(envelopeId: Long)

    @Query("UPDATE asset_holdings SET reserve_envelope_id = :envelopeId WHERE account_id = :accountId")
    suspend fun setAssetReserveEnvelopeLinkByAccountId(accountId: Long, envelopeId: Long)

    @Transaction
    suspend fun syncAssetReserveEnvelopeLink(envelopeId: Long, linkedAssetAccountId: Long?) {
        clearAssetReserveEnvelopeLink(envelopeId)
        if (linkedAssetAccountId != null) {
            setAssetReserveEnvelopeLinkByAccountId(linkedAssetAccountId, envelopeId)
        }
    }

    @Transaction
    suspend fun createEnvelopeAndSyncAssetLink(
        envelope: EnvelopeEntity,
        initialBalance: Double
    ): Long {
        val createdId = createEnvelopeWithOpeningBalance(
            envelope = envelope,
            initialBalance = initialBalance
        )
        if (envelope.envelopeType == com.fidluc.moneymanager.data.database.model.EnvelopeType.ASSET_RESERVE &&
            envelope.linkedAccountId != null
        ) {
            syncAssetReserveEnvelopeLink(createdId, envelope.linkedAccountId)
        }
        return createdId
    }

    @Transaction
    suspend fun updateEnvelopeAndSyncAssetLink(updated: EnvelopeEntity) {
        val existing = getEnvelopeById(updated.id)
        updateEnvelope(updated)
        val linkChanged = existing == null ||
                existing.envelopeType != updated.envelopeType ||
                existing.linkedAccountId != updated.linkedAccountId
        if (linkChanged) {
            syncAssetReserveEnvelopeLink(
                envelopeId = updated.id,
                linkedAssetAccountId = if (updated.envelopeType == com.fidluc.moneymanager.data.database.model.EnvelopeType.ASSET_RESERVE) {
                    updated.linkedAccountId
                } else {
                    null
                }
            )
        }
    }

    @Transaction
    suspend fun saveRuleAtomic(
        rule: EnvelopeRuleEntity,
        enforceLimit: suspend (EnvelopeRuleEntity, Long) -> Unit
    ): Long {
        if (rule.id == 0L && rule.isActive) {
            val existing = getAllEnvelopeRules().firstOrNull {
                it.isActive &&
                        it.incomeCategoryId == rule.incomeCategoryId &&
                        it.envelopeId == rule.envelopeId
            }
            if (existing != null) {
                enforceLimit(rule, existing.id)
                updateEnvelopeRule(
                    existing.copy(
                        ruleType = rule.ruleType,
                        allocationValue = rule.allocationValue,
                        priority = rule.priority,
                        spilloverEnvelopeId = rule.spilloverEnvelopeId,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                return existing.id
            }
        }
        enforceLimit(rule, rule.id)
        return if (rule.id == 0L) {
            insertEnvelopeRule(rule)
        } else {
            updateEnvelopeRule(rule.copy(updatedAt = System.currentTimeMillis()))
            rule.id
        }
    }

    @Query("SELECT * FROM envelopes ORDER BY order_index ASC, id ASC")
    suspend fun getAllEnvelopes(): List<EnvelopeEntity>

    @Query("SELECT * FROM envelope_rules ORDER BY priority ASC, envelope_id ASC")
    suspend fun getAllEnvelopeRules(): List<EnvelopeRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEnvelopeRules(rules: List<EnvelopeRuleEntity>): List<Long>

    @Query("DELETE FROM envelope_rules")
    suspend fun deleteAllEnvelopeRules()

    @Query("DELETE FROM envelopes")
    suspend fun deleteAllEnvelopes()

    @Query(
        """
        SELECT j.id AS journalId,
               j.timestamp AS timestamp,
               l.amount AS amount,
               j.description AS description,
               l.entry_type AS entryType,
               a.type AS accountType
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        INNER JOIN accounts a ON a.id = l.account_id
        WHERE l.account_id = :accountId
          AND a.type != 'EQUITY'
          AND j.timestamp >= :startTime
          AND j.timestamp <= :endTime
          AND j.is_voided = 0
          AND j.reversal_of_id IS NULL
        ORDER BY j.timestamp ASC, j.id ASC
    """
    )
    suspend fun getBackfillCandidateLegs(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): List<BackfillCandidateLegTuple>

    @Query(
        """
        SELECT DISTINCT journal_entry_id
        FROM envelope_transactions
        WHERE envelope_id = :envelopeId
          AND journal_entry_id IS NOT NULL
    """
    )
    suspend fun getExistingEnvelopeJournalIds(envelopeId: Long): List<Long>

    @Transaction
    suspend fun applyBackfillRows(
        rows: List<EnvelopeTransactionEntity>,
        enforcePoolLimit: Boolean = true
    ) {
        if (rows.isEmpty()) return
        val groupedByEnvelope = rows.groupBy { it.envelopeId }
        for ((envId, envRows) in groupedByEnvelope) {
            val envelope = getEnvelopeById(envId)
                ?: throw IllegalStateException("Cannot apply backfill: envelope not found.")
            if (envelope.isArchived) {
                throw IllegalStateException(
                    "Cannot apply backfill to archived envelope '${envelope.name}'."
                )
            }
            val hasDebit = envRows.any { it.amount < 0.0 }
            if (hasDebit && envelope.isProtected) {
                throw IllegalStateException(
                    "Cannot apply debit backfill to protected envelope '${envelope.name}'. Disable protection first."
                )
            }
            val envDelta = FinancialMathUtils.roundFiat(envRows.sumOf { it.amount })
            val envDeltaMinor = (envDelta * 100.0).roundToLong()
            if (envDeltaMinor < 0L) {
                val currentBalance = getEnvelopeBalanceSync(envId)
                val currentMinor =
                    (FinancialMathUtils.roundFiat(currentBalance) * 100.0).roundToLong()
                if (currentMinor + envDeltaMinor < 0L) {
                    throw IllegalStateException(
                        "Backfill debit exceeds envelope balance (available: $currentBalance, requested: ${
                            kotlin.math.abs(
                                envDelta
                            )
                        })"
                    )
                }
            }
        }
        if (enforcePoolLimit) {
            val totalDelta = FinancialMathUtils.roundFiat(rows.sumOf { it.amount })
            val totalDeltaMinor = (totalDelta * 100.0).roundToLong()
            if (totalDeltaMinor > 0L) {
                val liquidCash = getLiquidCashTotalSync()
                val allocatedCash = getTotalEnvelopeAllocatedCashSync()
                val availablePool = liquidCash - allocatedCash
                val availableMinor =
                    (FinancialMathUtils.roundFiat(availablePool) * 100.0).roundToLong()
                if (totalDeltaMinor > availableMinor) {
                    throw IllegalStateException(
                        "Backfill exceeds available unallocated cash (available: $availablePool, requested: $totalDelta)"
                    )
                }
            }
        }
        insertEnvelopeTransactions(rows)
    }

    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN et.amount > 0 THEN et.amount ELSE 0.0 END), 0.0)
        FROM envelope_transactions et
        LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
        WHERE et.envelope_id = :envelopeId
          AND et.timestamp >= :startTime
          AND (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL))
    """
    )
    suspend fun getEnvelopeInflowSince(envelopeId: Long, startTime: Long): Double

    @Query(
        """
        SELECT et.envelope_id AS envelopeId,
               COALESCE(SUM(CASE WHEN et.amount > 0 THEN et.amount ELSE 0.0 END), 0.0) AS totalAllocated,
               COALESCE(SUM(CASE WHEN et.amount < 0 THEN ABS(et.amount) ELSE 0.0 END), 0.0) AS totalSpent
        FROM envelope_transactions et
        LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
        WHERE et.timestamp >= :startTime
          AND et.timestamp <= :endTime
          AND (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL))
        GROUP BY et.envelope_id
    """
    )
    suspend fun getEnvelopePeriodFlowsBetween(
        startTime: Long,
        endTime: Long
    ): List<EnvelopePeriodFlowTuple>

    @Query("UPDATE envelope_transactions SET timestamp = timestamp - :shiftMs")
    suspend fun shiftAllMovementTimestampsBack(shiftMs: Long): Int

    @Query("UPDATE envelopes SET target_date = target_date - :shiftMs WHERE target_date IS NOT NULL AND is_archived = 0")
    suspend fun shiftActiveGoalTargetDatesBack(shiftMs: Long): Int
}

data class EnvelopePeriodFlowTuple(
    val envelopeId: Long,
    val totalAllocated: Double,
    val totalSpent: Double
)

data class BackfillCandidateLegTuple(
    val journalId: Long,
    val timestamp: Long,
    val amount: Double,
    val description: String,
    val entryType: String = "",
    val accountType: String = ""
)
