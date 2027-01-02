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

    @Test
    fun observeCashDispositionBetween_excludesEquityOpeningAndCardRefunds() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val equityId = accountDao.insertAccount(
            AccountEntity(
                name = "Opening Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )
        val securityId = accountDao.insertAccount(
            AccountEntity(
                name = "Portfolio: INFY",
                type = AccountType.ASSET,
                subType = AccountSubType.SECURITY_HOLDING
            )
        )
        val cardId = accountDao.insertAccount(
            AccountEntity(
                name = "Visa Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val expenseId = accountDao.insertAccount(
            AccountEntity(
                name = "Shopping",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        val ts = localTime(2026, Calendar.AUGUST, 10, 12, 0)
        val start = localTime(2026, Calendar.AUGUST, 1, 0, 0)
        val end = localTime(2026, Calendar.AUGUST, 31, 23, 59)

        // 1. Opening balance security debit (MUST be excluded)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "Opening INFY"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = securityId,
                    amount = 5000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = equityId,
                    amount = 5000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // 2. Cash-funded security buy (MUST be included: 2000)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts + 1000, description = "Buy INFY"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = securityId,
                    amount = 2000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 2000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // 3. Credit card refund offsetting expense (MUST be excluded)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts + 2000, description = "Amazon refund"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = cardId,
                    amount = 450.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expenseId,
                    amount = 450.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // 4. Cash-funded credit card bill payment (MUST be included: 1200)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts + 3000, description = "Pay Visa bill"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = cardId,
                    amount = 1200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 1200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val disposition = ledgerAnalyticsDao.observeCashDispositionBetween(start, end).first()
        assertEquals(2000.0, disposition.investedAmount, 0.001)
        assertEquals(1200.0, disposition.debtPaidAmount, 0.001)
    }

    @Test
    fun observeCategorySpendingBetween_ignoresArchivedEnvelopeBudgetTarget() = runTest {
        val archivedEnvId = envelopeDao.insertEnvelope(
            com.fidluc.moneymanager.data.database.entity.EnvelopeEntity(
                name = "Old Dining Budget",
                targetMonthlyBudget = 8000.0,
                isArchived = true
            )
        )
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val diningId = accountDao.insertAccount(
            AccountEntity(
                name = "Dining Out",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY,
                defaultEnvelopeId = archivedEnvId
            )
        )
        val ts = localTime(2026, Calendar.SEPTEMBER, 5, 19, 0)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "Dinner"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = diningId,
                    amount = 500.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 500.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val rows = ledgerAnalyticsDao.observeCategorySpendingBetween(
            localTime(2026, Calendar.SEPTEMBER, 1, 0, 0),
            localTime(2026, Calendar.SEPTEMBER, 30, 23, 59)
        ).first()
        assertEquals(1, rows.size)
        assertEquals(500.0, rows[0].totalAmount, 0.001)
        assertEquals(0.0, rows[0].budgetTargetMonthly, 0.001)
    }

    @Test
    fun observeMonthlyNetWorthDeltaBetween_capturesEquityOpeningBalanceInEntryMonth() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Primary Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK,
                includeInNetWorth = true
            )
        )
        val equityId = accountDao.insertAccount(
            AccountEntity(
                name = "Opening Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )
        val cardId = accountDao.insertAccount(
            AccountEntity(
                name = "Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD,
                includeInNetWorth = true
            )
        )
        val excludedCardId = accountDao.insertAccount(
            AccountEntity(
                name = "Excluded Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD,
                includeInNetWorth = false
            )
        )

        val octTs = localTime(2026, Calendar.OCTOBER, 5, 10, 0)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = octTs, description = "Opening Bank"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 10000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = equityId,
                    amount = 10000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = octTs + 1000, description = "Opening Card"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = equityId,
                    amount = 1500.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = cardId,
                    amount = 1500.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = octTs + 2000, description = "Excluded Card Opening"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = equityId,
                    amount = 900.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = excludedCardId,
                    amount = 900.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val deltas = ledgerAnalyticsDao.observeMonthlyNetWorthDeltaBetween(
            localTime(2026, Calendar.SEPTEMBER, 1, 0, 0),
            localTime(2026, Calendar.OCTOBER, 31, 23, 59)
        ).first()
        assertEquals(1, deltas.size)
        assertEquals("2026-10", deltas[0].monthKey)
        assertEquals(8500.0, deltas[0].total, 0.001)
    }

    @Test
    fun cashDisposition_capsCardRepaymentAtActualBankCreditWhenCombinedWithCashback() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val cardId = accountDao.insertAccount(
            AccountEntity(
                name = "Credit Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val expenseId = accountDao.insertAccount(
            AccountEntity(
                name = "Shopping",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        val ts = localTime(2026, Calendar.NOVEMBER, 10, 12, 0)
        // Debit Credit Card 1000 = Credit Bank 800 + Credit Expense (cashback/rebate) 200
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "Card Payment with Cashback"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = cardId,
                    amount = 1000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 800.0,
                    entryType = EntryType.CREDIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expenseId,
                    amount = 200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val result = ledgerAnalyticsDao.observeCashDispositionBetween(
            localTime(2026, Calendar.NOVEMBER, 1, 0, 0),
            localTime(2026, Calendar.NOVEMBER, 30, 23, 59)
        ).first()
        assertEquals(0.0, result.investedAmount, 0.001)
        assertEquals(800.0, result.debtPaidAmount, 0.001)
    }

    @Test
    fun observeAccountCategorySlicesInRange_includesRefundOnlyAndExcludesZeroNet() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Main Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val refundExpId = accountDao.insertAccount(
            AccountEntity(
                name = "Refund Only Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val zeroExpId = accountDao.insertAccount(
            AccountEntity(
                name = "Zero Net Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val chargebackIncId = accountDao.insertAccount(
            AccountEntity(
                name = "Chargeback Income",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )

        val ts = localTime(2026, Calendar.NOVEMBER, 10, 12, 0)
        // Refund-only expense: CREDIT expense 300, DEBIT bank 300
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "Store Refund"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 300.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = refundExpId,
                    amount = 300.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // Chargeback-only income: DEBIT income 120, CREDIT bank 120
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "Income Chargeback"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = chargebackIncId,
                    amount = 120.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 120.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // Zero-net expense: +200 then -200
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "Buy"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = zeroExpId,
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
            JournalEntryEntity(timestamp = ts + 60_000L, description = "Full Return"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = zeroExpId,
                    amount = 200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val slices = ledgerAnalyticsDao.observeAccountCategorySlicesInRange(
            accountId = bankId,
            startTime = localTime(2026, Calendar.NOVEMBER, 1, 0, 0),
            endTime = localTime(2026, Calendar.NOVEMBER, 30, 23, 59)
        ).first()

        assertEquals(2, slices.size)
        assertFalse(slices.any { it.categoryId == zeroExpId })
        assertEquals(-300.0, slices.first { it.categoryId == refundExpId }.totalAmount, 0.001)
        assertEquals(-120.0, slices.first { it.categoryId == chargebackIncId }.totalAmount, 0.001)
    }

    @Test
    fun observeAccountCategorySlicesInRange_includesTransfersPeopleCardAndEquityWithSubTypes() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Main Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val otherBankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Savings Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val friendId = accountDao.insertAccount(
                AccountEntity(
                    name = "Rahul",
                    type = AccountType.ASSET,
                    subType = AccountSubType.RECEIVABLE
                )
            )
            val cardId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Card",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.CREDIT_CARD
                )
            )
            val equityId = accountDao.insertAccount(
                AccountEntity(
                    name = "Opening Balance",
                    type = AccountType.EQUITY,
                    subType = AccountSubType.CAPITAL
                )
            )
            val foodId = accountDao.insertAccount(
                AccountEntity(
                    name = "Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )

            val ts = localTime(2026, Calendar.DECEMBER, 5, 12, 0)
            // Transfer out 5000 to Savings Bank (DEBIT Savings, CREDIT Main)
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = ts, description = "Transfer to Savings"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = otherBankId,
                        amount = 5000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 5000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Friend pays back 1200 into Main Bank (DEBIT Main, CREDIT Rahul)
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = ts, description = "Rahul Repayment"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 1200.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = friendId,
                        amount = 1200.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Pay Credit Card bill 3000 (DEBIT Card, CREDIT Main)
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = ts, description = "Card Bill"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = cardId,
                        amount = 3000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 3000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Opening balance 10000 (DEBIT Main, CREDIT Opening Equity)
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = ts, description = "Opening"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 10000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = equityId,
                        amount = 10000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Expense 400
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = ts, description = "Lunch"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = foodId,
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

            val slices = ledgerAnalyticsDao.observeAccountCategorySlicesInRange(
                accountId = bankId,
                startTime = localTime(2026, Calendar.DECEMBER, 1, 0, 0),
                endTime = localTime(2026, Calendar.DECEMBER, 31, 23, 59)
            ).first()

            assertEquals(5, slices.size)
            val byId = slices.associateBy { it.categoryId }
            assertEquals(5000.0, byId[otherBankId]!!.totalAmount, 0.001)
            assertEquals("OUT", byId[otherBankId]!!.directionKey)
            assertEquals(AccountSubType.BANK.name, byId[otherBankId]!!.accountSubType)
            assertEquals(1200.0, byId[friendId]!!.totalAmount, 0.001)
            assertEquals("IN", byId[friendId]!!.directionKey)
            assertEquals(AccountSubType.RECEIVABLE.name, byId[friendId]!!.accountSubType)
            assertEquals(3000.0, byId[cardId]!!.totalAmount, 0.001)
            assertEquals("OUT", byId[cardId]!!.directionKey)
            assertEquals(AccountSubType.CREDIT_CARD.name, byId[cardId]!!.accountSubType)
            assertEquals(10000.0, byId[equityId]!!.totalAmount, 0.001)
            assertEquals("IN", byId[equityId]!!.directionKey)
            assertEquals(AccountSubType.CAPITAL.name, byId[equityId]!!.accountSubType)
            assertEquals(400.0, byId[foodId]!!.totalAmount, 0.001)
            assertEquals("NET", byId[foodId]!!.directionKey)
        }

    @Test
    fun observePrepaidTaxTotalsBetween_advanceTaxAndTdsMutuallyExclusive() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val taxExpId = accountDao.insertAccount(
            AccountEntity(
                name = "Advance Tax & TDS",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val tdsOnlyId = accountDao.insertAccount(
            AccountEntity(
                name = "TDS Receivable",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        val ts = localTime(2026, Calendar.NOVEMBER, 15, 10, 0)
        // Matches both advance tax and TDS keywords -> must be counted only once as advanceTaxPaid
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "Q3 Advance Tax"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = taxExpId,
                    amount = 5000.0,
                    entryType = EntryType.DEBIT,
                    notes = "Challan 280 TDS adj"
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 5000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // Matches TDS only -> counted in tdsWithheld
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "Salary TDS"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = tdsOnlyId,
                    amount = 1200.0,
                    entryType = EntryType.DEBIT,
                    notes = "Tax deducted at source"
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 1200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val totals = ledgerAnalyticsDao.observePrepaidTaxTotalsBetween(
            localTime(2026, Calendar.NOVEMBER, 1, 0, 0),
            localTime(2026, Calendar.NOVEMBER, 30, 23, 59)
        ).first()
        assertEquals(5000.0, totals.advanceTaxPaid, 0.001)
        assertEquals(1200.0, totals.tdsWithheld, 0.001)
    }

    @Test
    fun observePrepaidTaxTotalsBetween_tdsAccountWithAdvanceTaxNoteStaysInTds() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val tdsExpenseId = accountDao.insertAccount(
            AccountEntity(
                name = "TDS Withheld",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val ts = localTime(2026, Calendar.NOVEMBER, 20, 10, 0)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "TDS Entry"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = tdsExpenseId,
                    amount = 750.0,
                    entryType = EntryType.DEBIT,
                    notes = "advance tax adjustment"
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 750.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val totals = ledgerAnalyticsDao.observePrepaidTaxTotalsBetween(
            localTime(2026, Calendar.NOVEMBER, 1, 0, 0),
            localTime(2026, Calendar.NOVEMBER, 30, 23, 59)
        ).first()
        assertEquals(0.0, totals.advanceTaxPaid, 0.001)
        assertEquals(750.0, totals.tdsWithheld, 0.001)
    }

    @Test
    fun observeOperatingExpenseTotalExcludingDepreciationBetween_excludesDepreciationOnly() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val diningId = accountDao.insertAccount(
                AccountEntity(
                    name = "Dining",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val depExpenseId = accountDao.insertAccount(
                AccountEntity(
                    name = "Depreciation Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val accumDepId = accountDao.insertAccount(
                AccountEntity(
                    name = "Accumulated Depreciation",
                    type = AccountType.ASSET,
                    subType = AccountSubType.PHYSICAL_ASSET
                )
            )
            val ts = localTime(2026, Calendar.NOVEMBER, 15, 10, 0)
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = ts,
                    description = "Dinner",
                    sourceType = com.fidluc.moneymanager.data.database.model.SourceType.MANUAL
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = diningId,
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
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = ts,
                    description = "Laptop Depreciation",
                    sourceType = com.fidluc.moneymanager.data.database.model.SourceType.DEPRECIATION
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = depExpenseId,
                        amount = 1200.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = accumDepId,
                        amount = 1200.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val start = localTime(2026, Calendar.NOVEMBER, 1, 0, 0)
            val end = localTime(2026, Calendar.NOVEMBER, 30, 23, 59)
            val totalInclDep = ledgerAnalyticsDao.observeTotalExpenseBetween(start, end).first()
            val operatingExclDep =
                ledgerAnalyticsDao.observeOperatingExpenseTotalExcludingDepreciationBetween(
                    start,
                    end
                ).first()
            assertEquals(1600.0, totalInclDep, 0.001)
            assertEquals(400.0, operatingExclDep, 0.001)
        }

    @Test
    fun observeCategorySpendingExcludingTradingIntentBetween_excludesTradingOnlyKeepsNonTradingBrokerage() =
        kotlinx.coroutines.runBlocking {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Broker Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val lossCatId = accountDao.insertAccount(
                AccountEntity(
                    name = com.fidluc.moneymanager.domain.investment.SystemTradingAccounts.REALIZED_CAPITAL_LOSS,
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val brokerageCatId = accountDao.insertAccount(
                AccountEntity(
                    name = com.fidluc.moneymanager.domain.investment.SystemTradingAccounts.BROKERAGE_COMMISSIONS,
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val taxesCatId = accountDao.insertAccount(
                AccountEntity(
                    name = com.fidluc.moneymanager.domain.investment.SystemTradingAccounts.SECURITIES_TAXES,
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val ts = localTime(2026, Calendar.OCTOBER, 15, 10, 0)

            // 1. Journal linked to IntentTag.TRADING trade -> all 3 categories MUST be excluded
            val tradingJournalId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = ts, description = "Swing Close"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = lossCatId,
                        amount = 500.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = brokerageCatId,
                        amount = 50.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = taxesCatId,
                        amount = 20.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 570.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            db.investmentTradeDao().insertTrade(
                com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity(
                    accountId = bankId,
                    journalId = tradingJournalId,
                    symbol = "INFY",
                    companyName = "Infosys",
                    assetType = "EQUITY",
                    intentTag = com.fidluc.moneymanager.data.database.model.IntentTag.TRADING,
                    tradeType = com.fidluc.moneymanager.data.database.model.TradeType.SELL,
                    tradeTimestamp = ts,
                    exitTimestamp = ts,
                    quantity = 10.0,
                    entryPrice = 1500.0,
                    exitPrice = 1450.0,
                    netPnl = -570.0,
                    tradeStatus = com.fidluc.moneymanager.data.database.model.TradeStatus.CLOSED
                )
            )

            // 2. Standalone non-trading brokerage expense journal -> MUST be retained
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = ts + 1_000L, description = "Advisory Fee"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = brokerageCatId,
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

            val start = localTime(2026, Calendar.OCTOBER, 1, 0, 0)
            val end = localTime(2026, Calendar.OCTOBER, 31, 23, 59)
            val spending = ledgerAnalyticsDao.observeCategorySpendingExcludingTradingIntentBetween(
                startTime = start,
                endTime = end,
                excludedCategoryNames = com.fidluc.moneymanager.domain.tax.FiscalYearTaxRunner.TRADING_EXPENSE_CATEGORY_NAMES
            ).first()

            assertEquals(1, spending.size)
            assertEquals(
                com.fidluc.moneymanager.domain.investment.SystemTradingAccounts.BROKERAGE_COMMISSIONS,
                spending[0].categoryName
            )
            assertEquals(300.0, spending[0].totalAmount, 0.001)
        }

    @Test
    fun observeAccountCategorySlicesInRange_twoWayTransfer_emitsSeparateInAndOutRows() = runTest {
        val unionId = accountDao.insertAccount(
            AccountEntity(
                name = "Union Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val iciciId = accountDao.insertAccount(
            AccountEntity(
                name = "ICICI Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val ts = localTime(2026, Calendar.NOVEMBER, 10, 12, 0)

        // ICICI -> Union 100,000 (DEBIT Union, CREDIT ICICI => counterparty ICICI direction_key = 'IN')
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "ICICI to Union"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = unionId,
                    amount = 100_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = iciciId,
                    amount = 100_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // Union -> ICICI 25,000 (DEBIT ICICI, CREDIT Union => counterparty ICICI direction_key = 'OUT')
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts + 1000, description = "Union to ICICI"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = iciciId,
                    amount = 25_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = unionId,
                    amount = 25_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val slices = ledgerAnalyticsDao.observeAccountCategorySlicesInRange(
            accountId = unionId,
            startTime = localTime(2026, Calendar.NOVEMBER, 1, 0, 0),
            endTime = localTime(2026, Calendar.NOVEMBER, 30, 23, 59)
        ).first()

        assertEquals(2, slices.size)
        val inRow = slices.single { it.directionKey == "IN" }
        val outRow = slices.single { it.directionKey == "OUT" }
        assertEquals(iciciId, inRow.categoryId)
        assertEquals(100_000.0, inRow.totalAmount, 0.001)
        assertEquals(iciciId, outRow.categoryId)
        assertEquals(25_000.0, outRow.totalAmount, 0.001)
    }

    @Test
    fun observeAccountCategorySlicesInRange_expenseRefund_staysNetted() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Main Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val shoppingId = accountDao.insertAccount(
            AccountEntity(
                name = "Shopping",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val ts = localTime(2026, Calendar.NOVEMBER, 5, 10, 0)

        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "Purchase"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = shoppingId,
                    amount = 1000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 1000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts + 1000, description = "Partial Refund"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 300.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = shoppingId,
                    amount = 300.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val slices = ledgerAnalyticsDao.observeAccountCategorySlicesInRange(
            accountId = bankId,
            startTime = localTime(2026, Calendar.NOVEMBER, 1, 0, 0),
            endTime = localTime(2026, Calendar.NOVEMBER, 30, 23, 59)
        ).first()

        assertEquals(1, slices.size)
        assertEquals("NET", slices[0].directionKey)
        assertEquals(700.0, slices[0].totalAmount, 0.001)
    }

    @Test
    fun observeAccountMonthlyFlowInRange_multiLegSplitMatchesAccountLegsExactly() = runTest {
        val unionId = accountDao.insertAccount(
            AccountEntity(
                name = "Union Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val iciciId = accountDao.insertAccount(
            AccountEntity(
                name = "ICICI Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val friendId = accountDao.insertAccount(
            AccountEntity(
                name = "Friend",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )
        val assetId = accountDao.insertAccount(
            AccountEntity(
                name = "Laptop",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val ts = localTime(2026, Calendar.OCTOBER, 15, 14, 0)

        // Multi-source split: DEBIT Laptop 10000 = CREDIT Union 4000 + CREDIT ICICI 3500 + CREDIT Friend 2500
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = ts, description = "Split Laptop"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = assetId,
                    amount = 10_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = unionId,
                    amount = 4_000.0,
                    entryType = EntryType.CREDIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = iciciId,
                    amount = 3_500.0,
                    entryType = EntryType.CREDIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = friendId,
                    amount = 2_500.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val rows = ledgerAnalyticsDao.observeAccountMonthlyFlowInRange(
            accountId = unionId,
            startTime = localTime(2026, Calendar.OCTOBER, 1, 0, 0),
            endTime = localTime(2026, Calendar.OCTOBER, 31, 23, 59)
        ).first()

        assertEquals(1, rows.size)
        assertEquals("2026-10", rows[0].monthKey)
        assertEquals(0.0, rows[0].selfDebit, 0.001)
        assertEquals(4_000.0, rows[0].selfCredit, 0.001)
    }

    @Test
    fun observeAccountMonthlyFlowInRange_activeMonthsOnlyAndAscendingOrder() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Main Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val incomeId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )

        // Insert out of order: Nov 2026 and Sep 2026 (Oct 2026 intentionally empty)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = localTime(2026, Calendar.NOVEMBER, 3, 9, 0),
                description = "Nov Salary"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 50_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = incomeId,
                    amount = 50_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = localTime(2026, Calendar.SEPTEMBER, 2, 9, 0),
                description = "Sep Salary"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 40_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = incomeId,
                    amount = 40_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val rows = ledgerAnalyticsDao.observeAccountMonthlyFlowInRange(
            accountId = bankId,
            startTime = localTime(2026, Calendar.SEPTEMBER, 1, 0, 0),
            endTime = localTime(2026, Calendar.NOVEMBER, 30, 23, 59)
        ).first()

        assertEquals(listOf("2026-09", "2026-11"), rows.map { it.monthKey })
        assertEquals(40_000.0, rows[0].selfDebit, 0.001)
        assertEquals(50_000.0, rows[1].selfDebit, 0.001)
    }

    @Test
    fun observeAccountCategorySlicesInRange_twoLegsOnSameAccount_doesNotDoubleCountCounterparty() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Checking Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val feeExpenseId = accountDao.insertAccount(
                AccountEntity(
                    name = "Bank Fees",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val ts = localTime(2026, Calendar.NOVEMBER, 12, 10, 0)

            // Single journal with two legs on bankId (e.g. gross reversal/repost + fee):
            // DEBIT bank 1000, CREDIT bank 1050, DEBIT Bank Fees 50 -> balanced (1050 == 1050)
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = ts,
                    description = "Same-account adjustment with fee"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 1000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeExpenseId,
                        amount = 50.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 1050.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val slices = ledgerAnalyticsDao.observeAccountCategorySlicesInRange(
                accountId = bankId,
                startTime = localTime(2026, Calendar.NOVEMBER, 1, 0, 0),
                endTime = localTime(2026, Calendar.NOVEMBER, 30, 23, 59)
            ).first()

            assertEquals(1, slices.size)
            assertEquals(feeExpenseId, slices[0].categoryId)
            assertEquals("NET", slices[0].directionKey)
            assertEquals(50.0, slices[0].totalAmount, 0.001)
        }

    @Test
    fun observeAccountCategorySlicesInRange_coFundedExpense_excludesSameSidePeerBank() =
        runTest {
            val bankA = accountDao.insertAccount(
                AccountEntity(
                    name = "Bank A",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val bankB = accountDao.insertAccount(
                AccountEntity(
                    name = "Bank B",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val dinnerExpense = accountDao.insertAccount(
                AccountEntity(
                    name = "Dinner",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val txTs = localTime(2026, Calendar.DECEMBER, 10, 19, 0)
            ledgerDao.insertBalancedTransaction(
                journal = JournalEntryEntity(timestamp = txTs, description = "Co-funded dinner"),
                legs = listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = dinnerExpense,
                        amount = 100.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankA,
                        amount = 60.0,
                        entryType = EntryType.CREDIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankB,
                        amount = 40.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val slices = ledgerAnalyticsDao.observeAccountCategorySlicesInRange(
                accountId = bankA,
                startTime = localTime(2026, Calendar.DECEMBER, 1, 0, 0),
                endTime = localTime(2026, Calendar.DECEMBER, 31, 23, 59)
            ).first()

            assertEquals(1, slices.size)
            assertEquals(dinnerExpense, slices[0].categoryId)
            assertEquals("NET", slices[0].directionKey)
            assertEquals(100.0, slices[0].totalAmount, 0.001)
        }
}
