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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.feature.analytics.HealthStatus
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Reusable Financial Health KPI Tile.
 * Features:
 * - Upper label with metric title
 * - Large primary value
 * - Directional trend indicator with previous month delta
 * - Health signal indicator (dot + status badge)
 */
@Composable
fun HealthKpiCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    trendText: String? = null,
    trendPositive: Boolean? = null,
    healthStatus: HealthStatus = HealthStatus.NEUTRAL,
    healthLabel: String = ""
) {
    val finColors = MaterialTheme.financialColors

    val (signalColor, defaultHealthLabel) = when (healthStatus) {
        HealthStatus.HEALTHY -> finColors.income to "Healthy"
        HealthStatus.WARNING -> finColors.gold to "Caution"
        HealthStatus.CRITICAL -> finColors.expense to "Critical"
        HealthStatus.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant to "Normal"
    }

    val displayHealthLabel = healthLabel.ifBlank { defaultHealthLabel }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Header Row: Metric Title & Health Signal Dot
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(signalColor)
                    )
                    if (displayHealthLabel.isNotBlank()) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = displayHealthLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = signalColor,
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary Metric Value
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Trend Delta Indicator
            if (!trendText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                val trendColor = when (trendPositive) {
                    true -> finColors.income
                    false -> finColors.expense
                    null -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = trendText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = trendColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

