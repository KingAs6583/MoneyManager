package com.fidluc.moneymanager.feature.statements

import kotlinx.collections.immutable.toImmutableList

import android.net.Uri
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.dao.SandboxCategoryBreakdownTuple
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
import java.util.concurrent.ConcurrentHashMap

internal data class WizardState(
    val importStep: Int = 1,
    val activeTriageStage: TriageStage = TriageStage.CHARGES,
    val activeSubScreen: SandboxSubScreen = SandboxSubScreen.WIZARD,
    val preferredSandboxTab: SandboxTab? = null,
    val sandboxAccountFilterId: Long? = null,
    val sandboxPageLimit: Int = 60,
    val ledgerTitleMode: StatementSandboxRepository.LedgerTitleMode = StatementSandboxRepository.LedgerTitleMode.CLEAN_CATEGORY_MERCHANT,
    val includeRawInNotesForClassified: Boolean = true,
    val includeRawInNotesForUncategorized: Boolean = true,
    val classificationTarget: SandboxClassificationTarget? = null,
    val readyCategoryFilterId: Long? = null,
    val groupByCleanDescription: Boolean = true,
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
    val groupByCleanDescription: Boolean
)

internal data class SandboxDataStreams(
    val triageRows: List<StagedTransactionEntity>,
    val accountSummaries: List<SandboxAccountSummaryTuple>,
    val rawPagedRows: List<StagedSandboxRowTuple>,
    val readyBreakdown: List<SandboxCategoryBreakdownTuple> = emptyList(),
    val uncategorizedGroups: List<SandboxDescriptionGroup> = emptyList()
)

internal data class CoreSandboxAux(
    val pendingCount: Int,
    val capitalAssets: List<AssetHoldingEntity>,
    val balances: List<AccountBalanceTuple>
)

internal data class TriageSandboxAux(
    val loanSummaries: List<DebtLoanSummaryTuple>,
    val merchantRules: List<MerchantRuleEntity>
)

internal data class SandboxAuxStreams(
    val pendingCount: Int,
    val capitalAssets: List<AssetHoldingEntity>,
    val balances: List<AccountBalanceTuple>,
    val loanSummaries: List<DebtLoanSummaryTuple>,
    val merchantRules: List<MerchantRuleEntity>
)

internal fun buildStatementImportUiState(
    wizard: WizardState,
    accounts: List<AccountEntity>,
    currency: String,
    aux: SandboxAuxStreams,
    stagedData: SandboxDataStreams,
    lastImportedCount: Int?,
    parsingDelegate: StatementParsingDelegate,
    triageDelegate: StatementTriageDelegate,
    rawDescriptionMap: ConcurrentHashMap<String, Pair<String, String?>>
): StatementImportUiState {
    val pendingCount = aux.pendingCount
    val capitalAssets = aux.capitalAssets
    val capitalAssetsById = capitalAssets.associateBy { it.id }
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
    val selectedTargetId = wizard.selectedTargetAccountId ?: assetAccounts.firstOrNull()?.id
    val selectedTargetAcc = assetAccounts.firstOrNull { it.id == selectedTargetId }
    val targetBalance =
        aux.balances.firstOrNull { it.accountId == selectedTargetId }?.currentBalance ?: 0.0
    val transferAssets = accounts.filter {
        it.type == AccountType.ASSET && !it.isInternalSecurityAccount()
    }
    val liabilities = accounts.filter { it.type == AccountType.LIABILITY }

    val livePreview = if (stagedData.triageRows.isNotEmpty()) {
        parsingDelegate.buildPreviewFromStaged(
            stagedData.triageRows,
            capitalAssetsById,
            rawDescriptionMap
        )
    } else {
        wizard.importPreview
    }

    val triageSummary = triageDelegate.buildSummary(
        validRows = if (stagedData.triageRows.isNotEmpty()) livePreview?.validRows.orEmpty() else emptyList(),
        targetAccountName = selectedTargetAcc?.name ?: "Bank",
        expenseCategories = expenseCats,
        incomeCategories = incomeCats,
        formalLoanSummaries = aux.loanSummaries,
        isCreditCardStatement = wizard.columnMapping.statementKind == StatementKind.CREDIT_CARD
    )
    val effectiveTriageStage = if (wizard.activeTriageStage in triageSummary.availableStages) {
        wizard.activeTriageStage
    } else {
        triageSummary.availableStages.firstOrNull() ?: TriageStage.CHARGES
    }

    val scopedSummaries = if (wizard.sandboxAccountFilterId != null) {
        stagedData.accountSummaries.filter { it.accountId == wizard.sandboxAccountFilterId }
    } else {
        stagedData.accountSummaries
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

    return StatementImportUiState(
        importStep = wizard.importStep,
        selectedTargetAccountId = selectedTargetId,
        selectedFallbackCategoryId = wizard.selectedFallbackCategoryId
            ?: expenseCats.firstOrNull()?.id,
        selectedFallbackIncomeCategoryId = wizard.selectedFallbackIncomeCategoryId
            ?: incomeCats.firstOrNull()?.id,
        columnMapping = effectiveMapping,
        sampleRows = wizard.sampleRows.toImmutableList(),
        importPreview = livePreview,
        activeAccounts = assetAccounts.toImmutableList(),
        expenseCategories = expenseCats.toImmutableList(),
        incomeCategories = incomeCats.toImmutableList(),
        assetAccounts = transferAssets.toImmutableList(),
        liabilityAccounts = liabilities.toImmutableList(),
        capitalAssets = capitalAssets.toImmutableList(),
        currencySymbol = currency,
        isLoading = false,
        userMessage = null,
        lastImportedCount = lastImportedCount,
        encryptedFileMessage = wizard.encryptedFileMessage,
        activeBatchId = wizard.activeBatchId,
        selectedFileName = wizard.selectedFileName,
        detectedFileFormat = wizard.detectedFileFormat,
        pendingSandboxCount = pendingCount,
        showUncategorizedOnly = wizard.showUncategorizedOnly,
        searchQuery = wizard.searchQuery,
        activeFilter = wizard.activeFilter,
        advancedOptionsEnabled = wizard.advancedOptionsEnabled,
        isMultiSelectMode = wizard.isMultiSelectMode,
        selectedStagedIds = wizard.selectedStagedIds,
        statementClosingBalanceInput = wizard.statementClosingBalanceInput,
        targetAccountBalance = targetBalance,
        isAllSandboxMode = wizard.isAllSandboxMode,
        isStatementKindOverridden = wizard.isStatementKindOverridden,
        useRawDescriptions = wizard.useRawDescriptions,
        isPasswordPromptVisible = wizard.isPasswordPromptVisible,
        passwordError = wizard.passwordError,
        errorMessage = wizard.errorMessage,
        activeTriageStage = effectiveTriageStage,
        triageSummary = triageSummary,
        formalLoanSummaries = aux.loanSummaries.toImmutableList(),
        merchantRules = aux.merchantRules.toImmutableList(),
        activeSubScreen = wizard.activeSubScreen,
        activeSandboxTab = effectiveSandboxTab,
        sandboxAccountFilterId = wizard.sandboxAccountFilterId,
        sandboxAccountSummaries = stagedData.accountSummaries.toImmutableList(),
        pagedSandboxRows = visiblePagedRows.toImmutableList(),
        sandboxPageLimit = wizard.sandboxPageLimit,
        hasMoreSandboxRows = hasMoreRows,
        ledgerTitleMode = wizard.ledgerTitleMode,
        includeRawInNotesForClassified = wizard.includeRawInNotesForClassified,
        includeRawInNotesForUncategorized = wizard.includeRawInNotesForUncategorized,
        classificationTarget = wizard.classificationTarget,
        readyCategoryBreakdown = stagedData.readyBreakdown.toImmutableList(),
        readyCategoryFilterId = wizard.readyCategoryFilterId,
        groupByCleanDescription = wizard.groupByCleanDescription,
        uncategorizedGroups = stagedData.uncategorizedGroups.toImmutableList()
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
    val grouped = LinkedHashMap<String, MutableList<StagedSandboxRowTuple>>()
    for (row in rows) {
        val pattern = com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
            .extractMerchantPattern(row.description)
            .ifBlank { row.description.trim().lowercase(java.util.Locale.ROOT).take(32) }
        grouped.getOrPut(pattern) { ArrayList(4) }.add(row)
    }
    return grouped.entries.map { (pattern, list) ->
        var debitSum = 0.0
        var creditSum = 0.0
        var expCount = 0
        var dupCount = 0
        val ids = ArrayList<Long>(list.size)
        for (r in list) {
            debitSum += r.debitAmount
            creditSum += r.creditAmount
            if (r.debitAmount > 0.0 || r.creditAmount == 0.0) expCount++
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
            isMajorityExpense = expCount * 2 >= list.size,
            stagedIds = ids.toImmutableList(),
            rows = list.toImmutableList()
        )
    }.sortedWith(
        compareByDescending<SandboxDescriptionGroup> { it.rowCount }
            .thenByDescending { it.totalDebit + it.totalCredit }
    )
}
