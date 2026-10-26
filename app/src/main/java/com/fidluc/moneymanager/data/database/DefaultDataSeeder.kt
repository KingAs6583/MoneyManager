package com.fidluc.moneymanager.data.database

import androidx.sqlite.db.SupportSQLiteDatabase

object DefaultDataSeeder {
    fun injectProductionDefaults(db: SupportSQLiteDatabase) {
        val timestamp = System.currentTimeMillis()

        // 1. Mandatory System Accounts (EQUITY)
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (1, 'Opening Balances Equity', 'EQUITY', 'CAPITAL', NULL, 1, 'INR', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (2, 'Retained Earnings Equity', 'EQUITY', 'CAPITAL', NULL, 1, 'INR', $timestamp, $timestamp, 1)")

        // 2. Default Income Categories
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (3, 'Salary', 'INCOME', 'WAGES', NULL, 1, 'INR', $timestamp, $timestamp, 1)")

        // 3. Default Expense Categories
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (4, 'Food', 'EXPENSE', 'LIVING_EXPENSE', NULL, 1, 'INR', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (5, 'Housing & Utilities', 'EXPENSE', 'LIVING_EXPENSE', NULL, 1, 'INR', $timestamp, $timestamp, 1)")
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (6, 'Transportation', 'EXPENSE', 'LIVING_EXPENSE', NULL, 1, 'INR', $timestamp, $timestamp, 1)")

        // 4. Default Liquid Asset Account (Physical Wallet / Cash)
        db.execSQL("INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, created_at, updated_at, include_in_net_worth) VALUES (7, 'Cash in Hand', 'ASSET', 'CASH', NULL, 1, 'INR', $timestamp, $timestamp, 1)")

        // 5. Default Envelopes
        db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at) VALUES (1, 'Emergency Fund', '#FFB74D', 'emergency', 0.0, 0.0, 0, 0, $timestamp)")
        db.execSQL("INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at) VALUES (2, 'Taxes Reserve', '#E57373', 'policy', 0.0, 0.0, 1, 0, $timestamp)")
    }
}