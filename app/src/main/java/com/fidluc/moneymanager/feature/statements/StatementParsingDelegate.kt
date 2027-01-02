package com.fidluc.moneymanager.feature.statements

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import kotlinx.coroutines.CancellationException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal sealed interface StatementInspectResult {
    data class Success(
        val displayName: String,
        val formatLabel: String,
        val sampleRows: List<List<String>>,
        val effectiveMapping: StatementColumnMapping,
        val autoTargetAccountId: Long?
    ) : StatementInspectResult

    data object EmptyTable : StatementInspectResult
}

internal sealed interface StatementStageResult {
    data class Success(
        val batchId: Long,
        val preview: StatementImportPreview,
        val hasTriageItems: Boolean
    ) : StatementStageResult

    data object EmptyRows : StatementStageResult
}

/**
 * Stateless helper encapsulating streaming statement file inspection, sheet switching,
 * auto-categorization, and sandbox staging for [StatementImportViewModel].
 */
internal interface StatementParserGateway {
    fun resolveDisplayName(uri: Uri): String
    fun inspectFile(
        uri: Uri,
        password: String?,
        activeAccounts: List<AccountEntity>,
        selectedTargetAccountId: Long?,
        isStatementKindOverridden: Boolean,
        currentKind: StatementKind
    ): StatementInspectResult

    fun detectSheet(
        uri: Uri,
        sheetIndex: Int
    ): Pair<StatementColumnMapping, List<List<String>>>

    suspend fun parseAndStage(
        uri: Uri,
        wizard: StatementWizardUiState,
        aux: StatementTriageAuxUiState,
        pdfPassword: String?,
        rawDescriptionMap: ConcurrentHashMap<String, Pair<String, String?>>
    ): StatementStageResult
}

internal class StatementParsingDelegate(
    private val appContext: Context,
    private val sandboxRepository: StatementSandboxRepository
) : StatementParserGateway {

    fun buildPreviewFromStaged(
        staged: List<StagedTransactionEntity>,
        capitalAssetsById: Map<Long, AssetHoldingEntity>,
        rawDescriptionMap: ConcurrentHashMap<String, Pair<String, String?>>
    ): StatementImportPreview {
        var totalInflow = 0.0
        var totalOutflow = 0.0
        var dupCount = 0
        var selectedCount = 0
        val mapped = staged.map { row ->
            val isDup = row.duplicateStatus != StagedDuplicateStatus.NONE
            if (isDup) dupCount++
            if (row.isSelectedForMove) {
                selectedCount++
                if (row.creditAmount > 0.0) totalInflow += row.creditAmount
                if (row.debitAmount > 0.0) totalOutflow += row.debitAmount
            }
            com.fidluc.moneymanager.core.data.portability.ParsedStatementRow(
                timestamp = row.timestamp,
                formattedDate = DateUtils.formatDate(row.timestamp, "dd MMM yyyy", Locale.US),
                description = row.description,
                debitAmount = row.debitAmount,
                creditAmount = row.creditAmount,
                balance = row.balance,
                isDuplicate = isDup,
                fingerprint = row.fingerprint,
                suggestedCategoryId = row.suggestedCategoryId,
                suggestedCategoryName = row.suggestedCategoryName.ifBlank { "Uncategorized" },
                isIncluded = row.isSelectedForMove,
                duplicateStatus = row.duplicateStatus,
                matchedDescription = row.matchedDescription,
                stagedId = row.id,
                rawDescription = row.rawDescription
                    ?: rawDescriptionMap[row.fingerprint]?.first
                    ?: row.description,
                extractedReference = row.extractedReference
                    ?: rawDescriptionMap[row.fingerprint]?.second,
                extractedMerchant = row.extractedMerchant,
                paymentRail = row.paymentRail,
                matchSource = row.matchSource,
                narrationQuality = row.narrationQuality,
                linkedAssetId = row.linkedAssetId,
                linkedAssetName = row.linkedAssetId?.let { capitalAssetsById[it]?.assetName }
                    .orEmpty(),
                triageBucket = row.triageBucket,
                splitLoanPrincipal = row.splitLoanPrincipal
            )
        }
        return StatementImportPreview(
            totalRows = staged.size,
            validRows = mapped,
            totalInflow = totalInflow,
            totalOutflow = totalOutflow,
            duplicateCount = dupCount,
            newRowsCount = selectedCount
        )
    }

    suspend fun commitToLedger(
        batchId: Long?,
        isAllSandbox: Boolean,
        targetAccountId: Long,
        fallbackCategoryId: Long?,
        preview: StatementImportPreview?,
        onlyCategorized: Boolean,
        onlyUncategorized: Boolean = false,
        useRawDescriptions: Boolean,
        rawDescriptionMap: ConcurrentHashMap<String, Pair<String, String?>>,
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
    ): Int {
        return if (batchId != null || isAllSandbox) {
            sandboxRepository.bulkMoveStagedToLedger(
                batchId = batchId,
                targetAccountId = targetAccountId,
                fallbackExpenseId = 0L,
                fallbackIncomeId = 0L,
                onlyCategorized = onlyCategorized,
                onlyUncategorized = onlyUncategorized,
                useRawDescriptions = useRawDescriptions,
                rawDetailsByFingerprint = rawDescriptionMap.toMap(),
                accountIdFilter = accountIdFilter,
                titleMode = titleMode,
                includeRawInNotesForClassified = includeRawInNotesForClassified,
                includeRawInNotesForUncategorized = includeRawInNotesForUncategorized,
                onSkippedMissingAccount = onSkippedMissingAccount,
                onSkippedZeroAmount = onSkippedZeroAmount,
                onSkippedFilteredOut = onSkippedFilteredOut,
                startTimestamp = startTimestamp,
                endTimestamp = endTimestamp,
                selectedStagedIds = selectedStagedIds
            )
        } else if (preview != null) {
            val (defaultUncatExpenseId, _) = sandboxRepository.ensureUncategorizedCategoryIds()
            val hasExplicitSelection = !selectedStagedIds.isNullOrEmpty()
            sandboxRepository.importStatementTransactions(
                targetAccountId = targetAccountId,
                fallbackCategoryId = fallbackCategoryId ?: defaultUncatExpenseId,
                rows = preview.validRows.filter { row ->
                    val matchesSelection =
                        !hasExplicitSelection || row.stagedId in selectedStagedIds
                    val matchesMode = when {
                        onlyCategorized -> row.suggestedCategoryId != null
                        onlyUncategorized -> row.suggestedCategoryId == null
                        else -> true
                    }
                    matchesSelection && matchesMode
                }
            )
        } else {
            0
        }
    }

    override fun resolveDisplayName(uri: Uri): String {
        return try {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) cursor.getString(idx) else null
            } ?: uri.lastPathSegment ?: "statement"
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            uri.lastPathSegment ?: "statement"
        }
    }

    override fun inspectFile(
        uri: Uri,
        password: String?,
        activeAccounts: List<AccountEntity>,
        selectedTargetAccountId: Long?,
        isStatementKindOverridden: Boolean,
        currentKind: StatementKind
    ): StatementInspectResult {
        val displayName = resolveDisplayName(uri)
        val (mapping, sampleRows) = BankStatementParser.detectHeaderMapping(
            openStream = {
                appContext.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to open selected file")
            },
            password = password
        )
        if (sampleRows.isEmpty()) return StatementInspectResult.EmptyTable

        val formatLabel = when {
            mapping.detectedFormat.equals("PDF", ignoreCase = true) -> "PDF"
            mapping.detectedFormat.equals(
                "EXCEL",
                ignoreCase = true
            ) || mapping.sheetNames.isNotEmpty() -> "Excel"

            displayName.endsWith(".pdf", ignoreCase = true) -> "PDF"
            displayName.endsWith(".xls", ignoreCase = true) ||
                    displayName.endsWith(".xlsx", ignoreCase = true) -> "Excel"

            else -> "CSV"
        }
        val currentTarget = activeAccounts.firstOrNull { it.id == selectedTargetAccountId }
        val effectiveKind = when {
            isStatementKindOverridden -> currentKind
            mapping.statementKind == StatementKind.CREDIT_CARD -> StatementKind.CREDIT_CARD
            currentTarget?.subType == AccountSubType.CREDIT_CARD -> StatementKind.CREDIT_CARD
            else -> mapping.statementKind
        }
        val autoTargetId = if (
            effectiveKind == StatementKind.CREDIT_CARD &&
            currentTarget?.subType != AccountSubType.CREDIT_CARD
        ) {
            activeAccounts.firstOrNull { it.subType == AccountSubType.CREDIT_CARD }?.id
                ?: selectedTargetAccountId
        } else {
            selectedTargetAccountId
        }
        return StatementInspectResult.Success(
            displayName = displayName,
            formatLabel = formatLabel,
            sampleRows = sampleRows,
            effectiveMapping = mapping.copy(statementKind = effectiveKind),
            autoTargetAccountId = autoTargetId
        )
    }

    override fun detectSheet(
        uri: Uri,
        sheetIndex: Int
    ): Pair<StatementColumnMapping, List<List<String>>> = BankStatementParser.detectHeaderMapping(
        openStream = {
            appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open selected file")
        },
        preferredSheetIndex = sheetIndex
    )

    override suspend fun parseAndStage(
        uri: Uri,
        wizard: StatementWizardUiState,
        aux: StatementTriageAuxUiState,
        pdfPassword: String?,
        rawDescriptionMap: ConcurrentHashMap<String, Pair<String, String?>>
    ): StatementStageResult {
        val targetAccId = requireNotNull(wizard.selectedTargetAccountId) {
            "Please select a target account before importing."
        }
        val learnedRules = sandboxRepository.getMerchantRules()
        val historyMap = sandboxRepository.loadLedgerHistoryMap()

        val rawPreview = BankStatementParser.parseStatementSource(
            openStream = {
                appContext.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to open selected file")
            },
            mapping = wizard.columnMapping,
            targetAccountId = targetAccId,
            existingFingerprints = emptySet(),
            password = pdfPassword
        )

        val isCreditCard = wizard.columnMapping.statementKind == StatementKind.CREDIT_CARD
        val preview = StatementCategoryMatcher.applyAutoCategorization(
            preview = rawPreview,
            expenseCategories = aux.expenseCategories,
            incomeCategories = aux.incomeCategories,
            fallbackExpenseId = wizard.selectedFallbackCategoryId ?: 0L,
            fallbackIncomeId = wizard.selectedFallbackIncomeCategoryId ?: 0L,
            learnedRules = learnedRules,
            allowUnrecognizedNull = true,
            isCreditCard = isCreditCard,
            primaryBankAccount = aux.assetAccounts.firstOrNull { it.subType == AccountSubType.BANK },
            formalLoans = aux.liabilityAccounts.filter { it.subType == AccountSubType.LOAN },
            brokerageAccounts = aux.assetAccounts.filter { it.subType == AccountSubType.BROKERAGE },
            primaryCashAccount = aux.assetAccounts.firstOrNull { it.subType == AccountSubType.CASH },
            allTransferAccounts = aux.assetAccounts + aux.liabilityAccounts,
            historyMap = historyMap
        )

        if (preview.validRows.isEmpty()) return StatementStageResult.EmptyRows

        if (sandboxRepository.getPendingCount() == 0) {
            rawDescriptionMap.clear()
        }
        preview.validRows.forEach { row ->
            rawDescriptionMap[row.fingerprint] = row.rawDescription to row.extractedReference
        }

        val minTs = preview.validRows.minOf { it.timestamp }
        val maxTs = preview.validRows.maxOf { it.timestamp }
        val existingCandidates = sandboxRepository.getExistingLedgerCandidates(
            accountId = targetAccId,
            minTimestamp = minTs,
            maxTimestamp = maxTs
        )

        val fileName = resolveDisplayName(uri)
        val batchId = sandboxRepository.stageStatementRows(
            targetAccountId = targetAccId,
            fileName = fileName,
            rows = preview.validRows,
            existingCandidates = existingCandidates,
            isCreditCard = isCreditCard,
            sourceFormat = wizard.columnMapping.detectedFormat.ifBlank { "CSV" }
        )
        val hasTriage = sandboxRepository.hasTriageItemsInBatch(batchId)
        return StatementStageResult.Success(
            batchId = batchId,
            preview = preview,
            hasTriageItems = hasTriage
        )
    }
}
