package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.feature.analytics.HealthScoreBreakdown
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

/**
 * Unified Financial Health Scorecard & Monthly Executive Digest Card.
 * Combines a deterministic 0-100 composite health score + letter grade with
 * the reference calendar month's earnings, spending, surplus, and net worth trajectory.
 */
@Composable
fun MonthlyDigestCard(
    modifier: Modifier = Modifier,
    monthLabel: String,
    income: Double,
    expenses: Double,
    savingsRate: Double,
    netWorthDelta: Double,
    healthScore: Int = 85,
    healthGrade: String = "A",
    healthStatusLabel: String = "Excellent",
    scoreBreakdown: HealthScoreBreakdown = HealthScoreBreakdown(),
    isMtdFallback: Boolean = false
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isDeltaPositive = netWorthDelta >= 0.0

    val scoreColor = when {
        healthScore >= 75 -> finColors.income
        healthScore >= 60 -> finColors.walletBlue
        healthScore >= 45 -> finColors.gold
        else -> finColors.expense
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            scoreColor.copy(alpha = 0.3f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // 0. Top Meta Row: Period / MTD Pill + Info Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    val tagText = buildString {
                        append(monthLabel.ifBlank { "Last Month" })
                        if (isMtdFallback) append(" (MTD)")
                    }
                    Text(
                        text = tagText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                InfoIconButton(
                    topic = HelpTopic.FINANCIAL_HEALTH_SCORE
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 1. Health Score Hero Header Row (Uncluttered full-width score + status + grade)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val scoreContainerColor = when {
                    healthScore >= 80 -> finColors.incomeContainer
                    healthScore >= 60 -> finColors.goldContainer
                    else -> finColors.expenseContainer
                }
                val scoreOnContainerColor = when {
                    healthScore >= 80 -> finColors.onIncomeContainer
                    healthScore >= 60 -> finColors.onGoldContainer
                    else -> finColors.onExpenseContainer
                }
                // Circular Score Ring
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(scoreContainerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "$healthScore",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = scoreOnContainerColor,
                            lineHeight = 22.sp
                        )
                        Text(
                            text = "/100",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = scoreOnContainerColor.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            lineHeight = 9.sp
                        )
                    }
                }

                // Score Title & Qualitative Grade
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FINANCIAL HEALTH",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = scoreColor,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = healthStatusLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = formatter.titleMaxLines,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = scoreContainerColor
                        ) {
                            Text(
                                text = "Grade $healthGrade",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = scoreOnContainerColor,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                thickness = 0.75.dp
            )
            Spacer(modifier = Modifier.height(12.dp))

            // 2. Executive Digest Narrative Flow
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${formatter.formatOverview(expenses)} spent · ${
                        formatter.formatOverview(
                            income
                        )
                    } earned",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = formatter.subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (savingsRate >= 20.0) finColors.income.copy(alpha = 0.12f)
                    else if (savingsRate >= 10.0) finColors.gold.copy(alpha = 0.12f)
                    else finColors.expense.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "${formatFixed(savingsRate, 1)}% Saved",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (savingsRate >= 20.0) finColors.income
                        else if (savingsRate >= 10.0) finColors.gold
                        else finColors.expense,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3. Trajectory & Surplus Impact
            val deltaPrefix =
                if (isDeltaPositive && netWorthDelta > 0.0) "↑ +" else if (netWorthDelta < 0.0) "↓ " else ""
            val deltaText = "$deltaPrefix${formatter.formatOverview(abs(netWorthDelta))}"
            val trendMessage = if (isDeltaPositive) {
                "Surplus accumulation added $deltaText to your net position."
            } else {
                "Deficit burn contracted your net position by $deltaText."
            }

            Text(
                text = trendMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (isDeltaPositive) finColors.income else finColors.expense,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (scoreBreakdown.hasFinancialActivity) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScorePill("Savings", scoreBreakdown.savingsPts, 40, Modifier.weight(1f))
                    ScorePill("Runway", scoreBreakdown.runwayPts, 30, Modifier.weight(1f))
                    ScorePill("Debt", scoreBreakdown.debtPts, 15, Modifier.weight(1f))
                    ScorePill("Credit", scoreBreakdown.creditPts, 15, Modifier.weight(1f))
                }
            }
            if (scoreBreakdown.topActionTip.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = scoreBreakdown.topActionTip,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ScorePill(label: String, pts: Int, maxPts: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = "$pts/$maxPts",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
