package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.data.portability.UserFolderBackupItem
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Card for User-Space Workspace Folder (Backups/, Reports/, Statements/),
 * offline WorkManager daily auto-backup, and detected backup restore.
 */
@Composable
fun UserFolderBackupCard(
    workspacePath: String?,
    isLocalAutoBackupEnabled: Boolean,
    lastAutoBackupTs: Long,
    detectedBackups: List<UserFolderBackupItem>,
    onChooseFolderClick: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onBackupNowClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onRestoreBackupClick: (UserFolderBackupItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors
    val hasFolder = !workspacePath.isNullOrBlank()
    val dateFormatPattern = LocalDateFormat.current
    val formatter = LocalFinancialPrivacyFormatter.current

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = "Designated Workspace Folder",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = workspacePath
                            ?: "Suggested: ${UserWorkspaceFolders.RECOMMENDED_FOLDER_HINT}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasFolder) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = formatter.subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(onClick = onChooseFolderClick) {
                    Text(if (hasFolder) "Change" else "Choose", maxLines = 1, softWrap = false)
                }
            }

            Text(
                text = "Organizes Backups/, Reports/, and Statements/ in one folder so exports & imports open there by default.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (hasFolder) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Text(
                            text = "Daily Offline Auto-Backup (Keep 5)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Automatic backups are unencrypted .db snapshots",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (lastAutoBackupTs > 0L) {
                            Text(
                                text = "Last saved: ${
                                    DateUtils.formatDateWithTime(
                                        lastAutoBackupTs,
                                        dateFormatPattern,
                                        "hh:mm a"
                                    )
                                }",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Switch(
                        checked = isLocalAutoBackupEnabled,
                        onCheckedChange = onToggleAutoBackup
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onBackupNowClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save to Folder Now", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = onRefreshClick) {
                        Text("Scan")
                    }
                }

                if (detectedBackups.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Detected Backups (${detectedBackups.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    detectedBackups.take(5).forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Text(
                                    text = item.fileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = formatter.titleMaxLines,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatSize(item.sizeBytes)} · ${
                                        DateUtils.formatDateWithTime(
                                            item.lastModified,
                                            dateFormatPattern,
                                            "hh:mm a"
                                        )
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            TextButton(onClick = { onRestoreBackupClick(item) }) {
                                Text("Restore")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatSize(bytes: Long): String {
    val kb = bytes / 1024.0
    return if (kb >= 1024.0) {
        "${formatFixed(kb / 1024.0, 1)} MB"
    } else {
        "${formatFixed(kb.coerceAtLeast(1.0), 0)} KB"
    }
}
