package com.fidluc.moneymanager.data.database.stresstest

import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.data.database.DatabaseSeeder
import java.util.Locale
import java.util.Random
import kotlin.math.roundToInt

/**
 * Summary returned after seeding a stress dataset.
 */
data class StressSeedResult(
    val journalsInserted: Int,
    val legsInserted: Int,
    val stagedInserted: Int,
    val elapsedMs: Long
)

/**
 * Dedicated Database Stress Seeder for QA, Performance Benchmarking, and Scalability Testing.
 * Isolated in [com.fidluc.moneymanager.data.database.stresstest] package.
 * Safe to invoke repeatedly on non-empty databases (uses dynamic MAX(id) + 1 offsets and resolves
 * active account/category/envelope IDs instead of hardcoded primary keys).
 */
object StressDataSeeder {

    private data class StressMerchant(
        val name: String,
        val preferredCategoryName: String,
        val isIncome: Boolean = false
    )

    private val MERCHANTS = listOf(
        StressMerchant("Starbucks Coffee", "Coffee & Snacks"),
        StressMerchant("Swiggy Gourmet Delivery", "Dining Out"),
        StressMerchant("Zomato Dining Pass", "Dining Out"),
        StressMerchant("Nature Basket Supermarket", "Groceries"),
        StressMerchant("Whole Foods Market", "Groceries"),
        StressMerchant("Uber Ride Service", "Metro & Cab"),
        StressMerchant("Shell Highway Petrol Station", "Fuel & Petrol"),
        StressMerchant("Metro SmartCard TopUp", "Metro & Cab"),
        StressMerchant("Apartment House Rent", "House Rent"),
        StressMerchant("Broadband Fiber Gigabit", "Electricity & Internet"),
        StressMerchant("Apple Store Hardware", "Electronics Purchase"),
        StressMerchant("AWS Cloud Infrastructure", "Electronics Purchase"),
        StressMerchant("TechCorp Salary Deposit", "TechCorp Salary", isIncome = true),
        StressMerchant("Freelance Consulting Retainer", "Freelance Consulting", isIncome = true),
        StressMerchant("Dividend Payout Credit", "Dividends Income", isIncome = true)
    )

    private fun queryMaxId(db: SupportSQLiteDatabase, table: String): Long {
        db.query("SELECT COALESCE(MAX(id), 0) FROM $table").use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    private fun queryIds(db: SupportSQLiteDatabase, sql: String): List<Long> {
        val result = ArrayList<Long>()
        db.query(sql).use { c ->
            while (c.moveToNext()) result.add(c.getLong(0))
        }
        return result
    }

    private fun queryNameToIdMap(db: SupportSQLiteDatabase, sql: String): Map<String, Long> {
        val map = HashMap<String, Long>()
        db.query(sql).use { c ->
            while (c.moveToNext()) map[c.getString(1).lowercase(Locale.US)] = c.getLong(0)
        }
        return map
    }

    fun seedStressData(
        db: SupportSQLiteDatabase,
        journalCount: Int = 10_000,
        stagedRowCount: Int = 500
    ): StressSeedResult {
        val startedNs = System.nanoTime()
        val now = System.currentTimeMillis()
        val oneDayMs = 86_400_000L
        val random = Random(42L) // Deterministic seed for reproducible benchmarks

        var actualJournals = 0
        var actualLegs = 0
        var actualStaged = 0

        db.beginTransaction()
        try {
            // Only invoke full DatabaseSeeder if baseline liquid/category accounts are missing,
            // avoiding destructive INSERT OR REPLACE overwrites on already-populated dev databases.
            var assetAccounts = queryIds(
                db,
                "SELECT id FROM accounts WHERE type = 'ASSET' AND sub_type IN ('BANK', 'CASH', 'BROKERAGE') AND is_active = 1 ORDER BY id"
            )
            var expenseByName = queryNameToIdMap(
                db,
                "SELECT id, name FROM accounts WHERE type = 'EXPENSE' AND is_active = 1 ORDER BY id"
            )
            var incomeByName = queryNameToIdMap(
                db,
                "SELECT id, name FROM accounts WHERE type = 'INCOME' AND is_active = 1 ORDER BY id"
            )

            if (assetAccounts.isEmpty() || expenseByName.isEmpty() || incomeByName.isEmpty()) {
                DatabaseSeeder.seedDatabase(db)
                assetAccounts = queryIds(
                    db,
                    "SELECT id FROM accounts WHERE type = 'ASSET' AND sub_type IN ('BANK', 'CASH', 'BROKERAGE') AND is_active = 1 ORDER BY id"
                )
                expenseByName = queryNameToIdMap(
                    db,
                    "SELECT id, name FROM accounts WHERE type = 'EXPENSE' AND is_active = 1 ORDER BY id"
                )
                incomeByName = queryNameToIdMap(
                    db,
                    "SELECT id, name FROM accounts WHERE type = 'INCOME' AND is_active = 1 ORDER BY id"
                )
            }

            check(assetAccounts.isNotEmpty()) { "StressDataSeeder requires at least 1 active liquid asset account." }
            check(expenseByName.isNotEmpty()) { "StressDataSeeder requires at least 1 active expense category." }
            check(incomeByName.isNotEmpty()) { "StressDataSeeder requires at least 1 active income category." }

            val fallbackExpenseId = expenseByName.values.first()
            val fallbackIncomeId = incomeByName.values.first()
            val envelopeIds = queryIds(
                db,
                "SELECT id FROM envelopes WHERE is_archived = 0 ORDER BY id"
            )

            val journalIdBase = maxOf(100L, queryMaxId(db, "journal_entries")) + 1L

            val stmtJournal = db.compileStatement(
                "INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (?, ?, ?, ?, 'MANUAL', 0, ?, ?)"
            )
            val stmtLeg = db.compileStatement(
                "INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (?, ?, ?, ?, ?)"
            )
            val stmtFts = db.compileStatement(
                "INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, ?)"
            )

            for (i in 0 until journalCount) {
                val jId = journalIdBase + i.toLong()
                val offsetDays = random.nextInt(365)
                val txTime = now - (offsetDays * oneDayMs)
                val merchant = MERCHANTS[random.nextInt(MERCHANTS.size)]
                val amount = ((50.0 + random.nextDouble() * 14950.0) * 100.0).roundToInt() / 100.0
                val refNo = String.format(Locale.US, "TX-STRESS-%06d", jId)
                val notes = "Stress test dataset transaction #${i + 1} for ${merchant.name}"

                // Bind Journal
                stmtJournal.bindLong(1, jId)
                stmtJournal.bindLong(2, txTime)
                stmtJournal.bindString(3, merchant.name)
                stmtJournal.bindString(4, refNo)
                stmtJournal.bindLong(5, txTime)
                stmtJournal.bindLong(6, txTime)
                stmtJournal.executeInsert()

                val assetAccount = assetAccounts[random.nextInt(assetAccounts.size)]

                if (merchant.isIncome) {
                    val catId = incomeByName[merchant.preferredCategoryName.lowercase(Locale.US)]
                        ?: fallbackIncomeId
                    // Income: DEBIT Asset/Bank, CREDIT Income Category
                    stmtLeg.bindLong(1, jId)
                    stmtLeg.bindLong(2, assetAccount)
                    stmtLeg.bindNull(3)
                    stmtLeg.bindString(4, "DEBIT")
                    stmtLeg.bindDouble(5, amount)
                    stmtLeg.executeInsert()

                    stmtLeg.bindLong(1, jId)
                    stmtLeg.bindLong(2, catId)
                    stmtLeg.bindNull(3)
                    stmtLeg.bindString(4, "CREDIT")
                    stmtLeg.bindDouble(5, amount)
                    stmtLeg.executeInsert()
                } else {
                    val catId = expenseByName[merchant.preferredCategoryName.lowercase(Locale.US)]
                        ?: fallbackExpenseId
                    val envId = if (envelopeIds.isNotEmpty()) {
                        envelopeIds[random.nextInt(envelopeIds.size)]
                    } else null
                    // Expense: DEBIT Expense Category, CREDIT Asset/Bank
                    stmtLeg.bindLong(1, jId)
                    stmtLeg.bindLong(2, catId)
                    if (envId != null) stmtLeg.bindLong(3, envId) else stmtLeg.bindNull(3)
                    stmtLeg.bindString(4, "DEBIT")
                    stmtLeg.bindDouble(5, amount)
                    stmtLeg.executeInsert()

                    stmtLeg.bindLong(1, jId)
                    stmtLeg.bindLong(2, assetAccount)
                    stmtLeg.bindNull(3)
                    stmtLeg.bindString(4, "CREDIT")
                    stmtLeg.bindDouble(5, amount)
                    stmtLeg.executeInsert()
                }
                actualJournals++
                actualLegs += 2

                // FTS Row
                stmtFts.bindLong(1, jId)
                stmtFts.bindString(2, merchant.name)
                stmtFts.bindString(3, refNo)
                stmtFts.bindString(4, notes)
                stmtFts.executeInsert()
            }

            stmtJournal.close()
            stmtLeg.close()
            stmtFts.close()

            if (stagedRowCount > 0) {
                val batchId = maxOf(9000L, queryMaxId(db, "import_batches")) + 1L
                val stagedIdBase = maxOf(9000L, queryMaxId(db, "staged_transactions")) + 1L
                val targetAccountId = assetAccounts.first()
                val suggestedCatId = expenseByName["groceries"] ?: fallbackExpenseId

                db.execSQL(
                    "INSERT INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES ($batchId, 'stress_sandbox_$batchId.csv', 'Stress Sandbox', $now, $stagedRowCount, 'PENDING', '{}')"
                )
                val stmtStaged = db.compileStatement(
                    "INSERT INTO staged_transactions (id, batch_id, target_account_id, timestamp, description, debit_amount, credit_amount, balance, fingerprint, duplicate_status, suggested_category_id, suggested_category_name, is_selected_for_move, status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, 0.0, 250000.0, ?, 'NONE', ?, 'Groceries', 1, 'PENDING', ?, ?)"
                )
                for (s in 0 until stagedRowCount) {
                    val sId = stagedIdBase + s.toLong()
                    val stgTime = now - (random.nextInt(30) * oneDayMs)
                    val debit =
                        ((100.0 + random.nextDouble() * 4900.0) * 100.0).roundToInt() / 100.0
                    stmtStaged.bindLong(1, sId)
                    stmtStaged.bindLong(2, batchId)
                    stmtStaged.bindLong(3, targetAccountId)
                    stmtStaged.bindLong(4, stgTime)
                    stmtStaged.bindString(5, "Stress Sandbox Merchant #${s + 1}")
                    stmtStaged.bindDouble(6, debit)
                    stmtStaged.bindString(7, "fp_stress_${batchId}_$sId")
                    stmtStaged.bindLong(8, suggestedCatId)
                    stmtStaged.bindLong(9, stgTime)
                    stmtStaged.bindLong(10, stgTime)
                    stmtStaged.executeInsert()
                    actualStaged++
                }
                stmtStaged.close()
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
        return StressSeedResult(
            journalsInserted = actualJournals,
            legsInserted = actualLegs,
            stagedInserted = actualStaged,
            elapsedMs = elapsedMs
        )
    }
}
