package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FixedIncomeSettlementEngineTest : BaseDatabaseTest() {

    private lateinit var engine: FixedIncomeSettlementEngine
    private val testDispatcher = UnconfinedTestDispatcher()
    private var bankAccountId: Long = 0

    @Before
    override fun setUp() {
        super.setUp()
        engine = FixedIncomeSettlementEngine(
            investmentDao = investmentDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ioDispatcher = testDispatcher
        )

        runTest(testDispatcher) {
            bankAccountId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Savings Account",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
        }
    }

    @Test
    fun liquidateFixedIncomePosition_withInterestMaturity_writesBalancedDoubleEntry() =
        runTest(testDispatcher) {
            val positionId = investmentDao.insertPosition(
                InvestmentPositionEntity(
                    accountId = bankAccountId,
                    symbol = "HDFC_FD_50K",
                    name = "HDFC 1-Year FD",
                    assetType = "FIXED_DEPOSIT",
                    intentTag = IntentTag.LONG_TERM,
                    quantity = 1.0,
                    averageBuyPrice = 50000.0,
                    currentPrice = 53500.0,
                    interestRate = 7.0
                )
            )

            // Settle at maturity: Principal 50,000 + Interest 3,500 = 53,500
            val journalId = engine.liquidateFixedIncomePosition(
                positionId = positionId,
                destinationBankAccountId = bankAccountId,
                finalSettlementAmount = 53500.0
            )

            assertTrue(journalId > 0)

            // Position should be deleted after full maturity liquidation
            val settledPos = investmentDao.getPositionById(positionId)
            assertTrue(settledPos == null || settledPos.quantity == 0.0)

            // Verify ledger legs
            val legs = ledgerDao.getLedgerEntriesByJournalId(journalId)
            val debitBank =
                legs.find { it.accountId == bankAccountId && it.entryType == EntryType.DEBIT }
            assertEquals(53500.0, debitBank?.amount ?: 0.0, 0.001)

            val creditHolding =
                legs.find { it.entryType == EntryType.CREDIT && it.amount == 50000.0 }
            assertNotNull(creditHolding)

            val creditInterest =
                legs.find { it.entryType == EntryType.CREDIT && it.amount == 3500.0 }
            assertNotNull(creditInterest)
        }

    @Test
    fun liquidateFixedIncomePosition_withEarlyWithdrawalPenalty_postsPenaltyExpense() =
        runTest(testDispatcher) {
            val positionId = investmentDao.insertPosition(
                InvestmentPositionEntity(
                    accountId = bankAccountId,
                    symbol = "ICICI_FD_100K",
                    name = "ICICI Term Deposit",
                    assetType = "FIXED_DEPOSIT",
                    intentTag = IntentTag.LONG_TERM,
                    quantity = 1.0,
                    averageBuyPrice = 100000.0,
                    currentPrice = 100000.0
                )
            )

            // Early break penalty: Net received is 98,000 (2,000 penalty loss)
            val journalId = engine.liquidateFixedIncomePosition(
                positionId = positionId,
                destinationBankAccountId = bankAccountId,
                finalSettlementAmount = 98000.0
            )

            val legs = ledgerDao.getLedgerEntriesByJournalId(journalId)
            val debitBank =
                legs.find { it.accountId == bankAccountId && it.entryType == EntryType.DEBIT }
            assertEquals(98000.0, debitBank?.amount ?: 0.0, 0.001)

            val debitPenalty = legs.find { it.entryType == EntryType.DEBIT && it.amount == 2000.0 }
            assertNotNull(debitPenalty)

            val creditHolding =
                legs.find { it.entryType == EntryType.CREDIT && it.amount == 100000.0 }
            assertNotNull(creditHolding)
        }

    @Test(expected = IllegalArgumentException::class)
    fun liquidateFixedIncomePosition_rejectsNaNSettlement() = runTest(testDispatcher) {
        engine.liquidateFixedIncomePosition(
            positionId = 1L,
            destinationBankAccountId = bankAccountId,
            finalSettlementAmount = Double.NaN
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun liquidateFixedIncomePosition_rejectsNegativePenalty() = runTest(testDispatcher) {
        engine.liquidateFixedIncomePosition(
            positionId = 1L,
            destinationBankAccountId = bankAccountId,
            finalSettlementAmount = 1_000.0,
            isEarlyBreak = true,
            penaltyAmount = -10.0
        )
    }
}
