package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.DefaultDataSeeder
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository.PersonalIouAction
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditTransactionFixesTest : BaseDatabaseTest() {

    @Test
    fun assetUpdate_withNewPurchaseCost_adjustsCapitalizationJournalWhenNoDepreciationPosted() =
        runBlocking {
            val sqliteDb = db.openHelper.writableDatabase
            DefaultDataSeeder.injectProductionDefaults(sqliteDb)

            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val assetRepo = AssetRepository(assetDao, ledgerDao, accountDao, debtLoanDao)

            val assetId = assetRepo.capitalizeAssetWithFinancing(
                assetName = "MacBook Pro",
                category = AssetCategory.ELECTRONICS,
                purchaseCost = 100000.0,
                frictionalCost = 2000.0,
                usefulLifeMonths = 12,
                salvageValue = 10000.0,
                downPaymentAmount = 102000.0,
                downPaymentAccountId = bankId,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE
            )

            assertTrue(assetRepo.canEditPurchaseCost(assetId))

            val existing = assetRepo.getAssetById(assetId)!!
            assetRepo.updateAsset(existing.copy(purchaseCost = 120000.0))

            val updated = assetRepo.getAssetById(assetId)!!
            assertEquals(120000.0, updated.purchaseCost, 0.001)

            val capJournal =
                ledgerDao.getCapitalizationJournalForAccount(existing.accountId, assetId)
            assertNotNull(capJournal)
            val assetDebit =
                capJournal!!.legs.first { it.accountId == existing.accountId && it.entryType == EntryType.DEBIT }
            val bankCredit =
                capJournal.legs.first { it.accountId == bankId && it.entryType == EntryType.CREDIT }
            assertEquals(120000.0, assetDebit.amount, 0.001)
            assertEquals(122000.0, bankCredit.amount, 0.001)

            // Once depreciation is executed, cost editing becomes locked
            val schedule = assetDao.getAllDepreciationSchedules().first { it.assetId == assetId }
            assetDao.markScheduleExecuted(schedule.id, capJournal.journal.id)
            assertFalse(assetRepo.canEditPurchaseCost(assetId))
        }

    @Test
    fun updatePersonalIouTransaction_switchesTabActionAndUpdatesBalancedLegs() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)

        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Main Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val debtRepo = DebtLoanRepository(debtLoanDao, accountDao, ledgerDao, database = db)

        val journalId = debtRepo.recordPersonalIouWithNetting(
            counterpartyName = "Rahul",
            action = PersonalIouAction.LEND,
            amount = 5000.0,
            bankAccountId = bankId,
            notes = "Initial loan"
        )

        // Edit to change amount to 3500 and notes
        debtRepo.updatePersonalIouTransaction(
            journalId = journalId,
            counterpartyName = "Rahul",
            action = PersonalIouAction.LEND,
            amount = 3500.0,
            bankAccountId = bankId,
            notes = "Corrected loan amount"
        )

        val updatedJournal = debtRepo.getJournalWithLegsById(journalId)!!
        val rahulDebt = debtLoanDao.getAllDebts().first {
            it.counterpartyName == "Rahul" && it.debtType == DebtType.LENT_TO_OTHER
        }
        assertEquals(3500.0, debtLoanDao.getOutstandingBalance(rahulDebt.accountId), 0.001)
        assertEquals(DebtStatus.ACTIVE, rahulDebt.status)
        assertEquals(
            3500.0,
            updatedJournal.legs.first { it.entryType == EntryType.DEBIT }.amount,
            0.001
        )
        assertEquals("Corrected loan amount", updatedJournal.legs.first().notes)
    }
}
