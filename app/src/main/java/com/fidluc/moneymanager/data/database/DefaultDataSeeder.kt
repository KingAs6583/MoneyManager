package com.fidluc.moneymanager.data.database

import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper

object DefaultDataSeeder {
    fun injectProductionDefaults(
        db: SupportSQLiteDatabase,
        currencyCode: String = LocaleCurrencyHelper.getDefaultCurrencyCode(),
    ) {
        val timestamp = System.currentTimeMillis()

        // 1. Mandatory System Accounts (EQUITY)
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (1, 'Opening Balances Equity', 'EQUITY', 'CAPITAL', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (2, 'Retained Earnings Equity', 'EQUITY', 'CAPITAL', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")

        // 2. Default Income Categories (Fixed enum sub_type: INCOME_CATEGORY)
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (3, 'Salary & Wages', 'INCOME', 'INCOME_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")

        // 3. Default Expense Categories (Fixed enum sub_type: EXPENSE_CATEGORY)
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (4, 'Food & Dining', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (5, 'Housing & Utilities', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (6, 'Transportation', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (55, 'Tax & Statutory', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (56, 'Finance & Debt', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (12, 'Loan Interest & Finance Charges', 'EXPENSE', 'EXPENSE_CATEGORY', 56, 1, '$currencyCode', $timestamp, $timestamp, 1)")

        // 4. Default Liquid Asset Account (Cash Wallet) & Neutral Tax Accounts
        // NOTE: No bank account is seeded by default; user creates their bank during onboarding or in Accounts Hub.
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (7, 'Cash Wallet', 'ASSET', 'CASH', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (8, 'Advance Tax', 'ASSET', 'RECEIVABLE', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (9, 'Tax Withholding', 'ASSET', 'RECEIVABLE', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (11, 'Income Tax Expense', 'EXPENSE', 'EXPENSE_CATEGORY', 55, 1, '$currencyCode', $timestamp, $timestamp, 1)")

        // 4b. Starter Passive Income & Utilities Subcategories (aligned with SystemCategoryProvisioner, IDs >= 57)
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (57, 'Investment & Passive Income', 'INCOME', 'INCOME_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (58, 'Dividend Income', 'INCOME', 'INCOME_CATEGORY', 57, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (59, 'Interest Income', 'INCOME', 'INCOME_CATEGORY', 57, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (60, 'Rewards & Cashback', 'INCOME', 'INCOME_CATEGORY', 57, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (61, 'Electricity', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (62, 'Water', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT OR IGNORE INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (63, 'Mobile & Internet', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 1, '$currencyCode', $timestamp, $timestamp, 1)")

        // 5. Default Virtual Envelopes with valid enum classifications
        db.execSQL("INSERT OR IGNORE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at, envelope_type, rollover_mode, is_protected, updated_at) VALUES (1, 'Emergency Fund', '#FFB74D', 'emergency', 0.0, 0.0, 0, 0, $timestamp, 'SAVINGS_GOAL', 'ACCUMULATE', 1, $timestamp)")
        db.execSQL("INSERT OR IGNORE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at, envelope_type, rollover_mode, is_protected, updated_at) VALUES (2, 'General Reserve', '#E57373', 'policy', 10000.0, 100000.0, 1, 0, $timestamp, 'ASSET_RESERVE', 'ACCUMULATE', 0, $timestamp)")
        db.execSQL("INSERT OR IGNORE INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at, envelope_type, rollover_mode, is_protected, updated_at) VALUES (3, 'Living Essentials', '#4CAF50', 'shopping_bag', 25000.0, 0.0, 2, 0, $timestamp, 'SPENDING', 'SWEEP_TO_POOL', 0, $timestamp)")

        // 6. Default Starter Transaction Templates (1-Tap Bookmarks using seeded accounts)
        db.execSQL("INSERT OR IGNORE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at, updated_at) VALUES (1, 'Cash Food & Dining', 0.0, 'EXPENSE', 7, 4, 3, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Quick cash food expense', 0, $timestamp, $timestamp)")
        db.execSQL("INSERT OR IGNORE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at, updated_at) VALUES (2, 'Cash Groceries', 0.0, 'EXPENSE', 7, 4, 3, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Quick cash grocery purchase', 1, $timestamp, $timestamp)")
        db.execSQL("INSERT OR IGNORE INTO transaction_bookmarks (id, title, amount, transaction_type, from_account_id, to_account_id, envelope_id, has_tax, tax_rate, tax_mode, tax_account_id, inherit_tax_from_profile, notes, order_index, created_at, updated_at) VALUES (3, 'Cash Salary Receipt', 0.0, 'INCOME', 3, 7, 3, 0, 0.0, 'EXCLUSIVE', NULL, 0, 'Direct cash salary receipt', 2, $timestamp, $timestamp)")

        // 7. Statutory & Regional Tax Profiles (International Multi-Jurisdiction Engine)
        val inNewSlabs =
            "[{\"upTo\":300000.0,\"rate\":0.0},{\"upTo\":700000.0,\"rate\":5.0},{\"upTo\":1000000.0,\"rate\":10.0},{\"upTo\":1200000.0,\"rate\":15.0},{\"upTo\":1500000.0,\"rate\":20.0},{\"upTo\":1.7976931348623157E308,\"rate\":30.0}]"
        val inOldSlabs =
            "[{\"upTo\":250000.0,\"rate\":0.0},{\"upTo\":500000.0,\"rate\":5.0},{\"upTo\":1000000.0,\"rate\":20.0},{\"upTo\":1.7976931348623157E308,\"rate\":30.0}]"
        val inAdvanceSchedule =
            "[{\"quarter\":\"Q1\",\"month\":6,\"day\":15,\"pct\":15.0},{\"quarter\":\"Q2\",\"month\":9,\"day\":15,\"pct\":45.0},{\"quarter\":\"Q3\",\"month\":12,\"day\":15,\"pct\":75.0},{\"quarter\":\"Q4\",\"month\":3,\"day\":15,\"pct\":100.0}]"

        val usSlabs =
            "[{\"upTo\":11600.0,\"rate\":10.0},{\"upTo\":47150.0,\"rate\":12.0},{\"upTo\":100525.0,\"rate\":22.0},{\"upTo\":191950.0,\"rate\":24.0},{\"upTo\":243725.0,\"rate\":32.0},{\"upTo\":609350.0,\"rate\":35.0},{\"upTo\":1.7976931348623157E308,\"rate\":37.0}]"
        val usAdvanceSchedule =
            "[{\"quarter\":\"Q1\",\"month\":4,\"day\":15,\"pct\":25.0},{\"quarter\":\"Q2\",\"month\":6,\"day\":15,\"pct\":50.0},{\"quarter\":\"Q3\",\"month\":9,\"day\":15,\"pct\":75.0},{\"quarter\":\"Q4\",\"month\":1,\"day\":15,\"pct\":100.0}]"

        val ukSlabs =
            "[{\"upTo\":50270.0,\"rate\":20.0},{\"upTo\":125140.0,\"rate\":40.0},{\"upTo\":1.7976931348623157E308,\"rate\":45.0}]"
        val ukAdvanceSchedule =
            "[{\"quarter\":\"Q1\",\"month\":4,\"day\":30,\"pct\":25.0},{\"quarter\":\"Q2\",\"month\":7,\"day\":31,\"pct\":50.0},{\"quarter\":\"Q3\",\"month\":10,\"day\":31,\"pct\":75.0},{\"quarter\":\"Q4\",\"month\":1,\"day\":31,\"pct\":100.0}]"

        val universalSlabs =
            "[{\"upTo\":50000.0,\"rate\":0.0},{\"upTo\":1.7976931348623157E308,\"rate\":15.0}]"

        db.execSQL(
            "INSERT OR IGNORE INTO tax_templates (id, display_name, country_code, currency_code, is_custom, is_default, fiscal_year_start_month, standard_deduction, income_tax_brackets_json, zero_tax_rebate_limit, cess_or_surtax_pct, equity_holding_period_days, other_asset_holding_period_days, stcg_rate, ltcg_rate, ltcg_annual_exemption, advance_tax_threshold, advance_tax_schedule_json, default_indirect_tax_rate, default_indirect_tax_mode, indirect_tax_name, default_withholding_rate, withholding_tax_name, created_at, updated_at) " +
                    "VALUES ('in_new_2024', 'India - New Regime (Sec 115BAC)', 'IN', 'INR', 0, 1, 4, 75000.0, '$inNewSlabs', 700000.0, 4.0, 365, 730, 0.20, 0.125, 125000.0, 10000.0, '$inAdvanceSchedule', 18.0, 'EXCLUSIVE', 'GST', 10.0, 'TDS', $timestamp, $timestamp)"
        )
        db.execSQL(
            "INSERT OR IGNORE INTO tax_templates (id, display_name, country_code, currency_code, is_custom, is_default, fiscal_year_start_month, standard_deduction, income_tax_brackets_json, zero_tax_rebate_limit, cess_or_surtax_pct, equity_holding_period_days, other_asset_holding_period_days, stcg_rate, ltcg_rate, ltcg_annual_exemption, advance_tax_threshold, advance_tax_schedule_json, default_indirect_tax_rate, default_indirect_tax_mode, indirect_tax_name, default_withholding_rate, withholding_tax_name, created_at, updated_at) " +
                    "VALUES ('in_old_2024', 'India - Old Regime (With Deductions)', 'IN', 'INR', 0, 0, 4, 50000.0, '$inOldSlabs', 500000.0, 4.0, 365, 730, 0.20, 0.125, 125000.0, 10000.0, '$inAdvanceSchedule', 18.0, 'EXCLUSIVE', 'GST', 10.0, 'TDS', $timestamp, $timestamp)"
        )
        db.execSQL(
            "INSERT OR IGNORE INTO tax_templates (id, display_name, country_code, currency_code, is_custom, is_default, fiscal_year_start_month, standard_deduction, income_tax_brackets_json, zero_tax_rebate_limit, cess_or_surtax_pct, equity_holding_period_days, other_asset_holding_period_days, stcg_rate, ltcg_rate, ltcg_annual_exemption, advance_tax_threshold, advance_tax_schedule_json, default_indirect_tax_rate, default_indirect_tax_mode, indirect_tax_name, default_withholding_rate, withholding_tax_name, created_at, updated_at) " +
                    "VALUES ('us_federal_2024', 'United States - Federal Standard', 'US', 'USD', 0, 1, 1, 14600.0, '$usSlabs', 0.0, 0.0, 365, 365, 0.22, 0.15, 0.0, 1000.0, '$usAdvanceSchedule', 0.0, 'EXCLUSIVE', 'Sales Tax', 0.0, 'Backup Withholding', $timestamp, $timestamp)"
        )
        db.execSQL(
            "INSERT OR IGNORE INTO tax_templates (id, display_name, country_code, currency_code, is_custom, is_default, fiscal_year_start_month, standard_deduction, income_tax_brackets_json, zero_tax_rebate_limit, cess_or_surtax_pct, equity_holding_period_days, other_asset_holding_period_days, stcg_rate, ltcg_rate, ltcg_annual_exemption, advance_tax_threshold, advance_tax_schedule_json, default_indirect_tax_rate, default_indirect_tax_mode, indirect_tax_name, default_withholding_rate, withholding_tax_name, created_at, updated_at) " +
                    "VALUES ('uk_hmrc_2024', 'United Kingdom - HMRC (PAYE/VAT)', 'GB', 'GBP', 0, 1, 4, 12570.0, '$ukSlabs', 0.0, 0.0, 365, 365, 0.20, 0.20, 3000.0, 1000.0, '$ukAdvanceSchedule', 20.0, 'INCLUSIVE', 'VAT', 20.0, 'PAYE', $timestamp, $timestamp)"
        )
        db.execSQL(
            "INSERT OR IGNORE INTO tax_templates (id, display_name, country_code, currency_code, is_custom, is_default, fiscal_year_start_month, standard_deduction, income_tax_brackets_json, zero_tax_rebate_limit, cess_or_surtax_pct, equity_holding_period_days, other_asset_holding_period_days, stcg_rate, ltcg_rate, ltcg_annual_exemption, advance_tax_threshold, advance_tax_schedule_json, default_indirect_tax_rate, default_indirect_tax_mode, indirect_tax_name, default_withholding_rate, withholding_tax_name, created_at, updated_at) " +
                    "VALUES ('universal_custom', 'Universal Standard Profile', 'GLOBAL', '$currencyCode', 0, 0, 1, 0.0, '$universalSlabs', 0.0, 0.0, 365, 365, 0.15, 0.10, 0.0, 0.0, '$ukAdvanceSchedule', 0.0, 'EXCLUSIVE', 'Tax', 0.0, 'Tax Withholding', $timestamp, $timestamp)"
        )
        val flatSlabs =
            "[{\"upTo\":1.7976931348623157E308,\"rate\":15.0}]"
        db.execSQL(
            "INSERT OR IGNORE INTO tax_templates (id, display_name, country_code, currency_code, is_custom, is_default, fiscal_year_start_month, standard_deduction, income_tax_brackets_json, zero_tax_rebate_limit, cess_or_surtax_pct, equity_holding_period_days, other_asset_holding_period_days, stcg_rate, ltcg_rate, ltcg_annual_exemption, advance_tax_threshold, advance_tax_schedule_json, default_indirect_tax_rate, default_indirect_tax_mode, indirect_tax_name, default_withholding_rate, withholding_tax_name, created_at, updated_at) " +
                    "VALUES ('universal_flat_15', 'Flat 15% Universal Benchmark', 'GLOBAL', '$currencyCode', 0, 0, 1, 0.0, '$flatSlabs', 0.0, 0.0, 365, 365, 0.15, 0.15, 0.0, 0.0, '[]', 0.0, 'EXCLUSIVE', 'Flat Tax', 0.0, 'Withholding', $timestamp, $timestamp)"
        )

    }
}
