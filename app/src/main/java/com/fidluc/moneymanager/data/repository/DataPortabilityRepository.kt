package com.fidluc.moneymanager.data.repository

import android.content.Context
import android.content.Intent
import androidx.room.withTransaction
import com.fidluc.moneymanager.core.data.portability.AccountBackupDto
import com.fidluc.moneymanager.core.data.portability.AssetHoldingBackupDto
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.CorporateActionBackupDto
import com.fidluc.moneymanager.core.data.portability.CsvReportGenerator
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupEngine
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupSnapshot
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeResult
import com.fidluc.moneymanager.core.data.portability.DatabaseRestoreResult
import com.fidluc.moneymanager.core.data.portability.DebtLoanBackupDto
import com.fidluc.moneymanager.core.data.portability.DepreciationScheduleBackupDto
import com.fidluc.moneymanager.core.data.portability.EnvelopeBackupDto
import com.fidluc.moneymanager.core.data.portability.EnvelopeRuleBackupDto
import com.fidluc.moneymanager.core.data.portability.EnvelopeTransactionBackupDto
import com.fidluc.moneymanager.core.data.portability.GoalBackupDto
import com.fidluc.moneymanager.core.data.portability.InvestmentPositionBackupDto
import com.fidluc.moneymanager.core.data.portability.InvestmentTradeBackupDto
import com.fidluc.moneymanager.core.data.portability.JournalEntryBackupDto
import com.fidluc.moneymanager.core.data.portability.LedgerEntryBackupDto
import com.fidluc.moneymanager.core.data.portability.LocalBackupItem
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.RecurringTransactionBackupDto
import com.fidluc.moneymanager.core.data.portability.RestoreMode
import com.fidluc.moneymanager.core.data.portability.TransactionBookmarkBackupDto
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Enterprise repository managing offline data portability, financial statement CSV generation,
 * bank statement ingestion with double-entry allocation, and loss-free database backup/restore.
 */
class DataPortabilityRepository(
    private val database: MoneyManagerDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Generates a formal Profit & Loss CSV report.
     */
    suspend fun generatePnlReport(
        startTime: Long,
        endTime: Long,
        currencySymbol: String
    ): String = withContext(ioDispatcher) {
        val txs = database.ledgerDao().getTransactionsForDateRangeSync(startTime, endTime)
        val accounts = database.accountDao().getAllAccounts().associateBy { it.id }

        // Compute income category amounts
        val incomeMap = mutableMapOf<String, Double>()
        for (tx in txs) {
            for (leg in tx.legs) {
                if (leg.entryType == EntryType.CREDIT) {
                    val acc = accounts[leg.accountId]
                    if (acc != null && acc.type == AccountType.INCOME) {
                        incomeMap[acc.name] = (incomeMap[acc.name] ?: 0.0) + leg.amount
                    }
                }
            }
        }
        val incomeList = incomeMap.toList().sortedByDescending { it.second }

        // Compute expense category spending
        val expenseList = database.ledgerDao().observeCategorySpendingBetween(startTime, endTime).first()

        CsvReportGenerator.generatePnlCsv(
            startTime = startTime,
            endTime = endTime,
            currencySymbol = currencySymbol,
            incomeCategories = incomeList,
            expenseCategories = expenseList
        )
    }

    /**
     * Generates a formal Balance Sheet CSV snapshot.
     */
    suspend fun generateBalanceSheetReport(
        asOfTimestamp: Long,
        currencySymbol: String
    ): String = withContext(ioDispatcher) {
        val accounts = database.accountDao().getAllAccounts()
        val balances = database.accountDao().observeAllAccountBalances().first()

        CsvReportGenerator.generateBalanceSheetCsv(
            asOfTimestamp = asOfTimestamp,
            currencySymbol = currencySymbol,
            accounts = accounts,
            balances = balances
        )
    }

    /**
     * Generates a line-by-line Ledger Audit Log CSV.
     */
    suspend fun generateLedgerLogReport(
        startTime: Long,
        endTime: Long,
        currencySymbol: String
    ): String = withContext(ioDispatcher) {
        val txs = database.ledgerDao().getTransactionsForDateRangeSync(startTime, endTime)
        val accounts = database.accountDao().getAllAccounts().associate { it.id to it.name }

        CsvReportGenerator.generateLedgerLogCsv(
            transactions = txs,
            accountsMap = accounts,
            currencySymbol = currencySymbol
        )
    }

    /**
     * Gathers all existing fingerprints for an account to prevent duplicate imports.
     */
    suspend fun getExistingFingerprints(accountId: Long): Set<String> = withContext(ioDispatcher) {
        val txs = database.ledgerDao().observeTransactionsForAccount(accountId, limit = 10000, offset = 0).first()
        val set = mutableSetOf<String>()
        for (tx in txs) {
            val amount = tx.legs.firstOrNull { it.accountId == accountId }?.amount ?: 0.0
            val fp = BankStatementParser.computeFingerprint(accountId, tx.journal.timestamp, amount, tx.journal.description)
            set.add(fp)
        }
        set
    }

    /**
     * Atomically commits parsed statement transactions into the double-entry ledger.
     */
    suspend fun importStatementTransactions(
        targetAccountId: Long,
        fallbackCategoryId: Long,
        rows: List<ParsedStatementRow>
    ): Int = withContext(ioDispatcher) {
        database.withTransaction {
            var count = 0
            for (row in rows) {
                if (row.isDuplicate) continue

                if (row.debitAmount > 0.0) {
                    // Outflow (Expense): Debit Expense Category, Credit Target Account
                    val journal = JournalEntryEntity(
                        timestamp = row.timestamp,
                        description = row.description,
                        referenceNo = "IMPORT-${row.timestamp}",
                        sourceType = SourceType.CSV_IMPORT
                    )
                    val legs = listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = fallbackCategoryId,
                            amount = row.debitAmount,
                            entryType = EntryType.DEBIT,
                            notes = "Imported statement debit"
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = targetAccountId,
                            amount = row.debitAmount,
                            entryType = EntryType.CREDIT,
                            notes = "Imported statement debit"
                        )
                    )
                    database.ledgerDao().insertBalancedTransaction(journal, legs)
                    count++
                } else if (row.creditAmount > 0.0) {
                    // Inflow (Income): Debit Target Account, Credit Income Category
                    val uncategorizedIncomeId =
                        database.accountDao().getAccountByName("Uncategorized Income")?.id
                            ?: database.accountDao().insertAccount(
                                AccountEntity(
                                    name = "Uncategorized Income",
                                    type = AccountType.INCOME,
                                    subType = AccountSubType.INCOME_CATEGORY
                                )
                            )

                    val journal = JournalEntryEntity(
                        timestamp = row.timestamp,
                        description = row.description,
                        referenceNo = "IMPORT-${row.timestamp}",
                        sourceType = SourceType.CSV_IMPORT
                    )
                    val legs = listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = targetAccountId,
                            amount = row.creditAmount,
                            entryType = EntryType.DEBIT,
                            notes = "Imported statement credit"
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = uncategorizedIncomeId,
                            amount = row.creditAmount,
                            entryType = EntryType.CREDIT,
                            notes = "Imported statement credit"
                        )
                    )
                    database.ledgerDao().insertBalancedTransaction(journal, legs)
                    count++
                }
            }
            count
        }
    }

    /**
     * Exports a full loss-free JSON database backup snapshot.
     */
    suspend fun exportDatabaseBackupJson(outputStream: OutputStream) = withContext(ioDispatcher) {
        val accounts = database.accountDao().getAllAccounts().map {
            AccountBackupDto(
                id = it.id,
                parentId = it.parentId,
                defaultEnvelopeId = it.defaultEnvelopeId,
                name = it.name,
                type = it.type.name,
                subType = it.subType.name,
                currency = it.currency,
                isActive = it.isActive,
                notes = it.notes,
                creditLimit = it.creditLimit,
                billingCycleDay = it.billingCycleDay,
                paymentDueDay = it.paymentDueDay,
                includeInNetWorth = it.includeInNetWorth,
                displayPercentage = it.displayPercentage
            )
        }

        val journals = database.ledgerDao().getAllJournalEntries().map {
            JournalEntryBackupDto(
                id = it.id,
                timestamp = it.timestamp,
                description = it.description,
                referenceNo = it.referenceNo,
                sourceType = it.sourceType.name,
                isVoided = it.isVoided,
                reversalOfId = it.reversalOfId,
                linkedAssetId = it.linkedAssetId,
                taxAmount = it.taxAmount,
                frictionalCost = it.frictionalCost
            )
        }

        val legs = database.ledgerDao().getAllLedgerEntries().map {
            LedgerEntryBackupDto(
                id = it.id,
                journalId = it.journalId,
                accountId = it.accountId,
                amount = it.amount,
                entryType = it.entryType.name,
                notes = it.notes
            )
        }

        val envelopes = database.envelopeDao().getAllEnvelopes().map {
            EnvelopeBackupDto(
                id = it.id,
                name = it.name,
                colorHex = it.colorHex,
                iconName = it.iconName,
                targetMonthlyBudget = it.targetMonthlyBudget,
                capAmount = it.capAmount,
                rolloverMode = it.rolloverMode.name,
                envelopeType = it.envelopeType.name,
                isProtected = it.isProtected,
                orderIndex = it.orderIndex,
                isArchived = it.isArchived,
                createdAt = it.createdAt
            )
        }

        val rules = database.envelopeDao().getAllEnvelopeRules().map {
            EnvelopeRuleBackupDto(
                id = it.id,
                incomeCategoryId = it.incomeCategoryId,
                envelopeId = it.envelopeId,
                ruleType = it.ruleType.name,
                allocationValue = it.allocationValue,
                priority = it.priority,
                spilloverEnvelopeId = it.spilloverEnvelopeId,
                isActive = it.isActive
            )
        }

        val envelopeTxs = database.ledgerDao().getAllEnvelopeTransactions().map {
            EnvelopeTransactionBackupDto(
                id = it.id,
                envelopeId = it.envelopeId,
                journalEntryId = it.journalEntryId,
                amount = it.amount,
                transferToEnvelopeId = it.transferToEnvelopeId,
                timestamp = it.timestamp,
                notes = it.notes
            )
        }

        val assets = database.assetDao().getAllAssets().map {
            AssetHoldingBackupDto(
                id = it.id,
                accountId = it.accountId,
                assetName = it.assetName,
                category = it.category.name,
                purchaseDate = it.purchaseDate,
                purchaseCost = it.purchaseCost,
                frictionalCost = it.frictionalCost,
                salvageValue = it.salvageValue,
                usefulLifeMonths = it.usefulLifeMonths,
                depreciationMethod = it.depreciationMethod.name,
                quantity = it.quantity,
                unit = it.unit,
                unitPrice = it.unitPrice,
                currentMarketRate = it.currentMarketRate,
                purity = it.purity,
                status = it.status.name,
                reserveEnvelopeId = it.reserveEnvelopeId,
                includeInNetWorth = it.includeInNetWorth,
                notes = it.notes
            )
        }

        val depreciationSchedules = database.assetDao().getAllDepreciationSchedules().map {
            DepreciationScheduleBackupDto(
                id = it.id,
                assetId = it.assetId,
                periodIndex = it.periodIndex,
                periodTimestamp = it.periodTimestamp,
                depreciationAmount = it.depreciationAmount,
                accumulatedDepreciation = it.accumulatedDepreciation,
                bookValue = it.bookValue,
                isExecuted = it.isExecuted,
                executedJournalId = it.executedJournalId
            )
        }

        val investmentPositions = database.investmentDao().getAllPositions().map {
            InvestmentPositionBackupDto(
                id = it.id,
                accountId = it.accountId,
                symbol = it.symbol,
                name = it.name,
                assetType = it.assetType,
                intentTag = it.intentTag.name,
                quantity = it.quantity,
                averageBuyPrice = it.averageBuyPrice,
                currentPrice = it.currentPrice,
                unrealizedPnl = it.unrealizedPnl,
                currency = it.currency,
                updatedAt = it.updatedAt,
                sinkingFundAssetId = it.sinkingFundAssetId,
                interestRate = it.interestRate,
                maturityDate = it.maturityDate,
                startDate = it.startDate,
                compoundingFrequency = it.compoundingFrequency,
                isCumulative = it.isCumulative,
                faceValue = it.faceValue,
                payoutBankAccountId = it.payoutBankAccountId,
                notes = it.notes
            )
        }

        val investmentTrades = database.investmentTradeDao().getAllTrades().map {
            InvestmentTradeBackupDto(
                id = it.id,
                accountId = it.accountId,
                symbol = it.symbol,
                companyName = it.companyName,
                assetType = it.assetType,
                intentTag = it.intentTag.name,
                tradeType = it.tradeType.name,
                tradeTimestamp = it.tradeTimestamp,
                exitTimestamp = it.exitTimestamp,
                quantity = it.quantity,
                entryPrice = it.entryPrice,
                exitPrice = it.exitPrice,
                brokerageFee = it.brokerageFee,
                stt = it.stt,
                stampDuty = it.stampDuty,
                exchangeTurnoverFee = it.exchangeTurnoverFee,
                gst = it.gst,
                dpCharges = it.dpCharges,
                totalCharges = it.totalCharges,
                grossPnl = it.grossPnl,
                netPnl = it.netPnl,
                tradeStatus = it.tradeStatus.name,
                journalId = it.journalId,
                sinkingFundAssetId = it.sinkingFundAssetId,
                notes = it.notes
            )
        }

        val corporateActions = database.investmentDao().getAllCorporateActions().map {
            CorporateActionBackupDto(
                id = it.id,
                positionId = it.positionId,
                actionType = it.actionType.name,
                timestamp = it.timestamp,
                ratioNumerator = it.ratioNumerator,
                ratioDenominator = it.ratioDenominator,
                cashAmount = it.cashAmount,
                quantityDelta = it.quantityDelta,
                journalId = it.journalId,
                notes = it.notes
            )
        }

        val debts = database.debtLoanDao().getAllDebts().map {
            DebtLoanBackupDto(
                id = it.id,
                accountId = it.accountId,
                counterpartyName = it.counterpartyName,
                debtType = it.debtType.name,
                principalAmount = it.principalAmount,
                interestRate = it.interestRate,
                startDate = it.startDate,
                dueDate = it.dueDate,
                status = it.status.name,
                notes = it.notes
            )
        }

        val goals = database.goalDao().getAllGoals().map {
            GoalBackupDto(
                id = it.id,
                name = it.name,
                targetAmount = it.targetAmount,
                savedAmount = it.savedAmount,
                targetDate = it.targetDate,
                envelopeId = it.envelopeId,
                iconName = it.iconName,
                colorHex = it.colorHex,
                isCompleted = it.isCompleted,
                notes = it.notes,
                createdAt = it.createdAt
            )
        }

        val recurring = database.recurringTransactionDao().getAllRecurring().map {
            RecurringTransactionBackupDto(
                id = it.id,
                title = it.title,
                amount = it.amount,
                fromAccountId = it.fromAccountId,
                toAccountId = it.toAccountId,
                envelopeId = it.envelopeId,
                frequency = it.frequency.name,
                interval = it.interval,
                nextDueDate = it.nextDueDate,
                lastExecutedDate = it.lastExecutedDate,
                autoPost = it.autoPost,
                isReminderEnabled = it.isReminderEnabled,
                reminderDaysBefore = it.reminderDaysBefore,
                isActive = it.isActive,
                notes = it.notes,
                createdAt = it.createdAt
            )
        }

        val bookmarks = database.transactionBookmarkDao().getAllBookmarks().map {
            TransactionBookmarkBackupDto(
                id = it.id,
                title = it.title,
                amount = it.amount,
                transactionType = it.transactionType,
                fromAccountId = it.fromAccountId,
                toAccountId = it.toAccountId,
                envelopeId = it.envelopeId,
                notes = it.notes,
                orderIndex = it.orderIndex
            )
        }

        val snapshot = DatabaseBackupSnapshot(
            accounts = accounts,
            journalEntries = journals,
            ledgerEntries = legs,
            envelopes = envelopes,
            envelopeRules = rules,
            envelopeTransactions = envelopeTxs,
            assetHoldings = assets,
            depreciationSchedules = depreciationSchedules,
            investmentPositions = investmentPositions,
            investmentTrades = investmentTrades,
            corporateActions = corporateActions,
            debtLoans = debts,
            goals = goals,
            recurringTransactions = recurring,
            transactionBookmarks = bookmarks
        )

        val jsonString = json.encodeToString(DatabaseBackupSnapshot.serializer(), snapshot)
        outputStream.bufferedWriter().use { it.write(jsonString) }
    }

    /**
     * Restores database from a JSON backup snapshot with safety auto-rollback snapshot.
     */
    suspend fun restoreDatabaseFromJson(
        context: Context,
        inputStream: InputStream,
        mode: RestoreMode
    ): Pair<Int, Int> = withContext(ioDispatcher) {
        val content = inputStream.bufferedReader().use { it.readText() }
        val snapshot = json.decodeFromString(DatabaseBackupSnapshot.serializer(), content)

        if (mode == RestoreMode.FULL_RESTORE) {
            // Save automatic rollback backup before wipe
            val rollbackFile = File(context.filesDir, "auto_rollback_backup.json")
            rollbackFile.outputStream().use { exportDatabaseBackupJson(it) }

            database.withTransaction {
                val db = database.openHelper.writableDatabase
                db.execSQL("PRAGMA defer_foreign_keys = ON;")

                // Clean existing records in child-to-parent order
                database.investmentDao().deleteAllCorporateActions()
                database.investmentTradeDao().deleteAllTrades()
                database.investmentDao().deleteAllPositions()
                database.assetDao().deleteAllDepreciationSchedules()
                database.assetDao().deleteAllAssets()
                database.goalDao().deleteAllGoals()
                database.recurringTransactionDao().deleteAllRecurring()
                database.transactionBookmarkDao().deleteAllBookmarks()
                database.debtLoanDao().deleteAllDebts()
                database.ledgerDao().deleteAllEnvelopeTransactions()
                database.ledgerDao().deleteAllLedgerEntries()
                database.ledgerDao().deleteAllJournalEntries()
                database.ledgerDao().deleteAllFts()
                database.envelopeDao().deleteAllEnvelopeRules()
                database.accountDao().clearDefaultEnvelopes()
                database.envelopeDao().deleteAllEnvelopes()
                database.accountDao().deleteAllAccounts()

                // 1. Restore Accounts
                val accounts = snapshot.accounts.map {
                    AccountEntity(
                        id = it.id,
                        parentId = it.parentId,
                        defaultEnvelopeId = it.defaultEnvelopeId,
                        name = it.name,
                        type = AccountType.valueOf(it.type),
                        subType = AccountSubType.valueOf(it.subType),
                        currency = it.currency,
                        isActive = it.isActive,
                        notes = it.notes,
                        creditLimit = it.creditLimit,
                        billingCycleDay = it.billingCycleDay,
                        paymentDueDay = it.paymentDueDay,
                        includeInNetWorth = it.includeInNetWorth,
                        displayPercentage = it.displayPercentage
                    )
                }
                database.accountDao().insertAccounts(accounts)

                // 2. Restore Envelopes
                val envelopes = snapshot.envelopes.map {
                    EnvelopeEntity(
                        id = it.id,
                        name = it.name,
                        colorHex = it.colorHex,
                        iconName = it.iconName,
                        targetMonthlyBudget = it.targetMonthlyBudget,
                        capAmount = it.capAmount,
                        rolloverMode = try {
                            RolloverMode.valueOf(it.rolloverMode)
                        } catch (e: Exception) {
                            RolloverMode.ACCUMULATE
                        },
                        envelopeType = try {
                            EnvelopeType.valueOf(it.envelopeType)
                        } catch (e: Exception) {
                            EnvelopeType.SPENDING
                        },
                        isProtected = it.isProtected,
                        orderIndex = it.orderIndex,
                        isArchived = it.isArchived,
                        createdAt = it.createdAt
                    )
                }
                database.envelopeDao().insertEnvelopes(envelopes)

                // 3. Restore Envelope Rules
                val rules = snapshot.envelopeRules.map { r ->
                    EnvelopeRuleEntity(
                        id = r.id,
                        incomeCategoryId = r.incomeCategoryId,
                        envelopeId = r.envelopeId,
                        ruleType = RuleType.valueOf(r.ruleType),
                        allocationValue = r.allocationValue,
                        priority = r.priority,
                        spilloverEnvelopeId = r.spilloverEnvelopeId,
                        isActive = r.isActive
                    )
                }
                database.envelopeDao().insertEnvelopeRules(rules)

                // 4. Restore Assets
                val assets = snapshot.assetHoldings.map { a ->
                    AssetHoldingEntity(
                        id = a.id,
                        accountId = a.accountId,
                        assetName = a.assetName,
                        category = AssetCategory.valueOf(a.category),
                        purchaseDate = a.purchaseDate,
                        purchaseCost = a.purchaseCost,
                        frictionalCost = a.frictionalCost,
                        salvageValue = a.salvageValue,
                        usefulLifeMonths = a.usefulLifeMonths,
                        depreciationMethod = DepreciationMethod.valueOf(a.depreciationMethod),
                        quantity = a.quantity,
                        unit = a.unit,
                        unitPrice = a.unitPrice,
                        currentMarketRate = a.currentMarketRate,
                        purity = a.purity,
                        status = AssetStatus.valueOf(a.status),
                        reserveEnvelopeId = a.reserveEnvelopeId,
                        includeInNetWorth = a.includeInNetWorth,
                        notes = a.notes
                    )
                }
                database.assetDao().insertAssets(assets)

                // 5. Restore Depreciation Schedules
                val schedules = snapshot.depreciationSchedules.map { s ->
                    DepreciationScheduleEntity(
                        id = s.id,
                        assetId = s.assetId,
                        periodIndex = s.periodIndex,
                        periodTimestamp = s.periodTimestamp,
                        depreciationAmount = s.depreciationAmount,
                        accumulatedDepreciation = s.accumulatedDepreciation,
                        bookValue = s.bookValue,
                        isExecuted = s.isExecuted,
                        executedJournalId = s.executedJournalId
                    )
                }
                database.assetDao().insertSchedules(schedules)

                // 6. Restore Investment Positions
                val positions = snapshot.investmentPositions.map { p ->
                    InvestmentPositionEntity(
                        id = p.id,
                        accountId = p.accountId,
                        symbol = p.symbol,
                        name = p.name,
                        assetType = p.assetType,
                        intentTag = IntentTag.valueOf(p.intentTag),
                        quantity = p.quantity,
                        averageBuyPrice = p.averageBuyPrice,
                        currentPrice = p.currentPrice,
                        unrealizedPnl = p.unrealizedPnl,
                        currency = p.currency,
                        updatedAt = p.updatedAt,
                        sinkingFundAssetId = p.sinkingFundAssetId,
                        interestRate = p.interestRate,
                        maturityDate = p.maturityDate,
                        startDate = p.startDate,
                        compoundingFrequency = p.compoundingFrequency,
                        isCumulative = p.isCumulative,
                        faceValue = p.faceValue,
                        payoutBankAccountId = p.payoutBankAccountId,
                        notes = p.notes
                    )
                }
                database.investmentDao().insertPositions(positions)

                // 7. Restore Investment Trades
                val trades = snapshot.investmentTrades.map { t ->
                    InvestmentTradeEntity(
                        id = t.id,
                        accountId = t.accountId,
                        symbol = t.symbol,
                        companyName = t.companyName,
                        assetType = t.assetType,
                        intentTag = IntentTag.valueOf(t.intentTag),
                        tradeType = TradeType.valueOf(t.tradeType),
                        tradeTimestamp = t.tradeTimestamp,
                        exitTimestamp = t.exitTimestamp,
                        quantity = t.quantity,
                        entryPrice = t.entryPrice,
                        exitPrice = t.exitPrice,
                        brokerageFee = t.brokerageFee,
                        stt = t.stt,
                        stampDuty = t.stampDuty,
                        exchangeTurnoverFee = t.exchangeTurnoverFee,
                        gst = t.gst,
                        dpCharges = t.dpCharges,
                        totalCharges = t.totalCharges,
                        grossPnl = t.grossPnl,
                        netPnl = t.netPnl,
                        tradeStatus = TradeStatus.valueOf(t.tradeStatus),
                        journalId = t.journalId,
                        sinkingFundAssetId = t.sinkingFundAssetId,
                        notes = t.notes
                    )
                }
                database.investmentTradeDao().insertTrades(trades)

                // 8. Restore Corporate Actions
                val corpActions = snapshot.corporateActions.map { ca ->
                    CorporateActionEntity(
                        id = ca.id,
                        positionId = ca.positionId,
                        actionType = CorporateActionType.valueOf(ca.actionType),
                        timestamp = ca.timestamp,
                        ratioNumerator = ca.ratioNumerator,
                        ratioDenominator = ca.ratioDenominator,
                        cashAmount = ca.cashAmount,
                        quantityDelta = ca.quantityDelta,
                        journalId = ca.journalId,
                        notes = ca.notes
                    )
                }
                database.investmentDao().insertCorporateActions(corpActions)

                // 9. Restore Debts
                val debts = snapshot.debtLoans.map { d ->
                    DebtLoanEntity(
                        id = d.id,
                        accountId = d.accountId,
                        counterpartyName = d.counterpartyName,
                        debtType = DebtType.valueOf(d.debtType),
                        principalAmount = d.principalAmount,
                        interestRate = d.interestRate,
                        startDate = d.startDate,
                        dueDate = d.dueDate,
                        status = DebtStatus.valueOf(d.status),
                        notes = d.notes
                    )
                }
                database.debtLoanDao().insertDebtLoans(debts)

                // 10. Restore Goals
                val goals = snapshot.goals.map { g ->
                    GoalEntity(
                        id = g.id,
                        name = g.name,
                        targetAmount = g.targetAmount,
                        savedAmount = g.savedAmount,
                        targetDate = g.targetDate,
                        envelopeId = g.envelopeId,
                        iconName = g.iconName,
                        colorHex = g.colorHex,
                        isCompleted = g.isCompleted,
                        notes = g.notes,
                        createdAt = g.createdAt
                    )
                }
                database.goalDao().insertGoals(goals)

                // 11. Restore Recurring Transactions
                val recurring = snapshot.recurringTransactions.map { r ->
                    RecurringTransactionEntity(
                        id = r.id,
                        title = r.title,
                        amount = r.amount,
                        fromAccountId = r.fromAccountId,
                        toAccountId = r.toAccountId,
                        envelopeId = r.envelopeId,
                        frequency = RecurrenceFrequency.valueOf(r.frequency),
                        interval = r.interval,
                        nextDueDate = r.nextDueDate,
                        lastExecutedDate = r.lastExecutedDate,
                        autoPost = r.autoPost,
                        isReminderEnabled = r.isReminderEnabled,
                        reminderDaysBefore = r.reminderDaysBefore,
                        isActive = r.isActive,
                        notes = r.notes,
                        createdAt = r.createdAt
                    )
                }
                database.recurringTransactionDao().insertRecurringList(recurring)

                // 12. Restore Bookmarks
                val bookmarks = snapshot.transactionBookmarks.map { b ->
                    TransactionBookmarkEntity(
                        id = b.id,
                        title = b.title,
                        amount = b.amount,
                        transactionType = b.transactionType,
                        fromAccountId = b.fromAccountId,
                        toAccountId = b.toAccountId,
                        envelopeId = b.envelopeId,
                        notes = b.notes,
                        orderIndex = b.orderIndex
                    )
                }
                database.transactionBookmarkDao().insertBookmarks(bookmarks)

                // 13. Restore Journals & Legs
                val legsGrouped = snapshot.ledgerEntries.groupBy { it.journalId }
                val envTxsGrouped =
                    snapshot.envelopeTransactions.groupBy { it.journalEntryId ?: 0L }

                var txCount = 0
                for (j in snapshot.journalEntries) {
                    val legs = legsGrouped[j.id]?.map {
                        LedgerEntryEntity(
                            id = 0,
                            journalId = 0,
                            accountId = it.accountId,
                            amount = it.amount,
                            entryType = EntryType.valueOf(it.entryType),
                            notes = it.notes
                        )
                    } ?: emptyList()

                    val envs = envTxsGrouped[j.id]?.map {
                        EnvelopeTransactionEntity(
                            id = 0,
                            envelopeId = it.envelopeId,
                            journalEntryId = 0,
                            amount = it.amount,
                            transferToEnvelopeId = it.transferToEnvelopeId,
                            timestamp = it.timestamp,
                            notes = it.notes
                        )
                    } ?: emptyList()

                    if (legs.isNotEmpty()) {
                        val journal = JournalEntryEntity(
                            timestamp = j.timestamp,
                            description = j.description,
                            referenceNo = j.referenceNo,
                            sourceType = SourceType.valueOf(j.sourceType),
                            isVoided = j.isVoided,
                            reversalOfId = j.reversalOfId,
                            linkedAssetId = j.linkedAssetId,
                            taxAmount = j.taxAmount,
                            frictionalCost = j.frictionalCost
                        )
                        database.ledgerDao().insertBalancedTransaction(journal, legs, envs)
                        txCount++
                    }
                }

                Pair(txCount, 0)
            }
        } else {
            // MERGE_APPEND MODE
            database.withTransaction {
                val existingTxs = database.ledgerDao().getAllJournalEntries().map {
                    "${it.timestamp}|${it.description.trim().lowercase()}"
                }.toSet()

                var imported = 0
                var skipped = 0

                val legsGrouped = snapshot.ledgerEntries.groupBy { it.journalId }

                for (j in snapshot.journalEntries) {
                    val key = "${j.timestamp}|${j.description.trim().lowercase()}"
                    if (existingTxs.contains(key)) {
                        skipped++
                        continue
                    }

                    val legs = legsGrouped[j.id]?.map {
                        LedgerEntryEntity(
                            id = 0,
                            journalId = 0,
                            accountId = it.accountId,
                            amount = it.amount,
                            entryType = EntryType.valueOf(it.entryType),
                            notes = it.notes
                        )
                    } ?: emptyList()

                    if (legs.isNotEmpty()) {
                        val journal = JournalEntryEntity(
                            timestamp = j.timestamp,
                            description = j.description,
                            referenceNo = j.referenceNo,
                            sourceType = SourceType.valueOf(j.sourceType),
                            isVoided = j.isVoided,
                            reversalOfId = j.reversalOfId,
                            linkedAssetId = j.linkedAssetId,
                            taxAmount = j.taxAmount,
                            frictionalCost = j.frictionalCost
                        )
                        database.ledgerDao().insertBalancedTransaction(journal, legs)
                        imported++
                    }
                }

                Pair(imported, skipped)
            }
        }
    }

    private val backupMutex = Mutex()

    /**
     * Creates an ultra-fast 1-tap local quick backup inside the sandboxed app storage.
     */
    suspend fun createQuickDatabaseBackup(
        context: Context,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): LocalBackupItem = withContext(ioDispatcher) {
        backupMutex.withLock {
            DatabaseBackupEngine.createQuickBackup(
                context = context,
                database = database,
                password = password,
                onProgress = onProgress
            )
        }
    }

    /**
     * Streams the live SQLite database to an output stream (SAF) with optional AES-256-GCM encryption.
     */
    suspend fun exportDatabaseToStream(
        context: Context,
        outputStream: OutputStream,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ) = withContext(ioDispatcher) {
        backupMutex.withLock {
            DatabaseBackupEngine.exportDatabaseToStream(
                context = context,
                database = database,
                outputStream = outputStream,
                password = password,
                onProgress = onProgress
            )
        }
    }

    /**
     * Restores the database from an input stream with pre-flight check, safety rollback snapshot,
     * and automatic atomic replacement.
     */
    suspend fun restoreDatabaseFromStream(
        context: Context,
        inputStream: InputStream,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): DatabaseRestoreResult = withContext(ioDispatcher) {
        backupMutex.withLock {
            DatabaseBackupEngine.restoreDatabaseFromStream(
                context = context,
                database = database,
                inputStream = inputStream,
                password = password,
                onProgress = onProgress
            )
        }
    }

    /**
     * Executes SQLite ATTACH merge between an external backup candidate and the live database.
     * Inserts missing accounts and deduplicated transactions without closing or restarting the app.
     */
    suspend fun mergeDatabaseFromStream(
        context: Context,
        inputStream: InputStream,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): DatabaseMergeResult = withContext(ioDispatcher) {
        backupMutex.withLock {
            DatabaseBackupEngine.mergeDatabaseFromStream(
                context = context,
                database = database,
                inputStream = inputStream,
                password = password,
                onProgress = onProgress
            )
        }
    }

    /**
     * Lists existing local quick backups.
     */
    suspend fun listLocalBackups(context: Context): List<LocalBackupItem> =
        withContext(ioDispatcher) {
            DatabaseBackupEngine.listLocalBackups(context)
        }

    /**
     * Deletes a local quick backup.
     */
    suspend fun deleteLocalBackup(context: Context, fileName: String): Boolean =
        withContext(ioDispatcher) {
            DatabaseBackupEngine.deleteLocalBackup(context, fileName)
        }

    /**
     * Creates an Intent to share a backup file via Android Share Sheet.
     */
    fun createShareIntent(context: Context, backupFile: File): Intent {
        return DatabaseBackupEngine.createShareIntent(context, backupFile)
    }
}
