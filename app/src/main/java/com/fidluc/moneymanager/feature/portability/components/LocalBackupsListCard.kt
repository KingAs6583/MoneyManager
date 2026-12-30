package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.data.portability.LocalBackupItem
import com.fidluc.moneymanager.core.ui.icons.Restore
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

/**
 * Card displaying rolling local SQLite database backups with restore, share, and delete actions.
 */
@Composable
fun LocalBackupsListCard(
    localBackups: List<LocalBackupItem>,
    onRefreshBackupsClick: () -> Unit,
    onRestoreLocalClick: (LocalBackupItem) -> Unit,
    onShareLocalClick: (LocalBackupItem) -> Unit,
    onDeleteLocalClick: (LocalBackupItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors
    val dateFormatPattern = LocalDateFormat.current

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.getDefault(), "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Storage,
                        contentDescription = null,
                        tint = finColors.walletBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Saved Local Backups (${localBackups.size}/5)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onRefreshBackupsClick) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = "Restore, share, or upload your previous backups to Google Drive.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (localBackups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No local backups yet. Tap 'Create Quick Backup' above to create one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    localBackups.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (item.isEncrypted) Icons.Default.Lock else Icons.Filled.Storage,
                                contentDescription = null,
                                tint = if (item.isEncrypted) finColors.income else finColors.walletBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val formatter = LocalFinancialPrivacyFormatter.current
                                Text(
                                    text = item.fileName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = formatter.titleMaxLines,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${
                                            DateUtils.formatDateWithTime(
                                                item.timestamp,
                                                dateFormatPattern,
                                                "HH:mm"
                                            )
                                        } • ${
                                            formatBytes(
                                                item.sizeBytes
                                            )
                                        }",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = formatter.subtitleMaxLines,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.isEncrypted) {
                                        Text(
                                            text = "ENC",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.income,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(finColors.income.copy(alpha = 0.15f))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }

                            IconButton(onClick = { onRestoreLocalClick(item) }) {
                                Icon(
                                    imageVector = Icons.Filled.Restore,
                                    contentDescription = "Restore this backup",
                                    tint = finColors.walletBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { onShareLocalClick(item) }) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share or Save to Google Drive",
                                    tint = finColors.income,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { onDeleteLocalClick(item) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete backup",
                                    tint = finColors.rose,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
