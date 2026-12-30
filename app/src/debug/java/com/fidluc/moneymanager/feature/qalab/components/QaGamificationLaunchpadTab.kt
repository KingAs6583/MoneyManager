package com.fidluc.moneymanager.feature.qalab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem
import com.fidluc.moneymanager.core.ui.components.SettingsSwitchItem
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.core.ui.icons.Timeline
import com.fidluc.moneymanager.feature.qalab.QaGamificationUiState
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
internal fun QaGamificationLaunchpadTab(
    gamification: QaGamificationUiState,
    bottomPadding: Dp = 0.dp,
    onSetStreakDays: (Int) -> Unit,
    onUnlockAllBadges: () -> Unit,
    onResetAllMilestones: () -> Unit,
    onSetOnboardingCompleted: (Boolean) -> Unit,
    onNavigateToTestLab: () -> Unit,
    onNavigateToOnboarding: () -> Unit,
    onNavigateToCapitalLab: () -> Unit,
    onNavigateToFinancialReports: () -> Unit,
    onNavigateToStatementImport: () -> Unit,
    onNavigateToRecordTrade: () -> Unit,
    onNavigateToTaxTemplateEditor: () -> Unit,
    onNavigateToCreateAccount: () -> Unit,
    onNavigateToCreateDebtLoan: () -> Unit,
    onNavigateToCreateAsset: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToTaxAndPnl: () -> Unit = {},
    onNavigateToEnvelopes: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val windowWidthDp =
        with(density) { LocalWindowInfo.current.containerSize.width.toDp().value.toInt() }
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    var pendingBadgeConfirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    pendingBadgeConfirm?.let { (label, action) ->
        ConfirmationDialog(
            title = "Confirm $label",
            message = "Reset milestone state ($label)?",
            confirmButtonText = "Confirm",
            isDestructive = true,
            onConfirm = {
                action()
                pendingBadgeConfirm = null
            },
            onDismiss = { pendingBadgeConfirm = null }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = bottomPadding + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "gamification_group") {
            SettingsGroup(title = "Gamification & Streak Simulator") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Current / Longest Streak",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${gamification.currentStreakDays}d / ${gamification.longestStreakDays}d",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = finColors.income
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Unlocked Badges",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${gamification.unlockedBadgesCount} / ${AchievementBadge.entries.size}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.gold
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            1 to "1d",
                            7 to "7d",
                            30 to "30d",
                            90 to "90d",
                            180 to "180d",
                            365 to "365d"
                        )
                            .forEach { (days, label) ->
                                OutlinedButton(
                                    onClick = { onSetStreakDays(days) },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                ) {
                                    Text(label, fontSize = 12.sp)
                                }
                            }
                        OutlinedButton(
                            onClick = {
                                pendingBadgeConfirm = "Reset Streak" to { onSetStreakDays(0) }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("0 (Reset)", fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onUnlockAllBadges,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = finColors.gold)
                        ) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Unlock All",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                pendingBadgeConfirm = "Reset Badges" to onResetAllMilestones
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Reset Badges",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                SettingsNavigationItem(
                    title = "Particle & Animation Test Lab",
                    subtitle = "Test celebration popups and particle physics",
                    icon = Icons.Outlined.Star,
                    onClick = onNavigateToTestLab
                )
            }
        }

        item(key = "onboarding_qa_group") {
            SettingsGroup(title = "Onboarding Walkthrough (QA)") {
                SettingsSwitchItem(
                    title = "Onboarding Completed Flag",
                    subtitle = "Uncheck to restart into onboarding walkthrough",
                    checked = gamification.isOnboardingCompleted,
                    onCheckedChange = onSetOnboardingCompleted,
                    icon = Icons.Default.Info
                )
                SettingsNavigationItem(
                    title = "Replay Onboarding Tour",
                    subtitle = "Launch the multi-step onboarding introduction",
                    icon = Icons.Default.PlayArrow,
                    onClick = onNavigateToOnboarding
                )
            }
        }

        item(key = "display_accessibility_group") {
            SettingsGroup(title = "Display, Theme & Privacy Snapshot") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Font Scale: ${"%.2f".format(density.fontScale)}x • Width: ${windowWidthDp}dp • ${configuration.densityDpi}dpi",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Theme: ${if (isDarkTheme) "Dark" else "Light"} • Scaler: ${gamification.privacyScalerMode} • Scale: ${gamification.numberScaleSystem}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "qa_launchpad_group") {
            SettingsGroup(title = "QA Labs & Entry Flow Launchpad") {
                SettingsNavigationItem(
                    title = "Tax & Profit/Loss",
                    subtitle = "Inspect regime comparisons, advance tax & exports",
                    icon = Icons.Outlined.ReceiptLong,
                    onClick = onNavigateToTaxAndPnl
                )
                SettingsNavigationItem(
                    title = "Envelopes & Rules Hub",
                    subtitle = "Verify FlowRow badges, 100.008% warning & transfers",
                    icon = Icons.Filled.Storage,
                    onClick = onNavigateToEnvelopes
                )
                SettingsNavigationItem(
                    title = "Display & Privacy Settings",
                    subtitle = "Toggle Light/Dark, Privacy Scaler & Number Scale System",
                    icon = Icons.Default.Settings,
                    onClick = onNavigateToSettings
                )
                SettingsNavigationItem(
                    title = "Capital & Equity Inspector",
                    subtitle = "Inspect Opening Balances Equity, Assets & STCG/LTCG",
                    icon = Icons.Filled.Storage,
                    onClick = onNavigateToCapitalLab
                )
                SettingsNavigationItem(
                    title = "Financial Reports (P&L / Balance Sheet)",
                    subtitle = "Verify formal accounting statements and CSV exports",
                    icon = Icons.Outlined.ReceiptLong,
                    onClick = onNavigateToFinancialReports
                )
                SettingsNavigationItem(
                    title = "Bank Statement Import Wizard",
                    subtitle = "Test CSV/Excel/PDF streaming parser and column mapping",
                    icon = Icons.Filled.FileUpload,
                    onClick = onNavigateToStatementImport
                )
                SettingsNavigationItem(
                    title = "Record Trade Execution",
                    subtitle = "Test stock buy/sell and swing trade flows",
                    icon = Icons.Filled.Timeline,
                    onClick = onNavigateToRecordTrade
                )
                SettingsNavigationItem(
                    title = "Tax Template Editor",
                    subtitle = "Test custom tax bracket builders and JSON editor",
                    icon = Icons.Default.Settings,
                    onClick = onNavigateToTaxTemplateEditor
                )
                SettingsNavigationItem(
                    title = "Create Account",
                    subtitle = "Open the new Account creation form",
                    icon = Icons.Default.Add,
                    onClick = onNavigateToCreateAccount
                )
                SettingsNavigationItem(
                    title = "Create Debt / Loan",
                    subtitle = "Open personal lending/borrowing or formal loan form",
                    icon = Icons.Default.Add,
                    onClick = onNavigateToCreateDebtLoan
                )
                SettingsNavigationItem(
                    title = "Capitalize Physical Asset",
                    subtitle = "Open asset capitalization & depreciation setup",
                    icon = Icons.Default.Add,
                    onClick = onNavigateToCreateAsset
                )
            }
        }
    }
}
