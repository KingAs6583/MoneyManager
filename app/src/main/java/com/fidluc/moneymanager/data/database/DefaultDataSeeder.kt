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
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (1, 'Opening Balances Equity', 'EQUITY', 'CAPITAL', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (2, 'Retained Earnings Equity', 'EQUITY', 'CAPITAL', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")

        // 2. Default Income Categories (Fixed enum sub_type: INCOME_CATEGORY)
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (3, 'Salary & Wages', 'INCOME', 'INCOME_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")

        // 3. Default Expense Categories (Fixed enum sub_type: EXPENSE_CATEGORY)
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (4, 'Food & Dining', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (5, 'Housing & Utilities', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (6, 'Transportation', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")

        // 4. Default Liquid Asset Accounts (Cash Wallet & Primary Bank Account)
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (7, 'Cash Wallet', 'ASSET', 'CASH', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (10, 'Primary Bank Account', 'ASSET', 'BANK', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")

        // 5. Default Tax Asset & Expense Accounts
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (8, 'Advance / Estimated Tax', 'ASSET', 'RECEIVABLE', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (9, 'Tax Withholding / Receivable', 'ASSET', 'RECEIVABLE', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (50, 'Income Tax Expense', 'EXPENSE', 'EXPENSE_CATEGORY', NULL, 1, '$currencyCode', $timestamp, $timestamp, 1)")

        // 6. Default Virtual Envelopes with valid enum classifications
        db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at, envelope_type, rollover_mode, is_protected) VALUES (1, 'Emergency Fund', '#FFB74D', 'emergency', 0.0, 0.0, 0, 0, $timestamp, 'SAVINGS_GOAL', 'ACCUMULATE', 1)")
        db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at, envelope_type, rollover_mode, is_protected) VALUES (2, 'General Reserve', '#E57373', 'policy', 10000.0, 100000.0, 1, 0, $timestamp, 'ASSET_RESERVE', 'ACCUMULATE', 0)")

    }
}
