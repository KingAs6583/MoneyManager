package com.fidluc.moneymanager.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.data.database.TransactionRunner
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.AssetDepreciationScheduleBuilder
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import kotlin.math.abs

class AssetRepositoryTest : BaseDatabaseTest() {

    private lateinit var assetRepository: AssetRepository

    @Before
    override fun setUp() {
        super.setUp()
        assetRepository = AssetRepository(
            assetDao = assetDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            debtLoanDao = debtLoanDao,
            ioDispatcher = Dispatchers.Unconfined,
            transactionRunner = object : TransactionRunner {
                override suspend fun <T> run(block: suspend () -> T): T =
                    db.withTransaction { block() }
            }
        )
    }

    @Test
    fun capitalizeAsset_calculatesExactCalendarMonthCadence() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Checking Account",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        val cal = Calendar.getInstance().apply {
            set(2024, Calendar.JANUARY, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val purchaseDate = cal.timeInMillis

        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "MacBook Pro M3",
            category = AssetCategory.ELECTRONICS,
            purchaseDate = purchaseDate,
            purchaseCost = 120000.0,
            frictionalCost = 0.0,
            usefulLifeMonths = 12,
            salvageValue = 0.0,
            downPaymentAmount = 120000.0,
            downPaymentAccountId = bankAccountId
        )

        assertTrue(assetId > 0)
        val assetWithSchedules = assetRepository.observeAssetWithSchedules(assetId).first()
        assertNotNull(assetWithSchedules)
        val schedules = assetWithSchedules!!.schedules
        assertEquals(12, schedules.size)

        // Verify schedules match calendar months without 30-day linear drift
        for (i in 1..12) {
            val expectedCal = Calendar.getInstance().apply {
                timeInMillis = purchaseDate
                add(Calendar.MONTH, i)
            }
            assertEquals(
                "Schedule #$i should match calendar month addition",
                expectedCal.timeInMillis,
                schedules[i - 1].periodTimestamp
            )
        }
    }

    @Test
    fun capitalizeAsset_initializesCurrentMarketRateForBullion() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank Savings",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Gold Bar 24K",
            category = AssetCategory.GOLD,
            purchaseCost = 75000.0,
            frictionalCost = 2000.0,
            usefulLifeMonths = 0,
            salvageValue = 0.0,
            quantity = 10.0,
            unit = "Grams",
            purity = "24K",
            depreciationMethod = DepreciationMethod.NONE,
            downPaymentAmount = 77000.0,
            downPaymentAccountId = bankAccountId
        )

        val asset = assetDao.getAssetById(assetId)
        assertNotNull(asset)
        assertEquals(7500.0, asset!!.unitPrice, 0.001)
        assertEquals(7500.0, asset.currentMarketRate, 0.001)
        assertEquals(10.0, asset.quantity, 0.001)
    }

    @Test
    fun capitalizeAsset_allowsDuplicateNamesAcrossPurchases() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank Savings",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        val id1 = assetRepository.capitalizeAssetWithFinancing(
            assetName = "iPhone 15",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 80000.0,
            frictionalCost = 0.0,
            usefulLifeMonths = 24,
            salvageValue = 10000.0,
            downPaymentAmount = 80000.0,
            downPaymentAccountId = bankAccountId
        )

        val id2 = assetRepository.capitalizeAssetWithFinancing(
            assetName = "iPhone 15",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 85000.0,
            frictionalCost = 0.0,
            usefulLifeMonths = 24,
            salvageValue = 10000.0,
            downPaymentAmount = 85000.0,
            downPaymentAccountId = bankAccountId
        )

        assertTrue(id1 > 0)
        assertTrue(id2 > 0)
        assertTrue(id1 != id2)

        val asset1 = assetDao.getAssetById(id1)
        val asset2 = assetDao.getAssetById(id2)
        assertNotNull(asset1)
        assertNotNull(asset2)
        assertEquals("Iphone 15", asset1!!.assetName)
        assertEquals("Iphone 15", asset2!!.assetName)
        // Their underlying account names are automatically disambiguated
        val acc1 = accountDao.getAccountById(asset1.accountId)
        val acc2 = accountDao.getAccountById(asset2.accountId)
        assertEquals("Iphone 15", acc1!!.name)
        assertEquals("Iphone 15 (2)", acc2!!.name)
    }

    @Test
    fun capitalizeAssetWithFinancing_invalidFundingAccount_rollsBackAssetAndAccount() = runTest {
        val initialAccounts = accountDao.getAllAccounts().size
        val initialAssets = assetDao.observeAssetsByStatus(
            com.fidluc.moneymanager.data.database.model.AssetStatus.ACTIVE
        ).first().size

        var failed = false
        try {
            assetRepository.capitalizeAssetWithFinancing(
                assetName = "Rollback Laptop",
                category = AssetCategory.ELECTRONICS,
                purchaseCost = 50000.0,
                usefulLifeMonths = 12,
                downPaymentAmount = 50000.0,
                downPaymentAccountId = 999_999L
            )
        } catch (_: Exception) {
            failed = true
        }

        assertTrue(failed)
        assertEquals(initialAccounts, accountDao.getAllAccounts().size)
        assertEquals(
            initialAssets,
            assetDao.observeAssetsByStatus(
                com.fidluc.moneymanager.data.database.model.AssetStatus.ACTIVE
            ).first().size
        )
    }

    @Test
    fun capitalizeAsset_reducingBalanceWithSalvage_generatesDecliningSchedulesToSalvage() =
        runTest {
            val bankAccountId = accountDao.insertAccount(
                AccountEntity(
                    name = "WDV Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )

            val assetId = assetRepository.capitalizeAssetWithFinancing(
                assetName = "Server Rack WDV",
                category = AssetCategory.ELECTRONICS,
                purchaseCost = 100000.0,
                usefulLifeMonths = 12,
                salvageValue = 20000.0,
                depreciationMethod = DepreciationMethod.REDUCING_BALANCE,
                downPaymentAmount = 100000.0,
                downPaymentAccountId = bankAccountId
            )

            val schedules = assetRepository.observeAssetWithSchedules(assetId).first()!!.schedules
                .sortedBy { it.periodIndex }
            assertEquals(12, schedules.size)
            assertTrue(
                "WDV first period depreciation should exceed second period",
                schedules.first().depreciationAmount > schedules[1].depreciationAmount
            )
            assertEquals(20000.0, schedules.last().bookValue, 0.05)
            assertEquals(80000.0, schedules.last().accumulatedDepreciation, 0.05)
        }

    @Test
    fun capitalizeAsset_reducingBalanceZeroSalvage_usesAnnualFallbackRate() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "WDV Zero Salvage Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Zero Salvage Server",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 100000.0,
            usefulLifeMonths = 12,
            salvageValue = 0.0,
            depreciationMethod = DepreciationMethod.REDUCING_BALANCE,
            downPaymentAmount = 100000.0,
            downPaymentAccountId = bankAccountId
        )

        val schedules = assetRepository.observeAssetWithSchedules(assetId).first()!!.schedules
            .sortedBy { it.periodIndex }
        assertEquals(12, schedules.size)
        assertTrue(schedules.first().depreciationAmount > schedules[1].depreciationAmount)
        assertEquals(0.0, schedules.last().bookValue, 0.05)
    }

    @Test
    fun capitalizeAssetWithFinancing_sameLenderMultipleAssets_createsIndependentLoans() =
        runTest {
            val bankAccountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Split Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )

            val carAssetId = assetRepository.capitalizeAssetWithFinancing(
                assetName = "City Sedan",
                category = AssetCategory.VEHICLE,
                purchaseCost = 500000.0,
                usefulLifeMonths = 60,
                downPaymentAmount = 100000.0,
                downPaymentAccountId = bankAccountId,
                financedAmount = 400000.0,
                loanCounterpartyName = "HDFC Bank",
                loanInterestRate = 9.5,
                loanInterestType = InterestCalculationType.REDUCING,
                loanTenureMonths = 60,
                loanPaymentDueDay = 5,
                loanEmiAmount = 8400.0
            )
            val laptopAssetId = assetRepository.capitalizeAssetWithFinancing(
                assetName = "MacBook Pro",
                category = AssetCategory.ELECTRONICS,
                purchaseCost = 180000.0,
                usefulLifeMonths = 36,
                downPaymentAmount = 30000.0,
                downPaymentAccountId = bankAccountId,
                financedAmount = 150000.0,
                loanCounterpartyName = "HDFC Bank"
            )

            assertTrue(carAssetId > 0L)
            assertTrue(laptopAssetId > 0L)
            val loanAccounts = accountDao.getAllAccounts().filter {
                it.name.startsWith("Loan: HDFC Bank - ", ignoreCase = true)
            }
            assertEquals(2, loanAccounts.size)
            val carLoanAcc =
                loanAccounts.firstOrNull { it.name.contains("City Sedan", ignoreCase = true) }
            val laptopLoanAcc =
                loanAccounts.firstOrNull { it.name.contains("MacBook Pro", ignoreCase = true) }
            assertNotNull(carLoanAcc)
            assertNotNull(laptopLoanAcc)
            assertTrue(carLoanAcc!!.id != laptopLoanAcc!!.id)

            val carDebt = debtLoanDao.getDebtLoanByAccountId(carLoanAcc.id)!!
            val laptopDebt = debtLoanDao.getDebtLoanByAccountId(laptopLoanAcc.id)!!
            assertEquals(400000.0, carDebt.principalAmount, 0.001)
            assertEquals(9.5, carDebt.interestRate, 0.001)
            assertEquals(InterestCalculationType.REDUCING, carDebt.interestType)
            assertEquals(60, carDebt.tenureMonths)
            assertEquals(5, carDebt.paymentDueDay)
            assertEquals(8400.0, carDebt.emiAmount!!, 0.001)
            assertEquals(150000.0, laptopDebt.principalAmount, 0.001)
        }

    @Test
    fun capitalizeAsset_avoidsArchivedCollision_andUpdatePreservesSuffixWhenNameUnchanged() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Collision Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            accountDao.insertAccount(
                AccountEntity(
                    name = "Honda City",
                    type = AccountType.ASSET,
                    subType = AccountSubType.PHYSICAL_ASSET,
                    isActive = false
                )
            )

            val assetId = assetRepository.capitalizeAssetWithFinancing(
                assetName = "Honda City",
                category = AssetCategory.VEHICLE,
                purchaseCost = 200_000.0,
                usefulLifeMonths = 60,
                downPaymentAmount = 200_000.0,
                downPaymentAccountId = bankId,
                financedAmount = 0.0
            )
            val asset = assetRepository.getAssetById(assetId)!!
            val assetAcc = accountDao.getAccountById(asset.accountId)!!
            assertEquals("Honda City (2)", assetAcc.name)

            // Updating unrelated notes (assetName unchanged) must preserve the suffixed account name
            assetRepository.updateAsset(asset.copy(notes = "Updated insurance policy"))
            val afterUpdateAcc = accountDao.getAccountById(asset.accountId)!!
            assertEquals("Honda City (2)", afterUpdateAcc.name)
        }

    private suspend fun assertAllJournalsBalanced() {
        val journals = ledgerDao.getAllJournalEntries()
        for (j in journals) {
            val legs = ledgerDao.getLedgerEntriesByJournalId(j.id)
            val dr = legs.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
            val cr = legs.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }
            assertEquals("Journal ${j.id} (${j.description}) unbalanced", dr, cr, 0.0001)
        }
    }

    @Test
    fun tc06_08_editExistingLoanAssetCost_thenVoidAndDelete_restoresExactPrincipal() = runTest {
        val loanAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Loan: HDFC Personal",
                type = AccountType.LIABILITY,
                subType = AccountSubType.LOAN
            )
        )
        val bankAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        debtLoanDao.insertDebtLoan(
            DebtLoanEntity(
                accountId = loanAccId,
                debtType = DebtType.FORMAL_LOAN,
                counterpartyName = "HDFC Personal",
                principalAmount = 100_000.0,
                startDate = 1000L
            )
        )
        // Initial disbursement of 100,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1000L, description = "Loan Disbursement"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccId,
                    amount = 100_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = loanAccId,
                    amount = 100_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // Capitalize 50,000 asset onto existing loan
        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Studio Camera",
            category = AssetCategory.ELECTRONICS,
            purchaseDate = 2000L,
            purchaseCost = 50_000.0,
            usefulLifeMonths = 24,
            financedAmount = 50_000.0,
            loanAccountId = loanAccId
        )
        val afterCap = debtLoanDao.getDebtLoanByAccountId(loanAccId)!!
        assertEquals(150_000.0, afterCap.principalAmount, 0.01)

        // Edit asset cost from 50,000 -> 55,000 (+5,000 delta)
        val asset = assetRepository.getAssetById(assetId)!!
        assetRepository.updateAsset(asset.copy(purchaseCost = 55_000.0))
        val afterEdit = debtLoanDao.getDebtLoanByAccountId(loanAccId)!!
        assertEquals(155_000.0, afterEdit.principalAmount, 0.01)
        assertAllJournalsBalanced()

        // Void acquisition journal, then delete already-voided journal -> zero double-reversal
        val txRepo = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ioDispatcher = Dispatchers.Unconfined,
            database = db
        )
        val acqJournal = ledgerDao.getAllJournalEntries()
            .first { it.linkedAssetId == assetId && it.description.startsWith("Acquisition") }
        txRepo.voidTransaction(acqJournal.id, "Undo purchase")
        val afterVoid = debtLoanDao.getDebtLoanByAccountId(loanAccId)!!
        assertEquals(100_000.0, afterVoid.principalAmount, 0.01)

        txRepo.deleteTransaction(acqJournal.id)
        val afterDelete = debtLoanDao.getDebtLoanByAccountId(loanAccId)!!
        assertEquals(100_000.0, afterDelete.principalAmount, 0.01)
        assertAllJournalsBalanced()
    }

    @Test
    fun canEditPurchaseCost_locksOnceLinkedLoanHasEmiRepayment() = runTest {
        val bankAccId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Bike",
            category = AssetCategory.VEHICLE,
            purchaseDate = 1000L,
            purchaseCost = 100_000.0,
            usefulLifeMonths = 60,
            financedAmount = 100_000.0,
            loanCounterpartyName = "SBI Auto"
        )
        assertTrue(assetRepository.canEditPurchaseCost(assetId))

        val loanId = assetRepository.getLinkedLoanIdForAsset(assetId)!!
        val loan = debtLoanDao.getDebtLoanById(loanId)!!
        // Record an EMI repayment against the linked loan (> 0.005)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2000L, description = "EMI #1"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = loan.accountId,
                    amount = 2000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccId,
                    amount = 2000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        assertFalse(assetRepository.canEditPurchaseCost(assetId))
    }

    @Test
    fun updateAsset_enforcesInvariants_recalculatesUnitPrice_andSyncsRates() = runTest {
        val bankAccId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Printer",
            category = AssetCategory.ELECTRONICS,
            purchaseDate = 1000L,
            purchaseCost = 20_000.0,
            salvageValue = 2_000.0,
            usefulLifeMonths = 12,
            quantity = 2.0,
            downPaymentAmount = 20_000.0,
            downPaymentAccountId = bankAccId
        )
        val original = assetRepository.getAssetById(assetId)!!

        // Invalid cost / salvage / quantity rejected
        listOf(
            original.copy(purchaseCost = Double.NaN),
            original.copy(purchaseCost = Double.POSITIVE_INFINITY),
            original.copy(purchaseCost = 0.0),
            original.copy(salvageValue = 25_000.0),
            original.copy(quantity = 0.0)
        ).forEach { invalid ->
            var threw = false
            try {
                assetRepository.updateAsset(invalid)
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected rejection for $invalid", threw)
        }

        // Changing only quantity recalculates unitPrice and syncs rates
        assetRepository.updateAsset(
            original.copy(
                quantity = 4.0,
                expectedReturnRate = 11.5,
                opportunityCostRate = 7.25
            )
        )
        val updated = assetRepository.getAssetById(assetId)!!
        assertEquals(5_000.0, updated.unitPrice, 0.001)
        assertEquals(11.5, updated.expectedReturnRate, 0.001)
        assertEquals(7.25, updated.opportunityCostRate, 0.001)

        // After 1 executed schedule, changing salvage / life / method must throw
        val sched = assetRepository.observeAssetWithSchedules(assetId).first()!!.schedules.first()
        val depExpId = accountDao.insertAccount(
            AccountEntity(
                name = "Dep Exp",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val jId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2000L, description = "Dep"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = depExpId,
                    amount = sched.depreciationAmount,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = updated.accountId,
                    amount = sched.depreciationAmount,
                    entryType = EntryType.CREDIT
                )
            )
        )
        assetRepository.markScheduleExecuted(sched.id, jId)

        listOf(
            updated.copy(salvageValue = 4_000.0),
            updated.copy(usefulLifeMonths = 24),
            updated.copy(depreciationMethod = DepreciationMethod.REDUCING_BALANCE)
        ).forEach { blocked ->
            var threw = false
            try {
                assetRepository.updateAsset(blocked)
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected lock after executed schedule for $blocked", threw)
        }
    }

    @Test
    fun capitalizeAssetWithFinancing_rejectsInvalidInputs_andBalancesAllModes() = runTest {
        val bankAccId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )

        // Reject invalid inputs (including financed > 0 without loan or lender name)
        val invalidCalls = listOf<suspend () -> Long>(
            {
                assetRepository.capitalizeAssetWithFinancing(
                    "Bad",
                    AssetCategory.ELECTRONICS,
                    purchaseCost = 0.0,
                    usefulLifeMonths = 12
                )
            },
            {
                assetRepository.capitalizeAssetWithFinancing(
                    "Bad",
                    AssetCategory.ELECTRONICS,
                    purchaseCost = 100.0,
                    salvageValue = 200.0,
                    usefulLifeMonths = 12
                )
            },
            {
                assetRepository.capitalizeAssetWithFinancing(
                    "Bad",
                    AssetCategory.ELECTRONICS,
                    purchaseCost = 100.0,
                    usefulLifeMonths = 12,
                    quantity = 0.0
                )
            },
            {
                assetRepository.capitalizeAssetWithFinancing(
                    "Bad",
                    AssetCategory.ELECTRONICS,
                    purchaseCost = Double.NaN,
                    usefulLifeMonths = 12
                )
            },
            {
                assetRepository.capitalizeAssetWithFinancing(
                    assetName = "No Lender",
                    category = AssetCategory.ELECTRONICS,
                    purchaseCost = 50_000.0,
                    usefulLifeMonths = 12,
                    financedAmount = 50_000.0
                )
            }
        )
        for (call in invalidCalls) {
            var threw = false
            try {
                call()
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected IllegalArgumentException for invalid capitalization", threw)
        }

        // Valid modes: Cash + Frictional (Gold Rule), Opening Balance, New Loan, Split
        assetRepository.capitalizeAssetWithFinancing(
            assetName = "Cash Gold",
            category = AssetCategory.GOLD,
            purchaseCost = 50_000.0,
            frictionalCost = 2_000.0,
            usefulLifeMonths = 0,
            downPaymentAmount = 52_000.0,
            downPaymentAccountId = bankAccId,
            depreciationMethod = DepreciationMethod.NONE
        )
        assetRepository.capitalizeAssetWithFinancing(
            assetName = "Heirloom Watch",
            category = AssetCategory.OTHER,
            purchaseCost = 15_000.0,
            usefulLifeMonths = 0,
            isOpeningBalance = true,
            depreciationMethod = DepreciationMethod.NONE
        )
        assetRepository.capitalizeAssetWithFinancing(
            assetName = "Loaned Fridge",
            category = AssetCategory.OTHER,
            purchaseCost = 40_000.0,
            usefulLifeMonths = 60,
            financedAmount = 40_000.0,
            loanCounterpartyName = "Axis Consumer"
        )
        assetRepository.capitalizeAssetWithFinancing(
            assetName = "Split TV",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 60_000.0,
            usefulLifeMonths = 36,
            downPaymentAmount = 15_000.0,
            downPaymentAccountId = bankAccId,
            financedAmount = 45_000.0,
            loanCounterpartyName = "Bajaj Finserv"
        )
        assertAllJournalsBalanced()
    }

    @Test
    fun disposeAsset_coversGainLossBreakEvenFeesExceedingGross_andScrappedWithFees() = runTest {
        val bankAccId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )

        // 1. SOLD with gain
        val gainId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Gain Asset",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 10_000.0,
            usefulLifeMonths = 24,
            downPaymentAmount = 10_000.0,
            downPaymentAccountId = bankAccId
        )
        assertTrue(
            assetRepository.disposeAsset(
                gainId,
                "SOLD",
                grossSalePrice = 12_000.0,
                sellingFees = 500.0,
                destinationAccountId = bankAccId
            ) > 0L
        )

        // 2. SOLD with loss
        val lossId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Loss Asset",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 10_000.0,
            usefulLifeMonths = 24,
            downPaymentAmount = 10_000.0,
            downPaymentAccountId = bankAccId
        )
        assertTrue(
            assetRepository.disposeAsset(
                lossId,
                "SOLD",
                grossSalePrice = 7_000.0,
                sellingFees = 200.0,
                destinationAccountId = bankAccId
            ) > 0L
        )

        // 3. SOLD break-even
        val evenId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Even Asset",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 10_000.0,
            usefulLifeMonths = 24,
            downPaymentAmount = 10_000.0,
            downPaymentAccountId = bankAccId
        )
        assertTrue(
            assetRepository.disposeAsset(
                evenId,
                "SOLD",
                grossSalePrice = 10_000.0,
                sellingFees = 0.0,
                destinationAccountId = bankAccId
            ) > 0L
        )

        // 4. SOLD with fees > gross proceeds (signedNetProceeds < 0)
        val negNetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Neg Net Asset",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 10_000.0,
            usefulLifeMonths = 24,
            downPaymentAmount = 10_000.0,
            downPaymentAccountId = bankAccId
        )
        assertTrue(
            assetRepository.disposeAsset(
                negNetId,
                "SOLD",
                grossSalePrice = 500.0,
                sellingFees = 1_500.0,
                destinationAccountId = bankAccId
            ) > 0L
        )

        // 5. SCRAPPED with positive disposal fee: requires funding account
        val scrapId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Scrap Asset",
            category = AssetCategory.OTHER,
            purchaseCost = 8_000.0,
            usefulLifeMonths = 24,
            downPaymentAmount = 8_000.0,
            downPaymentAccountId = bankAccId
        )
        var scrapNoAccThrew = false
        try {
            assetRepository.disposeAsset(
                scrapId,
                "SCRAPPED",
                sellingFees = 500.0,
                destinationAccountId = null
            )
        } catch (_: IllegalArgumentException) {
            scrapNoAccThrew = true
        }
        assertTrue(scrapNoAccThrew)
        assertTrue(
            assetRepository.disposeAsset(
                scrapId,
                "SCRAPPED",
                sellingFees = 500.0,
                destinationAccountId = bankAccId
            ) > 0L
        )

        // 6. Invalid disposalType & double-dispose throw
        var badTypeThrew = false
        try {
            assetRepository.disposeAsset(scrapId, "GIFTED")
        } catch (_: IllegalArgumentException) {
            badTypeThrew = true
        }
        assertTrue(badTypeThrew)

        var doubleDisposeThrew = false
        try {
            assetRepository.disposeAsset(
                gainId,
                "SOLD",
                grossSalePrice = 1_000.0,
                destinationAccountId = bankAccId
            )
        } catch (_: IllegalArgumentException) {
            doubleDisposeThrew = true
        }
        assertTrue(doubleDisposeThrew)

        // 7. Zero book value + zero fees returns 0L
        val zeroId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Zero Asset", category = AssetCategory.OTHER,
            purchaseCost = 1_000.0, usefulLifeMonths = 1, salvageValue = 0.0,
            downPaymentAmount = 1_000.0, downPaymentAccountId = bankAccId
        )
        val sched = assetRepository.observeAssetWithSchedules(zeroId).first()!!.schedules.single()
        val depExpId = accountDao.insertAccount(
            AccountEntity(
                name = "Dep Exp Zero",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val zAsset = assetRepository.getAssetById(zeroId)!!
        val jId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2000L, description = "Full Dep"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = depExpId,
                    amount = 1_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = zAsset.accountId,
                    amount = 1_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        assetRepository.markScheduleExecuted(sched.id, jId)
        assertEquals(0L, assetRepository.disposeAsset(zeroId, "SCRAPPED", sellingFees = 0.0))
        assertEquals(AssetStatus.DEPRECIATED, assetRepository.getAssetById(zeroId)!!.status)
        assertAllJournalsBalanced()
    }

    @Test
    fun scheduleBuilder_handlesSlmCostLeSalvage_sinkingFundAndAnnuity_andRoundingRemainder() {
        assertTrue(
            AssetDepreciationScheduleBuilder.buildSchedules(
                assetId = 1L,
                purchaseDate = 1000L,
                purchaseCost = 10_000.0,
                salvageValue = 10_000.0,
                usefulLifeMonths = 12,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE
            ).isEmpty()
        )
        assertTrue(
            AssetDepreciationScheduleBuilder.buildSchedules(
                assetId = 1L,
                purchaseDate = 1000L,
                purchaseCost = 8_000.0,
                salvageValue = 10_000.0,
                usefulLifeMonths = 12,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE
            ).isEmpty()
        )

        val slm = AssetDepreciationScheduleBuilder.buildSchedules(
            assetId = 1L, purchaseDate = 1000L, purchaseCost = 100_000.0, salvageValue = 0.0,
            usefulLifeMonths = 3, depreciationMethod = DepreciationMethod.STRAIGHT_LINE
        )
        val sf = AssetDepreciationScheduleBuilder.buildSchedules(
            assetId = 1L, purchaseDate = 1000L, purchaseCost = 100_000.0, salvageValue = 0.0,
            usefulLifeMonths = 3, depreciationMethod = DepreciationMethod.SINKING_FUND
        )
        val ann = AssetDepreciationScheduleBuilder.buildSchedules(
            assetId = 1L, purchaseDate = 1000L, purchaseCost = 100_000.0, salvageValue = 0.0,
            usefulLifeMonths = 3, depreciationMethod = DepreciationMethod.ANNUITY
        )
        assertEquals(slm.map { it.depreciationAmount }, sf.map { it.depreciationAmount })
        assertEquals(slm.map { it.depreciationAmount }, ann.map { it.depreciationAmount })
        assertEquals(100_000.0, slm.sumOf { it.depreciationAmount }, 0.0001)
    }

    @Test
    fun updateMarketRate_preservesUnitPriceAndMetadata() = runTest {
        val bankAccId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val goldId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Gold Ring",
            category = AssetCategory.GOLD,
            purchaseCost = 70_000.0,
            usefulLifeMonths = 0,
            quantity = 10.0,
            unit = "Grams",
            purity = "22K",
            depreciationMethod = DepreciationMethod.NONE,
            downPaymentAmount = 70_000.0,
            downPaymentAccountId = bankAccId
        )
        val before = assetRepository.getAssetById(goldId)!!
        assetRepository.updateMarketRate(goldId, 8_450.0)
        val after = assetRepository.getAssetById(goldId)!!
        assertEquals(8_450.0, after.currentMarketRate, 0.001)
        assertEquals(before.unitPrice, after.unitPrice, 0.001)
        assertEquals(before.accountId, after.accountId)
        assertEquals(before.purity, after.purity)
        assertTrue(abs(after.updatedAt - before.updatedAt) >= 0L)
    }

    @Test
    fun registerAndUpdateAsset_acceptSalvageRoundingWithinHalfCent() = runTest {
        val bankAccId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Rounded Salvage Item",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 100.00,
            salvageValue = 100.004,
            usefulLifeMonths = 12,
            downPaymentAmount = 100.00,
            downPaymentAccountId = bankAccId
        )
        val created = assetRepository.getAssetById(assetId)!!
        assetRepository.updateAsset(
            created.copy(
                assetName = "Rounded Salvage Item Renamed",
                salvageValue = 100.004
            )
        )
        val updated = assetRepository.getAssetById(assetId)!!
        assertEquals("Rounded Salvage Item Renamed", updated.assetName)
    }

    @Test
    fun updateAsset_nameOnlyWithExecutedScheduleAndTinySalvageDiff_succeeds() = runTest {
        val bankAccId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Laptop X",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 60_000.0,
            salvageValue = 10_000.004,
            usefulLifeMonths = 12,
            downPaymentAmount = 60_000.0,
            downPaymentAccountId = bankAccId
        )
        val existing = assetRepository.getAssetById(assetId)!!
        val depAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Depreciation Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val firstSchedule =
            assetRepository.observeAssetWithSchedules(assetId).first()!!.schedules.first()
        val depJournalId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = firstSchedule.periodTimestamp,
                description = "Depreciation: Laptop X",
                sourceType = SourceType.DEPRECIATION,
                linkedAssetId = assetId
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = depAccId,
                    amount = firstSchedule.depreciationAmount,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = existing.accountId,
                    amount = firstSchedule.depreciationAmount,
                    entryType = EntryType.CREDIT
                )
            )
        )
        assetRepository.markScheduleExecuted(firstSchedule.id, depJournalId)
        assetRepository.updateAsset(
            existing.copy(
                assetName = "Laptop X Pro",
                salvageValue = 10_000.00
            )
        )
        assertEquals("Laptop X Pro", assetRepository.getAssetById(assetId)!!.assetName)
    }

    @Test(expected = IllegalArgumentException::class)
    fun registerAssetWithSchedules_nanPurchaseCost_throwsIllegalArgumentException() = runTest {
        val accId = accountDao.insertAccount(
            AccountEntity(
                name = "Test Asset",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        assetRepository.registerAssetWithSchedules(
            accountId = accId,
            assetName = "Bad Asset",
            category = AssetCategory.ELECTRONICS,
            purchaseDate = 1_700_000_000_000L,
            purchaseCost = Double.NaN,
            usefulLifeMonths = 12
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun registerAssetWithSchedules_salvageExceedsPurchaseCost_throwsIllegalArgumentException() =
        runTest {
            val accId = accountDao.insertAccount(
                AccountEntity(
                    name = "Test Asset 2",
                    type = AccountType.ASSET,
                    subType = AccountSubType.PHYSICAL_ASSET
                )
            )
            assetRepository.registerAssetWithSchedules(
                accountId = accId,
                assetName = "Bad Salvage Asset",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 1_700_000_000_000L,
                purchaseCost = 1000.0,
                salvageValue = 1500.0,
                usefulLifeMonths = 12
            )
        }

    @Test
    fun updateAsset_addUpdateAndRemoveFrictionalCost_syncsJournalAndBalances() = runTest {
        val bankAccId = accountDao.insertAccount(
            AccountEntity(name = "HDFC", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Workstation",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 100_000.0,
            frictionalCost = 0.0,
            usefulLifeMonths = 36,
            downPaymentAmount = 100_000.0,
            downPaymentAccountId = bankAccId
        )
        assertTrue(assetRepository.canEditFrictionalCost(assetId))
        val created = assetRepository.getAssetById(assetId)!!

        // 0 -> 2500 (insert new frictional DEBIT leg & bump CREDIT leg)
        assetRepository.updateAsset(created.copy(frictionalCost = 2_500.0))
        val afterAdd = assetRepository.getAssetById(assetId)!!
        assertEquals(2_500.0, afterAdd.frictionalCost, 0.001)
        val journalAdd = ledgerDao.getCapitalizationJournalForAccount(afterAdd.accountId, assetId)!!
        assertEquals(
            journalAdd.legs.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount },
            journalAdd.legs.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount },
            0.0001
        )
        assertEquals(
            102_500.0,
            journalAdd.legs.single { it.entryType == EntryType.CREDIT }.amount,
            0.001
        )
        assertEquals(
            2_500.0,
            journalAdd.legs.single { it.notes == "Sunk / Acquisition Costs" }.amount,
            0.001
        )

        // 2500 -> 1000 (update existing frictional DEBIT leg & adjust CREDIT leg)
        assetRepository.updateAsset(afterAdd.copy(frictionalCost = 1_000.0))
        val afterUpdate = assetRepository.getAssetById(assetId)!!
        assertEquals(1_000.0, afterUpdate.frictionalCost, 0.001)
        val journalUpd =
            ledgerDao.getCapitalizationJournalForAccount(afterUpdate.accountId, assetId)!!
        assertEquals(
            101_000.0,
            journalUpd.legs.single { it.entryType == EntryType.CREDIT }.amount,
            0.001
        )
        assertEquals(
            1_000.0,
            journalUpd.legs.single { it.notes == "Sunk / Acquisition Costs" }.amount,
            0.001
        )

        // 1000 -> 0 (remove frictional DEBIT leg & restore CREDIT leg)
        assetRepository.updateAsset(afterUpdate.copy(frictionalCost = 0.0))
        val afterRemove = assetRepository.getAssetById(assetId)!!
        assertEquals(0.0, afterRemove.frictionalCost, 0.001)
        val journalRem =
            ledgerDao.getCapitalizationJournalForAccount(afterRemove.accountId, assetId)!!
        assertEquals(2, journalRem.legs.size)
        assertEquals(
            100_000.0,
            journalRem.legs.single { it.entryType == EntryType.CREDIT }.amount,
            0.001
        )
        assertTrue(journalRem.legs.none { it.notes == "Sunk / Acquisition Costs" })
    }

    @Test
    fun updateAsset_frictionalCostOnLoanFundedAsset_syncsLoanPrincipal() = runTest {
        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Office Bike",
            category = AssetCategory.VEHICLE,
            purchaseCost = 80_000.0,
            frictionalCost = 2_000.0,
            usefulLifeMonths = 60,
            financedAmount = 82_000.0,
            loanCounterpartyName = "ICICI Auto"
        )
        val created = assetRepository.getAssetById(assetId)!!
        val loanId = assetRepository.getLinkedLoanIdForAsset(assetId)!!
        assertEquals(82_000.0, debtLoanDao.getDebtLoanById(loanId)!!.principalAmount, 0.001)

        assetRepository.updateAsset(created.copy(frictionalCost = 5_000.0))
        assertEquals(85_000.0, debtLoanDao.getDebtLoanById(loanId)!!.principalAmount, 0.001)
        val journal = ledgerDao.getCapitalizationJournalForAccount(created.accountId, assetId)!!
        assertEquals(
            85_000.0,
            journal.legs.single { it.entryType == EntryType.CREDIT }.amount,
            0.001
        )
        assertEquals(
            5_000.0,
            journal.legs.single { it.notes == "Sunk / Acquisition Costs" }.amount,
            0.001
        )
    }

    @Test
    fun updateAsset_rejectsFrictionalCostOnOpeningBalanceAsset() = runTest {
        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Pre-Owned Desk",
            category = AssetCategory.OTHER,
            purchaseCost = 15_000.0,
            usefulLifeMonths = 60,
            isOpeningBalance = true
        )
        assertTrue(assetRepository.canEditPurchaseCost(assetId))
        org.junit.Assert.assertFalse(assetRepository.hasCapitalizationJournal(assetId))
        org.junit.Assert.assertFalse(assetRepository.canEditFrictionalCost(assetId))

        val existing = assetRepository.getAssetById(assetId)!!
        val failure = runCatching {
            assetRepository.updateAsset(existing.copy(frictionalCost = 1_500.0))
        }
        assertTrue(failure.exceptionOrNull() is IllegalArgumentException)
        assertTrue(
            failure.exceptionOrNull()!!.message!!.contains(
                "opening balance",
                ignoreCase = true
            )
        )
    }

    @Test
    fun updateAsset_rejectsFrictionalCostAfterExecutedDepreciation() = runTest {
        val bankAccId = accountDao.insertAccount(
            AccountEntity(name = "SBI", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Monitor",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 30_000.0,
            frictionalCost = 1_000.0,
            usefulLifeMonths = 12,
            downPaymentAmount = 31_000.0,
            downPaymentAccountId = bankAccId
        )
        val existing = assetRepository.getAssetById(assetId)!!
        val depAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Depreciation Exp",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val firstSchedule =
            assetRepository.observeAssetWithSchedules(assetId).first()!!.schedules.first()
        val depJournalId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = firstSchedule.periodTimestamp,
                description = "Depreciation: Monitor",
                sourceType = SourceType.DEPRECIATION,
                linkedAssetId = assetId
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = depAccId,
                    amount = firstSchedule.depreciationAmount,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = existing.accountId,
                    amount = firstSchedule.depreciationAmount,
                    entryType = EntryType.CREDIT
                )
            )
        )
        assetRepository.markScheduleExecuted(firstSchedule.id, depJournalId)
        org.junit.Assert.assertFalse(assetRepository.canEditFrictionalCost(assetId))

        val failure = runCatching {
            assetRepository.updateAsset(existing.copy(frictionalCost = 2_000.0))
        }
        assertTrue(failure.exceptionOrNull() is IllegalArgumentException)
    }

    @Test(expected = IllegalArgumentException::class)
    fun updateAsset_negativeFrictionalCost_throwsIllegalArgumentException() = runTest {
        val bankAccId = accountDao.insertAccount(
            AccountEntity(name = "Axis", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val assetId = assetRepository.capitalizeAssetWithFinancing(
            assetName = "Keyboard",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 5_000.0,
            usefulLifeMonths = 12,
            downPaymentAmount = 5_000.0,
            downPaymentAccountId = bankAccId
        )
        val existing = assetRepository.getAssetById(assetId)!!
        assetRepository.updateAsset(existing.copy(frictionalCost = -100.0))
    }
}
