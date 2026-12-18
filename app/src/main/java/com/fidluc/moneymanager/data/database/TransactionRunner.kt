package com.fidluc.moneymanager.data.database

/**
 * Least-privilege abstraction for running multi-table repository operations inside
 * a single atomic database transaction without exposing [MoneyManagerDatabase].
 */
interface TransactionRunner {
    suspend fun <T> run(block: suspend () -> T): T
}
