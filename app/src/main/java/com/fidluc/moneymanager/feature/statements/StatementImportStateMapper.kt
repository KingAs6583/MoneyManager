package com.fidluc.moneymanager.feature.statements

import android.net.Uri
import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import java.util.concurrent.ConcurrentHashMap

@Immutable
internal data class WizardState(
    val importStep: Int = 1,
    val activeTriageStage: TriageStage = TriageStage.CHARGES,
    val activeSubScreen: SandboxSubScreen = SandboxSubScreen.WIZARD,
    val preferredSandboxTab: SandboxTab? = null,
    val sandboxAccountFilterId: Long? = null,
    val sandboxPageLimit: Int = 60,
    val ledgerTitleMode: StatementSandboxRepository.LedgerTitleMode = StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY,
    val includeRawInNotesForClassified: Boolean = true,
    val includeRawInNotesForUncategorized: Boolean = true,
    val classificationTarget: SandboxClassificationTarget? = null,
    val editingRule: MerchantRuleEntity? = null,
    val readyCategoryFilterId: Long? = null,
    val groupByCleanDescription: Boolean = true,
    val dateRangeStartMillis: Long? = null,
    val dateRangeEndMillis: Long? = null,
    val selectedFileUri: Uri? = null,
    val selectedTargetAccountId: Long? = null,
    val selectedFallbackCategoryId: Long? = null,
    val selectedFallbackIncomeCategoryId: Long? = null,
    val columnMapping: StatementColumnMapping = StatementColumnMapping(),
    val sampleRows: List<List<String>> = emptyList(),
    val importPreview: StatementImportPreview? = null,
    val encryptedFileMessage: String? = null,
    val activeBatchId: Long? = null,
    val selectedFileName: String = "",
    val detectedFileFormat: String = "",
    val showUncategorizedOnly: Boolean = false,
    val isAllSandboxMode: Boolean = false,
    val isStatementKindOverridden: Boolean = false,
    val useRawDescriptions: Boolean = false,
    val searchQuery: String = "",
    val activeFilter: SandboxRowFilter = SandboxRowFilter.ALL,
    val advancedOptionsEnabled: Boolean = false,
    val showImportOptions: Boolean = false,
    val isMultiSelectMode: Boolean = false,
    val selectedStagedIds: Set<Long> = emptySet(),
    val statementClosingBalanceInput: String = "",
    val pdfPassword: String? = null,
    val isPasswordPromptVisible: Boolean = false,
    val passwordError: String? = null,
    val errorMessage: String? = null
)

internal data class StagedQueryKey(
    val batchId: Long?,
    val isAllSandbox: Boolean
)

internal data class SandboxPageQueryKey(
    val batchId: Long?,
    val isAllSandbox: Boolean,
    val accountFilterId: Long?,
    val categoryIdFilter: Long?,
    val tabMode: Int,
    val filterMode: Int,
    val searchQuery: String,
    val fetchLimit: Int,
    val groupByCleanDescription: Boolean,
    val startTimestamp: Long? = null,
    val endTimestamp: Long? = null
)

internal data class ResolvedLivePreview(
    val hasTriageRows: Boolean,
    val preview: StatementImportPreview?
)

internal data class SandboxDataStreams(
    val livePreview: ResolvedLivePreview,
    val accountSummaries: List<SandboxAccountSummaryTuple>,
    val scopedAccountSummaries: List<SandboxAccountSummaryTuple> = accountSummaries,
    val rawPagedRows: List<StagedSandboxRowTuple>
)

internal data class TriageWizardSlice(
    val activeTriageStage: TriageStage,
    val selectedTargetAccountId: Long?,
    val statementKind: StatementKind
)

internal data class SandboxAuxStreams(
    val capitalAssets: List<AssetHoldingEntity>,
    val loanSummaries: List<DebtLoanSummaryTuple>,
    val merchantRules: List<MerchantRuleEntity>
)

internal fun buildTriageAuxUiState(
    accounts: List<AccountEntity>,
    capitalAssets: List<AssetHoldingEntity>,
    loanSummaries: List<DebtLoanSummaryTuple>,
    merchantRules: List<MerchantRuleEntity>
): StatementTriageAuxUiState {
    val expenseCats = accounts.filter { it.type == AccountType.EXPENSE }
    val incomeCats = accounts.filter { it.type == AccountType.INCOME }
    val eligibleSubTypes = setOf(
        AccountSubType.BANK,
        AccountSubType.CASH,
        AccountSubType.CREDIT_CARD,
        AccountSubType.BROKERAGE
    )
    val assetAccounts = accounts.filter {
        it.subType in eligibleSubTypes && !it.isInternalSecurityAccount()
    }
    val transferAssets = accounts.filter {
        it.type == AccountType.ASSET && !it.isInternalSecurityAccount()
    }
    val liabilities = accounts.filter { it.type == AccountType.LIABILITY }

    return StatementTriageAuxUiState(
        activeAccounts = assetAccounts.toImmutableList(),
        expenseCategories = expenseCats.toImmutableList(),
        incomeCategories = incomeCats.toImmutableList(),
        assetAccounts = transferAssets.toImmutableList(),
        liabilityAccounts = liabilities.toImmutableList(),
        capitalAssets = capitalAssets.toImmutableList(),
        formalLoanSummaries = loanSummaries.toImmutableList(),
        merchantRules = merchantRules.toImmutableList()
    )
}

internal fun buildWizardUiState(
    wizard: WizardState,
    aux: StatementTriageAuxUiState,
    balances: List<AccountBalanceTuple>,
    currency: String,
    lastImportedCount: Int?
): StatementWizardUiState {
    val selectedTargetId = wizard.selectedTargetAccountId
    val selectedTargetAcc = aux.activeAccounts.firstOrNull { it.id == selectedTargetId }
    val balanceAccountId = wizard.sandboxAccountFilterId ?: selectedTargetId
    val targetBalance =
        balances.firstOrNull { it.accountId == balanceAccountId }?.currentBalance ?: 0.0

    val effectiveMapping = if (
        wizard.importStep == 1 &&
        !wizard.isStatementKindOverridden &&
        selectedTargetAcc != null
    ) {
        val autoKind = if (selectedTargetAcc.subType == AccountSubType.CREDIT_CARD) {
            StatementKind.CREDIT_CARD
        } else {
            StatementKind.BANK
        }
        if (wizard.columnMapping.statementKind != autoKind) {
            wizard.columnMapping.copy(statementKind = autoKind)
        } else {
            wizard.columnMapping
        }
    } else {
        wizard.columnMapping
    }

    return StatementWizardUiState(
        importStep = wizard.importStep,
        selectedTargetAccountId = selectedTargetId,
        selectedFallbackCategoryId = wizard.selectedFallbackCategoryId
            ?: aux.expenseCategories.firstOrNull()?.id,
        selectedFallbackIncomeCategoryId = wizard.selectedFallbackIncomeCategoryId
            ?: aux.incomeCategories.firstOrNull()?.id,
        columnMapping = effectiveMapping,
        sampleRows = wizard.sampleRows.map { it.toImmutableList() }.toImmutableList(),
        importPreview = wizard.importPreview,
        currencySymbol = currency,
        isLoading = false,
        userMessage = null,
        lastImportedCount = lastImportedCount,
        encryptedFileMessage = wizard.encryptedFileMessage,
        activeBatchId = wizard.activeBatchId,
        selectedFileName = wizard.selectedFileName,
        selectedFileUri = wizard.selectedFileUri,
        detectedFileFormat = wizard.detectedFileFormat,
        showUncategorizedOnly = wizard.showUncategorizedOnly,
        searchQuery = wizard.searchQuery,
        activeFilter = wizard.activeFilter,
        advancedOptionsEnabled = wizard.advancedOptionsEnabled,
        showImportOptions = wizard.showImportOptions,
        isMultiSelectMode = wizard.selectedStagedIds.isNotEmpty(),
        selectedStagedIds = wizard.selectedStagedIds.toImmutableSet(),
        statementClosingBalanceInput = wizard.statementClosingBalanceInput,
        targetAccountBalance = targetBalance,
        isAllSandboxMode = wizard.isAllSandboxMode,
        isStatementKindOverridden = wizard.isStatementKindOverridden,
        useRawDescriptions = wizard.useRawDescriptions,
        isPasswordPromptVisible = wizard.isPasswordPromptVisible,
        passwordError = wizard.passwordError,
        errorMessage = wizard.errorMessage,
        activeSubScreen = wizard.activeSubScreen,
        sandboxPageLimit = wizard.sandboxPageLimit,
        ledgerTitleMode = wizard.ledgerTitleMode,
        includeRawInNotesForClassified = wizard.includeRawInNotesForClassified,
        includeRawInNotesForUncategorized = wizard.includeRawInNotesForUncategorized,
        classificationTarget = wizard.classificationTarget,
        editingRule = wizard.editingRule,
        readyCategoryFilterId = wizard.readyCategoryFilterId,
        groupByCleanDescription = wizard.groupByCleanDescription,
        dateRangeStartMillis = wizard.dateRangeStartMillis,
        dateRangeEndMillis = wizard.dateRangeEndMillis
    )
}

internal fun resolveLivePreview(
    triageRows: List<StagedTransactionEntity>,
    capitalAssets: List<AssetHoldingEntity>,
    fallbackPreview: StatementImportPreview?,
    parsingDelegate: StatementParsingDelegate,
    rawDescriptionMap: ConcurrentHashMap<String, Pair<String, String?>>
): ResolvedLivePreview {
    if (triageRows.isEmpty()) {
        return ResolvedLivePreview(hasTriageRows = false, preview = fallbackPreview)
    }
    val capitalAssetsById = capitalAssets.associateBy { it.id }
    val preview = parsingDelegate.buildPreviewFromStaged(
        triageRows,
        capitalAssetsById,
        rawDescriptionMap
    )
    return ResolvedLivePreview(hasTriageRows = true, preview = preview)
}

internal fun buildTriageUiState(
    livePreview: ResolvedLivePreview,
    aux: StatementTriageAuxUiState,
    slice: TriageWizardSlice,
    triageDelegate: StatementTriageDelegate
): StatementTriageUiState {
    val selectedTargetAcc =
        aux.activeAccounts.firstOrNull { it.id == slice.selectedTargetAccountId }
    val triageSummary = triageDelegate.buildSummary(
        validRows = if (livePreview.hasTriageRows) livePreview.preview?.validRows.orEmpty() else emptyList(),
        targetAccountName = selectedTargetAcc?.name ?: "Bank",
        expenseCategories = aux.expenseCategories,
        incomeCategories = aux.incomeCategories,
        formalLoanSummaries = aux.formalLoanSummaries,
        isCreditCardStatement = slice.statementKind == StatementKind.CREDIT_CARD
    )
    val effectiveTriageStage = if (slice.activeTriageStage in triageSummary.availableStages) {
        slice.activeTriageStage
    } else {
        triageSummary.availableStages.firstOrNull() ?: TriageStage.CHARGES
    }
    return StatementTriageUiState(
        activeTriageStage = effectiveTriageStage,
        triageSummary = triageSummary
    )
}

internal fun buildSandboxPreviewUiState(
    wizard: WizardState,
    pendingCount: Int,
    stagedData: SandboxDataStreams
): StatementSandboxPreviewUiState {
    val livePreview = stagedData.livePreview.preview

    val scopedSummaries = if (wizard.sandboxAccountFilterId != null) {
        stagedData.scopedAccountSummaries.filter { it.accountId == wizard.sandboxAccountFilterId }
    } else {
        stagedData.scopedAccountSummaries
    }
    val readyTotalForScope = scopedSummaries.sumOf { it.readyCount }
    val effectiveSandboxTab = wizard.preferredSandboxTab ?: if (readyTotalForScope > 0) {
        SandboxTab.READY_PREVIEW
    } else {
        SandboxTab.UNCATEGORIZED
    }
    val hasMoreRows = stagedData.rawPagedRows.size > wizard.sandboxPageLimit
    val visiblePagedRows = if (hasMoreRows) {
        stagedData.rawPagedRows.take(wizard.sandboxPageLimit)
    } else {
        stagedData.rawPagedRows
    }

    return StatementSandboxPreviewUiState(
        pendingSandboxCount = pendingCount,
        activeSandboxTab = effectiveSandboxTab,
        sandboxAccountFilterId = wizard.sandboxAccountFilterId,
        sandboxAccountSummaries = stagedData.accountSummaries.toImmutableList(),
        scopedSandboxAccountSummaries = stagedData.scopedAccountSummaries.toImmutableList(),
        pagedSandboxRows = visiblePagedRows.toImmutableList(),
        hasMoreSandboxRows = hasMoreRows,
        livePreview = livePreview
    )
}

internal data class ReadyBreakdownKey(
    val batchId: Long?,
    val accountFilterId: Long?,
    val isAllSandbox: Boolean
)

internal fun buildSandboxDescriptionGroups(
    rows: List<StagedSandboxRowTuple>
): List<SandboxDescriptionGroup> {
    if (rows.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<Pair<String, Boolean>, MutableList<StagedSandboxRowTuple>>()
    for (row in rows) {
        val pattern = com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
            .extractMerchantPattern(row.description)
            .ifBlank { row.description.trim().lowercase(java.util.Locale.ROOT).take(32) }
        val isExpense = row.debitAmount > 0.0 || row.creditAmount == 0.0
        grouped.getOrPut(pattern to isExpense) { ArrayList(4) }.add(row)
    }
    return grouped.entries.map { (keyPair, list) ->
        val (pattern, isExpense) = keyPair
        var debitSum = 0.0
        var creditSum = 0.0
        var dupCount = 0
        val ids = ArrayList<Long>(list.size)
        for (r in list) {
            debitSum += r.debitAmount
            creditSum += r.creditAmount
            if (r.duplicateStatus != StagedDuplicateStatus.NONE) dupCount++
            ids.add(r.id)
        }
        val displayTitle = pattern.split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(java.util.Locale.ROOT) else ch.toString()
                }
            }
            .ifBlank { list.first().description.take(28) }
        SandboxDescriptionGroup(
            patternKey = pattern,
            displayTitle = displayTitle,
            rowCount = list.size,
            dupCount = dupCount,
            totalDebit = debitSum,
            totalCredit = creditSum,
            isMajorityExpense = isExpense,
            stagedIds = ids.toImmutableList(),
            rows = list.toImmutableList()
        )
    }.sortedWith(
        compareByDescending<SandboxDescriptionGroup> { it.rowCount }
            .thenByDescending { it.totalDebit + it.totalCredit }
    )
}
