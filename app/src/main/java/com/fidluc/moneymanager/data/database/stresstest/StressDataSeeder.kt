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

    private val MERCHANTS = listOf(
        Triple("Starbucks Coffee", 4L, 35L),
        Triple("Swiggy Gourmet Delivery", 4L, 34L),
        Triple("Zomato Dining Pass", 4L, 34L),
        Triple("Nature Basket Supermarket", 4L, 33L),
        Triple("Whole Foods Market", 4L, 33L),
        Triple("Uber Ride Service", 6L, 40L),
        Triple("Shell Highway Petrol Station", 6L, 38L),
        Triple("Metro SmartCard TopUp", 6L, 40L),
        Triple("Apartment House Rent", 5L, 36L),
        Triple("Broadband Fiber Gigabit", 5L, 37L),
        Triple("Apple Store Hardware", 30L, 41L),
        Triple("AWS Cloud Infrastructure", 30L, 41L),
        Triple("TechCorp Salary Deposit", 3L, 46L),
        Triple("Freelance Consulting Retainer", 50L, 50L)
    )

    fun seedStressData(
        db: SupportSQLiteDatabase,
        journalCount: Int = 10_000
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
                val (merchant, parentCategory, targetCategory) = MERCHANTS[random.nextInt(MERCHANTS.size)]
                val amount = ((50.0 + random.nextDouble() * 14950.0) * 100.0).roundToInt() / 100.0
                val refNo = String.format(Locale.US, "TX-STRESS-%06d", i)
                val notes = "Stress test dataset transaction #$i for $merchant"

                // Bind Journal
                stmtJournal.bindLong(1, jId)
                stmtJournal.bindLong(2, txTime)
                stmtJournal.bindString(3, merchant)
                stmtJournal.bindString(4, refNo)
                stmtJournal.bindLong(5, txTime)
                stmtJournal.bindLong(6, txTime)
                stmtJournal.executeInsert()

                // Debit Leg (Expense Category)
                val envelopeId = if (parentCategory == 4L) 4L else 3L
                stmtLeg.bindLong(1, jId)
                stmtLeg.bindLong(2, targetCategory)
                stmtLeg.bindLong(3, envelopeId)
                stmtLeg.bindString(4, "DEBIT")
                stmtLeg.bindDouble(5, amount)
                stmtLeg.executeInsert()

                // Credit Leg (Asset / Bank Account)
                val fromAccount = assetAccounts[random.nextInt(assetAccounts.size)]
                stmtLeg.bindLong(1, jId)
                stmtLeg.bindLong(2, fromAccount)
                stmtLeg.bindNull(3)
                stmtLeg.bindString(4, "CREDIT")
                stmtLeg.bindDouble(5, amount)
                stmtLeg.executeInsert()

                // FTS Row
                stmtFts.bindLong(1, jId)
                stmtFts.bindString(2, merchant)
                stmtFts.bindString(3, refNo)
                stmtFts.bindString(4, notes)
                stmtFts.executeInsert()
            }

            stmtJournal.close()
            stmtLeg.close()
            stmtFts.close()

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
