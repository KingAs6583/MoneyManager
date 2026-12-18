package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.fidluc.moneymanager.core.ui.components.MoneyManagerAlertDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDialogDefaults
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Confirmation dialog before destructive or merge database operations.
 */
@Composable
fun RestoreConfirmationDialog(
    modifier: Modifier = Modifier,
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val finColors = MaterialTheme.financialColors

    MoneyManagerAlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(text = title.ifBlank { "Confirm Database Action" }) },
        text = {
            Text(
                text = message.ifBlank {
                    "Are you sure you want to proceed with this database operation?"
                }
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = MoneyManagerDialogDefaults.ButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = finColors.rose)
            ) {
                Text("Proceed")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

/**
 * Confirmation dialog before permanently deleting a local backup file.
 */
@Composable
fun DeleteLocalBackupDialog(
    modifier: Modifier = Modifier,
    fileName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    MoneyManagerAlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text("Delete Local Backup") },
        text = {
            Text("Are you sure you want to delete '$fileName'? This cannot be undone.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = MoneyManagerDialogDefaults.ButtonShape,
                colors = MoneyManagerDialogDefaults.destructiveButtonColors()
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

