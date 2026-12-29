package com.fidluc.moneymanager.data.database

import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.Calendar

/**
 * Master Database Seeder providing realistic, comprehensive, and clean test data
 * covering ALL 21 Room entities across a continuous 6-month timeline (M-5 to M-0)
 * plus a dynamic previous fiscal year dataset.
 *
 * Invariants & Capabilities:
 * - Strict Topological Foreign Key Order: All parent rows seeded before child rows.
 * - Exact Room Schema Alignment: Matches SQLite column definitions and enum converters across all 21 entities.
 * - Local-First Storage: All market prices and valuations are stored local values (never null).
 * - Strict Double-Entry Balance: Every Journal Entry balances (sum(Debits) == sum(Credits)).
 * - Full Tax Workflows: Complete Salary TDS withholding, Advance Tax payments, and Tax Settlement.
 * - Multi-Broker Portfolio Aggregation: Alpha Brokerage Vault & Prime Wealth Account aggregation.
 * - Swing & Delivery Trades: Accurate swing trade P&L tracking (3 swing trades) and delivery order book logs.
 * - Capitalized Physical Assets: The Gold Rule, hardware amortization, vehicle lifetime TCO, real estate, and disposed asset.
 * - Bank Loans & EMIs: Collateralized formal bank loan financing with smart principal/interest split.
 * - Virtual Budget Envelopes: Rules pipeline, spending deductions, rollover modes, and inter-bucket transfers.
 * - Comprehensive Edge Cases: Critical credit card utilization (>80%), overdue debt, voided entries,
 *   compensating reversal entries, contra cash transfers, statement import batch logs, 1-tap bookmarks,
 *   financial goals, and fiscal year snapshots.
 */
object DatabaseSeeder {

    /**
     * Timeline helper encapsulating milestone epoch timestamps across the 75-day continuous dataset.
     */
    internal class SeederTimeline(val now: Long) {
        val oneDayMs: Long = 86_400_000L

        // Continuous timeline milestones (75 days ago to present)
        val today: Long = now
        val yesterday: Long = now - oneDayMs
        val twoDaysAgo: Long = now - 2 * oneDayMs
        val threeDaysAgo: Long = now - 3 * oneDayMs
        val fourDaysAgo: Long = now - 4 * oneDayMs
        val fiveDaysAgo: Long = now - 5 * oneDayMs
        val sevenDaysAgo: Long = now - 7 * oneDayMs
        val eightDaysAgo: Long = now - 8 * oneDayMs
        val tenDaysAgo: Long = now - 10 * oneDayMs
        val twelveDaysAgo: Long = now - 12 * oneDayMs
        val fifteenDaysAgo: Long = now - 15 * oneDayMs
        val eighteenDaysAgo: Long = now - 18 * oneDayMs
        val twentyDaysAgo: Long = now - 20 * oneDayMs
        val twentyTwoDaysAgo: Long = now - 22 * oneDayMs
        val twentyFiveDaysAgo: Long = now - 25 * oneDayMs
        val twentyEightDaysAgo: Long = now - 28 * oneDayMs
        val thirtyDaysAgo: Long = now - 30 * oneDayMs
        val thirtyThreeDaysAgo: Long = now - 33 * oneDayMs
        val thirtyFiveDaysAgo: Long = now - 35 * oneDayMs
        val fortyDaysAgo: Long = now - 40 * oneDayMs
        val fortyFiveDaysAgo: Long = now - 45 * oneDayMs
        val fiftyEightDaysAgo: Long = now - 58 * oneDayMs
        val sixtyDaysAgo: Long = now - 60 * oneDayMs
        val seventyDaysAgo: Long = now - 70 * oneDayMs
        val seventyFiveDaysAgo: Long = now - 75 * oneDayMs
        val oneHundredDaysAgo: Long = now - 100 * oneDayMs
        val oneHundredThirtyDaysAgo: Long = now - 130 * oneDayMs
        val oneHundredSixtyDaysAgo: Long = now - 160 * oneDayMs
        val oneHundredEightyDaysAgo: Long = now - 180 * oneDayMs
        val fourHundredDaysAgo: Long = now - 400 * oneDayMs

        // Dynamic previous fiscal year boundaries (April 1 - March 31)
        val prevFyStartYear: Int = Calendar.getInstance().apply { timeInMillis = now }.let { cal ->
            val currentFyStart = if (cal.get(Calendar.MONTH) >= Calendar.APRIL) {
                cal.get(Calendar.YEAR)
            } else {
                cal.get(Calendar.YEAR) - 1
            }
            currentFyStart - 1
        }
        val prevFyLabel: String = "$prevFyStartYear-${prevFyStartYear + 1}"
        val prevFyStartMs: Long = Calendar.getInstance().apply {
            set(prevFyStartYear, Calendar.APRIL, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val prevFyEndMs: Long = Calendar.getInstance().apply {
            set(prevFyStartYear + 1, Calendar.MARCH, 31, 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        val prevFySampleDateMs: Long = prevFyEndMs - 15 * oneDayMs

        // Scheduled future milestones
        val inFiveDays: Long = now + 5 * oneDayMs
        val inTwelveDays: Long = now + 12 * oneDayMs
        val inTwentyFiveDays: Long = now + 25 * oneDayMs
        val inNinetyDays: Long = now + 90 * oneDayMs
        val inTwoHundredNinetyDays: Long = now + 290 * oneDayMs
        val inFourYears: Long = now + 1460 * oneDayMs
    }

    /**
     * Executes the full database seed sequence in strict topological dependency order
     * within an atomic database transaction.
     */
    fun seedDatabase(db: SupportSQLiteDatabase) {
        val timeline = SeederTimeline(System.currentTimeMillis())

        db.beginTransaction()
        try {
            ensureDefaults(db)
            seedImportBatches(db, timeline)
            seedEnvelopes(db, timeline)
            seedAccounts(db, timeline)
            seedEnvelopeRules(db, timeline)
            seedAssetHoldings(db, timeline)
            seedJournalAndLedgerEntries(db, timeline)
            seedTransactionsFts(db, timeline)
            seedEnvelopeTransactions(db, timeline)
            seedDepreciationSchedules(db, timeline)
            SeederSecondaryEntitiesHelper.seedAll(db, timeline)

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ==========================================
    // 0. ENSURE PRODUCTION DEFAULTS EXIST
    // ==========================================
    private fun ensureDefaults(db: SupportSQLiteDatabase) {
        val cursor = db.query("SELECT COUNT(*) FROM accounts WHERE id = 1")
        val defaultExists = cursor.moveToFirst() && cursor.getInt(0) > 0
        cursor.close()

        val taxCursor = db.query("SELECT COUNT(*) FROM tax_templates")
        val taxExists = taxCursor.moveToFirst() && taxCursor.getInt(0) > 0
        taxCursor.close()

        if (!defaultExists || !taxExists) {
            DefaultDataSeeder.injectProductionDefaults(db)
        }

        // Clean out default starter bookmarks to guarantee clean order and exactly 14 templates
        db.execSQL("DELETE FROM transaction_bookmarks")

        // Update default envelopes 1 & 2 budgets and caps for realistic analytics
        db.execSQL("UPDATE envelopes SET target_monthly_budget = 20000.0, cap_amount = 500000.0, rollover_mode = 'ACCUMULATE', envelope_type = 'SAVINGS_GOAL', is_protected = 1 WHERE id = 1")
        db.execSQL("UPDATE asset_holdings SET reserve_envelope_id = NULL WHERE reserve_envelope_id = 2")
        db.execSQL("UPDATE envelopes SET target_monthly_budget = 10000.0, cap_amount = 100000.0, rollover_mode = 'ACCUMULATE', envelope_type = 'RESERVE' WHERE id = 2")
    }

    // ==========================================
    // 1. STATEMENT IMPORT BATCHES (Multiple Sources & Rollback Statuses)
    // No foreign keys; must precede Journal Entries
    // ==========================================
    private fun seedImportBatches(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL("INSERT OR REPLACE INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES (1, 'Bank_Statement_Jan2025.csv', 'Apex Bank NetBanking', ${t.fifteenDaysAgo}, 2, 'SUCCESS', '{\"account\": \"Apex Salary Bank\"}')")
        db.execSQL("INSERT OR REPLACE INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES (2, 'Broker_Tradebook_Q3.csv', 'Alpha Broker Web', ${t.twentyDaysAgo}, 2, 'SUCCESS', '{\"account\": \"Alpha Brokerage Vault\"}')")
        db.execSQL("INSERT OR REPLACE INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES (3, 'Savings_Mistaken_Statement.csv', 'Reserve NetBanking', ${t.thirtyDaysAgo}, 5, 'REVERTED', '{\"account\": \"Reserve Savings Bank\"}')")
    }

    // ==========================================
    // 2. VIRTUAL BUDGET ENVELOPES (IDs 3 to 7)
    // No foreign keys; must precede Accounts (due to default_envelope_id FK)
    // ==========================================
    private fun seedEnvelopes(db: SupportSQLiteDatabase, t: SeederTimeline) {
        val oneYearLater = t.now + 365L * 24L * 60L * 60L * 1000L
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, target_date, floor_amount, linked_account_id, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) VALUES (3, 'Living Essentials', '#06423B', 'Shield', 35000.0, 60000.0, NULL, 0.0, NULL, 'SWEEP_TO_POOL', 'SPENDING', 0, 3, 0, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, target_date, floor_amount, linked_account_id, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) VALUES (4, 'Groceries & Dining', '#10B981', 'Shopping', 18000.0, 25000.0, NULL, 0.0, NULL, 'SWEEP_TO_POOL', 'SPENDING', 0, 4, 0, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, target_date, floor_amount, linked_account_id, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) VALUES (5, 'Gadgets Replacement', '#F59E0B', 'Laptop', 6000.0, 60000.0, NULL, 0.0, 16, 'ACCUMULATE', 'ASSET_RESERVE', 1, 5, 0, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, target_date, floor_amount, linked_account_id, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) VALUES (6, 'Investment Vault', '#8B5CF6', 'TrendUp', 25000.0, 500000.0, $oneYearLater, 0.0, NULL, 'ACCUMULATE', 'SAVINGS_GOAL', 1, 6, 0, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, target_date, floor_amount, linked_account_id, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) VALUES (7, 'Vehicle & Sinking Reserve', '#3B82F6', 'Car', 5000.0, 50000.0, NULL, 0.0, NULL, 'ACCUMULATE', 'ASSET_RESERVE', 1, 7, 0, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, target_date, floor_amount, linked_account_id, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) VALUES (8, 'Auto Loan Debt Payoff', '#D32F2F', 'DirectionsCar', 15000.0, 500000.0, NULL, 0.0, 24, 'ACCUMULATE', 'DEBT_PAYOFF', 0, 8, 0, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, target_date, floor_amount, linked_account_id, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) VALUES (9, '2025 Vacation Fund', '#0EA5E9', 'Flight', 10000.0, 100000.0, NULL, 0.0, NULL, 'ACCUMULATE', 'SAVINGS_GOAL', 0, 9, 1, ${t.oneHundredEightyDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, target_date, floor_amount, linked_account_id, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) VALUES (10, 'Contingency Reserve', '#6366F1', 'Shield', 0.0, 0.0, NULL, 50000.0, NULL, 'ACCUMULATE', 'RESERVE', 1, 10, 0, ${t.seventyFiveDaysAgo}, ${t.now})")
    }

    // ==========================================
    // 3. MASTER CHART OF ACCOUNTS (IDs 10 to 50)
    // Note: Accounts 1 (Equity), 2 (Retained), 3 (Salary), 4 (Food), 5 (Housing), 6 (Transport),
    // 7 (Cash Wallet), 8 (Advance Tax), 9 (Tax Withholding), 11 (Income Tax) from DefaultDataSeeder.
    // ==========================================
    private fun seedAccounts(db: SupportSQLiteDatabase, t: SeederTimeline) {
        // Liquid Bank & Brokerage Accounts
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (10, 'Apex Salary Bank', 'ASSET', 'BANK', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (27, 'Reserve Savings Bank', 'ASSET', 'BANK', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (12, 'Term Deposit Vault', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (13, 'Alpha Brokerage Vault', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (14, 'Prime Wealth Account', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")

        // Capitalized Physical & Bullion Asset Accounts
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (15, '24K Gold Bullion Vault', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', ${t.thirtyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (16, 'Pro Workstation Laptop', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', ${t.thirtyThreeDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (17, 'Executive Sedan Vehicle', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (18, 'Commercial Office Unit', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (26, 'Luxury Chronograph Watch', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, ${t.thirtyThreeDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (28, 'Disposed Asset Ledger', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 0, ${t.seventyDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (29, 'Enterprise Server Rack Hardware', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, ${t.fortyDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (51, 'Commercial Warehouse Leasehold', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (52, 'Legacy Office Furniture Holding', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, ${t.seventyFiveDaysAgo}, ${t.now})")

        // Liability & Credit Accounts (Normal vs High-Utilization vs Formal Bank Loan)
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (19, 'Lent: Rahul Sharma', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', ${t.thirtyDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (20, 'Lent: Priya Patel', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', ${t.fortyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (21, 'Lent: Vikram Singh', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', ${t.seventyDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, billing_cycle_day, payment_due_day, created_at, updated_at) VALUES (22, 'Global Trust Credit Card', 'LIABILITY', 'CREDIT_CARD', NULL, 1, 'INR', 100000.0, 15, 5, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, billing_cycle_day, payment_due_day, created_at, updated_at) VALUES (23, 'Metal Credit Card (High-Util)', 'LIABILITY', 'CREDIT_CARD', NULL, 1, 'INR', 50000.0, 20, 8, ${t.fortyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (24, 'Loan: Apex Bank Ltd - Executive Sedan', 'LIABILITY', 'LOAN', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (25, 'Owe: Amit Verma', 'LIABILITY', 'PAYABLE', NULL, 1, 'INR', ${t.thirtyDaysAgo}, ${t.now})")

        // Additional Parent Expense Categories
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (30, 'Gadgets & Technology', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (31, 'Taxes & Sunk Fees', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (32, 'Investment Fees', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")

        // Nested Child Sub-Categories with parent_id and default_envelope_id
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, default_envelope_id, is_active, currency, created_at, updated_at) VALUES (33, 'Groceries', 'EXPENSE', 'EXPENSE_CATEGORY', 4, 4, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, default_envelope_id, is_active, currency, created_at, updated_at) VALUES (34, 'Dining Out', 'EXPENSE', 'EXPENSE_CATEGORY', 4, 4, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, default_envelope_id, is_active, currency, created_at, updated_at) VALUES (35, 'Coffee & Snacks', 'EXPENSE', 'EXPENSE_CATEGORY', 4, 4, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, default_envelope_id, is_active, currency, created_at, updated_at) VALUES (36, 'House Rent', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 3, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, default_envelope_id, is_active, currency, created_at, updated_at) VALUES (37, 'Electricity & Internet', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 3, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, default_envelope_id, is_active, currency, created_at, updated_at) VALUES (38, 'Fuel & Petrol', 'EXPENSE', 'EXPENSE_CATEGORY', 6, 3, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, default_envelope_id, is_active, currency, created_at, updated_at) VALUES (39, 'Asset Maintenance', 'EXPENSE', 'EXPENSE_CATEGORY', 6, 3, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, default_envelope_id, is_active, currency, created_at, updated_at) VALUES (40, 'Metro & Cab', 'EXPENSE', 'EXPENSE_CATEGORY', 6, 3, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, default_envelope_id, is_active, currency, created_at, updated_at) VALUES (41, 'Electronics Purchase', 'EXPENSE', 'EXPENSE_CATEGORY', 30, 5, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (42, 'Hardware Depreciation', 'EXPENSE', 'EXPENSE_CATEGORY', 30, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (43, 'Making Charges & GST', 'EXPENSE', 'EXPENSE_CATEGORY', 31, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (44, 'Brokerage & STT', 'EXPENSE', 'EXPENSE_CATEGORY', 32, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (45, 'Realized Capital Loss', 'EXPENSE', 'EXPENSE_CATEGORY', 32, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (49, 'Loan Interest & Finance Charges', 'EXPENSE', 'EXPENSE_CATEGORY', 31, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")

        // Income Categories
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, display_percentage, created_at, updated_at) VALUES (46, 'TechCorp Salary', 'INCOME', 'INCOME_CATEGORY', 3, 1, 'INR', 80.0, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (47, 'Dividends Income', 'INCOME', 'INCOME_CATEGORY', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (48, 'Realized Capital Gains', 'INCOME', 'INCOME_CATEGORY', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (50, 'Freelance Consulting', 'INCOME', 'INCOME_CATEGORY', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        // Archived Account & Category for ArchivedItemsScreen testing
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (53, 'Legacy Savings Bank', 'ASSET', 'BANK', NULL, 0, 'INR', ${t.oneHundredEightyDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, default_envelope_id, is_active, currency, created_at, updated_at) VALUES (54, 'Cable TV', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 3, 0, 'INR', ${t.oneHundredEightyDaysAgo}, ${t.now})")
    }

    // ==========================================
    // 4. AUTOMATED ENVELOPE ALLOCATION RULES
    // ==========================================
    private fun seedEnvelopeRules(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active, updated_at) VALUES (1, 46, 3, 'FIXED_AMOUNT', 15000.0, 1, NULL, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active, updated_at) VALUES (2, 46, 4, 'PERCENTAGE', 35.0, 2, NULL, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active, updated_at) VALUES (3, 46, 1, 'PERCENTAGE', 25.0, 3, 6, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active, updated_at) VALUES (4, 46, 6, 'PERCENTAGE', 20.0, 4, NULL, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active, updated_at) VALUES (5, 46, 5, 'PERCENTAGE', 20.0, 5, NULL, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active, updated_at) VALUES (6, 47, 6, 'PERCENTAGE', 100.0, 1, NULL, 1, ${t.now})")
    }

    // ==========================================
    // 5. CAPITALIZED PHYSICAL & BULLION ASSETS (Holdings)
    // ==========================================
    private fun seedAssetHoldings(db: SupportSQLiteDatabase, t: SeederTimeline) {
        // Asset 1: 24K Gold Bullion (The Gold Rule: Sunk charges separated, zero depreciation)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate, updated_at) VALUES (1, 15, '24K Gold Bullion (10g)', 'GOLD', ${t.thirtyFiveDaysAgo}, 68500.0, 4250.0, 68500.0, 0, 'NONE', 10.0, 'GRAMS', 6850.0, 7650.0, '24K', 'ACTIVE', NULL, 1, '24K pure minted bullion bar', 0.0, 0.0, ${t.now})")

        // Asset 2: Pro Workstation Laptop (Hardware capitalized with monthly amortization schedule)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate, updated_at) VALUES (2, 16, 'Pro Workstation Laptop (16-inch)', 'ELECTRONICS', ${t.thirtyThreeDaysAgo}, 120000.0, 4800.0, 30000.0, 36, 'STRAIGHT_LINE', 1.0, 'UNITS', 120000.0, 105000.0, '', 'ACTIVE', 5, 1, 'Primary development laptop', 0.0, 0.0, ${t.now})")

        // Asset 3: Executive Sedan (Vehicle asset with ongoing TCO maintenance tracking, collateral for Auto Loan)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate, updated_at) VALUES (3, 17, 'Executive Sedan Vehicle', 'VEHICLE', ${t.seventyFiveDaysAgo}, 825000.0, 42000.0, 350000.0, 84, 'STRAIGHT_LINE', 1.0, 'UNITS', 825000.0, 750000.0, '', 'ACTIVE', 7, 1, 'Primary family vehicle', 0.0, 0.0, ${t.now})")

        // Asset 4: Commercial Office Property (High-valuation property asset)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate, updated_at) VALUES (4, 18, 'Commercial Office Unit', 'REAL_ESTATE', ${t.seventyFiveDaysAgo}, 1250000.0, 85000.0, 1000000.0, 240, 'STRAIGHT_LINE', 1.0, 'UNITS', 1250000.0, 1320000.0, '', 'ACTIVE', NULL, 1, 'Commercial office space', 0.0, 0.0, ${t.now})")

        // Asset 5: Luxury Ceramic Watch (Sinking Fund SIP Hedging Engine @ 12% CAGR, 6% opportunity cost)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate, updated_at) VALUES (5, 26, 'Luxury Ceramic Watch', 'OTHER', ${t.thirtyThreeDaysAgo}, 48000.0, 0.0, 0.0, 48, 'SINKING_FUND', 1.0, 'UNITS', 48000.0, 48000.0, '', 'ACTIVE', 5, 1, 'Luxury timepiece with Sinking Fund equity hedge', 12.0, 6.0, ${t.now})")

        // Asset 6: iPhone 13 Pro 256GB (Disposed / Liquidated asset demonstrating historical SOLD status)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate, updated_at) VALUES (6, 28, 'iPhone 13 Pro 256GB', 'ELECTRONICS', ${t.seventyDaysAgo}, 65000.0, 0.0, 20000.0, 24, 'STRAIGHT_LINE', 1.0, 'UNITS', 65000.0, 32000.0, '', 'SOLD', 5, 0, 'Previous smartphone sold via Cashify', 0.0, 0.0, ${t.now})")

        // Asset 7: Enterprise Server Rack (Hardware with reducing balance / WDV depreciation method)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate, updated_at) VALUES (7, 29, 'Enterprise Server Rack', 'ELECTRONICS', ${t.fortyDaysAgo}, 180000.0, 5000.0, 18000.0, 60, 'REDUCING_BALANCE', 1.0, 'UNITS', 180000.0, 165000.0, '', 'ACTIVE', 5, 1, 'High-compute server hardware with WDV reducing balance depreciation', 0.0, 0.0, ${t.now})")

        // Asset 8: Commercial Warehouse Leasehold (Annuity depreciation method amortization)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate, updated_at) VALUES (8, 51, 'Commercial Warehouse Leasehold', 'OTHER', ${t.seventyFiveDaysAgo}, 350000.0, 12000.0, 0.0, 120, 'ANNUITY', 1.0, 'UNITS', 350000.0, 350000.0, '', 'ACTIVE', NULL, 1, '10-year commercial warehouse operating leasehold under annuity method', 0.0, 0.0, ${t.now})")

        // Asset 9: Legacy Office Desk & Chairs (Fully amortized asset demonstrating DEPRECIATED status)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate, updated_at) VALUES (9, 52, 'Legacy Office Desk & Chairs', 'OTHER', ${t.fourHundredDaysAgo}, 25000.0, 0.0, 2000.0, 36, 'STRAIGHT_LINE', 1.0, 'UNITS', 25000.0, 2000.0, '', 'DEPRECIATED', NULL, 1, 'Fully amortized office furniture written down to salvage value', 0.0, 0.0, ${t.now})")
    }

    // ==========================================
    // 6. BALANCED DOUBLE-ENTRY LEDGER TRANSACTIONS (40 Transactions)
    // Strict Invariant: sum(Debits) == sum(Credits) for every Journal ID
    // ==========================================
    private fun seedJournalAndLedgerEntries(db: SupportSQLiteDatabase, t: SeederTimeline) {
        // Opening Balances (Journal 1) - Rs 6,10,000 Equity
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (1, ${t.oneHundredEightyDaysAgo}, 'Opening Balances Migration', 'OB-INIT-01', 'MANUAL', 0, ${t.oneHundredEightyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 10, 'DEBIT', 250000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 27, 'DEBIT', 100000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 7, 'DEBIT', 10000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 12, 'DEBIT', 100000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 13, 'DEBIT', 150000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 1, 'CREDIT', 610000.0)")

        // Month M-2 Salary (Journal 2) - Gross Rs 95,000 with 10% TDS withholding split
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (2, ${t.seventyDaysAgo}, 'TechCorp Salary (Month M-2)', 'SAL-M2-01', 'MANUAL', 0, ${t.seventyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (2, 10, 'DEBIT', 85500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (2, 9, 'DEBIT', 9500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (2, 46, 'CREDIT', 95000.0)")

        // Rent Payment (Journal 3)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (3, ${t.sixtyDaysAgo}, 'House Rent Payment', 'RENT-M2-01', 'MANUAL', 0, ${t.sixtyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (3, 36, 3, 'DEBIT', 24500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (3, 10, 'CREDIT', 24500.0)")

        // Supermarket Groceries (Journal 4)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (4, ${t.fiftyEightDaysAgo}, 'Nature Basket Supermarket', 'GROC-M2-01', 'MANUAL', 0, ${t.fiftyEightDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (4, 33, 4, 'DEBIT', 3450.75)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (4, 10, 'CREDIT', 3450.75)")

        // High-Utilization Credit Card Spend (Journal 5) - Pushes OneCard to 84.5% limit
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (5, ${t.fortyDaysAgo}, 'Tech Store Electronics Spend', 'APL-CC-01', 'MANUAL', 0, ${t.fortyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (5, 41, 5, 'DEBIT', 42250.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (5, 23, 'CREDIT', 42250.0)")

        // Capitalized Asset Purchase: 24K Gold Bullion (Journal 6) - Gold Rule split
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (6, ${t.thirtyFiveDaysAgo}, '24K Sovereign Gold 10g Bar', 'GOLD-CAP-01', 'MANUAL', 0, 1, ${t.thirtyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (6, 15, 'DEBIT', 68500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (6, 43, 'DEBIT', 4250.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (6, 10, 'CREDIT', 72750.0)")

        // Capitalized Asset Purchase: Pro Workstation Laptop (Journal 7)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (7, ${t.thirtyThreeDaysAgo}, 'Pro Workstation Laptop 16-inch', 'MAC-CAP-01', 'MANUAL', 0, 2, ${t.thirtyThreeDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (7, 16, 'DEBIT', 120000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (7, 43, 'DEBIT', 4800.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (7, 10, 'CREDIT', 124800.0)")

        // Month M-1 Salary (Journal 8)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (8, ${t.thirtyDaysAgo}, 'TechCorp Salary (Month M-1)', 'SAL-M1-01', 'MANUAL', 0, ${t.thirtyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (8, 10, 'DEBIT', 85500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (8, 9, 'DEBIT', 9500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (8, 46, 'CREDIT', 95000.0)")

        // Advance Tax Q3 Payment (Journal 9)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (9, ${t.twentyEightDaysAgo}, 'Advance Tax Q3 Instalment (ITD Challan 280)', 'ITD-Q3-280', 'MANUAL', 0, ${t.twentyEightDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (9, 8, 'DEBIT', 12000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (9, 10, 'CREDIT', 12000.0)")

        // Annual Income Tax Assessment Settlement (Journal 10)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (10, ${t.twentyFiveDaysAgo}, 'Annual Income Tax Assessment Final Settlement', 'ITR-SETTLE-01', 'MANUAL', 0, ${t.twentyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (10, 11, 'DEBIT', 28000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (10, 8, 'CREDIT', 12000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (10, 9, 'CREDIT', 15000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (10, 10, 'CREDIT', 1000.0)")

        // Apex Bank Statement Imported Entries (Journals 11 & 12 linked to batch 1)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, import_batch_id, created_at, updated_at) VALUES (11, ${t.twentyTwoDaysAgo}, 'Artisan Coffee House', 'STB-IMP-01', 'STATEMENT_IMPORT', 0, 1, ${t.twentyTwoDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (11, 35, 4, 'DEBIT', 420.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (11, 10, 'CREDIT', 420.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, import_batch_id, created_at, updated_at) VALUES (12, ${t.twentyDaysAgo}, 'Metro SmartCard Auto Top-up', 'MTR-IMP-02', 'STATEMENT_IMPORT', 0, 1, ${t.twentyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (12, 40, 3, 'DEBIT', 1000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (12, 10, 'CREDIT', 1000.0)")

        // Voided Accidental Duplicate Entry (Journal 13)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (13, ${t.eighteenDaysAgo}, 'Accidental Duplicate Rent Transfer', 'VOID-RENT-01', 'MANUAL', 1, ${t.eighteenDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (13, 36, 'DEBIT', 24500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (13, 10, 'CREDIT', 24500.0)")

        // Compensating Reversal Audit Trail (Journals 14 & 15)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (14, ${t.fifteenDaysAgo}, 'Erroneous Vendor Payment', 'ERR-PAY-01', 'MANUAL', 0, ${t.fifteenDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (14, 41, 'DEBIT', 8500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (14, 10, 'CREDIT', 8500.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, reversal_of_id, created_at, updated_at) VALUES (15, ${t.fifteenDaysAgo}, 'Reversal: Erroneous Vendor Payment', 'REV-PAY-01', 'MANUAL', 0, 14, ${t.fifteenDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (15, 10, 'DEBIT', 8500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (15, 41, 'CREDIT', 8500.0)")

        // Contra Bank-to-Cash ATM Withdrawal (Journal 16)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (16, ${t.tenDaysAgo}, 'ATM Cash Withdrawal', 'ATM-TX-01', 'MANUAL', 0, ${t.tenDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (16, 7, 'DEBIT', 5000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (16, 10, 'CREDIT', 5000.0)")

        // Month M-0 Salary (Journal 17)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (17, ${t.eightDaysAgo}, 'TechCorp Salary (Current Month)', 'SAL-M0-01', 'MANUAL', 0, ${t.eightDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (17, 10, 'DEBIT', 85500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (17, 9, 'DEBIT', 9500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (17, 46, 'CREDIT', 95000.0)")

        // Freelance Consulting Income with 10% TDS (Journal 18)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (18, ${t.sevenDaysAgo}, 'FinTech Architecture Consulting', 'INV-FT-2024', 'MANUAL', 0, ${t.sevenDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (18, 10, 'DEBIT', 45000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (18, 9, 'DEBIT', 5000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (18, 50, 'CREDIT', 50000.0)")

        // Micro-Paise Grocery Purchase (Journal 19)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (19, ${t.fiveDaysAgo}, 'Local Kirana Micro Grocery Haul', 'KIRANA-01', 'MANUAL', 0, ${t.fiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (19, 33, 4, 'DEBIT', 12.50)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (19, 7, 'CREDIT', 12.50)")

        // Peer Debt Loan Recovery (Journal 20)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (20, ${t.fourDaysAgo}, 'Rahul Sharma Partial Debt Repayment', 'LOAN-REC-01', 'MANUAL', 0, ${t.fourDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (20, 10, 'DEBIT', 5000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (20, 19, 'CREDIT', 5000.0)")

        // Dining Out Expense (Journal 21)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (21, ${t.threeDaysAgo}, 'Artisan Espresso Cafe', 'CAFE-TX-01', 'MANUAL', 0, ${t.threeDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (21, 35, 4, 'DEBIT', 185.50)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (21, 10, 'CREDIT', 185.50)")

        // Utility Bill (Journal 22)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (22, ${t.twoDaysAgo}, 'Broadband Fiber Bill', 'NET-FIB-01', 'MANUAL', 0, ${t.twoDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (22, 37, 3, 'DEBIT', 1249.49)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (22, 10, 'CREDIT', 1249.49)")

        // Hardware Depreciation Posting: Workstation Laptop (Journal 23)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (23, ${t.yesterday}, 'Depreciation: Pro Workstation Laptop Month 1', 'DEP-MAC-01', 'DEPRECIATION', 0, 2, ${t.yesterday}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (23, 42, 'DEBIT', 2500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (23, 16, 'CREDIT', 2500.0)")

        // Fuel & Petrol (Journal 24)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (24, ${t.today}, 'Highway Fuel Station Fill-Up', 'FUEL-PET-01', 'MANUAL', 0, ${t.today}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (24, 38, 3, 'DEBIT', 3250.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (24, 22, 'CREDIT', 3250.0)")

        // Investment Trade Journal Entries (Journals 25 to 32)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (25, ${t.fortyFiveDaysAgo}, 'Trade: Buy 500 NATSTEEL Swing', 'TRD-BUY-TS-01', 'MANUAL', 0, ${t.fortyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (25, 13, 'DEBIT', 70000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (25, 10, 'CREDIT', 70000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (26, ${t.twentyFiveDaysAgo}, 'Trade: Sell 500 NATSTEEL Swing', 'TRD-SEL-TS-01', 'MANUAL', 0, ${t.twentyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (26, 10, 'DEBIT', 74898.11)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (26, 44, 'DEBIT', 101.89)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (26, 13, 'CREDIT', 70000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (26, 48, 'CREDIT', 5000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (27, ${t.thirtyFiveDaysAgo}, 'Trade: Buy 100 DIGIPAY Swing', 'TRD-BUY-DIGIPAY-01', 'MANUAL', 0, ${t.thirtyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (27, 13, 'DEBIT', 42000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (27, 10, 'CREDIT', 42000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (28, ${t.fifteenDaysAgo}, 'Trade: Stop-Loss 100 DIGIPAY Swing', 'TRD-SEL-DIGIPAY-01', 'MANUAL', 0, ${t.fifteenDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (28, 10, 'DEBIT', 39914.50)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (28, 44, 'DEBIT', 85.50)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (28, 45, 'DEBIT', 2000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (28, 13, 'CREDIT', 42000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (29, ${t.sevenDaysAgo}, 'Trade: Buy 100 NRBK Swing (Open)', 'TRD-BUY-NRBK-01', 'MANUAL', 0, ${t.sevenDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (29, 13, 'DEBIT', 82000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (29, 10, 'CREDIT', 82000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (30, ${t.seventyDaysAgo}, 'Trade: Buy 30 APEXEN (Alpha Broker)', 'TRD-BUY-REL-01', 'MANUAL', 0, ${t.seventyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (30, 13, 'DEBIT', 72000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (30, 10, 'CREDIT', 72000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (31, ${t.fortyDaysAgo}, 'Trade: Buy 20 APEXEN (Prime Wealth)', 'TRD-BUY-REL-02', 'MANUAL', 0, ${t.fortyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (31, 14, 'DEBIT', 50000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (31, 10, 'CREDIT', 50000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (32, ${t.thirtyDaysAgo}, 'Trade: Buy 10 CHRONO Sinking Fund Hedge', 'TRD-BUY-CHRONO-01', 'MANUAL', 0, 5, ${t.thirtyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (32, 13, 'DEBIT', 32000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (32, 10, 'CREDIT', 32000.0)")

        // 3-Legged Auto Loan EMI Repayment (Journal 33)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (33, ${t.thirtyDaysAgo}, 'Apex Auto Loan Monthly EMI Repayment', 'EMI-APEX-01', 'MANUAL', 0, 3, ${t.thirtyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (33, 24, 'DEBIT', 9850.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (33, 49, 3, 'DEBIT', 3650.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (33, 10, 'CREDIT', 13500.0)")

        // Credit Card Bill Settlement Transfer (Journal 34)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (34, ${t.twentyFiveDaysAgo}, 'Global Trust Credit Card Bill Settlement', 'CC-SETTLE-01', 'MANUAL', 0, ${t.twentyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (34, 22, 'DEBIT', 18450.50)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (34, 10, 'CREDIT', 18450.50)")

        // Inter-Bank Reserve Sweep (Journal 35)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (35, ${t.twentyDaysAgo}, 'Monthly Reserve Sweep (Apex to Reserve)', 'SWEEP-01', 'MANUAL', 0, ${t.twentyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (35, 27, 'DEBIT', 20000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (35, 10, 'CREDIT', 20000.0)")

        // Mutual Fund Monthly SIP Allocation (Journal 36)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (36, ${t.fifteenDaysAgo}, 'Monthly SIP: Global Flexi Cap Fund', 'SIP-GF-01', 'MANUAL', 0, ${t.fifteenDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (36, 14, 6, 'DEBIT', 5000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (36, 10, 'CREDIT', 5000.0)")

        // Alpha Broker Web Dividend Voucher (Journal 37 linked to batch 2)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, import_batch_id, created_at, updated_at) VALUES (37, ${t.twentyDaysAgo}, 'Alpha Broker Web: Dividend Payout', 'BRK-DIV-01', 'STATEMENT_IMPORT', 0, 2, ${t.twentyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (37, 13, 6, 'DEBIT', 350.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (37, 47, 'CREDIT', 350.0)")

        // Alpha Broker AMC Charges (Journal 38 linked to batch 2)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, import_batch_id, created_at, updated_at) VALUES (38, ${t.tenDaysAgo}, 'Alpha Broker Web: Quarterly AMC Charge', 'BRK-AMC-01', 'STATEMENT_IMPORT', 0, 2, ${t.tenDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (38, 44, 'DEBIT', 354.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (38, 13, 'CREDIT', 354.0)")

        // Monthly Commercial Office Property Depreciation (Journal 39)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (39, ${t.fiveDaysAgo}, 'Depreciation: Commercial Office', 'DEP-OFF-01', 'DEPRECIATION', 0, 4, ${t.fiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (39, 42, 'DEBIT', 5208.33)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (39, 18, 'CREDIT', 5208.33)")

        // Vehicle Maintenance & Lifetime TCO Linking: Executive Sedan Service (Journal 40)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (40, ${t.twelveDaysAgo}, 'Executive Sedan 10,000km Service', 'SVC-HND-01', 'MANUAL', 0, 3, ${t.twelveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (40, 39, 7, 'DEBIT', 4850.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (40, 10, 'CREDIT', 4850.0)")

        // Disbursal: Peer Loan to Rahul Sharma (Journal 41) - Initial Rs 15,000 disbursal
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (41, ${t.thirtyFiveDaysAgo}, 'Peer Loan Disbursal: Rahul Sharma', 'LN-DSB-RS-01', 'MANUAL', 0, ${t.thirtyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (41, 19, 'DEBIT', 15000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (41, 10, 'CREDIT', 15000.0)")

        // Disbursal: Medical Emergency Loan to Priya Patel (Journal 42) - Overdue Rs 8,000
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (42, ${t.fortyFiveDaysAgo}, 'Peer Loan Disbursal: Priya Patel', 'LN-DSB-PP-01', 'MANUAL', 0, ${t.fortyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (42, 20, 'DEBIT', 8000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (42, 10, 'CREDIT', 8000.0)")

        // Disbursal: Emergency Travel Loan to Vikram Singh (Journal 43) - Rs 25,000
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (43, ${t.seventyDaysAgo}, 'Peer Loan Disbursal: Vikram Singh', 'LN-DSB-VS-01', 'MANUAL', 0, ${t.seventyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (43, 21, 'DEBIT', 25000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (43, 10, 'CREDIT', 25000.0)")

        // Settlement: Full Repayment from Vikram Singh (Journal 44) - Fully Settled Rs 25,000
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (44, ${t.tenDaysAgo}, 'Peer Loan Settlement: Vikram Singh', 'LN-SET-VS-01', 'MANUAL', 0, ${t.tenDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (44, 10, 'DEBIT', 25000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (44, 21, 'CREDIT', 25000.0)")

        // Invoiced: Freelance Design Services Payable to Amit Verma (Journal 45) - Payable Rs 12,000
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (45, ${t.thirtyDaysAgo}, 'Payable Invoicing: Amit Verma Freelance', 'INV-AMIT-01', 'MANUAL', 0, ${t.thirtyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (45, 30, 5, 'DEBIT', 12000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (45, 25, 'CREDIT', 12000.0)")

        // Financing: Executive Sedan & Apex Auto Loan (Journal 46) - Rs 500k loan + Rs 325k equity down payment
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (46, ${t.seventyFiveDaysAgo}, 'Vehicle Capitalization & Apex Auto Loan', 'FIN-AUTO-01', 'MANUAL', 0, 3, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (46, 17, 'DEBIT', 825000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (46, 24, 'CREDIT', 500000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (46, 1, 'CREDIT', 325000.0)")

        // Months M-5, M-4, M-3 (Journals 47..58) for full 6-month Trends & Compare Months coverage
        val historicalMonths = listOf(
            Triple(t.oneHundredSixtyDaysAgo, "M5", 4200.0 to 2400.0),
            Triple(t.oneHundredThirtyDaysAgo, "M4", 3850.0 to 3100.0),
            Triple(t.oneHundredDaysAgo, "M3", 5100.0 to 1950.0)
        )
        var nextId = 47L
        historicalMonths.forEach { (ts, tag, spendPair) ->
            val (grocAmt, diningAmt) = spendPair
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES ($nextId, $ts, 'TechCorp Salary (Month $tag)', 'SAL-$tag-01', 'MANUAL', 0, $ts, ${t.now})")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES ($nextId, 10, 'DEBIT', 85500.0)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES ($nextId, 9, 'DEBIT', 9500.0)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES ($nextId, 46, 'CREDIT', 95000.0)")
            nextId++

            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES ($nextId, ${ts + t.oneDayMs}, 'House Rent Payment ($tag)', 'RENT-$tag-01', 'MANUAL', 0, ${ts + t.oneDayMs}, ${t.now})")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES ($nextId, 36, 3, 'DEBIT', 24500.0)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES ($nextId, 10, 'CREDIT', 24500.0)")
            nextId++

            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES ($nextId, ${ts + 3 * t.oneDayMs}, 'Supermarket Groceries ($tag)', 'GROC-$tag-01', 'MANUAL', 0, ${ts + 3 * t.oneDayMs}, ${t.now})")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES ($nextId, 33, 4, 'DEBIT', $grocAmt)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES ($nextId, 10, 'CREDIT', $grocAmt)")
            nextId++

            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES ($nextId, ${ts + 5 * t.oneDayMs}, 'Weekend Dining ($tag)', 'DIN-$tag-01', 'MANUAL', 0, ${ts + 5 * t.oneDayMs}, ${t.now})")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES ($nextId, 34, 4, 'DEBIT', $diningAmt)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES ($nextId, 10, 'CREDIT', $diningAmt)")
            nextId++
        }

        // Previous Fiscal Year entries (Journals 59-60) for Audit Archive & Prior FY Reports
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (59, ${t.prevFySampleDateMs}, 'Annual Performance Bonus (${t.prevFyLabel})', 'BON-PFY-01', 'MANUAL', 0, ${t.prevFySampleDateMs}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (59, 10, 'DEBIT', 45000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (59, 9, 'DEBIT', 5000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (59, 46, 'CREDIT', 50000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (60, ${t.prevFySampleDateMs + t.oneDayMs}, 'Annual Health & Term Insurance (${t.prevFyLabel})', 'INS-PFY-01', 'MANUAL', 0, ${t.prevFySampleDateMs + t.oneDayMs}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (60, 39, 'DEBIT', 15000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (60, 10, 'CREDIT', 15000.0)")

        // Capitalization Opening Balance Journals for Seeded Assets 4, 5, 7, 8, 9 (Journals 61-65)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (61, ${t.seventyFiveDaysAgo}, 'Opening Balance: Commercial Office Unit', 'OB-AST-04', 'MANUAL', 0, 4, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (61, 18, 'DEBIT', 1250000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (61, 1, 'CREDIT', 1250000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (62, ${t.thirtyThreeDaysAgo}, 'Opening Balance: Luxury Ceramic Watch', 'OB-AST-05', 'MANUAL', 0, 5, ${t.thirtyThreeDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (62, 26, 'DEBIT', 48000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (62, 1, 'CREDIT', 48000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (63, ${t.fortyDaysAgo}, 'Opening Balance: Enterprise Server Rack', 'OB-AST-07', 'MANUAL', 0, 7, ${t.fortyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (63, 29, 'DEBIT', 180000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (63, 1, 'CREDIT', 180000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (64, ${t.seventyFiveDaysAgo}, 'Opening Balance: Commercial Warehouse Leasehold', 'OB-AST-08', 'MANUAL', 0, 8, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (64, 51, 'DEBIT', 350000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (64, 1, 'CREDIT', 350000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (65, ${t.fourHundredDaysAgo}, 'Opening Balance: Legacy Office Desk & Chairs', 'OB-AST-09', 'MANUAL', 0, 9, ${t.fourHundredDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (65, 52, 'DEBIT', 25000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (65, 1, 'CREDIT', 25000.0)")

        // Accumulated depreciation bringing Asset 9 from 25,000 down to 2,000 salvage value (Journal 66)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (66, ${t.thirtyDaysAgo}, 'Accumulated Depreciation: Legacy Office Desk & Chairs', 'DEP-AST-09', 'DEPRECIATION', 0, 9, ${t.thirtyDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (66, 42, 'DEBIT', 23000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (66, 52, 'CREDIT', 23000.0)")

        // Multi-Leg Journal Entry: Dining + 18% GST -> Apex Bank (Journal 67)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, tax_amount, frictional_cost, created_at, updated_at) VALUES (67, ${t.fiveDaysAgo}, 'Team Dinner + GST', 'MULTI_LEG', 'MANUAL', 0, 180.0, 0.0, ${t.fiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount, notes) VALUES (67, 34, 4, 'DEBIT', 1000.0, 'Base dining bill')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount, notes) VALUES (67, 43, 'DEBIT', 180.0, 'GST 18%')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount, notes) VALUES (67, 10, 'CREDIT', 1180.0, 'Paid via Apex Bank')")

        // Split Expense with Tax/Fee Metadata: Cafe Bill Split with Rahul (Journal 68)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, tax_amount, frictional_cost, split_gross_tax_amount, split_gross_friction_amount, created_at, updated_at) VALUES (68, ${t.threeDaysAgo}, 'Split Cafe Bill with Rahul', 'SPLIT_EXPENSE', 'MANUAL', 0, 90.0, 15.0, 180.0, 30.0, ${t.threeDaysAgo}, ${t.now})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount, notes) VALUES (68, 34, 4, 'DEBIT', 605.0, 'My split share')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount, notes) VALUES (68, 19, 'DEBIT', 605.0, 'Rahul split share')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount, notes) VALUES (68, 10, 'CREDIT', 1210.0, 'Total paid to cafe')")
    }

    // ==========================================
    // 7. TRANSACTIONS FTS VIRTUAL SEARCH INDEX
    // ==========================================
    private fun seedTransactionsFts(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL("DELETE FROM transactions_fts")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (1, 'Opening Balances Migration', 'OB-2024-01', 'Initial chart of accounts equity setup')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (2, 'TechCorp Salary (Month M-2)', 'SAL-M2-01', 'Monthly engineering salary with 10% TDS withholding')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (3, 'House Rent Payment', 'RENT-M2-01', 'Electronic bank rent transfer to landlord')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (4, 'Nature Basket Supermarket', 'GROC-M2-01', 'Monthly organic groceries and pantry staples')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (5, 'Tech Store Electronics Spend', 'APL-CC-01', 'High-utilization test purchase on Metal Credit Card')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (6, '24K Sovereign Gold 10g Bar', 'GOLD-CAP-01', 'Capitalized gold bullion following The Gold Rule')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (7, 'Pro Workstation Laptop 16-inch', 'MAC-CAP-01', 'Capitalized engineering laptop with 3-year depreciation')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (8, 'TechCorp Salary (Month M-1)', 'SAL-M1-01', 'Monthly engineering salary with 10% TDS withholding')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (9, 'Advance Tax Q3 Instalment (ITD Challan 280)', 'ITD-Q3-280', 'Statutory advance income tax direct deposit to ITD')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (10, 'Annual Income Tax Assessment Final Settlement', 'ITR-SETTLE-01', 'Offsetting advance tax and TDS against annual tax liability')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (11, 'Artisan Coffee House', 'STB-IMP-01', 'Imported statement transaction from Apex NetBanking')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (12, 'Metro SmartCard Auto Top-up', 'MTR-IMP-02', 'Imported statement transaction from Apex NetBanking')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (13, 'Accidental Duplicate Rent Transfer', 'VOID-RENT-01', 'Voided audit trail test entry')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (14, 'Erroneous Vendor Payment', 'ERR-PAY-01', 'Posting reversed by formal compensating journal')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (15, 'Reversal: Erroneous Vendor Payment', 'REV-PAY-01', 'Compensating reversal journal audit entry')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (16, 'ATM Cash Withdrawal', 'ATM-TX-01', 'Contra bank-to-cash self wallet transfer')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (17, 'TechCorp Salary (Current Month)', 'SAL-M0-01', 'Current active monthly compensation credit')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (18, 'FinTech Architecture Consulting', 'INV-FT-2024', 'External advisory fee with 10% TDS deduction')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (19, 'Local Kirana Micro Grocery Haul', 'KIRANA-01', 'Cash paise decimal precision test transaction')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (20, 'Rahul Sharma Partial Debt Repayment', 'LOAN-REC-01', 'Principal peer loan recovery via UPI')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (21, 'Artisan Espresso Cafe', 'CAFE-TX-01', 'Specialty single origin pour-over')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (22, 'Broadband Fiber Bill', 'NET-FIB-01', 'High-speed gigabit home internet bill')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (23, 'Depreciation: Pro Workstation Laptop Month 1', 'DEP-MAC-01', 'Straight-line hardware amortization debit')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (24, 'Highway Fuel Station Fill-Up', 'FUEL-PET-01', 'Premium automobile fuel on Global Trust Credit Card')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (25, 'Trade: Buy 500 NATSTEEL Swing', 'TRD-BUY-TS-01', 'Swing trade breakout buy execution')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (26, 'Trade: Sell 500 NATSTEEL Swing', 'TRD-SEL-TS-01', 'Swing trade target exit with Rs 4898 net profit')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (27, 'Trade: Buy 100 DIGIPAY Swing', 'TRD-BUY-DIGIPAY-01', 'Swing trade momentum buy execution')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (28, 'Trade: Stop-Loss 100 DIGIPAY Swing', 'TRD-SEL-DIGIPAY-01', 'Disciplined stop-loss cut with Rs 2085 net loss')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (29, 'Trade: Buy 100 NRBK Swing (Open)', 'TRD-BUY-NRBK-01', 'Open swing trade position tracking active unrealized PnL')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (30, 'Trade: Buy 30 APEXEN (Alpha Broker)', 'TRD-BUY-REL-01', 'Long-term portfolio accumulation via Alpha Broker Demat')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (31, 'Trade: Buy 20 APEXEN (Prime Wealth)', 'TRD-BUY-REL-02', 'Multi-broker secondary portfolio holding via Prime Wealth')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (32, 'Trade: Buy 10 CHRONO Sinking Fund Hedge', 'TRD-BUY-CHRONO-01', 'Luxury watch replacement sinking fund equity hedge')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (33, 'Apex Auto Loan Monthly EMI Repayment', 'EMI-APEX-01', '3-legged loan repayment split: Rs 9850 principal + Rs 3650 interest')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (34, 'Global Trust Credit Card Bill Settlement', 'CC-SETTLE-01', 'Full statement balance settlement from Apex Bank')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (35, 'Monthly Reserve Sweep (Apex to Reserve)', 'SWEEP-01', 'Contra bank-to-bank savings sweep')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (36, 'Monthly SIP: Global Flexi Cap Fund', 'SIP-GF-01', 'Mutual fund monthly systematic investment plan')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (37, 'Alpha Broker Web: Dividend Payout', 'BRK-DIV-01', 'Batch imported stock dividend voucher')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (38, 'Alpha Broker Web: Quarterly AMC Charge', 'BRK-AMC-01', 'Batch imported account maintenance charge')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (39, 'Depreciation: Commercial Office', 'DEP-OFF-01', 'Monthly straight-line property depreciation')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (40, 'Executive Sedan 10,000km Service', 'SVC-HND-01', 'Periodic vehicle scheduled service linked to Executive Sedan asset TCO')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (41, 'Peer Loan Disbursal: Rahul Sharma', 'LN-DSB-RS-01', 'Initial peer loan disbursal to Rahul Sharma')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (42, 'Peer Loan Disbursal: Priya Patel', 'LN-DSB-PP-01', 'Emergency medical loan disbursal to Priya Patel')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (43, 'Peer Loan Disbursal: Vikram Singh', 'LN-DSB-VS-01', 'Emergency travel loan disbursal to Vikram Singh')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (44, 'Peer Loan Settlement: Vikram Singh', 'LN-SET-VS-01', 'Full peer loan recovery and settlement from Vikram Singh')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (45, 'Payable Invoicing: Amit Verma Freelance', 'INV-AMIT-01', 'Freelance design consulting fee payable to Amit Verma')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (46, 'Vehicle Capitalization & Apex Auto Loan', 'FIN-AUTO-01', 'Capitalized Executive Sedan acquisition funded via Apex Auto Loan and equity down payment')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (59, 'Annual Performance Bonus (${t.prevFyLabel})', 'BON-PFY-01', 'Prior fiscal year bonus compensation')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (60, 'Annual Health & Term Insurance (${t.prevFyLabel})', 'INS-PFY-01', 'Prior fiscal year insurance premium')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (61, 'Opening Balance: Commercial Office Unit', 'OB-AST-04', 'Capitalized commercial office unit opening balance')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (62, 'Opening Balance: Luxury Ceramic Watch', 'OB-AST-05', 'Capitalized luxury ceramic watch opening balance')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (63, 'Opening Balance: Enterprise Server Rack', 'OB-AST-07', 'Capitalized enterprise server rack opening balance')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (64, 'Opening Balance: Commercial Warehouse Leasehold', 'OB-AST-08', 'Capitalized warehouse leasehold opening balance')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (65, 'Opening Balance: Legacy Office Desk & Chairs', 'OB-AST-09', 'Capitalized legacy office furniture opening balance')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (66, 'Accumulated Depreciation: Legacy Office Desk & Chairs', 'DEP-AST-09', 'Fully amortized office furniture accumulated depreciation')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (67, 'Team Dinner + GST', 'MULTI_LEG', 'Multi-leg entry: dining base 1000 + GST 180 paid via Apex Bank')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (68, 'Split Cafe Bill with Rahul', 'SPLIT_EXPENSE', 'Split expense with gross tax 180 and fee 30')")
    }

    // ==========================================
    // 8. ENVELOPE TRANSACTION LEDGER
    // ==========================================
    private fun seedEnvelopeTransactions(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (1, 1, 30000.0, ${t.seventyFiveDaysAgo}, 'Initial emergency reserve')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (2, 2, 10000.0, ${t.seventyFiveDaysAgo}, 'Initial tax reserve')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (3, 3, 20000.0, ${t.seventyFiveDaysAgo}, 'Living essentials pool')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (4, 4, 12000.0, ${t.seventyFiveDaysAgo}, 'Groceries budget')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (5, 5, 8000.0, ${t.seventyFiveDaysAgo}, 'Gadgets sinking fund')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (6, 6, 20000.0, ${t.seventyFiveDaysAgo}, 'Investment allocation')")

        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (7, 3, 15000.0, ${t.seventyDaysAgo}, 'Salary auto-split: Fixed')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (8, 4, 28000.0, ${t.seventyDaysAgo}, 'Salary auto-split: 35%')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (9, 1, 20000.0, ${t.seventyDaysAgo}, 'Salary auto-split: 25%')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (10, 6, 16000.0, ${t.seventyDaysAgo}, 'Salary auto-split: 20%')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (11, 5, 16000.0, ${t.seventyDaysAgo}, 'Salary auto-split: 20%')")

        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (12, 3, -24500.0, ${t.sixtyDaysAgo}, 'House rent payment')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (13, 4, -3450.75, ${t.fiftyEightDaysAgo}, 'Supermarket groceries haul')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (14, 4, -2800.0, ${t.thirtyDaysAgo}, 'Monthly rollover sweep')")

        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, transfer_to_envelope_id, amount, timestamp, notes) VALUES (15, 4, 5, -2000.0, ${t.twentyDaysAgo}, 'Inter-envelope transfer')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, transfer_to_envelope_id, amount, timestamp, notes) VALUES (16, 5, 4, 2000.0, ${t.twentyDaysAgo}, 'Inter-envelope received')")

        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (17, 6, 350.0, ${t.twentyDaysAgo}, 'Stock dividend reinvestment')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (18, 4, -185.50, ${t.threeDaysAgo}, 'Espresso coffee')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (19, 3, -1249.49, ${t.twoDaysAgo}, 'Broadband fiber bill')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (20, 7, 5000.0, ${t.thirtyDaysAgo}, 'Auto loan reserve set-aside')")
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (21, 7, -4850.0, ${t.twelveDaysAgo}, 'Executive Sedan scheduled maintenance')")
    }

    // ==========================================
    // 9. PRE-CALCULATED AMORTIZATION SCHEDULES
    // ==========================================
    private fun seedDepreciationSchedules(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (1, 2, 1, ${t.thirtyDaysAgo}, 2500.0, 2500.0, 117500.0, 1, 23)")
        db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (2, 2, 2, ${t.now}, 2500.0, 5000.0, 115000.0, 0, NULL)")
        db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (3, 2, 3, ${t.inTwentyFiveDays}, 2500.0, 7500.0, 112500.0, 0, NULL)")
        db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (4, 4, 1, ${t.fiveDaysAgo}, 5208.33, 5208.33, 1244791.67, 1, 39)")
        db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (5, 3, 1, ${t.twentyFiveDaysAgo}, 5654.76, 5654.76, 819345.24, 0, NULL)")
        db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (6, 7, 1, ${t.tenDaysAgo}, 3000.0, 3000.0, 177000.0, 0, NULL)")
        db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (7, 8, 1, ${t.fifteenDaysAgo}, 2916.67, 2916.67, 347083.33, 0, NULL)")
        db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (8, 9, 1, ${t.thirtyDaysAgo}, 23000.0, 23000.0, 2000.0, 1, 66)")
    }
}

