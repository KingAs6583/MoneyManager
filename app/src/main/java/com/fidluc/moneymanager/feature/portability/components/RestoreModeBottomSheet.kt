package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.data.portability.RestoreMode
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Bottom Sheet for selecting JSON restore mode (Full Restore vs Merge & Append).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JsonRestoreModeBottomSheet(
    modifier: Modifier = Modifier,
    onDismissRequest: () -> Unit,
    onModeSelected: (RestoreMode) -> Unit
) {
    val finColors = MaterialTheme.financialColors

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Select Database Restore Mode",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Mode 1: Full Restore
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onModeSelected(RestoreMode.FULL_RESTORE) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = 0.5f
                    )
                ),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, finColors.rose.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = finColors.rose,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Full Restore (Replace Database)",
                            fontWeight = FontWeight.Bold,
                            color = finColors.rose
                        )
                    }
                    Text(
                        text = "Replaces existing database with backup snapshot. An automatic rollback safety copy is created before wiping.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Mode 2: Merge / Append
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onModeSelected(RestoreMode.MERGE_APPEND) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = 0.5f
                    )
                ),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, finColors.income.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = finColors.income,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Merge & Append Records",
                            fontWeight = FontWeight.Bold,
                            color = finColors.income
                        )
                    }
                    Text(
                        text = "Preserves current database records and appends missing transactions. Existing identical entries are automatically skipped.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * Bottom Sheet for selecting SQLite database snapshot restore mode (Wipe vs Smart Merge).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DbRestoreModeBottomSheet(
    modifier: Modifier = Modifier,
    onDismissRequest: () -> Unit,
    onOptionSelected: (isMerge: Boolean) -> Unit
) {
    val finColors = MaterialTheme.financialColors

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Select Database Restore Mode",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Mode 1: Full Restore
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOptionSelected(false) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = 0.5f
                    )
                ),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, finColors.rose.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = finColors.rose,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Full Restore (Wipe & Replace)",
                            fontWeight = FontWeight.Bold,
                            color = finColors.rose
                        )
                    }
                    Text(
                        text = "Replaces existing database tables with the backup snapshot. An automated safety snapshot is preserved before wiping. Money Manager will restart automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Mode 2: Smart Merge & Append
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOptionSelected(true) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = 0.5f
                    )
                ),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, finColors.income.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = finColors.income,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Smart Merge & Append Records",
                            fontWeight = FontWeight.Bold,
                            color = finColors.income
                        )
                    }
                    Text(
                        text = "Diffs accounts and transactions using SQLite. Preserves existing data, auto-imports missing accounts, skips duplicates, and appends new transactions hot with zero app restart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

