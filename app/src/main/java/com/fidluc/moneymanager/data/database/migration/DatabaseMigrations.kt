package com.fidluc.moneymanager.data.database.migration

import androidx.room.migration.Migration

/**
 * Schema migrations holder for MoneyManager Room database.
 * Baseline schema initialized at Version 1 for clean fresh installations.
 */
object DatabaseMigrations {

    /**
     * All migrations to be registered with RoomDatabase.Builder.addMigrations(*ALL_MIGRATIONS).
     */
    val ALL_MIGRATIONS: Array<Migration> = emptyArray()
}


