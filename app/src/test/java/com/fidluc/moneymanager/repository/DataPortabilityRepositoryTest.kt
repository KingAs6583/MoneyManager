package com.fidluc.moneymanager.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DataPortabilityRepositoryTest : BaseDatabaseTest() {

    private lateinit var portabilityRepository: DataPortabilityRepository
    private lateinit var sandboxRepository: StatementSandboxRepository
    private lateinit var context: Context

    @Before
    override fun setUp() {
        super.setUp()
        context = ApplicationProvider.getApplicationContext()
        portabilityRepository = DataPortabilityRepository(
            database = db,
            ioDispatcher = Dispatchers.Unconfined
        )
        sandboxRepository = StatementSandboxRepository(
            database = db,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @Test
    fun importStatementTransactions_commitsAtomicallyIntoDoubleEntryLedger() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Axis Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val expenseCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Fuel",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val incomeCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary & Wages",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )

        val rows = listOf(
            ParsedStatementRow(
                timestamp = 1700000000000L,
                formattedDate = "15/11/2023",
                description = "Petrol Pump",
                debitAmount = 2000.0,
                creditAmount = 0.0
            ),
            ParsedStatementRow(
                timestamp = 1700100000000L,
                formattedDate = "16/11/2023",
                description = "Salary Credit",
                debitAmount = 0.0,
                creditAmount = 75000.0
            )
        )

        val importedCount = sandboxRepository.importStatementTransactions(
            targetAccountId = bankAccountId,
            fallbackCategoryId = expenseCatId,
            rows = rows
        )

        assertEquals(2, importedCount)
        val txs = ledgerDao.getAllJournalEntries()
        assertEquals(2, txs.size)
        assertTrue(incomeCatId > 0)
    }

    @Test
    fun getExistingFingerprints_returnsAllAccountSignatures() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Kotak Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val foodCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Dining",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        val timestamp = 1705000000000L
        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = "Restaurant Dinner",
            referenceNo = "DIN-01",
            sourceType = SourceType.MANUAL
        )
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = foodCatId,
                amount = 1500.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = bankAccountId,
                amount = 1500.0,
                entryType = EntryType.CREDIT
            )
        )
        ledgerDao.insertBalancedTransaction(journal, legs)

        val fps = portabilityRepository.getExistingFingerprints(bankAccountId)
        assertEquals(1, fps.size)
    }

    @Test
    fun listLocalBackups_returnsEmptyInitially() = runTest {
        val backups = portabilityRepository.listLocalBackups(context)
        assertTrue(backups.isEmpty())
    }

    @Test
    fun bulkMoveCategorizedOnly_leavesUncategorizedInSandbox_andResetClearsPending() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val fuelCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Fuel",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val rows = listOf(
            ParsedStatementRow(
                timestamp = 1700000000000L,
                formattedDate = "15/11/2023",
                description = "HPCL PETROL",
                debitAmount = 500.0,
                creditAmount = 0.0,
                suggestedCategoryId = fuelCatId,
                suggestedCategoryName = "Fuel"
            ),
            ParsedStatementRow(
                timestamp = 1700086400000L,
                formattedDate = "16/11/2023",
                description = "MYSTERY SHOP",
                debitAmount = 300.0,
                creditAmount = 0.0,
                suggestedCategoryId = null,
                suggestedCategoryName = "Uncategorized"
            )
        )
        val batchId = sandboxRepository.stageStatementRows(
            targetAccountId = bankAccountId,
            fileName = "test.csv",
            rows = rows,
            existingCandidates = emptyList()
        )
        val movedCategorized = sandboxRepository.bulkMoveStagedToLedger(
            batchId = batchId,
            targetAccountId = bankAccountId,
            onlyCategorized = true
        )
        assertEquals(1, movedCategorized)
        assertEquals(1, ledgerDao.getAllJournalEntries().size)
        assertEquals(1, db.stagedImportDao().getPendingByBatch(batchId).size)

        val cleared = sandboxRepository.resetSandbox(batchId)
        assertEquals(1, cleared)
        assertEquals(0, db.stagedImportDao().getPendingByBatch(batchId).size)
    }

    @Test
    fun batchClassifyWithLinkedAsset_discardAndRerunAutoMatch_workEndToEnd() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "ICICI Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val vehicleAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Honda City",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val fuelCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Fuel",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val assetId = db.assetDao().insertAsset(
            AssetHoldingEntity(
                accountId = vehicleAccId,
                assetName = "Honda City",
                category = AssetCategory.VEHICLE,
                purchaseDate = 1690000000000L,
                purchaseCost = 1000000.0,
                usefulLifeMonths = 96,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE
            )
        )

        val rows = listOf(
            ParsedStatementRow(
                timestamp = 1700000000000L,
                formattedDate = "15/11/2023",
                description = "SHELL PETROL",
                debitAmount = 1200.0,
                creditAmount = 0.0,
                fingerprint = "fp-shell-1",
                suggestedCategoryId = null,
                suggestedCategoryName = "Uncategorized"
            ),
            ParsedStatementRow(
                timestamp = 1700086400000L,
                formattedDate = "16/11/2023",
                description = "SHELL STATION",
                debitAmount = 800.0,
                creditAmount = 0.0,
                fingerprint = "fp-shell-2",
                suggestedCategoryId = null,
                suggestedCategoryName = "Uncategorized"
            ),
            ParsedStatementRow(
                timestamp = 1700172800000L,
                formattedDate = "17/11/2023",
                description = "INTERNAL SWEEP",
                debitAmount = 5000.0,
                creditAmount = 0.0,
                fingerprint = "fp-sweep-3",
                suggestedCategoryId = null,
                suggestedCategoryName = "Uncategorized"
            )
        )

        val batchId = sandboxRepository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "icici.csv",
            rows = rows,
            existingCandidates = emptyList()
        )
        val pending = db.stagedImportDao().getPendingByBatch(batchId)
        assertEquals(3, pending.size)

        val shell1 = pending.first { it.description == "SHELL PETROL" }
        val sweep = pending.first { it.description == "INTERNAL SWEEP" }

        sandboxRepository.overrideBatchClassification(
            stagedIds = listOf(shell1.id),
            categoryId = fuelCatId,
            categoryName = "Fuel",
            linkedAssetId = assetId,
            keywordPattern = "SHELL",
            saveRule = true,
            isExpense = true
        )
        sandboxRepository.discardStagedRows(listOf(sweep.id))

        val matched = sandboxRepository.rerunAutoMatch(
            batchId = batchId,
            expenseCategories = listOf(
                AccountEntity(
                    id = fuelCatId,
                    name = "Fuel",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            ),
            incomeCategories = emptyList()
        )
        assertEquals(1, matched)

        val moved = sandboxRepository.bulkMoveStagedToLedger(
            batchId = batchId,
            targetAccountId = bankId,
            onlyCategorized = true,
            useRawDescriptions = true
        )
        assertEquals(2, moved)

        val journals = ledgerDao.getAllJournalEntries()
        assertEquals(2, journals.size)
        val shell1Journal = journals.first { it.description == "SHELL PETROL" }
        assertEquals(assetId, shell1Journal.linkedAssetId)
        assertEquals(0, db.stagedImportDao().getPendingByBatch(batchId).size)
    }

    @Test
    fun categoryDefaultAsset_autoLinksOnOverrideAndRerunAutoMatch() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val carAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Honda City",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val carAssetId = db.assetDao().insertAsset(
            AssetHoldingEntity(
                accountId = carAccId,
                assetName = "Honda City",
                category = AssetCategory.VEHICLE,
                purchaseDate = 1_700_000_000_000L,
                purchaseCost = 900_000.0,
                usefulLifeMonths = 60,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE
            )
        )
        val petrolCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Petrol",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY,
                defaultAssetId = carAssetId
            )
        )

        val batchId = sandboxRepository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "petrol.csv",
            rows = listOf(
                ParsedStatementRow(
                    formattedDate = "2023-11-14",
                    timestamp = 1_700_000_100_000L,
                    description = "HPCL FUEL",
                    debitAmount = 2500.0,
                    creditAmount = 0.0,
                    fingerprint = "fp-hpcl-1"
                ),
                ParsedStatementRow(
                    formattedDate = "2023-11-14",
                    timestamp = 1_700_000_200_000L,
                    description = "HPCL FUEL PUMP",
                    debitAmount = 1800.0,
                    creditAmount = 0.0,
                    fingerprint = "fp-hpcl-2"
                )
            ),
            existingCandidates = emptyList()
        )
        val pending = db.stagedImportDao().getPendingByBatch(batchId)
        val row1 = pending.first { it.description == "HPCL FUEL" }

        // Override row1 with Petrol (no explicit asset passed -> should auto-link carAssetId)
        sandboxRepository.overrideStagedCategory(
            stagedId = row1.id,
            categoryId = petrolCatId,
            categoryName = "Petrol",
            description = row1.description,
            isExpense = true,
            learnRule = true,
            linkedAssetId = null
        )

        val petrolEntity = accountDao.getAccountById(petrolCatId)!!
        val matched = sandboxRepository.rerunAutoMatch(
            batchId = batchId,
            expenseCategories = listOf(petrolEntity),
            incomeCategories = emptyList()
        )
        assertEquals(1, matched)

        val updated = db.stagedImportDao().getPendingByBatch(batchId)
        assertTrue(updated.all { it.linkedAssetId == carAssetId })
    }

    @Test
    fun capitalizeAssetFromSandbox_postsBalancedAssetJournalWithNoRule() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "ICICI Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val batchId = sandboxRepository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "laptop.csv",
            rows = listOf(
                ParsedStatementRow(
                    formattedDate = "2023-11-15",
                    timestamp = 1_700_100_000_000L,
                    description = "APPLE STORE INDIA",
                    debitAmount = 85_000.0,
                    creditAmount = 0.0,
                    fingerprint = "fp-apple-1"
                )
            ),
            existingCandidates = emptyList()
        )
        val row = db.stagedImportDao().getPendingByBatch(batchId).single()
        val customPurchaseDate = 1_700_050_000_000L

        sandboxRepository.markRowAsCapitalizeAsset(
            stagedId = row.id,
            assetName = "MacBook Air",
            purchaseDate = customPurchaseDate
        )

        val moved = sandboxRepository.bulkMoveStagedToLedger(
            batchId = batchId,
            targetAccountId = bankId,
            onlyCategorized = true,
            useRawDescriptions = true
        )
        assertEquals(1, moved)

        // Verify zero MerchantRules were created
        assertEquals(0, db.stagedImportDao().getAllMerchantRules().size)

        // Verify AssetHoldingEntity was created with NONE depreciation and chosen purchase date
        val assets = db.assetDao().observeAssetsByStatus().first()
        val createdAsset =
            assets.firstOrNull { it.assetName.equals("MacBook Air", ignoreCase = true) }
        assertTrue(createdAsset != null)
        assertEquals(85_000.0, createdAsset!!.purchaseCost, 0.01)
        assertEquals(customPurchaseDate, createdAsset.purchaseDate)
        assertEquals(DepreciationMethod.NONE, createdAsset.depreciationMethod)

        // Verify balanced journal (Debit Physical Asset / Credit Bank)
        val journals = ledgerDao.getAllJournalEntries()
        assertEquals(1, journals.size)
        assertEquals(createdAsset.id, journals.single().linkedAssetId)
    }

    @Test
    fun createInlineAccountWithDomainRecord_physicalAsset_createsAssetAndOpeningBalance() =
        runTest {
            val assetAccId = sandboxRepository.createInlineAccountWithDomainRecord(
                name = "Royal Enfield",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET,
                initialBalance = 25_000.0
            )

            val assets = db.assetDao().observeAssetsByStatus().first()
            val asset = assets.firstOrNull { it.accountId == assetAccId }
            assertTrue(asset != null)
            assertEquals("Royal Enfield", asset!!.assetName)
            assertEquals(25_000.0, asset.purchaseCost, 0.01)

            val balance = db.debtLoanDao().getOutstandingBalance(assetAccId)
            assertEquals(25_000.0, balance, 0.01)
        }

    @Test
    fun createInlineAccountWithDomainRecord_p2pAndLoan_createDebtLoanRecordsAndBalances() =
        runTest {
            val receivableId = sandboxRepository.createInlineAccountWithDomainRecord(
                name = "Rahul",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE,
                initialBalance = 5_000.0
            )
            val payableId = sandboxRepository.createInlineAccountWithDomainRecord(
                name = "Sam",
                type = AccountType.LIABILITY,
                subType = AccountSubType.PAYABLE,
                initialBalance = 2_000.0
            )
            val loanId = sandboxRepository.createInlineAccountWithDomainRecord(
                name = "HDFC Home Loan",
                type = AccountType.LIABILITY,
                subType = AccountSubType.LOAN,
                initialBalance = 100_000.0
            )

            val summaries = db.debtLoanDao().observeDebtLoanSummaries().first()
            assertEquals(3, summaries.size)
            assertEquals(
                5_000.0,
                summaries.first { it.accountId == receivableId }.currentBalance,
                0.01
            )
            assertEquals(
                2_000.0,
                summaries.first { it.accountId == payableId }.currentBalance,
                0.01
            )
            assertEquals(100_000.0, summaries.first { it.accountId == loanId }.currentBalance, 0.01)
        }

    @Test
    fun createInlineAccountWithDomainRecord_bankWithOpeningBalance_postsBalancedOpeningJournal() =
        runTest {
            val bankId = sandboxRepository.createInlineAccountWithDomainRecord(
                name = "SBI Savings",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK,
                initialBalance = 10_000.0
            )

            val balance = db.debtLoanDao().getOutstandingBalance(bankId)
            assertEquals(10_000.0, balance, 0.01)
            assertEquals(1, ledgerDao.getAllJournalEntries().size)
        }
}
