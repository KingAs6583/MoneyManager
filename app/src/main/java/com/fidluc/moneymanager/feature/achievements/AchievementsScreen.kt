package com.fidluc.moneymanager.feature.achievements

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.achievements.AchievementCategory
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.achievements.AchievementItem
import com.fidluc.moneymanager.core.achievements.BadgeTier
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Adaptive, gamified Trophy Cabinet Screen.
 * Automatically adapts between mobile phones (2 columns) and tablets/landscape (3+ columns),
 * featuring metallic tier badges, streak checkpoint ladder, category filters,
 * and a debug test lab trigger in development builds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AchievementsScreen(
    modifier: Modifier = Modifier,
    achievementEngine: AchievementEngine,
    currentStreakDays: Int = 1,
    longestStreakDays: Int = 1,
    onNavigateBack: () -> Unit,
    onNavigateToTestLab: () -> Unit = {}
) {
    val achievementsFlow = remember(achievementEngine) {
        achievementEngine.observeAllAchievements()
    }
    val achievements by achievementsFlow
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedCategory by remember { mutableStateOf<AchievementCategory?>(null) }
    var selectedMilestoneForDetail by remember { mutableStateOf<AchievementItem?>(null) }

    val displayedAchievements = remember(achievements, selectedCategory) {
        if (selectedCategory == null) {
            achievements
        } else {
            achievements.filter { it.category == selectedCategory }
        }
    }

    val unlockedCount = achievements.count { it.isUnlocked }
    val totalCount = AchievementBadge.entries.size
    val overallRatio = if (totalCount > 0) unlockedCount.toFloat() / totalCount else 0f

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            var showOverflowMenu by remember { mutableStateOf(false) }
            DrilldownTopBar(
                title = "Trophy Cabinet",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (BuildConfig.DEBUG) {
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
                                    text = "Milestone Test Lab",
                                    icon = Icons.Default.PlayArrow,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToTestLab()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 158.dp),
            contentPadding = screenListContentPadding(
                top = innerPadding.calculateTopPadding() + 8.dp,
                extraBottom = innerPadding.calculateBottomPadding()
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Gamified Streak Ladder & Overall Progress Hero
            item(span = { GridItemSpan(maxLineSpan) }, key = "streak_ladder_hero") {
                StreakLadderHeroCard(
                    unlockedCount = unlockedCount,
                    totalCount = totalCount,
                    overallRatio = overallRatio,
                    currentStreakDays = currentStreakDays,
                    longestStreakDays = longestStreakDays
                )
            }

            // 2. Category Filter Chips
            item(span = { GridItemSpan(maxLineSpan) }, key = "category_chips_row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("All (${achievements.size})", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }

                    items(AchievementCategory.entries, key = { it.name }) { category ->
                        val count = achievements.count { it.category == category }
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = {
                                selectedCategory =
                                    if (selectedCategory == category) null else category
                            },
                            label = { Text("${category.displayName} ($count)", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            // 3. Adaptive Grid of Metallic Gamified Badges
            items(displayedAchievements, key = { "grid_badge_${it.badge.name}" }) { item ->
                GamifiedBadgeCard(
                    item = item,
                    onClick = {
                        selectedMilestoneForDetail = item
                    }
                )
            }
        }

        selectedMilestoneForDetail?.let { item ->
            MilestoneDetailBottomSheet(
                item = item,
                onDismiss = { selectedMilestoneForDetail = null },
                onReplayCelebration = { badge ->
                    selectedMilestoneForDetail = null
                    achievementEngine.simulateTestCelebration(badge)
                }
            )
        }
    }
}

/**
 * Hero Card highlighting current active streak and 5-tier checkpoint ladder.
 */
@Composable
private fun StreakLadderHeroCard(
    modifier: Modifier = Modifier,
    unlockedCount: Int,
    totalCount: Int,
    overallRatio: Float,
    currentStreakDays: Int,
    longestStreakDays: Int
) {
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header: Unlocked Summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "FINANCIAL DISCIPLINE MASTERY",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$unlockedCount of $totalCount Milestones",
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

            // 5-Tier Streak Ladder Progression
            Text(
                text = "DAILY STREAK CHECKPOINTS",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.5.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LadderCheckpointItem(
                    label = "7d",
                    tier = "Starter",
                    isReached = currentStreakDays >= 7,
                    badgeTier = BadgeTier.STARTER
                )
                LadderCheckpointItem(
                    label = "30d",
                    tier = "Bronze",
                    isReached = currentStreakDays >= 30,
                    badgeTier = BadgeTier.BRONZE
                )
                LadderCheckpointItem(
                    label = "90d",
                    tier = "Silver",
                    isReached = currentStreakDays >= 90,
                    badgeTier = BadgeTier.SILVER
                )
                LadderCheckpointItem(
                    label = "180d",
                    tier = "Titan",
                    isReached = currentStreakDays >= 180,
                    badgeTier = BadgeTier.TITANIUM
                )
                LadderCheckpointItem(
                    label = "365d",
                    tier = "Gold",
                    isReached = currentStreakDays >= 365,
                    badgeTier = BadgeTier.GOLD
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Streak Metrics Footer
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
                        text = "$currentStreakDays Days Active",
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
                        text = "$longestStreakDays Days",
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
    modifier: Modifier = Modifier,
    label: String,
    tier: String,
    isReached: Boolean,
    badgeTier: BadgeTier
) {
    val isDarkTheme = isSystemInDarkTheme()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = if (isReached) badgeTier.containerColor(isDarkTheme) else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(
                width = 1.5.dp,
                brush = if (isReached) Brush.linearGradient(badgeTier.borderGradientColors) else Brush.linearGradient(
                    listOf(Color.Transparent, Color.Transparent)
                )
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
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = tier,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isReached) badgeTier.borderGradientColors[0] else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                alpha = 0.6f
            )
        )
    }
}

/**
 * Responsive metallic badge card representing an individual milestone.
 */
@Composable
private fun GamifiedBadgeCard(
    modifier: Modifier = Modifier,
    item: AchievementItem,
    onClick: () -> Unit
) {
    val tier = item.tier
    val isUnlocked = item.isUnlocked
    val finColors = MaterialTheme.financialColors
    val isDarkTheme = isSystemInDarkTheme()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isUnlocked) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
        ),
        border = BorderStroke(
            width = if (isUnlocked) 1.5.dp else 1.dp,
            brush = if (isUnlocked) {
                Brush.linearGradient(tier.borderGradientColors)
            } else {
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f)
                    )
                )
            }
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
            // Tier Badge Tag + Lock State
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
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isUnlocked) tier.borderGradientColors[0] else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = 0.5f
                        ),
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

            // Metallic Center Shield
            Surface(
                shape = CircleShape,
                color = if (isUnlocked) tier.containerColor(isDarkTheme) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    width = 2.dp,
                    brush = if (isUnlocked) Brush.linearGradient(tier.borderGradientColors) else Brush.linearGradient(
                        listOf(Color.Transparent, Color.Transparent)
                    )
                ),
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = item.badge.icon,
                        contentDescription = item.title,
                        tint = if (isUnlocked) tier.onContainerColor(isDarkTheme) else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = 0.45f
                        ),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Title
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isUnlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = 0.75f
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Description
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

            // Bottom Progress or Status
            if (!isUnlocked && item.targetProgress > 1.0) {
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
                        text = "${item.currentProgress.toInt()} / ${item.targetProgress.toInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            } else if (isUnlocked) {
                Text(
                    text = "UNLOCKED",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = finColors.income,
                    letterSpacing = 0.5.sp
                )
            } else {
                Text(
                    text = "LOCKED",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    letterSpacing = 0.5.sp
                )
            }
        }
    }
}

/**
 * Detailed modal bottom sheet explaining what was accomplished, why the achievement
 * was unlocked, or step-by-step instructions on how to unlock it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MilestoneDetailBottomSheet(
    modifier: Modifier = Modifier,
    item: AchievementItem,
    onDismiss: () -> Unit,
    onReplayCelebration: (AchievementBadge) -> Unit
) {
    val tier = item.tier
    val isUnlocked = item.isUnlocked
    val isDarkTheme = isSystemInDarkTheme()
    val finColors = MaterialTheme.financialColors

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Medallion Shield
            Surface(
                shape = CircleShape,
                color = if (isUnlocked) tier.containerColor(isDarkTheme) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    width = 2.dp,
                    brush = if (isUnlocked) Brush.linearGradient(tier.borderGradientColors) else Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                        )
                    )
                ),
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = item.badge.icon,
                        contentDescription = item.title,
                        tint = if (isUnlocked) tier.onContainerColor(isDarkTheme) else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = 0.5f
                        ),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tier & Category & Status row
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isUnlocked) tier.badgeGlowColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isUnlocked) tier.borderGradientColors[0].copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = 0.4f
                        )
                    )
                ) {
                    Text(
                        text = tier.displayName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isUnlocked) tier.borderGradientColors[0] else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        letterSpacing = 0.8.sp
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isUnlocked) finColors.income.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = 0.6f
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isUnlocked) Icons.Default.Check else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (isUnlocked) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = 0.6f
                            ),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isUnlocked) "UNLOCKED" else "LOCKED",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isUnlocked) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = 0.6f
                            ),
                            letterSpacing = 0.5.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = item.category.displayName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = item.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (isUnlocked) {
                // Explanation card: What was accomplished
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tier.badgeGlowColor.copy(alpha = 0.12f),
                    border = BorderStroke(
                        1.dp,
                        tier.borderGradientColors[0].copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = tier.borderGradientColors[0],
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "WHAT WAS ACCOMPLISHED",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tier.borderGradientColors[0],
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = item.criteriaMetExplanation.ifBlank { item.description },
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            } else {
                // Guidance card: How to unlock
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "HOW TO UNLOCK",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = item.howToUnlock.ifBlank { item.description },
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                // Progress Bar if applicable
                if (item.targetProgress > 1.0) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Progress",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${item.currentProgress.toInt()} / ${item.targetProgress.toInt()}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { item.progressRatio },
                            color = tier.borderGradientColors[0],
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Action Buttons
            if (isUnlocked) {
                Button(
                    onClick = { onReplayCelebration(item.badge) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tier.borderGradientColors[0]
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = "Replay Celebration",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text(
                        text = "Close",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = "Got It",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
