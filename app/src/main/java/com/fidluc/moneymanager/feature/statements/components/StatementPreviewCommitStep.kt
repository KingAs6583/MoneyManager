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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.core.ui.icons.AccountBalance
import com.fidluc.moneymanager.core.ui.icons.AccountBalanceWallet
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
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
import java.util.Date
import kotlin.math.abs

/**
 * Step 4: Account-Scoped, SQL-Paginated 2-Tab Sandbox ('Ready Preview' & 'Uncategorized').
 * Backed by LazyColumn virtualization and compact Room query tuples to keep RAM & GC flat.
 */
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
    advancedOptionsEnabled: Boolean,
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
    onToggleAdvancedOptions: () -> Unit,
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
    readyCategoryBreakdown: List<SandboxCategoryBreakdownTuple> = emptyList(),
    readyCategoryFilterId: Long? = null,
    groupByCleanDescription: Boolean = false,
    uncategorizedGroups: List<SandboxDescriptionGroup> = emptyList(),
    onSelectReadyCategoryFilter: (Long?) -> Unit = {},
    onToggleGroupByCleanDescription: () -> Unit = {},
    onUnclassifySelectedRows: (List<Long>) -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    val privacyFormatter = LocalFinancialPrivacyFormatter.current

    val scopedSummaries = remember(accountSummaries, selectedAccountFilterId) {
        if (selectedAccountFilterId != null) {
            accountSummaries.filter { it.accountId == selectedAccountFilterId }
        } else {
            accountSummaries
        }
    }
    val allTotalCount = remember(accountSummaries) { accountSummaries.sumOf { it.totalCount } }
    val scopedTotalCount = remember(scopedSummaries) { scopedSummaries.sumOf { it.totalCount } }
    val scopedReadyCount = remember(scopedSummaries) { scopedSummaries.sumOf { it.readyCount } }
    val scopedUncatCount =
        remember(scopedSummaries) { scopedSummaries.sumOf { it.uncategorizedCount } }
    val scopedDupCount = remember(scopedSummaries) { scopedSummaries.sumOf { it.duplicateCount } }
    val scopedReadyInflow = remember(scopedSummaries) { scopedSummaries.sumOf { it.readyInflow } }
    val scopedReadyOutflow = remember(scopedSummaries) { scopedSummaries.sumOf { it.readyOutflow } }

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
                FilterChip(
                    selected = false,
                    onClick = onOpenRulesScreen,
                    modifier = Modifier.weight(1f),
                    label = {
                        Text(
                            "Rules ($merchantRulesCount)",
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
                FilterChip(
                    selected = false,
                    onClick = onRecheckDuplicates,
                    modifier = Modifier.weight(1f),
                    label = {
                        Text("Check Dups", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                )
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
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ready",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$scopedReadyCount",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (scopedReadyCount > 0) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Inflow",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "+${privacyFormatter.formatOverview(scopedReadyInflow)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.income,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "Outflow",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "-${privacyFormatter.formatOverview(scopedReadyOutflow)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.rose,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                        Text(
                            text = "LEDGER TITLE STYLE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatementSandboxRepository.LedgerTitleMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = ledgerTitleMode == mode,
                                    onClick = { onSetLedgerTitleMode(mode) },
                                    label = {
                                        Text(
                                            mode.label,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)) {
                                Text(
                                    text = "Save full bank narration in Notes",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (includeRawInNotesForClassified) {
                                        "Ledger Title stays clean; full CSV description saved inside Notes."
                                    } else {
                                        "Omits raw CSV narration from Notes; keeps only Ref & Import source."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = includeRawInNotesForClassified,
                                onCheckedChange = { onToggleIncludeRawInNotesDefault(true) }
                            )
                        }

                        Button(
                            onClick = onCommitReadyClick,
                            enabled = scopedReadyCount > 0,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text(
                                text = "Move Ready ($scopedReadyCount) to Ledger",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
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
                                        tint = finColors.gold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "$scopedDupCount calendar-date/exact duplicates flagged.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = finColors.gold,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = finColors.gold.copy(alpha = 0.25f),
                                    modifier = Modifier.clickable { onRemoveDuplicates() }
                                ) {
                                    Text(
                                        text = "Remove Dups",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.gold,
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
                        FilterChip(
                            selected = false,
                            onClick = onRerunAutoMatch,
                            label = {
                                Text(
                                    "Re-run Rules",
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
                        FilterChip(
                            selected = advancedOptionsEnabled,
                            onClick = onToggleAdvancedOptions,
                            label = {
                                Text(
                                    "Reconcile",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Keep bank narration in Notes (Uncategorized)",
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

                    if (advancedOptionsEnabled && selectedAccountFilterId != null) {
                        val enteredClosing = remember(statementClosingBalanceInput) {
                            statementClosingBalanceInput.trim().toDoubleOrNull()
                        }
                        val projectedBalance =
                            targetAccountBalance + scopedReadyInflow - scopedReadyOutflow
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
                                    label = { Text("Statement Closing Balance (Optional)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Projected (Ready): ${
                                            privacyFormatter.formatExact(
                                                projectedBalance
                                            )
                                        }",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (enteredClosing != null) {
                                        val diff = enteredClosing - projectedBalance
                                        val isReconciled = abs(diff) < 0.01
                                        Text(
                                            text = if (isReconciled) "Reconciled" else "Diff: ${
                                                privacyFormatter.formatExact(
                                                    diff
                                                )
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
                items(uncategorizedGroups, key = { "grp_${it.patternKey}" }) { group ->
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
                            val dateText = previewRowDateFormat.get()!!.format(Date(row.timestamp))
                            onOpenClassifier(
                                SandboxClassificationTarget(
                                    title = row.description,
                                    subtitle = "$dateText · $amt",
                                    stagedIds = listOf(row.id),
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
                                    timestamp = row.timestamp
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
            items(pagedRows, key = { it.id }) { row ->
                SandboxTupleRowCard(
                    row = row,
                    isReadyPreviewTab = activeTab == SandboxTab.READY_PREVIEW,
                    ledgerTitleMode = ledgerTitleMode,
                    isMultiSelectMode = isMultiSelectMode,
                    isBulkSelected = row.id in selectedStagedIds,
                    onToggleBulkSelect = { onToggleBulkRowSelect(row.id) },
                    onToggleIncluded = { onToggleRowIncluded(row.id, row.isSelectedForMove) },
                    onOpenClassifier = {
                        val isExp = row.debitAmount > 0.0 || row.creditAmount == 0.0
                        val amt = if (isExp) "-${privacyFormatter.formatExact(row.debitAmount)}"
                        else "+${privacyFormatter.formatExact(row.creditAmount)}"
                        val dateText = previewRowDateFormat.get()!!.format(Date(row.timestamp))
                        onOpenClassifier(
                            SandboxClassificationTarget(
                                title = row.description,
                                subtitle = "$dateText · $amt",
                                stagedIds = listOf(row.id),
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
                                timestamp = row.timestamp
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
                if (activeTab == SandboxTab.UNCATEGORIZED && scopedTotalCount > 0) {
                    OutlinedButton(
                        onClick = onCommitRemainingUncatClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Move Uncategorized ($scopedTotalCount)",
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
}
