package com.fidluc.moneymanager.feature.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDetailScreen(
    modifier: Modifier = Modifier,
    viewModel: CategoryDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    onNavigateToEditCategory: (categoryId: Long) -> Unit = {},
    onNavigateToCategoryDetail: (categoryId: Long, period: String, monthOffset: Int) -> Unit = { _, _, _ -> },
    onNavigateToCreateSubcategory: (parentId: Long) -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {}
) {
    val summaryState by viewModel.summaryUiState.collectAsStateWithLifecycle()
    val transactions by viewModel.transactionsUiState.collectAsStateWithLifecycle()
    val directTransactions by viewModel.directTransactionsUiState.collectAsStateWithLifecycle()
    val categoryAccountMap by viewModel.categoryAccountMap.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val subcategoryPalette = remember(finColors) {
        listOf(
            finColors.expense,
            finColors.income,
            finColors.walletBlue,
            finColors.gold,
            finColors.coral,
            finColors.transfer
        )
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var showOverflowMenu by remember { mutableStateOf(false) }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = summaryState.category?.name ?: "Category Details",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    summaryState.category?.let { category ->
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More Options",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TopBarOverflowMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                TopBarOverflowMenuItem(
                                    text = "Edit Category",
                                    icon = Icons.Default.Edit,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToEditCategory(category.id)
                                    }
                                )
                                TopBarOverflowMenuItem(
                                    text = "Add Subcategory",
                                    icon = Icons.Default.Add,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToCreateSubcategory(category.id)
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = screenListContentPadding(hasFab = false),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Compact Overview Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        // Row 1: Avatar, Name, Type label, and Period Selector Chips
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AccountAvatar(
                                name = summaryState.category?.name ?: "Category",
                                size = 42.dp,
                                customColor = if (summaryState.isIncome) finColors.income else finColors.expense
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = summaryState.category?.name ?: "",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (summaryState.isIncome) {
                                        if (summaryState.isParentCategory) "Income Category (${summaryState.subcategories.size} Subcategories)" else "Income Stream"
                                    } else {
                                        if (summaryState.isParentCategory) "Expense Category (${summaryState.subcategories.size} Subcategories)" else "Expense Category"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (summaryState.isIncome) finColors.income else finColors.expense
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Row 2: Period Selector Filter Chips + Month Stepper
                        val periodScrollState = rememberScrollState()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(periodScrollState),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CategoryPeriodScope.entries.forEach { scope ->
                                FilterChip(
                                    selected = summaryState.selectedPeriod == scope,
                                    onClick = { viewModel.setSelectedPeriod(scope) },
                                    label = { Text(scope.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (summaryState.isIncome) {
                                            finColors.income.copy(alpha = 0.15f)
                                        } else {
                                            finColors.expense.copy(alpha = 0.15f)
                                        }
                                    ),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                )
                            }
                        }

                        if (summaryState.selectedPeriod == CategoryPeriodScope.MONTH) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { viewModel.stepMonth(-1) },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "Previous Month",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = summaryState.monthLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val canGoNext = summaryState.monthOffset < 0
                                IconButton(
                                    onClick = { viewModel.stepMonth(1) },
                                    enabled = canGoNext,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            MaterialTheme.colorScheme.surfaceVariant.copy(
                                                alpha = if (canGoNext) 0.5f else 0.25f
                                            )
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Next Month",
                                        tint = if (canGoNext) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Row 3: Single Primary Amount + Spend Share
                        val displayAmount =
                            if (summaryState.selectedPeriod == CategoryPeriodScope.ALL_TIME) {
                                if (summaryState.isParentCategory) summaryState.groupTotalBalance else summaryState.directBalance
                            } else {
                                summaryState.periodSpent
                            }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = "${
                                        (if (summaryState.selectedPeriod == CategoryPeriodScope.MONTH && summaryState.monthLabel.isNotEmpty()) {
                                            summaryState.monthLabel
                                        } else {
                                            summaryState.selectedPeriod.label
                                        }).uppercase(Locale.US)
                                    } ${if (summaryState.isIncome) "TOTAL RECEIVED" else "TOTAL SPENT"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 0.8.sp
                                )
                                Text(
                                    text = formatter.format(displayAmount),
                                    style = MaterialTheme.financialTypography.large,
                                    color = if (summaryState.isIncome) finColors.income else finColors.expense
                                )
                            }
                            if (!summaryState.isIncome && summaryState.spendSharePercentage > 0.0) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "SPEND SHARE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        letterSpacing = 0.8.sp
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%.1f%%",
                                            summaryState.spendSharePercentage
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        if (!summaryState.isIncome && summaryState.spendSharePercentage > 0.0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = {
                                    (summaryState.spendSharePercentage / 100.0).toFloat()
                                        .coerceIn(0f, 1f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = finColors.expense,
                                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(
                            title = "Subcategories",
                            badgeText = "${summaryState.subcategories.size}",
                            modifier = Modifier.weight(1f)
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
                            modifier = Modifier.heightIn(min = 36.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Subcategory", fontSize = 11.sp)
                        }
                    }
                }

                val palette = subcategoryPalette
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        ) {
                            summaryState.subcategories.forEachIndexed { idx, sub ->
                                val weight =
                                    (sub.percentageOfParent / 100.0).toFloat().coerceAtLeast(0.01f)
                                Box(
                                    modifier = Modifier
                                        .weight(weight)
                                        .fillMaxHeight()
                                        .background(palette[idx % palette.size])
                                )
                            }
                        }
                    }
                }

                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        summaryState.subcategories.forEachIndexed { idx, sub ->
                            val segmentColor = palette[idx % palette.size]
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (!sub.isDirectSelf) {
                                            Modifier.clickable {
                                                onNavigateToCategoryDetail(
                                                    sub.accountId,
                                                    summaryState.selectedPeriod.name,
                                                    summaryState.monthOffset
                                                )
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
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
                                        AccountAvatar(
                                            name = sub.name,
                                            size = 32.dp,
                                            customColor = if (summaryState.isIncome) finColors.income else finColors.expense
                                        )
                                        Column {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .background(
                                                            segmentColor,
                                                            CircleShape
                                                        )
                                                )
                                                Text(
                                                    text = sub.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = formatter.titleMaxLines,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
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
                                        if (!sub.isDirectSelf) {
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
            }

            // Envelope Allocation Rules Section (For Income Categories like Salary)
            if (summaryState.isIncome) {
                item(key = "cat_envelope_rules") {
                    val envelopeRulesState by viewModel.envelopeRulesUiState.collectAsStateWithLifecycle()
                    val rulesCount = envelopeRulesState.envelopeRules.size
                    FinanceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateToEnvelopeRules() },
                        contentPadding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Envelope Allocation Rules",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (rulesCount > 0) "$rulesCount allocation rules configured" else "Tap to configure auto-distribution",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "View Rules",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Transactions Section: Only shown on single/leaf categories (not parent categories with subcategories)
            if (!summaryState.isParentCategory) {
                item {
                    SectionHeader(
                        title = "Transactions",
                        badgeText = "${transactions.size} records"
                    )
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
                    items(
                        items = transactions,
                        key = { "cat_tx_${it.journal.id}" },
                        contentType = { "transaction" }
                    ) { item ->
                        StandardTransactionCard(
                            transaction = item,
                            accountMap = categoryAccountMap,
                            allowExpand = true,
                            onCardClick = { onNavigateToTransactionDetail(item.journal.id) },
                            onDetailClick = { onNavigateToTransactionDetail(item.journal.id) }
                        )
                    }
                    if (transactions.size >= 500) {
                        item(key = "cat_tx_limit_note") {
                            Text(
                                text = "Showing latest 500 transactions",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            } else if (directTransactions.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Direct Transactions",
                        badgeText = "${directTransactions.size} records"
                    )
                }

                items(
                    items = directTransactions,
                    key = { "cat_direct_tx_${it.journal.id}" },
                    contentType = { "transaction" }
                ) { item ->
                    StandardTransactionCard(
                        transaction = item,
                        accountMap = categoryAccountMap,
                        allowExpand = true,
                        onCardClick = { onNavigateToTransactionDetail(item.journal.id) },
                        onDetailClick = { onNavigateToTransactionDetail(item.journal.id) }
                    )
                }
                if (directTransactions.size + transactions.size >= 500) {
                    item(key = "cat_direct_tx_limit_note") {
                        Text(
                            text = "Showing latest 500 transactions",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(40.dp)) }
        }
    }
}
