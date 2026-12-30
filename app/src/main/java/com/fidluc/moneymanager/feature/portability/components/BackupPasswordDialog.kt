package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.fidluc.moneymanager.core.ui.components.PasswordPromptDialog

/**
 * Typed purpose for [BackupPasswordDialog] distinguishing encryption vs decryption flows.
 */
enum class BackupPasswordPurpose(val isSettingPassword: Boolean) {
    QUICK_BACKUP(true),
    EXPORT_DB(true),
    DRIVE_BACKUP(true),
    USER_FOLDER_BACKUP(true),
    RESTORE_URI(false),
    MERGE_URI(false),
    RESTORE_LOCAL(false),
    MERGE_LOCAL(false),
    DRIVE_RESTORE(false)
}

/**
 * Dialog for setting or entering an AES-256 backup encryption password.
 */
@Composable
fun BackupPasswordDialog(
    modifier: Modifier = Modifier,
    purpose: BackupPasswordPurpose?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isSettingPassword = purpose?.isSettingPassword == true

    PasswordPromptDialog(
        title = if (isSettingPassword) {
            "Set Backup Encryption Password"
        } else {
            "Enter Backup Decryption Password"
        },
        description = if (isSettingPassword) {
            "Enter a password to encrypt this database snapshot with AES-256-GCM. You will need this password to restore."
        } else {
            "This backup is encrypted with AES-256-GCM. Please enter the password used during export."
        },
        label = "Password",
        confirmLabel = "Confirm",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        modifier = modifier
    )
}
