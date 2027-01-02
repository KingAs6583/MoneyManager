package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDefaults
import com.fidluc.moneymanager.core.ui.icons.AccountBalance
import com.fidluc.moneymanager.core.ui.icons.AccountBalanceWallet
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.dao.SandboxCategoryBreakdownTuple
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.feature.statements.SandboxClassificationTarget
import com.fidluc.moneymanager.feature.statements.SandboxDescriptionGroup
import com.fidluc.moneymanager.feature.statements.SandboxRowFilter
import com.fidluc.moneymanager.feature.statements.SandboxTab
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.collections.immutable.persistentListOf
import java.util.Locale
import kotlin.math.abs

/**
 * Step 4: Account-Scoped, SQL-Paginated 2-Tab Sandbox ('Ready Preview' & 'Uncategorized').
 * Backed by LazyColumn virtualization and compact Room query tuples to keep RAM & GC flat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementPreviewCommitStep(
    accountSummaries: List<SandboxAccountSummaryTuple>,
    selectedAccountFilterId: Long?,
    activeTab: SandboxTab,
    pagedRows: List<StagedSandboxRowTuple>,
    hasMoreRows: Boolean,
    ledgerTitleMode: StatementSandboxRepository.LedgerTitleMode,
    includeRawInNotesForClassified: Boolean,
    includeRawInNotesForUncategorized: Boolean,
    searchQuery: String,
    activeFilter: SandboxRowFilter,
    isMultiSelectMode: Boolean,
    selectedStagedIds: Set<Long>,
    statementClosingBalanceInput: String,
    targetAccountBalance: Double,
    triagePendingCount: Int,
    merchantRulesCount: Int,
    onSelectAccountFilter: (Long?) -> Unit,
    onSelectTab: (SandboxTab) -> Unit,
    onLoadMoreClick: () -> Unit,
    onSetLedgerTitleMode: (StatementSandboxRepository.LedgerTitleMode) -> Unit,
    onToggleIncludeRawInNotesDefault: (isClassifiedTab: Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelected: (SandboxRowFilter) -> Unit,
    onToggleMultiSelectMode: () -> Unit,
    onToggleBulkRowSelect: (Long) -> Unit,
    onSelectAllVisible: (List<Long>) -> Unit,
    onClearBulkSelection: () -> Unit,
    onClosingBalanceInputChange: (String) -> Unit,
    onRerunAutoMatch: () -> Unit,
    onRecheckDuplicates: () -> Unit,
    onOpenRulesScreen: () -> Unit,
    onOpenTriageClick: () -> Unit,
    onDiscardSelectedRows: (List<Long>) -> Unit,
    onOpenClassifier: (SandboxClassificationTarget) -> Unit,
    onToggleRowIncluded: (Long, Boolean) -> Unit,
    onRemoveDuplicates: () -> Unit,
    onResetSandboxClick: () -> Unit,
    onSaveAndExitClick: () -> Unit,
    onBackClick: () -> Unit,
    onCommitReadyClick: () -> Unit,
    onCommitRemainingUncatClick: () -> Unit,
    modifier: Modifier = Modifier,
    scopedAccountSummaries: List<SandboxAccountSummaryTuple> = accountSummaries,
    readyCategoryBreakdown: List<SandboxCategoryBreakdownTuple> = emptyList(),
    readyCategoryFilterId: Long? = null,
    groupByCleanDescription: Boolean = false,
    uncategorizedGroups: List<SandboxDescriptionGroup> = emptyList(),
    onSelectReadyCategoryFilter: (Long?) -> Unit = {},
    onToggleGroupByCleanDescription: () -> Unit = {},
    onUnclassifySelectedRows: (List<Long>) -> Unit = {},
    onAttachDuplicateToExisting: (Long) -> Unit = {},
    dateRangeStartMillis: Long? = null,
    dateRangeEndMillis: Long? = null,
    onDateRangeChange: (startMillis: Long?, endMillis: Long?) -> Unit = { _, _ -> },
    onClearDateRange: () -> Unit = {},
    showImportOptions: Boolean = false,
    onToggleImportOptions: () -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    val privacyFormatter = LocalFinancialPrivacyFormatter.current
    val dateFormatPattern = LocalDateFormat.current

    val accountBoundsSummaries = remember(accountSummaries, selectedAccountFilterId) {
        if (selectedAccountFilterId != null) {
            accountSummaries.filter { it.accountId == selectedAccountFilterId }
        } else {
            accountSummaries
        }
    }
    val scopedSummaries = remember(scopedAccountSummaries, selectedAccountFilterId) {
        if (selectedAccountFilterId != null) {
            scopedAccountSummaries.filter { it.accountId == selectedAccountFilterId }
        } else {
            scopedAccountSummaries
        }
    }
    val allTotalCount = remember(accountSummaries) { accountSummaries.sumOf { it.totalCount } }
    val scopedTotalCount = remember(scopedSummaries) { scopedSummaries.sumOf { it.totalCount } }
    val scopedMinTimestamp = remember(accountBoundsSummaries) {
        accountBoundsSummaries.mapNotNull { it.minTimestamp }.minOrNull()
    }
    val scopedMaxTimestamp = remember(accountBoundsSummaries) {
        accountBoundsSummaries.mapNotNull { it.maxTimestamp }.maxOrNull()
    }
    var showDateRangePicker by remember { mutableStateOf(false) }
    val isDateFiltered = dateRangeStartMillis != null || dateRangeEndMillis != null
    val scopedStats = remember(scopedSummaries) {
        var selectedForMove = 0
        var selectedUncat = 0
        var ready = 0
        var uncat = 0
        var dup = 0
        var readyIn = 0.0
        var readyOut = 0.0
        var uncatIn = 0.0
        var uncatOut = 0.0
        for (s in scopedSummaries) {
            selectedForMove += s.selectedForMoveCount
            selectedUncat += s.selectedUncategorizedCount
            ready += s.readyCount
            uncat += s.uncategorizedCount
            dup += s.duplicateCount
            readyIn += s.readyInflow
            readyOut += s.readyOutflow
            uncatIn += s.uncatInflow
            uncatOut += s.uncatOutflow
        }
        ScopedSandboxStats(
            selectedForMoveCount = selectedForMove,
            selectedUncatCount = selectedUncat,
            readyCount = ready,
            uncatCount = uncat,
            dupCount = dup,
            readyInflow = readyIn,
            readyOutflow = readyOut,
            uncatInflow = uncatIn,
            uncatOutflow = uncatOut
        )
    }
    val scopedSelectedUncatCount = scopedStats.selectedUncatCount
    val scopedSelectedForMoveCount = scopedStats.selectedForMoveCount
    val scopedReadyCount = scopedStats.readyCount
    val scopedUncatCount = scopedStats.uncatCount
    val scopedDupCount = scopedStats.dupCount
    val scopedReadyInflow = scopedStats.readyInflow
    val scopedReadyOutflow = scopedStats.readyOutflow
    val scopedUncatInflow = scopedStats.uncatInflow
    val scopedUncatOutflow = scopedStats.uncatOutflow

    val visibleStagedIds = remember(pagedRows) { pagedRows.map { it.id } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "sandbox_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenRulesScreen,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Rules ($merchantRulesCount)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = onRecheckDuplicates,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Check Dups",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (triagePendingCount > 0) {
            item(key = "triage_banner") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$triagePendingCount Charges/EMIs/Income/Bills ready in Guided Triage",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        TextButton(onClick = onOpenTriageClick) {
                            Text("Run Triage", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        if (accountSummaries.isNotEmpty()) {
            item(key = "account_scope_pills") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedAccountFilterId == null,
                        onClick = { onSelectAccountFilter(null) },
                        label = {
                            Text(
                                "All Accounts ($allTotalCount)",
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                    accountSummaries.forEach { acc ->
                        FilterChip(
                            selected = selectedAccountFilterId == acc.accountId,
                            onClick = { onSelectAccountFilter(acc.accountId) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (acc.accountSubType == AccountSubType.CREDIT_CARD) {
                                        AccountBalanceWallet
                                    } else {
                                        Icons.Outlined.AccountBalance
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "${acc.accountName} (${acc.totalCount})",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }
            }
        }

        if (isDateFiltered || (scopedTotalCount > 0 && scopedMinTimestamp != null && scopedMaxTimestamp != null)) {
            item(key = "captured_date_range") {
                val activeStart = dateRangeStartMillis ?: scopedMinTimestamp ?: 0L
                val activeEnd = dateRangeEndMillis ?: scopedMaxTimestamp ?: activeStart
                val rangeText = remember(activeStart, activeEnd, scopedTotalCount, isDateFiltered) {
                    val start = DateUtils.formatDate(activeStart, "dd MMM yyyy")
                    val end = DateUtils.formatDate(activeEnd, "dd MMM yyyy")
                    val rowLabel = if (scopedTotalCount == 1) "row" else "rows"
                    if (isDateFiltered) {
                        "Filtered: $start – $end (of $scopedTotalCount $rowLabel)"
                    } else {
                        "$start – $end · $scopedTotalCount $rowLabel"
                    }
                }
                val tintColor = if (isDateFiltered) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showDateRangePicker = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Filter by date range",
                            tint = tintColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = rangeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = tintColor,
                            fontWeight = if (isDateFiltered) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isDateFiltered) {
                        TextButton(
                            onClick = onClearDateRange,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        item(key = "sandbox_tabs") {
            PrimaryTabRow(
                selectedTabIndex = if (activeTab == SandboxTab.READY_PREVIEW) 0 else 1
            ) {
                Tab(
                    selected = activeTab == SandboxTab.READY_PREVIEW,
                    onClick = { onSelectTab(SandboxTab.READY_PREVIEW) },
                    text = {
                        Text(
                            text = "Ready Preview ($scopedReadyCount)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                )
                Tab(
                    selected = activeTab == SandboxTab.UNCATEGORIZED,
                    onClick = { onSelectTab(SandboxTab.UNCATEGORIZED) },
                    text = {
                        Text(
                            text = "Uncategorized ($scopedUncatCount)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        if (activeTab == SandboxTab.READY_PREVIEW) {
            item(key = "ready_preview_controls") {
                val exampleTitle = remember(showImportOptions, pagedRows, ledgerTitleMode) {
                    if (!showImportOptions) return@remember null
                    val sampleReadyRow = pagedRows.firstOrNull {
                        it.suggestedCategoryId != null &&
                                !it.suggestedCategoryName.startsWith(
                                    "Transfer:",
                                    ignoreCase = true
                                ) &&
                                !it.suggestedCategoryName.startsWith("P2P:", ignoreCase = true)
                    }
                    sampleReadyRow?.let { row ->
                        row.customTitle?.trim()?.takeIf { it.isNotEmpty() }?.let { return@let it }
                        val cat = row.suggestedCategoryName.trim()
                        val merchant = row.extractedMerchant?.trim()?.takeIf { it.isNotEmpty() }
                            ?: com.fidluc.moneymanager.core.data.portability.StatementNarrationExtractor
                                .extract(row.rawDescription ?: row.description).extractedMerchant
                        when (ledgerTitleMode) {
                            StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY ->
                                if (merchant != null && cat.isNotBlank() && !cat.contains(
                                        merchant,
                                        ignoreCase = true
                                    )
                                ) {
                                    "$merchant · $cat"
                                } else cat.ifBlank { merchant ?: row.description }

                            StatementSandboxRepository.LedgerTitleMode.MERCHANT_ONLY ->
                                merchant ?: cat.ifBlank { row.description }

                            StatementSandboxRepository.LedgerTitleMode.CATEGORY_ONLY ->
                                cat.ifBlank { merchant ?: row.description }

                            StatementSandboxRepository.LedgerTitleMode.BANK_NARRATION ->
                                row.description
                        }
                    }
                }
                SandboxReadyPreviewControlsCard(
                    scopedReadyCount = scopedReadyCount,
                    scopedReadyInflow = scopedReadyInflow,
                    scopedReadyOutflow = scopedReadyOutflow,
                    ledgerTitleMode = ledgerTitleMode,
                    includeRawInNotesForClassified = includeRawInNotesForClassified,
                    privacyFormatter = privacyFormatter,
                    onSetLedgerTitleMode = onSetLedgerTitleMode,
                    onToggleIncludeRawInNotesDefault = onToggleIncludeRawInNotesDefault,
                    onCommitReadyClick = onCommitReadyClick,
                    exampleTitle = exampleTitle,
                    importOptionsExpanded = showImportOptions,
                    onToggleImportOptions = onToggleImportOptions,
                    reconciliationContent = {
                        SandboxReconciliationPanel(
                            selectedAccountFilterId = selectedAccountFilterId,
                            statementClosingBalanceInput = statementClosingBalanceInput,
                            targetAccountBalance = targetAccountBalance,
                            scopedReadyInflow = scopedReadyInflow,
                            scopedReadyOutflow = scopedReadyOutflow,
                            privacyFormatter = privacyFormatter,
                            onClosingBalanceInputChange = onClosingBalanceInputChange
                        )
                    }
                )
            }

            if (readyCategoryBreakdown.isNotEmpty()) {
                item(key = "ready_category_breakdown") {
                    ReadyCategoryBreakdownCard(
                        readyCategoryBreakdown = readyCategoryBreakdown,
                        readyCategoryFilterId = readyCategoryFilterId,
                        scopedReadyCount = scopedReadyCount,
                        onSelectReadyCategoryFilter = onSelectReadyCategoryFilter
                    )
                }
            }

            item(key = "ready_search_and_select") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            CompactStatementSearchBar(
                                query = searchQuery,
                                onQueryChange = onSearchQueryChange,
                                placeholder = "Search ready rows..."
                            )
                        }
                        FilterChip(
                            selected = isMultiSelectMode,
                            onClick = onToggleMultiSelectMode,
                            label = {
                                Text(
                                    "Select",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }

                    if (isMultiSelectMode) {
                        SandboxMultiSelectActionCard(
                            pagedRows = pagedRows,
                            visibleStagedIds = visibleStagedIds,
                            selectedStagedIds = selectedStagedIds,
                            isReadyMode = true,
                            onSelectAllVisible = onSelectAllVisible,
                            onClearBulkSelection = onClearBulkSelection,
                            onOpenClassifier = onOpenClassifier,
                            onSecondaryAction = onUnclassifySelectedRows
                        )
                    }
                }
            }
        } else {
            item(key = "uncategorized_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (scopedDupCount > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    finColors.gold.copy(alpha = 0.15f),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Default.Info,
                                        contentDescription = null,
                                        tint = finColors.onGoldContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "$scopedDupCount calendar-date/exact duplicates flagged.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = finColors.onGoldContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Surface(
                                    onClick = { onRemoveDuplicates() },
                                    shape = RoundedCornerShape(6.dp),
                                    color = finColors.goldContainer
                                ) {
                                    Text(
                                        text = "Remove Dups",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.onGoldContainer,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(
                                            horizontal = 8.dp,
                                            vertical = 4.dp
                                        )
                                    )
                                }
                            }
                        }
                    }

                    CompactStatementSearchBar(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        placeholder = "Search narration, title, or amount..."
                    )

                    UncategorizedToolbarSection(
                        activeFilter = activeFilter,
                        groupByCleanDescription = groupByCleanDescription,
                        isMultiSelectMode = isMultiSelectMode,
                        onFilterSelected = onFilterSelected,
                        onToggleGroupByCleanDescription = onToggleGroupByCleanDescription,
                        onToggleMultiSelectMode = onToggleMultiSelectMode,
                        onRerunAutoMatch = onRerunAutoMatch
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Save raw bank narration (Uncategorized)",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Switch(
                            checked = includeRawInNotesForUncategorized,
                            onCheckedChange = { onToggleIncludeRawInNotesDefault(false) }
                        )
                    }

                    if (isMultiSelectMode) {
                        SandboxMultiSelectActionCard(
                            pagedRows = pagedRows,
                            visibleStagedIds = visibleStagedIds,
                            selectedStagedIds = selectedStagedIds,
                            isReadyMode = false,
                            onSelectAllVisible = onSelectAllVisible,
                            onClearBulkSelection = onClearBulkSelection,
                            onOpenClassifier = onOpenClassifier,
                            onSecondaryAction = onDiscardSelectedRows
                        )
                    }
                }
            }
        }

        if (activeTab == SandboxTab.UNCATEGORIZED && groupByCleanDescription) {
            if (uncategorizedGroups.isEmpty()) {
                item(key = "empty_grouped_state") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No uncategorized groups remaining for this filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(
                    items = uncategorizedGroups,
                    key = { "grp_${it.patternKey}_${if (it.isMajorityExpense) "dr" else "cr"}" },
                    contentType = { "uncat_group" }
                ) { group ->
                    SandboxDescriptionGroupCard(
                        group = group,
                        onClassifyGroup = {
                            val totalAmt = if (group.isMajorityExpense) {
                                "-${privacyFormatter.formatExact(group.totalDebit)}"
                            } else {
                                "+${privacyFormatter.formatExact(group.totalCredit)}"
                            }
                            onOpenClassifier(
                                SandboxClassificationTarget(
                                    title = "${group.displayTitle} (${group.rowCount} rows)",
                                    subtitle = "${group.rowCount} matching rows · $totalAmt",
                                    stagedIds = group.stagedIds,
                                    isExpense = group.isMajorityExpense,
                                    suggestedKeyword = group.patternKey,
                                    accountName = group.rows.firstOrNull()?.accountName.orEmpty()
                                )
                            )
                        },
                        onOpenRowClassifier = { row ->
                            val isExp = row.debitAmount > 0.0 || row.creditAmount == 0.0
                            val amt = if (isExp) "-${privacyFormatter.formatExact(row.debitAmount)}"
                            else "+${privacyFormatter.formatExact(row.creditAmount)}"
                            val dateText =
                                DateUtils.formatDate(row.timestamp, dateFormatPattern, Locale.US)
                            onOpenClassifier(
                                SandboxClassificationTarget(
                                    title = row.description,
                                    subtitle = "$dateText · $amt",
                                    stagedIds = persistentListOf(row.id),
                                    isExpense = isExp,
                                    suggestedKeyword = StatementCategoryMatcher.extractMerchantPattern(
                                        row.description
                                    ),
                                    accountName = row.accountName,
                                    currentCategoryId = row.suggestedCategoryId,
                                    currentCategoryName = row.suggestedCategoryName,
                                    currentLinkedAssetId = row.linkedAssetId,
                                    currentCustomTitle = row.customTitle.orEmpty(),
                                    currentIncludeRawInNotes = row.includeRawInNotes,
                                    currentSplitLoanPrincipal = row.splitLoanPrincipal,
                                    amount = if (isExp) row.debitAmount else row.creditAmount,
                                    timestamp = row.timestamp,
                                    rawDescription = row.rawDescription ?: row.description,
                                    extractedReference = row.extractedReference,
                                    paymentRail = row.paymentRail,
                                    narrationQuality = row.narrationQuality,
                                    matchSource = row.matchSource
                                )
                            )
                        }
                    )
                }
            }
        } else if (pagedRows.isEmpty()) {
            item(key = "empty_tab_state") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (activeTab == SandboxTab.READY_PREVIEW) {
                            "No classified transactions ready to move yet. Switch to Uncategorized to classify rows or check Saved Rules."
                        } else {
                            "No uncategorized items remaining for this filter. Everything here is clean!"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(
                items = pagedRows,
                key = { it.id },
                contentType = { "sandbox_row" }
            ) { row ->
                SandboxTupleRowCard(
                    row = row,
                    isReadyPreviewTab = activeTab == SandboxTab.READY_PREVIEW,
                    ledgerTitleMode = ledgerTitleMode,
                    isMultiSelectMode = isMultiSelectMode,
                    isBulkSelected = row.id in selectedStagedIds,
                    onToggleBulkSelect = { onToggleBulkRowSelect(row.id) },
                    onToggleIncluded = { onToggleRowIncluded(row.id, row.isSelectedForMove) },
                    onAttachToExisting = if (row.matchedJournalId != null && row.duplicateStatus != com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus.NONE) {
                        { onAttachDuplicateToExisting(row.id) }
                    } else null,
                    onOpenClassifier = {
                        val isExp = row.debitAmount > 0.0 || row.creditAmount == 0.0
                        val amt = if (isExp) "-${privacyFormatter.formatExact(row.debitAmount)}"
                        else "+${privacyFormatter.formatExact(row.creditAmount)}"
                        val dateText =
                            DateUtils.formatDate(row.timestamp, dateFormatPattern, Locale.US)
                        onOpenClassifier(
                            SandboxClassificationTarget(
                                title = row.description,
                                subtitle = "$dateText · $amt",
                                stagedIds = persistentListOf(row.id),
                                isExpense = isExp,
                                suggestedKeyword = StatementCategoryMatcher.extractMerchantPattern(
                                    row.description
                                ),
                                accountName = row.accountName,
                                currentCategoryId = row.suggestedCategoryId,
                                currentCategoryName = row.suggestedCategoryName,
                                currentLinkedAssetId = row.linkedAssetId,
                                currentCustomTitle = row.customTitle.orEmpty(),
                                currentIncludeRawInNotes = row.includeRawInNotes,
                                currentSplitLoanPrincipal = row.splitLoanPrincipal,
                                amount = if (isExp) row.debitAmount else row.creditAmount,
                                timestamp = row.timestamp,
                                rawDescription = row.rawDescription ?: row.description,
                                extractedReference = row.extractedReference,
                                paymentRail = row.paymentRail,
                                narrationQuality = row.narrationQuality,
                                matchSource = row.matchSource
                            )
                        )
                    }
                )
            }
        }

        if (hasMoreRows && !(activeTab == SandboxTab.UNCATEGORIZED && groupByCleanDescription)) {
            item(key = "load_more_footer") {
                OutlinedButton(
                    onClick = onLoadMoreClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Load More Rows (+60)")
                }
            }
        }

        item(key = "sandbox_footer") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeTab == SandboxTab.UNCATEGORIZED && scopedUncatCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "In: ${privacyFormatter.formatExact(scopedUncatInflow)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.income
                            )
                            Text(
                                text = "Out: ${privacyFormatter.formatExact(scopedUncatOutflow)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.expense
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onCommitRemainingUncatClick,
                        enabled = scopedSelectedUncatCount > 0,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Move Uncategorized ($scopedSelectedUncatCount)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = onBackClick) {
                        Text("Back", maxLines = 1, softWrap = false)
                    }
                    TextButton(onClick = onSaveAndExitClick) {
                        Text("Save & Exit", maxLines = 1, softWrap = false)
                    }
                    TextButton(onClick = onResetSandboxClick) {
                        Text(
                            text = if (selectedAccountFilterId != null) "Reset Account" else "Reset All",
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }

    if (showDateRangePicker && scopedMinTimestamp != null && scopedMaxTimestamp != null) {
        val initialStartUtc = remember(dateRangeStartMillis, scopedMinTimestamp) {
            DateUtils.localMillisToUtcPickerMillis(dateRangeStartMillis ?: scopedMinTimestamp)
        }
        val initialEndUtc = remember(dateRangeEndMillis, scopedMaxTimestamp) {
            DateUtils.localMillisToUtcPickerMillis(dateRangeEndMillis ?: scopedMaxTimestamp)
        }
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = initialStartUtc,
            initialSelectedEndDateMillis = initialEndUtc
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            shape = MoneyManagerDatePickerDefaults.Shape,
            colors = MoneyManagerDatePickerDefaults.colors(),
            confirmButton = {
                TextButton(
                    onClick = {
                        val rawStart = pickerState.selectedStartDateMillis
                        val rawEnd = pickerState.selectedEndDateMillis
                        if (rawStart != null && rawEnd != null) {
                            onDateRangeChange(
                                DateUtils.utcPickerMillisToLocalStartOfDay(rawStart),
                                DateUtils.utcPickerMillisToLocalEndOfDay(rawEnd)
                            )
                        } else if (rawStart != null) {
                            onDateRangeChange(
                                DateUtils.utcPickerMillisToLocalStartOfDay(rawStart),
                                DateUtils.utcPickerMillisToLocalEndOfDay(rawStart)
                            )
                        }
                        showDateRangePicker = false
                    }
                ) {
                    Text(
                        text = "Apply",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isDateFiltered) {
                        TextButton(
                            onClick = {
                                onClearDateRange()
                                showDateRangePicker = false
                            }
                        ) {
                            Text(
                                text = "Reset",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    TextButton(onClick = { showDateRangePicker = false }) {
                        Text(
                            text = "Cancel",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        ) {
            DateRangePicker(
                state = pickerState,
                showModeToggle = true,
                colors = MoneyManagerDatePickerDefaults.colors(),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private data class ScopedSandboxStats(
    val selectedForMoveCount: Int,
    val selectedUncatCount: Int,
    val readyCount: Int,
    val uncatCount: Int,
    val dupCount: Int,
    val readyInflow: Double,
    val readyOutflow: Double,
    val uncatInflow: Double,
    val uncatOutflow: Double
)

@Composable
private fun UncategorizedToolbarSection(
    activeFilter: SandboxRowFilter,
    groupByCleanDescription: Boolean,
    isMultiSelectMode: Boolean,
    onFilterSelected: (SandboxRowFilter) -> Unit,
    onToggleGroupByCleanDescription: () -> Unit,
    onToggleMultiSelectMode: () -> Unit,
    onRerunAutoMatch: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val uncatFilters = remember {
                listOf(
                    SandboxRowFilter.ALL to "All",
                    SandboxRowFilter.DUPLICATES to "Dups",
                    SandboxRowFilter.INFLOW to "Inflow",
                    SandboxRowFilter.OUTFLOW to "Outflow"
                )
            }
            uncatFilters.forEach { (filter, label) ->
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { onFilterSelected(filter) },
                    label = {
                        Text(
                            label,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = groupByCleanDescription,
                onClick = onToggleGroupByCleanDescription,
                label = {
                    Text(
                        "Group",
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            )
            if (!groupByCleanDescription) {
                FilterChip(
                    selected = isMultiSelectMode,
                    onClick = onToggleMultiSelectMode,
                    label = {
                        Text(
                            "Select",
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
            TextButton(onClick = onRerunAutoMatch) {
                Text(
                    "Re-run Rules",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun SandboxReconciliationPanel(
    selectedAccountFilterId: Long?,
    statementClosingBalanceInput: String,
    targetAccountBalance: Double,
    scopedReadyInflow: Double,
    scopedReadyOutflow: Double,
    privacyFormatter: com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter,
    onClosingBalanceInputChange: (String) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    if (selectedAccountFilterId == null) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Select a specific account above to reconcile against its closing balance.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(10.dp)
            )
        }
        return
    }
    val enteredClosing = remember(statementClosingBalanceInput) {
        FinancialMathUtils.parseDecimalInput(statementClosingBalanceInput)
            ?.takeIf { it.isFinite() }
    }
    val projectedBalance = targetAccountBalance + scopedReadyInflow - scopedReadyOutflow
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = statementClosingBalanceInput,
                onValueChange = onClosingBalanceInputChange,
                label = { Text("Closing balance") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Projected (Ready): ${privacyFormatter.formatExact(projectedBalance)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (enteredClosing != null) {
                    val diff = enteredClosing - projectedBalance
                    val isReconciled = abs(diff) < 0.01
                    Text(
                        text = if (isReconciled) "Reconciled" else "Diff: ${
                            privacyFormatter.formatExact(diff)
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isReconciled) finColors.income else finColors.gold
                    )
                }
            }
        }
    }
}
