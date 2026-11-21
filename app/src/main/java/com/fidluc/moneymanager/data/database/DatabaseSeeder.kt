package com.fidluc.moneymanager.data.database

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Master Database Seeder providing realistic, comprehensive, and clean test data
 * covering ALL 18 Room entities across a continuous 3-month timeline (M-2, M-1, M-0).
 *
 * Invariants & Capabilities:
 * - Local-First Storage: All market prices and valuations are stored local values (never null).
 * - Strict Double-Entry Balance: Every Journal Entry balances (sum(Debits) == sum(Credits)).
 * - Full Tax Workflows: Complete Salary TDS withholding, Advance Tax payments, and Tax Settlement.
 * - Multi-Broker Portfolio Aggregation: Zerodha Brokerage Vault & Groww Brokerage Account aggregation.
 * - Swing & Delivery Trades: Accurate swing trade P&L tracking and delivery order book logs.
 * - Capitalized Physical Assets: Gold rule, laptop amortization, vehicle lifetime TCO maintenance.
 * - Virtual Budget Envelopes: Rules pipeline, spending deductions, rollover modes, and inter-bucket transfers.
 * - Comprehensive Edge Cases: Critical credit card utilization (>80%), overdue debt, voided entries,
 *   contra cash transfers, statement import batch logs, 1-tap bookmarks, and fiscal year snapshots.
 */
object DatabaseSeeder {

    fun seedDatabase(db: SupportSQLiteDatabase) {
        val now = System.currentTimeMillis()
        val oneDayMs = 86_400_000L

        // Continuous timeline milestones (75 days ago to present)
        val today = now
        val yesterday = now - oneDayMs
        val twoDaysAgo = now - 2 * oneDayMs
        val threeDaysAgo = now - 3 * oneDayMs
        val fourDaysAgo = now - 4 * oneDayMs
        val fiveDaysAgo = now - 5 * oneDayMs
        val sevenDaysAgo = now - 7 * oneDayMs
        val eightDaysAgo = now - 8 * oneDayMs
        val tenDaysAgo = now - 10 * oneDayMs
        val fifteenDaysAgo = now - 15 * oneDayMs
        val eighteenDaysAgo = now - 18 * oneDayMs
        val twentyDaysAgo = now - 20 * oneDayMs
        val twentyTwoDaysAgo = now - 22 * oneDayMs
        val twentyFiveDaysAgo = now - 25 * oneDayMs
        val twentyEightDaysAgo = now - 28 * oneDayMs
        val twentyNineDaysAgo = now - 29 * oneDayMs
        val thirtyDaysAgo = now - 30 * oneDayMs
        val thirtyThreeDaysAgo = now - 33 * oneDayMs
        val thirtyFiveDaysAgo = now - 35 * oneDayMs
        val fortyDaysAgo = now - 40 * oneDayMs
        val fortyFiveDaysAgo = now - 45 * oneDayMs
        val fiftyEightDaysAgo = now - 58 * oneDayMs
        val sixtyDaysAgo = now - 60 * oneDayMs
        val seventyDaysAgo = now - 70 * oneDayMs
        val seventyFiveDaysAgo = now - 75 * oneDayMs

        val inFiveDays = now + 5 * oneDayMs
        val inTwelveDays = now + 12 * oneDayMs
        val inTwentyFiveDays = now + 25 * oneDayMs
        val inNinetyDays = now + 90 * oneDayMs
        val inTwoHundredNinetyDays = now + 290 * oneDayMs
        val inFourYears = now + 1460 * oneDayMs

        db.beginTransaction()
        try {
            // ==========================================
            // 0. ENSURE PRODUCTION DEFAULTS EXIST (No Duplicates)
            // ==========================================
            val cursor = db.query("SELECT COUNT(*) FROM accounts WHERE id = 1")
            val defaultExists = cursor.moveToFirst() && cursor.getInt(0) > 0
            cursor.close()
            if (!defaultExists) {
                DefaultDataSeeder.injectProductionDefaults(db)
            }

            db.execSQL("DELETE FROM transaction_bookmarks")

            // Update default envelope 1 & 2 budgets and caps for realistic analytics
            db.execSQL("UPDATE envelopes SET target_monthly_budget = 20000.0, cap_amount = 500000.0, rollover_mode = 'ACCUMULATE', envelope_type = 'SAVINGS_GOAL', is_protected = 1 WHERE id = 1")
            db.execSQL("UPDATE envelopes SET target_monthly_budget = 10000.0, cap_amount = 100000.0, rollover_mode = 'ACCUMULATE', envelope_type = 'ASSET_RESERVE' WHERE id = 2")

            // ==========================================
            // 1. FINANCIAL ASSET & LIABILITY ACCOUNTS (IDs 10 to 27)
            // Note: Account 7 (Cash Wallet), 8 (Advance Tax), 9 (Tax Withholding), 10 (Bank), 11 (Income Tax) from DefaultDataSeeder.
            // ==========================================
            // Liquid Bank & Brokerage Accounts
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (10, 'HDFC Salary Bank', 'ASSET', 'BANK', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (27, 'SBI Savings Bank', 'ASSET', 'BANK', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (12, 'Term Deposit Vault', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (13, 'Zerodha Brokerage Vault', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (14, 'Groww Brokerage Account', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")

            // Capitalized Physical & Bullion Asset Accounts
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (15, '24K Gold Bullion Vault', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', $thirtyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (16, 'MacBook Pro M3 Hardware', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', $thirtyThreeDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (17, 'Honda City V Sedan', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (18, 'Commercial Office Unit', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (26, 'Titan Edge Watch Vault', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 1, $thirtyThreeDaysAgo, $now)")

            // Personal Lending Accounts Receivable (AR)
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (19, 'Receivable: Rahul Sharma', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', $fifteenDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (20, 'Receivable: Sneha Patel', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', $sevenDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (21, 'Receivable: Vikram Singh', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")

            // Liabilities & Credit Cards
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, billing_cycle_day, payment_due_day, created_at, updated_at) VALUES (22, 'Amazon ICICI Credit Card', 'LIABILITY', 'CREDIT_CARD', NULL, 1, 'INR', 100000.0, 15, 5, $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, billing_cycle_day, payment_due_day, created_at, updated_at) VALUES (23, 'OneCard Metal (High-Util)', 'LIABILITY', 'CREDIT_CARD', NULL, 1, 'INR', 50000.0, 20, 8, $fortyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (24, 'HDFC Auto Loan', 'LIABILITY', 'LOAN', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (25, 'Payable: Amit Verma', 'LIABILITY', 'PAYABLE', NULL, 1, 'INR', $thirtyDaysAgo, $now)")

            // ==========================================
            // 2. EXPENSE CATEGORIES & SUB-CATEGORIES (IDs 30 to 45)
            // Note: Parent 4 (Food), 5 (Housing & Utilities), 6 (Transportation) from DefaultDataSeeder.
            // ==========================================
            // Additional Parent Categories
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (30, 'Gadgets & Technology', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (31, 'Taxes & Sunk Fees', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (32, 'Investment Fees', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")

            // Nested Child Sub-Categories
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (33, 'Groceries', 'EXPENSE', 'EXPENSE_CATEGORY', 4, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (34, 'Dining Out', 'EXPENSE', 'EXPENSE_CATEGORY', 4, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (35, 'Coffee & Snacks', 'EXPENSE', 'EXPENSE_CATEGORY', 4, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (36, 'House Rent', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (37, 'Electricity & Internet', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (38, 'Fuel & Petrol', 'EXPENSE', 'EXPENSE_CATEGORY', 6, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (39, 'Asset Maintenance', 'EXPENSE', 'EXPENSE_CATEGORY', 6, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (40, 'Metro & Cab', 'EXPENSE', 'EXPENSE_CATEGORY', 6, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (41, 'Electronics Purchase', 'EXPENSE', 'EXPENSE_CATEGORY', 30, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (42, 'Hardware Depreciation', 'EXPENSE', 'EXPENSE_CATEGORY', 30, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (43, 'Making Charges & GST', 'EXPENSE', 'EXPENSE_CATEGORY', 31, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (44, 'Brokerage & STT', 'EXPENSE', 'EXPENSE_CATEGORY', 32, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (45, 'Realized Capital Loss', 'EXPENSE', 'EXPENSE_CATEGORY', 32, 1, 'INR', $seventyFiveDaysAgo, $now)")

            // ==========================================
            // 3. INCOME CATEGORIES (IDs 46 to 48)
            // Note: Parent 3 (Salary & Wages) from DefaultDataSeeder.
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, display_percentage, created_at, updated_at) VALUES (46, 'TechCorp Salary', 'INCOME', 'INCOME_CATEGORY', 3, 1, 'INR', 80.0, $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (47, 'Dividends Income', 'INCOME', 'INCOME_CATEGORY', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT OR REPLACE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (48, 'Realized Capital Gain', 'INCOME', 'INCOME_CATEGORY', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")

            // ==========================================
            // 4. STATEMENT IMPORT BATCHES
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES (1, 'HDFC_Statement_Jan2025.csv', 'HDFC Bank NetBanking', $fifteenDaysAgo, 2, 'SUCCESS', '{\"account\": \"HDFC Salary Bank\"}')")

            // ==========================================
            // 5. VIRTUAL BUDGET ENVELOPES (IDs 3 to 6)
            // Note: Envelopes 1 (Emergency Fund) and 2 (General Reserve) from DefaultDataSeeder.
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (3, 'Living Essentials', '#06423B', 'Shield', 35000.0, 60000.0, 'SWEEP_TO_POOL', 'SPENDING', 0, 3, 0, $seventyFiveDaysAgo)")
            db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (4, 'Groceries & Dining', '#10B981', 'Shopping', 18000.0, 25000.0, 'SWEEP_TO_POOL', 'SPENDING', 0, 4, 0, $seventyFiveDaysAgo)")
            db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (5, 'Gadgets Replacement', '#F59E0B', 'Laptop', 6000.0, 60000.0, 'ACCUMULATE', 'ASSET_RESERVE', 0, 5, 0, $seventyFiveDaysAgo)")
            db.execSQL("INSERT OR REPLACE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (6, 'Investment Vault', '#8B5CF6', 'TrendUp', 25000.0, 0.0, 'ACCUMULATE', 'SAVINGS_GOAL', 1, 6, 0, $seventyFiveDaysAgo)")

            // ==========================================
            // 6. AUTOMATED ENVELOPE ALLOCATION RULES
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (1, 46, 3, 'FIXED_AMOUNT', 15000.0, 1, NULL, 1)")
            db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (2, 46, 4, 'PERCENTAGE', 35.0, 2, NULL, 1)")
            db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (3, 46, 1, 'PERCENTAGE', 25.0, 3, 6, 1)")
            db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (4, 46, 6, 'PERCENTAGE', 20.0, 4, NULL, 1)")
            db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (5, 46, 5, 'PERCENTAGE', 20.0, 5, NULL, 1)")
            db.execSQL("INSERT OR REPLACE INTO envelope_rules (id, income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (6, 47, 6, 'PERCENTAGE', 100.0, 1, NULL, 1)")

            // ==========================================
            // 7. ENVELOPE TRANSACTION LEDGER
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (1, 1, 30000.0, $seventyFiveDaysAgo, 'Initial emergency reserve')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (2, 2, 10000.0, $seventyFiveDaysAgo, 'Initial tax reserve')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (3, 3, 20000.0, $seventyFiveDaysAgo, 'Living essentials pool')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (4, 4, 12000.0, $seventyFiveDaysAgo, 'Groceries budget')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (5, 5, 8000.0, $seventyFiveDaysAgo, 'Gadgets sinking fund')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (6, 6, 20000.0, $seventyFiveDaysAgo, 'Investment allocation')")

            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (7, 3, 15000.0, $seventyDaysAgo, 'Salary auto-split: Fixed')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (8, 4, 28000.0, $seventyDaysAgo, 'Salary auto-split: 35%')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (9, 1, 20000.0, $seventyDaysAgo, 'Salary auto-split: 25%')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (10, 6, 16000.0, $seventyDaysAgo, 'Salary auto-split: 20%')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (11, 5, 16000.0, $seventyDaysAgo, 'Salary auto-split: 20%')")

            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (12, 3, -24500.0, $sixtyDaysAgo, 'House rent payment')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (13, 4, -3450.75, $fiftyEightDaysAgo, 'Supermarket groceries haul')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (14, 4, -2800.0, $thirtyDaysAgo, 'Monthly rollover sweep')")

            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, transfer_to_envelope_id, amount, timestamp, notes) VALUES (15, 4, 5, -2000.0, $twentyDaysAgo, 'Inter-envelope transfer')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, transfer_to_envelope_id, amount, timestamp, notes) VALUES (16, 5, 4, 2000.0, $twentyDaysAgo, 'Inter-envelope received')")

            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (17, 6, 350.0, $twentyDaysAgo, 'Stock dividend reinvestment')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (18, 4, -185.50, $threeDaysAgo, 'Espresso coffee')")
            db.execSQL("INSERT OR REPLACE INTO envelope_transactions (id, envelope_id, amount, timestamp, notes) VALUES (19, 3, -1249.49, $twoDaysAgo, 'Broadband fiber bill')")

            // ==========================================
            // 8. CAPITALIZED PHYSICAL & BULLION ASSETS
            // ==========================================
            // Asset 1: 24K Gold Bullion (The Gold Rule: Sunk charges separated, zero depreciation)
            db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (1, 15, '24K Gold Bullion (10g)', 'GOLD', $thirtyFiveDaysAgo, 68500.0, 4250.0, 68500.0, 0, 'NONE', 10.0, 'GRAMS', 6850.0, 7650.0, '24K', 'ACTIVE', NULL, 1, 'Tanishq 24K pure minted bar', 0.0, 0.0)")

            // Asset 2: MacBook Pro M3 (Hardware capitalized with monthly amortization schedule)
            db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (2, 16, 'MacBook Pro M3 (16-inch)', 'ELECTRONICS', $thirtyThreeDaysAgo, 120000.0, 4800.0, 30000.0, 36, 'STRAIGHT_LINE', 1.0, 'UNITS', 120000.0, 105000.0, '', 'ACTIVE', 5, 1, 'Primary development laptop', 0.0, 0.0)")

            // Asset 3: Honda City Sedan (Vehicle asset with ongoing TCO maintenance tracking)
            db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (3, 17, 'Honda City V Sedan', 'VEHICLE', $seventyFiveDaysAgo, 825000.0, 42000.0, 350000.0, 84, 'STRAIGHT_LINE', 1.0, 'UNITS', 825000.0, 750000.0, '', 'ACTIVE', 3, 1, 'Primary family vehicle', 0.0, 0.0)")

            // Asset 4: Commercial Office Property (High-valuation property asset)
            db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (4, 18, 'Commercial Office Unit', 'REAL_ESTATE', $seventyFiveDaysAgo, 1250000.0, 85000.0, 1000000.0, 240, 'STRAIGHT_LINE', 1.0, 'UNITS', 1250000.0, 1320000.0, '', 'ACTIVE', NULL, 1, 'Commercial office space', 0.0, 0.0)")

            // Asset 5: Titan Edge Ceramic Watch (Sinking Fund SIP Hedging Engine @ 12% CAGR, 6% opportunity cost)
            db.execSQL("INSERT OR REPLACE INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes, expected_return_rate, opportunity_cost_rate) VALUES (5, 26, 'Titan Edge Ceramic Watch', 'OTHER', $thirtyThreeDaysAgo, 48000.0, 0.0, 0.0, 48, 'SINKING_FUND', 1.0, 'UNITS', 48000.0, 48000.0, '', 'ACTIVE', 5, 1, 'Luxury timepiece with Sinking Fund equity hedge', 12.0, 6.0)")

            // ==========================================
            // 9. SHARES & INVESTMENTS (Multi-Broker Aggregated Holdings)
            // Multi-Broker: Zerodha (ID 13) + Groww (ID 14)
            // ==========================================
            // Zerodha Brokerage Vault (ID 13)
            db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (1, 13, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 30.0, 2400.0, 2850.0, 13500.0, 'INR', $now, 'Core energy bluechip holding', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (2, 14, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 20.0, 2500.0, 2850.0, 7000.0, 'INR', $now, 'Groww long-term equity allocation', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (3, 13, 'TCS', 'Tata Consultancy Services', 'EQUITY', 'LONG_TERM', 15.0, 3850.0, 4120.0, 4050.0, 'INR', $now, 'IT sector dividend champion', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (4, 13, 'INFY', 'Infosys Ltd', 'EQUITY', 'LONG_TERM', 40.0, 1540.25, 1465.0, -3010.0, 'INR', $now, 'Dip accumulation in Zerodha', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (5, 13, 'NIFTYBEES', 'Nippon India Nifty 50 ETF', 'ETF', 'LONG_TERM', 120.0, 235.50, 262.25, 3210.0, 'INR', $now, 'Core retirement index holding', NULL)")

            // Groww Brokerage Account (ID 14)
            db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (6, 14, 'PARAG_PARIKH', 'Parag Parikh Flexi Cap Direct', 'MUTUAL_FUND', 'LONG_TERM', 850.0, 65.20, 78.45, 11262.50, 'INR', $now, 'Monthly SIP Flexi Cap Fund', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (7, 14, 'HDFC_MIDCAP', 'HDFC Mid-Cap Opportunities Direct', 'MUTUAL_FUND', 'LONG_TERM', 400.0, 125.00, 145.00, 8000.0, 'INR', $now, 'Mid-cap equity wealth creation', NULL)")

            // Earmarked Sinking Fund & Fixed Return Holdings
            db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (8, 13, 'TITAN', 'Titan Company Ltd', 'EQUITY', 'LONG_TERM', 10.0, 3200.0, 3450.0, 2500.0, 'INR', $now, 'Titan Watch Sinking Fund hedge', 5)")
            db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id, interest_rate, maturity_date, start_date, compounding_frequency, is_cumulative, face_value, payout_bank_account_id) VALUES (9, 12, 'SBI-1YR-FD', 'SBI 1-Year Term Deposit', 'FIXED_DEPOSIT', 'LONG_TERM', 1.0, 100000.0, 100000.0, 0.0, 'INR', $now, '7.1% p.a. quarterly compounded deposit', NULL, 7.1, $inTwoHundredNinetyDays, $seventyFiveDaysAgo, 'QUARTERLY', 1, 100000.0, 10)")
            db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id, interest_rate, maturity_date, start_date, compounding_frequency, is_cumulative, face_value, payout_bank_account_id) VALUES (10, 13, 'SGBNOV30', 'SGB 2030 Series I', 'BOND', 'LONG_TERM', 10.0, 6200.0, 7250.0, 10500.0, 'INR', $now, '2.5% semi-annual coupon gold bond', NULL, 2.5, $inFourYears, $seventyFiveDaysAgo, 'SEMI_ANNUAL', 0, 1000.0, 10)")

            // ==========================================
            // 10. BALANCED DOUBLE-ENTRY LEDGER TRANSACTIONS (30 Transactions)
            // Strict Invariant: sum(Debits) == sum(Credits) for every Journal ID
            // Covers Salary TDS (Account 9), Advance Tax (Account 8), Tax Settlement (Account 50),
            // ATM Contra Transfer, High CC Spend, Voided entries, and CSV batch imports.
            // ==========================================

            // Tx 1: Opening Balances Migration (75d ago) - Total Equity Seed = ₹6,10,000.00
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (1, $seventyFiveDaysAgo, 'Opening Balances Migration', 'INIT-01', 'MANUAL', 0, $seventyFiveDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 1")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 10, 120000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 27, 45000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 7, 5000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 12, 100000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 13, 190000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 14, 150000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 1, 610000.0, 'CREDIT')") // Opening Balances Equity

            // Tx 2: TechCorp Monthly Salary Credit M-2 (70d ago) with TDS Tax Withholding (Account 9)
            // Gross Salary = ₹95,000. TDS = ₹15,000, Net Bank = ₹80,000.
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (2, $seventyDaysAgo, 'Salary - TechCorp (M-2 with TDS)', 'SAL-M2', 'MANUAL', 0, $seventyDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 2")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (2, 10, 80000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (2, 9, 15000.0, 'DEBIT')") // Tax Withholding / Receivable
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (2, 46, 95000.0, 'CREDIT')")

            // Tx 3: Monthly House Rent (60d ago)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (3, $sixtyDaysAgo, 'House Rent M-2', 'RENT-01', 'MANUAL', 0, $sixtyDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 3")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (3, 36, 24500.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (3, 10, 24500.0, 'CREDIT')")

            // Tx 4: Supermarket Groceries from Cash (58d ago - with paise/cents)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (4, $fiftyEightDaysAgo, 'Supermarket Groceries', 'GROC-01', 'MANUAL', 0, $fiftyEightDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 4")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (4, 33, 3450.75, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (4, 7, 3450.75, 'CREDIT')")

            // Tx 5: Short-Term Loan to Vikram Singh (45d ago)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (5, $fortyFiveDaysAgo, 'Personal Loan to Vikram', 'LEND-01', 'MANUAL', 0, $fortyFiveDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 5")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (5, 21, 15000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (5, 10, 15000.0, 'CREDIT')")

            // Tx 6: Quarterly Advance / Estimated Tax Payment (40d ago)
            // Challan 280 Advance Tax paid from Bank to Account 8 (Advance / Estimated Tax)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (6, $fortyDaysAgo, 'Quarterly Advance Tax Payment Q3', 'ADV-TAX-01', 'MANUAL', 0, $fortyDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 6")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (6, 8, 20000.0, 'DEBIT')") // Advance / Estimated Tax Asset
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (6, 10, 20000.0, 'CREDIT')")

            // Tx 7: The Gold Rule: 24K Gold Purchase (35d ago - Base bullion debited to Asset, Sunk charges to Expense)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, tax_amount, frictional_cost, linked_asset_id, created_at) VALUES (7, $thirtyFiveDaysAgo, 'Tanishq 24K Gold 10g', 'GOLD-01', 'MANUAL', 0, 1250.0, 3000.0, 1, $thirtyFiveDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 7")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (7, 15, 68500.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (7, 43, 4250.0, 'DEBIT')") // Making Charges & GST
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (7, 10, 72750.0, 'CREDIT')")

            // Tx 8: MacBook Pro Hardware Capitalization (33d ago)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, frictional_cost, linked_asset_id, created_at) VALUES (8, $thirtyThreeDaysAgo, 'Apple Store MacBook Pro M3', 'MAC-01', 'MANUAL', 0, 4800.0, 2, $thirtyThreeDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 8")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (8, 16, 120000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (8, 41, 4800.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (8, 10, 124800.0, 'CREDIT')")

            // Tx 9: TechCorp Monthly Salary Credit M-1 (30d ago) with TDS Tax Withholding (Account 9)
            // Gross Salary = ₹95,000. TDS = ₹15,000, Net Bank = ₹80,000.
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (9, $thirtyDaysAgo, 'Salary - TechCorp (M-1 with TDS)', 'SAL-M1', 'MANUAL', 0, $thirtyDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 9")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (9, 10, 80000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (9, 9, 15000.0, 'DEBIT')") // Tax Withholding / Receivable
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (9, 46, 95000.0, 'CREDIT')")

            // Tx 10: Annual Income Tax Assessment & Settlement (29d ago)
            // Recognizes Income Tax Expense (Account 11) of ₹35,000 by setting off TDS (₹15,000) and Advance Tax (₹20,000)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (10, $twentyNineDaysAgo, 'Income Tax Assessment & Settlement', 'TAX-SETTLE', 'MANUAL', 0, $twentyNineDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 10")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (10, 11, 35000.0, 'DEBIT')") // Income Tax Expense
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (10, 9, 15000.0, 'CREDIT')") // Offset TDS Receivable
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (10, 8, 20000.0, 'CREDIT')") // Offset Advance Tax Asset

            // Tx 11: Vikram Singh Repays Personal Loan (28d ago - Debt Settled)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (11, $twentyEightDaysAgo, 'Vikram Loan Repayment', 'REPAY-01', 'MANUAL', 0, $twentyEightDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 11")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (11, 10, 15000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (11, 21, 15000.0, 'CREDIT')")

            // Tx 12: Honda City Scheduled Service (25d ago - Linked to Asset 3 for Lifetime TCO)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (12, $twentyFiveDaysAgo, 'Honda City Service & Oil', 'SRV-01', 'MANUAL', 0, 3, $twentyFiveDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 12")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (12, 39, 8200.50, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (12, 10, 8200.50, 'CREDIT')")

            // Tx 13: ATM Cash Withdrawal (22d ago - Contra Bank to Cash Wallet Transfer)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (13, $twentyTwoDaysAgo, 'ATM Cash Withdrawal', 'ATM-01', 'MANUAL', 0, $twentyTwoDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 13")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (13, 7, 10000.0, 'DEBIT')") // Cash Wallet
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (13, 10, 10000.0, 'CREDIT')") // Bank Account

            // Tx 14: Interim Cash Dividend from Reliance (20d ago)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (14, $twentyDaysAgo, 'Reliance Dividend Credit', 'DIV-01', 'MANUAL', 0, $twentyDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 14")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (14, 10, 350.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (14, 47, 350.0, 'CREDIT')")

            // Tx 15: Swing Trade Buy TATASTEEL (18d ago)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (15, $eighteenDaysAgo, 'Buy 200 TATASTEEL @ 140', 'TRD-BUY-01', 'MANUAL', 0, $eighteenDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 15")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (15, 13, 28000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (15, 44, 24.20, 'DEBIT')") // Brokerage & STT
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (15, 10, 28024.20, 'CREDIT')")

            // Tx 16: Amazon ICICI Credit Card Purchases (15d ago - Normal 18.5% utilization)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (16, $fifteenDaysAgo, 'Amazon Shopping', 'CC-AMZN', 'MANUAL', 0, $fifteenDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 16")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (16, 33, 3450.50, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (16, 41, 15000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (16, 22, 18450.50, 'CREDIT')")

            // Tx 17: MacBook Depreciation Period 1 Execution (30d ago)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (17, $thirtyDaysAgo, 'Depreciation: MacBook M3', 'DEP-MAC', 'DEPRECIATION', 0, 2, $thirtyDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 17")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (17, 42, 2500.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (17, 16, 2500.0, 'CREDIT')")

            // Tx 18: Honda City Depreciation Period 1 Execution (30d ago)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (18, $thirtyDaysAgo, 'Depreciation: Honda City', 'DEP-CAR', 'DEPRECIATION', 0, 3, $thirtyDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 18")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (18, 42, 5654.76, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (18, 17, 5654.76, 'CREDIT')")

            // Tx 19: OneCard Metal High-Spend (10d ago - Triggers >80% Critical Credit Alert: 42,800 on 50,000 limit)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (19, $tenDaysAgo, 'OneCard Gadget Outlay', 'CC-ONE', 'MANUAL', 0, $tenDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 19")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (19, 41, 42800.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (19, 23, 42800.0, 'CREDIT')")

            // Tx 20: MacBook Battery Service TCO (8d ago - Linked to Asset 2)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (20, $eightDaysAgo, 'MacBook Battery Service', 'SRV-MAC', 'MANUAL', 0, 2, $eightDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 20")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (20, 39, 3500.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (20, 10, 3500.0, 'CREDIT')")

            // Tx 21: Personal Loan to Sneha (7d ago - Due 2d ago -> OVERDUE status)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (21, $sevenDaysAgo, 'Personal Loan to Sneha', 'LEND-02', 'MANUAL', 0, $sevenDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 21")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (21, 20, 6000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (21, 10, 6000.0, 'CREDIT')")

            // Tx 22: Close Swing Trade TATASTEEL with Profit (5d ago)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (22, $fiveDaysAgo, 'Sell 200 TATASTEEL @ 165', 'TRD-CLS-01', 'MANUAL', 0, $fiveDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 22")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (22, 10, 32922.31, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (22, 44, 77.69, 'DEBIT')") // Brokerage & STT
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (22, 13, 28000.0, 'CREDIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (22, 48, 5000.0, 'CREDIT')") // Realized Capital Gain

            // Tx 23: Voided Duplicate Restaurant Transaction (4d ago - Demonstrates strikethrough in ledger)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (23, $fourDaysAgo, 'Duplicate Restaurant Bill (Voided)', 'VOID-01', 'MANUAL', 1, $fourDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 23")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (23, 34, 1450.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (23, 10, 1450.0, 'CREDIT')")

            // Tx 24: Espresso Coffee (3d ago)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (24, $threeDaysAgo, 'Espresso Coffee', 'CAFE-01', 'MANUAL', 0, $threeDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 24")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (24, 35, 185.50, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (24, 10, 185.50, 'CREDIT')")

            // Tx 25: Broadband Fiber Bill (2d ago)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (25, $twoDaysAgo, 'Broadband Fiber Bill', 'UTIL-01', 'MANUAL', 0, $twoDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 25")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (25, 37, 1249.49, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (25, 10, 1249.49, 'CREDIT')")

            // Tx 26: Metro Train Ticket (yesterday)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (26, $yesterday, 'Metro Train Ticket', 'METRO-01', 'MANUAL', 0, $yesterday)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 26")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (26, 40, 48.25, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (26, 10, 48.25, 'CREDIT')")

            // Tx 27: Chai Tea UPI (today)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (27, $today, 'Chai Tea UPI', 'UPI-CHAI', 'MANUAL', 0, $today)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 27")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (27, 35, 12.50, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (27, 7, 12.50, 'CREDIT')")

            // Tx 28: Cloud Storage Sub (today)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (28, $today, 'Cloud Storage Sub', 'SUB-01', 'MANUAL', 0, $today)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 28")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (28, 37, 99.99, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (28, 10, 99.99, 'CREDIT')")

            // Tx 29 & 30: Statement Batch Import Records (15d ago - Linked to import_batches id 1)
            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, import_batch_id, created_at) VALUES (29, $fifteenDaysAgo, 'HDFC NetBanking: Cafe Dine', 'IMP-01', 'IMPORT', 0, 1, $fifteenDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 29")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (29, 34, 850.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (29, 10, 850.0, 'CREDIT')")

            db.execSQL("INSERT OR REPLACE INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, import_batch_id, created_at) VALUES (30, $fifteenDaysAgo, 'HDFC NetBanking: Shell Fuel', 'IMP-02', 'IMPORT', 0, 1, $fifteenDaysAgo)")
            db.execSQL("DELETE FROM ledger_entries WHERE journal_id = 30")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (30, 38, 2000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (30, 10, 2000.0, 'CREDIT')")

            // ==========================================
            // 11. DEPRECIATION SCHEDULES
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (1, 2, 1, $thirtyDaysAgo, 2500.0, 2500.0, 117500.0, 1, 17)")
            db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (2, 2, 2, $fiveDaysAgo, 2500.0, 5000.0, 115000.0, 0, NULL)")
            db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (3, 2, 3, $inTwentyFiveDays, 2500.0, 7500.0, 112500.0, 0, NULL)")
            db.execSQL("INSERT OR REPLACE INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (4, 3, 1, $thirtyDaysAgo, 5654.76, 5654.76, 819345.24, 1, 18)")

            // ==========================================
            // 12. CORPORATE ACTIONS & TRADES
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (1, 1, 'DIVIDEND', $twentyDaysAgo, 1.0, 1.0, 350.0, 0.0, 14, 'Reliance interim dividend')")
            db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (2, 3, 'STOCK_SPLIT', $fortyDaysAgo, 2.0, 1.0, 0.0, 15.0, NULL, '1:2 TCS Stock Split execution')")
            db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (3, 1, 'BONUS_SHARES', $fiftyEightDaysAgo, 1.0, 1.0, 0.0, 15.0, NULL, '1:1 Reliance Bonus Shares allotment')")

            // Swing Trades (Exactly 3 with intent_tag = 'TRADING')
            db.execSQL("INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes, sinking_fund_asset_id) VALUES (1, 13, 'TATASTEEL', 'Tata Steel Ltd', 'EQUITY', 'TRADING', 'SWING', $eighteenDaysAgo, $fiveDaysAgo, 200.0, 140.0, 165.0, 40.0, 33.0, 4.20, 1.82, 7.53, 15.34, 101.89, 5000.0, 4898.11, 'CLOSED', 22, 'Metal index swing breakout', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes, sinking_fund_asset_id) VALUES (2, 13, 'PAYTM', 'One97 Communications', 'EQUITY', 'TRADING', 'SWING', $thirtyFiveDaysAgo, $twentyDaysAgo, 50.0, 420.0, 380.0, 40.0, 19.0, 3.15, 1.05, 7.30, 15.00, 85.50, -2000.0, -2085.50, 'CLOSED', NULL, 'Stop-loss triggered', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes, sinking_fund_asset_id) VALUES (3, 13, 'SBIN', 'State Bank of India', 'EQUITY', 'TRADING', 'SWING', $fiveDaysAgo, NULL, 50.0, 820.0, 0.0, 20.0, 0.0, 6.15, 1.35, 3.85, 0.0, 31.35, 0.0, 0.0, 'OPEN', NULL, 'Open swing position', NULL)")

            // Delivery Order Book Execution Logs (LONG_TERM trades >= 6)
            db.execSQL("INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes, sinking_fund_asset_id) VALUES (4, 13, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 'BUY', $seventyFiveDaysAgo, NULL, 30.0, 2400.0, 0.0, 20.0, 72.0, 10.80, 2.48, 4.05, 0.0, 109.33, 0.0, 0.0, 'CLOSED', NULL, 'Zerodha delivery accumulation', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes, sinking_fund_asset_id) VALUES (5, 14, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 'BUY', $sixtyDaysAgo, NULL, 20.0, 2500.0, 0.0, 20.0, 50.0, 7.50, 1.72, 3.91, 0.0, 83.13, 0.0, 0.0, 'CLOSED', NULL, 'Groww delivery accumulation', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes, sinking_fund_asset_id) VALUES (6, 13, 'TCS', 'Tata Consultancy Services', 'EQUITY', 'LONG_TERM', 'BUY', $seventyFiveDaysAgo, NULL, 15.0, 3850.0, 0.0, 20.0, 57.75, 8.66, 1.99, 4.08, 0.0, 92.48, 0.0, 0.0, 'CLOSED', NULL, 'Bluechip dividend builder', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes, sinking_fund_asset_id) VALUES (7, 13, 'INFY', 'Infosys Ltd', 'EQUITY', 'LONG_TERM', 'BUY', $fortyFiveDaysAgo, NULL, 40.0, 1540.25, 0.0, 20.0, 61.61, 9.24, 2.12, 4.13, 0.0, 97.10, 0.0, 0.0, 'CLOSED', NULL, 'Tech allocation dip purchase', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes, sinking_fund_asset_id) VALUES (8, 14, 'PARAG_PARIKH', 'Parag Parikh Flexi Cap Direct', 'MUTUAL_FUND', 'LONG_TERM', 'BUY', $seventyFiveDaysAgo, NULL, 850.0, 65.20, 0.0, 0.0, 0.0, 2.77, 0.0, 0.0, 0.0, 2.77, 0.0, 0.0, 'CLOSED', NULL, 'Monthly SIP allocation', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes, sinking_fund_asset_id) VALUES (9, 14, 'HDFC_MIDCAP', 'HDFC Mid-Cap Opportunities Direct', 'MUTUAL_FUND', 'LONG_TERM', 'BUY', $seventyDaysAgo, NULL, 400.0, 125.00, 0.0, 0.0, 0.0, 2.50, 0.0, 0.0, 0.0, 2.50, 0.0, 0.0, 'CLOSED', NULL, 'Mid-cap SIP allocation', NULL)")
            db.execSQL("INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes, sinking_fund_asset_id) VALUES (10, 13, 'TITAN', 'Titan Company Ltd', 'EQUITY', 'LONG_TERM', 'BUY', $thirtyDaysAgo, NULL, 10.0, 3200.0, 0.0, 20.0, 32.0, 4.80, 1.10, 3.80, 0.0, 61.70, 0.0, 0.0, 'CLOSED', NULL, 'Sinking Fund replacement buy', 5)")

            // ==========================================
            // 13. DEBT & LOANS (Lent AR & Borrowed AP)
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO debt_loans (id, account_id, counterparty_name, debt_type, principal_amount, interest_rate, start_date, due_date, status, notes) VALUES (1, 19, 'Rahul Sharma', 'LENT_TO_OTHER', 5000.0, 0.0, $fifteenDaysAgo, $inFiveDays, 'ACTIVE', 'Personal loan for travel')")
            db.execSQL("INSERT OR REPLACE INTO debt_loans (id, account_id, counterparty_name, debt_type, principal_amount, interest_rate, start_date, due_date, status, notes) VALUES (2, 20, 'Sneha Patel', 'LENT_TO_OTHER', 6000.0, 0.0, $sevenDaysAgo, $twoDaysAgo, 'ACTIVE', 'Short-term loan (Overdue)')")
            db.execSQL("INSERT OR REPLACE INTO debt_loans (id, account_id, counterparty_name, debt_type, principal_amount, interest_rate, start_date, due_date, status, notes) VALUES (3, 21, 'Vikram Singh', 'LENT_TO_OTHER', 15000.0, 0.0, $fortyFiveDaysAgo, $twentyEightDaysAgo, 'SETTLED', 'Fully repaid on time')")
            db.execSQL("INSERT OR REPLACE INTO debt_loans (id, account_id, counterparty_name, debt_type, principal_amount, interest_rate, start_date, due_date, status, notes) VALUES (4, 25, 'Amit Verma', 'BORROWED_FROM_OTHER', 10000.0, 0.0, $thirtyDaysAgo, $inTwelveDays, 'ACTIVE', 'Borrowing for electronics')")

            // ==========================================
            // 14. FINANCIAL GOALS
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO financial_goals (id, name, target_amount, saved_amount, target_date, envelope_id, icon_name, color_hex, is_completed, notes, created_at) VALUES (1, 'Emergency Safety Net', 100000.0, 50000.0, $inNinetyDays, 1, 'flag', '#10B981', 0, '6 months basic living expenses', $seventyFiveDaysAgo)")
            db.execSQL("INSERT OR REPLACE INTO financial_goals (id, name, target_amount, saved_amount, target_date, envelope_id, icon_name, color_hex, is_completed, notes, created_at) VALUES (2, 'Gadget Upgrade Sinking Fund', 60000.0, 26000.0, $inTwoHundredNinetyDays, 5, 'devices', '#F59E0B', 0, 'MacBook replacement sinking fund', $seventyFiveDaysAgo)")

            // ==========================================
            // 15. 1-TAP TRANSACTION BOOKMARKS & TAX BLUEPRINTS
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (1, 'Espresso Coffee', 185.50, 'EXPENSE', 7, 35, 4, 0, 0.0, 'EXCLUSIVE', NULL, '1-tap artisan coffee log', 0, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (2, 'Metro Commute', 48.25, 'EXPENSE', 10, 40, 3, 0, 0.0, 'EXCLUSIVE', NULL, '1-tap metro pass', 1, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (3, 'Hardware & Gadgets (18% GST)', 50000.0, 'EXPENSE', 10, 41, 5, 1, 18.0, 'EXCLUSIVE', 8, 'Electronics purchase with 18% GST input split', 2, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (4, 'Weekend Dining (5% GST Incl)', 2625.0, 'EXPENSE', 10, 34, 4, 1, 5.0, 'INCLUSIVE', 11, 'Restaurant bill with inclusive 5% restaurant GST', 3, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (5, 'TechCorp Salary Paycheck', 95000.0, 'INCOME', 46, 10, 3, 0, 0.0, 'EXCLUSIVE', NULL, 'Monthly corporate salary credit', 4, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (6, 'Consulting Fee (10% TDS Withheld)', 50000.0, 'INCOME', 46, 10, 3, 1, 10.0, 'INCLUSIVE', 9, 'Professional fee with 10% TDS withheld at source', 5, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (7, 'ATM Cash Withdrawal', 10000.0, 'TRANSFER', 10, 7, NULL, 0, 0.0, 'EXCLUSIVE', NULL, 'Contra cash withdrawal from ATM', 6, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (8, 'Monthly Reserve Sweep', 15000.0, 'TRANSFER', 10, 27, 2, 0, 0.0, 'EXCLUSIVE', NULL, 'Monthly savings sweep to SBI reserve', 7, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (9, 'Advance Tax Prepayment', 25000.0, 'TRANSFER', 10, 8, 2, 0, 0.0, 'EXCLUSIVE', NULL, 'Quarterly estimated tax prepayment to IT Dept', 8, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (10, 'Credit Card Bill Settlement', 18450.50, 'TRANSFER', 10, 22, NULL, 0, 0.0, 'EXCLUSIVE', NULL, 'Monthly ICICI credit card statement settlement', 9, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (11, 'Mutual Fund SIP Allocation', 5000.0, 'TRANSFER', 10, 14, 6, 0, 0.0, 'EXCLUSIVE', NULL, 'Monthly SIP transfer to Groww flexi cap fund', 10, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (12, 'Supermarket Grocery Haul', 3500.0, 'EXPENSE', 10, 33, 4, 0, 0.0, 'EXCLUSIVE', NULL, 'Weekly supermarket pantry haul', 11, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (13, 'Vehicle Petrol Refuel', 2000.0, 'EXPENSE', 10, 38, 3, 0, 0.0, 'EXCLUSIVE', NULL, 'Full tank petrol for Honda City', 12, $now)")
            db.execSQL("INSERT OR REPLACE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, notes, order_index, created_at) VALUES (14, 'Freelance Retainer (10% TDS Withheld)', 25000.0, 'INCOME', 46, 10, 3, 1, 10.0, 'INCLUSIVE', 9, 'Bi-weekly freelance design retainer', 13, $now)")

            // ==========================================
            // 16. SCHEDULED RECURRING TASKS & REMINDERS
            // ==========================================
            db.execSQL("INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, interval, next_due_date, auto_post, is_reminder_enabled, is_active, created_at) VALUES (1, 'Monthly Salary Credit', 95000.0, 46, 10, 3, 'MONTHLY', 1, $inTwelveDays, 1, 1, 1, $seventyFiveDaysAgo)")
            db.execSQL("INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, interval, next_due_date, auto_post, is_reminder_enabled, is_active, created_at) VALUES (2, 'Broadband Fiber Bill', 1249.49, 10, 37, 3, 'MONTHLY', 1, $inTwelveDays, 0, 1, 1, $seventyFiveDaysAgo)")
            db.execSQL("INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, interval, next_due_date, auto_post, is_reminder_enabled, is_active, created_at) VALUES (3, 'Parag Parikh Monthly SIP', 5000.0, 10, 14, 6, 'MONTHLY', 1, $inTwentyFiveDays, 1, 1, 1, $seventyFiveDaysAgo)")
            db.execSQL("INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, interval, next_due_date, auto_post, is_reminder_enabled, is_active, created_at) VALUES (4, 'House Rent Payment', 24500.0, 10, 36, 3, 'MONTHLY', 1, $inFiveDays, 0, 1, 1, $seventyFiveDaysAgo)")

            // ==========================================
            // 17. FTS5 VIRTUAL FULL-TEXT SEARCH SYNCHRONIZATION
            // ==========================================
            db.execSQL("DELETE FROM transactions_fts")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (1, 'Opening Balances Migration', 'INIT-01', 'Initial balance import')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (2, 'Salary - TechCorp (M-2 with TDS)', 'SAL-M2', 'Monthly salary paycheck with TDS withholding')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (3, 'House Rent M-2', 'RENT-01', 'Monthly rental')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (4, 'Supermarket Groceries', 'GROC-01', 'Groceries cart')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (5, 'Personal Loan to Vikram', 'LEND-01', 'Friend loan')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (6, 'Quarterly Advance Tax Payment Q3', 'ADV-TAX-01', 'Quarterly advance tax deposit via Challan 280')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (7, 'Tanishq 24K Gold 10g', 'GOLD-01', 'Pure bullion bar')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (8, 'Apple Store MacBook Pro M3', 'MAC-01', 'Laptop purchase')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (9, 'Salary - TechCorp (M-1 with TDS)', 'SAL-M1', 'Monthly salary paycheck with TDS withholding')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (10, 'Income Tax Assessment & Settlement', 'TAX-SETTLE', 'Annual tax assessment set off against TDS and advance tax')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (11, 'Vikram Loan Repayment', 'REPAY-01', 'Debt settlement')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (12, 'Honda City Service & Oil', 'SRV-01', 'Vehicle scheduled service')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (13, 'ATM Cash Withdrawal', 'ATM-01', 'Contra bank to cash withdrawal')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (14, 'Reliance Dividend Credit', 'DIV-01', 'Interim stock dividend')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (15, 'Buy 200 TATASTEEL @ 140', 'TRD-BUY-01', 'Swing trade buy')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (16, 'Amazon Shopping', 'CC-AMZN', 'Credit card shopping')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (17, 'Depreciation: MacBook M3', 'DEP-MAC', 'Monthly hardware amortization')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (18, 'Depreciation: Honda City', 'DEP-CAR', 'Monthly vehicle amortization')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (19, 'OneCard Gadget Outlay', 'CC-ONE', 'Electronics credit card outlay (85.6% critical alert)')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (20, 'MacBook Battery Service', 'SRV-MAC', 'Hardware maintenance')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (21, 'Personal Loan to Sneha', 'LEND-02', 'Short term loan')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (22, 'Sell 200 TATASTEEL @ 165', 'TRD-CLS-01', 'Swing trade profit exit')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (23, 'Duplicate Restaurant Bill (Voided)', 'VOID-01', 'Voided entry')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (24, 'Espresso Coffee', 'CAFE-01', 'Daily beverage')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (25, 'Broadband Fiber Bill', 'UTIL-01', 'Monthly utility')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (26, 'Metro Train Ticket', 'METRO-01', 'Commute ticket')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (27, 'Chai Tea UPI', 'UPI-CHAI', 'Micro UPI payment')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (28, 'Cloud Storage Sub', 'SUB-01', 'Monthly digital subscription')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (29, 'HDFC NetBanking: Cafe Dine', 'IMP-01', 'Batch imported restaurant bill')")
            db.execSQL("INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (30, 'HDFC NetBanking: Shell Fuel', 'IMP-02', 'Batch imported fuel purchase')")

            // ==========================================
            // 18. FISCAL YEAR SNAPSHOTS
            // ==========================================
            val fy2025Start = seventyFiveDaysAgo - 365 * oneDayMs
            val fy2025End = seventyFiveDaysAgo - oneDayMs

            db.execSQL("INSERT OR REPLACE INTO account_fiscal_snapshots (id, account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (1, 10, '2024-2025', $fy2025Start, $fy2025End, 0.0, 150000.0, 30000.0, 120000.0, 1, $now)")
            db.execSQL("INSERT OR REPLACE INTO account_fiscal_snapshots (id, account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (2, 7, '2024-2025', $fy2025Start, $fy2025End, 0.0, 8000.0, 3000.0, 5000.0, 1, $now)")

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
