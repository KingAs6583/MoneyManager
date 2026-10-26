package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import kotlinx.coroutines.flow.Flow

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

    @Delete
    suspend fun deleteEnvelope(envelope: EnvelopeEntity)

    @Query("SELECT * FROM envelopes WHERE id = :id LIMIT 1")
    suspend fun getEnvelopeById(id: Long): EnvelopeEntity?

    @Query("SELECT * FROM envelopes WHERE is_archived = 0 ORDER BY order_index ASC, name ASC")
    fun observeAllActiveEnvelopes(): Flow<List<EnvelopeEntity>>

    @Query("SELECT * FROM envelopes WHERE is_archived = 0 ORDER BY order_index ASC, name ASC")
    suspend fun getActiveEnvelopesSync(): List<EnvelopeEntity>

    @Query(
        """
        SELECT COALESCE(SUM(amount), 0.0) 
        FROM envelope_transactions 
        WHERE envelope_id = :envelopeId AND timestamp < :timestamp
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
    fun observeRulesForIncomeCategory(categoryId: Long): Flow<List<EnvelopeRuleEntity>>

    @Query("SELECT * FROM envelope_rules WHERE income_category_id = :categoryId AND is_active = 1 ORDER BY priority ASC")
    suspend fun getRulesForIncomeCategorySync(categoryId: Long): List<EnvelopeRuleEntity>

    @Query("SELECT * FROM envelope_rules ORDER BY priority ASC, envelope_id ASC")
    fun observeAllActiveRules(): Flow<List<EnvelopeRuleEntity>>

    @Query("SELECT * FROM envelope_rules WHERE id = :id")
    suspend fun getRuleById(id: Long): EnvelopeRuleEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEnvelopeTransaction(transaction: EnvelopeTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEnvelopeTransactions(transactions: List<EnvelopeTransactionEntity>): List<Long>

    @Query("""
        SELECT * FROM envelope_transactions 
        WHERE envelope_id = :envelopeId 
        ORDER BY timestamp DESC, id DESC 
        LIMIT :limit OFFSET :offset
    """)
    fun observeEnvelopeTransactions(
        envelopeId: Long,
        limit: Int = 50,
        offset: Int = 0
    ): Flow<List<EnvelopeTransactionEntity>>

    /**
     * Native balance aggregation across all active virtual envelopes.
     * Computes total allocated, total spent, and current balance directly in SQLite.
     */
    @Query("""
        SELECT 
            e.id AS envelope_id,
            e.name AS envelope_name,
            e.color_hex AS color_hex,
            e.icon_name AS icon_name,
            e.target_monthly_budget AS monthly_target,
            e.cap_amount AS cap_amount,
            e.rollover_mode AS rollover_mode,
            e.envelope_type AS envelope_type,
            e.is_protected AS is_protected,
            COALESCE(SUM(et.amount), 0.0) AS current_balance,
            COALESCE(SUM(CASE WHEN et.amount > 0 THEN et.amount ELSE 0.0 END), 0.0) AS total_allocated,
            COALESCE(SUM(CASE WHEN et.amount < 0 THEN ABS(et.amount) ELSE 0.0 END), 0.0) AS total_spent
        FROM envelopes e
        LEFT JOIN envelope_transactions et ON e.id = et.envelope_id
        WHERE e.is_archived = 0
        GROUP BY e.id
        ORDER BY e.order_index ASC, e.name ASC
    """)
    fun observeAllEnvelopeBalances(): Flow<List<EnvelopeBalanceTuple>>

    @Query(
        """
        SELECT 
            e.id AS envelope_id,
            e.name AS envelope_name,
            e.color_hex AS color_hex,
            e.icon_name AS icon_name,
            e.target_monthly_budget AS monthly_target,
            e.cap_amount AS cap_amount,
            e.rollover_mode AS rollover_mode,
            e.envelope_type AS envelope_type,
            e.is_protected AS is_protected,
            COALESCE(SUM(et.amount), 0.0) AS current_balance,
            COALESCE(SUM(CASE WHEN et.amount > 0 THEN et.amount ELSE 0.0 END), 0.0) AS total_allocated,
            COALESCE(SUM(CASE WHEN et.amount < 0 THEN ABS(et.amount) ELSE 0.0 END), 0.0) AS total_spent
        FROM envelopes e
        LEFT JOIN envelope_transactions et ON e.id = et.envelope_id
        WHERE e.is_archived = 0
        GROUP BY e.id
        ORDER BY e.order_index ASC, e.name ASC
    """
    )
    suspend fun getAllEnvelopeBalancesSync(): List<EnvelopeBalanceTuple>

    /**
     * Native balance calculation for a single specific virtual envelope.
     */
    @Query("""
        SELECT 
            e.id AS envelope_id,
            e.name AS envelope_name,
            e.color_hex AS color_hex,
            e.icon_name AS icon_name,
            e.target_monthly_budget AS monthly_target,
            e.cap_amount AS cap_amount,
            e.rollover_mode AS rollover_mode,
            e.envelope_type AS envelope_type,
            e.is_protected AS is_protected,
            COALESCE(SUM(et.amount), 0.0) AS current_balance,
            COALESCE(SUM(CASE WHEN et.amount > 0 THEN et.amount ELSE 0.0 END), 0.0) AS total_allocated,
            COALESCE(SUM(CASE WHEN et.amount < 0 THEN ABS(et.amount) ELSE 0.0 END), 0.0) AS total_spent
        FROM envelopes e
        LEFT JOIN envelope_transactions et ON e.id = et.envelope_id
        WHERE e.id = :envelopeId
        GROUP BY e.id
    """)
    fun observeEnvelopeBalanceById(envelopeId: Long): Flow<EnvelopeBalanceTuple?>

    /**
     * Native aggregation summing the current balances of all active envelopes.
     */
    @Query(
        """
        SELECT COALESCE(SUM(et.amount), 0.0) 
        FROM envelopes e 
        LEFT JOIN envelope_transactions et ON e.id = et.envelope_id 
        WHERE e.is_archived = 0
    """
    )
    fun observeTotalEnvelopeAllocatedCash(): Flow<Double>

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
        require(amount > 0.0) { "Transfer amount must be strictly positive: $amount" }
        require(fromEnvelopeId != toEnvelopeId) { "Source and destination envelopes must be distinct." }

        val sourceEnvelope = getEnvelopeById(fromEnvelopeId)
        if (sourceEnvelope?.isProtected == true) {
            throw IllegalStateException("Cannot transfer funds out of protected envelope '${sourceEnvelope.name}'.")
        }

        insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = fromEnvelopeId,
                amount = -amount,
                transferToEnvelopeId = toEnvelopeId,
                timestamp = timestamp,
                notes = notes
            )
        )

        insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = toEnvelopeId,
                amount = amount,
                transferToEnvelopeId = fromEnvelopeId,
                timestamp = timestamp,
                notes = notes
            )
        )
    }
}
