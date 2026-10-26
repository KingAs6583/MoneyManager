package com.fidluc.moneymanager.data.database.migration

import androidx.room.migration.Migration

/**
 * Versioned schema migrations holder for MoneyManager Room database.
 * Enforces zero-loss, DDL-only schema evolution per room-database-optimization rules.
 */
object DatabaseMigrations {

    /**
     * All migrations to be registered with RoomDatabase.Builder.addMigrations(*ALL_MIGRATIONS).
     * Currently starting at Version 1.
     */
    val ALL_MIGRATIONS: Array<Migration> = arrayOf(
        // Future migrations (e.g. MIGRATION_1_2) will be registered here when in production.
    )
}


