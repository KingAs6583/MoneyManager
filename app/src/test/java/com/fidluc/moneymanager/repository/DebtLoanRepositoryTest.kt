package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DebtLoanRepositoryTest : BaseDatabaseTest() {

    private lateinit var debtLoanRepository: DebtLoanRepository

    @Before
    override fun setUp() {
        super.setUp()
        debtLoanRepository = DebtLoanRepository(
            debtLoanDao = debtLoanDao,
            accountDao = accountDao,
            ledgerDao = ledgerDao,
            ioDispatcher = Dispatchers.Unconfined,
            database = db
        )
    }

    @Test
    fun repeatLoanToSameCounterparty_reusesAccountAndDoesNotCrash() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Main Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        // 1. Initial loan of 500 to "Rahul"
        val firstDebtId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Rahul",
            debtType = DebtType.LENT_TO_OTHER,
            amount = 500.0,
            bankAccountId = bankAccountId
        )
        assertTrue(firstDebtId > 0)

        val firstDebt = debtLoanRepository.getDebtLoanById(firstDebtId)
        assertNotNull(firstDebt)
        val initialAccountId = firstDebt!!.accountId

        var balance = debtLoanRepository.observeOutstandingBalance(initialAccountId).first()
        assertEquals(500.0, balance, 0.001)

        // 2. Second loan of 200 to the same person "Rahul" (without existingAccountId)
        val secondDebtId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Rahul",
            debtType = DebtType.LENT_TO_OTHER,
            amount = 200.0,
            bankAccountId = bankAccountId
        )
        // Should reuse existing debt record and account
        assertEquals(firstDebtId, secondDebtId)

        balance = debtLoanRepository.observeOutstandingBalance(initialAccountId).first()
        assertEquals(700.0, balance, 0.001)

        // Ensure accounts table only has 1 "Lent: Rahul"
        val accounts = accountDao.getAllAccounts()
        val rahulAccounts = accounts.filter { it.name == "Lent: Rahul" }
        assertEquals(1, rahulAccounts.size)

        // 3. Partial repayment of 300
        debtLoanRepository.recordRepayment(
            debtId = firstDebtId,
            accountId = initialAccountId,
            debtType = DebtType.LENT_TO_OTHER,
            repaymentAmount = 300.0,
            bankAccountId = bankAccountId
        )

        balance = debtLoanRepository.observeOutstandingBalance(initialAccountId).first()
        assertEquals(400.0, balance, 0.001)

        val debtAfterRepay = debtLoanRepository.getDebtLoanById(firstDebtId)
        assertNotNull(debtAfterRepay)
        assertEquals(DebtStatus.ACTIVE, debtAfterRepay!!.status)

        // 4. Final repayment of 400 settling the loan
        debtLoanRepository.recordRepayment(
            debtId = firstDebtId,
            accountId = initialAccountId,
            debtType = DebtType.LENT_TO_OTHER,
            repaymentAmount = 400.0,
            bankAccountId = bankAccountId
        )

        balance = debtLoanRepository.observeOutstandingBalance(initialAccountId).first()
        assertEquals(0.0, balance, 0.001)

        val settledDebt = debtLoanRepository.getDebtLoanById(firstDebtId)
        assertNotNull(settledDebt)
        assertEquals(DebtStatus.SETTLED, settledDebt!!.status)
    }

    @Test
    fun formalLoanCreation_updatesLiabilitiesAndSupportsRepayment() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Main Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        val loanId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "HDFC Auto",
            debtType = DebtType.FORMAL_LOAN,
            amount = 15000.0,
            bankAccountId = bankAccountId
        )
        assertTrue(loanId > 0)

        val loan = debtLoanRepository.getDebtLoanById(loanId)
        assertNotNull(loan)
        assertEquals(DebtType.FORMAL_LOAN, loan!!.debtType)

        val balance = debtLoanRepository.observeOutstandingBalance(loan.accountId).first()
        assertEquals(15000.0, balance, 0.001)
    }

    @Test
    fun createLoanWithLedgerEntry_invalidBankAccount_rollsBackAccountAndDebt() = runTest {
        val initialAccounts = accountDao.getAllAccounts().size
        val initialDebts = debtLoanDao.getAllDebts().size

        var failed = false
        try {
            debtLoanRepository.createLoanWithLedgerEntry(
                counterpartyName = "Rollback Test Person",
                debtType = DebtType.LENT_TO_OTHER,
                amount = 2500.0,
                bankAccountId = 999_999L
            )
        } catch (_: Exception) {
            failed = true
        }

        assertTrue(failed)
        assertEquals(initialAccounts, accountDao.getAllAccounts().size)
        assertEquals(initialDebts, debtLoanDao.getAllDebts().size)
    }

    @Test
    fun formalLoanDirectToSeller_debitsAssetCreditsLoanWithNoBankLeg() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val carAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Asset: Honda City",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val assetId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = carAccountId,
                assetName = "Honda City",
                category = AssetCategory.VEHICLE,
                purchaseDate = System.currentTimeMillis(),
                purchaseCost = 800000.0,
                usefulLifeMonths = 120,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE
            )
        )

        val loanId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "ICICI Car Loan",
            debtType = DebtType.FORMAL_LOAN,
            amount = 600000.0,
            bankAccountId = bankAccountId,
            assetId = assetId,
            isDirectToSeller = true,
            directAssetAccountId = carAccountId
        )

        val loan = debtLoanRepository.getDebtLoanById(loanId)
        assertNotNull(loan)
        assertEquals(assetId, loan!!.assetId)

        val journals = ledgerDao.getAllJournalEntries()
        assertEquals(1, journals.size)
        val journal = journals.first()
        val legs = ledgerDao.getLedgerEntriesByJournalId(journal.id)
        assertEquals(assetId, journal.linkedAssetId)
        assertEquals(
            "Loan disbursed to seller from ICICI Car Loan",
            journal.description
        )
        assertEquals(2, legs.size)
        assertTrue(legs.none { it.accountId == bankAccountId })

        val debitLeg = legs.first { it.entryType == EntryType.DEBIT }
        val creditLeg = legs.first { it.entryType == EntryType.CREDIT }
        assertEquals(carAccountId, debitLeg.accountId)
        assertEquals(600000.0, debitLeg.amount, 0.001)
        assertEquals(loan.accountId, creditLeg.accountId)
        assertEquals(600000.0, creditLeg.amount, 0.001)
    }

    @Test
    fun updateDebtLoanDetails_canAssignAndClearCollateralAsset() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "SBI Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val carAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Asset: SUV",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val assetId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = carAccountId,
                assetName = "SUV",
                category = AssetCategory.VEHICLE,
                purchaseDate = System.currentTimeMillis(),
                purchaseCost = 1200000.0,
                usefulLifeMonths = 120,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE
            )
        )

        val loanId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "SBI Auto",
            debtType = DebtType.FORMAL_LOAN,
            amount = 900000.0,
            bankAccountId = bankAccountId
        )

        debtLoanRepository.updateDebtLoanDetails(
            debtId = loanId,
            counterpartyName = "SBI Auto",
            dueDate = null,
            interestRate = 8.5,
            notes = "Linked SUV",
            assetId = assetId,
            clearAssetLink = false
        )
        assertEquals(assetId, debtLoanRepository.getDebtLoanById(loanId)?.assetId)

        debtLoanRepository.updateDebtLoanDetails(
            debtId = loanId,
            counterpartyName = "SBI Auto",
            dueDate = null,
            interestRate = 8.5,
            notes = "Unlinked SUV",
            assetId = null,
            clearAssetLink = true
        )
        assertNull(debtLoanRepository.getDebtLoanById(loanId)?.assetId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun createLoanWithLedgerEntry_directToSellerInsufficientCapCredit_throwsWithoutOrphanLoan() =
        runTest {
            val assetAccId = accountDao.insertAccount(
                AccountEntity(
                    name = "Car Asset",
                    type = AccountType.ASSET,
                    subType = AccountSubType.PHYSICAL_ASSET
                )
            )
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val assetId = db.assetDao().insertAsset(
                com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity(
                    accountId = assetAccId,
                    assetName = "Car",
                    category = com.fidluc.moneymanager.data.database.model.AssetCategory.VEHICLE,
                    purchaseCost = 500_000.0,
                    frictionalCost = 0.0,
                    salvageValue = 50_000.0,
                    usefulLifeMonths = 60,
                    depreciationMethod = com.fidluc.moneymanager.data.database.model.DepreciationMethod.STRAIGHT_LINE,
                    purchaseDate = 1_700_000_000_000L
                )
            )
            // Capitalization journal only covers 100,000, not the 400,000 loan amount.
            ledgerDao.insertBalancedTransaction(
                com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                    timestamp = 1_700_000_000_000L,
                    description = "Partial cap",
                    linkedAssetId = assetId
                ),
                listOf(
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = assetAccId,
                        amount = 100_000.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                    ),
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = bankId,
                        amount = 100_000.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                    )
                )
            )

            debtLoanRepository.createLoanWithLedgerEntry(
                counterpartyName = "Axis Auto",
                debtType = DebtType.FORMAL_LOAN,
                amount = 400_000.0,
                bankAccountId = bankId,
                assetId = assetId,
                isDirectToSeller = true,
                directAssetAccountId = assetAccId
            )
        }

    @Test
    fun recordLoanEmiRepayment_preservesDefaultedStatusWhenBalanceReachesZero() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val loanId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "HDFC Personal Loan",
            debtType = DebtType.FORMAL_LOAN,
            amount = 10_000.0,
            bankAccountId = bankId
        )
        val loan = debtLoanRepository.getDebtLoanById(loanId)!!
        debtLoanDao.updateDebtStatus(loanId, DebtStatus.DEFAULTED)

        debtLoanRepository.recordLoanEmiRepayment(
            debtId = loanId,
            loanAccountId = loan.accountId,
            principalAmount = 10_000.0,
            interestAmount = 0.0,
            interestExpenseAccountId = null,
            bankAccountId = bankId
        )

        assertEquals(0.0, debtLoanDao.getOutstandingBalance(loan.accountId), 0.001)
        assertEquals(DebtStatus.DEFAULTED, debtLoanRepository.getDebtLoanById(loanId)?.status)
    }

    @Test
    fun createLoanWithLedgerEntry_formalLoanSuffixesArchivedCollision_andP2pRejectsArchived() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "ICICI Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            // Insert an archived formal loan account that occupies the base name
            accountDao.insertAccount(
                AccountEntity(
                    name = "Loan: ICICI Auto",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.LOAN,
                    isActive = false
                )
            )
            val loanId = debtLoanRepository.createLoanWithLedgerEntry(
                counterpartyName = "ICICI Auto",
                debtType = DebtType.FORMAL_LOAN,
                amount = 50_000.0,
                bankAccountId = bankId
            )
            val createdLoan = debtLoanRepository.getDebtLoanById(loanId)!!
            val createdAcc = accountDao.getAccountById(createdLoan.accountId)!!
            assertEquals("Loan: ICICI Auto (2)", createdAcc.name)

            // Insert an archived P2P receivable account and ensure creating a P2P loan with same name is rejected
            accountDao.insertAccount(
                AccountEntity(
                    name = "Lent: Rahul",
                    type = AccountType.ASSET,
                    subType = AccountSubType.RECEIVABLE,
                    isActive = false
                )
            )
            var p2pThrown: IllegalArgumentException? = null
            try {
                debtLoanRepository.createLoanWithLedgerEntry(
                    counterpartyName = "Rahul",
                    debtType = DebtType.LENT_TO_OTHER,
                    amount = 1_000.0,
                    bankAccountId = bankId
                )
            } catch (e: IllegalArgumentException) {
                p2pThrown = e
            }
            assertNotNull(p2pThrown)
            assertTrue(p2pThrown!!.message!!.contains("archived", ignoreCase = true))
        }

    @Test
    fun isFormalLoanTopUpJournal_acceptsTaggedAndLegacyTwoLeg_rejectsMultiLegUntagged() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Axis Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val feeId = accountDao.insertAccount(
            AccountEntity(
                name = "Processing Fees",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val loanId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Axis Home Loan",
            debtType = DebtType.FORMAL_LOAN,
            amount = 100_000.0,
            bankAccountId = bankId
        )
        val loan = debtLoanRepository.getDebtLoanById(loanId)!!

        // 1. Tagged top-up recorded via repository
        val taggedTopUpId = debtLoanRepository.recordLoanTopUp(
            debtId = loanId,
            amount = 20_000.0,
            bankAccountId = bankId
        )
        val taggedJwl = ledgerDao.getJournalWithLegsById(taggedTopUpId)!!
        assertTrue(
            com.fidluc.moneymanager.data.repository.isFormalLoanTopUpJournal(
                taggedJwl,
                loan.accountId
            )
        )

        // 2. Legacy untagged 2-leg "Loan Top-Up: ..."
        val legacyTopUpId = ledgerDao.insertBalancedTransaction(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 1_710_000_000_000L,
                description = "Loan Top-Up: Axis Home Loan"
            ),
            listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0L,
                    accountId = bankId,
                    amount = 10_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0L,
                    accountId = loan.accountId,
                    amount = 10_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                )
            )
        )
        val legacyJwl = ledgerDao.getJournalWithLegsById(legacyTopUpId)!!
        assertTrue(
            com.fidluc.moneymanager.data.repository.isFormalLoanTopUpJournal(
                legacyJwl,
                loan.accountId
            )
        )

        // 3. Multi-leg manual journal crediting the loan without LOAN_TOP_UP tag must NOT be classified as top-up
        val multiLegId = ledgerDao.insertBalancedTransaction(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 1_710_000_100_000L,
                description = "Manual Adjustment"
            ),
            listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0L,
                    accountId = bankId,
                    amount = 9_500.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0L,
                    accountId = feeId,
                    amount = 500.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0L,
                    accountId = loan.accountId,
                    amount = 10_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                )
            )
        )
        val multiLegJwl = ledgerDao.getJournalWithLegsById(multiLegId)!!
        org.junit.Assert.assertFalse(
            com.fidluc.moneymanager.data.repository.isFormalLoanTopUpJournal(
                multiLegJwl,
                loan.accountId
            )
        )
    }

    @Test
    fun ensurePersonalDebtLoanForAccount_createsIdempotentP2pRows_andIgnoresNonP2p() = runTest {
        val receivableId = accountDao.insertAccount(
            AccountEntity(
                name = "Receivable: Alex",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )
        val payableId = accountDao.insertAccount(
            AccountEntity(
                name = "Owe: Sam",
                type = AccountType.LIABILITY,
                subType = AccountSubType.PAYABLE
            )
        )
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Checking Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        val createdReceivable = debtLoanRepository.ensurePersonalDebtLoanForAccount(receivableId)
        assertNotNull(createdReceivable)
        assertTrue(createdReceivable!!.id > 0L)
        assertEquals(DebtType.LENT_TO_OTHER, createdReceivable.debtType)
        assertEquals("Alex", createdReceivable.counterpartyName)

        // Idempotent on second call
        val secondCall = debtLoanRepository.ensurePersonalDebtLoanForAccount(receivableId)
        assertEquals(createdReceivable.id, secondCall!!.id)

        val createdPayable = debtLoanRepository.ensurePersonalDebtLoanForAccount(payableId)
        assertNotNull(createdPayable)
        assertEquals(DebtType.BORROWED_FROM_OTHER, createdPayable!!.debtType)
        assertEquals("Sam", createdPayable.counterpartyName)

        // Non-P2P account must return null
        assertNull(debtLoanRepository.ensurePersonalDebtLoanForAccount(bankId))
    }

    @Test
    fun updateDebtLoanDetails_clearFlagsResetNullableFieldsToNull() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val loanId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "ClearTest Bank",
            debtType = DebtType.FORMAL_LOAN,
            amount = 100_000.0,
            bankAccountId = bankId,
            interestRate = 9.5,
            tenureMonths = 36,
            emiAmount = 3200.0,
            paymentDueDay = 5
        )
        // Default clear flags keep existing values
        debtLoanRepository.updateDebtLoanDetails(
            debtId = loanId,
            counterpartyName = "ClearTest Bank",
            dueDate = null,
            interestRate = 9.5,
            notes = "Keep fields"
        )
        val kept = debtLoanRepository.getDebtLoanById(loanId)!!
        assertEquals(36, kept.tenureMonths)
        assertEquals(5, kept.paymentDueDay)
        assertEquals(3200.0, kept.emiAmount!!, 0.001)

        // Explicit clear flags reset back to null
        debtLoanRepository.updateDebtLoanDetails(
            debtId = loanId,
            counterpartyName = "ClearTest Bank",
            dueDate = null,
            interestRate = 9.5,
            notes = "Cleared fields",
            clearTenureMonths = true,
            clearPaymentDueDay = true,
            clearEmiAmount = true
        )
        val cleared = debtLoanRepository.getDebtLoanById(loanId)!!
        assertNull(cleared.tenureMonths)
        assertNull(cleared.paymentDueDay)
        assertNull(cleared.emiAmount)
    }

    @Test
    fun recordLoanEmiRepayment_doesNotUnarchiveArchivedFinanceCategory() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val archivedFinanceId = accountDao.insertAccount(
            AccountEntity(
                name = "Finance Charges",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY,
                isActive = false
            )
        )
        val loanId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "HDFC Auto",
            debtType = DebtType.FORMAL_LOAN,
            amount = 50_000.0,
            bankAccountId = bankId
        )
        val loan = debtLoanRepository.getDebtLoanById(loanId)!!
        debtLoanRepository.recordLoanEmiRepayment(
            debtId = loanId,
            loanAccountId = loan.accountId,
            principalAmount = 1_000.0,
            interestAmount = 200.0,
            interestExpenseAccountId = null,
            bankAccountId = bankId
        )
        assertEquals(false, accountDao.getAccountById(archivedFinanceId)!!.isActive)
    }

    @Test
    fun nonFiniteAmounts_rejectedByRepaymentAndTopUp() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val loanId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Guard Bank",
            debtType = DebtType.FORMAL_LOAN,
            amount = 10_000.0,
            bankAccountId = bankId
        )
        val loan = debtLoanRepository.getDebtLoanById(loanId)!!
        var threwNaN = false
        try {
            debtLoanRepository.recordRepayment(
                loanId,
                loan.accountId,
                DebtType.FORMAL_LOAN,
                Double.NaN,
                bankId
            )
        } catch (_: IllegalArgumentException) {
            threwNaN = true
        }
        assertTrue(threwNaN)

        var threwInf = false
        try {
            debtLoanRepository.recordLoanTopUp(loanId, Double.POSITIVE_INFINITY, bankId)
        } catch (_: IllegalArgumentException) {
            threwInf = true
        }
        assertTrue(threwInf)
    }

    @Test
    fun renamedP2pCounterparty_reusesExistingDebtRecordOnRepeatLend() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val debtId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Ravi",
            debtType = DebtType.LENT_TO_OTHER,
            amount = 1_000.0,
            bankAccountId = bankId
        )
        debtLoanRepository.updateDebtLoanDetails(
            debtId = debtId,
            counterpartyName = "Ravi Kumar",
            dueDate = null,
            interestRate = 0.0,
            notes = ""
        )
        val repeatDebtId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Ravi Kumar",
            debtType = DebtType.LENT_TO_OTHER,
            amount = 500.0,
            bankAccountId = bankId
        )
        assertEquals(debtId, repeatDebtId)
        assertEquals(1_500.0, debtLoanRepository.getDebtLoanById(debtId)!!.principalAmount, 0.001)
    }

    @Test
    fun reuseExistingFlatLoan_withZeroInterestRate_preservesFlatInterestType() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val loanId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Flat Auto",
            debtType = DebtType.FORMAL_LOAN,
            amount = 100_000.0,
            bankAccountId = bankId,
            interestRate = 10.5,
            interestType = InterestCalculationType.FLAT
        )
        val initialLoan = debtLoanRepository.getDebtLoanById(loanId)!!
        val reusedId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Flat Auto",
            debtType = DebtType.FORMAL_LOAN,
            amount = 10_000.0,
            bankAccountId = bankId,
            existingAccountId = initialLoan.accountId,
            interestRate = 0.0,
            interestType = InterestCalculationType.REDUCING
        )
        assertEquals(loanId, reusedId)
        val updated = debtLoanRepository.getDebtLoanById(loanId)!!
        assertEquals(10.5, updated.interestRate, 0.001)
        assertEquals(InterestCalculationType.FLAT, updated.interestType)
    }

    @Test
    fun recoverBadDebt_exceedingWriteOffErrorUsesFormattedCurrency() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Recovery Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val debtId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "WriteOff Contact",
            debtType = DebtType.LENT_TO_OTHER,
            amount = 1000.0,
            bankAccountId = bankId
        )
        debtLoanRepository.writeOffBadDebt(
            debtId = debtId,
            amount = 400.0,
            notes = "Partial write-off"
        )

        var err: IllegalArgumentException? = null
        try {
            debtLoanRepository.recoverBadDebt(
                debtId = debtId,
                amount = 650.50,
                depositAccountId = bankId
            )
        } catch (e: IllegalArgumentException) {
            err = e
        }
        assertNotNull(err)
        val msg = err!!.message!!
        val expectedRecovery =
            com.fidluc.moneymanager.core.utils.FinancialMathUtils.formatCurrency(650.50)
        val expectedWriteOff =
            com.fidluc.moneymanager.core.utils.FinancialMathUtils.formatCurrency(400.0)
        assertTrue(
            "Expected formatted recovery '$expectedRecovery' in '$msg'",
            msg.contains(expectedRecovery)
        )
        assertTrue(
            "Expected formatted write-off '$expectedWriteOff' in '$msg'",
            msg.contains(expectedWriteOff)
        )
    }
}
