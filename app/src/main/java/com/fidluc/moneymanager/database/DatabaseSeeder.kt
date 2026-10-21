package com.fidluc.moneymanager.database

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Master Database Seeder populating rich, comprehensive dummy seed data covering ALL aspects
 * of the Money Manager application when in Debug mode, on first-run initialization, or upon
 * confirming "Reset Entire Database" in Settings.
 *
 * Covers:
 * - Multi-month date spread (Today, Yesterday, Earlier this week, Earlier this month, Previous month)
 * - The Gold Rule (Capitalized bullion + Making charges & GST as frictional costs)
 * - Capitalized Physical Assets with Amortization Schedules & Lifetime TCO Maintenance linking
 * - Personal Lending (AR) with 1-tap partial repayments & Personal Borrowing (AP / Liabilities)
 * - Credit Card utilization with billing cycles
 * - 1-Tap Transaction Bookmarks / Templates (`transaction_bookmarks`)
 * - Voided / Reversal audit trail entry
 * - Dual-intent Securities (`LONG_TERM` vs `TRADING`) and Corporate Action dividends
 * - Multi-stage Financial Goals & Automated Virtual Envelope allocation rules
 *
 * ALL MONETARY VALUES ARE STRICTLY MULTIPLES OF 10 FOR EFFORTLESS MANUAL CALCULATIONS & TESTING.
 */
object DatabaseSeeder {

    fun seedDatabase(db: SupportSQLiteDatabase) {
        val now = System.currentTimeMillis()
        val oneDayMs = 86_400_000L

        val today = now
        val yesterday = now - oneDayMs
        val threeDaysAgo = now - 3 * oneDayMs
        val sixDaysAgo = now - 6 * oneDayMs
        val twelveDaysAgo = now - 12 * oneDayMs
        val twentyDaysAgo = now - 20 * oneDayMs
        val rentCurMonth = twentyDaysAgo + 2 * oneDayMs
        val thirtyFiveDaysAgo = now - 35 * oneDayMs
        val fortyFiveDaysAgo = now - 45 * oneDayMs
        val inFiveDays = now + 5 * oneDayMs
        val inTwelveDays = now + 12 * oneDayMs

        // ==========================================
        // 1. EQUITY ACCOUNTS
        // ==========================================
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (1, 'Opening Balances Equity', 'EQUITY', 'CAPITAL', NULL, 1, 'INR', $fortyFiveDaysAgo, $fortyFiveDaysAgo)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (2, 'Retained Earnings Equity', 'EQUITY', 'CAPITAL', NULL, 1, 'INR', $fortyFiveDaysAgo, $fortyFiveDaysAgo)")

        // ==========================================
        // 2. FINANCIAL ASSET & LIABILITY ACCOUNTS
        // ==========================================
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (3, 'Cash Wallet', 'ASSET', 'CASH', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (4, 'HDFC Savings Bank', 'ASSET', 'BANK', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (5, 'SBI Salary Bank', 'ASSET', 'BANK', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (6, 'Zerodha Brokerage Vault', 'ASSET', 'BROKERAGE', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (7, 'Lent to Rahul (Friend)', 'ASSET', 'RECEIVABLE', NULL, 1, 'INR', $twentyDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (8, '24K Gold Bullion Vault', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', $thirtyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (9, 'MacBook Pro Hardware', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', $thirtyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (10, 'Honda City Vehicle', 'ASSET', 'PHYSICAL_ASSET', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")

        // Liabilities
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, billing_cycle_day, payment_due_day, created_at, updated_at) VALUES (11, 'Amazon ICICI Credit Card', 'LIABILITY', 'CREDIT_CARD', NULL, 1, 'INR', 100000.0, 15, 5, $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (12, 'Borrowed from Amit (Friend)', 'LIABILITY', 'PAYABLE', NULL, 1, 'INR', $thirtyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (13, 'HDFC Auto Loan', 'LIABILITY', 'LOAN', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")

        // ==========================================
        // 3. EXPENSE PARENT CATEGORIES
        // ==========================================
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (14, 'Food & Dining', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (15, 'Housing & Utilities', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (16, 'Transportation', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (17, 'Gadgets & Technology', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (18, 'Taxes & Sunk Frictional Costs', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")

        // ==========================================
        // 4. NESTED CHILD EXPENSE SUB-CATEGORIES
        // ==========================================
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (19, 'Lunch', 'EXPENSE', 'EXPENSE_CATEGORY', 14, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (20, 'Dinner', 'EXPENSE', 'EXPENSE_CATEGORY', 14, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (21, 'Groceries', 'EXPENSE', 'EXPENSE_CATEGORY', 14, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (22, 'Coffee & Snacks', 'EXPENSE', 'EXPENSE_CATEGORY', 14, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (23, 'House Rent', 'EXPENSE', 'EXPENSE_CATEGORY', 15, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (24, 'Electricity & Internet', 'EXPENSE', 'EXPENSE_CATEGORY', 15, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (25, 'Fuel / Petrol', 'EXPENSE', 'EXPENSE_CATEGORY', 16, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (26, 'Asset Maintenance & Repairs', 'EXPENSE', 'EXPENSE_CATEGORY', 16, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (27, 'Gold Making Charges & GST', 'EXPENSE', 'EXPENSE_CATEGORY', 18, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (28, 'Hardware Depreciation', 'EXPENSE', 'EXPENSE_CATEGORY', 17, 1, 'INR', $fortyFiveDaysAgo, $now)")

        // ==========================================
        // 5. INCOME PARENT & CHILD CATEGORIES
        // ==========================================
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (29, 'Salary & Compensation', 'INCOME', 'INCOME_CATEGORY', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (30, 'Tech Salary', 'INCOME', 'INCOME_CATEGORY', 29, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (31, 'Investment Returns', 'INCOME', 'INCOME_CATEGORY', NULL, 1, 'INR', $fortyFiveDaysAgo, $now)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at) VALUES (32, 'Stock Dividends', 'INCOME', 'INCOME_CATEGORY', 31, 1, 'INR', $fortyFiveDaysAgo, $now)")

        // ==========================================
        // 6. VIRTUAL BUDGET ENVELOPES
        // ==========================================
        db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at) VALUES (1, 'Essentials & Utilities', '#06423B', 'Shield', 30000.0, 50000.0, 0, 0, $fortyFiveDaysAgo)")
        db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at) VALUES (2, 'Groceries & Dining', '#10B981', 'Shopping', 15000.0, 20000.0, 1, 0, $fortyFiveDaysAgo)")
        db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at) VALUES (3, 'Emergency Reserve', '#3B82F6', 'Shield', 10000.0, 100000.0, 2, 0, $fortyFiveDaysAgo)")
        db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at) VALUES (4, 'Gadgets Replacement Reserve', '#F59E0B', 'Laptop', 5000.0, 50000.0, 3, 0, $fortyFiveDaysAgo)")

        // 6b. AUTOMATED SALARY ALLOCATION RULES FOR ENVELOPES
        db.execSQL("INSERT INTO envelope_rules (envelope_id, rule_type, allocation_value, priority, is_active) VALUES (1, 'PERCENTAGE', 50.0, 1, 1)")
        db.execSQL("INSERT INTO envelope_rules (envelope_id, rule_type, allocation_value, priority, is_active) VALUES (2, 'PERCENTAGE', 25.0, 2, 1)")
        db.execSQL("INSERT INTO envelope_rules (envelope_id, rule_type, allocation_value, priority, is_active) VALUES (3, 'PERCENTAGE', 15.0, 3, 1)")
        db.execSQL("INSERT INTO envelope_rules (envelope_id, rule_type, allocation_value, priority, is_active) VALUES (4, 'PERCENTAGE', 10.0, 4, 1)")

        // 6c. ENVELOPE TRANSACTIONS LOG
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (1, 25000.0, $fortyFiveDaysAgo, 'Initial funding: Essentials')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (2, 10000.0, $fortyFiveDaysAgo, 'Initial funding: Groceries')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (3, 25000.0, $fortyFiveDaysAgo, 'Initial funding: Emergency Reserve')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (4, 10000.0, $fortyFiveDaysAgo, 'Initial funding: Gadgets Replacement')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (1, 30000.0, $twentyDaysAgo, 'Salary Auto-split: 50% Essentials')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (2, 15000.0, $twentyDaysAgo, 'Salary Auto-split: 25% Groceries')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (3, 9000.0, $twentyDaysAgo, 'Salary Auto-split: 15% Emergency')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (4, 6000.0, $twentyDaysAgo, 'Salary Auto-split: 10% Gadgets')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (1, -12000.0, $rentCurMonth, 'House rent deduction')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (2, -1200.0, $threeDaysAgo, 'Weekly grocery deduction')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (2, -800.0, $yesterday, 'Weekend family dinner deduction')")
        db.execSQL("INSERT INTO envelope_transactions (envelope_id, amount, timestamp, notes) VALUES (2, -100.0, $today, 'Morning coffee deduction')")

        // ==========================================
        // 7. PHYSICAL CAPITAL ASSETS (Gold, MacBook Pro & Honda City)
        // ==========================================
        db.execSQL("INSERT INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, notes) VALUES (1, 8, '24K Gold Bullion (10g)', 'GOLD', $thirtyFiveDaysAgo, 60000.0, 4000.0, 55000.0, 120, 'NONE', 10.0, 'GRAMS', 6000.0, 6800.0, '24K', 'ACTIVE', NULL, 'Physical bullion bar stored in secure bank safe')")
        db.execSQL("INSERT INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, notes) VALUES (2, 9, 'MacBook Pro M3 (16-inch)', 'ELECTRONICS', $thirtyFiveDaysAgo, 120000.0, 6000.0, 30000.0, 36, 'STRAIGHT_LINE', 1.0, 'UNITS', 120000.0, 105000.0, '', 'ACTIVE', 4, 'Primary software engineering machine')")
        db.execSQL("INSERT INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, notes) VALUES (3, 10, 'Honda City V MT Sedan', 'VEHICLE', $fortyFiveDaysAgo, 800000.0, 50000.0, 350000.0, 84, 'STRAIGHT_LINE', 1.0, 'UNITS', 800000.0, 740000.0, '', 'ACTIVE', 1, 'Primary family transport')")

        // 7b. PRE-CALCULATED AMORTIZATION DEPRECIATION SCHEDULES FOR LAPTOP
        db.execSQL("INSERT INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (1, 2, 1, $thirtyFiveDaysAgo, 2500.0, 2500.0, 117500.0, 1, 8)")
        db.execSQL("INSERT INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (2, 2, 2, $twelveDaysAgo, 2500.0, 5000.0, 115000.0, 0, NULL)")
        db.execSQL("INSERT INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (3, 2, 3, $inTwelveDays, 2500.0, 7500.0, 112500.0, 0, NULL)")

        // ==========================================
        // 8. BALANCED DOUBLE-ENTRY TRANSACTIONS (Multi-Month Spread)
        // ==========================================

        // --- PREVIOUS MONTH ---

        // Tx 1: Opening Balances Migration (45 days ago)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (1, $fortyFiveDaysAgo, 'Opening Balances Migration', 'INIT-01', 'MANUAL', 0, $fortyFiveDaysAgo)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 4, 80000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 3, 5000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 5, 40000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (1, 1, 125000.0, 'CREDIT')")

        // Tx 2: Previous Month Tech Salary Received (40 days ago)
        val salaryPrevMonth = fortyFiveDaysAgo + 5 * oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (2, $salaryPrevMonth, 'Tech Salary - Previous Month', 'SAL-09', 'MANUAL', 0, $salaryPrevMonth)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (2, 5, 60000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (2, 30, 60000.0, 'CREDIT')")

        // Tx 3: Previous Month House Rent (38 days ago)
        val rentPrevMonth = fortyFiveDaysAgo + 7 * oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (3, $rentPrevMonth, 'Monthly House Rent (Prev Month)', 'RENT-09', 'MANUAL', 0, $rentPrevMonth)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (3, 23, 12000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (3, 5, 12000.0, 'CREDIT')")

        // Tx 4: Borrowed from Amit (Personal Liability / AP) (36 days ago)
        val borrowDate = thirtyFiveDaysAgo - oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (4, $borrowDate, 'Borrowed from Amit (Bridge Fund)', 'BORROW-01', 'MANUAL', 0, $borrowDate)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (4, 4, 10000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (4, 12, 10000.0, 'CREDIT')")

        // Tx 5: The Gold Rule Purchase (24K Gold Bullion with Sunk Making Charges & GST) (35 days ago)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, tax_amount, frictional_cost, linked_asset_id, created_at) VALUES (5, $thirtyFiveDaysAgo, 'Tanishq 24K Gold Coin Purchase', 'GOLD-01', 'MANUAL', 0, 1000.0, 3000.0, 1, $thirtyFiveDaysAgo)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (5, 8, 60000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (5, 27, 4000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (5, 4, 64000.0, 'CREDIT')")

        // Tx 6: MacBook Pro Hardware Capitalization (33 days ago)
        val macBuyDate = thirtyFiveDaysAgo + 2 * oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, frictional_cost, linked_asset_id, created_at) VALUES (6, $macBuyDate, 'Apple Store MacBook Pro M3', 'MAC-01', 'MANUAL', 0, 6000.0, 2, $macBuyDate)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (6, 9, 120000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (6, 17, 6000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (6, 4, 126000.0, 'CREDIT')")

        // Tx 7: Previous Month Grocery Cart on Credit Card (30 days ago)
        val prevGrocDate = thirtyFiveDaysAgo + 5 * oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (7, $prevGrocDate, 'BigBasket Monthly Staples', 'BB-09', 'MANUAL', 0, $prevGrocDate)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (7, 21, 4000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (7, 11, 4000.0, 'CREDIT')")

        // Tx 8: Hardware Depreciation Schedule Execution (30 days ago)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (8, $prevGrocDate, 'Monthly Depreciation: MacBook Pro', 'DEP-M1', 'DEPRECIATION', 0, 2, $prevGrocDate)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (8, 28, 2500.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (8, 9, 2500.0, 'CREDIT')")

        // --- CURRENT MONTH ---

        // Tx 9: Current Month Tech Salary Received (20 days ago)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (9, $twentyDaysAgo, 'Monthly Tech Salary - Current Month', 'SAL-10', 'MANUAL', 0, $twentyDaysAgo)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (9, 5, 60000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (9, 30, 60000.0, 'CREDIT')")

        // Tx 10: Current Month House Rent (18 days ago)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (10, $rentCurMonth, 'Monthly House Rent (Current Month)', 'RENT-10', 'MANUAL', 0, $rentCurMonth)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (10, 23, 12000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (10, 5, 12000.0, 'CREDIT')")

        // Tx 11: Lending to Rahul (Personal AR) (16 days ago)
        val lendDate = twentyDaysAgo + 4 * oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (11, $lendDate, 'Emergency Loan to Rahul', 'LEND-01', 'MANUAL', 0, $lendDate)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (11, 7, 5000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (11, 4, 5000.0, 'CREDIT')")

        // Tx 12: ATM Cash Withdrawal / Contra Entry (15 days ago)
        val atmDate = twentyDaysAgo + 5 * oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (12, $atmDate, 'ATM Cash Withdrawal', 'ATM-10', 'MANUAL', 0, $atmDate)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (12, 3, 3000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (12, 4, 3000.0, 'CREDIT')")

        // Tx 13: Credit Card Bill Auto-Debit Payment (14 days ago)
        val ccPayDate = twelveDaysAgo - 2 * oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (13, $ccPayDate, 'Amazon ICICI Card Auto-Debit', 'CC-PAY', 'MANUAL', 0, $ccPayDate)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (13, 11, 4000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (13, 4, 4000.0, 'CREDIT')")

        // Tx 14: Honda City Major Service (Linked Asset Maintenance TCO) (12 days ago)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (14, $twelveDaysAgo, 'Honda City 20k KM Service & Oil', 'SRV-HONDA', 'MANUAL', 0, 3, $twelveDaysAgo)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (14, 26, 8000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (14, 4, 8000.0, 'CREDIT')")

        // Tx 15: Reliance Dividend Credit to HDFC Bank (10 days ago)
        val divDate = sixDaysAgo - 4 * oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (15, $divDate, 'Reliance Interim Dividend Credit', 'DIV-REL', 'MANUAL', 0, $divDate)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (15, 4, 200.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (15, 32, 200.0, 'CREDIT')")

        // Tx 16: Car Petrol Fuel on Credit Card (6 days ago)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (16, $sixDaysAgo, 'Shell Petrol Station Fuel Refill', 'PETROL-10', 'MANUAL', 0, 3, $sixDaysAgo)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (16, 25, 500.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (16, 11, 500.0, 'CREDIT')")

        // Tx 17: Rahul Sharma Partial Repayment (5 days ago)
        val repayDate = sixDaysAgo + oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (17, $repayDate, 'Rahul Loan Partial Repayment via UPI', 'REPAY-01', 'MANUAL', 0, $repayDate)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (17, 4, 2000.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (17, 7, 2000.0, 'CREDIT')")

        // Tx 18: Voided Mistake Transaction (Strikethrough / Dimmed Ledger Demonstration) (4 days ago)
        val voidDate = threeDaysAgo - oneDayMs
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (18, $voidDate, 'Duplicate Food Order (Mistake Voided)', 'VOID-01', 'MANUAL', 1, $voidDate)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (18, 19, 250.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (18, 3, 250.0, 'CREDIT')")

        // Tx 19: Weekly Supermarket Groceries on Credit Card (3 days ago)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (19, $threeDaysAgo, 'Weekly Supermarket Grocery Cart', 'GROC-10', 'MANUAL', 0, $threeDaysAgo)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (19, 21, 1200.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (19, 11, 1200.0, 'CREDIT')")

        // Tx 20: Weekend Family Dinner (Yesterday)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (20, $yesterday, 'Weekend Family Dinner at Olive Bistro', 'DINNER-10', 'MANUAL', 0, $yesterday)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (20, 20, 800.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (20, 3, 800.0, 'CREDIT')")

        // Tx 21: Morning Espresso & Croissant (Today Morning)
        val coffeeTime = today - 3 * 3600_000L
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (21, $coffeeTime, 'Morning Espresso & Croissant', 'CAFE-101', 'MANUAL', 0, $coffeeTime)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (21, 22, 100.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (21, 3, 100.0, 'CREDIT')")

        // Tx 22: Metro Smartcard Recharge (Today Afternoon)
        val metroTime = today - 3600_000L
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at) VALUES (22, $metroTime, 'Metro Smartcard Recharge', 'METRO-102', 'MANUAL', 0, $metroTime)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (22, 25, 50.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (22, 3, 50.0, 'CREDIT')")

        // Tx 23: MacBook Battery Diagnostics (Asset Maintenance TCO) (Today)
        db.execSQL("INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at) VALUES (23, $today, 'MacBook Battery Diagnostics & Cleaning', 'APPLE-02', 'MANUAL', 0, 2, $today)")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (23, 26, 1500.0, 'DEBIT')")
        db.execSQL("INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type) VALUES (23, 4, 1500.0, 'CREDIT')")

        // ==========================================
        // 9. SECURITIES & SHARES PORTFOLIO (Dual Intent: LONG_TERM vs TRADING)
        // ==========================================
        db.execSQL("INSERT INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes) VALUES (1, 6, 'NIFTYBEES', 'Nippon India Nifty 50 ETF', 'ETF', 'LONG_TERM', 100.0, 220.0, 260.0, 4000.0, 'INR', $now, 'Core index retirement holding')")
        db.execSQL("INSERT INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes) VALUES (2, 6, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'TRADING', 20.0, 2500.0, 2850.0, 7000.0, 'INR', $now, 'Momentum breakout swing trade')")

        // 9b. CORPORATE ACTIONS / DIVIDENDS
        db.execSQL("INSERT INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (1, 2, 'DIVIDEND', $divDate, 1.0, 1.0, 200.0, 0.0, 15, 'Interim cash dividend credited to HDFC Bank')")

        // ==========================================
        // 10. DEBT & LOANS (Lent AR & Borrowed AP)
        // ==========================================
        db.execSQL("INSERT INTO debt_loans (id, account_id, counterparty_name, debt_type, principal_amount, interest_rate, start_date, due_date, status, notes) VALUES (1, 7, 'Rahul Sharma', 'LENT_TO_OTHER', 5000.0, 0.0, $lendDate, $inFiveDays, 'ACTIVE', 'Emergency loan for medical bill')")
        db.execSQL("INSERT INTO debt_loans (id, account_id, counterparty_name, debt_type, principal_amount, interest_rate, start_date, due_date, status, notes) VALUES (2, 12, 'Amit Verma', 'BORROWED_FROM_OTHER', 10000.0, 0.0, $borrowDate, $inTwelveDays, 'ACTIVE', 'Short term bridge borrowing for apartment deposit')")

        // ==========================================
        // 11. FINANCIAL GOALS (Active & Completed)
        // ==========================================
        val goal1Date = now + 90 * oneDayMs
        val goal2Date = now + 180 * oneDayMs
        db.execSQL("INSERT INTO financial_goals (id, name, target_amount, saved_amount, target_date, envelope_id, icon_name, color_hex, is_completed, notes, created_at) VALUES (1, 'Emergency Fund Goal', 50000.0, 25000.0, $goal1Date, 3, 'flag', '#10B981', 0, 'Build 6 months living expense safety net', $fortyFiveDaysAgo)")
        db.execSQL("INSERT INTO financial_goals (id, name, target_amount, saved_amount, target_date, envelope_id, icon_name, color_hex, is_completed, notes, created_at) VALUES (2, 'Next Gen Laptop Upgrade', 80000.0, 20000.0, $goal2Date, 4, 'laptop', '#F59E0B', 0, 'Replacement budget for 2027 upgrade', $fortyFiveDaysAgo)")
        db.execSQL("INSERT INTO financial_goals (id, name, target_amount, saved_amount, target_date, envelope_id, icon_name, color_hex, is_completed, notes, created_at) VALUES (3, 'Festive Gold Coin Goal', 30000.0, 30000.0, $twentyDaysAgo, 1, 'star', '#3B82F6', 1, 'Diwali festive purchase goal (Accomplished)', $fortyFiveDaysAgo)")

        // ==========================================
        // 12. 1-TAP TRANSACTION BOOKMARKS (Quick Chips on Add & Templates Screen)
        // ==========================================
        db.execSQL("INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, notes, order_index, created_at) VALUES (1, 'Daily Espresso Coffee', 100.0, 'EXPENSE', 3, 22, 2, '1-tap daily brew', 0, $now)")
        db.execSQL("INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, notes, order_index, created_at) VALUES (2, 'Metro Smartcard Refill', 500.0, 'EXPENSE', 4, 25, 1, 'Smartcard commute recharge', 1, $now)")
        db.execSQL("INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, notes, order_index, created_at) VALUES (3, 'Supermarket Weekly Cart', 1500.0, 'EXPENSE', 11, 21, 2, 'Weekend groceries cart', 2, $now)")
        db.execSQL("INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, notes, order_index, created_at) VALUES (4, 'ATM Cash Withdrawal', 2000.0, 'TRANSFER', 4, 3, NULL, 'Refill physical cash wallet', 3, $now)")
        db.execSQL("INSERT INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, notes, order_index, created_at) VALUES (5, 'Tech Salary Credit', 60000.0, 'INCOME', 30, 5, 1, 'Monthly tech salary paycheck', 4, $now)")

        // ==========================================
        // 13. RECURRING TRANSACTION REMINDERS & AUTOMATED TASKS
        // ==========================================
        db.execSQL("INSERT INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, interval, next_due_date, auto_post, is_reminder_enabled, is_active, created_at) VALUES (1, 'Monthly Tech Salary', 60000.0, 30, 5, 1, 'MONTHLY', 1, $inTwelveDays, 1, 1, 1, $fortyFiveDaysAgo)")
        db.execSQL("INSERT INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, interval, next_due_date, auto_post, is_reminder_enabled, is_active, created_at) VALUES (2, 'Apartment House Rent', 12000.0, 5, 23, 1, 'MONTHLY', 1, $inFiveDays, 0, 1, 1, $fortyFiveDaysAgo)")
        db.execSQL("INSERT INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, interval, next_due_date, auto_post, is_reminder_enabled, is_active, created_at) VALUES (3, 'Electricity & Broadband Bill', 2000.0, 4, 24, 1, 'MONTHLY', 1, $inFiveDays, 0, 1, 1, $fortyFiveDaysAgo)")

        // ==========================================
        // 14. FISCAL YEAR CLOSING BALANCE SNAPSHOTS (account_fiscal_snapshots)
        // ==========================================
        val fy2025Start = fortyFiveDaysAgo - 365 * oneDayMs
        val fy2025End = fortyFiveDaysAgo - oneDayMs

        db.execSQL("INSERT INTO account_fiscal_snapshots (account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (3, '2024-2025', $fy2025Start, $fy2025End, 0.0, 10000.0, 5000.0, 5000.0, 1, $now)")
        db.execSQL("INSERT INTO account_fiscal_snapshots (account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (4, '2024-2025', $fy2025Start, $fy2025End, 0.0, 100000.0, 20000.0, 80000.0, 1, $now)")
        db.execSQL("INSERT INTO account_fiscal_snapshots (account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (5, '2024-2025', $fy2025Start, $fy2025End, 0.0, 50000.0, 10000.0, 40000.0, 1, $now)")
        db.execSQL("INSERT INTO account_fiscal_snapshots (account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (1, '2024-2025', $fy2025Start, $fy2025End, 0.0, 0.0, 125000.0, 125000.0, 1, $now)")
    }
}
