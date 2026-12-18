package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Summary card displaying active account counts, categories, transactions,
 * and time elapsed since the last SQLite database snapshot.
 */
@Composable
fun VaultOverviewCard(
    activeAccountCount: Int,
    categoryCount: Int,
    transactionCount: Int,
    lastBackupFormatted: String,
    hasLastBackup: Boolean,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = finColors.income,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Financial Vault",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Stored on this device • 100% offline & private",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                VaultStatColumn(
                    label = "Accounts",
                    value = activeAccountCount.toString(),
                    align = Alignment.Start
                )
                VaultStatColumn(
                    label = "Categories",
                    value = categoryCount.toString(),
                    align = Alignment.CenterHorizontally
                )
                VaultStatColumn(
                    label = "Transactions",
                    value = transactionCount.toString(),
                    align = Alignment.CenterHorizontally
                )
                VaultStatColumn(
                    label = "Last Backup",
                    value = lastBackupFormatted,
                    align = Alignment.End,
                    color = if (hasLastBackup) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun VaultStatColumn(
    label: String,
    value: String,
    align: Alignment.Horizontal,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Column(horizontalAlignment = align) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}
