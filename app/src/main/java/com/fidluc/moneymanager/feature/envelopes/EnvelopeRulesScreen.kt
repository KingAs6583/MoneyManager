package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.EmptyStateView
import com.fidluc.moneymanager.core.ui.components.FeatureInfoBottomSheet
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Dedicated Full-Screen Screen for visualizing and managing Envelope Allocation Rules
 * grouped by Income Category (Salary, Dividends, Trading, Freelance, etc.).
 * Zero popup alerts, zero emojis, 100% full-screen navigation with clear Back Arrow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnvelopeRulesScreen(
    viewModel: EnvelopeRulesViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCreateRule: (categoryId: Long?, ruleId: Long?) -> Unit,
    modifier: Modifier = Modifier,
    initialExpandedCategoryId: Long? = null
) {
    val categoryRulesItems by viewModel.categoryRulesItems.collectAsStateWithLifecycle()
    val envelopes by viewModel.envelopes.collectAsStateWithLifecycle()
    val envelopeMap = remember(envelopes) { envelopes.associateBy { it.id } }

    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors
    val expandedStates = remember { mutableStateMapOf<Long, Boolean>() }
    val listState = rememberLazyListState()
    var hasInitializedExpanded by remember(initialExpandedCategoryId) { mutableStateOf(false) }
    var hasAutoScrolled by remember(initialExpandedCategoryId) { mutableStateOf(false) }
    var rulePendingDelete by remember { mutableStateOf<EnvelopeRuleEntity?>(null) }
    var showRulesInfoSheet by remember { mutableStateOf(false) }

    if (showRulesInfoSheet) {
        FeatureInfoBottomSheet(
            topic = HelpTopic.ENVELOPE_ALLOCATION_RULES,
            onDismissRequest = { showRulesInfoSheet = false }
        )
    }

    LaunchedEffect(initialExpandedCategoryId) {
        if (initialExpandedCategoryId != null && initialExpandedCategoryId > 0L && !hasInitializedExpanded) {
            expandedStates[initialExpandedCategoryId] = true
            hasInitializedExpanded = true
        }
    }

    LaunchedEffect(initialExpandedCategoryId, categoryRulesItems) {
        if (initialExpandedCategoryId != null && initialExpandedCategoryId > 0L &&
            !hasAutoScrolled && categoryRulesItems.isNotEmpty()
        ) {
            val targetIndex = categoryRulesItems.indexOfFirst {
                it.category.id == initialExpandedCategoryId
            }
            if (targetIndex >= 0) {
                // +1 accounts for the informational overview banner item above the category cards.
                listState.animateScrollToItem(targetIndex + 1)
                hasAutoScrolled = true
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    rulePendingDelete?.let { rule ->
        ConfirmationDialog(
            title = "Delete Allocation Rule",
            message = "Are you sure you want to permanently delete this income distribution rule?",
            confirmButtonText = "Delete",
            isDestructive = true,
            onConfirm = {
                if (viewModel.deleteRule(rule)) {
                    rulePendingDelete = null
                }
            },
            onDismiss = { rulePendingDelete = null }
        )
    }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = "Envelope Allocation Rules",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = { showRulesInfoSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "About Allocation Rules",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onNavigateToCreateRule(null, null) },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New Rule", fontWeight = FontWeight.Bold) },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(16.dp)
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = screenListContentPadding(hasFab = true),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Informational Overview Banner
            item(key = "rules_info_banner", contentType = "info_banner") {
                FinanceCard(contentPadding = 14.dp) {
                    Column {
                        Text(
                            text = "AUTOMATED INCOME SPLITTING",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Rules execute automatically when recording an income transaction in that category. Fixed deductions occur first, followed by percentage splits. Unallocated funds remain in liquid cash.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            if (categoryRulesItems.isEmpty()) {
                item(key = "rules_empty_state", contentType = "empty_state") {
                    EmptyStateView(
                        title = "No Income Categories Found",
                        subtitle = "Create an Income Category first (e.g. Salary, Trading) to attach allocation rules.",
                        modifier = Modifier.padding(vertical = 32.dp)
                    )
                }
            } else {
                items(
                    items = categoryRulesItems,
                    key = { it.category.id },
                    contentType = { "category_rules_card" }
                ) { item ->
                    val isExpanded = expandedStates[item.category.id] ?: true
                    IncomeCategoryRulesCard(
                        categoryItem = item,
                        envelopeMap = envelopeMap,
                        isExpanded = isExpanded,
                        onToggleExpand = { expandedStates[item.category.id] = !isExpanded },
                        onAddRuleClick = { onNavigateToCreateRule(item.category.id, null) },
                        onEditRuleClick = { rule ->
                            onNavigateToCreateRule(
                                item.category.id,
                                rule.id
                            )
                        },
                        onDeleteRuleClick = { rule -> rulePendingDelete = rule },
                        onToggleRuleActive = { rule -> viewModel.toggleRuleActive(rule) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(64.dp)) }
        }
    }
}

@Composable
private fun IncomeCategoryRulesCard(
    categoryItem: IncomeCategoryRulesItem,
    envelopeMap: Map<Long, EnvelopeEntity>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onAddRuleClick: () -> Unit,
    onEditRuleClick: (EnvelopeRuleEntity) -> Unit,
    onDeleteRuleClick: (EnvelopeRuleEntity) -> Unit,
    onToggleRuleActive: (EnvelopeRuleEntity) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Card Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = categoryItem.category.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (categoryItem.rules.isNotEmpty()) finColors.walletBlue.copy(
                                alpha = 0.12f
                            ) else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "${categoryItem.rules.size} ${if (categoryItem.rules.size == 1) "rule" else "rules"}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (categoryItem.rules.isNotEmpty()) finColors.walletBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (categoryItem.totalPercentage > 0.0) {
                            val displayPct = FinancialMathUtils.roundFiat(
                                categoryItem.totalPercentage
                            )
                            Text(
                                text = "Total Split: $displayPct%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (categoryItem.totalPercentage <= 100.0) finColors.income else finColors.expense
                            )
                        }
                        if (categoryItem.totalFixed > 0.0) {
                            Text(
                                text = "Fixed Deductions: ${formatter.format(categoryItem.totalFixed)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val roundedPct = FinancialMathUtils.roundFiat(categoryItem.totalPercentage)
                    if (categoryItem.totalPercentage > 100.0 + 1e-6 && roundedPct > 100.0) {
                        Surface(
                            color = finColors.coral.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = "Warning: Total active percentage rules sum to $roundedPct%. Allocations will be capped at remaining cash.",
                                style = MaterialTheme.typography.bodySmall,
                                color = finColors.coral,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (categoryItem.rules.isEmpty()) {
                        Text(
                            text = "No allocation rules configured for this category.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        categoryItem.rules.forEach { rule ->
                            val targetEnvelope = envelopeMap[rule.envelopeId]
                            val spilloverEnvelope =
                                rule.spilloverEnvelopeId?.let { spId -> envelopeMap[spId] }

                            RuleItemCard(
                                rule = rule,
                                targetEnvelope = targetEnvelope,
                                spilloverEnvelope = spilloverEnvelope,
                                onEditClick = { onEditRuleClick(rule) },
                                onDeleteClick = { onDeleteRuleClick(rule) },
                                onToggleActive = { onToggleRuleActive(rule) }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onAddRuleClick,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 40.dp)
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "Add Rule for ${categoryItem.category.name}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun RuleItemCard(
    rule: EnvelopeRuleEntity,
    targetEnvelope: EnvelopeEntity?,
    spilloverEnvelope: EnvelopeEntity?,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onToggleActive: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (rule.isActive) 0.5f else 0.2f),
        onClick = onEditClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Row 1: Priority badge + full-width target envelope name (readable at 720p @ 1.5x)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (rule.isActive) finColors.walletBlue.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .widthIn(min = 28.dp)
                        .heightIn(min = 28.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "#${rule.priority}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            color = if (rule.isActive) finColors.walletBlue else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = targetEnvelope?.name ?: "Envelope #${rule.envelopeId}",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (rule.isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 2: Allocation summary on left + Edit / Delete / Switch actions on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (rule.ruleType) {
                            RuleType.FIXED_AMOUNT -> "Fixed: ${formatter.format(rule.allocationValue)}"
                            RuleType.PERCENTAGE -> {
                                val pctText = com.fidluc.moneymanager.core.utils.formatFixed(
                                    rule.allocationValue,
                                    2
                                ).trimEnd('0').trimEnd('.')
                                "$pctText% of Income"
                            }
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (rule.isActive) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (spilloverEnvelope != null) {
                        Text(
                            text = "→ ${spilloverEnvelope.name}",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Rule",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete Rule",
                            tint = finColors.expense.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Switch(
                        checked = rule.isActive,
                        onCheckedChange = { onToggleActive() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.surface,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.scale(0.85f)
                    )
                }
            }
        }
    }
}
