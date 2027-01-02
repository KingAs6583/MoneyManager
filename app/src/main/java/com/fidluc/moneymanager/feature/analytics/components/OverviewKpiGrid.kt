package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.feature.analytics.HealthStatus
import com.fidluc.moneymanager.feature.analytics.NetWorthTrajectory
import com.fidluc.moneymanager.feature.analytics.StatsOverviewUiState
import com.fidluc.moneymanager.feature.analytics.TrendsTimeframe
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun NetWorthPositionCard(
    modifier: Modifier = Modifier,
    netWorth: Double,
    totalAssets: Double,
    totalLiabilities: Double,
    trajectory: NetWorthTrajectory,
    trajectoryTimeframe: TrendsTimeframe = TrendsTimeframe.SIX_M,
    onSelectTrajectoryTimeframe: (TrendsTimeframe) -> Unit = {},
    formatter: FinancialPrivacyFormatter,
) {
    val finColors = MaterialTheme.financialColors
    FinanceCard(contentPadding = 14.dp, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NET WORTH",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatter.formatOverview(netWorth),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (netWorth >= 0.0) finColors.income else finColors.expense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "ASSETS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatter.formatOverview(totalAssets),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(
                        text = "LIABILITIES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatter.formatOverview(totalLiabilities),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (totalLiabilities > 0.0) finColors.expense else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trajectory.values.size >= 2) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                NetWorthTrajectoryChart(
                    trajectory = trajectory,
                    trajectoryTimeframe = trajectoryTimeframe,
                    onSelectTrajectoryTimeframe = onSelectTrajectoryTimeframe,
                    formatter = formatter
                )
            }
        }
    }
}

@Composable
private fun NetWorthTrajectoryChart(
    trajectory: NetWorthTrajectory,
    trajectoryTimeframe: TrendsTimeframe,
    onSelectTrajectoryTimeframe: (TrendsTimeframe) -> Unit,
    formatter: FinancialPrivacyFormatter
) {
    val finColors = MaterialTheme.financialColors
    val values = trajectory.values
    val labels = trajectory.monthLabels
    val count = values.size
    val isPositive = trajectory.delta6M >= 0.0
    val lineColor = if (isPositive) finColors.income else finColors.expense
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface

    var selectedIndex by remember { mutableIntStateOf(-1) }
    val linePath = remember { Path() }
    val fillPath = remember { Path() }

    val tfLabel = when (trajectoryTimeframe) {
        TrendsTimeframe.TWELVE_M -> "12M"
        TrendsTimeframe.FY -> "FY"
        else -> "6M"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (selectedIndex in 0 until count) {
                    "NET WORTH · ${labels.getOrNull(selectedIndex).orEmpty()}"
                } else {
                    "$tfLabel TRAJECTORY"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            val badgeText = if (selectedIndex in 0 until count) {
                formatter.formatOverview(values[selectedIndex])
            } else {
                val sign = if (trajectory.delta6M > 0.0) "+" else ""
                "$sign${formatter.formatOverview(trajectory.delta6M)} ($tfLabel)"
            }
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = lineColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Dedicated tight pill row prevents 360dp / 1.3x font truncation;
        // 28dp visual pill sits centered inside a 44dp touch target.
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TRAJECTORY_TIMEFRAME_OPTIONS.forEach { (tf, label) ->
                val isSelected = trajectoryTimeframe == tf
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { onSelectTrajectoryTimeframe(tf) }
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isSelected) {
                            lineColor.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
                        },
                        border = if (isSelected) {
                            BorderStroke(1.dp, lineColor.copy(alpha = 0.4f))
                        } else {
                            null
                        },
                        modifier = Modifier.height(28.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) lineColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        val fillBrush = remember(lineColor) {
            Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = 0.22f),
                    Color.Transparent
                )
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .pointerInput(count) {
                    detectTapGestures(
                        onTap = { offset ->
                            val step = size.width.toFloat() / (count - 1).coerceAtLeast(1)
                            val tapped = (offset.x / step).roundToInt().coerceIn(0, count - 1)
                            selectedIndex = if (selectedIndex == tapped) -1 else tapped
                        }
                    )
                }
                .pointerInput(count) {
                    detectHorizontalDragGestures(
                        onDragCancel = { selectedIndex = -1 },
                        onHorizontalDrag = { change, _ ->
                            val step = size.width.toFloat() / (count - 1).coerceAtLeast(1)
                            selectedIndex =
                                (change.position.x / step).roundToInt().coerceIn(0, count - 1)
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            var minVal = values[0]
            var maxVal = values[0]
            for (i in 1 until count) {
                val v = values[i]
                if (v < minVal) minVal = v
                if (v > maxVal) maxVal = v
            }
            val range = (maxVal - minVal).takeIf { it > 1e-6 } ?: 1.0
            val padY = h * 0.12f
            val usableH = (h - padY * 2f).coerceAtLeast(1f)
            val stepX = w / (count - 1).coerceAtLeast(1)

            fun xFor(i: Int): Float = i * stepX
            fun yFor(v: Double): Float = padY + ((maxVal - v) / range).toFloat() * usableH

            // Optional zero baseline when trajectory crosses 0
            if (minVal < 0.0 && maxVal > 0.0) {
                val zeroY = yFor(0.0)
                drawLine(
                    color = outlineColor.copy(alpha = 0.45f),
                    start = Offset(0f, zeroY),
                    end = Offset(w, zeroY),
                    strokeWidth = 1.dp.toPx()
                )
            }

            linePath.reset()
            fillPath.reset()

            var prevX = xFor(0)
            var prevY = yFor(values[0])
            linePath.moveTo(prevX, prevY)
            fillPath.moveTo(prevX, h)
            fillPath.lineTo(prevX, prevY)

            for (i in 1 until count) {
                val curX = xFor(i)
                val curY = yFor(values[i])
                val midX = (prevX + curX) * 0.5f
                linePath.cubicTo(midX, prevY, midX, curY, curX, curY)
                fillPath.cubicTo(midX, prevY, midX, curY, curX, curY)
                prevX = curX
                prevY = curY
            }
            fillPath.lineTo(prevX, h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = fillBrush
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(
                    width = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            val activeIdx = if (selectedIndex in 0 until count) selectedIndex else count - 1
            val dotX = xFor(activeIdx)
            val dotY = yFor(values[activeIdx])

            if (selectedIndex in 0 until count) {
                drawLine(
                    color = outlineColor.copy(alpha = 0.7f),
                    start = Offset(dotX, 0f),
                    end = Offset(dotX, h),
                    strokeWidth = 1.dp.toPx()
                )
            }
            drawCircle(
                color = surfaceColor,
                radius = 4.5.dp.toPx(),
                center = Offset(dotX, dotY)
            )
            drawCircle(
                color = lineColor,
                radius = 3.dp.toPx(),
                center = Offset(dotX, dotY)
            )
        }

        if (labels.size >= 2) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = labels.first(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (labels.size >= 3) {
                    Text(
                        text = labels[labels.size / 2],
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = labels.last(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun OverviewKpiRowOne(
    state: StatsOverviewUiState,
    formatter: FinancialPrivacyFormatter
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    ) {
        val prevSavingsRate = if (state.prevMonthIncome > 0.0) {
            ((state.prevMonthIncome - state.prevMonthExpenses) / state.prevMonthIncome) * 100.0
        } else 0.0
        val srDelta = state.digestSavingsRate - prevSavingsRate
        val srDeltaText = if (prevSavingsRate > 0.0) {
            "${if (srDelta >= 0) "↑ +" else "↓ "}${formatFixed(abs(srDelta), 1)}% vs prev"
        } else null
        val srStatus = when {
            state.digestSavingsRate >= 20.0 -> HealthStatus.HEALTHY
            state.digestSavingsRate >= 10.0 -> HealthStatus.WARNING
            else -> HealthStatus.CRITICAL
        }

        HealthKpiCard(
            title = "Savings Rate",
            value = "${formatFixed(state.digestSavingsRate, 1)}%",
            trendText = srDeltaText,
            trendPositive = srDelta >= 0.0,
            healthStatus = srStatus,
            healthLabel = when (srStatus) {
                HealthStatus.HEALTHY -> "Strong"
                HealthStatus.WARNING -> "Moderate"
                else -> "Low"
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        val expenseDelta = state.digestExpenses - state.prevMonthExpenses
        val expenseDeltaPct = if (state.prevMonthExpenses > 0.0) {
            (expenseDelta / state.prevMonthExpenses) * 100.0
        } else 0.0
        val expenseDeltaText = if (state.prevMonthExpenses > 0.0) {
            "${if (expenseDelta >= 0) "↑ +" else "↓ "}${
                formatFixed(
                    abs(expenseDeltaPct),
                    1
                )
            }% vs prev"
        } else null
        val expenseStatus = when {
            expenseDelta <= 0.0 -> HealthStatus.HEALTHY
            expenseDeltaPct <= 15.0 -> HealthStatus.WARNING
            else -> HealthStatus.CRITICAL
        }

        HealthKpiCard(
            title = "Burn Rate",
            value = formatter.formatOverview(state.digestExpenses),
            trendText = expenseDeltaText,
            trendPositive = expenseDelta <= 0.0,
            healthStatus = expenseStatus,
            healthLabel = if (expenseStatus == HealthStatus.HEALTHY) "Controlled" else "Elevated",
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
internal fun OverviewKpiRowTwo(
    state: StatsOverviewUiState,
    formatter: FinancialPrivacyFormatter
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    ) {
        val nwDelta = state.digestNetWorthDelta
        val nwPrefix = if (nwDelta > 0.0) "+" else ""
        val nwStatus = when {
            nwDelta > 0.0 -> HealthStatus.HEALTHY
            nwDelta == 0.0 -> HealthStatus.NEUTRAL
            else -> HealthStatus.CRITICAL
        }

        HealthKpiCard(
            title = "Net Worth Δ",
            value = "$nwPrefix${formatter.formatOverview(nwDelta)}",
            trendText = if (nwDelta >= 0.0) "Net accumulation" else "Capital contraction",
            trendPositive = nwDelta >= 0.0,
            healthStatus = nwStatus,
            healthLabel = if (nwDelta >= 0.0) "Surplus" else "Deficit",
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        val hasSpendData = state.digestExpenses > 0.0
        val daysStatus = when {
            !hasSpendData -> HealthStatus.NEUTRAL
            state.liquidCashDays >= 60.0 -> HealthStatus.HEALTHY
            state.liquidCashDays >= 30.0 -> HealthStatus.WARNING
            else -> HealthStatus.CRITICAL
        }
        val daysTrendText = when {
            !hasSpendData -> "No spend data"
            state.liquidCashDays >= 60.0 -> "60+ days runway"
            state.liquidCashDays >= 30.0 -> "30-day buffer"
            else -> "Restock emergency fund"
        }

        HealthKpiCard(
            title = "Liquid Runway",
            value = if (hasSpendData) "${formatFixed(state.liquidCashDays, 0)} Days" else "--",
            trendText = daysTrendText,
            trendPositive = if (hasSpendData) state.liquidCashDays >= 30.0 else null,
            healthStatus = daysStatus,
            healthLabel = when (daysStatus) {
                HealthStatus.HEALTHY -> "Robust"
                HealthStatus.WARNING -> "Adequate"
                HealthStatus.CRITICAL -> "Tight"
                HealthStatus.NEUTRAL -> "Idle"
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
internal fun OverviewKpiRowThree(
    state: StatsOverviewUiState,
    formatter: FinancialPrivacyFormatter
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    ) {
        val hasDebt = state.totalLiabilities > 0.0
        val debtRatio =
            if (state.totalAssets > 0.0) state.totalLiabilities / state.totalAssets else if (hasDebt) 1.0 else 0.0
        val debtStatus = when {
            !hasDebt -> HealthStatus.HEALTHY
            debtRatio > 0.6 -> HealthStatus.CRITICAL
            debtRatio > 0.3 || state.digestNetWorthDelta < 0.0 -> HealthStatus.WARNING
            else -> HealthStatus.HEALTHY
        }
        val debtLabel =
            if (!hasDebt) "Debt Free" else if (debtStatus == HealthStatus.CRITICAL) "High Debt" else "Active Debt"

        HealthKpiCard(
            title = "Debt Position",
            value = if (!hasDebt) formatter.formatOverview(0.0) else formatter.formatOverview(state.totalLiabilities),
            trendText = if (!hasDebt) "Zero liabilities" else "${
                formatFixed(
                    debtRatio * 100.0,
                    0
                )
            }% of assets",
            trendPositive = !hasDebt,
            healthStatus = debtStatus,
            healthLabel = debtLabel,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        if (state.creditCards.isNotEmpty()) {
            val hasConfiguredLimit = state.creditCards.any { it.creditLimit > 0.0 }
            if (!hasConfiguredLimit) {
                HealthKpiCard(
                    title = "Credit Usage",
                    value = "No Limit",
                    trendText = "Set card limit to track",
                    trendPositive = null,
                    healthStatus = HealthStatus.NEUTRAL,
                    healthLabel = "Set Limit",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            } else {
                val cu = state.creditUtilizationPct
                val cuStatus = when {
                    cu < 30.0 -> HealthStatus.HEALTHY
                    cu <= 60.0 -> HealthStatus.WARNING
                    else -> HealthStatus.CRITICAL
                }
                HealthKpiCard(
                    title = "Credit Usage",
                    value = "${formatFixed(cu, 1)}%",
                    trendText = when {
                        cu < 30.0 -> "Optimal (<30%)"
                        cu <= 60.0 -> "Moderate (<60%)"
                        else -> "Elevated utilization"
                    },
                    trendPositive = cu < 30.0,
                    healthStatus = cuStatus,
                    healthLabel = when (cuStatus) {
                        HealthStatus.HEALTHY -> "Low"
                        HealthStatus.WARNING -> "Moderate"
                        else -> "High"
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        } else {
            HealthKpiCard(
                title = "Liquid Cash",
                value = formatter.formatOverview(state.liquidCash),
                trendText = "Cash & bank reserves",
                trendPositive = true,
                healthStatus = HealthStatus.HEALTHY,
                healthLabel = "Liquid",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}

private val TRAJECTORY_TIMEFRAME_OPTIONS = listOf(
    TrendsTimeframe.SIX_M to "6M",
    TrendsTimeframe.TWELVE_M to "12M",
    TrendsTimeframe.FY to "FY"
)
