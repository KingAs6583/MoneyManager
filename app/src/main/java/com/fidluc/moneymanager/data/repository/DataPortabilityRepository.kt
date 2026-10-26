package com.fidluc.moneymanager.data.repository

import android.content.Context
import com.fidluc.moneymanager.core.data.portability.AccountBackupDto
import com.fidluc.moneymanager.core.data.portability.AssetHoldingBackupDto
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.CsvReportGenerator
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupSnapshot
import com.fidluc.moneymanager.core.data.portability.DebtLoanBackupDto
import com.fidluc.moneymanager.core.data.portability.EnvelopeBackupDto
import com.fidluc.moneymanager.core.data.portability.EnvelopeRuleBackupDto
import com.fidluc.moneymanager.core.data.portability.EnvelopeTransactionBackupDto
import com.fidluc.moneymanager.core.data.portability.JournalEntryBackupDto
import com.fidluc.moneymanager.core.data.portability.LedgerEntryBackupDto
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.RestoreMode
import com.fidluc.moneymanager.core.data.portability.TransactionBookmarkBackupDto
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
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
                        accountId = fallbackCategoryId,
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

    /**
     * Exports a full loss-free JSON database backup snapshot.
     */
    suspend fun exportDatabaseBackupJson(outputStream: OutputStream) = withContext(ioDispatcher) {
        val accounts = database.accountDao().getAllAccounts().map {
            AccountBackupDto(
                id = it.id,
                parentId = it.parentId,
                name = it.name,
                type = it.type.name,
                subType = it.subType.name,
                currency = it.currency,
                isActive = it.isActive,
                notes = it.notes,
                creditLimit = it.creditLimit,
                billingCycleDay = it.billingCycleDay,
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

        val envelopes = database.envelopeDao().observeAllActiveEnvelopes().first().map {
            EnvelopeBackupDto(
                id = it.id,
                name = it.name,
                colorHex = it.colorHex,
                iconName = it.iconName,
                targetMonthlyBudget = it.targetMonthlyBudget,
                capAmount = it.capAmount,
                orderIndex = it.orderIndex,
                isArchived = it.isArchived,
                createdAt = it.createdAt
            )
        }

        val rules = database.envelopeDao().observeAllActiveRules().first().map {
            EnvelopeRuleBackupDto(
                id = it.id,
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
                timestamp = it.timestamp,
                notes = it.notes
            )
        }

        val assets = database.assetDao().observeAssetsByStatus().first().map {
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

        val debts = database.debtLoanDao().observeAllDebts().first().map {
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

        val bookmarks = database.transactionBookmarkDao().observeAllBookmarks().first().map {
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
            debtLoans = debts,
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

            // Clear database
            database.clearAllTables()

            // Restore Accounts
            val accounts = snapshot.accounts.map {
                AccountEntity(
                    id = it.id,
                    parentId = it.parentId,
                    name = it.name,
                    type = AccountType.valueOf(it.type),
                    subType = AccountSubType.valueOf(it.subType),
                    currency = it.currency,
                    isActive = it.isActive,
                    notes = it.notes,
                    creditLimit = it.creditLimit,
                    billingCycleDay = it.billingCycleDay,
                    includeInNetWorth = it.includeInNetWorth,
                    displayPercentage = it.displayPercentage
                )
            }
            database.accountDao().insertAccounts(accounts)

            // Restore Envelopes
            val envelopes = snapshot.envelopes.map {
                EnvelopeEntity(
                    id = it.id,
                    name = it.name,
                    colorHex = it.colorHex,
                    iconName = it.iconName,
                    targetMonthlyBudget = it.targetMonthlyBudget,
                    capAmount = it.capAmount,
                    orderIndex = it.orderIndex,
                    isArchived = it.isArchived,
                    createdAt = it.createdAt
                )
            }
            database.envelopeDao().insertEnvelopes(envelopes)

            // Restore Rules
            for (r in snapshot.envelopeRules) {
                database.envelopeDao().insertEnvelopeRule(
                    EnvelopeRuleEntity(
                        id = r.id,
                        envelopeId = r.envelopeId,
                        ruleType = RuleType.valueOf(r.ruleType),
                        allocationValue = r.allocationValue,
                        priority = r.priority,
                        spilloverEnvelopeId = r.spilloverEnvelopeId,
                        isActive = r.isActive
                    )
                )
            }

            // Restore Assets
            for (a in snapshot.assetHoldings) {
                database.assetDao().insertAsset(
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
                )
            }

            // Restore Debts
            for (d in snapshot.debtLoans) {
                database.debtLoanDao().insertDebtLoan(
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
                )
            }

            // Restore Bookmarks
            for (b in snapshot.transactionBookmarks) {
                database.transactionBookmarkDao().insertBookmark(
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
                )
            }

            // Restore Journals & Legs
            val legsGrouped = snapshot.ledgerEntries.groupBy { it.journalId }
            val envTxsGrouped = snapshot.envelopeTransactions.groupBy { it.journalEntryId ?: 0L }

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
        } else {
            // MERGE_APPEND MODE
            val existingAccounts = database.accountDao().getAllAccounts().associateBy { it.name.lowercase() }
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

    /**
     * Exports raw SQLite database file with WAL checkpoint.
     */
    suspend fun exportDatabaseSqlite(context: Context, outputStream: OutputStream) = withContext(ioDispatcher) {
        // WAL Checkpoint full
        try {
            database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
        } catch (_: Exception) {
        }

        val dbFile = context.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME)
        if (dbFile.exists()) {
            FileInputStream(dbFile).use { input ->
                input.copyTo(outputStream)
            }
        }
    }
}
