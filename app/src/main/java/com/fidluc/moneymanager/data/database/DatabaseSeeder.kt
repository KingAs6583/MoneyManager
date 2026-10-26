package com.fidluc.moneymanager.data.database

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Master Database Seeder populating rich, comprehensive dummy seed data covering ALL aspects
 * of the Money Manager application when in Debug mode, on first-run initialization, or upon
 * confirming "Reset Entire Database" in Settings.
 */
object DatabaseSeeder {

    fun seedDatabase(db: SupportSQLiteDatabase) {
        val now = System.currentTimeMillis()
        val oneDayMs = 86_400_000L

        // Continuous 3-month timeline milestones
        val today = now
        val yesterday = now - oneDayMs
        val twoDaysAgo = now - 2 * oneDayMs
        val threeDaysAgo = now - 3 * oneDayMs
        val fourDaysAgo = now - 4 * oneDayMs
        val fiveDaysAgo = now - 5 * oneDayMs
        val sixDaysAgo = now - 6 * oneDayMs
        val sevenDaysAgo = now - 7 * oneDayMs
        val eightDaysAgo = now - 8 * oneDayMs
        val tenDaysAgo = now - 10 * oneDayMs
        val twelveDaysAgo = now - 12 * oneDayMs
        val fourteenDaysAgo = now - 14 * oneDayMs
        val fifteenDaysAgo = now - 15 * oneDayMs
        val sixteenDaysAgo = now - 16 * oneDayMs
        val eighteenDaysAgo = now - 18 * oneDayMs
        val twentyDaysAgo = now - 20 * oneDayMs
        val thirtyDaysAgo = now - 30 * oneDayMs
        val thirtyTwoDaysAgo = now - 32 * oneDayMs
        val thirtyThreeDaysAgo = now - 33 * oneDayMs
        val thirtyFiveDaysAgo = now - 35 * oneDayMs
        val thirtySixDaysAgo = now - 36 * oneDayMs
        val thirtyEightDaysAgo = now - 38 * oneDayMs
        val fortyDaysAgo = now - 40 * oneDayMs
        val fortyFiveDaysAgo = now - 45 * oneDayMs
        val sixtyDaysAgo = now - 60 * oneDayMs
        val seventyDaysAgo = now - 70 * oneDayMs
        val seventyFiveDaysAgo = now - 75 * oneDayMs

        val inFiveDays = now + 5 * oneDayMs
        val inTwelveDays = now + 12 * oneDayMs
        val inThirtyDays = now + 30 * oneDayMs
        val inNinetyDays = now + 90 * oneDayMs
        val inOneEightyDays = now + 180 * oneDayMs

        db.beginTransaction()
        try {
            // ==========================================
            // 1. EQUITY ACCOUNTS & DEFAULT ACCOUNTS (1-7) ARE ALREADY HANDLED BY MoneyManagerDatabase Callback
            // ==========================================

            // ==========================================
            // 2. FINANCIAL ASSET & LIABILITY ACCOUNTS (Starting at 13 to avoid overlap with 1-9)
            // ==========================================
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (13, 'Cash Wallet', 'ASSET', 'CASH', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (14, 'HDFC Savings Bank', 'ASSET', 'BANK', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (15, 'SBI Salary Bank', 'ASSET', 'BANK', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (16, 'Zerodha Brokerage Vault', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (17, 'Lent to Rahul (Friend)', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', $sixteenDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (18, '24K Gold Bullion Vault', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', $thirtyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (19, 'MacBook Pro Hardware', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', $thirtyThreeDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, include_in_net_worth, created_at, updated_at) VALUES (20, 'Honda City Vehicle', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', 0, $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (43, 'Lent to Sneha (Colleague)', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', $sevenDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (44, 'Lent to Vikram (Settled)', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, display_percentage, created_at, updated_at) VALUES (45, 'Fixed Deposit (Stealth)', 'ASSET', 'BANK', NULL, 1, 'INR', 80.0, $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (48, 'Groww Brokerage Account', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (50, 'Trading Asset: TATASTEEL', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (51, 'Trading Asset: PAYTM', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (52, 'Trading Asset: SBIN', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")

            // Liabilities
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, billing_cycle_day, payment_due_day, created_at, updated_at) VALUES (21, 'Amazon ICICI Credit Card', 'LIABILITY', 'CREDIT_CARD', NULL, 1, 'INR', 100000.0, 15, 5, $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (22, 'Borrowed from Amit (Friend)', 'LIABILITY', 'PAYABLE', NULL, 1, 'INR', $thirtySixDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (23, 'HDFC Auto Loan', 'LIABILITY', 'LOAN', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, billing_cycle_day, payment_due_day, created_at, updated_at) VALUES (46, 'OneCard Metal (High-Util)', 'LIABILITY', 'CREDIT_CARD', NULL, 1, 'INR', 50000.0, 20, 8, $fortyFiveDaysAgo, $now)")

            // ==========================================
            // 3. EXPENSE PARENT CATEGORIES
            // ==========================================
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (27, 'Gadgets & Technology', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (28, 'Taxes & Sunk Frictional Costs', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")

            // ==========================================
            // 4. NESTED CHILD EXPENSE SUB-CATEGORIES
            // ==========================================
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (29, 'Lunch', 'EXPENSE', 'EXPENSE_CATEGORY', 4, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (30, 'Dinner', 'EXPENSE', 'EXPENSE_CATEGORY', 4, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (31, 'Groceries', 'EXPENSE', 'EXPENSE_CATEGORY', 4, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (32, 'Coffee & Snacks', 'EXPENSE', 'EXPENSE_CATEGORY', 4, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (33, 'House Rent', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (34, 'Electricity & Internet', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (35, 'Fuel / Petrol', 'EXPENSE', 'EXPENSE_CATEGORY', 6, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (36, 'Asset Maintenance & Repairs', 'EXPENSE', 'EXPENSE_CATEGORY', 6, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (37, 'Gold Making Charges & GST', 'EXPENSE', 'EXPENSE_CATEGORY', 28, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (38, 'Hardware Depreciation', 'EXPENSE', 'EXPENSE_CATEGORY', 27, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (47, 'Shopping & Electronics', 'EXPENSE', 'EXPENSE_CATEGORY', 27, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (49, 'Brokerage & Trading Charges', 'EXPENSE', 'EXPENSE_CATEGORY', 28, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (54, 'Realized Capital Loss', 'EXPENSE', 'EXPENSE_CATEGORY', 28, 1, 'INR', $seventyFiveDaysAgo, $now)")

            // ==========================================
            // 5. INCOME PARENT & CHILD CATEGORIES
            // ==========================================
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (39, 'Salary & Compensation', 'INCOME', 'INCOME_CATEGORY', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, display_percentage, created_at, updated_at) VALUES (40, 'Tech Salary', 'INCOME', 'INCOME_CATEGORY', 39, 1, 'INR', 80.0, $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (41, 'Investment Returns', 'INCOME', 'INCOME_CATEGORY', NULL, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (42, 'Stock Dividends', 'INCOME', 'INCOME_CATEGORY', 41, 1, 'INR', $seventyFiveDaysAgo, $now)")
            db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (53, 'Realized Capital Gain', 'INCOME', 'INCOME_CATEGORY', 41, 1, 'INR', $seventyFiveDaysAgo, $now)")

            // ==========================================
            // 6. VIRTUAL BUDGET ENVELOPES (IDs 11 to 15)
            // ==========================================
            db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (11, 'Essentials & Utilities', '#06423B', 'Shield', 30000.0, 50000.0, 'RESET_TO_TARGET', 'SPENDING', 0, 1, 0, $seventyFiveDaysAgo)")
            db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (12, 'Groceries & Dining', '#10B981', 'Shopping', 15000.0, 20000.0, 'SWEEP_TO_POOL', 'SPENDING', 0, 2, 0, $seventyFiveDaysAgo)")
            db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (13, 'Contingency Reserve', '#3B82F6', 'Lock', 10000.0, 100000.0, 'ACCUMULATE', 'SAVINGS_GOAL', 1, 3, 0, $seventyFiveDaysAgo)")
            db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (14, 'Gadgets Replacement Reserve', '#F59E0B', 'Laptop', 5000.0, 50000.0, 'ACCUMULATE', 'SINKING_FUND', 0, 4, 0, $seventyFiveDaysAgo)")
            db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at) VALUES (15, 'Long-Term Investment Vault', '#8B5CF6', 'TrendUp', 20000.0, 0.0, 'ACCUMULATE', 'SAVINGS_GOAL', 1, 5, 0, $seventyFiveDaysAgo)")

            // ==========================================
            // 6b. CATEGORY-LINKED AUTOMATED ALLOCATION RULES
            // ==========================================
            // Rules for Income Category 40: Tech Salary (Gross ₹60,000)
            // Pass 1: Fixed ₹12,000 to Essentials (remaining = ₹48,000)
            // Pass 2: 40% (₹19,200) to Groceries, 30% (₹14,400) to Contingency with spillover to Investment Vault,
            //         15% (₹7,200) to Gadgets Reserve, 15% (₹7,200) to Investment Vault (total 100% of remaining pool)
            db.execSQL("INSERT INTO envelope_rules (income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (40, 11, 'FIXED_AMOUNT', 12000.0, 1, NULL, 1)")
            db.execSQL("INSERT INTO envelope_rules (income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (40, 12, 'PERCENTAGE', 40.0, 2, NULL, 1)")
            db.execSQL("INSERT INTO envelope_rules (income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (40, 13, 'PERCENTAGE', 30.0, 3, 15, 1)")
            db.execSQL("INSERT INTO envelope_rules (income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (40, 14, 'PERCENTAGE', 15.0, 4, NULL, 1)")
            db.execSQL("INSERT INTO envelope_rules (income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (40, 15, 'PERCENTAGE', 15.0, 5, NULL, 1)")

            // Rules for Income Category 42: Stock Dividends (100% reinvested into Investment Vault)
            db.execSQL("INSERT INTO envelope_rules (income_category_id, envelope_id, rule_type, allocation_value, priority, spillover_envelope_id, is_active) VALUES (42, 15, 'PERCENTAGE', 100.0, 1, NULL, 1)")

            // ==========================================
            // 6c. CHRONOLOGICAL ENVELOPE CASH MOVEMENT LEDGER
            // ==========================================
            // Opening Balances (75 days ago)
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (11, 20000.0, $seventyFiveDaysAgo, 'Opening balance allocation')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (12, 10000.0, $seventyFiveDaysAgo, 'Opening balance allocation')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (13, 25000.0, $seventyFiveDaysAgo, 'Emergency fund initial reserve')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (14, 8000.0, $seventyFiveDaysAgo, 'Laptop replacement sinking fund')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (15, 15000.0, $seventyFiveDaysAgo, 'Long-term equity investment reserve')")

            // M-2 Salary Auto-Split (70 days ago)
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (11, 12000.0, $seventyDaysAgo, 'Salary allocation: Fixed Essentials')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (12, 19200.0, $seventyDaysAgo, 'Salary allocation: 40% Groceries & Dining')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (13, 14400.0, $seventyDaysAgo, 'Salary allocation: 30% Contingency Reserve')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (14, 7200.0, $seventyDaysAgo, 'Salary allocation: 15% Gadgets Reserve')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (15, 7200.0, $seventyDaysAgo, 'Salary allocation: 15% Investment Vault')")

            // M-2 Spending Deductions (60 days ago)
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (11, -12000.0, $sixtyDaysAgo, 'House rent payment')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (12, -4000.0, $sixtyDaysAgo, 'Monthly supermarket groceries')")

            // M-1 Rollover Sweep (30 days ago: SWEEP_TO_POOL envelope 12 surplus swept to cash pool)
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (12, -3500.0, $thirtyDaysAgo, 'Monthly rollover sweep to pool')")

            // Inter-Envelope Transfer (20 days ago: Reallocate ₹2,000 from Groceries to Gadgets Reserve)
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, transfer_to_envelope_id, amount, timestamp, notes) VALUES (12, 14, -2000.0, $twentyDaysAgo, 'Inter-envelope transfer: Buffer to Gadgets Reserve')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, transfer_to_envelope_id, amount, timestamp, notes) VALUES (14, 12, 2000.0, $twentyDaysAgo, 'Inter-envelope transfer: Received from Groceries')")

            // Recent Dividend Auto-Allocation (10 days ago)
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (15, 200.0, $tenDaysAgo, 'Stock dividend auto-allocation: 100% Reinvested')")

            // Recent Living Expenses Deductions (8 days ago and 4 days ago)
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (12, -1500.0, $eightDaysAgo, 'Weekend dining out with family')")
            db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (11, -1200.0, $fourDaysAgo, 'Fiber broadband utility bill')")

            // ==========================================
            // 7. PHYSICAL CAPITAL ASSETS
            // ==========================================
            db.execSQL("INSERT INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, notes) VALUES (1, 18, '24K Gold Bullion (10g)', 'GOLD', $thirtyFiveDaysAgo, 60000.0, 4000.0, 55000.0, 120, 'NONE', 10.0, 'GRAMS', 6000.0, 6800.0, '24K', 'ACTIVE', NULL, 'Physical bullion bar stored in secure bank safe')")
            db.execSQL("INSERT INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, notes) VALUES (2, 19, 'MacBook Pro M3 (16-inch)', 'ELECTRONICS', $thirtyThreeDaysAgo, 120000.0, 6000.0, 30000.0, 36, 'STRAIGHT_LINE', 1.0, 'UNITS', 120000.0, 105000.0, '', 'ACTIVE', 14, 'Primary software engineering machine')")
            db.execSQL("INSERT INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, include_in_net_worth, notes) VALUES (3, 20, 'Honda City V MT Sedan', 'VEHICLE', $seventyFiveDaysAgo, 800000.0, 50000.0, 350000.0, 84, 'STRAIGHT_LINE', 1.0, 'UNITS', 800000.0, 740000.0, '', 'ACTIVE', 11, 0, 'Primary family transport')")

            // ==========================================
            // 8. BALANCED DOUBLE-ENTRY TRANSACTIONS
            // ==========================================

            // --- MONTH 2 (M-2: 60-90 Days Ago) ---

            // Tx 1: Opening Balances Migration (75 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (1, $seventyFiveDaysAgo, 'Opening Balances Migration', 'INIT-01', 'MANUAL', 0, $seventyFiveDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 14, 80000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 13, 5000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 15, 40000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 45, 50000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 16, 150000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 48, 100000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 1, 425000.0, 'CREDIT')") // ID 1 is Equity

            // Tx 2: Tech Salary Received (70 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (2, $seventyDaysAgo, 'Tech Salary - M-2 Baseline', 'SAL-08', 'MANUAL', 0, $seventyDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (2, 15, 60000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (2, 40, 60000.0, 'CREDIT')")

            // Tx 3: House Rent (60 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (3, $sixtyDaysAgo, 'Monthly House Rent (M-2)', 'RENT-08', 'MANUAL', 0, $sixtyDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (3, 33, 12000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (3, 15, 12000.0, 'CREDIT')")

            // Tx 4: Monthly Groceries from Cash (58 days ago)
            val grocM2 = sixtyDaysAgo + 2 * oneDayMs
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (4, $grocM2, 'Monthly Groceries Cash Cart', 'GROC-08', 'MANUAL', 0, $grocM2)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (4, 31, 4000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (4, 13, 4000.0, 'CREDIT')")

            // --- MONTH 1 (M-1: 30-60 Days Ago) ---

            // Tx 5: Loan given to Vikram Singh (45 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (5, $fortyFiveDaysAgo, 'Short-Term Loan to Vikram Singh', 'LEND-VIK', 'MANUAL', 0, $fortyFiveDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (5, 44, 8000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (5, 14, 8000.0, 'CREDIT')")

            // Tx 9: The Gold Rule Purchase
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, tax_amount, frictional_cost, linked_asset_id, created_at) VALUES (9, $thirtyFiveDaysAgo, 'Tanishq 24K Gold Coin Purchase', 'GOLD-01', 'MANUAL', 0, 1000.0, 3000.0, 1, $thirtyFiveDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (9, 18, 60000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (9, 37, 4000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (9, 14, 64000.0, 'CREDIT')")

            // Tx 10: MacBook Pro Hardware Capitalization (33 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, frictional_cost, linked_asset_id, created_at) VALUES (10, $thirtyThreeDaysAgo, 'Apple Store MacBook Pro M3', 'MAC-01', 'MANUAL', 0, 6000.0, 2, $thirtyThreeDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (10, 19, 120000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (10, 27, 6000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (10, 14, 126000.0, 'CREDIT')")

            // Tx 13: Hardware Depreciation Schedule Period 1 Execution (30 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (13, $thirtyDaysAgo, 'Monthly Depreciation: MacBook Pro', 'DEP-M1', 'DEPRECIATION', 0, 2, $thirtyDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (13, 38, 2500.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (13, 19, 2500.0, 'CREDIT')")

            // Tx 20: Cash Dividend from Reliance (10 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (20, $tenDaysAgo, 'Interim Cash Dividend: Reliance', 'DIV-REL', 'MANUAL', 0, $tenDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (20, 14, 200.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (20, 42, 200.0, 'CREDIT')")

            // Tx 24: Swing Trade Buy TATASTEEL (18 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (24, $eighteenDaysAgo, 'Swing Buy 200 TATASTEEL @ 140.0', 'SWG-BUY-01', 'MANUAL', 0, $eighteenDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (24, 50, 28000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (24, 49, 24.20, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (24, 16, 28024.20, 'CREDIT')")

            // Tx 25: Swing Trade Close TATASTEEL with Realized Gain (3 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (25, $threeDaysAgo, 'Close Swing 200 TATASTEEL @ 165.0', 'SWG-CLS-01', 'MANUAL', 0, $threeDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (25, 16, 32922.31, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (25, 49, 77.69, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (25, 50, 28000.0, 'CREDIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (25, 53, 5000.0, 'CREDIT')")

            // Tx 26: Swing Trade Buy PAYTM (35 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (26, $thirtyFiveDaysAgo, 'Swing Buy 50 PAYTM @ 420.0', 'SWG-BUY-02', 'MANUAL', 0, $thirtyFiveDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (26, 51, 21000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (26, 49, 45.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (26, 16, 21045.0, 'CREDIT')")

            // Tx 27: Swing Trade Close PAYTM with Realized Loss (20 days ago)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (27, $twentyDaysAgo, 'Close Swing 50 PAYTM @ 380.0', 'SWG-CLS-02', 'MANUAL', 0, $twentyDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (27, 16, 18959.50, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (27, 49, 40.50, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (27, 54, 2000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (27, 51, 21000.0, 'CREDIT')")

            // Tx 28: Swing Trade Buy SBIN (5 days ago - Open Position)
            db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (28, $fiveDaysAgo, 'Swing Buy 50 SBIN @ 820.0', 'SWG-BUY-03', 'MANUAL', 0, $fiveDaysAgo)")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (28, 52, 41000.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (28, 49, 42.0, 'DEBIT')")
            db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (28, 16, 41042.0, 'CREDIT')")

            // ==========================================
            // 8b. PRE-CALCULATED AMORTIZATION DEPRECIATION SCHEDULES FOR LAPTOP
            // ==========================================
            db.execSQL("INSERT INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (1, 2, 1, $thirtyDaysAgo, 2500.0, 2500.0, 117500.0, 1, 13)")
            db.execSQL("INSERT INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (2, 2, 2, $tenDaysAgo, 2500.0, 5000.0, 115000.0, 0, NULL)")
            db.execSQL("INSERT INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (3, 2, 3, $inTwelveDays, 2500.0, 7500.0, 112500.0, 0, NULL)")

            // ==========================================
            // 9. SECURITIES & SHARES PORTFOLIO (Dual Intent: LONG_TERM vs TRADING)
            // ==========================================
            db.execSQL("INSERT INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes) VALUES (1, 16, 'NIFTYBEES', 'Nippon India Nifty 50 ETF', 'ETF', 'LONG_TERM', 100.0, 220.0, 260.0, 4000.0, 'INR', $now, 'Core index retirement holding')")
            db.execSQL("INSERT INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes) VALUES (2, 16, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 30.0, 2400.0, 2850.0, 13500.0, 'INR', $now, 'Core bluechip equity holding in Zerodha')")
            db.execSQL("INSERT INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes) VALUES (3, 48, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 20.0, 2500.0, 2850.0, 7000.0, 'INR', $now, 'Core bluechip equity holding in Groww')")
            db.execSQL("INSERT INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes) VALUES (4, 16, 'TCS', 'Tata Consultancy Services Ltd', 'EQUITY', 'LONG_TERM', 15.0, 3800.0, 4150.0, 5250.0, 'INR', $now, 'IT sector leader')")
            db.execSQL("INSERT INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes) VALUES (5, 48, 'INFY', 'Infosys Ltd', 'EQUITY', 'LONG_TERM', 40.0, 1500.0, 1420.0, -3200.0, 'INR', $now, 'Dip accumulation in Groww')")
            db.execSQL("INSERT INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes) VALUES (6, 16, 'PARAG_PARIKH', 'Parag Parikh Flexi Cap Fund Direct-Growth', 'MUTUAL_FUND', 'LONG_TERM', 850.0, 65.0, 78.50, 11475.0, 'INR', $now, 'Monthly SIP Flexi Cap Fund')")
            db.execSQL("INSERT INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes) VALUES (7, 48, 'HDFC_MIDCAP', 'HDFC Mid-Cap Opportunities Fund Direct-Growth', 'MUTUAL_FUND', 'LONG_TERM', 500.0, 120.0, 145.0, 12500.0, 'INR', $now, 'Active mid-cap wealth generator')")

            // 9b. CORPORATE ACTIONS / DIVIDENDS
            db.execSQL("INSERT INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (1, 2, 'DIVIDEND', $tenDaysAgo, 1.0, 1.0, 200.0, 0.0, 20, 'Interim cash dividend credited to HDFC Bank')")

            // ==========================================
            // 9c. INVESTMENT TRADES (Swing Trades & Order Book Records)
            // ==========================================
            // Swing Trade 1: Closed Profitable Trade on TATASTEEL
            db.execSQL("INSERT INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes) VALUES (1, 16, 'TATASTEEL', 'Tata Steel Ltd', 'EQUITY', 'TRADING', 'SWING', $eighteenDaysAgo, $threeDaysAgo, 200.0, 140.0, 165.0, 40.0, 33.0, 4.20, 1.82, 7.53, 15.34, 101.89, 5000.0, 4898.11, 'CLOSED', 25, 'Breakout above 20 EMA on metal index rally')")

            // Swing Trade 2: Closed Stop-Loss Trade on PAYTM
            db.execSQL("INSERT INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes) VALUES (2, 16, 'PAYTM', 'One97 Communications Ltd', 'EQUITY', 'TRADING', 'SWING', $thirtyFiveDaysAgo, $twentyDaysAgo, 50.0, 420.0, 380.0, 40.0, 19.0, 3.15, 1.05, 7.30, 15.00, 85.50, -2000.0, -2085.50, 'CLOSED', 27, 'Stop loss triggered below key support')")

            // Swing Trade 3: Open Active Swing Position on SBIN
            db.execSQL("INSERT INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes) VALUES (3, 16, 'SBIN', 'State Bank of India', 'EQUITY', 'TRADING', 'SWING', $fiveDaysAgo, NULL, 50.0, 820.0, 0.0, 20.0, 0.0, 6.15, 1.35, 3.85, 0.0, 31.35, 0.0, 0.0, 'OPEN', 28, 'Swing trade targeting 890. Stop-loss at 795.')")

            // Order Book Trades (Completed Executions)
            db.execSQL("INSERT INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes) VALUES (4, 16, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 'BUY', $fortyDaysAgo, NULL, 30.0, 2400.0, 0.0, 20.0, 72.0, 10.8, 2.38, 5.97, 0.0, 111.15, 0.0, 0.0, 'CLOSED', NULL, 'Delivery purchase in Zerodha')")
            db.execSQL("INSERT INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes) VALUES (5, 48, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 'BUY', $thirtyDaysAgo, NULL, 20.0, 2500.0, 0.0, 20.0, 50.0, 7.5, 1.65, 4.25, 0.0, 83.4, 0.0, 0.0, 'CLOSED', NULL, 'Delivery purchase in Groww')")
            db.execSQL("INSERT INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes) VALUES (6, 16, 'TCS', 'Tata Consultancy Services Ltd', 'EQUITY', 'LONG_TERM', 'BUY', $thirtyDaysAgo, NULL, 15.0, 3800.0, 0.0, 20.0, 57.0, 8.55, 1.88, 4.76, 0.0, 92.19, 0.0, 0.0, 'CLOSED', NULL, 'Delivery purchase in Zerodha')")
            db.execSQL("INSERT INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes) VALUES (7, 48, 'INFY', 'Infosys Ltd', 'EQUITY', 'LONG_TERM', 'BUY', $twentyDaysAgo, NULL, 40.0, 1500.0, 0.0, 20.0, 60.0, 9.0, 1.98, 4.96, 0.0, 95.94, 0.0, 0.0, 'CLOSED', NULL, 'Delivery purchase in Groww')")
            db.execSQL("INSERT INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes) VALUES (8, 16, 'PARAG_PARIKH', 'Parag Parikh Flexi Cap Fund Direct-Growth', 'MUTUAL_FUND', 'LONG_TERM', 'BUY', $fortyFiveDaysAgo, NULL, 850.0, 65.0, 0.0, 0.0, 0.0, 2.76, 0.0, 0.0, 0.0, 2.76, 0.0, 0.0, 'CLOSED', NULL, 'Monthly SIP Direct Plan')")
            db.execSQL("INSERT INTO investment_trades (id, account_id, symbol, company_name, asset_type, intent_tag, trade_type, trade_timestamp, exit_timestamp, quantity, entry_price, exit_price, brokerage_fee, stt, stamp_duty, exchange_turnover_fee, gst, dp_charges, total_charges, gross_pnl, net_pnl, trade_status, journal_id, notes) VALUES (9, 48, 'HDFC_MIDCAP', 'HDFC Mid-Cap Opportunities Fund Direct-Growth', 'MUTUAL_FUND', 'LONG_TERM', 'BUY', $fortyDaysAgo, NULL, 500.0, 120.0, 0.0, 0.0, 0.0, 3.0, 0.0, 0.0, 0.0, 3.0, 0.0, 0.0, 'CLOSED', NULL, 'Monthly SIP Direct Plan')")

            // ==========================================
            // 10. DEBT & LOANS (Lent AR & Borrowed AP)
            // ==========================================
            db.execSQL("INSERT INTO debt_loans (id, account_id, counterparty_name, debt_type, principal_amount, interest_rate, start_date, due_date, status, notes) VALUES (1, 17, 'Rahul Sharma', 'LENT_TO_OTHER', 5000.0, 0.0, $sixteenDaysAgo, $inFiveDays, 'ACTIVE', 'Emergency loan for medical bill')")
            db.execSQL("INSERT INTO debt_loans (id, account_id, counterparty_name, debt_type, principal_amount, interest_rate, start_date, due_date, status, notes) VALUES (2, 22, 'Amit Verma', 'BORROWED_FROM_OTHER', 10000.0, 0.0, $thirtySixDaysAgo, $inTwelveDays, 'ACTIVE', 'Short term bridge borrowing')")
            db.execSQL("INSERT INTO debt_loans (id, account_id, counterparty_name, debt_type, principal_amount, interest_rate, start_date, due_date, status, notes) VALUES (3, 43, 'Sneha Patel', 'LENT_TO_OTHER', 6000.0, 0.0, $sevenDaysAgo, $twoDaysAgo, 'ACTIVE', 'Short-term loan')")
            db.execSQL("INSERT INTO debt_loans (id, account_id, counterparty_name, debt_type, principal_amount, interest_rate, start_date, due_date, status, notes) VALUES (4, 44, 'Vikram Singh', 'LENT_TO_OTHER', 8000.0, 0.0, $fortyFiveDaysAgo, $thirtyDaysAgo, 'SETTLED', 'Fully repaid')")

            // ==========================================
            // 11. FINANCIAL GOALS
            // ==========================================
            db.execSQL("INSERT INTO financial_goals (id, name, target_amount, saved_amount, target_date, envelope_id, icon_name, color_hex, is_completed, notes, created_at) VALUES (1, 'Emergency Fund Goal', 50000.0, 25000.0, $inNinetyDays, 13, 'flag', '#10B981', 0, 'Build 6 months living expense safety net', $seventyFiveDaysAgo)")

            // ==========================================
            // 12. 1-TAP TRANSACTION BOOKMARKS
            // ==========================================
            db.execSQL("INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, notes, order_index, created_at) VALUES (1, 'Daily Espresso Coffee', 100.0, 'EXPENSE', 13, 32, 12, '1-tap daily brew', 0, $now)")
            db.execSQL("INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, notes, order_index, created_at) VALUES (5, 'Tech Salary Credit', 60000.0, 'INCOME', 40, 15, 11, 'Monthly tech salary paycheck', 4, $now)")

            // ==========================================
            // 13. RECURRING TRANSACTION REMINDERS & AUTOMATED TASKS
            // ==========================================
            db.execSQL("INSERT INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, interval, next_due_date, auto_post, is_reminder_enabled, is_active, created_at) VALUES (1, 'Monthly Tech Salary', 60000.0, 40, 15, 11, 'MONTHLY', 1, $inTwelveDays, 1, 1, 1, $seventyFiveDaysAgo)")

            // ==========================================
            // 14. FISCAL YEAR CLOSING BALANCE SNAPSHOTS
            // ==========================================
            val fy2025Start = seventyFiveDaysAgo - 365 * oneDayMs
            val fy2025End = seventyFiveDaysAgo - oneDayMs

            db.execSQL("INSERT INTO account_fiscal_snapshots (account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (13, '2024-2025', $fy2025Start, $fy2025End, 0.0, 10000.0, 5000.0, 5000.0, 1, $now)")
            db.execSQL("INSERT INTO account_fiscal_snapshots (account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (14, '2024-2025', $fy2025Start, $fy2025End, 0.0, 100000.0, 20000.0, 80000.0, 1, $now)")

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
