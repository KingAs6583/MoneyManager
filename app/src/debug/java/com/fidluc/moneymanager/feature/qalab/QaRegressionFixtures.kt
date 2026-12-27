package com.fidluc.moneymanager.feature.qalab

import androidx.compose.runtime.Immutable
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class RegressionFixtureSummary(
    val seededItems: Int = 0,
    val message: String = ""
)

/**
 * Seeds clearly tagged ("QA-REG:") edge-case fixtures matching PR #12 & Round 3 fixes,
 * with exact-match cleanup that never touches real user rows.
 */
internal object QaRegressionFixtures {

    const val PREFIX = "QA-REG:"
    const val REF_PREFIX = "QA-REG-"
    private const val SYMBOL_TAG = "QAREG"

    private fun ensureAccount(
        db: SupportSQLiteDatabase,
        name: String,
        type: String,
        subType: String,
        creditLimit: Double = 0.0,
        now: Long
    ): Long {
        db.query(
            "SELECT id FROM accounts WHERE type = ? AND name = ?",
            arrayOf(type, name)
        ).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        db.compileStatement(
            "INSERT INTO accounts (name, type, sub_type, currency, is_active, notes, credit_limit, billing_cycle_day, payment_due_day, include_in_net_worth, display_percentage, created_at, updated_at) VALUES (?, ?, ?, 'INR', 1, 'QA-REG: regression fixture', ?, 15, 5, 1, 100.0, ?, ?)"
        ).use { stmt ->
            stmt.bindString(1, name)
            stmt.bindString(2, type)
            stmt.bindString(3, subType)
            stmt.bindDouble(4, creditLimit)
            stmt.bindLong(5, now)
            stmt.bindLong(6, now)
            return stmt.executeInsert()
        }
    }

    private fun ensureEnvelope(
        db: SupportSQLiteDatabase,
        name: String,
        now: Long
    ): Long {
        db.query("SELECT id FROM envelopes WHERE name = ?", arrayOf(name)).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        db.compileStatement(
            "INSERT INTO envelopes (name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) VALUES (?, '#0EA5E9', 'Shield', 10000.0, 0.0, 'ACCUMULATE', 'SPENDING', 0, 999, 0, ?, ?)"
        ).use { stmt ->
            stmt.bindString(1, name)
            stmt.bindLong(2, now)
            stmt.bindLong(3, now)
            return stmt.executeInsert()
        }
    }

    private fun insertBalancedJournal(
        db: SupportSQLiteDatabase,
        timestamp: Long,
        description: String,
        refNo: String,
        debitAccountId: Long,
        creditAccountId: Long,
        amount: Double,
        debitTag: String = "",
        creditTag: String = ""
    ): Long {
        db.query("SELECT id FROM journal_entries WHERE reference_no = ?", arrayOf(refNo)).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        val jId = db.compileStatement(
            "INSERT INTO journal_entries (timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (?, ?, ?, 'MANUAL', 0, ?, ?)"
        ).use { stmt ->
            stmt.bindLong(1, timestamp)
            stmt.bindString(2, description)
            stmt.bindString(3, refNo)
            stmt.bindLong(4, timestamp)
            stmt.bindLong(5, timestamp)
            stmt.executeInsert()
        }
        db.compileStatement(
            "INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount, posting_tag, notes) VALUES (?, ?, 'DEBIT', ?, ?, 'QA-REG: fixture')"
        ).use { stmt ->
            stmt.bindLong(1, jId)
            stmt.bindLong(2, debitAccountId)
            stmt.bindDouble(3, amount)
            stmt.bindString(4, debitTag)
            stmt.executeInsert()
        }
        db.compileStatement(
            "INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount, posting_tag, notes) VALUES (?, ?, 'CREDIT', ?, ?, 'QA-REG: fixture')"
        ).use { stmt ->
            stmt.bindLong(1, jId)
            stmt.bindLong(2, creditAccountId)
            stmt.bindDouble(3, amount)
            stmt.bindString(4, creditTag)
            stmt.executeInsert()
        }
        db.compileStatement(
            "INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, 'QA-REG: fixture')"
        ).use { stmt ->
            stmt.bindLong(1, jId)
            stmt.bindString(2, description)
            stmt.bindString(3, refNo)
            stmt.executeInsert()
        }
        return jId
    }

    suspend fun seedAllRegressionFixtures(database: MoneyManagerDatabase): RegressionFixtureSummary =
        withContext(Dispatchers.IO) {
            var count = 0
            MoneyManagerDatabase.withMaintenanceMutex {
                val db = database.openHelper.writableDatabase
                val now = System.currentTimeMillis()
                db.beginTransaction()
                try {
                    // Shared backing bank account for QA-REG fixtures
                    val bankId = ensureAccount(db, "$PREFIX Bank", "ASSET", "BANK", 0.0, now)
                    val equityId =
                        ensureAccount(db, "$PREFIX Equity", "EQUITY", "OPENING_BALANCES", 0.0, now)

                    // 1. Refund-only negative category/month (verifies ABS(...) > 0.0001 in Stats)
                    val refundCatId = ensureAccount(
                        db,
                        "$PREFIX Refund Only Expense",
                        "EXPENSE",
                        "EXPENSE_CATEGORY",
                        0.0,
                        now
                    )
                    insertBalancedJournal(
                        db = db,
                        timestamp = now - (2L * 86_400_000L),
                        description = "$PREFIX Refund-only merchant credit",
                        refNo = "${REF_PREFIX}REFUND-1",
                        debitAccountId = bankId,
                        creditAccountId = refundCatId,
                        amount = 450.0
                    )
                    count++

                    // 2. Bad-debt write-off under renamed category (verifies recovery + FY archive retention)
                    val receivableId = ensureAccount(
                        db,
                        "$PREFIX Lent: Renamed Case",
                        "ASSET",
                        "RECEIVABLE",
                        0.0,
                        now
                    )
                    val renamedWriteOffCatId = ensureAccount(
                        db,
                        "$PREFIX Renamed Loss Category",
                        "EXPENSE",
                        "EXPENSE_CATEGORY",
                        0.0,
                        now
                    )
                    insertBalancedJournal(
                        db = db,
                        timestamp = now - (10L * 86_400_000L),
                        description = "$PREFIX Bad debt lend",
                        refNo = "${REF_PREFIX}BD-LEND",
                        debitAccountId = receivableId,
                        creditAccountId = bankId,
                        amount = 2500.0
                    )
                    insertBalancedJournal(
                        db = db,
                        timestamp = now - (5L * 86_400_000L),
                        description = "Bad Debt Write-Off: $PREFIX Renamed Case",
                        refNo = "${REF_PREFIX}BD-WO",
                        debitAccountId = renamedWriteOffCatId,
                        creditAccountId = receivableId,
                        amount = 2500.0,
                        debitTag = "BAD_DEBT_WRITE_OFF",
                        creditTag = "BAD_DEBT_WRITE_OFF"
                    )
                    val existingDebt = db.query(
                        "SELECT id FROM debt_loans WHERE counterparty_name = ?",
                        arrayOf("$PREFIX Renamed Case")
                    ).use { it.moveToFirst() }
                    if (!existingDebt) {
                        db.compileStatement(
                            "INSERT INTO debt_loans (account_id, counterparty_name, debt_type, principal_amount, interest_rate, interest_type, start_date, status, notes, updated_at) VALUES (?, ?, 'LENT_TO_OTHER', 2500.0, 0.0, 'REDUCING', ?, 'DEFAULTED', 'QA-REG: write-off fixture', ?)"
                        ).use { stmt ->
                            stmt.bindLong(1, receivableId)
                            stmt.bindString(2, "$PREFIX Renamed Case")
                            stmt.bindLong(3, now - (10L * 86_400_000L))
                            stmt.bindLong(4, now)
                            stmt.executeInsert()
                        }
                    }
                    count++

                    // 3. Zero-limit credit card + configured card (verifies CreditUtilizationCard "Total Used")
                    val zeroCardId = ensureAccount(
                        db,
                        "$PREFIX Zero-Limit Card",
                        "LIABILITY",
                        "CREDIT_CARD",
                        creditLimit = 0.0,
                        now = now
                    )
                    val cfgCardId = ensureAccount(
                        db,
                        "$PREFIX Configured Card",
                        "LIABILITY",
                        "CREDIT_CARD",
                        creditLimit = 50000.0,
                        now = now
                    )
                    insertBalancedJournal(
                        db = db,
                        timestamp = now - (3L * 86_400_000L),
                        description = "$PREFIX Zero-limit card spend",
                        refNo = "${REF_PREFIX}CC-ZERO",
                        debitAccountId = equityId,
                        creditAccountId = zeroCardId,
                        amount = 3000.0
                    )
                    insertBalancedJournal(
                        db = db,
                        timestamp = now - (3L * 86_400_000L),
                        description = "$PREFIX Configured card spend",
                        refNo = "${REF_PREFIX}CC-CFG",
                        debitAccountId = equityId,
                        creditAccountId = cfgCardId,
                        amount = 10000.0
                    )
                    count++

                    // 4. Same-symbol Equity + Crypto pair (verifies assetType-scoped swing conversion)
                    val brokerId = ensureAccount(
                        db,
                        "$PREFIX Broker",
                        "ASSET",
                        "BROKERAGE",
                        0.0,
                        now
                    )
                    for (assetType in listOf("EQUITY", "CRYPTO")) {
                        val exists = db.query(
                            "SELECT id FROM investment_positions WHERE symbol = ? AND asset_type = ? AND account_id = ?",
                            arrayOf<Any>(SYMBOL_TAG, assetType, brokerId)
                        ).use { it.moveToFirst() }
                        if (!exists) {
                            db.compileStatement(
                                "INSERT INTO investment_positions (account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, start_date) VALUES (?, ?, ?, ?, 'LONG_TERM', 2.0, 1000.0, 1200.0, 400.0, 'INR', ?, ?)"
                            ).use { stmt ->
                                stmt.bindLong(1, brokerId)
                                stmt.bindString(2, SYMBOL_TAG)
                                stmt.bindString(3, "$PREFIX $assetType Pair")
                                stmt.bindString(4, assetType)
                                stmt.bindLong(5, now)
                                stmt.bindLong(6, now)
                                stmt.executeInsert()
                            }
                        }
                    }
                    count++

                    // 5. Fractional envelope rules summing to 100.008% (triggers raw unrounded > 100.0 warning)
                    val ruleIncCatId = ensureAccount(
                        db,
                        "$PREFIX Fractional Income",
                        "INCOME",
                        "INCOME_CATEGORY",
                        0.0,
                        now
                    )
                    val envA = ensureEnvelope(db, "$PREFIX Env A (50.004%)", now)
                    val envB = ensureEnvelope(db, "$PREFIX Env B (50.004%)", now)
                    for ((idx, envId) in listOf(envA, envB).withIndex()) {
                        val exists = db.query(
                            "SELECT id FROM envelope_rules WHERE income_category_id = ? AND envelope_id = ?",
                            arrayOf(ruleIncCatId, envId)
                        ).use { it.moveToFirst() }
                        if (!exists) {
                            db.compileStatement(
                                "INSERT INTO envelope_rules (income_category_id, envelope_id, rule_type, allocation_value, priority, is_active, updated_at) VALUES (?, ?, 'PERCENTAGE', 50.004, ?, 1, ?)"
                            ).use { stmt ->
                                stmt.bindLong(1, ruleIncCatId)
                                stmt.bindLong(2, envId)
                                stmt.bindLong(3, idx + 1L)
                                stmt.bindLong(4, now)
                                stmt.executeInsert()
                            }
                        }
                    }
                    count++

                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                database.invalidationTracker.refreshVersionsAsync()
            }
            RegressionFixtureSummary(
                seededItems = count,
                message = "Seeded $count QA-REG: regression fixtures (Refund-Only, Bad-Debt, Zero-Limit CC, Equity/Crypto Pair, 100.008% Rules)."
            )
        }

    suspend fun clearRegressionFixtures(database: MoneyManagerDatabase): RegressionFixtureSummary =
        withContext(Dispatchers.IO) {
            var deletedJournals = 0
            var deletedAccounts = 0
            MoneyManagerDatabase.withMaintenanceMutex {
                val db = database.openHelper.writableDatabase
                db.beginTransaction()
                try {
                    val journalIds = mutableListOf<Long>()
                    db.query(
                        "SELECT id FROM journal_entries WHERE reference_no LIKE ? OR description LIKE ?",
                        arrayOf("${REF_PREFIX}%", "%$PREFIX%")
                    ).use { c ->
                        while (c.moveToNext()) journalIds.add(c.getLong(0))
                    }
                    for (jId in journalIds) {
                        db.execSQL("DELETE FROM transactions_fts WHERE rowid = ?", arrayOf(jId))
                        db.execSQL(
                            "DELETE FROM envelope_transactions WHERE journal_entry_id = ?",
                            arrayOf(jId)
                        )
                        db.execSQL("DELETE FROM ledger_entries WHERE journal_id = ?", arrayOf(jId))
                        db.execSQL("DELETE FROM journal_entries WHERE id = ?", arrayOf(jId))
                        deletedJournals++
                    }

                    db.execSQL(
                        "DELETE FROM debt_loans WHERE counterparty_name LIKE ?",
                        arrayOf("$PREFIX%")
                    )
                    db.execSQL(
                        "DELETE FROM investment_positions WHERE symbol = ? AND name LIKE ?",
                        arrayOf(SYMBOL_TAG, "$PREFIX%")
                    )
                    db.execSQL(
                        "DELETE FROM envelope_rules WHERE envelope_id IN (SELECT id FROM envelopes WHERE name LIKE ?) OR income_category_id IN (SELECT id FROM accounts WHERE name LIKE ?)",
                        arrayOf("$PREFIX%", "$PREFIX%")
                    )
                    db.execSQL(
                        "DELETE FROM envelope_transactions WHERE envelope_id IN (SELECT id FROM envelopes WHERE name LIKE ?)",
                        arrayOf("$PREFIX%")
                    )
                    db.execSQL("DELETE FROM envelopes WHERE name LIKE ?", arrayOf("$PREFIX%"))

                    val accountIds = mutableListOf<Long>()
                    db.query(
                        "SELECT id FROM accounts WHERE name LIKE ?",
                        arrayOf("$PREFIX%")
                    ).use { c ->
                        while (c.moveToNext()) accountIds.add(c.getLong(0))
                    }
                    for (accId in accountIds) {
                        val hasRemainingLegs = db.query(
                            "SELECT 1 FROM ledger_entries WHERE account_id = ? LIMIT 1",
                            arrayOf(accId)
                        ).use { it.moveToFirst() }
                        if (!hasRemainingLegs) {
                            db.execSQL("DELETE FROM accounts WHERE id = ?", arrayOf(accId))
                            deletedAccounts++
                        }
                    }

                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                database.invalidationTracker.refreshVersionsAsync()
            }
            RegressionFixtureSummary(
                seededItems = deletedJournals + deletedAccounts,
                message = "Cleaned QA-REG: fixtures ($deletedJournals journals, $deletedAccounts accounts removed; user data untouched)."
            )
        }
}
