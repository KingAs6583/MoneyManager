package com.fidluc.moneymanager.data.database.migration

import androidx.room.migration.Migration

/**
 * Schema migrations holder for MoneyManager Room database.
 * App is in pre-release development; database version is pinned to 1 with zero migrations.
 */
object DatabaseMigrations {

    /**
     * All migrations to be registered with RoomDatabase.Builder.addMigrations(*ALL_MIGRATIONS).
     */
    val ALL_MIGRATIONS: Array<Migration> = emptyArray()
}


