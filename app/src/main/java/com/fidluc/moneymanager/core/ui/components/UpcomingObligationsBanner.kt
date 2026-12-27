package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.icons.Schedule
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Immutable
data class ObligationAlertData(
    val id: String,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val isOverdue: Boolean,
    val badgeText: String
)

/**
 * Institutional top alert banner surfacing overdue or imminent obligations (due in <= 7 days)
 * with horizontal scrolling and 1-tap drilldown actions.
 */
@Composable
fun UpcomingObligationsBanner(
    items: List<ObligationAlertData>,
    onItemClick: (id: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val overdueCount = items.count { it.isOverdue }
    val dueSoonCount = items.size - overdueCount

    val hasOverdue = overdueCount > 0
    val containerColor = if (hasOverdue) {
        finColors.rose.copy(alpha = 0.08f)
    } else {
        finColors.gold.copy(alpha = 0.08f)
    }
    val borderColor = if (hasOverdue) {
        finColors.rose.copy(alpha = 0.35f)
    } else {
        finColors.gold.copy(alpha = 0.35f)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = if (hasOverdue) finColors.rose else finColors.gold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (hasOverdue) "ACTION REQUIRED" else "UPCOMING OBLIGATIONS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (hasOverdue) finColors.rose else finColors.gold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (overdueCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = finColors.roseContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "$overdueCount Overdue",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = finColors.onRoseContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (dueSoonCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = finColors.goldContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "$dueSoonCount Due Soon",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = finColors.onGoldContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Horizontal Carousel of items
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.forEach { item ->
                    Surface(
                        onClick = { onItemClick(item.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (item.isOverdue) finColors.rose.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outline.copy(
                                alpha = 0.2f
                            )
                        ),
                        modifier = Modifier.widthIn(min = 170.dp, max = 230.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = formatter.subtitleMaxLines,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (item.isOverdue) {
                                        finColors.roseContainer.copy(alpha = 0.65f)
                                    } else {
                                        finColors.goldContainer.copy(alpha = 0.65f)
                                    }
                                ) {
                                    Text(
                                        text = item.badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.isOverdue) {
                                            finColors.onRoseContainer
                                        } else {
                                            finColors.onGoldContainer
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(
                                            horizontal = 5.dp,
                                            vertical = 2.dp
                                        )
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = formatter.titleMaxLines,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = formatter.formatOverview(item.amount),
                                style = MaterialTheme.financialTypography.caption,
                                fontWeight = FontWeight.Bold,
                                color = if (item.isOverdue) finColors.rose else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
