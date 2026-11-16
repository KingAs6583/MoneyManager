package com.fidluc.moneymanager.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupSnapshot
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.RestoreMode
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.CorporateActionType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class DataPortabilityRepositoryTest : BaseDatabaseTest() {

    private lateinit var portabilityRepository: DataPortabilityRepository
    private lateinit var context: Context

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    @Before
    override fun setUp() {
        super.setUp()
        context = ApplicationProvider.getApplicationContext<Context>()
        portabilityRepository = DataPortabilityRepository(
            database = db,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @Test
    fun exportAndRestoreFullDatabase_preservesAllFinancialEntitiesLossFree() = runTest {
        // 1. Seed accounts & envelopes
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val foodExpenseId = accountDao.insertAccount(
            AccountEntity(
                name = "Groceries",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val salaryIncomeId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val envelopeId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Groceries Envelope",
                targetMonthlyBudget = 10000.0,
                capAmount = 15000.0,
                rolloverMode = RolloverMode.ACCUMULATE,
                envelopeType = EnvelopeType.SPENDING,
                isProtected = false
            )
        )
        envelopeDao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                incomeCategoryId = salaryIncomeId,
                envelopeId = envelopeId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 20.0,
                priority = 1
            )
        )

        // Update account with default envelope
        accountDao.updateAccount(
            accountDao.getAccountById(foodExpenseId)!!.copy(defaultEnvelopeId = envelopeId)
        )

        // Seed Asset & Depreciation Schedule
        val assetId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = bankAccountId,
                assetName = "MacBook Pro M3",
                category = AssetCategory.ELECTRONICS,
                purchaseDate = 1700000000000L,
                purchaseCost = 200000.0,
                frictionalCost = 0.0,
                salvageValue = 20000.0,
                usefulLifeMonths = 36,
                depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
                quantity = 1.0,
                unit = "unit",
                unitPrice = 200000.0,
                currentMarketRate = 200000.0,
                notes = "Work machine"
            )
        )
        assetDao.insertSchedules(
            listOf(
                DepreciationScheduleEntity(
                    assetId = assetId,
                    periodIndex = 1,
                    periodTimestamp = 1702598400000L,
                    depreciationAmount = 5000.0,
                    accumulatedDepreciation = 5000.0,
                    bookValue = 195000.0
                )
            )
        )

        // Seed Investment Position, Trade, and Corporate Action
        val posId = investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = bankAccountId,
                symbol = "INFY",
                name = "Infosys Ltd",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 100.0,
                averageBuyPrice = 1450.0,
                currentPrice = 1520.0
            )
        )
        investmentTradeDao.insertTrade(
            InvestmentTradeEntity(
                accountId = bankAccountId,
                symbol = "INFY",
                companyName = "Infosys Ltd",
                tradeType = TradeType.BUY,
                tradeTimestamp = 1700000000000L,
                quantity = 100.0,
                entryPrice = 1450.0,
                tradeStatus = TradeStatus.CLOSED
            )
        )
        investmentDao.insertCorporateAction(
            CorporateActionEntity(
                positionId = posId,
                actionType = CorporateActionType.DIVIDEND,
                timestamp = 1701000000000L,
                cashAmount = 1500.0
            )
        )

        // Seed Goal
        goalDao.insertGoal(
            GoalEntity(
                name = "Emergency Fund",
                targetAmount = 300000.0,
                savedAmount = 100000.0,
                envelopeId = envelopeId
            )
        )

        // Seed Recurring Transaction
        recurringTransactionDao.insertRecurring(
            RecurringTransactionEntity(
                title = "Internet Bill",
                amount = 1199.0,
                fromAccountId = bankAccountId,
                toAccountId = foodExpenseId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = 1705000000000L
            )
        )

        // Seed Debt
        debtLoanDao.insertDebtLoan(
            DebtLoanEntity(
                accountId = bankAccountId,
                counterpartyName = "John Doe",
                debtType = DebtType.LENT_TO_OTHER,
                principalAmount = 5000.0,
                interestRate = 0.0,
                startDate = 1700000000000L,
                status = DebtStatus.ACTIVE
            )
        )

        // Seed Balanced Transaction
        val journal = JournalEntryEntity(
            timestamp = 1700000000000L,
            description = "Supermarket purchase",
            referenceNo = "TX-101",
            sourceType = SourceType.MANUAL
        )
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = foodExpenseId,
                amount = 2500.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = bankAccountId,
                amount = 2500.0,
                entryType = EntryType.CREDIT
            )
        )
        ledgerDao.insertBalancedTransaction(journal, legs)

        // 2. Export database snapshot to JSON stream
        val outputStream = ByteArrayOutputStream()
        portabilityRepository.exportDatabaseBackupJson(outputStream)
        val jsonOutput = outputStream.toString(Charsets.UTF_8.name())
        assertTrue(jsonOutput.isNotBlank())

        val snapshot = json.decodeFromString(DatabaseBackupSnapshot.serializer(), jsonOutput)
        assertEquals(3, snapshot.accounts.size)
        assertEquals(1, snapshot.envelopes.size)
        assertEquals(1, snapshot.envelopeRules.size)
        assertEquals(1, snapshot.assetHoldings.size)
        assertEquals(1, snapshot.depreciationSchedules.size)
        assertEquals(1, snapshot.investmentPositions.size)
        assertEquals(1, snapshot.investmentTrades.size)
        assertEquals(1, snapshot.corporateActions.size)
        assertEquals(1, snapshot.goals.size)
        assertEquals(1, snapshot.recurringTransactions.size)
        assertEquals(1, snapshot.debtLoans.size)
        assertEquals(1, snapshot.journalEntries.size)
        assertEquals(2, snapshot.ledgerEntries.size)

        // 3. Clear or mutate database, then restore from JSON
        val inputStream = ByteArrayInputStream(jsonOutput.toByteArray(Charsets.UTF_8))
        val (restoredTxCount, _) = portabilityRepository.restoreDatabaseFromJson(
            context = context,
            inputStream = inputStream,
            mode = RestoreMode.FULL_RESTORE
        )

        assertEquals(1, restoredTxCount)

        // Verify restored entities in database
        val restoredAccounts = accountDao.getAllAccounts()
        assertEquals(3, restoredAccounts.size)
        val restoredFood = accountDao.getAccountByName("Groceries")
        assertNotNull(restoredFood)
        assertEquals(envelopeId, restoredFood?.defaultEnvelopeId)

        val restoredPositions = investmentDao.getAllPositions()
        assertEquals(1, restoredPositions.size)
        assertEquals("INFY", restoredPositions[0].symbol)

        val restoredTrades = investmentTradeDao.getAllTrades()
        assertEquals(1, restoredTrades.size)
        assertEquals("INFY", restoredTrades[0].symbol)

        val restoredCorpActions = investmentDao.getAllCorporateActions()
        assertEquals(1, restoredCorpActions.size)
        assertEquals(1500.0, restoredCorpActions[0].cashAmount, 0.001)

        val restoredGoals = goalDao.getAllGoals()
        assertEquals(1, restoredGoals.size)
        assertEquals("Emergency Fund", restoredGoals[0].name)

        val restoredRecurring = recurringTransactionDao.getAllRecurring()
        assertEquals(1, restoredRecurring.size)
        assertEquals("Internet Bill", restoredRecurring[0].title)

        val restoredAssets = assetDao.getAllAssets()
        assertEquals(1, restoredAssets.size)
        assertEquals("MacBook Pro M3", restoredAssets[0].assetName)

        val restoredSchedules = assetDao.getAllDepreciationSchedules()
        assertEquals(1, restoredSchedules.size)
        assertEquals(5000.0, restoredSchedules[0].depreciationAmount, 0.001)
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

        val importedCount = portabilityRepository.importStatementTransactions(
            targetAccountId = bankAccountId,
            fallbackCategoryId = expenseCatId,
            rows = rows
        )

        assertEquals(2, importedCount)
        val txs = ledgerDao.getAllJournalEntries()
        assertEquals(2, txs.size)
    }
}
