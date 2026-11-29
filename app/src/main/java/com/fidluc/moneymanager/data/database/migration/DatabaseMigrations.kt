package com.fidluc.moneymanager.data.database.migration

import androidx.room.migration.Migration

/**
 * Schema migrations holder for MoneyManager Room database.
 * Pre-production baseline: Database is initialized at version 1 (no migrations required).
 */
object DatabaseMigrations {

    /**
     * Pre-production baseline: empty migration array.
     * All 19 Room entities define the unified schema baseline at version 1.
     */
    val ALL_MIGRATIONS: Array<Migration> = emptyArray()
}
