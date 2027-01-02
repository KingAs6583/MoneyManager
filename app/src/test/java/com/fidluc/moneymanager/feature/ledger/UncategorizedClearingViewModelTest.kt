package com.fidluc.moneymanager.feature.ledger

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UncategorizedClearingViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var transactionRepo: TransactionRepository
    private val activeViewModels = mutableListOf<UncategorizedClearingViewModel>()

    @Before
    override fun setUp() {
        super.setUp()
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        transactionRepo = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @After
    override fun tearDown() {
        cancelViewModelsAndJoin(*activeViewModels.toTypedArray())
        activeViewModels.clear()
        super.tearDown()
    }

    @Test
    fun uncategorizedClearing_listsOnlyBankStatementSuspenseRowsAndReclassifiesCounterpartyOnly() =
        runTest {
            val bankId =
                accountRepo.createAccount("Union Bank", AccountType.ASSET, AccountSubType.BANK)
            val uncatExpId = accountRepo.createAccount(
                "Uncategorized",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            val uncatIncId = accountRepo.createAccount(
                "Uncategorized Income",
                AccountType.INCOME,
                AccountSubType.INCOME_CATEGORY
            )
            val foodId = accountRepo.createAccount(
                "Food",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            val equityId = accountRepo.createAccount(
                "Owner Equity",
                AccountType.EQUITY,
                AccountSubType.CAPITAL
            )

            // 1. Eligible bank STATEMENT_IMPORT expense row
            val bankExpJournalId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1_700_000_000_000L,
                    description = "UPI UNKNOWN",
                    bankNarration = "UPI/1234/UNKNOWN",
                    sourceType = SourceType.STATEMENT_IMPORT
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = uncatExpId,
                        amount = 450.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 450.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // 2. Manual entry to Uncategorized (MUST be excluded)
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1_700_000_100_000L,
                    description = "Manual Uncat",
                    sourceType = SourceType.MANUAL
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = uncatExpId,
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
            // 3. Non-bank STATEMENT_IMPORT entry (MUST be excluded)
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1_700_000_200_000L,
                    description = "Equity Uncat",
                    sourceType = SourceType.STATEMENT_IMPORT
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = uncatExpId,
                        amount = 200.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = equityId,
                        amount = 200.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // 4. Eligible bank STATEMENT_IMPORT income row
            val bankIncJournalId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1_700_000_300_000L,
                    description = "UNKNOWN CREDIT",
                    sourceType = SourceType.STATEMENT_IMPORT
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
                        accountId = uncatIncId,
                        amount = 300.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val vm = UncategorizedClearingViewModel(transactionRepo, accountRepo).also {
                activeViewModels.add(it)
            }
            val initial = vm.listState.first { !it.isLoading }
            assertEquals(2, initial.rows.size)
            assertEquals(
                setOf(bankExpJournalId, bankIncJournalId),
                initial.rows.map { it.journalId }.toSet()
            )
            assertEquals(750.0, initial.totalAmount, 0.001)
            assertEquals(2, transactionRepo.observeBankUncategorizedCount().first())

            val expCategories = vm.expenseCategories.first { it.isNotEmpty() }
            assertFalse(expCategories.any { it.name.equals("Uncategorized", ignoreCase = true) })

            val targetRow = initial.rows.first { it.journalId == bankExpJournalId }
            vm.quickReclassify(targetRow, foodId, "Food")

            val afterState = vm.listState.first { !it.isLoading && it.rows.size == 1 }
            assertEquals(bankIncJournalId, afterState.rows.first().journalId)

            val updatedJournal = transactionRepo.getTransactionById(bankExpJournalId)!!
            val bankLeg = updatedJournal.legs.first { it.accountId == bankId }
            val catLeg = updatedJournal.legs.first { it.accountId == foodId }
            assertEquals(EntryType.CREDIT, bankLeg.entryType)
            assertEquals(450.0, bankLeg.amount, 0.001)
            assertEquals(EntryType.DEBIT, catLeg.entryType)
            assertEquals(450.0, catLeg.amount, 0.001)
            assertTrue(updatedJournal.journal.updatedAt > 0L)
        }

    @Test
    fun updateBankSuspenseLegForJournal_ignoresNonSuspenseVoidedAndManualJournals() = runTest {
        val bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
        val uncatExpId = accountRepo.createAccount(
            "Uncategorized",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        )
        val foodId =
            accountRepo.createAccount("Food", AccountType.EXPENSE, AccountSubType.EXPENSE_CATEGORY)
        val travelId = accountRepo.createAccount(
            "Travel",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        )

        // 1. Non-suspense leg on STATEMENT_IMPORT -> must be untouched
        val classifiedJournalId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 1_700_000_000_000L,
                description = "SWIGGY",
                sourceType = SourceType.STATEMENT_IMPORT
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = foodId,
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
        // 2. Voided STATEMENT_IMPORT suspense journal -> must be untouched
        val voidedJournalId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 1_700_000_100_000L,
                description = "VOIDED UNCAT",
                sourceType = SourceType.STATEMENT_IMPORT,
                isVoided = true
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = uncatExpId,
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
        // 3. Manual suspense journal -> must be untouched
        val manualJournalId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 1_700_000_200_000L,
                description = "MANUAL UNCAT",
                sourceType = SourceType.MANUAL
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = uncatExpId,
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

        assertEquals(
            0,
            ledgerDao.updateBankSuspenseLegForJournal(
                classifiedJournalId,
                travelId,
                AccountType.EXPENSE
            )
        )
        assertEquals(
            0,
            ledgerDao.updateBankSuspenseLegForJournal(
                voidedJournalId,
                travelId,
                AccountType.EXPENSE
            )
        )
        assertEquals(
            0,
            ledgerDao.updateBankSuspenseLegForJournal(
                manualJournalId,
                travelId,
                AccountType.EXPENSE
            )
        )

        assertTrue(transactionRepo.getTransactionById(classifiedJournalId)!!.legs.any { it.accountId == foodId })
        assertTrue(transactionRepo.getTransactionById(voidedJournalId)!!.legs.any { it.accountId == uncatExpId })
        assertTrue(transactionRepo.getTransactionById(manualJournalId)!!.legs.any { it.accountId == uncatExpId })

        // General bulk updateCategoryLegForJournal also blocks voided journals while allowing active non-suspense legs
        assertEquals(
            0,
            ledgerDao.updateCategoryLegForJournal(voidedJournalId, travelId, AccountType.EXPENSE)
        )
        assertEquals(
            1,
            ledgerDao.updateCategoryLegForJournal(
                classifiedJournalId,
                travelId,
                AccountType.EXPENSE
            )
        )
    }

    @Test
    fun observeBankUncategorizedRows_multiLegSplitJournal_emitsSingleRowWithoutDoubleCount() =
        runTest {
            val bankId =
                accountRepo.createAccount("Union Bank", AccountType.ASSET, AccountSubType.BANK)
            val cashId =
                accountRepo.createAccount("Cash Wallet", AccountType.ASSET, AccountSubType.CASH)
            val uncatExpId = accountRepo.createAccount(
                "Uncategorized",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )

            val multiLegJournalId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1_700_000_500_000L,
                    description = "MULTI LEG SPLIT",
                    bankNarration = "SPLIT/DEBIT",
                    sourceType = SourceType.STATEMENT_IMPORT
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = uncatExpId,
                        amount = 350.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = uncatExpId,
                        amount = 150.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 300.0,
                        entryType = EntryType.CREDIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = cashId,
                        amount = 200.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val rows = ledgerDao.observeBankUncategorizedRows().first()
            assertEquals(1, rows.size)
            assertEquals(multiLegJournalId, rows.single().journalId)
            assertEquals(500.0, rows.single().amount, 0.001)
            assertEquals(1, ledgerDao.observeBankUncategorizedCount().first())
        }

    @Test
    fun uncategorizedClearing_includesCashAndCreditCardAndFiltersByMode() = runTest {
        val bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
        val cashId = accountRepo.createAccount("Wallet", AccountType.ASSET, AccountSubType.CASH)
        val cardId = accountRepo.createAccount(
            "ICICI Card",
            AccountType.LIABILITY,
            AccountSubType.CREDIT_CARD
        )
        val uncatExpId = accountRepo.createAccount(
            "Uncategorized",
            AccountType.EXPENSE,
            AccountSubType.EXPENSE_CATEGORY
        )
        val uncatIncId = accountRepo.createAccount(
            "Uncategorized Income",
            AccountType.INCOME,
            AccountSubType.INCOME_CATEGORY
        )

        val bankExp = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 1_000L,
                description = "Bank Exp",
                sourceType = SourceType.STATEMENT_IMPORT
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = uncatExpId,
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
        val cashExp = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 2_000L,
                description = "Cash Exp",
                sourceType = SourceType.STATEMENT_IMPORT
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = uncatExpId,
                    amount = 200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = cashId,
                    amount = 200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        val cardInc = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 3_000L,
                description = "Card Refund",
                sourceType = SourceType.STATEMENT_IMPORT
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = cardId,
                    amount = 50.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = uncatIncId,
                    amount = 50.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val vm = UncategorizedClearingViewModel(transactionRepo, accountRepo).also {
            activeViewModels.add(it)
        }
        val all = vm.listState.first { !it.isLoading }
        assertEquals(setOf(bankExp, cashExp, cardInc), all.rows.map { it.journalId }.toSet())
        assertEquals(3, all.bankOptions.size)

        vm.setFilterMode(SuspenseFilterMode.EXPENSE)
        val expOnly = vm.listState.first { it.filterMode == SuspenseFilterMode.EXPENSE }
        assertEquals(setOf(bankExp, cashExp), expOnly.rows.map { it.journalId }.toSet())

        vm.setFilterMode(SuspenseFilterMode.INCOME)
        val incOnly = vm.listState.first { it.filterMode == SuspenseFilterMode.INCOME }
        assertEquals(setOf(cardInc), incOnly.rows.map { it.journalId }.toSet())
    }
}
