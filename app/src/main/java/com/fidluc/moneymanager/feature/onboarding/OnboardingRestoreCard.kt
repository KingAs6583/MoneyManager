package com.fidluc.moneymanager.feature.onboarding

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.fidluc.moneymanager.core.ui.util.launchWithAutoLockSuppression
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Compact fresh-install restore card allowing users to restore from Google Drive
 * or pick a local folder to auto-detect existing Money Manager backups.
 */
@Composable
fun OnboardingRestoreCard(
    onNavigateToDriveRestore: () -> Unit,
    onRestoreLocalBackup: (treeUri: Uri, backupUri: Uri, password: String?) -> Unit,
    modifier: Modifier = Modifier,
    isRestoring: Boolean = false,
    restoreErrorMessage: String? = null,
    onDismissRestoreError: () -> Unit = {}
) {
    val context = LocalContext.current
    val finColors = MaterialTheme.financialColors
    val dateFormatPattern = LocalDateFormat.current
    val formatter = LocalFinancialPrivacyFormatter.current

    var pickedTreeUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var scanNonce by rememberSaveable { mutableIntStateOf(0) }
    val pickedTreeUri = remember(pickedTreeUriString) { pickedTreeUriString?.let(Uri::parse) }
    var detectedBackups by remember { mutableStateOf<List<UserFolderBackupItem>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var scanErrorMessage by remember { mutableStateOf<String?>(null) }
    var passwordPromptItem by remember { mutableStateOf<UserFolderBackupItem?>(null) }
    var passwordInput by remember { mutableStateOf("") }

    suspend fun scanFolder(uri: Uri) {
        isScanning = true
        scanErrorMessage = null
        try {
            withContext(Dispatchers.IO) {
                UserWorkspaceFolders.persistTreePermission(context, uri)
            }
            detectedBackups = UserFolderBackupHelper.listDetectedBackups(context, uri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w("OnboardingRestoreCard", "Folder scan failed: ${e.message}")
            detectedBackups = emptyList()
            scanErrorMessage = e.message?.ifBlank { null }
                ?: "Unable to read backups from the selected folder."
        } finally {
            isScanning = false
        }
    }

    LaunchedEffect(pickedTreeUriString, scanNonce) {
        val uri = pickedTreeUri ?: return@LaunchedEffect
        if (detectedBackups.isEmpty() && scanErrorMessage == null) {
            scanFolder(uri)
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = OpenFolderWithHintContract()
    ) { uri ->
        context.securityManager.clearAutoLockSuppression()
        if (uri != null) {
            pickedTreeUriString = uri.toString()
            detectedBackups = emptyList()
            scanErrorMessage = null
            scanNonce++
        }
    }

    val isBusy = isRestoring || isScanning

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
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Google Drive", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = {
                        launchWithAutoLockSuppression(
                            context = context,
                            onNotFound = {
                                scanErrorMessage =
                                    "No folder picker app is available on this device."
                            }
                        ) {
                            folderPickerLauncher.launch(null)
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Local Folder", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (isScanning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        "Scanning folder for backups...",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else if (!scanErrorMessage.isNullOrBlank()) {
                InlineDismissibleErrorRow(
                    message = scanErrorMessage.orEmpty(),
                    maxLines = 2,
                    onDismiss = { scanErrorMessage = null }
                )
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
                        enabled = !isBusy,
                        modifier = Modifier.heightIn(min = 48.dp),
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
                        Text("Restore", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (!restoreErrorMessage.isNullOrBlank()) {
                InlineDismissibleErrorRow(
                    message = restoreErrorMessage,
                    maxLines = 3,
                    onDismiss = onDismissRestoreError
                )
            }
        }
    }

    passwordPromptItem?.let { item ->
        MoneyManagerAlertDialog(
            onDismissRequest = { passwordPromptItem = null },
            title = {
                Text(
                    "Enter Backup Password",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = {
                        Text(
                            "Password for ${item.fileName}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    placeholder = { Text("Backup password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = passwordInput.isNotBlank() && !isRestoring,
                    onClick = {
                        val tree = pickedTreeUri
                        val pass = passwordInput
                        passwordPromptItem = null
                        if (tree != null) {
                            onRestoreLocalBackup(tree, item.uri, pass)
                        }
                    }
                ) {
                    Text("Restore", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = {
                TextButton(onClick = { passwordPromptItem = null }) {
                    Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        )
    }
}

@Composable
private fun InlineDismissibleErrorRow(
    message: String,
    maxLines: Int,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text("Dismiss", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
