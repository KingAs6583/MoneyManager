package com.fidluc.moneymanager.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.data.database.TransactionRunner
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar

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
}
