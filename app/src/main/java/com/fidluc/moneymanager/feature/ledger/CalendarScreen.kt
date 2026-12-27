package com.fidluc.moneymanager.feature.ledger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.feature.ledger.components.CalendarDayDetailSheet
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

private val MONDAY_HEADERS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val SUNDAY_HEADERS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    onNavigateBack: () -> Unit,
    onAddTransaction: (Long) -> Unit,
    onTransactionClick: (Long) -> Unit,
    onRecurringClick: () -> Unit,
    onDueEventClick: (CalendarDueEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val headerState by viewModel.headerUiState.collectAsStateWithLifecycle()
    val gridState by viewModel.gridUiState.collectAsStateWithLifecycle()
    val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
    val daySheetState by viewModel.daySheetUiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    DisposableEffect(context, viewModel) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                viewModel.onClockOrTimezoneChanged()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        context.registerReceiver(receiver, filter)
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    AppScreenContainer(
        modifier = modifier,
        isStandalone = true,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(onClick = viewModel::previousMonth) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous Month"
                            )
                        }
                        Text(
                            text = headerState.monthLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        IconButton(onClick = viewModel::nextMonth) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next Month"
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::jumpToToday) {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = "Jump to Today"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            CalendarLayerFilterRow(
                headerState = headerState,
                onToggleAll = viewModel::toggleShowAll,
                onToggleTransactions = viewModel::toggleTransactions,
                onToggleRecurring = viewModel::toggleRecurring,
                onToggleDueDates = viewModel::toggleDueDates
            )

            if (headerState.showTransactions) {
                CalendarMonthSummaryBar(
                    income = headerState.monthTotalIncome,
                    expense = headerState.monthTotalExpense,
                    net = headerState.monthNetFlow
                )
            }

            // Compact dot legend for indicator semantics
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (headerState.showTransactions) {
                    CalendarLegendItem(
                        color = MaterialTheme.financialColors.income,
                        label = "Income"
                    )
                    CalendarLegendItem(
                        color = MaterialTheme.financialColors.expense,
                        label = "Expense"
                    )
                }
                if (headerState.showRecurring) {
                    CalendarLegendItem(
                        color = MaterialTheme.colorScheme.tertiary,
                        label = "Recurring"
                    )
                }
                if (headerState.showDueDates) {
                    CalendarLegendItem(color = MaterialTheme.colorScheme.error, label = "Due")
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val dayHeaders = remember(headerState.firstDayOfWeek) {
                if (headerState.firstDayOfWeek == FirstDayOfWeek.SUNDAY) SUNDAY_HEADERS
                else MONDAY_HEADERS
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                for (dayName in dayHeaders) {
                    Text(
                        text = dayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // 6-row full-height month grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                val cells = gridState.cells
                if (cells.size == 42) {
                    for (week in 0 until 6) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            for (col in 0 until 7) {
                                val cell = cells[week * 7 + col]
                                CalendarGridDayCell(
                                    cell = cell,
                                    isSelected = cell.dateKey == selectedDateKey,
                                    showTransactions = headerState.showTransactions,
                                    showRecurring = headerState.showRecurring,
                                    showDueDates = headerState.showDueDates,
                                    onClick = {
                                        viewModel.selectDay(cell.dayStartMillis, cell.dateKey)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val sheet = daySheetState
    if (sheet != null) {
        CalendarDayDetailSheet(
            state = sheet,
            onDismiss = viewModel::dismissDaySheet,
            onAddTransaction = { millis ->
                viewModel.dismissDaySheet()
                onAddTransaction(millis)
            },
            onTransactionClick = { journalId ->
                viewModel.dismissDaySheet()
                onTransactionClick(journalId)
            },
            onRecurringClick = {
                viewModel.dismissDaySheet()
                onRecurringClick()
            },
            onDueEventClick = { event ->
                viewModel.dismissDaySheet()
                onDueEventClick(event)
            }
        )
    }
}

@Composable
private fun CalendarLayerFilterRow(
    headerState: CalendarHeaderUiState,
    onToggleAll: () -> Unit,
    onToggleTransactions: () -> Unit,
    onToggleRecurring: () -> Unit,
    onToggleDueDates: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = headerState.isAllEnabled,
            onClick = onToggleAll,
            label = { Text("All", fontSize = 12.sp) }
        )
        FilterChip(
            selected = headerState.showTransactions,
            onClick = onToggleTransactions,
            label = { Text("Transactions", fontSize = 12.sp) }
        )
        FilterChip(
            selected = headerState.showRecurring,
            onClick = onToggleRecurring,
            label = { Text("Recurring", fontSize = 12.sp) }
        )
        FilterChip(
            selected = headerState.showDueDates,
            onClick = onToggleDueDates,
            label = { Text("Due Dates", fontSize = 12.sp) }
        )
    }
}

@Composable
private fun CalendarMonthSummaryBar(
    income: Double,
    expense: Double,
    net: Double,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryMetricColumn(
                label = "Inflow",
                value = formatter.formatOverview(income),
                color = finColors.income,
                modifier = Modifier.weight(1f)
            )
            SummaryMetricColumn(
                label = "Outflow",
                value = formatter.formatOverview(expense),
                color = finColors.expense,
                modifier = Modifier.weight(1f)
            )
            SummaryMetricColumn(
                label = "Net",
                value = formatter.formatOverview(net),
                color = if (net >= 0) finColors.income else finColors.expense,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CalendarLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun SummaryMetricColumn(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.financialTypography.small,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CalendarGridDayCell(
    cell: CalendarDayCell,
    isSelected: Boolean,
    showTransactions: Boolean,
    showRecurring: Boolean,
    showDueDates: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val fontScale = LocalDensity.current.fontScale
    val isMasked = formatter.mode == PrivacyScalerMode.MASKED
    val shape = RoundedCornerShape(8.dp)

    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        cell.isToday -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    }

    val hasIncome = showTransactions && cell.incomeAmount > 0.0
    val hasExpense = showTransactions && cell.expenseAmount > 0.0
    val hasRecurring = showRecurring && cell.recurringCount > 0
    val hasDue = showDueDates && cell.dueCount > 0
    val cellDescription = remember(cell, hasIncome, hasExpense, hasRecurring, hasDue, formatter) {
        buildString {
            append("Day ${cell.dayOfMonth}")
            if (cell.isToday) append(", today")
            if (hasIncome) append(", income ${formatter.formatOverview(cell.incomeAmount)}")
            if (hasExpense) append(", expense ${formatter.formatOverview(cell.expenseAmount)}")
            if (hasRecurring) append(", ${cell.recurringCount} recurring")
            if (hasDue) append(", ${cell.dueCount} due")
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .padding(1.dp)
            .clip(shape)
            .border(
                width = if (isSelected) 1.5.dp else 0.5.dp,
                color = borderColor,
                shape = shape
            )
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = cellDescription }
            .alpha(if (cell.isCurrentMonth) 1f else 0.38f)
            .padding(horizontal = 2.dp, vertical = 4.dp)
    ) {
        val incomeText =
            if (hasIncome && !isMasked) "+${formatter.formatOverview(cell.incomeAmount)}" else null
        val expenseText =
            if (hasExpense && !isMasked) "-${formatter.formatOverview(cell.expenseAmount)}" else null
        val canShowCompactAmounts = !isMasked &&
                fontScale <= 1.15f &&
                maxWidth >= 56.dp &&
                (incomeText == null || incomeText.length <= 5) &&
                (expenseText == null || expenseText.length <= 5)

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Day number + optional Today pill
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (cell.isToday) MaterialTheme.colorScheme.primary
                        else Color.Transparent
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cell.dayOfMonth.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (cell.isToday) FontWeight.Bold else FontWeight.Medium,
                    color = if (cell.isToday) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            if (canShowCompactAmounts) {
                if (incomeText != null) {
                    Text(
                        text = incomeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = finColors.income,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (expenseText != null) {
                    Text(
                        text = expenseText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = finColors.expense,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Event layer dots at bottom of cell
            val showIncomeDot = hasIncome && !canShowCompactAmounts
            val showExpenseDot = hasExpense && !canShowCompactAmounts
            if (showIncomeDot || showExpenseDot || hasRecurring || hasDue) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showIncomeDot) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(finColors.income)
                        )
                    }
                    if (showExpenseDot) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(finColors.expense)
                        )
                    }
                    if (hasRecurring) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary)
                        )
                    }
                    if (hasDue) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                        )
                    }
                }
            }
        }
    }
}
