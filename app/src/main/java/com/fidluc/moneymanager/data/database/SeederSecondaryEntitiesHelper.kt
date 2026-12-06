package com.fidluc.moneymanager.data.database

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Helper object for [DatabaseSeeder] that seeds secondary domain tables (investments, trades,
 * corporate actions, debts, goals, bookmarks, recurring rules, fiscal snapshots, custom tax).
 */
internal object SeederSecondaryEntitiesHelper {

    fun seedAll(db: SupportSQLiteDatabase, t: DatabaseSeeder.SeederTimeline) {
        seedInvestmentPositions(db, t)
        seedInvestmentTrades(db, t)
        seedCorporateActions(db, t)
        seedDebtLoans(db, t)
        seedFinancialGoals(db, t)
        seedTransactionBookmarks(db, t)
        seedRecurringTransactions(db, t)
        seedAccountFiscalSnapshots(db, t)
        seedCustomTaxTemplates(db, t)
    }

    private fun seedInvestmentPositions(
        db: SupportSQLiteDatabase,
        t: DatabaseSeeder.SeederTimeline
    ) {
        // Zerodha Brokerage Vault (ID 13)
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (1, 13, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 30.0, 2400.0, 2850.0, 13500.0, 'INR', ${t.now}, 'Core energy bluechip holding', NULL)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (2, 14, 'RELIANCE', 'Reliance Industries Ltd', 'EQUITY', 'LONG_TERM', 20.0, 2500.0, 2850.0, 7000.0, 'INR', ${t.now}, 'Groww long-term equity allocation', NULL)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id, start_date) VALUES (3, 13, 'TCS', 'Tata Consultancy Services', 'EQUITY', 'LONG_TERM', 100.0, 3200.0, 4120.0, 92000.0, 'INR', ${t.now}, 'IT sector dividend champion with >365 days holding for LTCG harvesting', NULL, ${t.fourHundredDaysAgo})")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id, start_date) VALUES (4, 13, 'INFY', 'Infosys Ltd', 'EQUITY', 'LONG_TERM', 40.0, 1540.25, 1465.0, -3010.0, 'INR', ${t.now}, 'Dip accumulation in Zerodha for STCL tax harvesting', NULL, ${t.sixtyDaysAgo})")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (5, 13, 'NIFTYBEES', 'Nippon India Nifty 50 ETF', 'ETF', 'LONG_TERM', 120.0, 235.50, 262.25, 3210.0, 'INR', ${t.now}, 'Core retirement index holding', NULL)")

        // Groww Brokerage Account (ID 14)
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (6, 14, 'PARAG_PARIKH', 'Parag Parikh Flexi Cap Direct', 'MUTUAL_FUND', 'LONG_TERM', 850.0, 65.20, 78.45, 11262.50, 'INR', ${t.now}, 'Monthly SIP Flexi Cap Fund', NULL)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (7, 14, 'HDFC_MIDCAP', 'HDFC Mid-Cap Opportunities Direct', 'MUTUAL_FUND', 'LONG_TERM', 400.0, 125.00, 145.00, 8000.0, 'INR', ${t.now}, 'Mid-cap equity wealth creation', NULL)")

        // Earmarked Sinking Fund & Fixed Return Holdings
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id) VALUES (8, 13, 'TITAN', 'Titan Company Ltd', 'EQUITY', 'LONG_TERM', 10.0, 3200.0, 3450.0, 2500.0, 'INR', ${t.now}, 'Titan Watch Sinking Fund hedge', 5)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id, interest_rate, maturity_date, start_date, compounding_frequency, is_cumulative, face_value, payout_bank_account_id) VALUES (9, 12, 'SBI-1YR-FD', 'SBI 1-Year Term Deposit', 'FIXED_DEPOSIT', 'LONG_TERM', 1.0, 100000.0, 100000.0, 0.0, 'INR', ${t.now}, '7.1% p.a. quarterly compounded deposit', NULL, 7.1, ${t.inTwoHundredNinetyDays}, ${t.seventyFiveDaysAgo}, 'QUARTERLY', 1, 100000.0, 10)")
        db.execSQL("INSERT OR REPLACE INTO investment_positions (id, account_id, symbol, name, asset_type, intent_tag, quantity, average_buy_price, current_price, unrealized_pnl, currency, updated_at, notes, sinking_fund_asset_id, interest_rate, maturity_date, start_date, compounding_frequency, is_cumulative, face_value, payout_bank_account_id) VALUES (10, 13, 'SGBNOV30', 'SGB 2030 Series I', 'BOND', 'LONG_TERM', 10.0, 6200.0, 7250.0, 10500.0, 'INR', ${t.now}, '2.5% semi-annual coupon gold bond', NULL, 2.5, ${t.inFourYears}, ${t.seventyFiveDaysAgo}, 'SEMI_ANNUAL', 0, 1000.0, 10)")
    }

    private fun seedInvestmentTrades(db: SupportSQLiteDatabase, t: DatabaseSeeder.SeederTimeline) {
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (1, 13, 'TATASTEEL', 'Tata Steel Ltd', 'EQUITY', 'SWING', 'TRADING', 500.0, 140.0, ${t.fortyFiveDaysAgo}, 150.0, ${t.twentyFiveDaysAgo}, 5000.0, 101.89, 4898.11, 'CLOSED', 'Flag breakout on daily chart', 25, NULL)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (2, 13, 'PAYTM', 'One97 Communications Ltd', 'EQUITY', 'SWING', 'TRADING', 100.0, 420.0, ${t.thirtyFiveDaysAgo}, 400.0, ${t.fifteenDaysAgo}, -2000.0, 85.50, -2085.50, 'CLOSED', 'Support breakdown, disciplined cut', 27, NULL)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (3, 13, 'SBIN', 'State Bank of India', 'EQUITY', 'SWING', 'TRADING', 100.0, 820.0, ${t.sevenDaysAgo}, 0.0, NULL, 0.0, 52.30, 0.0, 'OPEN', 'PSU bank earnings run-up setup', 29, NULL)"
        )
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
                    "VALUES (6, 13, 'TCS', 'Tata Consultancy Services', 'EQUITY', 'BUY', 'LONG_TERM', 100.0, 3200.0, ${t.fourHundredDaysAgo}, 0.0, NULL, 0.0, 11.20, 0.0, 'CLOSED', 'Delivery bluechip core (>365 days)', NULL, NULL)"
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
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (12, 13, 'INFY', 'Infosys Ltd', 'EQUITY', 'SWING', 'TRADING', 50.0, 1420.0, ${t.fiveDaysAgo}, 0.0, NULL, 0.0, 0.0, 0.0, 'CANCELLED', 'Limit order cancelled before execution', NULL, NULL)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO investment_trades (id, account_id, symbol, company_name, asset_type, trade_type, intent_tag, quantity, entry_price, trade_timestamp, exit_price, exit_timestamp, gross_pnl, total_charges, net_pnl, trade_status, notes, journal_id, sinking_fund_asset_id) " +
                    "VALUES (13, 14, 'PARAG_PARIKH', 'Parag Parikh Flexi Cap Direct', 'MUTUAL_FUND', 'SELL', 'LONG_TERM', 50.0, 65.20, ${t.thirtyDaysAgo}, 78.45, ${t.twentyDaysAgo}, 662.50, 0.0, 662.50, 'CLOSED', 'Partial rebalancing delivery liquidation', NULL, NULL)"
        )
    }

    private fun seedCorporateActions(db: SupportSQLiteDatabase, t: DatabaseSeeder.SeederTimeline) {
        db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (1, 1, 'DIVIDEND', ${t.twentyDaysAgo}, 1.0, 1.0, 10.0, 0.0, 37, 'Reliance Rs 10 per share final dividend')")
        db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (2, 3, 'STOCK_SPLIT', ${t.thirtyFiveDaysAgo}, 2.0, 1.0, 0.0, 15.0, NULL, 'TCS 1:2 Sub-division split')")
        db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (3, 1, 'BONUS_SHARES', ${t.fiftyEightDaysAgo}, 1.0, 1.0, 0.0, 15.0, NULL, 'Reliance 1:1 Bonus share allotment')")
        db.execSQL("INSERT OR REPLACE INTO corporate_actions (id, position_id, action_type, timestamp, ratio_numerator, ratio_denominator, cash_amount, quantity_delta, journal_id, notes) VALUES (4, 5, 'RIGHTS_ISSUE', ${t.thirtyDaysAgo}, 1.0, 1.0, 0.0, 10.0, NULL, 'Nifty ETF Rights subscription')")
    }

    private fun seedDebtLoans(db: SupportSQLiteDatabase, t: DatabaseSeeder.SeederTimeline) {
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (1, 19, NULL, 'Rahul Sharma', 'LENT_TO_OTHER', 15000.0, 0.0, NULL, NULL, ${t.thirtyDaysAgo}, ${t.inTwentyFiveDays}, NULL, 'ACTIVE', 'Personal zero-interest loan for laptop repair')"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (2, 20, NULL, 'Priya Patel', 'LENT_TO_OTHER', 8000.0, 0.0, NULL, NULL, ${t.fortyFiveDaysAgo}, ${t.fifteenDaysAgo}, NULL, 'DEFAULTED', 'Urgent medical aid loan; overdue notice triggered')"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (3, 21, NULL, 'Vikram Singh', 'LENT_TO_OTHER', 25000.0, 0.0, NULL, NULL, ${t.seventyDaysAgo}, ${t.tenDaysAgo}, NULL, 'SETTLED', 'Emergency travel loan completely repaid')"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (4, 25, NULL, 'Amit Verma', 'BORROWED_FROM_OTHER', 12000.0, 0.0, NULL, NULL, ${t.thirtyDaysAgo}, ${t.inTwelveDays}, NULL, 'ACTIVE', 'Pending design review milestone fee payable')"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (5, 24, 3, 'HDFC Bank Ltd', 'FORMAL_LOAN', 500000.0, 8.75, 60, 5, ${t.seventyFiveDaysAgo}, ${t.inFourYears}, 13500.0, 'ACTIVE', 'Car purchase financing with 8.75% fixed interest')"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO debt_loans (id, account_id, asset_id, counterparty_name, debt_type, principal_amount, interest_rate, tenure_months, payment_due_day, start_date, due_date, emi_amount, status, notes) " +
                    "VALUES (6, 23, NULL, 'FPL Technologies / OneCard', 'CREDIT_CARD', 18500.0, 36.0, NULL, 8, ${t.fortyDaysAgo}, ${t.inTwelveDays}, NULL, 'ACTIVE', 'Revolving credit card debt facility')"
        )
    }

    private fun seedFinancialGoals(db: SupportSQLiteDatabase, t: DatabaseSeeder.SeederTimeline) {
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

    private fun seedTransactionBookmarks(
        db: SupportSQLiteDatabase,
        t: DatabaseSeeder.SeederTimeline
    ) {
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

    private fun seedRecurringTransactions(
        db: SupportSQLiteDatabase,
        t: DatabaseSeeder.SeederTimeline
    ) {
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
        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (7, 'Daily Metro Transit Pass', 80.0, 7, 6, 3, 'DAILY', 1, ${t.inFiveDays}, 1, 0, 0, 'Daily office metro transit pass', ${t.seventyFiveDaysAgo})"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (8, 'Weekend Farm Fresh Groceries', 2500.0, 10, 34, 4, 'WEEKLY', 1, ${t.inFiveDays}, 1, 0, 1, 'Weekly organic groceries restock', ${t.seventyFiveDaysAgo})"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (9, 'Bi-Weekly UI Retainer Retainer', 20000.0, 48, 10, NULL, 'BI_WEEKLY', 1, ${t.inTwelveDays}, 1, 0, 1, 'Bi-weekly freelance design retainer', ${t.seventyFiveDaysAgo})"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (10, 'Quarterly Advance Tax Installment', 15000.0, 10, 8, NULL, 'QUARTERLY', 1, ${t.inNinetyDays}, 1, 0, 1, 'Statutory advance tax quarterly installment', ${t.seventyFiveDaysAgo})"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO recurring_transactions (id, title, amount, from_account_id, to_account_id, envelope_id, frequency, `interval`, next_due_date, is_active, auto_post, is_reminder_enabled, notes, created_at) " +
                    "VALUES (11, 'Vehicle Comprehensive Insurance', 18500.0, 10, 43, 7, 'YEARLY', 1, ${t.inTwoHundredNinetyDays}, 1, 0, 1, 'Annual comprehensive motor insurance premium', ${t.seventyFiveDaysAgo})"
        )
    }

    private fun seedAccountFiscalSnapshots(
        db: SupportSQLiteDatabase,
        t: DatabaseSeeder.SeederTimeline
    ) {
        val fy2025Start = t.seventyFiveDaysAgo - 365 * t.oneDayMs
        val fy2025End = t.seventyFiveDaysAgo - t.oneDayMs

        db.execSQL("INSERT OR REPLACE INTO account_fiscal_snapshots (id, account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (1, 10, '2024-2025', $fy2025Start, $fy2025End, 0.0, 150000.0, 30000.0, 120000.0, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO account_fiscal_snapshots (id, account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (2, 7, '2024-2025', $fy2025Start, $fy2025End, 0.0, 8000.0, 3000.0, 5000.0, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO account_fiscal_snapshots (id, account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (3, 1, '2024-2025', $fy2025Start, $fy2025End, 0.0, 0.0, 610000.0, 610000.0, 1, ${t.now})")
        db.execSQL("INSERT OR REPLACE INTO account_fiscal_snapshots (id, account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (4, 27, '2024-2025', $fy2025Start, $fy2025End, 0.0, 60000.0, 15000.0, 45000.0, 1, ${t.now})")
    }

    private fun seedCustomTaxTemplates(
        db: SupportSQLiteDatabase,
        t: DatabaseSeeder.SeederTimeline
    ) {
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
