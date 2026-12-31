package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Dedicated Room entity representing closed Fiscal Year snapshots for accounts.
 *
 * Stores closing balances for Real & Personal Accounts (Assets, Liabilities, Equity)
 * and year-end closed figures for Nominal Accounts (Income & Expense).
 *
 * Enables hybrid balance queries:
 * Current Balance = Snapshot Closing Balance (Last Closed FY) + Delta(Current FY Entries)
 * Reducing database scan volume by over 98% as transaction volume scales across years.
 */
@Entity(
    tableName = "account_fiscal_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(
            value = ["account_id", "fiscal_year"],
            unique = true,
            name = "index_snapshot_account_fy"
        )
    ]
)
data class AccountFiscalSnapshotEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "account_id")
    val accountId: Long,

    @ColumnInfo(name = "fiscal_year")
    val fiscalYear: String, // e.g. "2024-2025" or "2025"

    @ColumnInfo(name = "fy_start_timestamp")
    val fyStartTimestamp: Long, // e.g. 01 April 2024 00:00:00

    @ColumnInfo(name = "fy_end_timestamp")
    val fyEndTimestamp: Long, // e.g. 31 March 2025 23:59:59

    @ColumnInfo(name = "opening_balance", defaultValue = "0.0")
    val openingBalance: Double = 0.0,

    @ColumnInfo(name = "total_debit", defaultValue = "0.0")
    val totalDebit: Double = 0.0,

    @ColumnInfo(name = "total_credit", defaultValue = "0.0")
    val totalCredit: Double = 0.0,

    @ColumnInfo(name = "closing_balance", defaultValue = "0.0")
    val closingBalance: Double = 0.0,

    @ColumnInfo(name = "is_closed", defaultValue = "1")
    val isClosed: Boolean = true, // 1 = Closed/Locked, 0 = Active/Draft

    @ColumnInfo(name = "is_pruned", defaultValue = "0")
    val isPruned: Boolean = false, // 1 = FY entries pruned after export, 0 = Export-only or active

    @ColumnInfo(name = "last_recalculated_at")
    val lastRecalculatedAt: Long = System.currentTimeMillis()
)
