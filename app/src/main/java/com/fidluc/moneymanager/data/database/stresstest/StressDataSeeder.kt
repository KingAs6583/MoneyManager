package com.fidluc.moneymanager.data.database.stresstest

import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.data.database.DatabaseSeeder
import java.util.Locale
import java.util.Random
import kotlin.math.roundToInt

/**
 * Dedicated Database Stress Seeder for QA, Performance Benchmarking, and Scalability Testing.
 * Isolated in [com.fidluc.moneymanager.data.database.stresstest] package.
 * Populates 10,000+ balanced double-entry transactions into Room SQLite database.
 */
object StressDataSeeder {

    private data class StressMerchant(
        val name: String,
        val parentCategoryId: Long,
        val targetCategoryId: Long,
        val isIncome: Boolean = false
    )

    private val MERCHANTS = listOf(
        StressMerchant("Starbucks Coffee", 4L, 35L),
        StressMerchant("Swiggy Gourmet Delivery", 4L, 34L),
        StressMerchant("Zomato Dining Pass", 4L, 34L),
        StressMerchant("Nature Basket Supermarket", 4L, 33L),
        StressMerchant("Whole Foods Market", 4L, 33L),
        StressMerchant("Uber Ride Service", 6L, 40L),
        StressMerchant("Shell Highway Petrol Station", 6L, 38L),
        StressMerchant("Metro SmartCard TopUp", 6L, 40L),
        StressMerchant("Apartment House Rent", 5L, 36L),
        StressMerchant("Broadband Fiber Gigabit", 5L, 37L),
        StressMerchant("Apple Store Hardware", 30L, 41L),
        StressMerchant("AWS Cloud Infrastructure", 30L, 41L),
        StressMerchant("TechCorp Salary Deposit", 3L, 46L, isIncome = true),
        StressMerchant("Freelance Consulting Retainer", 50L, 50L, isIncome = true),
        StressMerchant("Dividend Payout Credit", 47L, 47L, isIncome = true)
    )

    fun seedStressData(
        db: SupportSQLiteDatabase,
        journalCount: Int = 10_000,
        stagedRowCount: Int = 500
    ) {
        val now = System.currentTimeMillis()
        val oneDayMs = 86_400_000L
        val random = Random(42L) // Deterministic seed for reproducible benchmarks

        db.beginTransaction()
        try {
            // Ensure master chart of accounts, envelopes, and baseline structure exist
            DatabaseSeeder.seedDatabase(db)

            val stmtJournal = db.compileStatement(
                "INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (?, ?, ?, ?, 'MANUAL', 0, ?, ?)"
            )
            val stmtLeg = db.compileStatement(
                "INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (?, ?, ?, ?, ?)"
            )
            val stmtFts = db.compileStatement(
                "INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, ?)"
            )

            val assetAccounts = listOf(7L, 10L, 12L, 27L)

            for (i in 1..journalCount) {
                val jId = 100L + i.toLong()
                val offsetDays = random.nextInt(365)
                val txTime = now - (offsetDays * oneDayMs)
                val merchant = MERCHANTS[random.nextInt(MERCHANTS.size)]
                val amount = ((50.0 + random.nextDouble() * 14950.0) * 100.0).roundToInt() / 100.0
                val refNo = String.format(Locale.US, "TX-STRESS-%06d", i)
                val notes = "Stress test dataset transaction #$i for ${merchant.name}"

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
                    // Income: DEBIT Asset/Bank, CREDIT Income Category
                    stmtLeg.bindLong(1, jId)
                    stmtLeg.bindLong(2, assetAccount)
                    stmtLeg.bindNull(3)
                    stmtLeg.bindString(4, "DEBIT")
                    stmtLeg.bindDouble(5, amount)
                    stmtLeg.executeInsert()

                    stmtLeg.bindLong(1, jId)
                    stmtLeg.bindLong(2, merchant.targetCategoryId)
                    stmtLeg.bindNull(3)
                    stmtLeg.bindString(4, "CREDIT")
                    stmtLeg.bindDouble(5, amount)
                    stmtLeg.executeInsert()
                } else {
                    // Expense: DEBIT Expense Category, CREDIT Asset/Bank
                    val envelopeId = if (merchant.parentCategoryId == 4L) 4L else 3L
                    stmtLeg.bindLong(1, jId)
                    stmtLeg.bindLong(2, merchant.targetCategoryId)
                    stmtLeg.bindLong(3, envelopeId)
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
                db.execSQL(
                    "INSERT OR REPLACE INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES (9001, 'stress_sandbox.csv', 'Stress Sandbox', $now, $stagedRowCount, 'PENDING', '{}')"
                )
                val stmtStaged = db.compileStatement(
                    "INSERT INTO staged_transactions (id, batch_id, target_account_id, timestamp, description, debit_amount, credit_amount, balance, fingerprint, duplicate_status, suggested_category_id, suggested_category_name, is_selected_for_move, status, created_at, updated_at) VALUES (?, 9001, 10, ?, ?, ?, 0.0, 250000.0, ?, 'NONE', 33, 'Groceries', 1, 'PENDING', ?, ?)"
                )
                for (s in 1..stagedRowCount) {
                    val sId = 9000L + s.toLong()
                    val stgTime = now - (random.nextInt(30) * oneDayMs)
                    val debit =
                        ((100.0 + random.nextDouble() * 4900.0) * 100.0).roundToInt() / 100.0
                    stmtStaged.bindLong(1, sId)
                    stmtStaged.bindLong(2, stgTime)
                    stmtStaged.bindString(3, "Stress Sandbox Merchant #$s")
                    stmtStaged.bindDouble(4, debit)
                    stmtStaged.bindString(5, "fp_stress_$s")
                    stmtStaged.bindLong(6, stgTime)
                    stmtStaged.bindLong(7, stgTime)
                    stmtStaged.executeInsert()
                }
                stmtStaged.close()
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
