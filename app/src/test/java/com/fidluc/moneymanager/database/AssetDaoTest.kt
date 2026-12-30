package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for AssetDao covering capitalized asset registration, "The Gold Rule"
 * frictional sunk cost separation, pre-computed depreciation schedules, and native
 * net book value calculations.
 */
class AssetDaoTest : BaseDatabaseTest() {

    @Test
    fun assetRegistration_separatesBaseCostAndFrictionalSunkCost() = runTest {
        val assetAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "MacBook Pro",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val reserveEnvId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Tech Replacement Reserve",
                colorHex = "#3B82F6",
                iconName = "laptop"
            )
        )

        // Asset holding with Gold Rule separation:
        // Base purchase cost: ₹150,000 (Capitalized)
        // Frictional sunk cost: ₹5,000 (Expensed: delivery, insurance, setup)
        val assetId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = assetAccountId,
                assetName = "MacBook Pro M3 Max",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 1000L,
                purchaseCost = 150000.0,
                frictionalCost = 5000.0,
                salvageValue = 30000.0,
                usefulLifeMonths = 36,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
                reserveEnvelopeId = reserveEnvId
            )
        )
        assertTrue(assetId > 0)

        val asset = assetDao.getAssetById(assetId)
        assertNotNull(asset)
        assertEquals(150000.0, asset!!.purchaseCost, 0.001)
        assertEquals(5000.0, asset.frictionalCost, 0.001)
        assertEquals(reserveEnvId, asset.reserveEnvelopeId)
    }

    @Test
    fun depreciationSchedules_executeAndComputeNetBookValueInSQLite() = runTest {
        val laptopAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Laptop",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val deprecExpenseId = accountDao.insertAccount(
            AccountEntity(
                name = "Depreciation Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val accumDeprecAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Accumulated Depreciation",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )

        val assetId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = laptopAccountId,
                assetName = "Dell XPS 15",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 1000L,
                purchaseCost = 120000.0,
                salvageValue = 0.0,
                usefulLifeMonths = 24,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE
            )
        )

        // Pre-calculated monthly schedules: ₹5,000 per month
        val schedules = listOf(
            DepreciationScheduleEntity(
                assetId = assetId,
                periodIndex = 1,
                periodTimestamp = 2000L,
                depreciationAmount = 5000.0,
                accumulatedDepreciation = 5000.0,
                bookValue = 115000.0
            ),
            DepreciationScheduleEntity(
                assetId = assetId,
                periodIndex = 2,
                periodTimestamp = 3000L,
                depreciationAmount = 5000.0,
                accumulatedDepreciation = 10000.0,
                bookValue = 110000.0
            )
        )
        assetDao.insertSchedules(schedules)

        // Query pending schedules up to timestamp 2500L
        val pending = assetDao.observePendingSchedules(2500L).first()
        assertEquals(1, pending.size)
        assertEquals(1, pending[0].periodIndex)

        // User reviews and executes month 1 depreciation via semi-automated review prompt
        val deprecJournalId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 2000L,
                description = "Dell XPS Month 1 Depreciation",
                sourceType = SourceType.DEPRECIATION
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = deprecExpenseId,
                    amount = 5000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = accumDeprecAccountId,
                    amount = 5000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        assetDao.markScheduleExecuted(pending[0].id, deprecJournalId)

        // Verify native SQL book value calculation
        val bookValues = assetDao.observeAssetBookValues().first()
        assertEquals(1, bookValues.size)
        assertEquals(120000.0, bookValues[0].purchaseCost, 0.001)
        assertEquals(5000.0, bookValues[0].accumulatedDepreciation, 0.001)
        assertEquals(115000.0, bookValues[0].netBookValue, 0.001)

        // Verify observeAssetWithSchedules retrieves both executed and pending schedules
        val assetWithSchedules = assetDao.observeAssetWithSchedules(assetId).first()
        assertNotNull(assetWithSchedules)
        assertEquals(2, assetWithSchedules!!.schedules.size)
        assertTrue(assetWithSchedules.schedules[0].isExecuted)
        assertFalse(assetWithSchedules.schedules[1].isExecuted)
    }

    @Test
    fun assetMaintenanceAndGoldUnits_tracksPhysicalQuantityAndLifetimeMaintenance() = runTest {
        val carAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Honda City",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank Account",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val maintenanceExpenseId = accountDao.insertAccount(
            AccountEntity(
                name = "Car Maintenance",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        // Create asset with physical quantity and market rate
        val assetId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = carAccountId,
                assetName = "Honda City V MT",
                category = AssetCategory.VEHICLE,
                purchaseDate = 1000L,
                purchaseCost = 800000.0,
                frictionalCost = 40000.0,
                salvageValue = 300000.0,
                usefulLifeMonths = 84,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
                quantity = 1.0,
                unit = "UNITS",
                unitPrice = 800000.0,
                currentMarketRate = 720000.0,
                purity = ""
            )
        )

        // Record 2 maintenance transactions linked to this car
        // Maintenance 1: Oil change ₹4,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 2000L,
                description = "Oil Change",
                linkedAssetId = assetId
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = maintenanceExpenseId,
                    amount = 4000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccountId,
                    amount = 4000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // Maintenance 2: Major service ₹8,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 3000L,
                description = "Major Service",
                linkedAssetId = assetId
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = maintenanceExpenseId,
                    amount = 8000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccountId,
                    amount = 8000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // Verify lifetime maintenance cost is ₹12,000 (4,000 + 8,000)
        val lifetimeMaintenance = assetDao.observeAssetLifetimeMaintenanceCost(assetId).first()
        assertEquals(12000.0, lifetimeMaintenance, 0.001)

        // Verify asset retrieval preserves physical metadata
        val retrievedAsset = assetDao.getAssetById(assetId)
        assertNotNull(retrievedAsset)
        assertEquals(1.0, retrievedAsset!!.quantity, 0.001)
        assertEquals("UNITS", retrievedAsset.unit)
        assertEquals(720000.0, retrievedAsset.currentMarketRate, 0.001)
    }

    @Test
    fun assetRegistration_allowsDuplicateNamesForMultiplePurchases() = runTest {
        val account1 = accountDao.insertAccount(
            AccountEntity(
                name = "Gold Account 1",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val account2 = accountDao.insertAccount(
            AccountEntity(
                name = "Gold Account 2",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )

        // Inserting two different asset holdings with the exact same name (e.g. 2 gold coin purchases)
        val assetId1 = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = account1,
                assetName = "Gold Coin 24K",
                category = AssetCategory.GOLD,
                purchaseDate = 1000L,
                purchaseCost = 75000.0,
                usefulLifeMonths = 0,
                depreciationMethod = DepreciationMethod.NONE
            )
        )
        val assetId2 = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = account2,
                assetName = "Gold Coin 24K",
                category = AssetCategory.GOLD,
                purchaseDate = 2000L,
                purchaseCost = 78000.0,
                usefulLifeMonths = 0,
                depreciationMethod = DepreciationMethod.NONE
            )
        )

        assertTrue(assetId1 > 0)
        assertTrue(assetId2 > 0)
        assertTrue(assetId1 != assetId2)
        assertEquals(2, assetDao.observeAssetsByStatus(AssetStatus.ACTIVE).first().size)
    }

    @Test
    fun observeAssetBookValues_andMaintenance_excludeDisposalEntries() = runTest {
        val assetAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Workstation",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val bankAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val repairExpId = accountDao.insertAccount(
            AccountEntity(
                name = "Repairs",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val lossExpId = accountDao.insertAccount(
            AccountEntity(
                name = "Loss on Asset Disposal",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val feeExpId = accountDao.insertAccount(
            AccountEntity(
                name = "Asset Disposal & Selling Fees",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        val assetId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = assetAccId,
                assetName = "Workstation",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 1000L,
                purchaseCost = 100000.0,
                salvageValue = 10000.0,
                usefulLifeMonths = 36,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE
            )
        )

        // Legitimate repair expense: 3,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 2000L,
                description = "RAM upgrade",
                linkedAssetId = assetId
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = repairExpId,
                    amount = 3000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccId,
                    amount = 3000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // Disposal loss expense (must be excluded by both description and account name)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 3000L,
                description = "Disposal (SOLD): Workstation",
                linkedAssetId = assetId
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = lossExpId,
                    amount = 15000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = assetAccId,
                    amount = 15000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // Disposal selling fee expense (must be excluded by account name even with non-standard description)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 4000L,
                description = "Auction commission",
                linkedAssetId = assetId
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeExpId,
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

        val bookValue = assetDao.observeAssetBookValues().first().single()
        assertEquals(3000.0, bookValue.lifetimeMaintenanceCost, 0.001)
        val singleMaint = assetDao.observeAssetLifetimeMaintenanceCost(assetId).first()
        assertEquals(3000.0, singleMaint, 0.001)
        val singleBook = assetDao.observeAssetBookValueById(assetId).first()
        assertNotNull(singleBook)
        assertEquals(3000.0, singleBook!!.lifetimeMaintenanceCost, 0.001)
    }

    @Test
    fun observeAssetBookValues_excludesArchivedAccounts_andProjectsMarketRate() = runTest {
        val activeGoldAcc = accountDao.insertAccount(
            AccountEntity(
                name = "Gold Active",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET,
                isActive = true
            )
        )
        val archivedAcc = accountDao.insertAccount(
            AccountEntity(
                name = "Old Laptop",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET,
                isActive = false
            )
        )

        val goldId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = activeGoldAcc,
                assetName = "Gold Active",
                category = AssetCategory.GOLD,
                purchaseDate = 2000L,
                purchaseCost = 70000.0,
                quantity = 10.0,
                unit = "Grams",
                unitPrice = 7000.0,
                currentMarketRate = 8200.0,
                usefulLifeMonths = 0,
                depreciationMethod = DepreciationMethod.NONE
            )
        )
        val archivedId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = archivedAcc,
                assetName = "Old Laptop",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 1000L,
                purchaseCost = 50000.0,
                usefulLifeMonths = 24,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE
            )
        )

        val bookValues = assetDao.observeAssetBookValues().first()
        assertEquals(1, bookValues.size)
        assertEquals(goldId, bookValues[0].assetId)
        assertEquals(7000.0, bookValues[0].unitPrice, 0.001)
        assertEquals(8200.0, bookValues[0].currentMarketRate, 0.001)

        assertNotNull(assetDao.observeAssetBookValueById(goldId).first())
        assertNotNull(assetDao.observeAssetBookValueById(archivedId).first())
    }

    @Test
    fun observeDisposedAssets_returnsSoldAndDepreciatedNewestFirst() = runTest {
        val acc1 = accountDao.insertAccount(
            AccountEntity(
                name = "A1",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val acc2 = accountDao.insertAccount(
            AccountEntity(
                name = "A2",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val acc3 = accountDao.insertAccount(
            AccountEntity(
                name = "A3",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )

        val activeId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = acc1,
                assetName = "Active",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 3000L,
                purchaseCost = 10000.0,
                usefulLifeMonths = 12,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
                status = AssetStatus.ACTIVE
            )
        )
        val soldOldId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = acc2,
                assetName = "Sold Old",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 1000L,
                purchaseCost = 20000.0,
                usefulLifeMonths = 12,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
                status = AssetStatus.SOLD
            )
        )
        val scrappedNewId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = acc3,
                assetName = "Scrapped New",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 2000L,
                purchaseCost = 15000.0,
                usefulLifeMonths = 12,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
                status = AssetStatus.DEPRECIATED
            )
        )

        val disposed = assetDao.observeDisposedAssets().first()
        assertEquals(listOf(scrappedNewId, soldOldId), disposed.map { it.id })
        assertNull(assetDao.observeAssetBookValueById(soldOldId).first())
        assertNotNull(assetDao.observeAssetBookValueById(activeId).first())
    }

    @Test
    fun observePendingSchedules_excludesDisposedAndExecuted() = runTest {
        val activeAcc = accountDao.insertAccount(
            AccountEntity(
                name = "Active",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val disposedAcc = accountDao.insertAccount(
            AccountEntity(
                name = "Disposed",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val activeId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = activeAcc,
                assetName = "Active Asset",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 1000L,
                purchaseCost = 12000.0,
                usefulLifeMonths = 12,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
                status = AssetStatus.ACTIVE
            )
        )
        val disposedId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = disposedAcc,
                assetName = "Disposed Asset",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 1000L,
                purchaseCost = 12000.0,
                usefulLifeMonths = 12,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
                status = AssetStatus.SOLD
            )
        )

        val insertedIds = assetDao.insertSchedules(
            listOf(
                DepreciationScheduleEntity(
                    assetId = activeId,
                    periodIndex = 1,
                    periodTimestamp = 1500L,
                    depreciationAmount = 1000.0,
                    accumulatedDepreciation = 1000.0,
                    bookValue = 11000.0,
                    isExecuted = false
                ),
                DepreciationScheduleEntity(
                    assetId = activeId,
                    periodIndex = 2,
                    periodTimestamp = 1600L,
                    depreciationAmount = 1000.0,
                    accumulatedDepreciation = 2000.0,
                    bookValue = 10000.0,
                    isExecuted = true
                ),
                DepreciationScheduleEntity(
                    assetId = disposedId,
                    periodIndex = 1,
                    periodTimestamp = 1500L,
                    depreciationAmount = 1000.0,
                    accumulatedDepreciation = 1000.0,
                    bookValue = 11000.0,
                    isExecuted = false
                )
            )
        )

        val pending = assetDao.observePendingSchedules(2000L).first()
        assertEquals(1, pending.size)
        assertEquals(insertedIds[0], pending[0].id)
    }
}

