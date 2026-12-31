package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.feature.analytics.MonthlyTrendPoint
import com.fidluc.moneymanager.feature.analytics.PeriodComparisonUiState
import com.fidluc.moneymanager.ui.theme.financialColors

private val TrendsTnumTextStyle = TextStyle(fontFeatureSettings = "tnum")

@Composable
internal fun ComparePeriodsCard(
    trendPoints: List<MonthlyTrendPoint>,
    customComparison: PeriodComparisonUiState?,
    formatter: FinancialPrivacyFormatter,
    onRequestCustomComparison: () -> Unit,
    onRequestEditCompareA: () -> Unit,
    onRequestEditCompareB: () -> Unit,
    onClearCustomComparison: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    var indexA by rememberSaveable(trendPoints.size) {
        mutableIntStateOf((trendPoints.lastIndex).coerceAtLeast(0))
    }
    var indexB by rememberSaveable(trendPoints.size) {
        mutableIntStateOf((trendPoints.lastIndex - 1).coerceAtLeast(0))
    }

    val isCustom = customComparison != null
    val incomeDelta: Double
    val expenseDelta: Double
    val netDelta: Double
    val rateDeltaText: String
    val rateDeltaPositive: Boolean

    if (customComparison != null) {
        incomeDelta = customComparison.incomeDelta
        expenseDelta = customComparison.expenseDelta
        netDelta = customComparison.netDelta
        rateDeltaText = customComparison.formattedRateDelta
        rateDeltaPositive = customComparison.rateDeltaPp >= 0.0
    } else if (trendPoints.size >= 2) {
        val safeA = indexA.coerceIn(0, trendPoints.lastIndex)
        val safeB = indexB.coerceIn(0, trendPoints.lastIndex)
        val pointA = trendPoints[safeA]
        val pointB = trendPoints[safeB]
        incomeDelta = pointA.income - pointB.income
        expenseDelta = pointA.expenses - pointB.expenses
        netDelta = pointA.netSurplus - pointB.netSurplus
        val srDelta = pointA.savingsRate - pointB.savingsRate
        rateDeltaText =
            "${if (srDelta > 0) "+" else ""}${formatFixed(srDelta, 1)} pp"
        rateDeltaPositive = srDelta >= 0.0
    } else {
        return
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "COMPARE PERIODS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
                TextButton(
                    onClick = {
                        if (isCustom) onClearCustomComparison() else onRequestCustomComparison()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.heightIn(min = 28.dp)
                ) {
                    Text(
                        text = if (isCustom) "Reset to Months" else "Custom A vs B",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (customComparison != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onRequestEditCompareA,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = customComparison.labelA,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    Text(
                        text = "vs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        onClick = onRequestEditCompareB,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = customComparison.labelB,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            } else {
                val safeA = indexA.coerceIn(0, trendPoints.lastIndex)
                val safeB = indexB.coerceIn(0, trendPoints.lastIndex)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MonthPickerChip(
                        label = trendPoints[safeA].monthLabel,
                        trendPoints = trendPoints,
                        onSelectIndex = { indexA = it },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "vs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MonthPickerChip(
                        label = trendPoints[safeB].monthLabel,
                        trendPoints = trendPoints,
                        onSelectIndex = { indexB = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompareDeltaMetric(
                        title = "Income",
                        value = "${if (incomeDelta > 0) "+" else ""}${
                            formatter.formatOverview(
                                incomeDelta
                            )
                        }",
                        color = if (incomeDelta >= 0.0) finColors.income else finColors.expense,
                        modifier = Modifier.weight(1f)
                    )
                    CompareDeltaMetric(
                        title = "Expenses",
                        value = "${if (expenseDelta > 0) "+" else ""}${
                            formatter.formatOverview(
                                expenseDelta
                            )
                        }",
                        color = if (expenseDelta <= 0.0) finColors.income else finColors.expense,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompareDeltaMetric(
                        title = "Net",
                        value = "${if (netDelta > 0) "+" else ""}${formatter.formatOverview(netDelta)}",
                        color = if (netDelta >= 0.0) finColors.income else finColors.expense,
                        modifier = Modifier.weight(1f)
                    )
                    CompareDeltaMetric(
                        title = "Rate",
                        value = rateDeltaText,
                        color = if (rateDeltaPositive) finColors.income else finColors.expense,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (customComparison != null && customComparison.topMovers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "TOP CATEGORY SHIFTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                customComparison.topMovers.forEach { mover ->
                    val sign = if (mover.deltaAmount > 0) "+" else ""
                    val moverColor =
                        if (mover.deltaAmount <= 0.0) finColors.income else finColors.expense
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = mover.categoryName,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$sign${formatter.formatOverview(mover.deltaAmount)}",
                            style = MaterialTheme.typography.bodySmall.merge(TrendsTnumTextStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = moverColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthPickerChip(
    label: String,
    trendPoints: List<MonthlyTrendPoint>,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Select month",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (expanded) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                trendPoints.forEachIndexed { idx, point ->
                    DropdownMenuItem(
                        text = { Text(point.monthLabel) },
                        onClick = {
                            onSelectIndex(idx)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompareDeltaMetric(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.merge(TrendsTnumTextStyle),
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
}
