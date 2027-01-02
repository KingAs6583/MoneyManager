package com.fidluc.moneymanager.feature.qalab

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Dedicated Developer & QA Test Lab for Milestones & Streaks.
 * Only accessible in debug mode. Provides one-click testing of all celebration
 * particle effects, dialogs, streak simulation, and badge state resets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AchievementTestLabScreen(
    modifier: Modifier = Modifier,
    achievementEngine: AchievementEngine,
    onNavigateBack: () -> Unit
) {
    if (!BuildConfig.DEBUG) return
    val finColors = MaterialTheme.financialColors
    val coroutineScope = rememberCoroutineScope()
    var pendingConfirmTitle by remember { mutableStateOf<String?>(null) }
    var pendingConfirmMessage by remember { mutableStateOf("") }
    var pendingConfirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    pendingConfirmTitle?.let { title ->
        pendingConfirmAction?.let { action ->
            ConfirmationDialog(
                title = title,
                message = pendingConfirmMessage,
                confirmButtonText = "Reset",
                isDestructive = true,
                onConfirm = {
                    action()
                    pendingConfirmTitle = null
                    pendingConfirmAction = null
                },
                onDismiss = {
                    pendingConfirmTitle = null
                    pendingConfirmAction = null
                }
            )
        }
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Milestone Test Lab",
                onNavigateBack = onNavigateBack
            )
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        LazyColumn(
            contentPadding = screenListContentPadding(
                top = innerPadding.calculateTopPadding() + 8.dp,
                extraBottom = innerPadding.calculateBottomPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Notice Card
            item(key = "lab_notice") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = finColors.gold.copy(alpha = 0.12f)
                    ),
                    border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "DEBUG TEST ENVIRONMENT",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = finColors.gold,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Test each celebration popup and animation on click, simulate streak days across Bronze, Silver, Titanium, and Gold, and toggle milestone state flags.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            // Streak Simulator Controls
            item(key = "streak_simulator_card") {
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
                        Text(
                            text = "STREAK SIMULATOR",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        // Row 1: Starter, 7 Days, 30 Days (Bronze)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch { achievementEngine.forceSetStreak(1) }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("1 Day", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch { achievementEngine.forceSetStreak(7) }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("7 Days", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch { achievementEngine.forceSetStreak(30) }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Color(0xFFCD7F32)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("30d Bronze", fontSize = 11.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Row 2: 90 Days (Silver), 180 Days (Titanium), 365 Days (Gold)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch { achievementEngine.forceSetStreak(90) }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Color(0xFFB0BEC5)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("90d Silver", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch { achievementEngine.forceSetStreak(180) }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Color(0xFF0284C7)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("180d Titan", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch { achievementEngine.forceSetStreak(365) }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Color(0xFFFFB300)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("365d Gold", fontSize = 11.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Reset button
                        Button(
                            onClick = {
                                pendingConfirmTitle = "Reset Streak to 0"
                                pendingConfirmMessage = "Reset current daily streak days to 0?"
                                pendingConfirmAction = {
                                    coroutineScope.launch { achievementEngine.forceSetStreak(0) }
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Reset Streak to 0",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Batch State Actions
            item(key = "batch_state_card") {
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
                        Text(
                            text = "BATCH STATE CONTROLS",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch { achievementEngine.unlockAllBadges() }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Unlock All", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    pendingConfirmTitle = "Lock All Badges"
                                    pendingConfirmMessage = "Lock all unlocked achievement badges?"
                                    pendingConfirmAction = {
                                        coroutineScope.launch { achievementEngine.lockAllBadges() }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Lock All", fontSize = 11.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch { achievementEngine.resetCelebratedBadges() }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Reset Celebrations", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    pendingConfirmTitle = "Full Milestone Factory Reset"
                                    pendingConfirmMessage =
                                        "Clear all streaks, unlocked badges, and celebrated badges?"
                                    pendingConfirmAction = {
                                        coroutineScope.launch { achievementEngine.resetAllMilestones() }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Full Factory Reset", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Milestone Test Items Header
            item(key = "milestones_list_header") {
                Text(
                    text = "ALL MILESTONES (${AchievementBadge.entries.size}) - TAP TO TRIGGER CELEBRATION",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                )
            }

            // List of all milestone celebration triggers
            items(
                items = AchievementBadge.entries,
                key = { "test_item_${it.name}" },
                contentType = { "test_badge_row" }
            ) { badge ->
                TestBadgeRow(
                    badge = badge,
                    onTrigger = {
                        achievementEngine.simulateTestCelebration(badge)
                    }
                )
            }
        }
    }
}

@Composable
private fun TestBadgeRow(
    modifier: Modifier = Modifier,
    badge: AchievementBadge,
    onTrigger: () -> Unit
) {
    val tier = badge.tier

    val borderBrush = remember(tier.borderGradientColors) {
        Brush.linearGradient(tier.borderGradientColors)
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            brush = borderBrush
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = tier.containerColor,
                border = BorderStroke(1.5.dp, borderBrush),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = badge.icon,
                        contentDescription = badge.title,
                        tint = tier.onContainerColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = badge.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = tier.badgeGlowColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = tier.displayName.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tier.borderGradientColors[0],
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = badge.description,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = onTrigger,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tier.containerColor,
                    contentColor = tier.onContainerColor
                ),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Test",
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Test", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
