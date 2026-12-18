package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.DefaultDataSeeder
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatedAtAuditTest : BaseDatabaseTest() {

    @Test
    fun repositoryAndDaoUpdates_refreshUpdatedAtTimestamp() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)

        val staleTs = 1000L

        // 1. AccountRepository.updateAccount & archiveAccount
        val accId = accountDao.insertAccount(
            AccountEntity(
                name = "Audit Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK,
                createdAt = staleTs,
                updatedAt = staleTs
            )
        )
        val accRepo = AccountRepository(accountDao)
        val accBefore = accountDao.getAccountById(accId)!!
        accRepo.updateAccount(accBefore.copy(notes = "Updated note"))
        assertTrue(accountDao.getAccountById(accId)!!.updatedAt > staleTs)

        accountDao.updateAccount(accBefore.copy(updatedAt = staleTs))
        accRepo.archiveAccount(accBefore.copy(updatedAt = staleTs))
        assertTrue(accountDao.getAccountById(accId)!!.updatedAt > staleTs)

        // 2. EnvelopeRepository.updateEnvelope & archiveEnvelope
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Audit Env", createdAt = staleTs, updatedAt = staleTs)
        )
        val envRepo = EnvelopeRepository(envelopeDao)
        val envBefore = envelopeDao.getEnvelopeById(envId)!!
        envRepo.updateEnvelope(envBefore.copy(targetMonthlyBudget = 5000.0))
        assertTrue(envelopeDao.getEnvelopeById(envId)!!.updatedAt > staleTs)

        // 3. GoalDao SQL UPDATEs
        val goalId = goalDao.insertGoal(
            GoalEntity(
                name = "Audit Goal",
                targetAmount = 10000.0,
                createdAt = staleTs,
                updatedAt = staleTs
            )
        )
        goalDao.updateSavedAmount(goalId, 2500.0)
        assertTrue(goalDao.getGoalById(goalId)!!.updatedAt > staleTs)

        // 4. LedgerDao.updateBalancedTransaction & markJournalVoided
        val cashId = 7L
        val foodId = 4L
        val jId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = staleTs,
                description = "Coffee",
                createdAt = staleTs,
                updatedAt = staleTs
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = foodId,
                    amount = 100.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = cashId,
                    amount = 100.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        val existingJournal = ledgerDao.getJournalEntryById(jId)!!
        ledgerDao.updateBalancedTransaction(
            journalId = jId,
            journal = existingJournal.copy(description = "Coffee Updated", updatedAt = staleTs),
            legs = listOf(
                LedgerEntryEntity(
                    journalId = jId,
                    accountId = foodId,
                    amount = 150.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = jId,
                    accountId = cashId,
                    amount = 150.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        assertTrue(ledgerDao.getJournalEntryById(jId)!!.updatedAt > staleTs)

        ledgerDao.updateJournalEntry(ledgerDao.getJournalEntryById(jId)!!.copy(updatedAt = staleTs))
        ledgerDao.markJournalVoided(jId)
        assertTrue(ledgerDao.getJournalEntryById(jId)!!.updatedAt > staleTs)

        // 5. TransactionBookmarkDao.updateOrderIndex
        val bmId = transactionBookmarkDao.insertBookmark(
            TransactionBookmarkEntity(
                title = "Quick Coffee",
                amount = 100.0,
                transactionType = "EXPENSE",
                fromAccountId = cashId,
                toAccountId = foodId,
                createdAt = staleTs,
                updatedAt = staleTs
            )
        )
        transactionBookmarkDao.updateOrderIndex(bmId, 5)
        assertTrue(transactionBookmarkDao.getBookmarkById(bmId)!!.updatedAt > staleTs)
    }
}
