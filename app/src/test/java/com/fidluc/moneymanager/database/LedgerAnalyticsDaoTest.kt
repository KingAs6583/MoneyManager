package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class LedgerAnalyticsDaoTest : BaseDatabaseTest() {

    private fun localTime(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            clear()
            set(year, monthZeroBased, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun categorySpendingAndIncomeBetween_includesNetNegativeRefundCategories_andExcludesZeroNet() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val refundExpId = accountDao.insertAccount(
                AccountEntity(
                    name = "Shopping",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val zeroExpId = accountDao.insertAccount(
                AccountEntity(
                    name = "Offset Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val chargebackIncId = accountDao.insertAccount(
                AccountEntity(
                    name = "Freelance",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )
            val zeroIncId = accountDao.insertAccount(
                AccountEntity(
                    name = "Offset Income",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )

            val start = localTime(2026, Calendar.JUNE, 1, 0, 0)
            val end = localTime(2026, Calendar.JUNE, 30, 23, 59)

            // Expense refund-only: Credit Expense 250 -> net -250
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = localTime(2026, Calendar.JUNE, 5, 10, 0),
                    description = "Refund"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 250.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = refundExpId,
                        amount = 250.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Expense netted to zero: +100 then -100
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = localTime(2026, Calendar.JUNE, 6, 10, 0),
                    description = "Buy"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = zeroExpId,
                        amount = 100.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 100.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = localTime(2026, Calendar.JUNE, 6, 12, 0),
                    description = "Full refund"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 100.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = zeroExpId,
                        amount = 100.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Income chargeback-only: Debit Income 180 -> net -180
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = localTime(2026, Calendar.JUNE, 7, 10, 0),
                    description = "Chargeback"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = chargebackIncId,
                        amount = 180.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 180.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Income netted to zero: +300 then -300
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = localTime(2026, Calendar.JUNE, 8, 10, 0),
                    description = "Payment"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 300.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = zeroIncId,
                        amount = 300.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = localTime(2026, Calendar.JUNE, 8, 12, 0),
                    description = "Reversal"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = zeroIncId,
                        amount = 300.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 300.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val expenses = ledgerAnalyticsDao.observeCategorySpendingBetween(start, end).first()
            val shopping = expenses.firstOrNull { it.categoryId == refundExpId }
            assertNotNull("Expected net-negative expense category to be included", shopping)
            assertEquals(-250.0, shopping!!.totalAmount, 0.001)
            assertFalse(
                "Expected zero-net expense category to be excluded",
                expenses.any { it.categoryId == zeroExpId })

            val incomes = ledgerAnalyticsDao.observeCategoryIncomeBetween(start, end).first()
            val freelance = incomes.firstOrNull { it.categoryId == chargebackIncId }
            assertNotNull("Expected net-negative income category to be included", freelance)
            assertEquals(-180.0, freelance!!.totalAmount, 0.001)
            assertFalse(
                "Expected zero-net income category to be excluded",
                incomes.any { it.categoryId == zeroIncId })
        }

    @Test
    fun monthlySpendingAndIncomeBetween_filtersAggregateAcrossBuckets_notSingleBucket() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val expId = accountDao.insertAccount(
            AccountEntity(
                name = "Dining",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val incId = accountDao.insertAccount(
            AccountEntity(
                name = "Consulting",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )

        val start = localTime(2026, Calendar.JUNE, 1, 0, 0)
        val end = localTime(2026, Calendar.JULY, 31, 23, 59)

        // June (2026-06): two distinct 15-min buckets that sum to 0.0 (must be excluded)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = localTime(2026, Calendar.JUNE, 10, 10, 0),
                description = "Exp +200"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expId,
                    amount = 200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = localTime(2026, Calendar.JUNE, 10, 10, 30),
                description = "Exp -200"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expId,
                    amount = 200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = localTime(2026, Calendar.JUNE, 11, 10, 0),
                description = "Inc +400"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 400.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = incId,
                    amount = 400.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = localTime(2026, Calendar.JUNE, 11, 10, 30),
                description = "Inc -400"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = incId,
                    amount = 400.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 400.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // July (2026-07): two distinct 15-min buckets with net negative -50 (expense) and -75 (income)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = localTime(2026, Calendar.JULY, 10, 10, 0),
                description = "Exp +100"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expId,
                    amount = 100.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 100.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = localTime(2026, Calendar.JULY, 10, 10, 30),
                description = "Exp -150"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 150.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expId,
                    amount = 150.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = localTime(2026, Calendar.JULY, 11, 10, 0),
                description = "Inc +100"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 100.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = incId,
                    amount = 100.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = localTime(2026, Calendar.JULY, 11, 10, 30),
                description = "Inc -175"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = incId,
                    amount = 175.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 175.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val monthlyExp = ledgerAnalyticsDao.observeMonthlySpendingBetween(start, end).first()
        assertFalse(
            "Zero-sum month 2026-06 must be excluded",
            monthlyExp.any { it.monthKey == "2026-06" })
        assertTrue(monthlyExp.any { it.monthKey == "2026-07" })
        assertEquals(-50.0, monthlyExp.first { it.monthKey == "2026-07" }.total, 0.001)

        val monthlyInc = ledgerAnalyticsDao.observeMonthlyIncomeBetween(start, end).first()
        assertFalse(
            "Zero-sum month 2026-06 must be excluded",
            monthlyInc.any { it.monthKey == "2026-06" })
        assertTrue(monthlyInc.any { it.monthKey == "2026-07" })
        assertEquals(-75.0, monthlyInc.first { it.monthKey == "2026-07" }.total, 0.001)
    }
}
