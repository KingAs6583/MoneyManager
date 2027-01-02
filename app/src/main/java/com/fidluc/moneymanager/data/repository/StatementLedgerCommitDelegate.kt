package com.fidluc.moneymanager.data.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.StatementNarrationExtractor
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.domain.debt.LoanAmortizationEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Dedicated repository for Statement Sandbox staging, date-windowed duplicate detection,
 * learned merchant rules, and atomic bulk ledger commits.
 */
/**
 * Internal delegate handling atomic bulk commits from Statement Sandbox into the double-entry ledger.
 */
internal class StatementLedgerCommitDelegate(
    private val database: MoneyManagerDatabase,
    private val ioDispatcher: CoroutineDispatcher
) {
    suspend fun ensureUncategorizedCategoryIds(): Pair<Long, Long> = withContext(ioDispatcher) {
        val accountDao = database.accountDao()
        val allAccounts = accountDao.getAllAccounts()
        val now = System.currentTimeMillis()
        val existingExpense = allAccounts.firstOrNull {
            it.type == AccountType.EXPENSE && it.name.equals("Uncategorized", ignoreCase = true)
        }
        val expenseId = if (existingExpense != null) {
            if (!existingExpense.isActive) {
                accountDao.updateAccount(existingExpense.copy(isActive = true, updatedAt = now))
            }
            existingExpense.id
        } else {
            accountDao.insertAccount(
                AccountEntity(
                    name = "Uncategorized",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
        }
        val existingIncome = allAccounts.firstOrNull {
            it.type == AccountType.INCOME && it.name.equals(
                "Uncategorized Income",
                ignoreCase = true
            )
        }
        val incomeId = if (existingIncome != null) {
            if (!existingIncome.isActive) {
                accountDao.updateAccount(existingIncome.copy(isActive = true, updatedAt = now))
            }
            existingIncome.id
        } else {
            accountDao.insertAccount(
                AccountEntity(
                    name = "Uncategorized Income",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )
        }
        expenseId to incomeId
    }

    private class AccountLedgerDupWindow(
        val existingRefSignedCents: HashSet<Pair<String, Long>>,
        val existingCurrentFp: HashSet<String>,
        val existingLegacyFp: HashSet<String>,
        val existingSignedCents: HashMap<Long, MutableList<Long>>
    )

    private data class CommittedDupEntry(
        val accountId: Long,
        val signedCents: Long,
        val refKey: Pair<String, Long>?,
        val rowFp: FingerprintPair,
        val rowFingerprint: String,
        val timestamp: Long
    )

    private data class ResolvedCommitText(
        val title: String,
        val bankNarration: String?
    )

    private fun resolveTitleAndCommitMeta(
        row: StagedTransactionEntity,
        rawText: String?,
        titleMode: StatementSandboxRepository.LedgerTitleMode,
        useRawDescriptions: Boolean,
        includeRawInNotesForClassified: Boolean,
        includeRawInNotesForUncategorized: Boolean
    ): ResolvedCommitText {
        val fullBankText = rawText?.ifBlank { row.description } ?: row.description
        val isClassified = row.suggestedCategoryId != null && row.suggestedCategoryId > 0L
        val categoryLabel = row.suggestedCategoryName.trim()
        val merchantLabel = row.extractedMerchant?.trim()?.takeIf { it.isNotEmpty() }
            ?: StatementNarrationExtractor.extract(
                row.rawDescription ?: row.description
            ).extractedMerchant

        val resolvedTitle = when {
            !row.customTitle.isNullOrBlank() -> row.customTitle.trim()
            useRawDescriptions -> fullBankText
            isClassified && titleMode == StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY ->
                formatMerchantAndCategoryTitle(
                    merchant = merchantLabel,
                    categoryLabel = categoryLabel,
                    fallbackDesc = row.description
                )

            isClassified && titleMode == StatementSandboxRepository.LedgerTitleMode.MERCHANT_ONLY ->
                merchantLabel ?: categoryLabel.ifBlank { row.description }

            isClassified && titleMode == StatementSandboxRepository.LedgerTitleMode.CATEGORY_ONLY ->
                categoryLabel.ifBlank { merchantLabel ?: row.description }

            else -> row.description
        }

        val allowRawNote = row.includeRawInNotes &&
                if (isClassified) includeRawInNotesForClassified else includeRawInNotesForUncategorized
        val bankNarration = if (allowRawNote && fullBankText.isNotBlank()) fullBankText else null
        return ResolvedCommitText(title = resolvedTitle, bankNarration = bankNarration)
    }

    private fun formatMerchantAndCategoryTitle(
        merchant: String?,
        categoryLabel: String,
        fallbackDesc: String
    ): String {
        val cleanCat = categoryLabel.ifBlank { return merchant ?: fallbackDesc }
        if (cleanCat.startsWith("Transfer:", ignoreCase = true) ||
            cleanCat.startsWith("P2P:", ignoreCase = true)
        ) {
            return cleanCat
        }
        val cleanMerchant = merchant ?: return cleanCat
        if (cleanCat.contains(cleanMerchant, ignoreCase = true) ||
            cleanMerchant.equals(cleanCat, ignoreCase = true)
        ) {
            return cleanCat
        }
        return "$cleanMerchant · $cleanCat"
    }

    /**
     * Atomically bulk-moves selected Sandbox rows into the double-entry ledger across one or all accounts.
     * When [onlyCategorized] is true, uncategorized rows remain safely in Sandbox for later review.
     */
    suspend fun bulkMoveStagedToLedger(
        batchId: Long?,
        targetAccountId: Long,
        fallbackExpenseId: Long = 0L,
        fallbackIncomeId: Long = 0L,
        onlyCategorized: Boolean = false,
        onlyUncategorized: Boolean = false,
        useRawDescriptions: Boolean = false,
        rawDetailsByFingerprint: Map<String, Pair<String, String?>> = emptyMap(),
        accountIdFilter: Long? = null,
        titleMode: StatementSandboxRepository.LedgerTitleMode = StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY,
        includeRawInNotesForClassified: Boolean = true,
        includeRawInNotesForUncategorized: Boolean = true,
        onSkippedMissingAccount: ((Int) -> Unit)? = null,
        onSkippedZeroAmount: ((Int) -> Unit)? = null,
        onSkippedFilteredOut: ((Int) -> Unit)? = null,
        startTimestamp: Long? = null,
        endTimestamp: Long? = null,
        selectedStagedIds: Set<Long>? = null
    ): Int = withContext(ioDispatcher) {
        val hasExplicitSelection = !selectedStagedIds.isNullOrEmpty()
        var skippedFilteredOutCount = 0
        val rawPendingRows = if (batchId != null) {
            database.stagedImportDao().getPendingByBatch(batchId)
        } else {
            database.stagedImportDao().getAllPending()
        }
        val filteredRows = ArrayList<StagedTransactionEntity>(rawPendingRows.size)
        for (row in rawPendingRows) {
            val effectiveAccId = row.targetAccountId.takeIf { it > 0L } ?: targetAccountId
            val isClassified = (row.suggestedCategoryId != null && row.suggestedCategoryId > 0L) ||
                    !row.capitalizeAssetName.isNullOrBlank()
            val includedBySelection = if (hasExplicitSelection) {
                row.id in selectedStagedIds
            } else {
                row.isSelectedForMove
            }
            val matchesFilter = (accountIdFilter == null || effectiveAccId == accountIdFilter) &&
                    (startTimestamp == null || row.timestamp >= startTimestamp) &&
                    (endTimestamp == null || row.timestamp <= endTimestamp) &&
                    when {
                        onlyCategorized -> isClassified
                        onlyUncategorized -> !isClassified
                        else -> true
                    }
            if (hasExplicitSelection && includedBySelection && !matchesFilter) {
                skippedFilteredOutCount++
            }
            if (includedBySelection && matchesFilter) {
                filteredRows.add(row)
            }
        }
        val stagedRows = filteredRows.sortedWith(
            compareBy<StagedTransactionEntity> { it.timestamp }.thenBy { it.id }
        )
        if (skippedFilteredOutCount > 0) {
            onSkippedFilteredOut?.invoke(skippedFilteredOutCount)
        }
        if (stagedRows.isEmpty()) return@withContext 0

        val (defaultUncatExpenseId, defaultUncatIncomeId) = if (onlyCategorized) {
            0L to 0L
        } else {
            ensureUncategorizedCategoryIds()
        }
        val uncategorizedExpenseId = fallbackExpenseId.takeIf { it > 0L } ?: defaultUncatExpenseId
        val uncategorizedIncomeId = fallbackIncomeId.takeIf { it > 0L } ?: defaultUncatIncomeId

        var movedCount = 0
        val now = System.currentTimeMillis()
        val oneDayMs = 86_400_000L
        var skippedMissingAccountCount = 0
        var skippedZeroAmountCount = 0
        val sessionRefByAccount = HashMap<Long, MutableSet<Pair<String, Long>>>()
        val sessionCurrentFpByAccount = HashMap<Long, MutableSet<String>>()
        val sessionLegacyFpByAccount = HashMap<Long, MutableSet<String>>()
        val sessionSignedCentsByAccount = HashMap<Long, MutableMap<Long, MutableList<Long>>>()

        // Paged commit (200 rows/page) keeps peak RAM flat on low-budget devices
        for (page in stagedRows.chunked(200)) {
            var existingAssetNamesCache: MutableSet<String>? = null
            val minTs = page.minOf { it.timestamp }
            val maxTs = page.maxOf { it.timestamp }
            val distinctAccountIds = page
                .map { it.targetAccountId.takeIf { id -> id > 0L } ?: targetAccountId }
                .distinct()

            val existingAccountIds = HashSet<Long>(distinctAccountIds.size)
            for (idChunk in distinctAccountIds.chunked(500)) {
                existingAccountIds.addAll(database.accountDao().getExistingAccountIds(idChunk))
            }

            val accountWindows = HashMap<Long, AccountLedgerDupWindow>(distinctAccountIds.size)
            for (accId in distinctAccountIds) {
                if (accId !in existingAccountIds) {
                    AppLogger.w(
                        "StatementLedgerCommit",
                        "Skipping staged rows for missing account $accId"
                    )
                    continue
                }
                val windowTx = database.ledgerDao().getTransactionsForAccountInRange(
                    accountId = accId,
                    startTime = minTs - oneDayMs,
                    endTime = maxTs + oneDayMs
                )
                val existingRefSignedCents = HashSet<Pair<String, Long>>(windowTx.size)
                val existingCurrentFp = HashSet<String>(windowTx.size)
                val existingLegacyFp = HashSet<String>(windowTx.size)
                val existingSignedCents = HashMap<Long, MutableList<Long>>(windowTx.size)
                sessionRefByAccount[accId]?.let { existingRefSignedCents.addAll(it) }
                sessionCurrentFpByAccount[accId]?.let { existingCurrentFp.addAll(it) }
                sessionLegacyFpByAccount[accId]?.let { existingLegacyFp.addAll(it) }
                sessionSignedCentsByAccount[accId]?.forEach { (cents, times) ->
                    existingSignedCents.getOrPut(cents) { ArrayList(times.size) }.addAll(times)
                }
                for (tx in windowTx) {
                    val ref = tx.journal.referenceNo
                    val leg = tx.legs.firstOrNull { it.accountId == accId } ?: continue
                    val cents = (FinancialMathUtils.roundFiat(leg.amount) * 100.0).roundToLong()
                    val signedCents = if (leg.entryType == EntryType.DEBIT) cents else -cents
                    if (ref.startsWith("REF-")) {
                        val normalizedRef = StatementNarrationExtractor.normalizeReference(
                            ref.removePrefix("REF-")
                        )
                        if (normalizedRef != null) {
                            existingRefSignedCents.add(normalizedRef to signedCents)
                        }
                    }
                    existingSignedCents.getOrPut(signedCents) { ArrayList(2) }
                        .add(tx.journal.timestamp)
                    val ledgerRef = ref.takeIf { it.startsWith("REF-") }?.removePrefix("REF-")
                    addFingerprintPair(
                        currentSet = existingCurrentFp,
                        legacySet = existingLegacyFp,
                        signedCents = signedCents,
                        accountId = accId,
                        timestamp = tx.journal.timestamp,
                        amount = leg.amount,
                        description = tx.journal.description,
                        referenceNo = ledgerRef
                    )
                    val storedNarration = tx.journal.bankNarration?.trim()
                    if (!storedNarration.isNullOrEmpty() && storedNarration != tx.journal.description) {
                        addFingerprintPair(
                            currentSet = existingCurrentFp,
                            legacySet = existingLegacyFp,
                            signedCents = signedCents,
                            accountId = accId,
                            timestamp = tx.journal.timestamp,
                            amount = leg.amount,
                            description = storedNarration,
                            referenceNo = ledgerRef
                        )
                    }
                }
                accountWindows[accId] = AccountLedgerDupWindow(
                    existingRefSignedCents = existingRefSignedCents,
                    existingCurrentFp = existingCurrentFp,
                    existingLegacyFp = existingLegacyFp,
                    existingSignedCents = existingSignedCents
                )
            }

            for (chunk in page.chunked(100)) {
                val chunkCommitted = database.withTransaction {
                    val chunkHandledIds = ArrayList<Long>(chunk.size)
                    val committedEntries = ArrayList<CommittedDupEntry>(chunk.size)
                    for (row in chunk) {
                        val roundedDebit = FinancialMathUtils.roundFiat(row.debitAmount)
                        val roundedCredit = FinancialMathUtils.roundFiat(row.creditAmount)
                        if (roundedDebit <= 0.0 && roundedCredit <= 0.0) {
                            skippedZeroAmountCount++
                            chunkHandledIds.add(row.id)
                            continue
                        }

                        val rowTargetAccountId =
                            row.targetAccountId.takeIf { it > 0L } ?: targetAccountId
                        val accWindow = accountWindows[rowTargetAccountId]
                        if (accWindow == null) {
                            skippedMissingAccountCount++
                            AppLogger.w(
                                "StatementLedgerCommit",
                                "Skipping staged row ${row.id}: missing ledger window for account $rowTargetAccountId"
                            )
                            continue
                        }
                        val mapDetails = rawDetailsByFingerprint[row.fingerprint]
                        val resolvedRawText = row.rawDescription ?: mapDetails?.first
                        val resolvedRef = row.extractedReference ?: mapDetails?.second
                        val commitMeta = resolveTitleAndCommitMeta(
                            row = row,
                            rawText = resolvedRawText,
                            titleMode = titleMode,
                            useRawDescriptions = useRawDescriptions,
                            includeRawInNotesForClassified = includeRawInNotesForClassified,
                            includeRawInNotesForUncategorized = includeRawInNotesForUncategorized
                        )
                        val finalTitle = commitMeta.title
                        val refNo =
                            resolvedRef?.trim()?.takeIf { it.isNotEmpty() }?.let { "REF-$it" } ?: ""
                        val signedCents = if (roundedDebit > 0.0) {
                            -(roundedDebit * 100.0).roundToLong()
                        } else {
                            (roundedCredit * 100.0).roundToLong()
                        }

                        val rowAmount = if (roundedDebit > 0.0) roundedDebit else roundedCredit
                        val ledgerRef = refNo.takeIf { it.startsWith("REF-") }?.removePrefix("REF-")
                        val rowFp = computeFingerprintPair(
                            accountId = rowTargetAccountId,
                            timestamp = row.timestamp,
                            amount = rowAmount,
                            description = row.description,
                            referenceNo = ledgerRef
                        )
                        val rowFpKey = "$signedCents|${row.fingerprint}"
                        val isFpDup = when (row.fingerprint) {
                            rowFp.current -> rowFpKey in accWindow.existingCurrentFp
                            rowFp.legacy -> rowFpKey in accWindow.existingLegacyFp
                            else -> rowFpKey in accWindow.existingCurrentFp ||
                                    rowFpKey in accWindow.existingLegacyFp
                        }
                        // O(1) commit-time duplicate safety net: exact (ref + signedAmount) or exact fingerprint.
                        // Respects user's explicit checkbox re-check on softer/same-day flagged rows.
                        val refKey = refNo.takeIf { it.startsWith("REF-") }?.let {
                            StatementNarrationExtractor.normalizeReference(it.removePrefix("REF-"))
                                ?.let { normalized -> normalized to signedCents }
                        }
                        val isRefOrFpDup =
                            (refKey != null && refKey in accWindow.existingRefSignedCents) || isFpDup
                        if (isRefOrFpDup) {
                            chunkHandledIds.add(row.id)
                            continue
                        }
                        if (roundedDebit > 0.0) {
                            val capAssetName =
                                row.capitalizeAssetName?.trim()?.takeIf { it.isNotEmpty() }
                            if (capAssetName != null) {
                                val stdAssetName = capAssetName.toStandardizedName()
                                val existingAssetNames =
                                    existingAssetNamesCache ?: database.accountDao()
                                        .getAllAccounts()
                                        .filter { it.type == AccountType.ASSET }
                                        .mapTo(mutableSetOf()) { it.name.lowercase() }
                                        .also { existingAssetNamesCache = it }
                                var uniqueAssetAccountName = stdAssetName
                                var suffix = 2
                                while (existingAssetNames.contains(uniqueAssetAccountName.lowercase())) {
                                    uniqueAssetAccountName = "$stdAssetName ($suffix)"
                                    suffix++
                                }
                                existingAssetNames.add(uniqueAssetAccountName.lowercase())
                                val assetAccountId = database.accountDao().insertAccount(
                                    AccountEntity(
                                        name = uniqueAssetAccountName,
                                        type = AccountType.ASSET,
                                        subType = AccountSubType.PHYSICAL_ASSET,
                                        includeInNetWorth = true
                                    )
                                )
                                val purchaseDate = row.capitalizeAssetDate ?: row.timestamp
                                val assetId = database.assetDao().insertAsset(
                                    AssetHoldingEntity(
                                        accountId = assetAccountId,
                                        assetName = stdAssetName,
                                        category = AssetCategory.OTHER,
                                        purchaseDate = purchaseDate,
                                        purchaseCost = roundedDebit,
                                        salvageValue = 0.0,
                                        usefulLifeMonths = 0,
                                        depreciationMethod = DepreciationMethod.NONE,
                                        quantity = 1.0,
                                        unit = "UNITS",
                                        unitPrice = roundedDebit,
                                        currentMarketRate = roundedDebit,
                                        status = AssetStatus.ACTIVE,
                                        includeInNetWorth = true,
                                        notes = "",
                                        updatedAt = now
                                    )
                                )
                                val capJournal = JournalEntryEntity(
                                    timestamp = purchaseDate,
                                    description = "Capitalized Asset: $stdAssetName",
                                    referenceNo = refNo,
                                    sourceType = SourceType.STATEMENT_IMPORT,
                                    paymentRail = row.paymentRail,
                                    bankNarration = commitMeta.bankNarration,
                                    importBatchId = row.batchId,
                                    linkedAssetId = assetId,
                                    updatedAt = now
                                )
                                val capLegs = listOf(
                                    LedgerEntryEntity(
                                        journalId = 0,
                                        accountId = assetAccountId,
                                        amount = roundedDebit,
                                        entryType = EntryType.DEBIT,
                                        notes = "Capitalized Asset Cost"
                                    ),
                                    LedgerEntryEntity(
                                        journalId = 0,
                                        accountId = rowTargetAccountId,
                                        amount = roundedDebit,
                                        entryType = EntryType.CREDIT,
                                        notes = "Capitalized Asset Cost"
                                    )
                                )
                                database.ledgerDao().insertBalancedTransaction(capJournal, capLegs)
                                accWindow.recordRowFingerprints(
                                    signedCents = signedCents,
                                    refKey = refKey,
                                    rowFp = rowFp,
                                    rowFingerprint = row.fingerprint,
                                    timestamp = row.timestamp
                                )
                                committedEntries.add(
                                    CommittedDupEntry(
                                        accountId = rowTargetAccountId,
                                        signedCents = signedCents,
                                        refKey = refKey,
                                        rowFp = rowFp,
                                        rowFingerprint = row.fingerprint,
                                        timestamp = row.timestamp
                                    )
                                )
                                chunkHandledIds.add(row.id)
                                movedCount++
                                continue
                            }
                            val catId = row.suggestedCategoryId?.takeIf { it > 0L }
                                ?: uncategorizedExpenseId
                            val journal = JournalEntryEntity(
                                timestamp = row.timestamp,
                                description = finalTitle,
                                referenceNo = refNo,
                                sourceType = SourceType.STATEMENT_IMPORT,
                                paymentRail = row.paymentRail,
                                bankNarration = commitMeta.bankNarration,
                                importBatchId = row.batchId,
                                linkedAssetId = row.linkedAssetId,
                                updatedAt = now
                            )

                            // Optional 3-leg Principal + Interest split for matched Formal Loans
                            val matchedLoan = if (row.splitLoanPrincipal) {
                                database.debtLoanDao().getDebtLoanByAccountId(catId)
                                    ?.takeIf { it.debtType == DebtType.FORMAL_LOAN && it.interestRate > 0.0 }
                            } else null

                            val legs = if (matchedLoan != null) {
                                val outstanding =
                                    abs(database.debtLoanDao().getOutstandingBalance(catId))
                                val (principalPart, interestPart) = LoanAmortizationEngine.calculateSmartSplit(
                                    totalPayment = roundedDebit,
                                    outstandingBalance = outstanding,
                                    annualInterestRatePercent = matchedLoan.interestRate,
                                    interestType = matchedLoan.interestType,
                                    originalPrincipal = matchedLoan.principalAmount
                                )
                                if (interestPart > 0.0) {
                                    val interestExpId =
                                        SystemCategoryProvisioner.ensureSystemCategory(
                                            accountDao = database.accountDao(),
                                            parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
                                            childName = "Loan Interest & Finance Charges",
                                            type = AccountType.EXPENSE,
                                            subType = AccountSubType.EXPENSE_CATEGORY
                                        )
                                    buildList {
                                        if (principalPart > 0.0) {
                                            add(
                                                LedgerEntryEntity(
                                                    journalId = 0,
                                                    accountId = catId,
                                                    amount = principalPart,
                                                    entryType = EntryType.DEBIT,
                                                    notes = "EMI Principal",
                                                    postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_PRINCIPAL
                                                )
                                            )
                                        }
                                        add(
                                            LedgerEntryEntity(
                                                journalId = 0,
                                                accountId = interestExpId,
                                                amount = interestPart,
                                                entryType = EntryType.DEBIT,
                                                notes = "EMI Interest",
                                                postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_INTEREST
                                            )
                                        )
                                        add(
                                            LedgerEntryEntity(
                                                journalId = 0,
                                                accountId = rowTargetAccountId,
                                                amount = roundedDebit,
                                                entryType = EntryType.CREDIT,
                                                notes = ""
                                            )
                                        )
                                    }
                                } else {
                                    listOf(
                                        LedgerEntryEntity(
                                            journalId = 0,
                                            accountId = catId,
                                            amount = roundedDebit,
                                            entryType = EntryType.DEBIT,
                                            notes = "",
                                            postingTag = if (row.splitLoanPrincipal) {
                                                com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_PRINCIPAL
                                            } else {
                                                null
                                            }
                                        ),
                                        LedgerEntryEntity(
                                            journalId = 0,
                                            accountId = rowTargetAccountId,
                                            amount = roundedDebit,
                                            entryType = EntryType.CREDIT,
                                            notes = ""
                                        )
                                    )
                                }
                            } else {
                                listOf(
                                    LedgerEntryEntity(
                                        journalId = 0,
                                        accountId = catId,
                                        amount = roundedDebit,
                                        entryType = EntryType.DEBIT,
                                        notes = ""
                                    ),
                                    LedgerEntryEntity(
                                        journalId = 0,
                                        accountId = rowTargetAccountId,
                                        amount = roundedDebit,
                                        entryType = EntryType.CREDIT,
                                        notes = ""
                                    )
                                )
                            }
                            database.ledgerDao().insertBalancedTransaction(journal, legs)
                            syncDebtStatusIfLinked(catId)
                            chunkHandledIds.add(row.id)
                            movedCount++
                        } else if (roundedCredit > 0.0) {
                            val catId =
                                row.suggestedCategoryId?.takeIf { it > 0L } ?: uncategorizedIncomeId
                            val journal = JournalEntryEntity(
                                timestamp = row.timestamp,
                                description = finalTitle,
                                referenceNo = refNo,
                                sourceType = SourceType.STATEMENT_IMPORT,
                                paymentRail = row.paymentRail,
                                bankNarration = commitMeta.bankNarration,
                                importBatchId = row.batchId,
                                linkedAssetId = row.linkedAssetId,
                                updatedAt = now
                            )
                            val legs = listOf(
                                LedgerEntryEntity(
                                    journalId = 0,
                                    accountId = rowTargetAccountId,
                                    amount = roundedCredit,
                                    entryType = EntryType.DEBIT,
                                    notes = ""
                                ),
                                LedgerEntryEntity(
                                    journalId = 0,
                                    accountId = catId,
                                    amount = roundedCredit,
                                    entryType = EntryType.CREDIT,
                                    notes = ""
                                )
                            )
                            database.ledgerDao().insertBalancedTransaction(journal, legs)
                            syncDebtStatusIfLinked(catId)
                            chunkHandledIds.add(row.id)
                            movedCount++
                        }

                        accWindow.recordRowFingerprints(
                            signedCents = signedCents,
                            refKey = refKey,
                            rowFp = rowFp,
                            rowFingerprint = row.fingerprint,
                            timestamp = row.timestamp
                        )
                        committedEntries.add(
                            CommittedDupEntry(
                                accountId = rowTargetAccountId,
                                signedCents = signedCents,
                                refKey = refKey,
                                rowFp = rowFp,
                                rowFingerprint = row.fingerprint,
                                timestamp = row.timestamp
                            )
                        )
                    }
                    if (chunkHandledIds.isNotEmpty()) {
                        database.stagedImportDao().markMoved(chunkHandledIds, now)
                    }
                    committedEntries
                }
                for (entry in chunkCommitted) {
                    val sessRef = sessionRefByAccount.getOrPut(entry.accountId) { HashSet() }
                    val sessCurr = sessionCurrentFpByAccount.getOrPut(entry.accountId) { HashSet() }
                    val sessLeg = sessionLegacyFpByAccount.getOrPut(entry.accountId) { HashSet() }
                    val sessCents =
                        sessionSignedCentsByAccount.getOrPut(entry.accountId) { HashMap() }
                    if (entry.refKey != null) sessRef.add(entry.refKey)
                    sessCurr.add("${entry.signedCents}|${entry.rowFp.current}")
                    if (entry.rowFingerprint == entry.rowFp.legacy && entry.rowFingerprint != entry.rowFp.current) {
                        sessLeg.add("${entry.signedCents}|${entry.rowFingerprint}")
                    } else {
                        sessCurr.add("${entry.signedCents}|${entry.rowFingerprint}")
                    }
                    sessLeg.add("${entry.signedCents}|${entry.rowFp.legacy}")
                    sessCents.getOrPut(entry.signedCents) { ArrayList(2) }.add(entry.timestamp)
                }
            }
        }
        if (skippedMissingAccountCount > 0) {
            onSkippedMissingAccount?.invoke(skippedMissingAccountCount)
        }
        if (skippedZeroAmountCount > 0) {
            onSkippedZeroAmount?.invoke(skippedZeroAmountCount)
        }
        movedCount
    }

    /**
     * Atomically commits parsed statement transactions into the double-entry ledger.
     */
    suspend fun importStatementTransactions(
        targetAccountId: Long,
        fallbackCategoryId: Long,
        rows: List<ParsedStatementRow>
    ): Int = withContext(ioDispatcher) {
        val (_, uncategorizedIncomeId) = ensureUncategorizedCategoryIds()

        val eligibleRows = rows.filter { !it.isDuplicate && it.isIncluded }
        var count = 0
        for (chunk in eligibleRows.chunked(100)) {
            database.withTransaction {
                for (row in chunk) {
                    val roundedDebit = FinancialMathUtils.roundFiat(row.debitAmount)
                    val roundedCredit = FinancialMathUtils.roundFiat(row.creditAmount)

                    if (roundedDebit > 0.0) {
                        val debitCategoryId =
                            row.suggestedCategoryId?.takeIf { it > 0L } ?: fallbackCategoryId
                        val journal = JournalEntryEntity(
                            timestamp = row.timestamp,
                            description = row.description,
                            referenceNo = row.extractedReference?.trim()?.takeIf { it.isNotEmpty() }
                                ?.let { "REF-$it" } ?: "",
                            sourceType = SourceType.STATEMENT_IMPORT,
                            paymentRail = row.paymentRail,
                            bankNarration = row.rawDescription.takeIf { it.isNotBlank() }
                        )
                        val legs = listOf(
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = debitCategoryId,
                                amount = roundedDebit,
                                entryType = EntryType.DEBIT,
                                notes = ""
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = targetAccountId,
                                amount = roundedDebit,
                                entryType = EntryType.CREDIT,
                                notes = ""
                            )
                        )
                        database.ledgerDao().insertBalancedTransaction(journal, legs)
                        count++
                    } else if (roundedCredit > 0.0) {
                        val creditCategoryId =
                            row.suggestedCategoryId?.takeIf { it > 0L } ?: uncategorizedIncomeId
                        val journal = JournalEntryEntity(
                            timestamp = row.timestamp,
                            description = row.description,
                            referenceNo = row.extractedReference?.trim()?.takeIf { it.isNotEmpty() }
                                ?.let { "REF-$it" } ?: "",
                            sourceType = SourceType.STATEMENT_IMPORT,
                            paymentRail = row.paymentRail,
                            bankNarration = row.rawDescription.takeIf { it.isNotBlank() }
                        )
                        val legs = listOf(
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = targetAccountId,
                                amount = roundedCredit,
                                entryType = EntryType.DEBIT,
                                notes = ""
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = creditCategoryId,
                                amount = roundedCredit,
                                entryType = EntryType.CREDIT,
                                notes = ""
                            )
                        )
                        database.ledgerDao().insertBalancedTransaction(journal, legs)
                        count++
                    }
                }
            }
        }
        count
    }

    /**
     * Atomically creates an inline account along with its domain record (`AssetHoldingEntity`
     * for [AccountSubType.PHYSICAL_ASSET], `DebtLoanEntity` for [AccountSubType.RECEIVABLE] /
     * [AccountSubType.PAYABLE] / [AccountSubType.LOAN]) and an Opening Balance journal entry
     * when [initialBalance] is positive.
     */
    suspend fun createInlineAccountWithDomainRecord(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        initialBalance: Double = 0.0,
        annualInterestRate: Double = 0.0
    ): Long = withContext(ioDispatcher) {
        val stdName = name.toStandardizedName()
        require(stdName.isNotEmpty()) { "Account name must not be blank" }
        require(initialBalance.isFinite() && initialBalance >= 0.0) {
            "Initial balance must be finite and non-negative: $initialBalance"
        }
        require(annualInterestRate.isFinite() && annualInterestRate in 0.0..100.0) {
            "Annual interest rate must be finite and between 0 and 100: $annualInterestRate"
        }
        val roundedBalance = FinancialMathUtils.roundFiat(initialBalance)
        val roundedInterestRate = FinancialMathUtils.roundTo(annualInterestRate, 2)
        val now = System.currentTimeMillis()

        database.withTransaction {
            val accountId = try {
                database.accountDao().insertAccount(
                    AccountEntity(
                        name = stdName,
                        type = type,
                        subType = subType,
                        updatedAt = now
                    )
                )
            } catch (_: android.database.sqlite.SQLiteConstraintException) {
                throw IllegalArgumentException("An account/category with this name already exists.")
            }

            if (subType == AccountSubType.PHYSICAL_ASSET) {
                database.assetDao().insertAsset(
                    AssetHoldingEntity(
                        accountId = accountId,
                        assetName = stdName,
                        category = AssetCategory.OTHER,
                        purchaseDate = now,
                        purchaseCost = roundedBalance,
                        salvageValue = 0.0,
                        usefulLifeMonths = 0,
                        depreciationMethod = DepreciationMethod.NONE,
                        quantity = 1.0,
                        unit = "UNITS",
                        unitPrice = roundedBalance,
                        currentMarketRate = roundedBalance,
                        status = AssetStatus.ACTIVE,
                        includeInNetWorth = true,
                        updatedAt = now
                    )
                )
            } else if (
                subType == AccountSubType.RECEIVABLE ||
                subType == AccountSubType.PAYABLE ||
                subType == AccountSubType.LOAN
            ) {
                val debtType = when (subType) {
                    AccountSubType.RECEIVABLE -> DebtType.LENT_TO_OTHER
                    AccountSubType.PAYABLE -> DebtType.BORROWED_FROM_OTHER
                    else -> DebtType.FORMAL_LOAN
                }
                val cleanCounterparty = stdName
                    .removePrefix("Lent:")
                    .removePrefix("Owe:")
                    .removePrefix("Receivable:")
                    .removePrefix("Payable:")
                    .removePrefix("Loan:")
                    .trim()
                    .ifEmpty { stdName }
                database.debtLoanDao().insertDebtLoan(
                    DebtLoanEntity(
                        accountId = accountId,
                        counterpartyName = cleanCounterparty,
                        debtType = debtType,
                        principalAmount = roundedBalance,
                        interestRate = roundedInterestRate,
                        startDate = now,
                        status = DebtStatus.ACTIVE,
                        updatedAt = now
                    )
                )
            }

            if (roundedBalance > 0.0) {
                val allAccounts = database.accountDao().getAllAccounts()
                val existingEquity = allAccounts.firstOrNull {
                    it.type == AccountType.EQUITY && it.name.contains(
                        "Opening Balances Equity",
                        ignoreCase = true
                    )
                } ?: allAccounts.firstOrNull { it.type == AccountType.EQUITY }
                val equityId = existingEquity?.id ?: database.accountDao().insertAccount(
                    AccountEntity(
                        name = "Opening Balances Equity",
                        type = AccountType.EQUITY,
                        subType = AccountSubType.CAPITAL,
                        updatedAt = now
                    )
                )
                val journal = JournalEntryEntity(
                    timestamp = now,
                    description = "Opening Balance: $stdName",
                    sourceType = SourceType.MANUAL,
                    updatedAt = now
                )
                val legs = if (type == AccountType.LIABILITY) {
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = equityId,
                            amount = roundedBalance,
                            entryType = EntryType.DEBIT,
                            notes = "Opening balance equity debit for liability"
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = accountId,
                            amount = roundedBalance,
                            entryType = EntryType.CREDIT,
                            notes = "Initial opening liability balance"
                        )
                    )
                } else {
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = accountId,
                            amount = roundedBalance,
                            entryType = EntryType.DEBIT,
                            notes = "Initial opening asset balance"
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = equityId,
                            amount = roundedBalance,
                            entryType = EntryType.CREDIT,
                            notes = "Opening balance equity credit"
                        )
                    )
                }
                database.ledgerDao().insertBalancedTransaction(journal, legs)
            }

            accountId
        }
    }

    private suspend fun syncDebtStatusIfLinked(accountId: Long) {
        val debtRecord = database.debtLoanDao().getDebtLoanByAccountId(accountId) ?: return
        if (debtRecord.status == DebtStatus.DEFAULTED) {
            return
        }
        val bal = database.debtLoanDao().getOutstandingBalance(accountId)
        val nextStatus =
            if (abs(bal) <= 0.005) DebtStatus.SETTLED
            else DebtStatus.ACTIVE
        if (nextStatus != debtRecord.status) {
            database.debtLoanDao().updateDebtStatus(debtRecord.id, nextStatus)
        }
    }

    private data class FingerprintPair(
        val current: String,
        val legacy: String
    )

    private fun computeFingerprintPair(
        accountId: Long,
        timestamp: Long,
        amount: Double,
        description: String,
        referenceNo: String?
    ): FingerprintPair = FingerprintPair(
        current = BankStatementParser.computeFingerprint(
            accountId,
            timestamp,
            amount,
            description,
            referenceNo
        ),
        legacy = BankStatementParser.computeLegacyUtcFingerprint(
            accountId,
            timestamp,
            amount,
            description,
            referenceNo
        )
    )

    private fun AccountLedgerDupWindow.recordRowFingerprints(
        signedCents: Long,
        refKey: Pair<String, Long>?,
        rowFp: FingerprintPair,
        rowFingerprint: String,
        timestamp: Long
    ) {
        if (refKey != null) existingRefSignedCents.add(refKey)
        existingCurrentFp.add("$signedCents|${rowFp.current}")
        if (rowFingerprint == rowFp.legacy && rowFingerprint != rowFp.current) {
            existingLegacyFp.add("$signedCents|$rowFingerprint")
        } else {
            existingCurrentFp.add("$signedCents|$rowFingerprint")
        }
        existingLegacyFp.add("$signedCents|${rowFp.legacy}")
        existingSignedCents.getOrPut(signedCents) { ArrayList(2) }.add(timestamp)
    }

    private fun addFingerprintPair(
        currentSet: MutableSet<String>,
        legacySet: MutableSet<String>,
        signedCents: Long,
        accountId: Long,
        timestamp: Long,
        amount: Double,
        description: String,
        referenceNo: String?
    ) {
        val pair = computeFingerprintPair(accountId, timestamp, amount, description, referenceNo)
        currentSet.add("$signedCents|${pair.current}")
        legacySet.add("$signedCents|${pair.legacy}")
    }
}
