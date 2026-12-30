package com.fidluc.moneymanager.feature.achievements.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.achievements.AchievementItem
import com.fidluc.moneymanager.core.achievements.BadgeTier
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
internal fun StreakLadderHeroCard(
    modifier: Modifier = Modifier,
    unlockedCount: Int,
    totalCount: Int,
    overallRatio: Float,
    currentStreakDays: Int,
    longestStreakDays: Int
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "FINANCIAL DISCIPLINE MASTERY",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${formatter.formatCount(unlockedCount)} of ${
                            formatter.formatCount(
                                totalCount
                            )
                        } Milestones",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = finColors.gold.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "${(overallRatio * 100).toInt()}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = finColors.gold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { overallRatio },
                color = finColors.gold,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "DAILY STREAK CHECKPOINTS",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.5.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LadderCheckpointItem("7d", "Starter", currentStreakDays >= 7, BadgeTier.STARTER)
                LadderCheckpointItem("30d", "Bronze", currentStreakDays >= 30, BadgeTier.BRONZE)
                LadderCheckpointItem("90d", "Silver", currentStreakDays >= 90, BadgeTier.SILVER)
                LadderCheckpointItem(
                    "100d",
                    "Century",
                    currentStreakDays >= 100,
                    BadgeTier.TITANIUM
                )
                LadderCheckpointItem(
                    "180d",
                    "Titanium",
                    currentStreakDays >= 180,
                    BadgeTier.TITANIUM
                )
                LadderCheckpointItem("365d", "Gold", currentStreakDays >= 365, BadgeTier.GOLD)
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Current Active Streak",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$currentStreakDays ${if (currentStreakDays == 1) "Day" else "Days"} Active",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = finColors.income
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Best Streak Record",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$longestStreakDays ${if (longestStreakDays == 1) "Day" else "Days"}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = finColors.walletBlue
                    )
                }
            }
        }
    }
}

@Composable
private fun LadderCheckpointItem(
    label: String,
    tier: String,
    isReached: Boolean,
    badgeTier: BadgeTier,
    modifier: Modifier = Modifier
) {
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val reachedBrush = remember(badgeTier) { Brush.linearGradient(badgeTier.borderGradientColors) }
    val unreachedBrush =
        remember { Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = if (isReached) badgeTier.containerColor(isDarkTheme) else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(
                width = 1.5.dp,
                brush = if (isReached) reachedBrush else unreachedBrush
            ),
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isReached) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Cleared",
                        tint = badgeTier.onContainerColor(isDarkTheme),
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = label,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = tier,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            color = if (isReached) badgeTier.accentTextColor(isDarkTheme)
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        )
    }
}

@Composable
internal fun GamifiedBadgeCard(
    item: AchievementItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tier = item.tier
    val isUnlocked = item.isUnlocked
    val finColors = MaterialTheme.financialColors
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val unlockedBorderBrush = remember(tier) { Brush.linearGradient(tier.borderGradientColors) }
    val lockedBorderBrush = remember(outlineVariant) {
        Brush.linearGradient(
            listOf(
                outlineVariant.copy(alpha = 0.35f),
                outlineVariant.copy(alpha = 0.15f)
            )
        )
    }
    val transparentBrush =
        remember { Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isUnlocked) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        border = BorderStroke(
            width = if (isUnlocked) 1.5.dp else 1.dp,
            brush = if (isUnlocked) unlockedBorderBrush else lockedBorderBrush
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = if (isUnlocked) tier.badgeGlowColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = tier.displayName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isUnlocked) tier.accentTextColor(isDarkTheme)
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        letterSpacing = 0.5.sp
                    )
                }

                if (isUnlocked) {
                    Surface(
                        shape = CircleShape,
                        color = finColors.income.copy(alpha = 0.15f),
                        modifier = Modifier.size(18.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Unlocked",
                                tint = finColors.income,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Locked",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = CircleShape,
                color = if (isUnlocked) tier.containerColor(isDarkTheme) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    width = 2.dp,
                    brush = if (isUnlocked) unlockedBorderBrush else transparentBrush
                ),
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = item.badge.icon,
                        contentDescription = item.title,
                        tint = if (isUnlocked) tier.onContainerColor(isDarkTheme)
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isUnlocked) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = item.description,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isUnlocked) 0.85f else 0.5f),
                textAlign = TextAlign.Center,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (!isUnlocked && item.targetProgress > 1.0) {
                val formatter = LocalFinancialPrivacyFormatter.current
                val isMonetaryBadge = item.badge == AchievementBadge.SAFETY_NET ||
                        item.badge == AchievementBadge.RAINY_DAY_FORTRESS
                val progressText = if (isMonetaryBadge) {
                    "${formatter.formatCompact(item.currentProgress)} / ${
                        formatter.formatCompact(
                            item.targetProgress
                        )
                    }"
                } else {
                    "${formatter.formatCount(item.currentProgress.toInt())} / ${
                        formatter.formatCount(
                            item.targetProgress.toInt()
                        )
                    }"
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(
                        progress = { item.progressRatio },
                        color = tier.borderGradientColors[0],
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            } else if (isUnlocked) {
                Text(
                    text = "UNLOCKED",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = finColors.income,
                    letterSpacing = 0.5.sp
                )
            } else {
                Text(
                    text = "LOCKED",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    letterSpacing = 0.5.sp
                )
            }
        }
    }
}
