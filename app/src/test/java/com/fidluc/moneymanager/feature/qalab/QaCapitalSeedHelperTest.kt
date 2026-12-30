package com.fidluc.moneymanager.feature.qalab

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AccountFiscalSnapshotEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.ImportBatchEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QaCapitalSeedHelperTest : BaseDatabaseTest() {

    @Test
    fun isAccountReferenced_detectsUnreferencedAndAllNewFkTables() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase

        val unreferencedId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Free Wallet",
                type = AccountType.ASSET,
                subType = AccountSubType.CASH
            )
        )
        assertFalse(QaCapitalSeedHelper.isAccountReferenced(sqliteDb, unreferencedId))

        // 1. accounts.parent_id
        val parentId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Parent Group",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Child Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK,
                parentId = parentId
            )
        )
        assertTrue(
            "Expected parent_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, parentId)
        )

        // 2. investment_positions.account_id and payout_bank_account_id
        val brokerId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Demat Broker",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )
        val payoutBankId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Payout Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerId,
                symbol = "QATEST",
                name = "QA-CAP: Test Holding",
                quantity = 1.0,
                averageBuyPrice = 100.0,
                currentPrice = 110.0,
                payoutBankAccountId = payoutBankId
            )
        )
        assertTrue(
            "Expected investment_positions.account_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, brokerId)
        )
        assertTrue(
            "Expected investment_positions.payout_bank_account_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, payoutBankId)
        )

        // 3. investment_trades.account_id
        val tradeBrokerId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Trade Broker",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )
        investmentTradeDao.insertTrade(
            InvestmentTradeEntity(
                accountId = tradeBrokerId,
                symbol = "QATRD",
                companyName = "QA-CAP: Trade Co",
                tradeType = TradeType.BUY,
                quantity = 2.0,
                entryPrice = 50.0
            )
        )
        assertTrue(
            "Expected investment_trades.account_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, tradeBrokerId)
        )

        // 4. transaction_bookmarks.tax_account_id
        val expenseId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val taxAccId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Tax Payable",
                type = AccountType.LIABILITY,
                subType = AccountSubType.PAYABLE
            )
        )
        transactionBookmarkDao.insertBookmark(
            TransactionBookmarkEntity(
                title = "QA-CAP: Bookmark",
                amount = 100.0,
                fromAccountId = unreferencedId,
                toAccountId = expenseId,
                taxAccountId = taxAccId
            )
        )
        assertTrue(
            "Expected transaction_bookmarks.tax_account_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, taxAccId)
        )
        assertTrue(
            "Expected transaction_bookmarks.from_account_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, unreferencedId)
        )

        // 5. envelopes.linked_account_id (logical reference, no FK)
        val linkedBankId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Linked Envelope Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "QA-CAP: Linked Envelope",
                linkedAccountId = linkedBankId
            )
        )
        assertTrue(
            "Expected envelopes.linked_account_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, linkedBankId)
        )

        // 6. envelope_rules.income_category_id
        val incomeCatId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Income Category",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        envelopeDao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                incomeCategoryId = incomeCatId,
                envelopeId = envId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 10.0
            )
        )
        assertTrue(
            "Expected envelope_rules.income_category_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, incomeCatId)
        )

        // 7. account_fiscal_snapshots.account_id
        val snapshotAccId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Snapshot Account",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        accountFiscalSnapshotDao.insertSnapshot(
            AccountFiscalSnapshotEntity(
                accountId = snapshotAccId,
                fiscalYear = "2024-2025",
                fyStartTimestamp = 1_711_929_600_000L,
                fyEndTimestamp = 1_743_465_599_000L,
                closingBalance = 500.0
            )
        )
        assertTrue(
            "Expected account_fiscal_snapshots.account_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, snapshotAccId)
        )

        // 8. staged_transactions.suggested_category_id (logical reference, no FK)
        val stagedCatId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Staged Category",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val batchId = importBatchDao.insertBatch(
            ImportBatchEntity(
                fileName = "qa_cap.csv",
                sourceName = "QA Bank",
                rowCount = 1
            )
        )
        db.stagedImportDao().insertStagedBatch(
            listOf(
                StagedTransactionEntity(
                    batchId = batchId,
                    targetAccountId = linkedBankId,
                    timestamp = 1_711_929_600_000L,
                    description = "QA-CAP: Staged Row",
                    debitAmount = 100.0,
                    creditAmount = 0.0,
                    fingerprint = "qa-cap-fp-1",
                    suggestedCategoryId = stagedCatId
                )
            )
        )
        assertTrue(
            "Expected staged_transactions.suggested_category_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, stagedCatId)
        )

        // 9. merchant_rules.category_id (logical reference, no FK)
        val ruleCatId = accountDao.insertAccount(
            AccountEntity(
                name = "QA-CAP: Merchant Rule Category",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        db.stagedImportDao().upsertMerchantRule(
            MerchantRuleEntity(
                normalizedPattern = "qa cap coffee",
                categoryId = ruleCatId,
                isExpense = true
            )
        )
        assertTrue(
            "Expected merchant_rules.category_id reference to be detected",
            QaCapitalSeedHelper.isAccountReferenced(sqliteDb, ruleCatId)
        )
    }
}
