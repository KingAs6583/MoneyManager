package com.fidluc.moneymanager.feature.achievements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.achievements.AchievementCategory
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.achievements.AchievementItem
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.achievements.components.GamifiedBadgeCard
import com.fidluc.moneymanager.feature.achievements.components.MilestoneDetailBottomSheet
import com.fidluc.moneymanager.feature.achievements.components.StreakLadderHeroCard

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
        val filtered = if (selectedCategory == null) {
            achievements
        } else {
            achievements.filter { it.category == selectedCategory }
        }
        filtered.sortedWith(
            compareByDescending<AchievementItem> { it.isUnlocked }
                .thenByDescending { it.progressRatio }
        )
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

                    items(
                        items = AchievementCategory.entries,
                        key = { it.name },
                        contentType = { "ACHIEVEMENT_CATEGORY_CHIP" }
                    ) { category ->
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
            items(
                items = displayedAchievements,
                key = { "grid_badge_${it.badge.name}" },
                contentType = { "ACHIEVEMENT_BADGE_CARD" }
            ) { item ->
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
