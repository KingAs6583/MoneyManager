package com.fidluc.moneymanager.data.database.migration

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.core.utils.AppLogger
import java.util.Locale

/**
 * Idempotent, zero-loss migration that preserves legacy unlinked `financial_goals` rows
 * as `SAVINGS_GOAL` envelopes (with target cap and saved progress) now that the unified
 * Envelopes tab replaces standalone Goal creation controls.
 */
internal object GoalToEnvelopeMigration {

    private const val TAG = "GoalToEnvelopeMigration"

    private data class UnlinkedGoalRow(
        val id: Long,
        val name: String,
        val targetAmount: Double,
        val savedAmount: Double,
        val colorHex: String,
        val iconName: String,
        val isCompleted: Int,
        val createdAt: Long
    )

    fun migrateUnlinkedGoalsIfNeeded(db: SupportSQLiteDatabase) {
        if (db.isReadOnly) return

        val unlinkedGoals = ArrayList<UnlinkedGoalRow>()
        try {
            db.query(
                """
                SELECT id, name, target_amount, saved_amount, color_hex, icon_name, is_completed, created_at
                FROM financial_goals
                WHERE envelope_id IS NULL
                  AND (target_amount > 0.0 OR saved_amount > 0.0)
                ORDER BY id ASC
                """.trimIndent()
            ).use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow("id")
                val nameIdx = cursor.getColumnIndexOrThrow("name")
                val targetIdx = cursor.getColumnIndexOrThrow("target_amount")
                val savedIdx = cursor.getColumnIndexOrThrow("saved_amount")
                val colorIdx = cursor.getColumnIndexOrThrow("color_hex")
                val iconIdx = cursor.getColumnIndexOrThrow("icon_name")
                val completedIdx = cursor.getColumnIndexOrThrow("is_completed")
                val createdIdx = cursor.getColumnIndexOrThrow("created_at")

                while (cursor.moveToNext()) {
                    unlinkedGoals.add(
                        UnlinkedGoalRow(
                            id = cursor.getLong(idIdx),
                            name = cursor.getString(nameIdx).orEmpty(),
                            targetAmount = cursor.getDouble(targetIdx),
                            savedAmount = cursor.getDouble(savedIdx),
                            colorHex = cursor.getString(colorIdx).orEmpty().ifBlank { "#10B981" },
                            iconName = cursor.getString(iconIdx).orEmpty().ifBlank { "flag" },
                            isCompleted = cursor.getInt(completedIdx),
                            createdAt = cursor.getLong(createdIdx)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "Skipping goal migration check: ${e.message}")
            return
        }

        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            // Backfill linked goal targets onto envelopes that have no cap set yet,
            // without duplicating saved_amount into already-funded envelopes.
            db.execSQL(
                """
                UPDATE envelopes
                SET cap_amount = (
                    SELECT MAX(g.target_amount)
                    FROM financial_goals g
                    WHERE g.envelope_id = envelopes.id
                      AND g.target_amount > 0.0
                ),
                updated_at = ?
                WHERE cap_amount <= 0.0
                  AND EXISTS (
                      SELECT 1
                      FROM financial_goals g
                      WHERE g.envelope_id = envelopes.id
                        AND g.target_amount > 0.0
                  )
                """.trimIndent(),
                arrayOf<Any>(now)
            )

            if (unlinkedGoals.isNotEmpty()) {
                val usedNames = HashSet<String>()
                var nextOrderIndex = 0
                db.query("SELECT name, order_index FROM envelopes").use { cursor ->
                    val nameIdx = cursor.getColumnIndexOrThrow("name")
                    val orderIdx = cursor.getColumnIndexOrThrow("order_index")
                    while (cursor.moveToNext()) {
                        usedNames.add(
                            cursor.getString(nameIdx).orEmpty().trim().lowercase(Locale.ROOT)
                        )
                        val order = cursor.getInt(orderIdx)
                        if (order >= nextOrderIndex) nextOrderIndex = order + 1
                    }
                }

                for (goal in unlinkedGoals) {
                    val baseName = goal.name.trim().ifBlank { "Goal ${goal.id}" }
                    var candidate = baseName
                    var suffix = 2
                    while (usedNames.contains(candidate.lowercase(Locale.ROOT))) {
                        candidate =
                            if (suffix == 2) "$baseName (Goal)" else "$baseName (Goal $suffix)"
                        suffix++
                    }
                    usedNames.add(candidate.lowercase(Locale.ROOT))

                    val envValues = ContentValues().apply {
                        put("name", candidate)
                        put("color_hex", goal.colorHex)
                        put("icon_name", goal.iconName)
                        put("target_monthly_budget", 0.0)
                        put("cap_amount", goal.targetAmount.coerceAtLeast(0.0))
                        put("rollover_mode", "ACCUMULATE")
                        put("envelope_type", "SAVINGS_GOAL")
                        put("is_protected", 0)
                        put("order_index", nextOrderIndex++)
                        put("is_archived", goal.isCompleted)
                        put("created_at", if (goal.createdAt > 0L) goal.createdAt else now)
                        put("updated_at", now)
                    }
                    val newEnvelopeId =
                        db.insert("envelopes", SQLiteDatabase.CONFLICT_ABORT, envValues)
                    if (newEnvelopeId > 0L) {
                        if (goal.savedAmount > 0.0) {
                            val txValues = ContentValues().apply {
                                put("envelope_id", newEnvelopeId)
                                putNull("journal_entry_id")
                                put("amount", goal.savedAmount)
                                putNull("transfer_to_envelope_id")
                                put("timestamp", if (goal.createdAt > 0L) goal.createdAt else now)
                                put("notes", "Migrated from goal: $baseName")
                            }
                            db.insert(
                                "envelope_transactions",
                                SQLiteDatabase.CONFLICT_ABORT,
                                txValues
                            )
                        }
                        val goalUpdate = ContentValues().apply {
                            put("envelope_id", newEnvelopeId)
                            put("updated_at", now)
                        }
                        db.update(
                            "financial_goals",
                            SQLiteDatabase.CONFLICT_ABORT,
                            goalUpdate,
                            "id = ?",
                            arrayOf(goal.id)
                        )
                    }
                }
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            AppLogger.w(TAG, "Goal-to-envelope migration rolled back: ${e.message}")
        } finally {
            db.endTransaction()
        }
    }
}
