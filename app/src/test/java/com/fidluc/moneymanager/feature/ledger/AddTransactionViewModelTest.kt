package com.fidluc.moneymanager.feature.ledger

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.feature.ledger.components.SplitMode
import com.fidluc.moneymanager.feature.ledger.components.SplitParticipantUi
import com.fidluc.moneymanager.feature.ledger.components.computeSplitShares
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AddTransactionViewModelTest : BaseDatabaseTest() {

    private lateinit var transactionRepository: TransactionRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var envelopeRepository: EnvelopeRepository
    private lateinit var assetRepository: AssetRepository
    private lateinit var bookmarkRepository: TransactionBookmarkRepository
    private lateinit var debtLoanRepository: DebtLoanRepository
    private lateinit var viewModel: AddTransactionViewModel

    @Before
    override fun setUp() {
        super.setUp()
        transactionRepository = TransactionRepository(ledgerDao, accountDao)
        accountRepository = AccountRepository(accountDao)
        envelopeRepository = EnvelopeRepository(envelopeDao)
        assetRepository = AssetRepository(assetDao)
        bookmarkRepository = TransactionBookmarkRepository(db.transactionBookmarkDao(), ledgerDao)
        debtLoanRepository = DebtLoanRepository(db.debtLoanDao(), accountDao, ledgerDao)

        viewModel = AddTransactionViewModel(
            transactionRepository = transactionRepository,
            accountRepository = accountRepository,
            envelopeRepository = envelopeRepository,
            assetRepository = assetRepository,
            bookmarkRepository = bookmarkRepository,
            debtLoanRepository = debtLoanRepository
        )
    }

    @Test
    fun paymentAccounts_includesCreditCardsAndExcludesTaxReceivables() = runTest {
        val hdfcBank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val cash = accountDao.insertAccount(
            AccountEntity(
                name = "Cash Wallet",
                type = AccountType.ASSET,
                subType = AccountSubType.CASH
            )
        )
        val creditCard = accountDao.insertAccount(
            AccountEntity(
                name = "SBI Credit Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val advanceTax = accountDao.insertAccount(
            AccountEntity(
                name = "Advance Tax Paid",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        val paymentAccounts = viewModel.paymentAccountsState.first { it.isNotEmpty() }
        val accountIds = paymentAccounts.map { it.id }

        assertTrue(accountIds.contains(hdfcBank))
        assertTrue(accountIds.contains(cash))
        assertTrue(accountIds.contains(creditCard))
        assertTrue(!accountIds.contains(advanceTax))
    }

    @Test
    fun depositAccounts_excludesCreditCardsAndTaxReceivables() = runTest {
        val hdfcBank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val creditCard = accountDao.insertAccount(
            AccountEntity(
                name = "SBI Credit Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val tdsReceivable = accountDao.insertAccount(
            AccountEntity(
                name = "TDS Receivable",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        val depositAccounts = viewModel.depositAccountsState.first { it.isNotEmpty() }
        val accountIds = depositAccounts.map { it.id }

        assertTrue(accountIds.contains(hdfcBank))
        assertTrue(!accountIds.contains(creditCard))
        assertTrue(!accountIds.contains(tdsReceivable))
    }

    @Test
    fun loadTransactionForEdit_expenseWithTaxAndFriction_derivesBaseAmountWithoutCompounding() =
        runTest {
            val cc = accountDao.insertAccount(
                AccountEntity(
                    name = "Axis Credit Card",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.CREDIT_CARD
                )
            )
            val dining = accountDao.insertAccount(
                AccountEntity(
                    name = "Dining Out",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )

            // Expense: Base = 1000.0, Tax = 180.0, Friction = 20.0 -> Gross = 1200.0
            val journalId = transactionRepository.recordExpense(
                amount = 1000.0,
                fromAccountId = cc,
                categoryAccountId = dining,
                description = "Team Dinner",
                taxAmount = 180.0,
                frictionalCost = 20.0
            )

            val prefill = viewModel.loadTransactionForEdit(journalId).first()
            assertNotNull(prefill)
            assertEquals(1, prefill!!.tabIndex) // Expense tab
            assertEquals(
                1000.0,
                prefill.baseAmount,
                0.001
            ) // Correct base amount derived from gross - tax - friction!
            assertEquals(cc, prefill.primaryAccountId) // Credit card resolved as payment account
            assertEquals(dining, prefill.secondaryAccountId)
            assertEquals(180.0, prefill.taxAmount, 0.001)
            assertEquals(20.0, prefill.frictionalCost, 0.001)
        }

    @Test
    fun loadTransactionForEdit_multiLegIncomeWithTds_resolvesGrossIncomeAndLiquidDepositAccount() =
        runTest {
            val bank = accountDao.insertAccount(
                AccountEntity(
                    name = "ICICI Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val consulting = accountDao.insertAccount(
                AccountEntity(
                    name = "Consulting Income",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )

            // Gross Income: 50,000.0, TDS withheld: 5,000.0 -> Net deposit: 45,000.0
            val journalId = transactionRepository.recordIncome(
                amount = 50000.0,
                toAccountId = bank,
                categoryAccountId = consulting,
                description = "Consulting Invoice #101",
                taxAmount = 5000.0, // TDS
                frictionalCost = 0.0
            )

            val prefill = viewModel.loadTransactionForEdit(journalId).first()
            assertNotNull(prefill)
            assertEquals(0, prefill!!.tabIndex) // Income tab
            assertEquals(50000.0, prefill.baseAmount, 0.001) // Gross revenue, not net or TDS!
            assertEquals(bank, prefill.primaryAccountId) // Liquid deposit account
            assertEquals(consulting, prefill.secondaryAccountId)
            assertEquals(5000.0, prefill.taxAmount, 0.001)
        }

    @Test
    fun transferAccounts_excludesPersonalLendingPayable() = runTest {
        val hdfcBank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val personalLoanFromFriend = accountDao.insertAccount(
            AccountEntity(
                name = "Borrowed from Alex",
                type = AccountType.LIABILITY,
                subType = AccountSubType.PAYABLE
            )
        )
        val bankLoan = accountDao.insertAccount(
            AccountEntity(
                name = "Home Loan",
                type = AccountType.LIABILITY,
                subType = AccountSubType.LOAN
            )
        )

        val transferAccounts = viewModel.transferAccountsState.first { it.isNotEmpty() }
        val accountIds = transferAccounts.map { it.id }

        assertTrue(accountIds.contains(hdfcBank))
        assertTrue(accountIds.contains(bankLoan))
        // Verify personal lending (PAYABLE) is strictly excluded from transfer accounts
        assertTrue(!accountIds.contains(personalLoanFromFriend))
    }

    @Test
    fun computeSplitShares_equalAndExact_balancesAndHandlesRounding() {
        val participants = listOf(
            SplitParticipantUi(name = "Rahul"),
            SplitParticipantUi(name = "Priya")
        )
        val equalResult = computeSplitShares(1000.0, SplitMode.EQUAL, participants)
        assertTrue(equalResult.isValid)
        assertEquals(333.34, equalResult.myShare, 0.001)
        assertEquals(333.33, equalResult.friendShares[0].second, 0.001)
        assertEquals(333.33, equalResult.friendShares[1].second, 0.001)

        val exactParticipants = listOf(
            SplitParticipantUi(name = "Rahul", exactShareText = "600"),
            SplitParticipantUi(name = "Priya", exactShareText = "200")
        )
        val exactResult = computeSplitShares(1000.0, SplitMode.EXACT, exactParticipants)
        assertTrue(exactResult.isValid)
        assertEquals(200.0, exactResult.myShare, 0.001)
    }

    @Test
    fun saveSplitExpense_postsUserShareToExpenseAndAutoNetsCreditorPayable() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val foodCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Food & Dining",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        // Pre-existing Payable to Rahul of 400.0
        debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Rahul",
            debtType = DebtType.BORROWED_FROM_OTHER,
            amount = 400.0,
            bankAccountId = bankId
        )

        viewModel.saveSplitExpense(
            myShare = 1000.0,
            friendShares = listOf("Rahul" to 1000.0, "Priya" to 1000.0),
            fromAccountId = bankId,
            categoryAccountId = foodCatId,
            envelopeId = null,
            description = "Goa Dinner",
            notes = ""
        )
        viewModel.saveSuccessEvent.first()

        val foodLegs = ledgerDao.observeTransactionsForAccount(foodCatId).first()
            .flatMap { it.legs }
            .filter { it.accountId == foodCatId }
        val foodBalance = foodLegs.sumOf { it.amount }
        assertEquals(1000.0, foodBalance, 0.001)

        val summaries = debtLoanRepository.observeDebtLoanSummaries().first()
        val rahulPayable = summaries.firstOrNull {
            it.counterpartyName.equals(
                "Rahul",
                ignoreCase = true
            ) && it.debtType == DebtType.BORROWED_FROM_OTHER
        }
        val rahulReceivable = summaries.firstOrNull {
            it.counterpartyName.equals(
                "Rahul",
                ignoreCase = true
            ) && it.debtType == DebtType.LENT_TO_OTHER
        }
        val priyaReceivable = summaries.firstOrNull {
            it.counterpartyName.equals(
                "Priya",
                ignoreCase = true
            ) && it.debtType == DebtType.LENT_TO_OTHER
        }

        assertNotNull(rahulPayable)
        assertEquals(0.0, rahulPayable!!.currentBalance, 0.001)
        assertNotNull(rahulReceivable)
        assertEquals(600.0, rahulReceivable!!.currentBalance, 0.001)
        assertNotNull(priyaReceivable)
        assertEquals(1000.0, priyaReceivable!!.currentBalance, 0.001)
    }

    @Test
    fun splitExpenseWithTaxAndFriction_roundTripsExactPreSplitAmountsOnEditPrefill() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val foodCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val taxCatId = accountDao.insertAccount(
            AccountEntity(
                name = "GST Paid",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        // 50/50 split of base=100, tax=18, fee=2 -> total=120, user=(50, 9, 1), friend=60
        viewModel.saveSplitExpense(
            myShare = 50.0,
            friendShares = listOf("Rahul" to 60.0),
            fromAccountId = bankId,
            categoryAccountId = foodCatId,
            envelopeId = null,
            description = "Taxed Split Dinner",
            notes = "",
            taxAmount = 9.0,
            frictionalCost = 1.0,
            taxAccountId = taxCatId,
            grossTaxAmount = 18.0,
            grossFrictionalCost = 2.0
        )
        viewModel.saveSuccessEvent.first()

        val savedTx = ledgerDao.observeTransactionsForAccount(bankId).first().single()
        val journalId = savedTx.journal.id
        assertEquals(18.0, savedTx.journal.splitGrossTaxAmount!!, 0.001)
        assertEquals(2.0, savedTx.journal.splitGrossFrictionAmount!!, 0.001)

        val prefill = viewModel.loadTransactionForEdit(journalId).first()
        assertNotNull(prefill)
        assertEquals(100.0, prefill!!.baseAmount, 0.001)
        assertEquals(18.0, prefill.taxAmount, 0.001)
        assertEquals(2.0, prefill.frictionalCost, 0.001)
        assertTrue(prefill.isSplitEnabled)
        assertEquals(SplitMode.EXACT, prefill.splitMode)
        assertEquals(1, prefill.splitParticipants.size)
        assertEquals("60", prefill.splitParticipants[0].exactShareText)

        // Re-save unchanged using the same SubmitHelper allocation math
        val totalBill = 100.0 + 18.0 + 2.0
        val calc = computeSplitShares(totalBill, prefill.splitMode, prefill.splitParticipants)
        assertTrue(calc.isValid)
        val ratio = calc.myShare / totalBill
        viewModel.updateSplitExpense(
            journalId = journalId,
            myShare = calc.myShare - (prefill.taxAmount * ratio) - (prefill.frictionalCost * ratio),
            friendShares = calc.friendShares,
            fromAccountId = bankId,
            categoryAccountId = foodCatId,
            envelopeId = null,
            description = prefill.description,
            notes = prefill.notes,
            taxAmount = prefill.taxAmount * ratio,
            frictionalCost = prefill.frictionalCost * ratio,
            taxAccountId = prefill.taxAccountId,
            timestamp = prefill.timestamp,
            grossTaxAmount = prefill.taxAmount,
            grossFrictionalCost = prefill.frictionalCost
        )
        viewModel.saveSuccessEvent.first()

        val reSavedTx = ledgerDao.observeTransactionsForAccount(bankId).first().single()
        assertEquals(9.0, reSavedTx.journal.taxAmount, 0.001)
        assertEquals(1.0, reSavedTx.journal.frictionalCost, 0.001)
        assertEquals(18.0, reSavedTx.journal.splitGrossTaxAmount!!, 0.001)
        assertEquals(2.0, reSavedTx.journal.splitGrossFrictionAmount!!, 0.001)
        val bankCredit = reSavedTx.legs.single { it.accountId == bankId }.amount
        assertEquals(120.0, bankCredit, 0.001)
    }

    @Test
    fun splitExpenseEditPrefill_legacyNullGrossMetadata_fallsBackToJournalTaxAndFriction() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val foodCatId = accountDao.insertAccount(
                AccountEntity(
                    name = "Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val taxCatId = accountDao.insertAccount(
                AccountEntity(
                    name = "GST Paid",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )

            viewModel.saveSplitExpense(
                myShare = 50.0,
                friendShares = listOf("Priya" to 60.0),
                fromAccountId = bankId,
                categoryAccountId = foodCatId,
                envelopeId = null,
                description = "Legacy Split",
                notes = "",
                taxAmount = 9.0,
                frictionalCost = 1.0,
                taxAccountId = taxCatId,
                grossTaxAmount = null,
                grossFrictionalCost = null
            )
            viewModel.saveSuccessEvent.first()

            val savedTx = ledgerDao.observeTransactionsForAccount(bankId).first().single()
            val prefill = viewModel.loadTransactionForEdit(savedTx.journal.id).first()
            assertNotNull(prefill)
            assertEquals(9.0, prefill!!.taxAmount, 0.001)
            assertEquals(1.0, prefill.frictionalCost, 0.001)
            assertEquals(110.0, prefill.baseAmount, 0.001)
        }

    @Test
    fun splitExpenseEditPrefill_renamedAndLegacyP2pAccounts_stillReconstructsParticipants() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val foodCatId = accountDao.insertAccount(
                AccountEntity(
                    name = "Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val renamedAccId = accountDao.insertAccount(
                AccountEntity(
                    name = "Rahul Roommate",
                    type = AccountType.ASSET,
                    subType = AccountSubType.RECEIVABLE
                )
            )
            val legacyAccId = accountDao.insertAccount(
                AccountEntity(
                    name = "Receivable: Priya",
                    type = AccountType.ASSET,
                    subType = AccountSubType.RECEIVABLE
                )
            )

            val journalId = transactionRepository.recordSplitExpense(
                myShare = 100.0,
                additionalDebitLegs = listOf(
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = renamedAccId,
                        amount = 50.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                    ),
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = legacyAccId,
                        amount = 50.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                    )
                ),
                fromAccountId = bankId,
                categoryAccountId = foodCatId,
                description = "Renamed P2P Split"
            )

            val prefill = viewModel.loadTransactionForEdit(journalId).first()
            assertNotNull(prefill)
            assertTrue(prefill!!.isSplitEnabled)
            assertEquals(200.0, prefill.baseAmount, 0.001)
            assertEquals(
                listOf("Rahul Roommate", "Priya"),
                prefill.splitParticipants.map { it.name }
            )
        }

    @Test
    fun editPrefill_nonSplitJournalWithRenamedReceivable_doesNotMisclassifyAsSplit() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val foodCatId = accountDao.insertAccount(
                AccountEntity(
                    name = "Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val customReceivableId = accountDao.insertAccount(
                AccountEntity(
                    name = "Office Reimbursable",
                    type = AccountType.ASSET,
                    subType = AccountSubType.RECEIVABLE
                )
            )

            val journalId = ledgerDao.insertBalancedTransaction(
                journal = com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                    timestamp = 1_700_000_000_000L,
                    description = "Manual non-split entry",
                    referenceNo = "MANUAL-CUSTOM"
                ),
                legs = listOf(
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = foodCatId,
                        amount = 100.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                    ),
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = customReceivableId,
                        amount = 50.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                    ),
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = bankId,
                        amount = 150.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                    )
                )
            )

            val prefill = viewModel.loadTransactionForEdit(journalId).first()
            assertNotNull(prefill)
            assertTrue(!prefill!!.isSplitEnabled)
            assertTrue(prefill.splitParticipants.isEmpty())
        }

    @Test
    fun addTransactionViewModel_hidesSuspenseUncategorizedCategories() = runTest {
        accountDao.insertAccount(
            AccountEntity(
                name = "Uncategorized",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        accountDao.insertAccount(
            AccountEntity(
                name = "Uncategorized Income",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )

        val expenses = viewModel.expenseCategoriesState.first { it.isNotEmpty() }
        val incomes = viewModel.incomeCategoriesState.first { it.isNotEmpty() }

        assertTrue(expenses.any { it.name == "Food" })
        assertTrue(expenses.none { it.name.equals("Uncategorized", ignoreCase = true) })
        assertTrue(incomes.any { it.name == "Salary" })
        assertTrue(incomes.none { it.name.equals("Uncategorized Income", ignoreCase = true) })
    }
}
