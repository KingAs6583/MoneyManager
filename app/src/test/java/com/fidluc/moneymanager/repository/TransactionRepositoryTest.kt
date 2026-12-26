package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for TransactionRepository verifying P0 critical accounting rules:
 * - Gross balancing of taxes and frictional fees
 * - Net income deposition with TDS asset withholding
 * - Liability opening balance credit direction
 * - Atomic in-place updates preserving journalId
 */
class TransactionRepositoryTest : BaseDatabaseTest() {

    private lateinit var transactionRepository: TransactionRepository

    @Before
    override fun setUp() {
        super.setUp()
        transactionRepository = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )
    }

    @Test
    fun recordExpense_withTaxAndFees_correctlyBalancesAndCreditsGrossToPaymentAccount() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val foodCategory = accountDao.insertAccount(
            AccountEntity(
                name = "Dining Out",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        // Expense: 100.0 base + 18.0 GST + 2.0 convenience fee = 120.0 gross total
        val journalId = transactionRepository.recordExpense(
            amount = 100.0,
            fromAccountId = bank,
            categoryAccountId = foodCategory,
            description = "Dinner with Friends",
            taxAmount = 18.0,
            frictionalCost = 2.0
        )
        assertTrue(journalId > 0)

        // Check journal metadata
        val journal = ledgerDao.getJournalEntryById(journalId)
        assertNotNull(journal)
        assertEquals(18.0, journal!!.taxAmount, 0.001)
        assertEquals(2.0, journal.frictionalCost, 0.001)

        // Check legs: Payment account must be credited for the full 120.0 gross
        val legs = ledgerDao.getLedgerEntriesByJournalId(journalId)
        assertEquals(2, legs.size)

        val creditLeg = legs.first { it.accountId == bank }
        val debitLeg = legs.first { it.accountId == foodCategory }

        assertEquals(120.0, creditLeg.amount, 0.001)
        assertEquals(120.0, debitLeg.amount, 0.001)

        // Verify bank balance reflects exact 120.0 deduction
        val bankBal = accountDao.observeAccountBalanceById(bank).first()
        assertEquals(-120.0, bankBal!!.currentBalance, 0.001)
    }

    @Test
    fun recordIncome_withTds_debitsNetToBankAndTdsToAsset() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(
                name = "Salary Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val salaryCategory = accountDao.insertAccount(
            AccountEntity(
                name = "Monthly Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )

        // Gross 100,000 with 10,000 TDS withheld and 50 banking fee -> Net deposit = 89,950
        val journalId = transactionRepository.recordIncome(
            amount = 100000.0,
            toAccountId = bank,
            categoryAccountId = salaryCategory,
            description = "September Paycheck",
            taxAmount = 10000.0,
            frictionalCost = 50.0
        )
        assertTrue(journalId > 0)

        val legs = ledgerDao.getLedgerEntriesByJournalId(journalId)
        // 3 debit legs (Bank: 89,950, TDS: 10,000, Fee: 50) + 1 credit leg (Salary: 100,000)
        assertEquals(4, legs.size)

        val bankLeg = legs.first { it.accountId == bank }
        assertEquals(89950.0, bankLeg.amount, 0.001)

        val tdsAccount = accountDao.getAccountByName("Tax Withholding / Receivable")
            ?: accountDao.getAccountByName("Tax Deducted at Source (TDS)")
        assertNotNull(tdsAccount)
        val tdsLeg = legs.first { it.accountId == tdsAccount!!.id }
        assertEquals(10000.0, tdsLeg.amount, 0.001)

        val feeAccount = accountDao.getAccountByName("Banking & Transaction Charges")
        assertNotNull(feeAccount)
        val feeLeg = legs.first { it.accountId == feeAccount!!.id }
        assertEquals(50.0, feeLeg.amount, 0.001)

        val salaryLeg = legs.first { it.accountId == salaryCategory }
        assertEquals(100000.0, salaryLeg.amount, 0.001)

        // Bank balance increased by net deposit 89,950
        val bankBal = accountDao.observeAccountBalanceById(bank).first()
        assertEquals(89950.0, bankBal!!.currentBalance, 0.001)
    }

    @Test
    fun recordOpeningBalance_liability_creditsLiabilityAndDebitsEquity() = runTest {
        val creditCard = accountDao.insertAccount(
            AccountEntity(
                name = "Amazon Pay ICICI",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val equity = accountDao.insertAccount(
            AccountEntity(
                name = "Opening Balances Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )

        val journalId = transactionRepository.recordOpeningBalance(
            amount = 25000.0,
            accountId = creditCard,
            openingEquityAccountId = equity,
            accountName = "Amazon Pay ICICI",
            accountType = AccountType.LIABILITY
        )
        assertTrue(journalId > 0)

        val legs = ledgerDao.getLedgerEntriesByJournalId(journalId)
        val liabilityLeg = legs.first { it.accountId == creditCard }
        val equityLeg = legs.first { it.accountId == equity }

        // Liability must be credited (credit increases liability debt)
        assertEquals(
            com.fidluc.moneymanager.data.database.model.EntryType.CREDIT,
            liabilityLeg.entryType
        )
        assertEquals(25000.0, liabilityLeg.amount, 0.001)

        // Equity must be debited (debit decreases opening equity)
        assertEquals(
            com.fidluc.moneymanager.data.database.model.EntryType.DEBIT,
            equityLeg.entryType
        )
        assertEquals(25000.0, equityLeg.amount, 0.001)

        // Balance query on liability account: credit - debit = +25,000 debt
        val cardBal = accountDao.observeAccountBalanceById(creditCard).first()
        assertEquals(25000.0, cardBal!!.currentBalance, 0.001)
    }

    @Test
    fun recordOpeningBalance_asset_debitsAssetAndCreditsEquity() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(
                name = "Savings Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val equity = accountDao.insertAccount(
            AccountEntity(
                name = "Opening Balances Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )

        val journalId = transactionRepository.recordOpeningBalance(
            amount = 50000.0,
            accountId = bank,
            openingEquityAccountId = equity,
            accountName = "Savings Bank",
            accountType = AccountType.ASSET
        )
        assertTrue(journalId > 0)

        val legs = ledgerDao.getLedgerEntriesByJournalId(journalId)
        val assetLeg = legs.first { it.accountId == bank }
        val equityLeg = legs.first { it.accountId == equity }

        assertEquals(
            com.fidluc.moneymanager.data.database.model.EntryType.DEBIT,
            assetLeg.entryType
        )
        assertEquals(50000.0, assetLeg.amount, 0.001)

        assertEquals(
            com.fidluc.moneymanager.data.database.model.EntryType.CREDIT,
            equityLeg.entryType
        )
        assertEquals(50000.0, equityLeg.amount, 0.001)

        val bankBal = accountDao.observeAccountBalanceById(bank).first()
        assertEquals(50000.0, bankBal!!.currentBalance, 0.001)
    }

    @Test
    fun updateExpense_preservesJournalId_atomicallyUpdatesLegs() = runTest {
        val cash = accountDao.insertAccount(
            AccountEntity(
                name = "Cash",
                type = AccountType.ASSET,
                subType = AccountSubType.CASH
            )
        )
        val dining = accountDao.insertAccount(
            AccountEntity(
                name = "Dining",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val envelope = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Food",
                colorHex = "#F59E0B",
                iconName = "restaurant"
            )
        )

        val journalId = transactionRepository.recordExpense(
            amount = 500.0,
            fromAccountId = cash,
            categoryAccountId = dining,
            envelopeId = envelope,
            description = "Lunch"
        )

        // Update amount from 500 to 750 with 50 tax (gross = 800)
        val updatedJournalId = transactionRepository.updateExpense(
            journalId = journalId,
            amount = 750.0,
            fromAccountId = cash,
            categoryAccountId = dining,
            envelopeId = envelope,
            description = "Deluxe Lunch with GST",
            taxAmount = 50.0
        )

        // Verify ID is identical
        assertEquals(journalId, updatedJournalId)

        val legs = ledgerDao.getLedgerEntriesByJournalId(journalId)
        assertEquals(2, legs.size)
        assertEquals(800.0, legs[0].amount, 0.001)
        assertEquals(800.0, legs[1].amount, 0.001)

        // Verify cash balance reflects 800.0 deduction
        val cashBal = accountDao.observeAccountBalanceById(cash).first()
        assertEquals(-800.0, cashBal!!.currentBalance, 0.001)
    }

    @Test
    fun setOrUpdateOpeningBalance_createsUpdatesAndDeletesCleanly() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(
                name = "Axis Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val equity = accountDao.insertAccount(
            AccountEntity(
                name = "Opening Balances Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )

        // 1. Initially no opening balance
        val initialTx = transactionRepository.getOpeningBalanceTransaction(bank)
        org.junit.Assert.assertNull(initialTx)

        // 2. Add opening balance of 10,000
        transactionRepository.setOrUpdateOpeningBalance(
            accountId = bank,
            amount = 10000.0,
            openingEquityAccountId = equity,
            accountName = "Axis Bank",
            accountType = AccountType.ASSET
        )

        val createdTx = transactionRepository.getOpeningBalanceTransaction(bank)
        assertNotNull(createdTx)
        val bankLeg = createdTx!!.legs.first { it.accountId == bank }
        assertEquals(10000.0, bankLeg.amount, 0.001)

        val bankBal1 = accountDao.observeAccountBalanceById(bank).first()
        assertEquals(10000.0, bankBal1!!.currentBalance, 0.001)

        // 3. Update opening balance to 25,000 (in place)
        transactionRepository.setOrUpdateOpeningBalance(
            accountId = bank,
            amount = 25000.0,
            openingEquityAccountId = equity,
            accountName = "Axis Bank",
            accountType = AccountType.ASSET
        )

        val updatedTx = transactionRepository.getOpeningBalanceTransaction(bank)
        assertNotNull(updatedTx)
        assertEquals(createdTx.journal.id, updatedTx!!.journal.id)
        val updatedBankLeg = updatedTx.legs.first { it.accountId == bank }
        assertEquals(25000.0, updatedBankLeg.amount, 0.001)

        val bankBal2 = accountDao.observeAccountBalanceById(bank).first()
        assertEquals(25000.0, bankBal2!!.currentBalance, 0.001)

        // 4. Set to 0.0 deletes the opening balance
        transactionRepository.setOrUpdateOpeningBalance(
            accountId = bank,
            amount = 0.0,
            openingEquityAccountId = equity,
            accountName = "Axis Bank",
            accountType = AccountType.ASSET
        )

        val deletedTx = transactionRepository.getOpeningBalanceTransaction(bank)
        org.junit.Assert.assertNull(deletedTx)

        val bankBal3 = accountDao.observeAccountBalanceById(bank).first()
        assertEquals(0.0, bankBal3!!.currentBalance, 0.001)
    }

    @Test
    fun recordIncome_resolvesSeededTaxWithholdingAccountByName() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val salary = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val taxWithholding = accountDao.insertAccount(
            AccountEntity(
                name = "Tax Withholding",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        val journalId = transactionRepository.recordIncome(
            amount = 10000.0,
            toAccountId = bank,
            categoryAccountId = salary,
            description = "Monthly Salary",
            taxAmount = 1000.0,
            frictionalCost = 0.0,
            timestamp = 1_700_000_000_000L
        )

        val legs = ledgerDao.getLedgerEntriesByJournalId(journalId)
        assertTrue(legs.any { it.accountId == taxWithholding && it.amount == 1000.0 })
        org.junit.Assert.assertNull(accountDao.getAccountByName("Tax Withholding / Receivable"))
    }

    @Test
    fun voidAndDeleteSplitExpense_reversesReceivablePrincipalOnce() = runTest {
        val repoWithDb = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            database = db
        )
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val foodId = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val rahulAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Lent: Rahul",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )
        val debtId = db.debtLoanDao().insertDebtLoan(
            com.fidluc.moneymanager.data.database.entity.DebtLoanEntity(
                accountId = rahulAccId,
                counterpartyName = "Rahul",
                debtType = com.fidluc.moneymanager.data.database.model.DebtType.LENT_TO_OTHER,
                principalAmount = 500.0,
                startDate = 1_700_000_000_000L,
                status = com.fidluc.moneymanager.data.database.model.DebtStatus.ACTIVE
            )
        )

        val splitJournalId = repoWithDb.recordSplitExpense(
            myShare = 300.0,
            additionalDebitLegs = listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0L,
                    accountId = rahulAccId,
                    amount = 200.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                )
            ),
            fromAccountId = bankId,
            categoryAccountId = foodId,
            description = "Dinner split"
        )

        repoWithDb.voidTransaction(splitJournalId, "Duplicate")
        assertEquals(300.0, db.debtLoanDao().getDebtLoanById(debtId)!!.principalAmount, 0.001)

        // Deleting an already-voided split must not subtract principal a second time
        repoWithDb.deleteTransaction(splitJournalId)
        assertEquals(300.0, db.debtLoanDao().getDebtLoanById(debtId)!!.principalAmount, 0.001)
    }

    @Test
    fun voidTaxFreeSplitWithCustomReference_stillReversesReceivablePrincipal() = runTest {
        val repoWithDb = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            database = db
        )
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val foodId = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val rahulAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Lent: Rahul",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )
        val debtId = db.debtLoanDao().insertDebtLoan(
            com.fidluc.moneymanager.data.database.entity.DebtLoanEntity(
                accountId = rahulAccId,
                counterpartyName = "Rahul",
                debtType = com.fidluc.moneymanager.data.database.model.DebtType.LENT_TO_OTHER,
                principalAmount = 500.0,
                startDate = 1_700_000_000_000L,
                status = com.fidluc.moneymanager.data.database.model.DebtStatus.ACTIVE
            )
        )

        val splitJournalId = repoWithDb.recordSplitExpense(
            myShare = 300.0,
            additionalDebitLegs = listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0L,
                    accountId = rahulAccId,
                    amount = 200.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                )
            ),
            fromAccountId = bankId,
            categoryAccountId = foodId,
            description = "Dinner split custom ref",
            referenceNo = "INV-9988"
        )

        repoWithDb.voidTransaction(splitJournalId, "Cancel")
        assertEquals(300.0, db.debtLoanDao().getDebtLoanById(debtId)!!.principalAmount, 0.001)
    }

    @Test
    fun recordAndUpdateSplitExpense_persistsAndClearsGrossTaxMetadata() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val foodId = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val taxAccId = accountDao.insertAccount(
            AccountEntity(
                name = "GST",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val friendAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Lent: Alex",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )
        val friendLeg = com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
            journalId = 0L,
            accountId = friendAccId,
            amount = 60.0,
            entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
        )

        val journalId = transactionRepository.recordSplitExpense(
            myShare = 50.0,
            additionalDebitLegs = listOf(friendLeg),
            fromAccountId = bankId,
            categoryAccountId = foodId,
            description = "Dinner",
            taxAmount = 9.0,
            frictionalCost = 1.0,
            taxAccountId = taxAccId,
            grossTaxAmount = 18.0,
            grossFrictionalCost = 2.0
        )

        val saved = ledgerDao.getJournalEntryById(journalId)!!
        assertEquals(9.0, saved.taxAmount, 0.001)
        assertEquals(1.0, saved.frictionalCost, 0.001)
        assertEquals(18.0, saved.splitGrossTaxAmount!!, 0.001)
        assertEquals(2.0, saved.splitGrossFrictionAmount!!, 0.001)

        // Updating without extra costs resets gross metadata to 0.0 (preserving split provenance)
        transactionRepository.updateSplitExpense(
            journalId = journalId,
            myShare = 50.0,
            additionalDebitLegs = listOf(friendLeg.copy(amount = 50.0)),
            fromAccountId = bankId,
            categoryAccountId = foodId,
            description = "Dinner",
            taxAmount = 0.0,
            frictionalCost = 0.0,
            taxAccountId = null,
            grossTaxAmount = null,
            grossFrictionalCost = null
        )

        val updated = ledgerDao.getJournalEntryById(journalId)!!
        assertEquals(0.0, updated.taxAmount, 0.001)
        assertEquals(0.0, updated.frictionalCost, 0.001)
        assertEquals(0.0, updated.splitGrossTaxAmount!!, 0.001)
        assertEquals(0.0, updated.splitGrossFrictionAmount!!, 0.001)
    }

    @Test
    fun updateExpense_clearsSplitGrossTaxMetadataWhenUnsplit() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val foodId = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val taxAccId = accountDao.insertAccount(
            AccountEntity(
                name = "GST",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val friendAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Lent: Sam",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        val journalId = transactionRepository.recordSplitExpense(
            myShare = 50.0,
            additionalDebitLegs = listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0L,
                    accountId = friendAccId,
                    amount = 60.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                )
            ),
            fromAccountId = bankId,
            categoryAccountId = foodId,
            description = "Lunch",
            taxAmount = 9.0,
            frictionalCost = 1.0,
            taxAccountId = taxAccId,
            grossTaxAmount = 18.0,
            grossFrictionalCost = 2.0
        )

        transactionRepository.updateExpense(
            journalId = journalId,
            amount = 100.0,
            fromAccountId = bankId,
            categoryAccountId = foodId,
            description = "Lunch",
            taxAmount = 18.0,
            frictionalCost = 2.0,
            taxAccountId = taxAccId
        )

        val unsplit = ledgerDao.getJournalEntryById(journalId)!!
        assertEquals(18.0, unsplit.taxAmount, 0.001)
        assertEquals(2.0, unsplit.frictionalCost, 0.001)
        org.junit.Assert.assertNull(unsplit.splitGrossTaxAmount)
        org.junit.Assert.assertNull(unsplit.splitGrossFrictionAmount)
    }

    @Test
    fun observeVoidedTransactionsForDateRange_returnsOnlyVoidedInRange() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val foodId = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val ts = 1_700_000_000_000L
        val activeId = transactionRepository.recordExpense(
            amount = 100.0,
            fromAccountId = bankId,
            categoryAccountId = foodId,
            description = "Active Coffee",
            timestamp = ts
        )
        val voidedId = transactionRepository.recordExpense(
            amount = 250.0,
            fromAccountId = bankId,
            categoryAccountId = foodId,
            description = "Voided Lunch",
            timestamp = ts + 1000L
        )
        transactionRepository.voidTransaction(voidedId, "Mistake")

        val voided = transactionRepository.observeVoidedTransactionsForDateRange(
            startTime = ts - 10_000L,
            endTime = ts + 10_000L
        ).first()
        assertEquals(1, voided.size)
        assertEquals(voidedId, voided.first().journal.id)
        org.junit.Assert.assertTrue(voided.first().journal.isVoided)

        val live = transactionRepository.observeTransactionsForDateRange(
            startTime = ts - 10_000L,
            endTime = ts + 10_000L
        ).first()
        assertEquals(1, live.size)
        assertEquals(activeId, live.first().journal.id)
    }

    @Test
    fun voidTransaction_financedAssetWithPaidEmi_throwsIllegalStateException() = runTest {
        val repoWithDb = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            database = db
        )
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val assetAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Civic",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val loanAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Loan: HDFC - Civic",
                type = AccountType.LIABILITY,
                subType = AccountSubType.LOAN
            )
        )
        val assetId = db.assetDao().insertAsset(
            com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity(
                accountId = assetAccId,
                assetName = "Civic",
                category = com.fidluc.moneymanager.data.database.model.AssetCategory.VEHICLE,
                purchaseDate = 1_700_000_000_000L,
                purchaseCost = 500000.0,
                usefulLifeMonths = 60,
                depreciationMethod = com.fidluc.moneymanager.data.database.model.DepreciationMethod.STRAIGHT_LINE
            )
        )
        val purchaseJournalId = ledgerDao.insertBalancedTransaction(
            journal = com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 1_700_000_000_000L,
                description = "Asset Purchase: Civic",
                sourceType = com.fidluc.moneymanager.data.database.model.SourceType.MANUAL,
                linkedAssetId = assetId
            ),
            legs = listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = assetAccId,
                    amount = 500000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = loanAccId,
                    amount = 500000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                )
            )
        )
        // Record an EMI repayment debiting the loan account
        ledgerDao.insertBalancedTransaction(
            journal = com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 1_700_086_400_000L,
                description = "EMI Repayment",
                sourceType = com.fidluc.moneymanager.data.database.model.SourceType.MANUAL
            ),
            legs = listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = loanAccId,
                    amount = 10000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 10000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                )
            )
        )

        var thrown: IllegalStateException? = null
        try {
            repoWithDb.voidTransaction(purchaseJournalId, "Trying to void financed purchase")
        } catch (e: IllegalStateException) {
            thrown = e
        }
        org.junit.Assert.assertNotNull(thrown)
        assertTrue(thrown!!.message!!.contains("EMI repayments already exist"))
    }

    @Test
    fun voidAndDeleteLoanTopUp_reversesPrincipalOnceAndBlocksDeleteOfFinancedPurchase() = runTest {
        val repoWithDb = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            database = db
        )
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val loanAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Loan: HDFC TopUp",
                type = AccountType.LIABILITY,
                subType = AccountSubType.LOAN
            )
        )
        val debtId = db.debtLoanDao().insertDebtLoan(
            com.fidluc.moneymanager.data.database.entity.DebtLoanEntity(
                accountId = loanAccId,
                counterpartyName = "HDFC TopUp",
                debtType = com.fidluc.moneymanager.data.database.model.DebtType.FORMAL_LOAN,
                principalAmount = 150_000.0,
                startDate = 1_700_000_000_000L
            )
        )
        val topUpJournalId = ledgerDao.insertBalancedTransaction(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 1_700_000_000_000L,
                description = "Loan Top-Up: HDFC TopUp"
            ),
            listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 50_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT,
                    postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_TOP_UP
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = loanAccId,
                    amount = 50_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT,
                    postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_TOP_UP
                )
            )
        )

        repoWithDb.voidTransaction(topUpJournalId, "Mistake")
        assertEquals(100_000.0, db.debtLoanDao().getDebtLoanById(debtId)!!.principalAmount, 0.001)

        // Deleting an already-voided top-up must NOT subtract principal a second time
        repoWithDb.deleteTransaction(topUpJournalId)
        assertEquals(100_000.0, db.debtLoanDao().getDebtLoanById(debtId)!!.principalAmount, 0.001)

        // Deleting a financed asset purchase with existing EMIs must throw IllegalStateException
        val assetAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Bike",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val assetId = db.assetDao().insertAsset(
            com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity(
                accountId = assetAccId,
                assetName = "Bike",
                category = com.fidluc.moneymanager.data.database.model.AssetCategory.VEHICLE,
                purchaseDate = 1_700_000_000_000L,
                purchaseCost = 100_000.0,
                usefulLifeMonths = 60,
                depreciationMethod = com.fidluc.moneymanager.data.database.model.DepreciationMethod.STRAIGHT_LINE
            )
        )
        val purchaseId = ledgerDao.insertBalancedTransaction(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 1_700_000_000_000L,
                description = "Asset Purchase: Bike",
                linkedAssetId = assetId
            ),
            listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = assetAccId,
                    amount = 100_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = loanAccId,
                    amount = 100_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 1_700_086_400_000L,
                description = "EMI Repayment"
            ),
            listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = loanAccId,
                    amount = 5_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 5_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                )
            )
        )

        var thrown: IllegalStateException? = null
        try {
            repoWithDb.deleteTransaction(purchaseId)
        } catch (e: IllegalStateException) {
            thrown = e
        }
        org.junit.Assert.assertNotNull(thrown)
        assertTrue(thrown!!.message!!.contains("EMI repayments already exist"))
    }
}

