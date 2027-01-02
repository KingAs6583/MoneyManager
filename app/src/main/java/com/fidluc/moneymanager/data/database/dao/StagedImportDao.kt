package com.fidluc.moneymanager.data.database.dao

import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedRowStatus
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.NarrationQuality
import com.fidluc.moneymanager.data.database.model.StatementMatchSource
import kotlinx.coroutines.flow.Flow

@Immutable
data class SandboxAccountSummaryTuple(
    val accountId: Long,
    val accountName: String,
    val accountSubType: AccountSubType,
    val totalCount: Int,
    val selectedForMoveCount: Int,
    val selectedUncategorizedCount: Int = 0,
    val readyCount: Int,
    val uncategorizedCount: Int,
    val duplicateCount: Int,
    val readyInflow: Double,
    val readyOutflow: Double,
    val uncatInflow: Double = 0.0,
    val uncatOutflow: Double = 0.0,
    val minTimestamp: Long? = null,
    val maxTimestamp: Long? = null
)

@Immutable
data class SandboxCategoryBreakdownTuple(
    val categoryId: Long,
    val categoryName: String,
    val rowCount: Int,
    val totalDebit: Double,
    val totalCredit: Double
)

@Immutable
data class StagedSandboxRowTuple(
    val id: Long,
    val batchId: Long,
    val targetAccountId: Long,
    val accountName: String,
    val accountSubType: AccountSubType,
    val timestamp: Long,
    val description: String,
    val customTitle: String?,
    val debitAmount: Double,
    val creditAmount: Double,
    val fingerprint: String,
    val duplicateStatus: StagedDuplicateStatus,
    val matchedDescription: String?,
    val suggestedCategoryId: Long?,
    val suggestedCategoryName: String,
    val linkedAssetId: Long?,
    val linkedAssetName: String?,
    val capitalizeAssetName: String? = null,
    val capitalizeAssetDate: Long? = null,
    val splitLoanPrincipal: Boolean,
    val includeRawInNotes: Boolean,
    val isSelectedForMove: Boolean,
    val triageBucket: StagedTriageBucket,
    val extractedReference: String? = null,
    val extractedMerchant: String? = null,
    val paymentRail: String? = null,
    val matchSource: StatementMatchSource = StatementMatchSource.NONE,
    val narrationQuality: NarrationQuality = NarrationQuality.CLEAR,
    val rawDescription: String? = null,
    val matchedJournalId: Long? = null
)

@Dao
interface StagedImportDao {

    @Query("SELECT * FROM staged_transactions WHERE id = :id LIMIT 1")
    suspend fun getStagedById(id: Long): StagedTransactionEntity?

    @Query(
        """
        SELECT * FROM staged_transactions
        WHERE batch_id = :batchId AND status IN ('PENDING', 'UNCATEGORIZED')
        ORDER BY timestamp DESC, id ASC
        """
    )
    fun observePendingByBatch(batchId: Long): Flow<List<StagedTransactionEntity>>

    @Query(
        """
        SELECT * FROM staged_transactions
        WHERE batch_id = :batchId AND status IN ('PENDING', 'UNCATEGORIZED')
        ORDER BY timestamp DESC, id ASC
        """
    )
    suspend fun getPendingByBatch(batchId: Long): List<StagedTransactionEntity>

    @Query("SELECT COUNT(*) FROM staged_transactions WHERE status IN ('PENDING', 'UNCATEGORIZED')")
    fun observeAllPendingCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
        ORDER BY timestamp DESC, id ASC
        """
    )
    fun observeAllPending(): Flow<List<StagedTransactionEntity>>

    @Query(
        """
        SELECT * FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
        ORDER BY timestamp DESC, id ASC
        """
    )
    suspend fun getAllPending(): List<StagedTransactionEntity>

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
          AND duplicate_status IN ('EXACT_DUPLICATE', 'POSSIBLE_DUPLICATE')
        """
    )
    suspend fun deleteAllPendingDuplicates(): Int

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE batch_id = :batchId
          AND status IN ('PENDING', 'UNCATEGORIZED')
        """
    )
    suspend fun deletePendingByBatch(batchId: Long): Int

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
        """
    )
    suspend fun deleteAllPending(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStagedBatch(rows: List<StagedTransactionEntity>)

    @Query(
        """
        UPDATE staged_transactions
        SET suggested_category_id = :categoryId,
            suggested_category_name = :categoryName,
            status = :status,
            updated_at = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateCategoryOverride(
        id: Long,
        categoryId: Long?,
        categoryName: String,
        status: StagedRowStatus,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE staged_transactions
        SET is_selected_for_move = :isSelected,
            updated_at = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateSelection(
        id: Long,
        isSelected: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE batch_id = :batchId
          AND status IN ('PENDING', 'UNCATEGORIZED')
          AND duplicate_status IN ('EXACT_DUPLICATE', 'POSSIBLE_DUPLICATE')
        """
    )
    suspend fun deleteDuplicatesInBatch(batchId: Long): Int

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE batch_id = :batchId
          AND target_account_id = :accountId
          AND status IN ('PENDING', 'UNCATEGORIZED')
          AND duplicate_status IN ('EXACT_DUPLICATE', 'POSSIBLE_DUPLICATE')
        """
    )
    suspend fun deleteDuplicatesInBatchForAccount(batchId: Long, accountId: Long): Int

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE target_account_id = :accountId
          AND status IN ('PENDING', 'UNCATEGORIZED')
          AND duplicate_status IN ('EXACT_DUPLICATE', 'POSSIBLE_DUPLICATE')
        """
    )
    suspend fun deleteAllPendingDuplicatesForAccount(accountId: Long): Int

    @Query(
        """
        UPDATE staged_transactions
        SET suggested_category_id = :categoryId,
            suggested_category_name = :categoryName,
            linked_asset_id = :linkedAssetId,
            status = :status,
            updated_at = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateRowClassification(
        id: Long,
        categoryId: Long?,
        categoryName: String,
        linkedAssetId: Long?,
        status: StagedRowStatus,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE staged_transactions
        SET suggested_category_id = :categoryId,
            suggested_category_name = :categoryName,
            linked_asset_id = :linkedAssetId,
            status = :status,
            updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun updateBatchClassification(
        ids: List<Long>,
        categoryId: Long?,
        categoryName: String,
        linkedAssetId: Long?,
        status: StagedRowStatus,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE staged_transactions
        SET status = 'DISCARDED',
            is_selected_for_move = 0,
            updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun markDiscarded(ids: List<Long>, updatedAt: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE staged_transactions
        SET status = 'CONFIRMED_MOVED',
            updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun markMoved(ids: List<Long>, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM merchant_rules ORDER BY hit_count DESC, updated_at DESC")
    suspend fun getAllMerchantRules(): List<MerchantRuleEntity>

    @Query("SELECT * FROM merchant_rules ORDER BY hit_count DESC, updated_at DESC")
    fun observeAllMerchantRules(): Flow<List<MerchantRuleEntity>>

    @Query("DELETE FROM merchant_rules WHERE id = :id")
    suspend fun deleteMerchantRuleById(id: Long): Int

    @Query(
        """
        SELECT * FROM staged_transactions
        WHERE target_account_id = :targetAccountId AND status IN ('PENDING', 'UNCATEGORIZED')
        ORDER BY timestamp DESC, id ASC
        """
    )
    suspend fun getPendingByAccount(targetAccountId: Long): List<StagedTransactionEntity>

    @Query(
        """
        UPDATE staged_transactions
        SET duplicate_status = :duplicateStatus,
            matched_journal_id = :matchedJournalId,
            matched_description = :matchedDescription,
            is_selected_for_move = :isSelectedForMove,
            updated_at = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateRowDuplicateStatus(
        id: Long,
        duplicateStatus: StagedDuplicateStatus,
        matchedJournalId: Long?,
        matchedDescription: String?,
        isSelectedForMove: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE staged_transactions
        SET suggested_category_id = :categoryId,
            suggested_category_name = :categoryName,
            linked_asset_id = :linkedAssetId,
            capitalize_asset_name = NULL,
            capitalize_asset_date = NULL,
            triage_bucket = COALESCE(:triageBucket, triage_bucket),
            split_loan_principal = :splitLoanPrincipal,
            match_source = COALESCE(:matchSource, match_source),
            status = :status,
            updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun updateBatchClassificationWithTriage(
        ids: List<Long>,
        categoryId: Long?,
        categoryName: String,
        linkedAssetId: Long?,
        triageBucket: StagedTriageBucket?,
        splitLoanPrincipal: Boolean,
        status: StagedRowStatus,
        matchSource: StatementMatchSource? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE staged_transactions
        SET triage_bucket = :triageBucket,
            updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun updateTriageBucket(
        ids: List<Long>,
        triageBucket: StagedTriageBucket,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE staged_transactions
        SET split_loan_principal = :splitLoanPrincipal,
            updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun updateSplitLoanPrincipal(
        ids: List<Long>,
        splitLoanPrincipal: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        SELECT * FROM merchant_rules
        WHERE id = :id
        LIMIT 1
        """
    )
    suspend fun findMerchantRuleById(id: Long): MerchantRuleEntity?

    @Query(
        """
        SELECT * FROM merchant_rules
        WHERE normalized_pattern = :pattern AND is_expense = :isExpense
        LIMIT 1
        """
    )
    suspend fun findMerchantRule(pattern: String, isExpense: Boolean): MerchantRuleEntity?

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE target_account_id = :targetAccountId
          AND status IN ('PENDING', 'UNCATEGORIZED')
        """
    )
    suspend fun deletePendingByAccount(targetAccountId: Long): Int

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
          AND (suggested_category_id IS NULL OR suggested_category_id <= 0)
          AND capitalize_asset_name IS NULL
          AND (:batchId IS NULL OR batch_id = :batchId)
          AND (:accountIdFilter IS NULL OR target_account_id = :accountIdFilter)
        """
    )
    suspend fun deletePendingUncategorized(batchId: Long?, accountIdFilter: Long?): Int

    @Query(
        """
        SELECT * FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
          AND (:batchId IS NULL OR batch_id = :batchId)
          AND triage_bucket != 'SANDBOX_GENERAL'
        ORDER BY timestamp DESC, id ASC
        """
    )
    fun observeTriageRows(batchId: Long?): Flow<List<StagedTransactionEntity>>

    @Query(
        """
        SELECT
            s.target_account_id AS accountId,
            COALESCE(a.name, 'Bank Account') AS accountName,
            COALESCE(a.sub_type, 'BANK') AS accountSubType,
            COUNT(*) AS totalCount,
            SUM(CASE WHEN s.is_selected_for_move = 1 THEN 1 ELSE 0 END) AS selectedForMoveCount,
            SUM(CASE WHEN s.is_selected_for_move = 1 AND (s.suggested_category_id IS NULL OR s.suggested_category_id <= 0) AND s.capitalize_asset_name IS NULL THEN 1 ELSE 0 END) AS selectedUncategorizedCount,
            SUM(CASE WHEN (s.suggested_category_id IS NOT NULL AND s.suggested_category_id > 0) OR s.capitalize_asset_name IS NOT NULL THEN 1 ELSE 0 END) AS readyCount,
            SUM(CASE WHEN (s.suggested_category_id IS NULL OR s.suggested_category_id <= 0) AND s.capitalize_asset_name IS NULL THEN 1 ELSE 0 END) AS uncategorizedCount,
            SUM(CASE WHEN s.duplicate_status != 'NONE' THEN 1 ELSE 0 END) AS duplicateCount,
            SUM(CASE WHEN s.is_selected_for_move = 1 AND ((s.suggested_category_id IS NOT NULL AND s.suggested_category_id > 0) OR s.capitalize_asset_name IS NOT NULL) THEN s.credit_amount ELSE 0.0 END) AS readyInflow,
            SUM(CASE WHEN s.is_selected_for_move = 1 AND ((s.suggested_category_id IS NOT NULL AND s.suggested_category_id > 0) OR s.capitalize_asset_name IS NOT NULL) THEN s.debit_amount ELSE 0.0 END) AS readyOutflow,
            SUM(CASE WHEN s.is_selected_for_move = 1 AND (s.suggested_category_id IS NULL OR s.suggested_category_id <= 0) AND s.capitalize_asset_name IS NULL THEN s.credit_amount ELSE 0.0 END) AS uncatInflow,
            SUM(CASE WHEN s.is_selected_for_move = 1 AND (s.suggested_category_id IS NULL OR s.suggested_category_id <= 0) AND s.capitalize_asset_name IS NULL THEN s.debit_amount ELSE 0.0 END) AS uncatOutflow,
            MIN(s.timestamp) AS minTimestamp,
            MAX(s.timestamp) AS maxTimestamp
        FROM staged_transactions s
        LEFT JOIN accounts a ON s.target_account_id = a.id
        WHERE s.status IN ('PENDING', 'UNCATEGORIZED')
          AND (:batchId IS NULL OR s.batch_id = :batchId)
          AND (:startTimestamp IS NULL OR s.timestamp >= :startTimestamp)
          AND (:endTimestamp IS NULL OR s.timestamp <= :endTimestamp)
        GROUP BY s.target_account_id
        ORDER BY a.name ASC, s.target_account_id ASC
        """
    )
    fun observeSandboxAccountSummaries(
        batchId: Long?,
        startTimestamp: Long? = null,
        endTimestamp: Long? = null
    ): Flow<List<SandboxAccountSummaryTuple>>

    @Query(
        """
        SELECT
            s.id AS id,
            s.batch_id AS batchId,
            s.target_account_id AS targetAccountId,
            COALESCE(a.name, 'Bank Account') AS accountName,
            COALESCE(a.sub_type, 'BANK') AS accountSubType,
            s.timestamp AS timestamp,
            s.description AS description,
            s.custom_title AS customTitle,
            s.debit_amount AS debitAmount,
            s.credit_amount AS creditAmount,
            s.fingerprint AS fingerprint,
            s.duplicate_status AS duplicateStatus,
            s.matched_description AS matchedDescription,
            s.suggested_category_id AS suggestedCategoryId,
            s.suggested_category_name AS suggestedCategoryName,
            s.linked_asset_id AS linkedAssetId,
            ast.asset_name AS linkedAssetName,
            s.capitalize_asset_name AS capitalizeAssetName,
            s.capitalize_asset_date AS capitalizeAssetDate,
            s.split_loan_principal AS splitLoanPrincipal,
            s.include_raw_in_notes AS includeRawInNotes,
            s.is_selected_for_move AS isSelectedForMove,
            s.triage_bucket AS triageBucket,
            s.extracted_reference AS extractedReference,
            s.extracted_merchant AS extractedMerchant,
            s.payment_rail AS paymentRail,
            s.match_source AS matchSource,
            s.narration_quality AS narrationQuality,
            s.raw_description AS rawDescription,
            s.matched_journal_id AS matchedJournalId
        FROM staged_transactions s
        LEFT JOIN accounts a ON s.target_account_id = a.id
        LEFT JOIN asset_holdings ast ON s.linked_asset_id = ast.id
        WHERE s.status IN ('PENDING', 'UNCATEGORIZED')
          AND (:batchId IS NULL OR s.batch_id = :batchId)
          AND (:accountIdFilter IS NULL OR s.target_account_id = :accountIdFilter)
          AND (:categoryIdFilter IS NULL OR s.suggested_category_id = :categoryIdFilter)
          AND (:startTimestamp IS NULL OR s.timestamp >= :startTimestamp)
          AND (:endTimestamp IS NULL OR s.timestamp <= :endTimestamp)
          AND (
            (:tabMode = 0 AND ((s.suggested_category_id IS NOT NULL AND s.suggested_category_id > 0) OR s.capitalize_asset_name IS NOT NULL))
            OR (:tabMode = 1 AND (s.suggested_category_id IS NULL OR s.suggested_category_id <= 0) AND s.capitalize_asset_name IS NULL)
            OR (:tabMode = 2)
          )
          AND (
            :filterMode = 0
            OR (:filterMode = 1 AND s.duplicate_status != 'NONE')
            OR (:filterMode = 2 AND s.credit_amount > 0.0)
            OR (:filterMode = 3 AND s.debit_amount > 0.0)
          )
          AND (
            :searchPattern = ''
            OR LOWER(s.description) LIKE :searchPattern
            OR LOWER(COALESCE(s.custom_title, '')) LIKE :searchPattern
            OR LOWER(s.suggested_category_name) LIKE :searchPattern
            OR LOWER(COALESCE(s.extracted_reference, '')) LIKE :searchPattern
            OR LOWER(COALESCE(s.raw_description, '')) LIKE :searchPattern
            OR CAST(s.debit_amount AS TEXT) LIKE :searchPattern
            OR CAST(s.credit_amount AS TEXT) LIKE :searchPattern
          )
        ORDER BY s.timestamp DESC, s.id ASC
        LIMIT :limit
        """
    )
    fun observePagedSandboxRows(
        batchId: Long?,
        accountIdFilter: Long?,
        categoryIdFilter: Long?,
        tabMode: Int,
        filterMode: Int,
        searchPattern: String,
        limit: Int,
        startTimestamp: Long? = null,
        endTimestamp: Long? = null
    ): Flow<List<StagedSandboxRowTuple>>

    @Query(
        """
        SELECT
            s.suggested_category_id AS categoryId,
            s.suggested_category_name AS categoryName,
            COUNT(*) AS rowCount,
            SUM(s.debit_amount) AS totalDebit,
            SUM(s.credit_amount) AS totalCredit
        FROM staged_transactions s
        WHERE s.status IN ('PENDING', 'UNCATEGORIZED')
          AND s.suggested_category_id IS NOT NULL AND s.suggested_category_id > 0
          AND (:batchId IS NULL OR s.batch_id = :batchId)
          AND (:accountIdFilter IS NULL OR s.target_account_id = :accountIdFilter)
          AND (:startTimestamp IS NULL OR s.timestamp >= :startTimestamp)
          AND (:endTimestamp IS NULL OR s.timestamp <= :endTimestamp)
        GROUP BY s.suggested_category_id, s.suggested_category_name
        ORDER BY rowCount DESC, s.suggested_category_name ASC
        """
    )
    fun observeReadyCategoryBreakdown(
        batchId: Long?,
        accountIdFilter: Long?,
        startTimestamp: Long? = null,
        endTimestamp: Long? = null
    ): Flow<List<SandboxCategoryBreakdownTuple>>

    @Query(
        """
        SELECT
            s.id AS id,
            s.batch_id AS batchId,
            s.target_account_id AS targetAccountId,
            COALESCE(a.name, 'Bank Account') AS accountName,
            COALESCE(a.sub_type, 'BANK') AS accountSubType,
            s.timestamp AS timestamp,
            s.description AS description,
            s.custom_title AS customTitle,
            s.debit_amount AS debitAmount,
            s.credit_amount AS creditAmount,
            s.fingerprint AS fingerprint,
            s.duplicate_status AS duplicateStatus,
            s.matched_description AS matchedDescription,
            s.suggested_category_id AS suggestedCategoryId,
            s.suggested_category_name AS suggestedCategoryName,
            s.linked_asset_id AS linkedAssetId,
            ast.asset_name AS linkedAssetName,
            s.capitalize_asset_name AS capitalizeAssetName,
            s.capitalize_asset_date AS capitalizeAssetDate,
            s.split_loan_principal AS splitLoanPrincipal,
            s.include_raw_in_notes AS includeRawInNotes,
            s.is_selected_for_move AS isSelectedForMove,
            s.triage_bucket AS triageBucket,
            s.extracted_reference AS extractedReference,
            s.extracted_merchant AS extractedMerchant,
            s.payment_rail AS paymentRail,
            s.match_source AS matchSource,
            s.narration_quality AS narrationQuality,
            s.raw_description AS rawDescription,
            s.matched_journal_id AS matchedJournalId
        FROM staged_transactions s
        LEFT JOIN accounts a ON s.target_account_id = a.id
        LEFT JOIN asset_holdings ast ON s.linked_asset_id = ast.id
        WHERE s.status IN ('PENDING', 'UNCATEGORIZED')
          AND (s.suggested_category_id IS NULL OR s.suggested_category_id <= 0)
          AND s.capitalize_asset_name IS NULL
          AND (:batchId IS NULL OR s.batch_id = :batchId)
          AND (:accountIdFilter IS NULL OR s.target_account_id = :accountIdFilter)
          AND (:startTimestamp IS NULL OR s.timestamp >= :startTimestamp)
          AND (:endTimestamp IS NULL OR s.timestamp <= :endTimestamp)
          AND (
            :filterMode = 0
            OR (:filterMode = 1 AND s.duplicate_status != 'NONE')
            OR (:filterMode = 2 AND s.credit_amount > 0.0)
            OR (:filterMode = 3 AND s.debit_amount > 0.0)
          )
          AND (
            :searchPattern = ''
            OR LOWER(s.description) LIKE :searchPattern
            OR LOWER(COALESCE(s.custom_title, '')) LIKE :searchPattern
            OR LOWER(COALESCE(s.extracted_reference, '')) LIKE :searchPattern
            OR LOWER(COALESCE(s.raw_description, '')) LIKE :searchPattern
            OR CAST(s.debit_amount AS TEXT) LIKE :searchPattern
            OR CAST(s.credit_amount AS TEXT) LIKE :searchPattern
          )
        ORDER BY s.timestamp DESC, s.id ASC
        """
    )
    fun observeUncategorizedForGrouping(
        batchId: Long?,
        accountIdFilter: Long?,
        filterMode: Int,
        searchPattern: String,
        startTimestamp: Long? = null,
        endTimestamp: Long? = null
    ): Flow<List<StagedSandboxRowTuple>>

    @Query(
        """
        UPDATE staged_transactions
        SET suggested_category_id = NULL,
            suggested_category_name = 'Uncategorized',
            linked_asset_id = NULL,
            capitalize_asset_name = NULL,
            capitalize_asset_date = NULL,
            split_loan_principal = 0,
            match_source = 'NONE',
            status = 'UNCATEGORIZED',
            updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun unclassifyStagedRows(
        ids: List<Long>,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE staged_transactions
        SET suggested_category_id = NULL,
            suggested_category_name = :categoryName,
            linked_asset_id = NULL,
            capitalize_asset_name = :assetName,
            capitalize_asset_date = :purchaseDate,
            split_loan_principal = 0,
            status = 'PENDING',
            updated_at = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateRowCapitalizeAsset(
        id: Long,
        assetName: String,
        purchaseDate: Long,
        categoryName: String = "Capitalize Asset: $assetName",
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE staged_transactions
        SET suggested_category_id = :categoryId,
            suggested_category_name = :categoryName,
            custom_title = CASE WHEN :updateCustomTitle = 1 THEN :customTitle ELSE custom_title END,
            include_raw_in_notes = CASE WHEN :updateIncludeRaw = 1 THEN :includeRawInNotes ELSE include_raw_in_notes END,
            linked_asset_id = :linkedAssetId,
            capitalize_asset_name = NULL,
            capitalize_asset_date = NULL,
            triage_bucket = COALESCE(:triageBucket, triage_bucket),
            split_loan_principal = :splitLoanPrincipal,
            match_source = CASE WHEN :updateMatchSource = 1 THEN COALESCE(:matchSource, 'NONE') ELSE match_source END,
            status = :status,
            updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun updateBatchClassificationFull(
        ids: List<Long>,
        categoryId: Long?,
        categoryName: String,
        updateCustomTitle: Boolean,
        customTitle: String?,
        updateIncludeRaw: Boolean,
        includeRawInNotes: Boolean,
        linkedAssetId: Long?,
        triageBucket: StagedTriageBucket?,
        splitLoanPrincipal: Boolean,
        status: StagedRowStatus,
        matchSource: StatementMatchSource? = null,
        updateMatchSource: Boolean = false,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE staged_transactions
        SET include_raw_in_notes = :includeRawInNotes,
            updated_at = :updatedAt
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
          AND (:batchId IS NULL OR batch_id = :batchId)
          AND (:accountIdFilter IS NULL OR target_account_id = :accountIdFilter)
          AND (
            (:readyOnly = 1 AND ((suggested_category_id IS NOT NULL AND suggested_category_id > 0) OR capitalize_asset_name IS NOT NULL))
            OR (:readyOnly = 0 AND (suggested_category_id IS NULL OR suggested_category_id <= 0) AND capitalize_asset_name IS NULL)
          )
        """
    )
    suspend fun updateBulkIncludeRawInNotes(
        batchId: Long?,
        accountIdFilter: Long?,
        readyOnly: Boolean,
        includeRawInNotes: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        SELECT COUNT(*) FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
        """
    )
    suspend fun getPendingCount(): Int

    @Query(
        """
        SELECT id, description, custom_title AS customTitle FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
          AND (:batchId IS NULL OR batch_id = :batchId)
          AND (:accountIdFilter IS NULL OR target_account_id = :accountIdFilter)
          AND ((:isDebit = 1 AND (debit_amount > 0.0 OR credit_amount = 0.0))
               OR (:isDebit = 0 AND credit_amount > 0.0 AND debit_amount <= 0.0))
        """
    )
    suspend fun getPendingKeywordCandidates(
        batchId: Long?,
        accountIdFilter: Long?,
        isDebit: Boolean
    ): List<PendingKeywordCandidateTuple>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMerchantRule(rule: MerchantRuleEntity)
}

data class PendingKeywordCandidateTuple(
    val id: Long,
    val description: String,
    val customTitle: String?
)
