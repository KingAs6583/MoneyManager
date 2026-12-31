package com.fidluc.moneymanager.core.data.portability

import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.core.utils.AppLogger
import java.io.File
import java.io.FileInputStream

/**
 * SQLite header and integrity verification utilities for candidate database backups.
 */
internal object BackupSqliteValidator {

    private const val TAG = "BackupSqliteValidator"
    const val CURRENT_SCHEMA_IDENTITY_HASH = "2a095c9fdff2486a81b4e370ab15d90f"
    private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    /**
     * Required Room tables and their expected columns from [MoneyManagerDatabase] (schema v1).
     * Ensures candidate backups cannot replace the live database unless the full Room schema is present.
     */
    private val REQUIRED_TABLE_COLUMNS: Map<String, Set<String>> = mapOf(
        "accounts" to setOf(
            "id",
            "parent_id",
            "default_envelope_id",
            "default_asset_id",
            "name",
            "type",
            "sub_type",
            "currency",
            "is_active",
            "notes",
            "credit_limit",
            "billing_cycle_day",
            "payment_due_day",
            "include_in_net_worth",
            "display_percentage",
            "created_at",
            "updated_at"
        ),
        "journal_entries" to setOf(
            "id", "timestamp", "description", "reference_no", "source_type",
            "payment_rail", "bank_narration", "is_voided",
            "reversal_of_id", "import_batch_id", "linked_asset_id", "linked_parent_journal_id",
            "tax_amount", "frictional_cost", "split_gross_tax_amount",
            "split_gross_friction_amount", "created_at", "updated_at"
        ),
        "ledger_entries" to setOf(
            "id", "journal_id", "account_id", "envelope_id", "amount", "entry_type",
            "currency", "exchange_rate", "posting_tag", "notes"
        ),
        "envelopes" to setOf(
            "id", "name", "color_hex", "icon_name", "target_monthly_budget", "cap_amount",
            "floor_amount", "linked_account_id", "target_date",
            "rollover_mode", "envelope_type", "is_protected", "order_index", "is_archived",
            "created_at", "updated_at"
        ),
        "envelope_rules" to setOf(
            "id", "income_category_id", "envelope_id", "rule_type", "allocation_value",
            "priority", "spillover_envelope_id", "is_active", "updated_at"
        ),
        "envelope_transactions" to setOf(
            "id", "envelope_id", "journal_entry_id", "amount", "transfer_to_envelope_id",
            "source_rule_id", "timestamp", "notes", "movement_source"
        ),
        "asset_holdings" to setOf(
            "id", "account_id", "asset_name", "category", "purchase_date", "purchase_cost",
            "frictional_cost", "salvage_value", "useful_life_months", "depreciation_method",
            "quantity", "unit", "unit_price", "current_market_rate", "purity", "status",
            "reserve_envelope_id", "expected_return_rate", "opportunity_cost_rate",
            "include_in_net_worth", "notes", "updated_at"
        ),
        "depreciation_schedules" to setOf(
            "id", "asset_id", "period_index", "period_timestamp", "depreciation_amount",
            "accumulated_depreciation", "book_value", "is_executed", "executed_journal_id"
        ),
        "investment_positions" to setOf(
            "id",
            "account_id",
            "symbol",
            "name",
            "asset_type",
            "intent_tag",
            "quantity",
            "average_buy_price",
            "current_price",
            "unrealized_pnl",
            "currency",
            "updated_at",
            "sinking_fund_asset_id",
            "interest_rate",
            "maturity_date",
            "start_date",
            "compounding_frequency",
            "is_cumulative",
            "face_value",
            "payout_bank_account_id",
            "notes"
        ),
        "corporate_actions" to setOf(
            "id", "position_id", "action_type", "timestamp", "ratio_numerator",
            "ratio_denominator", "cash_amount", "quantity_delta", "journal_id", "notes"
        ),
        "debt_loans" to setOf(
            "id", "account_id", "asset_id", "counterparty_name", "debt_type", "principal_amount",
            "interest_rate", "interest_type", "tenure_months", "payment_due_day", "start_date",
            "due_date", "emi_amount", "status", "notes", "updated_at"
        ),
        "import_batches" to setOf(
            "id",
            "file_name",
            "source_name",
            "imported_at",
            "row_count",
            "status",
            "raw_config_json"
        ),
        "transactions_fts" to setOf(
            "description", "reference_no", "notes"
        ),
        "recurring_transactions" to setOf(
            "id", "title", "amount", "from_account_id", "to_account_id", "envelope_id",
            "debt_loan_id",
            "frequency", "interval", "next_due_date", "last_executed_date", "auto_post",
            "is_reminder_enabled", "reminder_days_before", "is_active", "notes",
            "created_at", "updated_at"
        ),
        "transaction_bookmarks" to setOf(
            "id", "title", "amount", "transaction_type", "from_account_id", "to_account_id",
            "envelope_id", "debt_loan_id", "has_tax", "tax_rate", "tax_mode", "tax_account_id",
            "inherit_tax_from_profile", "notes", "order_index", "created_at", "updated_at"
        ),
        "account_fiscal_snapshots" to setOf(
            "id", "account_id", "fiscal_year", "fy_start_timestamp", "fy_end_timestamp",
            "opening_balance", "total_debit", "total_credit", "closing_balance",
            "is_closed", "is_pruned", "last_recalculated_at"
        ),
        "investment_trades" to setOf(
            "id", "account_id", "symbol", "company_name", "asset_type", "intent_tag",
            "trade_type", "trade_timestamp", "exit_timestamp", "quantity", "entry_price",
            "exit_price", "brokerage_fee", "stt", "stamp_duty", "exchange_turnover_fee",
            "gst", "dp_charges", "total_charges", "gross_pnl", "net_pnl", "trade_status",
            "journal_id", "sinking_fund_asset_id", "notes"
        ),
        "tax_templates" to setOf(
            "id", "display_name", "country_code", "currency_code", "is_custom", "is_default",
            "fiscal_year_start_month", "standard_deduction", "income_tax_brackets_json",
            "zero_tax_rebate_limit", "cess_or_surtax_pct", "equity_holding_period_days",
            "other_asset_holding_period_days", "stcg_rate", "ltcg_rate", "ltcg_annual_exemption",
            "advance_tax_threshold", "advance_tax_schedule_json", "default_indirect_tax_rate",
            "default_indirect_tax_mode", "indirect_tax_name", "default_withholding_rate",
            "withholding_tax_name", "rebate_mode", "max_rebate_amount",
            "allow_itemized_deductions", "allow_stcl_against_ltcg", "other_ltcg_rate",
            "apply_cess_to_capital_gains", "created_at", "updated_at"
        ),
        "staged_transactions" to setOf(
            "id", "batch_id", "target_account_id", "timestamp", "description",
            "raw_description", "extracted_reference", "extracted_merchant",
            "payment_rail", "match_source", "narration_quality", "debit_amount",
            "credit_amount", "balance", "fingerprint", "duplicate_status", "matched_journal_id",
            "matched_description", "suggested_category_id", "suggested_category_name",
            "linked_asset_id", "capitalize_asset_name", "capitalize_asset_date", "triage_bucket",
            "split_loan_principal", "custom_title", "include_raw_in_notes",
            "is_selected_for_move", "status", "created_at", "updated_at"
        ),
        "merchant_rules" to setOf(
            "id", "normalized_pattern", "category_id", "is_expense", "hit_count", "updated_at"
        ),
        "export_metadata" to setOf(
            "id", "device_id", "export_version", "exported_at", "app_version_code"
        )
    )

    fun isSQLiteHeaderValid(file: File): Boolean {
        return !(!file.exists() || file.length() < 100) && try {
            FileInputStream(file).use { stream ->
                val header = ByteArray(16)
                if (stream.read(header) != 16) return false
                header.contentEquals(SQLITE_HEADER)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun readRoomIdentityHash(db: SQLiteDatabase): String? {
        val hasMasterTable = db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='room_master_table';",
            null
        ).use { it.moveToFirst() }
        if (!hasMasterTable) return null
        return db.rawQuery(
            "SELECT identity_hash FROM room_master_table WHERE id = 42 LIMIT 1;",
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)
                ?.takeIf { it.isNotBlank() } else null
        }
    }

    fun readRoomIdentityHash(file: File): String? {
        return try {
            SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { db ->
                readRoomIdentityHash(db)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun ensureLegacyV1Columns(
        file: File,
        targetIdentityHash: String? = CURRENT_SCHEMA_IDENTITY_HASH,
        referenceDb: SupportSQLiteDatabase? = null
    ) {
        val resolvedHash = targetIdentityHash?.takeIf { it.isNotBlank() }
        try {
            val db = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )
            db.use { sqlite ->
                val envCols = readTableColumns(sqlite, "envelope_transactions")
                val snapCols = readTableColumns(sqlite, "account_fiscal_snapshots")
                val missingMovementSource = "movement_source" !in envCols
                val missingIsPruned = "is_pruned" !in snapCols
                if (missingMovementSource || missingIsPruned) {
                    val allowedMissing = buildMap<String, Set<String>> {
                        if (missingMovementSource) put(
                            "envelope_transactions",
                            setOf("movement_source")
                        )
                        if (missingIsPruned) put("account_fiscal_snapshots", setOf("is_pruned"))
                    }
                    if (referenceDb != null) {
                        val (preOk, preReason) = verifySchemaParityAgainstReference(
                            candidateDb = sqlite,
                            referenceDb = referenceDb,
                            allowLegacyMissingColumns = allowedMissing
                        )
                        if (!preOk) {
                            throw IllegalStateException(
                                "Candidate schema does not match expected Room schema: $preReason"
                            )
                        }
                    }
                    sqlite.beginTransaction()
                    try {
                        if (missingMovementSource) {
                            sqlite.execSQL(
                                "ALTER TABLE `envelope_transactions` ADD COLUMN `movement_source` TEXT NOT NULL DEFAULT 'SYSTEM'"
                            )
                            // Set-based classification in SQL (zero Kotlin row loops / heap allocations)
                            sqlite.execSQL(
                                "UPDATE envelope_transactions SET movement_source = 'BACKFILL' " +
                                        "WHERE COALESCE(notes, '') LIKE 'Backfill credit%' " +
                                        "OR COALESCE(notes, '') LIKE 'Backfill debit%'"
                            )
                            sqlite.execSQL(
                                "UPDATE envelope_transactions SET movement_source = 'TRANSFER' " +
                                        "WHERE movement_source != 'BACKFILL' AND transfer_to_envelope_id IS NOT NULL"
                            )
                            sqlite.execSQL(
                                "UPDATE envelope_transactions SET movement_source = 'INCOME_RULE' " +
                                        "WHERE movement_source != 'BACKFILL' AND source_rule_id IS NOT NULL " +
                                        "AND transfer_to_envelope_id IS NULL"
                            )
                            sqlite.execSQL(
                                "UPDATE envelope_transactions SET movement_source = 'INCOME_RULE' " +
                                        "WHERE movement_source != 'BACKFILL' AND journal_entry_id IS NOT NULL " +
                                        "AND transfer_to_envelope_id IS NULL AND source_rule_id IS NULL AND amount > 0"
                            )
                            sqlite.execSQL(
                                "UPDATE envelope_transactions SET movement_source = 'EXPENSE_LINK' " +
                                        "WHERE movement_source != 'BACKFILL' AND journal_entry_id IS NOT NULL " +
                                        "AND transfer_to_envelope_id IS NULL AND source_rule_id IS NULL AND amount <= 0"
                            )
                            sqlite.execSQL(
                                "UPDATE envelope_transactions SET movement_source = 'MANUAL' " +
                                        "WHERE movement_source != 'BACKFILL' AND journal_entry_id IS NULL " +
                                        "AND transfer_to_envelope_id IS NULL AND source_rule_id IS NULL " +
                                        "AND COALESCE(notes, '') NOT LIKE 'Auto-released on archive%' " +
                                        "AND COALESCE(notes, '') NOT LIKE 'Auto-offset deficit on archive%' " +
                                        "AND COALESCE(notes, '') NOT LIKE 'Backfill%' " +
                                        "AND COALESCE(notes, '') NOT LIKE 'Depreciation%' " +
                                        "AND COALESCE(notes, '') NOT LIKE 'Sinking%' " +
                                        "AND COALESCE(notes, '') NOT LIKE 'System%'"
                            )
                        }
                        if (missingIsPruned) {
                            sqlite.execSQL(
                                "ALTER TABLE `account_fiscal_snapshots` ADD COLUMN `is_pruned` INTEGER NOT NULL DEFAULT 0"
                            )
                            // Conservatively mark legacy closed snapshots as pruned so restored backups
                            // cannot be pruned a second time.
                            sqlite.execSQL(
                                "UPDATE `account_fiscal_snapshots` SET `is_pruned` = 1 WHERE `is_closed` = 1"
                            )
                        }
                        if (referenceDb != null) {
                            val (postOk, postReason) = verifySchemaParityAgainstReference(
                                candidateDb = sqlite,
                                referenceDb = referenceDb,
                                allowLegacyMissingColumns = emptyMap()
                            )
                            if (!postOk) {
                                throw IllegalStateException(
                                    "Upgraded candidate schema does not match expected Room schema: $postReason"
                                )
                            }
                        }
                        if (resolvedHash != null) {
                            sqlite.execSQL(
                                "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)"
                            )
                            sqlite.execSQL(
                                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)",
                                arrayOf(resolvedHash)
                            )
                        }
                        sqlite.setTransactionSuccessful()
                    } finally {
                        sqlite.endTransaction()
                    }
                    if (resolvedHash != null) {
                        val updatedHash = readRoomIdentityHash(sqlite)
                        if (updatedHash != resolvedHash) {
                            throw IllegalStateException(
                                "Room identity hash mismatch after legacy upgrade ($updatedHash != $resolvedHash)"
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to upgrade legacy v1 columns: ${e.message}")
            throw IllegalStateException(
                "Failed to upgrade legacy v1 schema columns: ${e.message}",
                e
            )
        }
    }

    private data class ColumnSpec(
        val name: String,
        val type: String,
        val notNull: Int,
        val pk: Int
    )

    private fun readColumnSpecs(
        db: android.database.Cursor?,
        skipColumns: Set<String> = emptySet()
    ): List<ColumnSpec> {
        if (db == null) return emptyList()
        val result = mutableListOf<ColumnSpec>()
        db.use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            val typeIdx = cursor.getColumnIndex("type")
            val notNullIdx = cursor.getColumnIndex("notnull")
            val pkIdx = cursor.getColumnIndex("pk")
            if (nameIdx < 0) return emptyList()
            while (cursor.moveToNext()) {
                val colName = cursor.getString(nameIdx)?.lowercase() ?: continue
                if (colName in skipColumns) continue
                val colType = cursor.getString(typeIdx)?.trim()?.uppercase().orEmpty()
                val notNull = if (notNullIdx >= 0) cursor.getInt(notNullIdx) else 0
                val pk = if (pkIdx >= 0) cursor.getInt(pkIdx) else 0
                result.add(ColumnSpec(colName, colType, notNull, pk))
            }
        }
        return result
    }

    private fun readForeignKeySpecs(cursor: android.database.Cursor?): Set<String> {
        if (cursor == null) return emptySet()
        val result = mutableSetOf<String>()
        cursor.use { c ->
            val tableIdx = c.getColumnIndex("table")
            val fromIdx = c.getColumnIndex("from")
            val toIdx = c.getColumnIndex("to")
            val onUpdateIdx = c.getColumnIndex("on_update")
            val onDeleteIdx = c.getColumnIndex("on_delete")
            while (c.moveToNext()) {
                val table = c.getString(tableIdx)?.lowercase().orEmpty()
                val from = c.getString(fromIdx)?.lowercase().orEmpty()
                val to = c.getString(toIdx)?.lowercase().orEmpty()
                val onUpdate = c.getString(onUpdateIdx)?.uppercase().orEmpty()
                val onDelete = c.getString(onDeleteIdx)?.uppercase().orEmpty()
                result.add("$table:$from->$to|$onUpdate|$onDelete")
            }
        }
        return result
    }

    private fun readIndexSpecs(
        tableName: String,
        listCursor: android.database.Cursor?,
        infoProvider: (String) -> android.database.Cursor
    ): Set<String> {
        if (listCursor == null) return emptySet()
        val indexes = mutableListOf<Pair<String, Int>>()
        listCursor.use { c ->
            val nameIdx = c.getColumnIndex("name")
            val uniqueIdx = c.getColumnIndex("unique")
            val originIdx = c.getColumnIndex("origin")
            while (c.moveToNext()) {
                val origin = if (originIdx >= 0) c.getString(originIdx) else "c"
                if (origin != "c") continue
                val name = c.getString(nameIdx)?.lowercase() ?: continue
                val unique = if (uniqueIdx >= 0) c.getInt(uniqueIdx) else 0
                indexes.add(name to unique)
            }
        }
        val result = mutableSetOf<String>()
        for ((idxName, unique) in indexes) {
            val cols = mutableListOf<String>()
            infoProvider(idxName).use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    cols.add(c.getString(nameIdx)?.lowercase().orEmpty())
                }
            }
            result.add("$tableName:$idxName:u$unique(${cols.joinToString(",")})")
        }
        return result
    }

    private fun verifySchemaParityAgainstReference(
        candidateDb: SQLiteDatabase,
        referenceDb: SupportSQLiteDatabase,
        allowLegacyMissingColumns: Map<String, Set<String>>
    ): Pair<Boolean, String> {
        for (tableName in REQUIRED_TABLE_COLUMNS.keys) {
            val skipCols = allowLegacyMissingColumns[tableName].orEmpty()

            val candidateCols = readColumnSpecs(
                candidateDb.rawQuery("PRAGMA table_info(\"$tableName\");", null),
                skipColumns = skipCols
            )
            val referenceCols = readColumnSpecs(
                referenceDb.query("PRAGMA table_info(\"$tableName\");"),
                skipColumns = skipCols
            )
            if (candidateCols.toSet() != referenceCols.toSet()) {
                return Pair(false, "Column definition mismatch in table '$tableName'")
            }

            val candidateFks = readForeignKeySpecs(
                candidateDb.rawQuery("PRAGMA foreign_key_list(\"$tableName\");", null)
            )
            val referenceFks = readForeignKeySpecs(
                referenceDb.query("PRAGMA foreign_key_list(\"$tableName\");")
            )
            if (candidateFks != referenceFks) {
                return Pair(false, "Foreign key mismatch in table '$tableName'")
            }

            if (tableName != "transactions_fts") {
                val candidateIndexes = readIndexSpecs(
                    tableName = tableName,
                    listCursor = candidateDb.rawQuery("PRAGMA index_list(\"$tableName\");", null),
                    infoProvider = { idx ->
                        candidateDb.rawQuery(
                            "PRAGMA index_info(\"$idx\");",
                            null
                        )
                    }
                )
                val referenceIndexes = readIndexSpecs(
                    tableName = tableName,
                    listCursor = referenceDb.query("PRAGMA index_list(\"$tableName\");"),
                    infoProvider = { idx -> referenceDb.query("PRAGMA index_info(\"$idx\");") }
                )
                if (candidateIndexes != referenceIndexes) {
                    return Pair(false, "Index mismatch in table '$tableName'")
                }
            }
        }
        return Pair(true, "OK")
    }

    fun verifyDatabaseIntegrity(
        file: File,
        requireExportMetadata: Boolean = true,
        allowLegacyMissingPostingTag: Boolean = false,
        allowLegacyMissingMovementSource: Boolean = allowLegacyMissingPostingTag,
        allowLegacyMissingIsPruned: Boolean = false
    ): Pair<Boolean, String> {
        return try {
            // Must use OPEN_READWRITE so SQLite can initialize companion -shm/-wal in cacheDir for WAL-mode files
            val testDb = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )
            testDb.use { db ->
                val cursor = db.rawQuery("PRAGMA quick_check;", null)
                val checkResult = cursor.use {
                    if (it.moveToFirst()) it.getString(0) else "error"
                }
                if (!checkResult.trim().equals("ok", ignoreCase = true)) {
                    AppLogger.w(TAG, "PRAGMA quick_check failed: $checkResult")
                    return Pair(false, "SQLite quick_check failed: $checkResult")
                }

                val tableCursor = db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table';",
                    null
                )
                val tableNames = mutableSetOf<String>()
                tableCursor.use {
                    while (it.moveToNext()) {
                        tableNames.add(it.getString(0).lowercase())
                    }
                }
                AppLogger.d(TAG, "Candidate database contains tables: $tableNames")

                val baseSchema = if (requireExportMetadata) {
                    REQUIRED_TABLE_COLUMNS
                } else {
                    REQUIRED_TABLE_COLUMNS - "export_metadata"
                }
                val allowedLegacyColumns = buildMap<String, Set<String>> {
                    if (allowLegacyMissingPostingTag) put("ledger_entries", setOf("posting_tag"))
                    if (allowLegacyMissingMovementSource) {
                        put("envelope_transactions", setOf("movement_source"))
                    }
                    if (allowLegacyMissingIsPruned) {
                        put("account_fiscal_snapshots", setOf("is_pruned"))
                    }
                }
                val requiredSchema =
                    if (allowedLegacyColumns.isNotEmpty()) {
                        baseSchema.mapValues { (table, cols) ->
                            val skipped = allowedLegacyColumns[table]
                            if (skipped != null) cols - skipped else cols
                        }
                    } else {
                        baseSchema
                    }

                val missingTables =
                    requiredSchema.keys.filterNot { tableNames.contains(it) }
                if (missingTables.isNotEmpty()) {
                    AppLogger.w(
                        TAG,
                        "Candidate missing required tables: $missingTables. Found: $tableNames"
                    )
                    return Pair(
                        false,
                        "Missing required Room tables: ${missingTables.joinToString(", ")}"
                    )
                }

                for ((tableName, requiredColumns) in requiredSchema) {
                    val actualColumns = readTableColumns(db, tableName)
                    val missingColumns = requiredColumns - actualColumns
                    if (missingColumns.isNotEmpty()) {
                        AppLogger.w(
                            TAG,
                            "Candidate table '$tableName' missing required columns: $missingColumns"
                        )
                        return Pair(
                            false,
                            "Table '$tableName' is missing required columns: ${
                                missingColumns.joinToString(
                                    ", "
                                )
                            }"
                        )
                    }
                }
                Pair(true, "OK")
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Candidate database verification failed", e)
            Pair(false, e.localizedMessage ?: "Failed to open SQLite database")
        } finally {
            val wal = File("${file.absolutePath}-wal")
            val shm = File("${file.absolutePath}-shm")
            if (wal.exists()) BackupCryptoHelper.secureWipeAndDelete(wal)
            if (shm.exists()) BackupCryptoHelper.secureWipeAndDelete(shm)
        }
    }

    private fun readTableColumns(db: SQLiteDatabase, tableName: String): Set<String> {
        val columns = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info(\"$tableName\");", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            if (nameIdx < 0) return emptySet()
            while (cursor.moveToNext()) {
                val colName = cursor.getString(nameIdx)
                if (!colName.isNullOrBlank()) {
                    columns.add(colName.lowercase())
                }
            }
        }
        return columns
    }

    fun walFileDelete(file: File) {
        try {
            file.delete()
        } catch (_: Exception) {
        }
    }

    /**
     * Checks if the candidate SQLite database carries an internal FY audit archive marker.
     * Returns the fiscal year label (e.g. "2025-2026") if marked as FISCAL_YEAR_AUDIT, or null otherwise.
     */
    fun checkIsFiscalYearArchive(file: File): String? {
        return try {
            val db = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            db.use { sqlite ->
                val hasMeta = sqlite.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name='archive_metadata';",
                    null
                ).use { it.moveToFirst() }
                if (!hasMeta) return null
                sqlite.rawQuery(
                    "SELECT archive_type, fiscal_year FROM archive_metadata LIMIT 1;",
                    null
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val type = cursor.getString(0)
                        val fy = cursor.getString(1)
                        if (type == "FISCAL_YEAR_AUDIT") fy else null
                    } else {
                        null
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
