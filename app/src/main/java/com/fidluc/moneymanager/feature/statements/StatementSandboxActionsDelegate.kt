package com.fidluc.moneymanager.feature.statements

import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Delegate handling Sandbox row classification, learned rules, duplicate cleanup,
 * inline category/account creation, and atomic ledger commit for [StatementImportViewModel].
 */
internal class StatementSandboxActionsDelegate(
    private val scope: CoroutineScope,
    private val sandboxRepository: StatementSandboxRepository,
    private val accountRepository: AccountRepository,
    private val parsingDelegate: StatementParsingDelegate,
    private val triageDelegate: StatementTriageDelegate,
    private val wizardState: MutableStateFlow<WizardState>,
    private val subScreenState: MutableStateFlow<SandboxSubScreenState>,
    private val isLoading: MutableStateFlow<Boolean>,
    private val lastImportedCount: MutableStateFlow<Int?>,
    private val userMessage: Channel<String>,
    private val rawDescriptionMap: ConcurrentHashMap<String, Pair<String, String?>>,
    private val wizardStateProvider: () -> StatementWizardUiState,
    private val previewStateProvider: () -> StatementSandboxPreviewUiState,
    private val accountSummariesProvider: () -> ImmutableList<SandboxAccountSummaryTuple>,
    private val triageSummaryProvider: () -> TriageStageSummary,
    private val auxStateProvider: () -> StatementTriageAuxUiState
) {

    private inline fun runSandboxAction(
        fallbackError: String,
        block: () -> Unit
    ) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            userMessage.trySend(e.message ?: fallbackError)
        }
    }

    private fun effectiveSandboxBatchId(): Long? {
        val w = wizardState.value
        return if (w.isAllSandboxMode || w.sandboxAccountFilterId != null) null else w.activeBatchId
    }

    fun applyClassification(
        stagedIds: List<Long>,
        categoryId: Long?,
        categoryName: String,
        linkedAssetId: Long? = null,
        keywordPattern: String? = null,
        applyToAllMatching: Boolean = false,
        saveRule: Boolean = false,
        isExpense: Boolean = true,
        splitLoanPrincipal: Boolean = false,
        customTitle: String? = null,
        updateCustomTitle: Boolean = false,
        includeRawInNotes: Boolean = true,
        updateIncludeRaw: Boolean = false
    ) {
        val needle = keywordPattern?.trim()?.lowercase().orEmpty()
        val batchScope =
            if (wizardState.value.isAllSandboxMode || wizardState.value.sandboxAccountFilterId != null) {
                null
            } else {
                wizardState.value.activeBatchId
            }
        val accountScope = wizardState.value.sandboxAccountFilterId
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        scope.launch {
            try {
                runSandboxAction("Failed to apply classification") {
                    val matchingAllIds = if (applyToAllMatching && needle.isNotEmpty()) {
                        sandboxRepository.getPendingIdsMatchingKeyword(
                            batchId = batchScope,
                            accountIdFilter = accountScope,
                            keyword = needle,
                            isDebit = isExpense
                        )
                    } else {
                        emptyList()
                    }
                    val targetIds = (stagedIds + matchingAllIds).distinct().filter { it > 0L }
                    if (targetIds.isEmpty()) return@runSandboxAction
                    sandboxRepository.overrideBatchClassification(
                        stagedIds = targetIds,
                        categoryId = categoryId,
                        categoryName = categoryName,
                        linkedAssetId = linkedAssetId,
                        keywordPattern = keywordPattern,
                        saveRule = saveRule && categoryId != null,
                        isExpense = isExpense,
                        triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                        splitLoanPrincipal = splitLoanPrincipal,
                        customTitle = customTitle,
                        updateCustomTitle = updateCustomTitle,
                        includeRawInNotes = includeRawInNotes,
                        updateIncludeRaw = updateIncludeRaw
                    )
                    if (applyToAllMatching && saveRule && categoryId != null && needle.isNotEmpty()) {
                        val auxState = auxStateProvider()
                        sandboxRepository.rerunAutoMatch(
                            batchId = batchScope,
                            expenseCategories = auxState.expenseCategories,
                            incomeCategories = auxState.incomeCategories,
                            formalLoans = auxState.liabilityAccounts.filter { it.subType == AccountSubType.LOAN },
                            brokerageAccounts = auxState.assetAccounts.filter { it.subType == AccountSubType.BROKERAGE },
                            primaryBankAccount = auxState.assetAccounts.firstOrNull { it.subType == AccountSubType.BANK },
                            primaryCashAccount = auxState.assetAccounts.firstOrNull { it.subType == AccountSubType.CASH },
                            allTransferAccounts = auxState.assetAccounts + auxState.liabilityAccounts,
                            overrideWithLearnedRules = true,
                            accountIdFilter = accountScope
                        )
                    }
                    wizardState.update {
                        it.copy(
                            isMultiSelectMode = false,
                            selectedStagedIds = emptySet()
                        )
                    }
                    subScreenState.update {
                        it.copy(
                            activeSubScreen = SandboxSubScreen.WIZARD,
                            classificationTarget = null
                        )
                    }
                    userMessage.trySend("Updated ${targetIds.size} item(s) -> $categoryName")
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun unclassifyStagedRows(stagedIds: List<Long>) {
        val validIds = stagedIds.filter { it > 0L }
        if (validIds.isEmpty()) return
        scope.launch {
            runSandboxAction("Failed to move items to Uncategorized") {
                sandboxRepository.unclassifyStagedRows(validIds)
                wizardState.update { state ->
                    val remaining = state.selectedStagedIds - validIds.toSet()
                    state.copy(
                        selectedStagedIds = remaining,
                        isMultiSelectMode = remaining.isNotEmpty() && state.isMultiSelectMode
                    )
                }
                subScreenState.update {
                    it.copy(
                        activeSubScreen = SandboxSubScreen.WIZARD,
                        classificationTarget = null
                    )
                }
                userMessage.trySend("Moved ${validIds.size} item(s) back to Uncategorized")
            }
        }
    }

    fun capitalizeStagedRowAsAsset(
        stagedId: Long,
        assetName: String,
        purchaseDate: Long
    ) {
        if (stagedId <= 0L || assetName.isBlank()) return
        scope.launch {
            runSandboxAction("Failed to mark row for Asset Capitalization") {
                sandboxRepository.markRowAsCapitalizeAsset(
                    stagedId = stagedId,
                    assetName = assetName,
                    purchaseDate = purchaseDate
                )
                subScreenState.update {
                    it.copy(
                        activeSubScreen = SandboxSubScreen.WIZARD,
                        classificationTarget = null
                    )
                }
                userMessage.trySend("Marked for Asset Capitalization: ${assetName.trim()}")
            }
        }
    }

    fun discardStagedRows(stagedIds: List<Long>) {
        val validIds = stagedIds.filter { it > 0L }
        if (validIds.isEmpty()) return
        scope.launch {
            runSandboxAction("Failed to ignore staged rows") {
                sandboxRepository.discardStagedRows(validIds)
                wizardState.update { state ->
                    val remaining = state.selectedStagedIds - validIds.toSet()
                    state.copy(
                        selectedStagedIds = remaining,
                        isMultiSelectMode = remaining.isNotEmpty() && state.isMultiSelectMode
                    )
                }
                subScreenState.update {
                    it.copy(
                        activeSubScreen = SandboxSubScreen.WIZARD,
                        classificationTarget = null
                    )
                }
                userMessage.trySend("Ignored ${validIds.size} row(s) from Sandbox")
            }
        }
    }

    fun rerunAutoMatch(overrideWithLearnedRules: Boolean = false) {
        val state = auxStateProvider()
        val accountScope = wizardState.value.sandboxAccountFilterId
        val batchId = if (wizardState.value.isAllSandboxMode || accountScope != null) {
            null
        } else {
            wizardState.value.activeBatchId
        }
        scope.launch {
            runSandboxAction("Failed to auto-match items") {
                val matched = sandboxRepository.rerunAutoMatch(
                    batchId = batchId,
                    expenseCategories = state.expenseCategories,
                    incomeCategories = state.incomeCategories,
                    formalLoans = state.liabilityAccounts.filter { it.subType == AccountSubType.LOAN },
                    brokerageAccounts = state.assetAccounts.filter { it.subType == AccountSubType.BROKERAGE },
                    primaryBankAccount = state.assetAccounts.firstOrNull { it.subType == AccountSubType.BANK },
                    primaryCashAccount = state.assetAccounts.firstOrNull { it.subType == AccountSubType.CASH },
                    allTransferAccounts = state.assetAccounts + state.liabilityAccounts,
                    overrideWithLearnedRules = overrideWithLearnedRules,
                    accountIdFilter = accountScope
                )
                userMessage.trySend(
                    if (matched > 0) "Auto-matched $matched item(s)"
                    else "No additional items matched existing rules"
                )
            }
        }
    }

    fun recheckSandboxDuplicates() {
        val batchId = effectiveSandboxBatchId()
        scope.launch {
            runSandboxAction("Failed to recheck duplicates") {
                val dupsFound = sandboxRepository.recheckPendingDuplicates(batchId)
                userMessage.trySend(
                    if (dupsFound > 0) "Flagged $dupsFound potential or exact duplicate(s) by date & amount."
                    else "No calendar-date + amount duplicates found."
                )
            }
        }
    }

    fun saveAndApplyCustomRule(
        pattern: String,
        categoryId: Long,
        isExpense: Boolean,
        applyToBothDirections: Boolean = false,
        reapplyToSandbox: Boolean = true,
        returnToRulesManager: Boolean = false
    ) {
        val state = auxStateProvider()
        val accountScope = wizardState.value.sandboxAccountFilterId
        val batchId = if (wizardState.value.isAllSandboxMode || accountScope != null) {
            null
        } else {
            wizardState.value.activeBatchId
        }
        val originSessionId = subScreenState.value.ruleEditorSessionId
        scope.launch {
            runSandboxAction("Failed to save merchant rule") {
                sandboxRepository.saveCustomMerchantRule(
                    pattern = pattern,
                    categoryId = categoryId,
                    isExpense = isExpense,
                    applyToBothDirections = applyToBothDirections
                )
                val matched = if (reapplyToSandbox) {
                    sandboxRepository.rerunAutoMatch(
                        batchId = batchId,
                        expenseCategories = state.expenseCategories,
                        incomeCategories = state.incomeCategories,
                        formalLoans = state.liabilityAccounts.filter { it.subType == AccountSubType.LOAN },
                        brokerageAccounts = state.assetAccounts.filter { it.subType == AccountSubType.BROKERAGE },
                        primaryBankAccount = state.assetAccounts.firstOrNull { it.subType == AccountSubType.BANK },
                        primaryCashAccount = state.assetAccounts.firstOrNull { it.subType == AccountSubType.CASH },
                        allTransferAccounts = state.assetAccounts + state.liabilityAccounts,
                        overrideWithLearnedRules = true,
                        accountIdFilter = accountScope
                    )
                } else {
                    0
                }
                if (returnToRulesManager) {
                    subScreenState.update {
                        if (it.activeSubScreen == SandboxSubScreen.RULE_EDITOR &&
                            it.ruleEditorSessionId == originSessionId
                        ) {
                            it.copy(
                                activeSubScreen = SandboxSubScreen.RULES_MANAGER,
                                editingRule = null,
                                ruleEditorSessionId = it.ruleEditorSessionId + 1L
                            )
                        } else {
                            it
                        }
                    }
                }
                userMessage.trySend(
                    if (matched > 0) "Saved rule \"$pattern\" & applied to $matched row(s)."
                    else "Saved rule \"$pattern\" for future imports."
                )
            }
        }
    }

    fun updateAndApplyCustomRule(
        ruleId: Long,
        pattern: String,
        categoryId: Long,
        isExpense: Boolean,
        reapplyToSandbox: Boolean = true,
        returnToRulesManager: Boolean = true
    ) {
        val state = auxStateProvider()
        val accountScope = wizardState.value.sandboxAccountFilterId
        val batchId = if (wizardState.value.isAllSandboxMode || accountScope != null) {
            null
        } else {
            wizardState.value.activeBatchId
        }
        val originSessionId = subScreenState.value.ruleEditorSessionId
        scope.launch {
            runSandboxAction("Failed to update merchant rule") {
                val updated = sandboxRepository.updateMerchantRule(
                    ruleId = ruleId,
                    pattern = pattern,
                    categoryId = categoryId,
                    isExpense = isExpense
                )
                if (!updated) {
                    userMessage.trySend("Could not find rule to update.")
                    return@runSandboxAction
                }
                val matched = if (reapplyToSandbox) {
                    sandboxRepository.rerunAutoMatch(
                        batchId = batchId,
                        expenseCategories = state.expenseCategories,
                        incomeCategories = state.incomeCategories,
                        formalLoans = state.liabilityAccounts.filter { it.subType == AccountSubType.LOAN },
                        brokerageAccounts = state.assetAccounts.filter { it.subType == AccountSubType.BROKERAGE },
                        primaryBankAccount = state.assetAccounts.firstOrNull { it.subType == AccountSubType.BANK },
                        primaryCashAccount = state.assetAccounts.firstOrNull { it.subType == AccountSubType.CASH },
                        allTransferAccounts = state.assetAccounts + state.liabilityAccounts,
                        overrideWithLearnedRules = true,
                        accountIdFilter = accountScope
                    )
                } else {
                    0
                }
                if (returnToRulesManager) {
                    subScreenState.update {
                        if (it.activeSubScreen == SandboxSubScreen.RULE_EDITOR &&
                            it.ruleEditorSessionId == originSessionId
                        ) {
                            it.copy(
                                activeSubScreen = SandboxSubScreen.RULES_MANAGER,
                                editingRule = null,
                                ruleEditorSessionId = it.ruleEditorSessionId + 1L
                            )
                        } else {
                            it
                        }
                    }
                }
                userMessage.trySend(
                    if (matched > 0) "Updated rule \"$pattern\" & re-applied to $matched row(s)."
                    else "Updated rule \"$pattern\"."
                )
            }
        }
    }

    fun deleteMerchantRule(ruleId: Long) {
        scope.launch {
            runSandboxAction("Failed to remove merchant rule") {
                sandboxRepository.deleteMerchantRule(ruleId)
                userMessage.trySend("Removed saved rule.")
            }
        }
    }

    fun overrideRowCategory(rowIndex: Int, categoryId: Long?, categoryName: String) {
        val row = (previewStateProvider().livePreview ?: wizardStateProvider().importPreview)
            ?.validRows?.getOrNull(rowIndex) ?: return
        if (row.stagedId > 0L) {
            val isExpense = row.debitAmount > 0.0 || row.creditAmount == 0.0
            scope.launch {
                runSandboxAction("Failed to override row category") {
                    sandboxRepository.overrideStagedCategory(
                        stagedId = row.stagedId,
                        categoryId = categoryId,
                        categoryName = categoryName,
                        description = row.description,
                        isExpense = isExpense,
                        learnRule = categoryId != null
                    )
                }
            }
            return
        }
        wizardState.update { state ->
            val preview = state.importPreview ?: return@update state
            if (rowIndex !in preview.validRows.indices) return@update state
            val updatedRows = preview.validRows.toMutableList()
            updatedRows[rowIndex] = updatedRows[rowIndex].copy(
                suggestedCategoryId = categoryId,
                suggestedCategoryName = categoryName
            )
            state.copy(importPreview = preview.copy(validRows = updatedRows))
        }
    }

    fun toggleRowIncluded(rowIndex: Int) {
        val row = (previewStateProvider().livePreview ?: wizardStateProvider().importPreview)
            ?.validRows?.getOrNull(rowIndex) ?: return
        if (row.stagedId > 0L) {
            scope.launch {
                runSandboxAction("Failed to toggle row selection") {
                    sandboxRepository.toggleStagedRowSelection(row.stagedId, !row.isIncluded)
                }
            }
            return
        }
        wizardState.update { state ->
            val preview = state.importPreview ?: return@update state
            if (rowIndex !in preview.validRows.indices) return@update state
            val updatedRows = preview.validRows.toMutableList()
            val target = updatedRows[rowIndex]
            if (target.isDuplicate) return@update state
            updatedRows[rowIndex] = target.copy(isIncluded = !target.isIncluded)
            val includedActive = updatedRows.filter { !it.isDuplicate && it.isIncluded }
            state.copy(
                importPreview = preview.copy(
                    validRows = updatedRows,
                    newRowsCount = includedActive.size,
                    totalInflow = includedActive.sumOf { it.creditAmount },
                    totalOutflow = includedActive.sumOf { it.debitAmount }
                )
            )
        }
    }

    fun overrideGroupCategory(
        pattern: String,
        categoryId: Long?,
        categoryName: String,
        isExpense: Boolean
    ) {
        val rows = (previewStateProvider().livePreview ?: wizardStateProvider().importPreview)
            ?.validRows.orEmpty()
        val matchingRows = rows.filter { row ->
            val rowIsExpense = row.debitAmount > 0.0 || row.creditAmount == 0.0
            row.stagedId > 0L &&
                    rowIsExpense == isExpense &&
                    StatementCategoryMatcher.extractMerchantPattern(row.description) == pattern
        }
        if (matchingRows.isEmpty()) return
        val matchingIds = matchingRows.map { it.stagedId }
        val learnPattern = matchingRows.first().description
        scope.launch {
            runSandboxAction("Failed to override group category") {
                sandboxRepository.overrideBatchClassification(
                    stagedIds = matchingIds,
                    categoryId = categoryId,
                    categoryName = categoryName,
                    linkedAssetId = null,
                    keywordPattern = pattern.ifBlank { learnPattern },
                    saveRule = categoryId != null,
                    isExpense = isExpense,
                    triageBucket = StagedTriageBucket.SANDBOX_GENERAL
                )
            }
        }
    }

    fun removeAllDuplicatesFromSandbox() {
        val accountFilter = wizardState.value.sandboxAccountFilterId
        val batchId = effectiveSandboxBatchId()
        if (batchId == null && !wizardState.value.isAllSandboxMode && accountFilter == null) return
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        scope.launch {
            try {
                runSandboxAction("Failed to remove duplicate rows") {
                    val removed = sandboxRepository.deleteDuplicatesInStagedBatch(
                        batchId = batchId,
                        accountIdFilter = accountFilter
                    )
                    if (removed > 0) {
                        userMessage.trySend("Removed $removed duplicate rows from Sandbox.")
                    }
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun commitImportedTransactions(
        onlyCategorized: Boolean = false,
        onlyUncategorized: Boolean = false,
        selectedStagedIds: Set<Long>? = null
    ) {
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        val effectiveSelectedIds = selectedStagedIds?.takeIf { it.isNotEmpty() }
        val wizard = wizardStateProvider()
        val previewState = previewStateProvider()
        val accountFilter = previewState.sandboxAccountFilterId
        val accountSummaries = accountSummariesProvider()
        val baseSummaries =
            if (wizard.dateRangeStartMillis != null || wizard.dateRangeEndMillis != null) {
                previewState.scopedSandboxAccountSummaries
        } else {
                accountSummaries
        }
        val scopedSummaries = if (accountFilter != null) {
            baseSummaries.filter { it.accountId == accountFilter }
        } else {
            baseSummaries
        }
        val readyCount = scopedSummaries.sumOf { it.readyCount }
        val uncatCount = scopedSummaries.sumOf { it.uncategorizedCount }
        val totalCount = scopedSummaries.sumOf { it.totalCount }
        val hasStagedRows = effectiveSelectedIds != null || when {
            onlyCategorized -> readyCount > 0
            onlyUncategorized -> uncatCount > 0
            else -> totalCount > 0
        }
        val preview = previewState.livePreview ?: wizard.importPreview

        if (!hasStagedRows && (preview == null || preview.validRows.none { it.isIncluded })) {
            isLoading.value = false
            wizardState.update {
                it.copy(errorMessage = "No transactions available to move into ledger.")
            }
            return
        }
        val fallbackTargetId = accountFilter
            ?: wizard.selectedTargetAccountId
            ?: accountSummaries.firstOrNull()?.accountId
        if (fallbackTargetId == null) {
            isLoading.value = false
            wizardState.update {
                it.copy(errorMessage = "Please select a target account for statement ingestion.")
            }
            return
        }
        wizardState.update { it.copy(errorMessage = null) }

        val effectiveBatchId = if (wizardState.value.isAllSandboxMode || accountFilter != null) {
            null
        } else {
            wizardState.value.activeBatchId
        }

        scope.launch(Dispatchers.IO) {
            try {
                var skippedMissingCount = 0
                var skippedZeroAmountCount = 0
                var skippedFilteredOutCount = 0
                val count = parsingDelegate.commitToLedger(
                    batchId = effectiveBatchId,
                    isAllSandbox = effectiveBatchId == null,
                    targetAccountId = fallbackTargetId,
                    fallbackCategoryId = wizard.selectedFallbackCategoryId,
                    preview = preview,
                    onlyCategorized = onlyCategorized,
                    onlyUncategorized = onlyUncategorized,
                    useRawDescriptions = wizardState.value.useRawDescriptions,
                    rawDescriptionMap = rawDescriptionMap,
                    accountIdFilter = accountFilter,
                    titleMode = wizardState.value.ledgerTitleMode,
                    includeRawInNotesForClassified = wizardState.value.includeRawInNotesForClassified,
                    includeRawInNotesForUncategorized = wizardState.value.includeRawInNotesForUncategorized,
                    onSkippedMissingAccount = { skippedMissingCount = it },
                    onSkippedZeroAmount = { skippedZeroAmountCount = it },
                    onSkippedFilteredOut = { skippedFilteredOutCount = it },
                    startTimestamp = wizardState.value.dateRangeStartMillis,
                    endTimestamp = wizardState.value.dateRangeEndMillis,
                    selectedStagedIds = effectiveSelectedIds
                )

                val skippedSuffix = buildString {
                    if (skippedMissingCount > 0) {
                        append(" ($skippedMissingCount skipped — target account missing)")
                    }
                    if (skippedZeroAmountCount > 0) {
                        append(" ($skippedZeroAmountCount zero-amount row(s) skipped)")
                    }
                    if (skippedFilteredOutCount > 0) {
                        append(" ($skippedFilteredOutCount skipped — outside active filter)")
                    }
                }
                lastImportedCount.value = count
                val isPartialMove = onlyCategorized || onlyUncategorized
                if (!isPartialMove) {
                    val remainingPending = sandboxRepository.getPendingCount()
                    if (remainingPending <= 0) {
                        rawDescriptionMap.clear()
                    }
                    wizardState.update {
                        it.copy(
                            importStep = if (remainingPending <= 0) 1 else 4,
                            importPreview = null,
                            activeBatchId = null,
                            sandboxAccountFilterId = if (remainingPending <= 0) null else it.sandboxAccountFilterId,
                            preferredSandboxTab = null,
                            isAllSandboxMode = remainingPending > 0,
                            showUncategorizedOnly = false,
                            selectedStagedIds = emptySet(),
                            isMultiSelectMode = false
                        )
                    }
                    userMessage.trySend("Moved $count transaction(s) into double-entry ledger.$skippedSuffix")
                } else if (onlyUncategorized) {
                    wizardState.update {
                        it.copy(
                            preferredSandboxTab = null,
                            selectedStagedIds = emptySet(),
                            isMultiSelectMode = false
                        )
                    }
                    userMessage.trySend("Moved $count uncategorized transaction(s) as Uncategorized.$skippedSuffix")
                } else {
                    wizardState.update {
                        it.copy(
                            preferredSandboxTab = null,
                            selectedStagedIds = emptySet(),
                            isMultiSelectMode = false
                        )
                    }
                    userMessage.trySend(
                        if (effectiveSelectedIds != null) {
                            "Confirmed & moved $count selected transaction(s) to ledger.$skippedSuffix"
                        } else {
                            "Confirmed & moved $count ready transaction(s) to ledger.$skippedSuffix"
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                wizardState.update {
                    it.copy(errorMessage = "Bulk move failed: ${e.localizedMessage ?: "Database error"}")
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun resetSandbox(uncategorizedOnly: Boolean = false, clearAllAccounts: Boolean = false) {
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        scope.launch(Dispatchers.IO) {
            try {
                runSandboxAction("Failed to reset Sandbox") {
                    val accountFilter =
                        if (clearAllAccounts) null else wizardState.value.sandboxAccountFilterId
                    val batchId =
                        if (clearAllAccounts || accountFilter != null || wizardState.value.isAllSandboxMode) {
                        null
                    } else {
                        wizardState.value.activeBatchId
                    }
                    val removed = if (uncategorizedOnly) {
                        sandboxRepository.resetUncategorizedSandbox(batchId, accountFilter)
                    } else {
                        sandboxRepository.resetSandboxForAccount(batchId, accountFilter)
                    }
                    val remainingAny = sandboxRepository.getPendingCount() > 0
                    if (!remainingAny) {
                        rawDescriptionMap.clear()
                    }
                    wizardState.update {
                        it.copy(
                            importStep = if (remainingAny) 4 else 1,
                            importPreview = null,
                            activeBatchId = if (uncategorizedOnly) it.activeBatchId else null,
                            sandboxAccountFilterId = if (remainingAny && uncategorizedOnly) it.sandboxAccountFilterId else null,
                            preferredSandboxTab = null,
                            isAllSandboxMode = remainingAny,
                            showUncategorizedOnly = false,
                            pdfPassword = null
                        )
                    }
                    val label =
                        if (uncategorizedOnly) "uncategorized staged items" else "staged items"
                    userMessage.trySend("Cleared $removed $label from Sandbox.")
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun createCategoryInline(
        name: String,
        isExpense: Boolean,
        parentId: Long? = null,
        onCreated: (Long, String) -> Unit
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            try {
                val type = if (isExpense) AccountType.EXPENSE else AccountType.INCOME
                val subType =
                    if (isExpense) AccountSubType.EXPENSE_CATEGORY else AccountSubType.INCOME_CATEGORY
                val id = accountRepository.createAccount(
                    name = trimmed,
                    type = type,
                    subType = subType,
                    parentId = parentId
                )
                withContext(Dispatchers.Main) {
                    onCreated(id, trimmed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                userMessage.trySend(e.localizedMessage ?: "Could not create category")
            }
        }
    }

    fun createAccountInline(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        initialBalance: Double = 0.0,
        annualInterestRate: Double = 0.0,
        onCreated: (Long, String) -> Unit
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        if (!initialBalance.isFinite() || initialBalance < 0.0) {
            userMessage.trySend("Invalid initial balance")
            return
        }
        val clampedInterestRate = if (annualInterestRate.isFinite()) {
            annualInterestRate.coerceIn(0.0, 100.0)
        } else {
            0.0
        }
        scope.launch(Dispatchers.IO) {
            try {
                val id = sandboxRepository.createInlineAccountWithDomainRecord(
                    name = trimmed,
                    type = type,
                    subType = subType,
                    initialBalance = initialBalance,
                    annualInterestRate = clampedInterestRate
                )
                withContext(Dispatchers.Main) {
                    onCreated(id, trimmed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                userMessage.trySend(e.localizedMessage ?: "Could not create account")
            }
        }
    }

    fun skipStageToSandbox(stage: TriageStage) {
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        val summary = triageSummaryProvider()
        val rows = when (stage) {
            TriageStage.CHARGES -> summary.chargeRows
            TriageStage.EMIS -> summary.emiRows
            TriageStage.INCOME -> summary.incomeGroups.flatMap { it.rows }
            TriageStage.UTILITIES -> summary.utilityGroups.flatMap { it.rows }
        }
        val ids = rows.map { it.stagedId }.filter { it > 0L }
        val remainingStages = summary.availableStages.filter { it != stage }
        scope.launch {
            try {
                runSandboxAction("Failed to skip triage stage") {
                    if (ids.isNotEmpty()) {
                        sandboxRepository.moveBucketToSandbox(ids)
                    }
                    wizardState.update { state ->
                        val nextStage = remainingStages.firstOrNull()
                        if (nextStage == null) {
                            state.copy(importStep = 4)
                        } else {
                            state.copy(activeTriageStage = nextStage)
                        }
                    }
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun confirmBankChargesStage(
        selectedRows: List<ParsedStatementRow>,
        unselectedRows: List<ParsedStatementRow>,
        customCategoryId: Long?,
        customCategoryName: String,
        saveRule: Boolean
    ) {
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        val targetAccId = wizardStateProvider().selectedTargetAccountId
        val targetAccName =
            auxStateProvider().activeAccounts.firstOrNull { it.id == targetAccId }?.name ?: "Bank"
        val remainingStages =
            triageSummaryProvider().availableStages.filter { it != TriageStage.CHARGES }
        scope.launch {
            try {
                runSandboxAction("Failed to confirm bank charges") {
                    val unselectedIds = unselectedRows.map { it.stagedId }.filter { it > 0L }
                    if (unselectedIds.isNotEmpty()) {
                        sandboxRepository.moveBucketToSandbox(unselectedIds)
                    }
                    val (_, resolvedName) = triageDelegate.confirmCharges(
                        rows = selectedRows,
                        targetAccountName = targetAccName,
                        customCategoryId = customCategoryId,
                        customCategoryName = customCategoryName,
                        saveRule = saveRule
                    )
                    wizardState.update { state ->
                        val nextStage = remainingStages.firstOrNull()
                        if (nextStage == null) state.copy(importStep = 4) else state.copy(
                            activeTriageStage = nextStage
                        )
                    }
                    userMessage.trySend("Assigned ${selectedRows.size} bank charge(s) -> $resolvedName")
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun confirmEmiStage(
        selectedRows: List<ParsedStatementRow>,
        unselectedRows: List<ParsedStatementRow>,
        loanAccountId: Long,
        loanAccountName: String,
        splitLoanPrincipal: Boolean,
        saveRule: Boolean
    ) {
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        val remainingStages =
            triageSummaryProvider().availableStages.filter { it != TriageStage.EMIS }
        scope.launch {
            try {
                runSandboxAction("Failed to confirm EMI items") {
                    val unselectedIds = unselectedRows.map { it.stagedId }.filter { it > 0L }
                    if (unselectedIds.isNotEmpty()) {
                        sandboxRepository.moveBucketToSandbox(unselectedIds)
                    }
                    triageDelegate.confirmEmis(
                        rows = selectedRows,
                        loanAccountId = loanAccountId,
                        loanAccountName = loanAccountName,
                        splitLoanPrincipal = splitLoanPrincipal,
                        saveRule = saveRule
                    )
                    wizardState.update { state ->
                        val nextStage = remainingStages.firstOrNull()
                        if (nextStage == null) state.copy(importStep = 4) else state.copy(
                            activeTriageStage = nextStage
                        )
                    }
                    userMessage.trySend("Linked ${selectedRows.size} EMI(s) -> $loanAccountName")
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun confirmIncomeStage(
        selections: List<IncomeStageConfirmInput>,
        unselectedRows: List<ParsedStatementRow>,
        saveRule: Boolean
    ) {
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        val remainingStages =
            triageSummaryProvider().availableStages.filter { it != TriageStage.INCOME }
        scope.launch {
            try {
                runSandboxAction("Failed to confirm income items") {
                    val unselectedIds = unselectedRows.map { it.stagedId }.filter { it > 0L }
                    if (unselectedIds.isNotEmpty()) {
                        sandboxRepository.moveBucketToSandbox(unselectedIds)
                    }
                    val count = triageDelegate.confirmIncomeGroups(selections, saveRule)
                    wizardState.update { state ->
                        val nextStage = remainingStages.firstOrNull()
                        if (nextStage == null) state.copy(importStep = 4) else state.copy(
                            activeTriageStage = nextStage
                        )
                    }
                    userMessage.trySend("Categorized $count income item(s)")
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun confirmUtilitiesStage(
        selections: List<UtilityStageConfirmInput>,
        unselectedRows: List<ParsedStatementRow>,
        saveRule: Boolean
    ) {
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        val remainingStages =
            triageSummaryProvider().availableStages.filter { it != TriageStage.UTILITIES }
        scope.launch {
            try {
                runSandboxAction("Failed to confirm utility bills") {
                    val unselectedIds = unselectedRows.map { it.stagedId }.filter { it > 0L }
                    if (unselectedIds.isNotEmpty()) {
                        sandboxRepository.moveBucketToSandbox(unselectedIds)
                    }
                    val count = triageDelegate.confirmUtilityGroups(selections, saveRule)
                    wizardState.update { state ->
                        val nextStage = remainingStages.firstOrNull()
                        if (nextStage == null) state.copy(importStep = 4) else state.copy(
                            activeTriageStage = nextStage
                        )
                    }
                    userMessage.trySend(
                        if (unselectedIds.isEmpty()) "Categorized $count utility bill(s)"
                        else "Categorized $count bill(s) · sent ${unselectedIds.size} to Sandbox"
                    )
                }
            } finally {
                isLoading.value = false
            }
        }
    }

}
