package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.data.portability.BackupProgressUiState
import com.fidluc.moneymanager.core.ui.components.MoneyManagerAlertDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDialogDefaults
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Progress and status dialog for ongoing database operations (Backup, Restore, Merge).
 */
@Composable
fun PortabilityProgressDialog(
    modifier: Modifier = Modifier,
    progress: BackupProgressUiState,
    onDismiss: () -> Unit
) {
    val finColors = MaterialTheme.financialColors

    MoneyManagerAlertDialog(
        onDismissRequest = {
            if (!progress.isProcessing) {
                onDismiss()
            }
        },
        modifier = modifier,
        icon = {
            when {
                progress.isSuccess -> Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = finColors.income,
                    modifier = Modifier.size(36.dp)
                )

                progress.isError -> Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = finColors.rose,
                    modifier = Modifier.size(36.dp)
                )

                else -> Icon(
                    imageVector = Icons.Filled.Storage,
                    contentDescription = null,
                    tint = finColors.walletBlue,
                    modifier = Modifier.size(36.dp)
                )
            }
        },
        title = {
            Text(
                text = when {
                    progress.isSuccess -> "Operation Completed"
                    progress.isError -> "Operation Failed"
                    else -> "Processing Database..."
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val displayMsg = when {
                    progress.isError -> progress.errorMessage ?: "An unexpected error occurred."
                    progress.isSuccess -> progress.successMessage
                        ?: "Database operation finished successfully."

                    else -> progress.currentStep
                }
                Text(
                    text = displayMsg,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = if (progress.isError) finColors.rose else MaterialTheme.colorScheme.onSurface
                )
                if (progress.isProcessing) {
                    if (progress.progress > 0f) {
                        LinearProgressIndicator(
                            progress = { progress.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = finColors.income
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = finColors.walletBlue
                        )
                    }
                    Text(
                        text = "Please do not close or minimize the app during database operations.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        confirmButton = {
            if (!progress.isProcessing) {
                Button(
                    onClick = onDismiss,
                    shape = MoneyManagerDialogDefaults.ButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (progress.isError) finColors.rose else finColors.income
                    )
                ) {
                    Text("Dismiss")
                }
            }
        }
    )
}
