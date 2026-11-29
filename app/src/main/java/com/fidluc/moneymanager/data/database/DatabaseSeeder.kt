package com.fidluc.moneymanager.data.database

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Master Database Seeder providing realistic, comprehensive, and clean test data
 * covering ALL 19 Room entities across a continuous 3-month timeline (M-2, M-1, M-0).
 *
 * Invariants & Capabilities:
 * - Strict Topological Foreign Key Order: All parent rows seeded before child rows.
 * - Exact Room Schema Alignment: Matches SQLite column definitions and enum converters across all 19 entities.
 * - Local-First Storage: All market prices and valuations are stored local values (never null).
 * - Strict Double-Entry Balance: Every Journal Entry balances (sum(Debits) == sum(Credits)).
 * - Full Tax Workflows: Complete Salary TDS withholding, Advance Tax payments, and Tax Settlement.
 * - Multi-Broker Portfolio Aggregation: Zerodha Brokerage Vault & Groww Brokerage Account aggregation.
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
    private class SeederTimeline(val now: Long) {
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
        val twentyNineDaysAgo: Long = now - 29 * oneDayMs
        val thirtyDaysAgo: Long = now - 30 * oneDayMs
        val thirtyThreeDaysAgo: Long = now - 33 * oneDayMs
        val thirtyFiveDaysAgo: Long = now - 35 * oneDayMs
        val fortyDaysAgo: Long = now - 40 * oneDayMs
        val fortyFiveDaysAgo: Long = now - 45 * oneDayMs
        val fiftyEightDaysAgo: Long = now - 58 * oneDayMs
        val sixtyDaysAgo: Long = now - 60 * oneDayMs
        val seventyDaysAgo: Long = now - 70 * oneDayMs
        val seventyFiveDaysAgo: Long = now - 75 * oneDayMs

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
            seedEnvelopeRules(db)
            seedAssetHoldings(db, timeline)
            seedJournalAndLedgerEntries(db, timeline)
            seedTransactionsFts(db)
            seedEnvelopeTransactions(db, timeline)
            seedDepreciationSchedules(db, timeline)
            seedInvestmentPositions(db, timeline)
            seedInvestmentTrades(db, timeline)
            seedCorporateActions(db, timeline)
            seedDebtLoans(db, timeline)
            seedFinancialGoals(db, timeline)
            seedTransactionBookmarks(db, timeline)
            seedRecurringTransactions(db, timeline)
            seedAccountFiscalSnapshots(db, timeline)
            seedCustomTaxTemplates(db, timeline)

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
        db.execSQL("UPDATE envelopes SET target_monthly_budget = 10000.0, cap_amount = 100000.0, rollover_mode = 'ACCUMULATE', envelope_type = 'ASSET_RESERVE' WHERE id = 2")
    }

    // ==========================================
    // 1. STATEMENT IMPORT BATCHES (Multiple Sources & Rollback Statuses)
    // No foreign keys; must precede Journal Entries
    // ==========================================
    private fun seedImportBatches(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL("INSERT OR REPLACE INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES (1, 'HDFC_Statement_Jan2025.csv', 'HDFC Bank NetBanking', ${t.fifteenDaysAgo}, 2, 'SUCCESS', '{\"account\": \"HDFC Salary Bank\"}')")
        db.execSQL("INSERT OR REPLACE INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES (2, 'Zerodha_Tradebook_Q3.csv', 'Zerodha Kite', ${t.twentyDaysAgo}, 2, 'SUCCESS', '{\"account\": \"Zerodha Brokerage Vault\"}')")
        db.execSQL("INSERT OR REPLACE INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES (3, 'SBI_Mistaken_Statement.csv', 'SBI NetBanking', ${t.thirtyDaysAgo}, 5, 'REVERTED', '{\"account\": \"SBI Savings Bank\"}')")
    }

    // ==========================================
    // 2. VIRTUAL BUDGET ENVELOPES (IDs 3 to 7)
    // No foreign keys; must precede Accounts (due to default_envelope_id FK)
    // ==========================================
    private fun seedEnvelopes(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (3, 'Living Essentials', '#06423B', 'Shield', 35000.0, 60000.0, 'SWEEP_TO_POOL', 'SPENDING', 0, 3, 0, ${t.seventyFiveDaysAgo})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (4, 'Groceries & Dining', '#10B981', 'Shopping', 18000.0, 25000.0, 'SWEEP_TO_POOL', 'SPENDING', 0, 4, 0, ${t.seventyFiveDaysAgo})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (5, 'Gadgets Replacement', '#F59E0B', 'Laptop', 6000.0, 60000.0, 'ACCUMULATE', 'ASSET_RESERVE', 0, 5, 0, ${t.seventyFiveDaysAgo})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (6, 'Investment Vault', '#8B5CF6', 'TrendUp', 25000.0, 0.0, 'ACCUMULATE', 'SAVINGS_GOAL', 1, 6, 0, ${t.seventyFiveDaysAgo})")
        db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (7, 'Vehicle & Sinking Reserve', '#3B82F6', 'Car', 5000.0, 50000.0, 'ACCUMULATE', 'ASSET_RESERVE', 0, 7, 0, ${t.seventyFiveDaysAgo})")
    }

    // ==========================================
    // 3. MASTER CHART OF ACCOUNTS (IDs 10 to 50)
    // Note: Accounts 1 (Equity), 2 (Retained), 3 (Salary), 4 (Food), 5 (Housing), 6 (Transport),
    // 7 (Cash Wallet), 8 (Advance Tax), 9 (Tax Withholding), 11 (Income Tax) from DefaultDataSeeder.
    // ==========================================
    private fun seedAccounts(db: SupportSQLiteDatabase, t: SeederTimeline) {
        // Liquid Bank & Brokerage Accounts
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (10, 'HDFC Salary Bank', 'ASSET', 'BANK', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (27, 'SBI Savings Bank', 'ASSET', 'BANK', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (12, 'Term Deposit Vault', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (13, 'Zerodha Brokerage Vault', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (14, 'Groww Brokerage Account', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")

        // Capitalized Physical & Bullion Asset Accounts
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (15, '24K Gold Bullion Vault', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', ${t.thirtyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (16, 'MacBook Pro M3 Hardware', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', ${t.thirtyThreeDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (17, 'Honda City V Sedan', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (18, 'Commercial Office Unit', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (26, 'Titan Edge Watch Holding', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, ${t.thirtyThreeDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (28, 'Disposed Asset Ledger', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 0, ${t.seventyDaysAgo}, ${t.now})")

        // Liability & Credit Accounts (Normal vs High-Utilization vs Formal Bank Loan)
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (19, 'Receivable: Rahul Sharma', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', ${t.thirtyDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (20, 'Receivable: Priya Patel', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', ${t.fortyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (21, 'Receivable: Vikram Singh', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', ${t.seventyDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, billing_cycle_day, payment_due_day, created_at, updated_at) VALUES (22, 'Amazon ICICI Credit Card', 'LIABILITY', 'CREDIT_CARD', NULL, 1, 'INR', 100000.0, 15, 5, ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, billing_cycle_day, payment_due_day, created_at, updated_at) VALUES (23, 'OneCard Metal (High-Util)', 'LIABILITY', 'CREDIT_CARD', NULL, 1, 'INR', 50000.0, 20, 8, ${t.fortyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (24, 'HDFC Auto Loan', 'LIABILITY', 'LOAN', NULL, 1, 'INR', ${t.seventyFiveDaysAgo}, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (25, 'Payable: Amit Verma', 'LIABILITY', 'PAYABLE', NULL, 1, 'INR', ${t.thirtyDaysAgo}, ${t.now})")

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
    }

    // ==========================================
    // 4. AUTOMATED ENVELOPE ALLOCATION RULES
    // ==========================================
    private fun seedEnvelopeRules(db: SupportSQLiteDatabase) {
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (1, 46, 3, 'FIXED_AMOUNT', 15000.0, 1, NULL, 1)")
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (2, 46, 4, 'PERCENTAGE', 35.0, 2, NULL, 1)")
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (3, 46, 1, 'PERCENTAGE', 25.0, 3, 6, 1)")
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (4, 46, 6, 'PERCENTAGE', 20.0, 4, NULL, 1)")
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (5, 46, 5, 'PERCENTAGE', 20.0, 5, NULL, 1)")
        db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (6, 47, 6, 'PERCENTAGE', 100.0, 1, NULL, 1)")
    }

    // ==========================================
    // 5. CAPITALIZED PHYSICAL & BULLION ASSETS (Holdings)
    // ==========================================
    private fun seedAssetHoldings(db: SupportSQLiteDatabase, t: SeederTimeline) {
        // Asset 1: 24K Gold Bullion (The Gold Rule: Sunk charges separated, zero depreciation)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (1, 15, '24K Gold Bullion (10g)', 'GOLD', ${t.thirtyFiveDaysAgo}, 68500.0, 4250.0, 68500.0, 0, 'NONE', 10.0, 'GRAMS', 6850.0, 7650.0, '24K', 'ACTIVE', NULL, 1, 'Tanishq 24K pure minted bar', 0.0, 0.0)")

        // Asset 2: MacBook Pro M3 (Hardware capitalized with monthly amortization schedule)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (2, 16, 'MacBook Pro M3 (16-inch)', 'ELECTRONICS', ${t.thirtyThreeDaysAgo}, 120000.0, 4800.0, 30000.0, 36, 'STRAIGHT_LINE', 1.0, 'UNITS', 120000.0, 105000.0, '', 'ACTIVE', 5, 1, 'Primary development laptop', 0.0, 0.0)")

        // Asset 3: Honda City Sedan (Vehicle asset with ongoing TCO maintenance tracking, collateral for Auto Loan)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (3, 17, 'Honda City V Sedan', 'VEHICLE', ${t.seventyFiveDaysAgo}, 825000.0, 42000.0, 350000.0, 84, 'STRAIGHT_LINE', 1.0, 'UNITS', 825000.0, 750000.0, '', 'ACTIVE', 7, 1, 'Primary family vehicle', 0.0, 0.0)")

        // Asset 4: Commercial Office Property (High-valuation property asset)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (4, 18, 'Commercial Office Unit', 'REAL_ESTATE', ${t.seventyFiveDaysAgo}, 1250000.0, 85000.0, 1000000.0, 240, 'STRAIGHT_LINE', 1.0, 'UNITS', 1250000.0, 1320000.0, '', 'ACTIVE', NULL, 1, 'Commercial office space', 0.0, 0.0)")

        // Asset 5: Titan Edge Ceramic Watch (Sinking Fund SIP Hedging Engine @ 12% CAGR, 6% opportunity cost)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (5, 26, 'Titan Edge Ceramic Watch', 'OTHER', ${t.thirtyThreeDaysAgo}, 48000.0, 0.0, 0.0, 48, 'SINKING_FUND', 1.0, 'UNITS', 48000.0, 48000.0, '', 'ACTIVE', 5, 1, 'Luxury timepiece with Sinking Fund equity hedge', 12.0, 6.0)")

        // Asset 6: iPhone 13 Pro 256GB (Disposed / Liquidated asset demonstrating historical SOLD status)
        db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (6, 28, 'iPhone 13 Pro 256GB', 'ELECTRONICS', ${t.seventyDaysAgo}, 65000.0, 0.0, 20000.0, 24, 'STRAIGHT_LINE', 1.0, 'UNITS', 65000.0, 32000.0, '', 'SOLD', 5, 0, 'Previous smartphone sold via Cashify', 0.0, 0.0)")
    }

    // ==========================================
    // 6. BALANCED DOUBLE-ENTRY LEDGER TRANSACTIONS (40 Transactions)
    // Strict Invariant: sum(Debits) == sum(Credits) for every Journal ID
    // ==========================================
    private fun seedJournalAndLedgerEntries(db: SupportSQLiteDatabase, t: SeederTimeline) {
        // Opening Balances (Journal 1) - Rs 6,10,000 Equity
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (1, ${t.seventyFiveDaysAgo}, 'Opening Balances Migration', 'OB-2024-01', 'MANUAL', 0, ${t.seventyFiveDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 10, 'DEBIT', 250000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 27, 'DEBIT', 100000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 7, 'DEBIT', 10000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 12, 'DEBIT', 100000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 13, 'DEBIT', 150000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (1, 1, 'CREDIT', 610000.0)")

        // Month M-2 Salary (Journal 2) - Gross Rs 95,000 with 10% TDS withholding split
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (2, ${t.seventyDaysAgo}, 'TechCorp Salary (Month M-2)', 'SAL-M2-01', 'MANUAL', 0, ${t.seventyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (2, 10, 'DEBIT', 85500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (2, 9, 'DEBIT', 9500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (2, 46, 'CREDIT', 95000.0)")

        // Rent Payment (Journal 3)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (3, ${t.sixtyDaysAgo}, 'House Rent Payment', 'RENT-M2-01', 'MANUAL', 0, ${t.sixtyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (3, 36, 3, 'DEBIT', 24500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (3, 10, 'CREDIT', 24500.0)")

        // Supermarket Groceries (Journal 4)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (4, ${t.fiftyEightDaysAgo}, 'Nature Basket Supermarket', 'GROC-M2-01', 'MANUAL', 0, ${t.fiftyEightDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (4, 33, 4, 'DEBIT', 3450.75)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (4, 10, 'CREDIT', 3450.75)")

        // High-Utilization Credit Card Spend (Journal 5) - Pushes OneCard to 84.5% limit
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (5, ${t.fortyDaysAgo}, 'Apple Store Electronics Spend', 'APL-CC-01', 'MANUAL', 0, ${t.fortyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (5, 41, 5, 'DEBIT', 42250.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (5, 23, 'CREDIT', 42250.0)")

        // Capitalized Asset Purchase: 24K Gold Bullion (Journal 6) - Gold Rule split
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (6, ${t.thirtyFiveDaysAgo}, 'Tanishq 24K Gold 10g Bar', 'GOLD-CAP-01', 'MANUAL', 0, 1, ${t.thirtyFiveDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (6, 15, 'DEBIT', 68500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (6, 43, 'DEBIT', 4250.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (6, 10, 'CREDIT', 72750.0)")

        // Capitalized Asset Purchase: MacBook Pro M3 (Journal 7)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (7, ${t.thirtyThreeDaysAgo}, 'Apple MacBook Pro M3 16-inch', 'MAC-CAP-01', 'MANUAL', 0, 2, ${t.thirtyThreeDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (7, 16, 'DEBIT', 120000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (7, 43, 'DEBIT', 4800.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (7, 10, 'CREDIT', 124800.0)")

        // Month M-1 Salary (Journal 8)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (8, ${t.thirtyDaysAgo}, 'TechCorp Salary (Month M-1)', 'SAL-M1-01', 'MANUAL', 0, ${t.thirtyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (8, 10, 'DEBIT', 85500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (8, 9, 'DEBIT', 9500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (8, 46, 'CREDIT', 95000.0)")

        // Advance Tax Q3 Payment (Journal 9)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (9, ${t.twentyEightDaysAgo}, 'Advance Tax Q3 Instalment (ITD Challan 280)', 'ITD-Q3-280', 'MANUAL', 0, ${t.twentyEightDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (9, 8, 'DEBIT', 12000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (9, 10, 'CREDIT', 12000.0)")

        // Annual Income Tax Assessment Settlement (Journal 10)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (10, ${t.twentyFiveDaysAgo}, 'Annual Income Tax Assessment Final Settlement', 'ITR-SETTLE-01', 'MANUAL', 0, ${t.twentyFiveDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (10, 11, 'DEBIT', 28000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (10, 8, 'CREDIT', 12000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (10, 9, 'CREDIT', 15000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (10, 10, 'CREDIT', 1000.0)")

        // HDFC Bank Statement Imported Entries (Journals 11 & 12 linked to batch 1)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, import_batch_id, created_at) VALUES (11, ${t.twentyTwoDaysAgo}, 'Starbucks Coffee Reserve', 'STB-IMP-01', 'CSV_IMPORT', 0, 1, ${t.twentyTwoDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (11, 35, 4, 'DEBIT', 420.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (11, 10, 'CREDIT', 420.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, import_batch_id, created_at) VALUES (12, ${t.twentyDaysAgo}, 'Metro SmartCard Auto Top-up', 'MTR-IMP-02', 'CSV_IMPORT', 0, 1, ${t.twentyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (12, 40, 3, 'DEBIT', 1000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (12, 10, 'CREDIT', 1000.0)")

        // Voided Accidental Duplicate Entry (Journal 13)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (13, ${t.eighteenDaysAgo}, 'Accidental Duplicate Rent Transfer', 'VOID-RENT-01', 'MANUAL', 1, ${t.eighteenDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (13, 36, 'DEBIT', 24500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (13, 10, 'CREDIT', 24500.0)")

        // Compensating Reversal Audit Trail (Journals 14 & 15)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (14, ${t.fifteenDaysAgo}, 'Erroneous Vendor Payment', 'ERR-PAY-01', 'MANUAL', 0, ${t.fifteenDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (14, 41, 'DEBIT', 8500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (14, 10, 'CREDIT', 8500.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, reversal_of_id, created_at) VALUES (15, ${t.fifteenDaysAgo}, 'Reversal: Erroneous Vendor Payment', 'REV-PAY-01', 'MANUAL', 0, 14, ${t.fifteenDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (15, 10, 'DEBIT', 8500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (15, 41, 'CREDIT', 8500.0)")

        // Contra Bank-to-Cash ATM Withdrawal (Journal 16)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (16, ${t.tenDaysAgo}, 'ATM Cash Withdrawal', 'ATM-TX-01', 'MANUAL', 0, ${t.tenDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (16, 7, 'DEBIT', 5000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (16, 10, 'CREDIT', 5000.0)")

        // Month M-0 Salary (Journal 17)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (17, ${t.eightDaysAgo}, 'TechCorp Salary (Current Month)', 'SAL-M0-01', 'MANUAL', 0, ${t.eightDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (17, 10, 'DEBIT', 85500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (17, 9, 'DEBIT', 9500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (17, 46, 'CREDIT', 95000.0)")

        // Freelance Consulting Income with 10% TDS (Journal 18)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (18, ${t.sevenDaysAgo}, 'FinTech Architecture Consulting', 'INV-FT-2024', 'MANUAL', 0, ${t.sevenDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (18, 10, 'DEBIT', 45000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (18, 9, 'DEBIT', 5000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (18, 50, 'CREDIT', 50000.0)")

        // Micro-Paise Grocery Purchase (Journal 19)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (19, ${t.fiveDaysAgo}, 'Local Kirana Micro Grocery Haul', 'KIRANA-01', 'MANUAL', 0, ${t.fiveDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (19, 33, 4, 'DEBIT', 12.50)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (19, 7, 'CREDIT', 12.50)")

        // Peer Debt Loan Recovery (Journal 20)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (20, ${t.fourDaysAgo}, 'Rahul Sharma Partial Debt Repayment', 'LOAN-REC-01', 'MANUAL', 0, ${t.fourDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (20, 10, 'DEBIT', 5000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (20, 19, 'CREDIT', 5000.0)")

        // Dining Out Expense (Journal 21)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (21, ${t.threeDaysAgo}, 'Artisan Espresso Cafe', 'CAFE-TX-01', 'MANUAL', 0, ${t.threeDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (21, 35, 4, 'DEBIT', 185.50)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (21, 10, 'CREDIT', 185.50)")

        // Utility Bill (Journal 22)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (22, ${t.twoDaysAgo}, 'Airtel Broadband Fiber Bill', 'AIRTEL-FIB-01', 'MANUAL', 0, ${t.twoDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (22, 37, 3, 'DEBIT', 1249.49)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (22, 10, 'CREDIT', 1249.49)")

        // Hardware Depreciation Posting: MacBook Pro (Journal 23)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (23, ${t.yesterday}, 'Depreciation: MacBook Pro M3 Month 1', 'DEP-MAC-01', 'DEPRECIATION', 0, 2, ${t.yesterday})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (23, 42, 'DEBIT', 2500.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (23, 16, 'CREDIT', 2500.0)")

        // Fuel & Petrol (Journal 24)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (24, ${t.today}, 'Shell High-Octane Petrol Haul', 'SHELL-PET-01', 'MANUAL', 0, ${t.today})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (24, 38, 3, 'DEBIT', 3250.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (24, 22, 'CREDIT', 3250.0)")

        // Investment Trade Journal Entries (Journals 25 to 32)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (25, ${t.fortyFiveDaysAgo}, 'Trade: Buy 500 TATASTEEL Swing', 'TRD-BUY-TS-01', 'MANUAL', 0, ${t.fortyFiveDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (25, 13, 'DEBIT', 70000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (25, 10, 'CREDIT', 70000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (26, ${t.twentyFiveDaysAgo}, 'Trade: Sell 500 TATASTEEL Swing', 'TRD-SEL-TS-01', 'MANUAL', 0, ${t.twentyFiveDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (26, 10, 'DEBIT', 74898.11)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (26, 44, 'DEBIT', 101.89)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (26, 13, 'CREDIT', 70000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (26, 48, 'CREDIT', 5000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (27, ${t.thirtyFiveDaysAgo}, 'Trade: Buy 100 PAYTM Swing', 'TRD-BUY-PAYTM-01', 'MANUAL', 0, ${t.thirtyFiveDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (27, 13, 'DEBIT', 42000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (27, 10, 'CREDIT', 42000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (28, ${t.fifteenDaysAgo}, 'Trade: Stop-Loss 100 PAYTM Swing', 'TRD-SEL-PAYTM-01', 'MANUAL', 0, ${t.fifteenDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (28, 10, 'DEBIT', 39914.50)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (28, 44, 'DEBIT', 85.50)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (28, 45, 'DEBIT', 2000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (28, 13, 'CREDIT', 42000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (29, ${t.sevenDaysAgo}, 'Trade: Buy 100 SBIN Swing (Open)', 'TRD-BUY-SBIN-01', 'MANUAL', 0, ${t.sevenDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (29, 13, 'DEBIT', 82000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (29, 10, 'CREDIT', 82000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (30, ${t.seventyDaysAgo}, 'Trade: Buy 30 RELIANCE (Zerodha)', 'TRD-BUY-REL-01', 'MANUAL', 0, ${t.seventyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (30, 13, 'DEBIT', 72000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (30, 10, 'CREDIT', 72000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (31, ${t.fortyDaysAgo}, 'Trade: Buy 20 RELIANCE (Groww)', 'TRD-BUY-REL-02', 'MANUAL', 0, ${t.fortyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (31, 14, 'DEBIT', 50000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (31, 10, 'CREDIT', 50000.0)")

        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (32, ${t.thirtyDaysAgo}, 'Trade: Buy 10 TITAN Sinking Fund Hedge', 'TRD-BUY-TITAN-01', 'MANUAL', 0, 5, ${t.thirtyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (32, 13, 'DEBIT', 32000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (32, 10, 'CREDIT', 32000.0)")

        // 3-Legged Auto Loan EMI Repayment (Journal 33)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (33, ${t.thirtyDaysAgo}, 'HDFC Auto Loan Monthly EMI Repayment', 'EMI-HDFC-01', 'MANUAL', 0, 3, ${t.thirtyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (33, 24, 'DEBIT', 9850.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (33, 49, 3, 'DEBIT', 3650.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (33, 10, 'CREDIT', 13500.0)")

        // Credit Card Bill Settlement Transfer (Journal 34)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (34, ${t.twentyFiveDaysAgo}, 'Amazon ICICI Credit Card Bill Settlement', 'CC-SETTLE-01', 'MANUAL', 0, ${t.twentyFiveDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (34, 22, 'DEBIT', 18450.50)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (34, 10, 'CREDIT', 18450.50)")

        // Inter-Bank Reserve Sweep (Journal 35)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (35, ${t.twentyDaysAgo}, 'Monthly Reserve Sweep (HDFC to SBI)', 'SWEEP-01', 'MANUAL', 0, ${t.twentyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (35, 27, 'DEBIT', 20000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (35, 10, 'CREDIT', 20000.0)")

        // Mutual Fund Monthly SIP Allocation (Journal 36)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (36, ${t.fifteenDaysAgo}, 'Monthly SIP: Parag Parikh Flexi Cap', 'SIP-PP-01', 'MANUAL', 0, ${t.fifteenDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (36, 14, 6, 'DEBIT', 5000.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (36, 10, 'CREDIT', 5000.0)")

        // Zerodha Kite Dividend Voucher (Journal 37 linked to batch 2)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, import_batch_id, created_at) VALUES (37, ${t.twentyDaysAgo}, 'Zerodha Kite: Dividend Payout', 'KITE-DIV-01', 'CSV_IMPORT', 0, 2, ${t.twentyDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (37, 13, 6, 'DEBIT', 350.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (37, 47, 'CREDIT', 350.0)")

        // Zerodha AMC Charges (Journal 38 linked to batch 2)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, import_batch_id, created_at) VALUES (38, ${t.tenDaysAgo}, 'Zerodha Kite: Quarterly AMC Charge', 'KITE-AMC-01', 'CSV_IMPORT', 0, 2, ${t.tenDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (38, 44, 'DEBIT', 354.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (38, 13, 'CREDIT', 354.0)")

        // Monthly Commercial Office Property Depreciation (Journal 39)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (39, ${t.fiveDaysAgo}, 'Depreciation: Commercial Office', 'DEP-OFF-01', 'DEPRECIATION', 0, 4, ${t.fiveDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (39, 42, 'DEBIT', 5208.33)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (39, 18, 'CREDIT', 5208.33)")

        // Vehicle Maintenance & Lifetime TCO Linking: Honda City Service (Journal 40)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (40, ${t.twelveDaysAgo}, 'Honda City 10,000km Periodic Service', 'SVC-HND-01', 'MANUAL', 0, 3, ${t.twelveDaysAgo})")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (40, 39, 7, 'DEBIT', 4850.0)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (40, 10, 'CREDIT', 4850.0)")
    }

    // ==========================================
    // 7. TRANSACTIONS FTS VIRTUAL SEARCH INDEX (All 40 Transactions)
    // ==========================================
    private fun seedTransactionsFts(db: SupportSQLiteDatabase) {
        db.execSQL("DELETE FROM transactions_fts")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (1, 'Opening Balances Migration', 'OB-2024-01', 'Initial chart of accounts equity setup')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (2, 'TechCorp Salary (Month M-2)', 'SAL-M2-01', 'Monthly engineering salary with 10% TDS withholding')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (3, 'House Rent Payment', 'RENT-M2-01', 'Electronic bank rent transfer to landlord')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (4, 'Nature Basket Supermarket', 'GROC-M2-01', 'Monthly organic groceries and pantry staples')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (5, 'Apple Store Electronics Spend', 'APL-CC-01', 'High-utilization test purchase on OneCard Metal')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (6, 'Tanishq 24K Gold 10g Bar', 'GOLD-CAP-01', 'Capitalized gold bullion following The Gold Rule')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (7, 'Apple MacBook Pro M3 16-inch', 'MAC-CAP-01', 'Capitalized engineering laptop with 3-year depreciation')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (8, 'TechCorp Salary (Month M-1)', 'SAL-M1-01', 'Monthly engineering salary with 10% TDS withholding')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (9, 'Advance Tax Q3 Instalment (ITD Challan 280)', 'ITD-Q3-280', 'Statutory advance income tax direct deposit to ITD')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (10, 'Annual Income Tax Assessment Final Settlement', 'ITR-SETTLE-01', 'Offsetting advance tax and TDS against annual tax liability')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (11, 'Starbucks Coffee Reserve', 'STB-IMP-01', 'Imported statement transaction from HDFC NetBanking')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (12, 'Metro SmartCard Auto Top-up', 'MTR-IMP-02', 'Imported statement transaction from HDFC NetBanking')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (13, 'Accidental Duplicate Rent Transfer', 'VOID-RENT-01', 'Voided audit trail test entry')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (14, 'Erroneous Vendor Payment', 'ERR-PAY-01', 'Posting reversed by formal compensating journal')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (15, 'Reversal: Erroneous Vendor Payment', 'REV-PAY-01', 'Compensating reversal journal audit entry')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (16, 'ATM Cash Withdrawal', 'ATM-TX-01', 'Contra bank-to-cash self wallet transfer')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (17, 'TechCorp Salary (Current Month)', 'SAL-M0-01', 'Current active monthly compensation credit')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (18, 'FinTech Architecture Consulting', 'INV-FT-2024', 'External advisory fee with 10% TDS deduction')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (19, 'Local Kirana Micro Grocery Haul', 'KIRANA-01', 'Cash paise decimal precision test transaction')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (20, 'Rahul Sharma Partial Debt Repayment', 'LOAN-REC-01', 'Principal peer loan recovery via UPI')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (21, 'Artisan Espresso Cafe', 'CAFE-TX-01', 'Specialty single origin pour-over')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (22, 'Airtel Broadband Fiber Bill', 'AIRTEL-FIB-01', 'High-speed gigabit home internet bill')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (23, 'Depreciation: MacBook Pro M3 Month 1', 'DEP-MAC-01', 'Straight-line hardware amortization debit')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (24, 'Shell High-Octane Petrol Haul', 'SHELL-PET-01', 'Premium automobile fuel on Amazon ICICI Credit Card')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (25, 'Trade: Buy 500 TATASTEEL Swing', 'TRD-BUY-TS-01', 'Swing trade breakout buy execution')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (26, 'Trade: Sell 500 TATASTEEL Swing', 'TRD-SEL-TS-01', 'Swing trade target exit with Rs 4898 net profit')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (27, 'Trade: Buy 100 PAYTM Swing', 'TRD-BUY-PAYTM-01', 'Swing trade momentum buy execution')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (28, 'Trade: Stop-Loss 100 PAYTM Swing', 'TRD-SEL-PAYTM-01', 'Disciplined stop-loss cut with Rs 2085 net loss')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (29, 'Trade: Buy 100 SBIN Swing (Open)', 'TRD-BUY-SBIN-01', 'Open swing trade position tracking active unrealized PnL')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (30, 'Trade: Buy 30 RELIANCE (Zerodha)', 'TRD-BUY-REL-01', 'Long-term portfolio accumulation via Zerodha Demat')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (31, 'Trade: Buy 20 RELIANCE (Groww)', 'TRD-BUY-REL-02', 'Multi-broker secondary portfolio holding via Groww')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (32, 'Trade: Buy 10 TITAN Sinking Fund Hedge', 'TRD-BUY-TITAN-01', 'Luxury watch replacement sinking fund equity hedge')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (33, 'HDFC Auto Loan Monthly EMI Repayment', 'EMI-HDFC-01', '3-legged loan repayment split: Rs 9850 principal + Rs 3650 interest')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (34, 'Amazon ICICI Credit Card Bill Settlement', 'CC-SETTLE-01', 'Full statement balance settlement from HDFC Bank')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (35, 'Monthly Reserve Sweep (HDFC to SBI)', 'SWEEP-01', 'Contra bank-to-bank savings sweep')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (36, 'Monthly SIP: Parag Parikh Flexi Cap', 'SIP-PP-01', 'Mutual fund monthly systematic investment plan')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (37, 'Zerodha Kite: Dividend Payout', 'KITE-DIV-01', 'Batch imported stock dividend voucher')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (38, 'Zerodha Kite: Quarterly AMC Charge', 'KITE-AMC-01', 'Batch imported account maintenance charge')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (39, 'Depreciation: Commercial Office', 'DEP-OFF-01', 'Monthly straight-line property depreciation')")
        db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (40, 'Honda City 10,000km Periodic Service', 'SVC-HND-01', 'Periodic vehicle scheduled service linked to Honda City asset TCO')")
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
        db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (21, 7, -4850.0, ${t.twelveDaysAgo}, 'Honda City scheduled maintenance')")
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
    }

    // ==========================================
    // 10. SHARES & INVESTMENTS (Multi-Broker Aggregated Holdings)
    // ==========================================
    private fun seedInvestmentPositions(db: SupportSQLiteDatabase, t: SeederTimeline) {
        // Zerodha Brokerage Vault (ID 13)
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (1, 13, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 30.0, 2400.0, 2850.0, 13500.0, 'INR', ${t.now}, 'Core energy bluechip holding', NULL)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (2, 14, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 20.0, 2500.0, 2850.0, 7000.0, 'INR', ${t.now}, 'Groww long-term equity allocation', NULL)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (3, 13, 'TCS', 'Tata Consultancy Services', 'EQUITY', 'LONG_TERM', 15.0, 3850.0, 4120.0, 4050.0, 'INR', ${t.now}, 'IT sector dividend champion', NULL)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (4, 13, 'INFY', 'Infosys Ltd', 'EQUITY', 'LONG_TERM', 40.0, 1540.25, 1465.0, -3010.0, 'INR', ${t.now}, 'Dip accumulation in Zerodha', NULL)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (5, 13, 'NIFTYBEES', 'Nippon India Nifty 50 ETF', 'ETF', 'LONG_TERM', 120.0, 235.50, 262.25, 3210.0, 'INR', ${t.now}, 'Core retirement index holding', NULL)")

        // Groww Brokerage Account (ID 14)
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (6, 14, 'PARAG_PARIKH', 'Parag Parikh Flexi Cap Direct', 'MUTUAL_FUND', 'LONG_TERM', 850.0, 65.20, 78.45, 11262.50, 'INR', ${t.now}, 'Monthly SIP Flexi Cap Fund', NULL)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (7, 14, 'HDFC_MIDCAP', 'HDFC Mid-Cap Opportunities Direct', 'MUTUAL_FUND', 'LONG_TERM', 400.0, 125.00, 145.00, 8000.0, 'INR', ${t.now}, 'Mid-cap equity wealth creation', NULL)")

        // Earmarked Sinking Fund & Fixed Return Holdings
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (8, 13, 'TITAN', 'Titan Company Ltd', 'EQUITY', 'LONG_TERM', 10.0, 3200.0, 3450.0, 2500.0, 'INR', ${t.now}, 'Titan Watch Sinking Fund hedge', 5)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id, interest_rate, maturity_date, start_date, compounding_frequency, is_cumulative, face_value, payout_bank_account_id) VALUES (9, 12, 'SBI-1YR-FD', 'SBI 1-Year Term Deposit', 'FIXED_DEPOSIT', 'LONG_TERM', 1.0, 100000.0, 100000.0, 0.0, 'INR', ${t.now}, '7.1% p.a. quarterly compounded deposit', NULL, 7.1, ${t.inTwoHundredNinetyDays}, ${t.seventyFiveDaysAgo}, 'QUARTERLY', 1, 100000.0, 10)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id, interest_rate, maturity_date, start_date, compounding_frequency, is_cumulative, face_value, payout_bank_account_id) VALUES (10, 13, 'SGBNOV30', 'SGB 2030 Series I', 'BOND', 'LONG_TERM', 10.0, 6200.0, 7250.0, 10500.0, 'INR', ${t.now}, '2.5% semi-annual coupon gold bond', NULL, 2.5, ${t.inFourYears}, ${t.seventyFiveDaysAgo}, 'SEMI_ANNUAL', 0, 1000.0, 10)")
    }

    // ==========================================
    // 11. INVESTMENT TRADES & SWING TRADING LOGS
    // Exactly 3 Swing Trades (intent_tag = 'TRADING')
    // ==========================================
    private fun seedInvestmentTrades(db: SupportSQLiteDatabase, t: SeederTimeline) {
        // Swing Trade 1: TATASTEEL (Winner, Closed) - Gross +5000, Charges 101.89, Net +4898.11
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (1, 13, 'TATASTEEL', 'Tata Steel Ltd', 'EQUITY', 'BUY', 'TRADING', 500.0, 140.0, ${t.fortyFiveDaysAgo}, 150.0, ${t.twentyFiveDaysAgo}, 5000.0, 101.89, 4898.11, 'CLOSED', 'Flag breakout on daily chart', 25, NULL)"
        )

        // Swing Trade 2: PAYTM (Disciplined Loser, Closed) - Gross -2000, Charges 85.50, Net -2085.50
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (2, 13, 'PAYTM', 'One97 Communications Ltd', 'EQUITY', 'BUY', 'TRADING', 100.0, 420.0, ${t.thirtyFiveDaysAgo}, 400.0, ${t.fifteenDaysAgo}, -2000.0, 85.50, -2085.50, 'CLOSED', 'Support breakdown, disciplined cut', 27, NULL)"
        )

        // Swing Trade 3: SBIN (Open Swing) - Active trade tracking unrealized PnL
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (3, 13, 'SBIN', 'State Bank of India', 'EQUITY', 'BUY', 'TRADING', 100.0, 820.0, ${t.sevenDaysAgo}, 0.0, NULL, 0.0, 52.30, 0.0, 'OPEN', 'PSU bank earnings run-up setup', 29, NULL)"
        )

        // Delivery Order Book Execution Logs (intent_tag = 'LONG_TERM')
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (4, 13, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'BUY', 'LONG_TERM', 30.0, 2400.0, ${t.seventyDaysAgo}, 0.0, NULL, 0.0, 14.50, 0.0, 'CLOSED', 'Delivery tranche 1 Zerodha', 30, NULL)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (5, 14, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'BUY', 'LONG_TERM', 20.0, 2500.0, ${t.fortyDaysAgo}, 0.0, NULL, 0.0, 10.00, 0.0, 'CLOSED', 'Delivery tranche 2 Groww', 31, NULL)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (6, 13, 'TCS', 'Tata Consultancy Services', 'EQUITY', 'BUY', 'LONG_TERM', 15.0, 3850.0, ${t.seventyDaysAgo}, 0.0, NULL, 0.0, 11.20, 0.0, 'CLOSED', 'Delivery bluechip core', NULL, NULL)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (7, 13, 'INFY', 'Infosys Ltd', 'EQUITY', 'BUY', 'LONG_TERM', 40.0, 1540.25, ${t.sixtyDaysAgo}, 0.0, NULL, 0.0, 12.00, 0.0, 'CLOSED', 'Tech dip buy', NULL, NULL)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (8, 13, 'NIFTYBEES', 'Nippon India Nifty 50 ETF', 'ETF', 'BUY', 'LONG_TERM', 120.0, 235.50, ${t.seventyDaysAgo}, 0.0, NULL, 0.0, 5.50, 0.0, 'CLOSED', 'Index fund ETF allocation', NULL, NULL)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (9, 14, 'PARAG_PARIKH', 'Parag Parikh Flexi Cap Direct', 'MUTUAL_FUND', 'BUY', 'LONG_TERM', 850.0, 65.20, ${t.fortyDaysAgo}, 0.0, NULL, 0.0, 0.0, 0.0, 'CLOSED', 'Monthly SIP allotment', NULL, NULL)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (10, 14, 'HDFC_MIDCAP', 'HDFC Mid-Cap Opportunities Direct', 'MUTUAL_FUND', 'BUY', 'LONG_TERM', 400.0, 125.00, ${t.thirtyFiveDaysAgo}, 0.0, NULL, 0.0, 0.0, 0.0, 'CLOSED', 'Midcap mutual fund SIP', NULL, NULL)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (11, 13, 'TITAN', 'Titan Company Ltd', 'EQUITY', 'BUY', 'LONG_TERM', 10.0, 3200.0, ${t.thirtyDaysAgo}, 0.0, NULL, 0.0, 6.40, 0.0, 'CLOSED', 'Sinking fund hedge buy', 32, 5)"
        )
    }

    // ==========================================
    // 12. CORPORATE ACTIONS (Dividends, Splits, Bonus Shares, Rights)
    // ==========================================
    private fun seedCorporateActions(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (1, 1, 'DIVIDEND', ${t.twentyDaysAgo}, 1.0, 1.0, 10.0, 0.0, 37, 'Reliance Rs 10 per share final dividend')")
        db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (2, 3, 'STOCK_SPLIT', ${t.thirtyFiveDaysAgo}, 2.0, 1.0, 0.0, 15.0, NULL, 'TCS 1:2 Sub-division split')")
        db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (3, 1, 'BONUS_SHARES', ${t.fiftyEightDaysAgo}, 1.0, 1.0, 0.0, 15.0, NULL, 'Reliance 1:1 Bonus share allotment')")
        db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (4, 5, 'RIGHTS_ISSUE', ${t.thirtyDaysAgo}, 1.0, 1.0, 0.0, 10.0, NULL, 'Nifty ETF Rights subscription')")
    }

    // ==========================================
    // 13. DEBT & LOAN MANAGEMENT (Peer, Overdue, Settled, and Bank Loans)
    // ==========================================
    private fun seedDebtLoans(db: SupportSQLiteDatabase, t: SeederTimeline) {
        // Loan 1: Active peer loan (Rahul owes user Rs 10k remaining, on track)
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (1, 19, NULL, 'Rahul Sharma', 'LENT_TO_OTHER', 15000.0, 0.0, NULL, NULL, ${t.thirtyDaysAgo}, ${t.inTwentyFiveDays}, NULL, 'ACTIVE', 'Personal zero-interest loan for laptop repair')"
        )

        // Loan 2: Critical overdue peer loan (Priya owes user Rs 8k, overdue by 15 days)
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (2, 20, NULL, 'Priya Patel', 'LENT_TO_OTHER', 8000.0, 0.0, NULL, NULL, ${t.fortyFiveDaysAgo}, ${t.fifteenDaysAgo}, NULL, 'DEFAULTED', 'Urgent medical aid loan; overdue notice triggered')"
        )

        // Loan 3: Settled peer loan (Vikram paid off full Rs 25k)
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (3, 21, NULL, 'Vikram Singh', 'LENT_TO_OTHER', 25000.0, 0.0, NULL, NULL, ${t.seventyDaysAgo}, ${t.tenDaysAgo}, NULL, 'SETTLED', 'Emergency travel loan completely repaid')"
        )

        // Loan 4: User payable debt (User owes Amit Rs 12k for freelance development)
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (4, 25, NULL, 'Amit Verma', 'BORROWED_FROM_OTHER', 12000.0, 0.0, NULL, NULL, ${t.thirtyDaysAgo}, ${t.inTwelveDays}, NULL, 'ACTIVE', 'Pending design review milestone fee payable')"
        )

        // Loan 5: Institutional Collateralized Bank Loan (HDFC Car Loan linked to Asset 3)
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (5, 24, 3, 'HDFC Bank Ltd', 'FORMAL_LOAN', 500000.0, 8.75, 60, 5, ${t.seventyFiveDaysAgo}, ${t.inFourYears}, 13500.0, 'ACTIVE', 'Car purchase financing with 8.75% fixed interest')"
        )
    }

    // ==========================================
    // 14. FINANCIAL GOALS (Dedicated Savings Targets)
    // ==========================================
    private fun seedFinancialGoals(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL(
            "INSERT OR REPLACE INTO financial_goals (id, name, target_amount, saved_amount, target_date, envelope_id, is_completed, created_at) " +
                    "VALUES (1, 'Emergency 6-Month Safety Net', 150000.0, 50000.0, ${t.inNinetyDays}, 1, 0, ${t.seventyFiveDaysAgo})"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO financial_goals (id, name, target_amount, saved_amount, target_date, envelope_id, is_completed, created_at) " +
                    "VALUES (2, 'M4 MacBook Pro Upgrade Sinking Fund', 180000.0, 32000.0, ${t.inTwoHundredNinetyDays}, 5, 0, ${t.thirtyThreeDaysAgo})"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO financial_goals (id, name, target_amount, saved_amount, target_date, envelope_id, is_completed, created_at) " +
                    "VALUES (3, 'Vehicle Maintenance & Insurance Vault', 50000.0, 25000.0, ${t.inNinetyDays}, 7, 0, ${t.seventyFiveDaysAgo})"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO financial_goals (id, name, target_amount, saved_amount, target_date, envelope_id, is_completed, created_at) " +
                    "VALUES (4, 'Japan Spring Cherry Blossom Vacation', 150000.0, 150000.0, ${t.thirtyDaysAgo}, 6, 1, ${t.seventyFiveDaysAgo})"
        )
    }

    // ==========================================
    // 15. TRANSACTION BOOKMARKS (1-Tap Fast Logging Templates)
    // Exactly 14 bookmarks matching DatabaseSeederTest assertions
    // ==========================================
    private fun seedTransactionBookmarks(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (1, 'Groceries Haul', 3500.0, 'EXPENSE', 10, 33, 4, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Weekly supermarket grocery run', 0, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (2, 'Weekend Dining (5% GST Inclusive)', 2625.0, 'EXPENSE', 10, 34, 4, 1, 5.0, 'INCLUSIVE', 11, 0, 'Restaurant dinner with inclusive tax', 1, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (3, 'Hardware Purchase (18% GST Exclusive)', 50000.0, 'EXPENSE', 10, 41, 5, 1, 18.0, 'EXCLUSIVE', 8, 0, 'IT equipment with input tax credit', 2, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (4, 'Consulting Fee (10% TDS Withheld)', 50000.0, 'INCOME', 50, 10, NULL, 1, 10.0, 'INCLUSIVE', 9, 0, 'Freelance client invoice with TDS', 3, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (5, 'ATM Cash Withdrawal', 5000.0, 'TRANSFER', 10, 7, NULL, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Cash wallet top-up from ATM', 4, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (6, 'Credit Card Bill Settlement', 18450.50, 'TRANSFER', 10, 22, NULL, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Monthly ICICI Credit Card bill payment', 5, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (7, 'Mutual Fund SIP Allocation', 5000.0, 'TRANSFER', 10, 14, 6, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Monthly Groww SIP allotment', 6, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (8, 'Espresso Coffee & Snacks', 220.0, 'EXPENSE', 10, 35, 4, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Afternoon coffee break', 7, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (9, 'Automobile Fuel', 2500.0, 'EXPENSE', 22, 38, 3, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Vehicle fuel on ICICI Credit Card', 8, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (10, 'Broadband Internet', 1249.49, 'EXPENSE', 10, 37, 3, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Monthly optical fiber connection', 9, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (11, 'Peer Loan Lending (Rahul)', 5000.0, 'TRANSFER', 10, 19, NULL, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Friendly temporary loan disbursement', 10, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (12, 'Secondary Bank Reserve Transfer', 10000.0, 'TRANSFER', 10, 27, NULL, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Savings transfer to SBI bank account', 11, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (13, 'House Rent Direct Transfer', 24500.0, 'EXPENSE', 10, 36, 3, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Monthly apartment rental payment', 12, ${t.now})"
        )

        db.execSQL(
            "INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at) " +
                    "VALUES (14, 'Zerodha Stock Investment', 10000.0, 'TRANSFER', 10, 13, 6, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Direct equity portfolio top-up', 13, ${t.now})"
        )
    }

    // ==========================================
    // 16. SCHEDULED RECURRING TRANSACTIONS & BILLS
    // ==========================================
    private fun seedRecurringTransactions(db: SupportSQLiteDatabase, t: SeederTimeline) {
        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (1, 'TechCorp Monthly Salary', 95000.0, 46, 10, NULL, 'MONTHLY', 1, ${t.inFiveDays}, 1, 0, 1, 'Monthly salary deposit reminder', ${t.seventyFiveDaysAgo})"
        )

        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (2, 'Apartment House Rent', 24500.0, 10, 36, 3, 'MONTHLY', 1, ${t.inFiveDays}, 1, 0, 1, 'Monthly rent transfer to landlord', ${t.seventyFiveDaysAgo})"
        )

        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (3, 'HDFC Auto Loan EMI', 13500.0, 10, 24, 7, 'MONTHLY', 1, ${t.inFiveDays}, 1, 0, 1, 'Auto loan smart installment', ${t.seventyFiveDaysAgo})"
        )

        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (4, 'Parag Parikh Flexi Cap SIP', 5000.0, 10, 14, 6, 'MONTHLY', 1, ${t.inTwelveDays}, 1, 1, 1, 'Auto-post mutual fund investment', ${t.seventyFiveDaysAgo})"
        )

        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (5, 'Broadband Internet Bill', 1249.49, 10, 37, 3, 'MONTHLY', 1, ${t.inTwentyFiveDays}, 1, 0, 1, 'High-speed internet auto-pay', ${t.seventyFiveDaysAgo})"
        )

        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (6, 'Amazon ICICI Credit Card Bill', 18450.50, 10, 22, NULL, 'MONTHLY', 1, ${t.inFiveDays}, 1, 0, 1, 'Credit card bill due date reminder', ${t.seventyFiveDaysAgo})"
        )
    }

    // ==========================================
    // 17. ACCOUNT FISCAL YEAR SNAPSHOTS
    // ==========================================
    private fun seedAccountFiscalSnapshots(db: SupportSQLiteDatabase, t: SeederTimeline) {
        val fy2025Start = t.seventyFiveDaysAgo - 365 * t.oneDayMs
        val fy2025End = t.seventyFiveDaysAgo - t.oneDayMs

        db.execSQL("INSERT OR REPLACE INTO account_fiscal_snapshots (id, account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (1, 10, '2024-2025', $fy2025Start, $fy2025End, 0.0, 150000.0, 30000.0, 120000.0, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO account_fiscal_snapshots (id, account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (2, 7, '2024-2025', $fy2025Start, $fy2025End, 0.0, 8000.0, 3000.0, 5000.0, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO account_fiscal_snapshots (id, account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (3, 1, '2024-2025', $fy2025Start, $fy2025End, 0.0, 0.0, 610000.0, 610000.0, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO account_fiscal_snapshots (id, account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (4, 27, '2024-2025', $fy2025Start, $fy2025End, 0.0, 60000.0, 15000.0, 45000.0, 1, ${t.now})")
    }

    // ==========================================
    // 18. CUSTOM TAX TEMPLATES (Universal Multi-Jurisdiction Engine)
    // ==========================================
    private fun seedCustomTaxTemplates(db: SupportSQLiteDatabase, t: SeederTimeline) {
        val consultingSlabs =
            "[{\"upTo\":500000.0,\"rate\":0.0},{\"upTo\":1.7976931348623157E308,\"rate\":30.0}]"
        val quarterlyMilestones =
            "[{\"quarter\":\"Q1\",\"month\":6,\"day\":15,\"pct\":15.0},{\"quarter\":\"Q2\",\"month\":9,\"day\":15,\"pct\":45.0},{\"quarter\":\"Q3\",\"month\":12,\"day\":15,\"pct\":75.0},{\"quarter\":\"Q4\",\"month\":3,\"day\":15,\"pct\":100.0}]"
        db.execSQL(
            "INSERT OR REPLACE INTO tax_templates (id, display_name, country_code, currency_code, is_custom, is_default, fiscal_year_start_month, standard_deduction, income_tax_brackets_json, zero_tax_rebate_limit, cess_or_surtax_pct, equity_holding_period_days, other_asset_holding_period_days, stcg_rate, ltcg_rate, ltcg_annual_exemption, advance_tax_threshold, advance_tax_schedule_json, default_indirect_tax_rate, default_indirect_tax_mode, indirect_tax_name, default_withholding_rate, withholding_tax_name, created_at, updated_at) " +
                    "VALUES ('custom_consulting_30', 'Freelance 30% Flat + 4% Surcharge', 'IN', 'INR', 1, 0, 4, 50000.0, '$consultingSlabs', 500000.0, 4.0, 365, 730, 0.20, 0.125, 125000.0, 10000.0, '$quarterlyMilestones', 18.0, 'EXCLUSIVE', 'GST', 10.0, 'TDS', ${t.now}, ${t.now})"
        )
    }
}
