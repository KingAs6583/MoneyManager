package com.fidluc.moneymanager.core.cloud

/**
 * Central configuration and credentials placeholder for Google Drive API integration.
 *
 * TO ACTIVATE REAL GOOGLE DRIVE BACKUPS:
 * 1. Go to Google Cloud Console: https://console.cloud.google.com
 * 2. Create or select your project and enable the "Google Drive API".
 * 3. Configure the OAuth Consent Screen (External, App Name: "Money Manager", Scope: ".../auth/drive.file").
 * 4. Create an OAuth 2.0 Client ID for Android:
 *    - Package name: com.fidluc.moneymanager
 *    - SHA-1 Fingerprint: Run `./gradlew :app:signingReport` and copy the SHA-1 for debug & release.
 * 5. (Optional for backend / web auth): Paste your Web Client ID into [OAUTH_WEB_CLIENT_ID] below.
 */
object GoogleDriveConfig {

    /**
     * Google Cloud Project ID.
     */
    const val PROJECT_ID = "money-manager-515315"

    /**
     * Dedicated folder name inside the user's root Google Drive.
     * Backups will be organized inside this folder so users can easily see and manage them.
     */
    const val BACKUP_FOLDER_NAME = "MoneyManager Backups"

    /**
     * Recommended Drive Scope: Per-file access.
     * Grants access only to files created or opened by MoneyManager.
     * Does NOT give access to other files or folders in the user's Google Drive.
     */
    const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.file"

    /**
     * OAuth 2.0 Client ID for MoneyManager.
     */
    const val OAUTH_CLIENT_ID =
        "205802035685-j1od151p1j453igggtep60qqhhqihgrh.apps.googleusercontent.com"

    @Deprecated("Use OAUTH_CLIENT_ID", ReplaceWith("OAUTH_CLIENT_ID"))
    const val OAUTH_WEB_CLIENT_ID = OAUTH_CLIENT_ID

    /**
     * Checks whether Google Drive credentials have been configured.
     * Returns true once [OAUTH_CLIENT_ID] is replaced with a real Google Client ID.
     */
    val isConfigured: Boolean
        get() = OAUTH_CLIENT_ID.isNotBlank() && !OAUTH_CLIENT_ID.startsWith("PLACEHOLDER")
}
