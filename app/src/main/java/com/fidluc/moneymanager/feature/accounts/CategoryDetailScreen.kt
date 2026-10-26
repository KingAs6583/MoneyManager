package com.fidluc.moneymanager.feature.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDetailScreen(
    viewModel: CategoryDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    onNavigateToEditCategory: (categoryId: Long) -> Unit = {},
    onNavigateToCategoryDetail: (categoryId: Long) -> Unit = {},
    onNavigateToCreateSubcategory: (parentId: Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val summaryState by viewModel.summaryUiState.collectAsStateWithLifecycle()
    val envelopeRulesState by viewModel.envelopeRulesUiState.collectAsStateWithLifecycle()
    val transactions by viewModel.transactionsUiState.collectAsStateWithLifecycle()
    val categoryAccountMap by viewModel.categoryAccountMap.collectAsStateWithLifecycle()
    val selectedFilterAccountId by viewModel.selectedFilterAccountId.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var showAddRuleSheet by remember { mutableStateOf(false) }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        summaryState.category?.name ?: "Category Details",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    summaryState.category?.let { category ->
                        IconButton(onClick = { onNavigateToEditCategory(category.id) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Category")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Overview Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            AccountAvatar(
                                name = summaryState.category?.name ?: "Category",
                                size = 48.dp
                            )
                            Column {
                                Text(
                                    text = summaryState.category?.name ?: "",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (summaryState.isIncome) {
                                        if (summaryState.isParentCategory) "Income Category - ${summaryState.subcategories.size} Subcategories" else "Income Stream"
                                    } else {
                                        if (summaryState.isParentCategory) "Expense Category - ${summaryState.subcategories.size} Subcategories" else "Expense Category"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (summaryState.isIncome) finColors.income else finColors.expense
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (summaryState.isParentCategory) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column {
                                    Text(
                                        text = if (summaryState.isIncome) "TOTAL GROUP INCOME" else "TOTAL GROUP SPENT",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        letterSpacing = 1.sp
                                    )
                                    Text(
                                        text = formatter.format(summaryState.groupTotalBalance),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (summaryState.isIncome) finColors.income else finColors.expense
                                    )
                                }
                                if (summaryState.directBalance > 0.0) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "DIRECT",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = formatter.format(summaryState.directBalance),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = if (summaryState.isIncome) "TOTAL RECEIVED" else "TOTAL SPENT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = formatter.format(summaryState.directBalance),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (summaryState.isIncome) finColors.income else finColors.expense
                            )
                        }
                    }
                }
            }

            // Subcategories Breakdown Section (Compact Cards)
            if (summaryState.isParentCategory && summaryState.subcategories.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(
                            title = "Subcategories Breakdown",
                            badgeText = "${summaryState.subcategories.size}"
                        )
                        OutlinedButton(
                            onClick = {
                                summaryState.category?.let {
                                    onNavigateToCreateSubcategory(
                                        it.id
                                    )
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Subcategory", fontSize = 11.sp)
                        }
                    }
                }

                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        summaryState.subcategories.forEach { sub ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToCategoryDetail(sub.accountId) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        AccountAvatar(name = sub.name, size = 32.dp)
                                        Column {
                                            Text(
                                                text = sub.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${
                                                    String.format(
                                                        Locale.US,
                                                        "%.1f",
                                                        sub.percentageOfParent
                                                    )
                                                }% of total",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = formatter.format(sub.balance),
                                            style = MaterialTheme.financialTypography.small,
                                            color = if (summaryState.isIncome) finColors.income else finColors.expense
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "Drill Down",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Envelope Allocation Rules Section (For Income Categories like Salary)
            if (summaryState.isIncome) {
                item {
                    CategoryEnvelopeRulesCard(
                        viewModel = viewModel,
                        rulesState = envelopeRulesState,
                        onAddRuleClick = { showAddRuleSheet = true }
                    )
                }
            }

            // Transactions Section with Roll-up Filter Chips
            item {
                SectionHeader(
                    title = "Transactions",
                    badgeText = "${transactions.size} records"
                )
            }

            // Filter Chips when parent category has subcategories
            if (summaryState.isParentCategory && summaryState.subcategories.isNotEmpty()) {
                item {
                    val scrollState = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedFilterAccountId == null,
                            onClick = { viewModel.setFilterAccountId(null) },
                            label = { Text("All (Roll-up)", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (summaryState.isIncome) finColors.income.copy(
                                    alpha = 0.15f
                                ) else finColors.expense.copy(alpha = 0.15f)
                            )
                        )

                        if (summaryState.directBalance > 0.0) {
                            FilterChip(
                                selected = selectedFilterAccountId == summaryState.category?.id,
                                onClick = { viewModel.setFilterAccountId(summaryState.category?.id) },
                                label = { Text("Direct Only", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer
                                )
                            )
                        }

                        summaryState.subcategories.forEach { sub ->
                            FilterChip(
                                selected = selectedFilterAccountId == sub.accountId,
                                onClick = { viewModel.setFilterAccountId(sub.accountId) },
                                label = { Text(sub.name, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer
                                )
                            )
                        }
                    }
                }
            }

            if (transactions.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No transactions found under this category.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(transactions, key = { "cat_tx_${it.journal.id}" }) { item ->
                    StandardTransactionCard(
                        transaction = item,
                        accountMap = categoryAccountMap,
                        allowExpand = true,
                        onCardClick = { onNavigateToTransactionDetail(item.journal.id) },
                        onDetailClick = { onNavigateToTransactionDetail(item.journal.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(40.dp)) }
        }
    }

    // Modal: Add Envelope Allocation Rule
    if (showAddRuleSheet) {
        AddEnvelopeRuleSheet(
            viewModel = viewModel,
            onDismiss = { showAddRuleSheet = false },
            onConfirm = { envelopeId, percent ->
                viewModel.saveAllocationRule(envelopeId, percent)
                showAddRuleSheet = false
            }
        )
    }
}

@Composable
private fun CategoryEnvelopeRulesCard(
    viewModel: CategoryDetailViewModel,
    rulesState: CategoryEnvelopeRulesUiState,
    onAddRuleClick: () -> Unit
) {
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, finColors.income.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ENVELOPE ALLOCATION RULES",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = finColors.income,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Auto-distribute % when income is received",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onAddRuleClick,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Rule", fontSize = 11.sp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (rulesState.envelopeRules.isEmpty()) {
                Text(
                    text = "No allocation rules configured yet. Tap 'Add Rule' to set % splits for envelopes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                rulesState.envelopeRules.forEach { rule ->
                    val envName =
                        rulesState.activeEnvelopes.firstOrNull { it.id == rule.envelopeId }?.name
                            ?: "Envelope #${rule.envelopeId}"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$envName: ${rule.allocationValue.toInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(
                            onClick = { viewModel.deleteRule(rule) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = finColors.expense,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddEnvelopeRuleSheet(
    viewModel: CategoryDetailViewModel,
    onDismiss: () -> Unit,
    onConfirm: (envelopeId: Long, percent: Double) -> Unit
) {
    val rulesState by viewModel.envelopeRulesUiState.collectAsStateWithLifecycle()
    val envelopes = rulesState.activeEnvelopes
    var selectedEnvelopeId by remember(envelopes) {
        mutableStateOf(
            envelopes.firstOrNull()?.id ?: 0L
        )
    }
    var percentText by remember { mutableStateOf("") }
    var envelopeExpanded by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Add Envelope Allocation Rule",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            ExposedDropdownMenuBox(
                expanded = envelopeExpanded,
                onExpandedChange = { envelopeExpanded = it }
            ) {
                val selectedEnv = envelopes.firstOrNull { it.id == selectedEnvelopeId }
                OutlinedTextField(
                    value = selectedEnv?.name ?: "Select Envelope",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Target Envelope") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = envelopeExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                ExposedDropdownMenu(
                    expanded = envelopeExpanded,
                    onDismissRequest = { envelopeExpanded = false }
                ) {
                    envelopes.forEach { env ->
                        DropdownMenuItem(
                            text = { Text(env.name) },
                            onClick = {
                                selectedEnvelopeId = env.id
                                envelopeExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = percentText,
                onValueChange = { percentText = it },
                label = { Text("Allocation Percentage (%)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            val percentVal = percentText.toDoubleOrNull() ?: 0.0
            val canConfirm = selectedEnvelopeId > 0L && percentVal > 0.0 && percentVal <= 100.0

            Button(
                onClick = { onConfirm(selectedEnvelopeId, percentVal) },
                enabled = canConfirm,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Save Rule", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
