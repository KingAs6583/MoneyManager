package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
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
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.dao.SandboxCategoryBreakdownTuple
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.feature.statements.SandboxClassificationTarget
import com.fidluc.moneymanager.feature.statements.SandboxDescriptionGroup
import com.fidluc.moneymanager.feature.statements.SandboxRowFilter
import com.fidluc.moneymanager.feature.statements.SandboxTab
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.util.Locale
import kotlin.math.abs

/**
 * Step 4: Account-Scoped, SQL-Paginated 2-Tab Sandbox ('Ready Preview' & 'Uncategorized').
 * Compact filter row (Account sheet + Date month-pill sheet), unified single checkbox per row,
 * Config bottom sheet with 3-row live preview, and sticky bottom CTA bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementPreviewCommitStep(
    accountSummaries: ImmutableList<SandboxAccountSummaryTuple>,
    selectedAccountFilterId: Long?,
    activeTab: SandboxTab,
    pagedRows: ImmutableList<StagedSandboxRowTuple>,
    hasMoreRows: Boolean,
    ledgerTitleMode: StatementSandboxRepository.LedgerTitleMode,
    includeRawInNotesForClassified: Boolean,
    includeRawInNotesForUncategorized: Boolean,
    searchQuery: String,
    activeFilter: SandboxRowFilter,
    selectedStagedIds: Set<Long>,
    statementClosingBalanceInput: String,
    targetAccountBalance: Double,
    triagePendingCount: Int,
    onSelectAccountFilter: (Long?) -> Unit,
    onSelectTab: (SandboxTab) -> Unit,
    onLoadMoreClick: () -> Unit,
    onSetLedgerTitleMode: (StatementSandboxRepository.LedgerTitleMode) -> Unit,
    onToggleIncludeRawInNotesDefault: (isClassifiedTab: Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelected: (SandboxRowFilter) -> Unit,
    onToggleBulkRowSelect: (Long) -> Unit,
    onSelectAllVisible: (List<Long>) -> Unit,
    onClearBulkSelection: () -> Unit,
    onClosingBalanceInputChange: (String) -> Unit,
    onRerunAutoMatch: () -> Unit,
    onOpenTriageClick: () -> Unit,
    onDiscardSelectedRows: (List<Long>) -> Unit,
    onOpenClassifier: (SandboxClassificationTarget) -> Unit,
    onRemoveDuplicates: () -> Unit,
    onCommitReadyClick: () -> Unit,
    onCommitRemainingUncatClick: () -> Unit,
    modifier: Modifier = Modifier,
    scopedAccountSummaries: ImmutableList<SandboxAccountSummaryTuple> = accountSummaries,
    readyCategoryBreakdown: ImmutableList<SandboxCategoryBreakdownTuple> = persistentListOf(),
    readyCategoryFilterId: Long? = null,
    groupByCleanDescription: Boolean = false,
    uncategorizedGroups: ImmutableList<SandboxDescriptionGroup> = persistentListOf(),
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

    var showAccountFilterSheet by remember { mutableStateOf(false) }
    var showDateFilterSheet by remember { mutableStateOf(false) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    var showCategoryFilterSheet by remember { mutableStateOf(false) }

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
    val selectedAccountSummary = remember(accountSummaries, selectedAccountFilterId) {
        accountSummaries.firstOrNull { it.accountId == selectedAccountFilterId }
    }
    val scopedMinTimestamp = remember(accountBoundsSummaries) {
        accountBoundsSummaries.mapNotNull { it.minTimestamp }.minOrNull()
    }
    val scopedMaxTimestamp = remember(accountBoundsSummaries) {
        accountBoundsSummaries.mapNotNull { it.maxTimestamp }.maxOrNull()
    }
    val monthPills = remember(
        showDateFilterSheet,
        dateRangeStartMillis,
        dateRangeEndMillis,
        scopedMinTimestamp,
        scopedMaxTimestamp
    ) {
        if (scopedMinTimestamp != null && scopedMaxTimestamp != null && (showDateFilterSheet || dateRangeStartMillis != null || dateRangeEndMillis != null)) {
            buildMonthQuickPills(scopedMinTimestamp, scopedMaxTimestamp)
        } else {
            persistentListOf()
        }
    }
    val dateFilterLabel = remember(dateRangeStartMillis, dateRangeEndMillis, monthPills) {
        formatActiveDateFilterLabel(dateRangeStartMillis, dateRangeEndMillis, monthPills)
    }
    val isDateFiltered = dateRangeStartMillis != null || dateRangeEndMillis != null

    val scopedStats = remember(scopedSummaries) {
        var ready = 0
        var uncat = 0
        var dup = 0
        var readyIn = 0.0
        var readyOut = 0.0
        var uncatIn = 0.0
        var uncatOut = 0.0
        for (s in scopedSummaries) {
            ready += s.readyCount
            uncat += s.uncategorizedCount
            dup += s.duplicateCount
            readyIn += s.readyInflow
            readyOut += s.readyOutflow
            uncatIn += s.uncatInflow
            uncatOut += s.uncatOutflow
        }
        ScopedSandboxStats(
            readyCount = ready,
            uncatCount = uncat,
            dupCount = dup,
            readyInflow = readyIn,
            readyOutflow = readyOut,
            uncatInflow = uncatIn,
            uncatOutflow = uncatOut
        )
    }

    val visibleStagedIds = remember(pagedRows) { pagedRows.map { it.id } }
    val selectedCount = selectedStagedIds.size
    val hasActiveSelection = selectedCount > 0
    val selectedCategoryName = remember(readyCategoryBreakdown, readyCategoryFilterId) {
        readyCategoryBreakdown.firstOrNull { it.categoryId == readyCategoryFilterId }?.categoryName
    }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (triagePendingCount > 0) {
                item(key = "triage_banner", contentType = "banner") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$triagePendingCount Charges/EMIs/Income/Bills ready in Triage",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            TextButton(
                                onClick = onOpenTriageClick,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    "Run",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (accountSummaries.isNotEmpty() || isDateFiltered || (scopedMinTimestamp != null && scopedMaxTimestamp != null)) {
                item(key = "compact_filter_row", contentType = "filter_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (accountSummaries.isNotEmpty()) {
                            val accLabel = selectedAccountSummary?.let {
                                "${it.accountName} (${it.totalCount})"
                            } ?: "All Accounts ($allTotalCount)"
                            OutlinedButton(
                                onClick = { showAccountFilterSheet = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AccountBalance,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = accLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        if (isDateFiltered || (scopedMinTimestamp != null && scopedMaxTimestamp != null)) {
                            OutlinedButton(
                                onClick = { showDateFilterSheet = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DateRange,
                                    contentDescription = null,
                                    tint = if (isDateFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = dateFilterLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (isDateFiltered) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isDateFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = if (isDateFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "sandbox_tabs", contentType = "tabs") {
                PrimaryTabRow(
                    selectedTabIndex = if (activeTab == SandboxTab.READY_PREVIEW) 0 else 1
                ) {
                    Tab(
                        selected = activeTab == SandboxTab.READY_PREVIEW,
                        onClick = { onSelectTab(SandboxTab.READY_PREVIEW) },
                        text = {
                            Text(
                                text = "Ready Preview (${scopedStats.readyCount})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                    Tab(
                        selected = activeTab == SandboxTab.UNCATEGORIZED,
                        onClick = { onSelectTab(SandboxTab.UNCATEGORIZED) },
                        text = {
                            Text(
                                text = "Uncategorized (${scopedStats.uncatCount})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            if (activeTab == SandboxTab.READY_PREVIEW) {
                item(key = "ready_preview_controls", contentType = "summary_strip") {
                    SandboxReadyPreviewControlsCard(
                        scopedReadyCount = scopedStats.readyCount,
                        scopedReadyInflow = scopedStats.readyInflow,
                        scopedReadyOutflow = scopedStats.readyOutflow,
                        privacyFormatter = privacyFormatter,
                        onOpenConfigSheet = onToggleImportOptions,
                        showReconciliationToggle = selectedAccountFilterId != null,
                        reconciliationContent = {
                            SandboxReconciliationPanel(
                                selectedAccountFilterId = selectedAccountFilterId,
                                statementClosingBalanceInput = statementClosingBalanceInput,
                                targetAccountBalance = targetAccountBalance,
                                scopedReadyInflow = scopedStats.readyInflow,
                                scopedReadyOutflow = scopedStats.readyOutflow,
                                privacyFormatter = privacyFormatter,
                                onClosingBalanceInputChange = onClosingBalanceInputChange
                            )
                        }
                    )
                }

                item(key = "ready_search_and_filter", contentType = "search_row") {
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
                            if (readyCategoryBreakdown.isNotEmpty()) {
                                FilterChip(
                                    selected = readyCategoryFilterId != null,
                                    onClick = { showCategoryFilterSheet = true },
                                    label = {
                                        Text(
                                            text = selectedCategoryName
                                                ?: "All Cats (${readyCategoryBreakdown.size})",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }

                        if (hasActiveSelection) {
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
                item(key = "uncategorized_controls", contentType = "uncat_controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (scopedStats.dupCount > 0) {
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
                                            text = "${scopedStats.dupCount} duplicate(s) flagged (exact/possible).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = finColors.onGoldContainer,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Surface(
                                        onClick = onRemoveDuplicates,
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
                                            overflow = TextOverflow.Ellipsis,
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
                            onFilterSelected = onFilterSelected,
                            onToggleGroupByCleanDescription = onToggleGroupByCleanDescription,
                            onRerunAutoMatch = onRerunAutoMatch
                        )

                        if (hasActiveSelection) {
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
                    item(key = "empty_grouped_state", contentType = "empty_state") {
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
                                        title = group.displayTitle,
                                        subtitle = "${group.rowCount} matching rows · $totalAmt",
                                        stagedIds = group.stagedIds,
                                        isExpense = group.isMajorityExpense,
                                        suggestedKeyword = group.patternKey,
                                        accountName = group.rows.firstOrNull()?.accountName.orEmpty(),
                                        initialRememberRule = true
                                    )
                                )
                            },
                            onOpenRowClassifier = { row ->
                                val isExp = row.debitAmount > 0.0 || row.creditAmount == 0.0
                                val amt =
                                    if (isExp) "-${privacyFormatter.formatExact(row.debitAmount)}"
                                    else "+${privacyFormatter.formatExact(row.creditAmount)}"
                                val dateText =
                                    DateUtils.formatDate(
                                        row.timestamp,
                                        dateFormatPattern,
                                        Locale.US
                                    )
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
                                        matchSource = row.matchSource,
                                        initialRememberRule = defaultRememberRuleForRow(row.suggestedCategoryId)
                                    )
                                )
                            }
                        )
                    }
                }
            } else if (pagedRows.isEmpty()) {
                item(key = "empty_tab_state", contentType = "empty_state") {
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
                    val isRowSelected = row.id in selectedStagedIds
                    SandboxTupleRowCard(
                        row = row,
                        isReadyPreviewTab = activeTab == SandboxTab.READY_PREVIEW,
                        ledgerTitleMode = ledgerTitleMode,
                        isSelected = isRowSelected,
                        hasActiveSelection = hasActiveSelection,
                        onToggleSelect = { onToggleBulkRowSelect(row.id) },
                        onMoveToUncategorized = if (activeTab == SandboxTab.READY_PREVIEW) {
                            { onUnclassifySelectedRows(listOf(row.id)) }
                        } else null,
                        onIgnoreRow = { onDiscardSelectedRows(listOf(row.id)) },
                        onAttachToExisting = if (row.matchedJournalId != null && row.duplicateStatus != StagedDuplicateStatus.NONE) {
                            { onAttachDuplicateToExisting(row.id) }
                        } else null,
                        onOpenClassifier = { forceKeepRule ->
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
                                    matchSource = row.matchSource,
                                    initialRememberRule = if (forceKeepRule) {
                                        false
                                    } else {
                                        defaultRememberRuleForRow(row.suggestedCategoryId)
                                    }
                                )
                            )
                        }
                    )
                }
            }

            if (hasMoreRows && !(activeTab == SandboxTab.UNCATEGORIZED && groupByCleanDescription)) {
                item(key = "load_more_footer", contentType = "footer") {
                    OutlinedButton(
                        onClick = onLoadMoreClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Load More Rows (+60)")
                    }
                }
            }
        }

        // Single sticky bottom CTA bar (no duplicate Back / Save / Reset footer row)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (activeTab == SandboxTab.READY_PREVIEW) {
                val ctaEnabled =
                    if (hasActiveSelection) selectedCount > 0 else scopedStats.readyCount > 0
                val ctaText = if (hasActiveSelection) {
                    "Import Selected ($selectedCount)"
                } else {
                    "Import All Ready (${scopedStats.readyCount})"
                }
                Button(
                    onClick = onCommitReadyClick,
                    enabled = ctaEnabled,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = ctaText,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                if (scopedStats.uncatCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "In: ${privacyFormatter.formatExact(scopedStats.uncatInflow)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.income
                        )
                        Text(
                            text = "Out: ${privacyFormatter.formatExact(scopedStats.uncatOutflow)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.expense
                        )
                    }
                }
                val ctaText = if (hasActiveSelection) {
                    "Commit Selected ($selectedCount)"
                } else {
                    "Commit as Uncategorized (${scopedStats.uncatCount})"
                }
                OutlinedButton(
                    onClick = onCommitRemainingUncatClick,
                    enabled = if (hasActiveSelection) selectedCount > 0 else scopedStats.uncatCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = ctaText,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showAccountFilterSheet) {
        SandboxAccountFilterSheet(
            accountSummaries = accountSummaries,
            selectedAccountFilterId = selectedAccountFilterId,
            onSelectAccount = onSelectAccountFilter,
            onDismiss = { showAccountFilterSheet = false }
        )
    }

    if (showDateFilterSheet) {
        SandboxDateFilterSheet(
            monthPills = monthPills,
            dateRangeStartMillis = dateRangeStartMillis,
            dateRangeEndMillis = dateRangeEndMillis,
            onSelectDateRange = onDateRangeChange,
            onClearDateRange = onClearDateRange,
            onOpenCustomRangePicker = { showDateRangePicker = true },
            onDismiss = { showDateFilterSheet = false }
        )
    }

    if (showCategoryFilterSheet) {
        SandboxCategoryBreakdownSheet(
            categories = readyCategoryBreakdown,
            selectedCategoryId = readyCategoryFilterId,
            scopedReadyCount = scopedStats.readyCount,
            onSelectCategory = onSelectReadyCategoryFilter,
            onDismiss = { showCategoryFilterSheet = false }
        )
    }

    if (showImportOptions) {
        SandboxImportConfigSheet(
            ledgerTitleMode = ledgerTitleMode,
            includeRawInNotesForClassified = includeRawInNotesForClassified,
            includeRawInNotesForUncategorized = includeRawInNotesForUncategorized,
            stagedRows = pagedRows,
            onSetLedgerTitleMode = onSetLedgerTitleMode,
            onToggleIncludeRawInNotesDefault = onToggleIncludeRawInNotesDefault,
            onDismiss = onToggleImportOptions
        )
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
    onFilterSelected: (SandboxRowFilter) -> Unit,
    onToggleGroupByCleanDescription: () -> Unit,
    onRerunAutoMatch: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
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
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
        FilterChip(
            selected = groupByCleanDescription,
            onClick = onToggleGroupByCleanDescription,
            label = {
                Text(
                    "Group",
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        )
        TextButton(onClick = onRerunAutoMatch) {
            Text(
                "Re-run Rules",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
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
    if (selectedAccountFilterId == null) return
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
