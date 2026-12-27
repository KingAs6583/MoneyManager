package com.fidluc.moneymanager.feature.onboarding

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.data.portability.OpenFolderWithHintContract
import com.fidluc.moneymanager.core.data.portability.UserFolderBackupHelper
import com.fidluc.moneymanager.core.data.portability.UserFolderBackupItem
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.security.securityManager
import com.fidluc.moneymanager.core.ui.components.MoneyManagerAlertDialog
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Compact fresh-install restore card allowing users to restore from Google Drive
 * or pick a local folder to auto-detect existing Money Manager backups.
 */
@Composable
fun OnboardingRestoreCard(
    onNavigateToDriveRestore: () -> Unit,
    onRestoreLocalBackup: (treeUri: Uri, backupUri: Uri, password: String?) -> Unit,
    modifier: Modifier = Modifier,
    restoreErrorMessage: String? = null,
    onDismissRestoreError: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val finColors = MaterialTheme.financialColors
    val dateFormatPattern = LocalDateFormat.current
    val formatter = LocalFinancialPrivacyFormatter.current

    var pickedTreeUri by remember { mutableStateOf<Uri?>(null) }
    var detectedBackups by remember { mutableStateOf<List<UserFolderBackupItem>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var passwordPromptItem by remember { mutableStateOf<UserFolderBackupItem?>(null) }
    var passwordInput by remember { mutableStateOf("") }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = OpenFolderWithHintContract()
    ) { uri ->
        context.securityManager.clearAutoLockSuppression()
        if (uri != null) {
            pickedTreeUri = uri
            isScanning = true
            scope.launch {
                UserWorkspaceFolders.persistTreePermission(context, uri)
                detectedBackups = UserFolderBackupHelper.listDetectedBackups(context, uri)
                isScanning = false
            }
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Already have a backup?",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Restore from Google Drive or pick your local folder (e.g. ${UserWorkspaceFolders.RECOMMENDED_FOLDER_HINT}) to auto-detect backups.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateToDriveRestore,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Google Drive", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = {
                        context.securityManager.suppressNextAutoLock()
                        try {
                            folderPickerLauncher.launch(null)
                        } catch (_: ActivityNotFoundException) {
                            context.securityManager.clearAutoLockSuppression()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Local Folder", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (isScanning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                    Text(
                        "Scanning folder for backups...",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else if (pickedTreeUri != null && detectedBackups.isEmpty()) {
                Text(
                    text = "No .db or .enc backups found in the selected folder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (detectedBackups.isNotEmpty()) {
                val latest = detectedBackups.first()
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
                            text = latest.fileName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.income,
                            maxLines = formatter.titleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = DateUtils.formatDateWithTime(
                                latest.lastModified,
                                dateFormatPattern,
                                "hh:mm a"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = formatter.subtitleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            onDismissRestoreError()
                            if (latest.isEncrypted) {
                                passwordInput = ""
                                passwordPromptItem = latest
                            } else {
                                pickedTreeUri?.let { tree ->
                                    onRestoreLocalBackup(tree, latest.uri, null)
                                }
                            }
                        }
                    ) {
                        Text("Restore")
                    }
                }
            }

            if (!restoreErrorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = restoreErrorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismissRestoreError) {
                        Text("Dismiss")
                    }
                }
            }
        }
    }

    passwordPromptItem?.let { item ->
        MoneyManagerAlertDialog(
            onDismissRequest = { passwordPromptItem = null },
            title = { Text("Enter Backup Password") },
            text = {
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("Password for ${item.fileName}") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val tree = pickedTreeUri
                        val pass = passwordInput
                        passwordPromptItem = null
                        if (tree != null) {
                            onRestoreLocalBackup(tree, item.uri, pass)
                        }
                    }
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { passwordPromptItem = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
