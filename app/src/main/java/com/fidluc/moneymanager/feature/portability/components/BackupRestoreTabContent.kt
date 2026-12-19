package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.cloud.model.DriveBackupMetadata
import com.fidluc.moneymanager.core.data.portability.LocalBackupItem
import com.fidluc.moneymanager.core.data.portability.UserFolderBackupItem
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.feature.portability.BackupSummaryUiState
import com.fidluc.moneymanager.feature.portability.DriveBackupUiState
import com.fidluc.moneymanager.feature.portability.UserFolderBackupUiState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 2-Tab Backup & Restore Hub:
 * - Cloud Sync: Vault Overview + Google Drive Cloud Backup
 * - Local & Export: User Workspace Auto-Backup, Local Snapshots, Manual Export/Restore
 */
private val BACKUP_TABS = listOf("Cloud Sync", "Local & Export")

@Composable
fun BackupRestoreTabContent(
    modifier: Modifier = Modifier,
    summaryState: BackupSummaryUiState,
    driveStateFlow: StateFlow<DriveBackupUiState>,
    userFolderStateFlow: StateFlow<UserFolderBackupUiState>,
    onQuickBackupClick: () -> Unit,
    onExportDbClick: () -> Unit,
    onExportFyDbClick: () -> Unit,
    onRestoreDbClick: () -> Unit,
    onRestoreLocalClick: (LocalBackupItem) -> Unit,
    onShareLocalClick: (LocalBackupItem) -> Unit,
    onDeleteLocalClick: (LocalBackupItem) -> Unit,
    onRefreshBackupsClick: () -> Unit,
    onEncryptionToggle: (Boolean) -> Unit,
    onConnectGoogleDriveClick: () -> Unit = {},
    onDisconnectGoogleDriveClick: () -> Unit = {},
    onBackupToGoogleDriveClick: () -> Unit = {},
    onRestoreGoogleDriveClick: (DriveBackupMetadata) -> Unit = {},
    onDeleteGoogleDriveClick: (DriveBackupMetadata) -> Unit = {},
    onRefreshGoogleDriveClick: () -> Unit = {},
    onAutoDriveBackupToggle: (Boolean) -> Unit = {},
    onChooseWorkspaceFolderClick: () -> Unit = {},
    onToggleLocalAutoBackup: (Boolean) -> Unit = {},
    onBackupToUserFolderNowClick: () -> Unit = {},
    onRefreshUserFolderBackupsClick: () -> Unit = {},
    onRestoreUserFolderBackupClick: (UserFolderBackupItem) -> Unit = {}
) {
    val dateFormatPattern = LocalDateFormat.current
    val lastBackupFormatted = remember(summaryState.lastBackupTimestamp, dateFormatPattern) {
        summaryState.lastBackupTimestamp?.let { ts ->
            val diffMs = System.currentTimeMillis() - ts
            val diffHours = diffMs / (1000 * 60 * 60)
            when {
                diffHours < 1 -> "Just now"
                diffHours < 24 -> "${diffHours}h ago"
                diffHours < 48 -> "Yesterday"
                else -> DateUtils.formatDate(ts, dateFormatPattern)
            }
        } ?: "None yet"
    }

    val tabs = BACKUP_TABS
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = pagerState.currentPage == index,
                    onClick = {
                        coroutineScope.launch { pagerState.animateScrollToPage(index) }
                    },
                    text = {
                        Text(
                            text = title,
                            fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 0,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            when (page) {
                0 -> {
                    val driveState by driveStateFlow.collectAsStateWithLifecycle()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        VaultOverviewCard(
                            activeAccountCount = summaryState.activeAccountCount,
                            categoryCount = summaryState.categoryCount,
                            transactionCount = summaryState.transactionCount,
                            lastBackupFormatted = lastBackupFormatted,
                            hasLastBackup = summaryState.lastBackupTimestamp != null
                        )

                        SectionLabel("Google Drive Cloud Sync")

                        GoogleDriveBackupCard(
                            isConnected = driveState.isDriveConnected,
                            accountEmail = driveState.driveAccountEmail,
                            isBusy = driveState.isDriveBusy,
                            cloudBackups = driveState.driveBackups,
                            isAutoBackupEnabled = driveState.isAutoDriveBackupEnabled,
                            lastSyncedTimestamp = driveState.lastDriveSyncTimestamp,
                            onAutoBackupToggle = onAutoDriveBackupToggle,
                            onConnectClick = onConnectGoogleDriveClick,
                            onDisconnectClick = onDisconnectGoogleDriveClick,
                            onBackupClick = onBackupToGoogleDriveClick,
                            onRestoreClick = onRestoreGoogleDriveClick,
                            onDeleteClick = onDeleteGoogleDriveClick,
                            onRefreshClick = onRefreshGoogleDriveClick
                        )
                    }
                }

                1 -> {
                    val folderState by userFolderStateFlow.collectAsStateWithLifecycle()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SectionLabel("User Workspace & Auto-Backup")

                        UserFolderBackupCard(
                            workspacePath = folderState.userWorkspaceDisplayPath,
                            isLocalAutoBackupEnabled = folderState.isLocalAutoBackupEnabled,
                            lastAutoBackupTs = folderState.lastLocalAutoBackupTimestamp,
                            detectedBackups = folderState.userFolderBackups,
                            onChooseFolderClick = onChooseWorkspaceFolderClick,
                            onToggleAutoBackup = onToggleLocalAutoBackup,
                            onBackupNowClick = onBackupToUserFolderNowClick,
                            onRefreshClick = onRefreshUserFolderBackupsClick,
                            onRestoreBackupClick = onRestoreUserFolderBackupClick
                        )

                        SectionLabel("Local Snapshots")

                        QuickBackupCard(
                            isEncryptionEnabled = summaryState.isEncryptionEnabled,
                            onEncryptionToggle = onEncryptionToggle,
                            onQuickBackupClick = onQuickBackupClick
                        )

                        LocalBackupsListCard(
                            localBackups = summaryState.localBackups,
                            onRefreshBackupsClick = onRefreshBackupsClick,
                            onRestoreLocalClick = onRestoreLocalClick,
                            onShareLocalClick = onShareLocalClick,
                            onDeleteLocalClick = onDeleteLocalClick
                        )

                        SectionLabel("Manual Export & Restore")

                        ExternalFileBackupCard(
                            fiscalYearLabel = summaryState.fiscalYearLabel,
                            onExportDbClick = onExportDbClick,
                            onRestoreDbClick = onRestoreDbClick,
                            onExportFyDbClick = onExportFyDbClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}
