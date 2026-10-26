package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey

/**
 * High-performance full-text search index across transaction descriptions, reference numbers, and notes.
 * Compatible with all Android API levels (24+) using SQLite FTS4 virtual table.
 */
@Fts4
@Entity(tableName = "transactions_fts")
data class TransactionFtsEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowid: Long,

    @ColumnInfo(name = "description")
    val description: String,

    @ColumnInfo(name = "reference_no")
    val referenceNo: String,

    @ColumnInfo(name = "notes")
    val notes: String
)
