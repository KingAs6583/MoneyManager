# Google Drive API Compliance, Legal & Implementation Guide

This document outlines the complete legal compliance, Google Play policy requirements, OAuth
verification protocol, and codebase architecture for integrating Google Drive cloud backup and
restore into MoneyManager.

---

## 1. Architectural Strategy & Scope Selection

### A. Recommended Scope: `DriveScopes.DRIVE_FILE`

* **OAuth Scope URI**: `https://www.googleapis.com/auth/drive.file`
* **Storage Location**: Dedicated folder in the user's Google Drive root named
  `MoneyManager Backups`.
* **Access Boundary**: Per-file access. The application can **only** read, edit, and delete files
  that it created itself or that the user specifically selects. It has zero visibility into any
  other user folders, photos, or documents.
* **Why this scope?**:
    1. **Compliance Friction**: Google classifies `drive.file` as a non-sensitive / recommended
       scope. It does not require expensive third-party security audits (CASA tier 2/3) required by
       broad drive scopes.
    2. **User Trust**: Users can see their `.enc` or `.db` backup archives directly in Google Drive,
       verify their existence, and manually download them to desktop storage if desired.
    3. **Zero-Knowledge Privacy**: When backup encryption is enabled, data is encrypted locally
       using **AES-256-GCM with PBKDF2 (100,000 iterations)** *before* streaming to Google Drive.
       Neither Google nor third parties can inspect transaction content.

---

## 2. Legal, Policy & Privacy Requirements

### A. Privacy Policy Mandatory Clause

You must update your published Privacy Policy (linked at
`https://kingas6583-solutions.blogspot.com/p/privacy-policy.html`) to include the following section
before requesting OAuth verification or publishing to Google Play:

```markdown
### 4. Google Drive Cloud Backup & Restore (Optional)
MoneyManager provides an optional feature allowing users to back up and restore their financial database using their personal Google Drive account.

- **Data Transferred**: When you initiate a backup, an encrypted or raw copy of your local MoneyManager database is uploaded directly from your device to your personal Google Drive storage.
- **Zero Developer Access**: MoneyManager does not operate intermediate servers or databases. Your financial records, accounts, and credentials are never transmitted to, collected by, or viewed by the developer or any third party.
- **Encryption at Rest**: If password protection is enabled, backup archives are encrypted with AES-256-GCM before leaving your device.
- **Data Deletion**: You can permanently delete your backup files at any time either within the MoneyManager application or directly via Google Drive.
- **Google API User Data Policy Compliance**: MoneyManager's use and transfer of information received from Google APIs to any other app will adhere to the Google API Services User Data Policy, including the Limited Use requirements.
```

### B. Google Play Console: Data Safety Form

When releasing an update with Google Drive integration, complete the Google Play **Data Safety**
questionnaire with these exact answers:

1. **Does your app collect or share any of the required user data types?**
    - **Yes** (Only when user opts into Google Drive backup).
2. **Is all of the user data collected by your app encrypted in transit?**
    - **Yes** (All network traffic is encrypted via HTTPS/TLS; password-protected manual backup
      payloads are additionally encrypted at rest via AES-256-GCM before upload, whereas scheduled
      auto-backups currently upload raw `.db` files over TLS).
3. **Do you provide a way for users to request that their data be deleted?**
    - **Yes** (Users can delete backups inside the app or directly in Google Drive; local data is
      wiped via Database Reset).
4. **Data Categories**:
    - **Personal Info > Email address**:
        - *Collected?* Yes (Used strictly on-device for Google Sign-In state display).
        - *Shared?* No.
        - *Ephemeral processing?* Yes.
        - *Purpose*: Account management / App functionality.
    - **Files and docs > Other user files**:
        - *Collected?* Yes (Financial database archive uploaded to user's Drive at user request).
        - *Shared?* No.
        - *Purpose*: Backup and restore / App functionality.

---

## 3. Google Cloud Console & Credentials Protocol

### A. Google Cloud Project Setup

1. Open the [Google Cloud Console](https://console.cloud.google.com).
2. Create or select a project named `MoneyManager`.
3. Navigate to **APIs & Services > Library** and enable **Google Drive API**.

### B. OAuth Consent Screen Configuration

1. Navigate to **APIs & Services > OAuth consent screen**.
2. Select **External** user type and click **Create**.
3. Fill in:
    - **App Name**: `Money Manager`
    - **User support email**: Your developer email.
    - **Developer contact information**: Your developer email.
    - **Authorized domains**: Domain hosting your privacy policy (e.g., `blogspot.com`).
4. Click **Add or Remove Scopes**:
    - Filter and select: `.../auth/drive.file` (*Create new Drive files, or modify existing files
      that you open with an app*).
5. For initial testing, add your own email under **Test Users**.

### C. Android OAuth 2.0 Client ID

Because the `debug` build type uses `applicationIdSuffix = ".debug"` so it can be installed
side-by-side with the signed release app, **debug and production require separate Android OAuth 2.0
Client IDs** in Google Cloud Console:

1. Navigate to **APIs & Services > Credentials > Create Credentials > OAuth client ID**.
2. Select **Android**.
3. Create a client for each build variant you test/ship:
    - **Production / Release**:
        - Package Name: `com.fidluc.moneymanager`
        - SHA-1 Fingerprint: Obtain from your Google Play App Signing key (Play Console > Setup >
          App Signing) or your release keystore.
    - **Debug** (required to test Google Drive OAuth in `debug` builds):
        - Package Name: `com.fidluc.moneymanager.debug`
        - SHA-1 Fingerprint: Obtain by running `./gradlew :app:signingReport` (under
          `Variant: debug`).
    - *(Optional)* If testing Drive OAuth in `uitest`, register `com.fidluc.moneymanager.uitest`
      with its corresponding SHA-1 as well.

---

## 4. Code Implementation Architecture & File Checklist

> [!NOTE]
> This section reflects the original pre-implementation blueprint (`GoogleDriveAuthHelper.kt` and
> `play-services-auth`). The current implementation uses Google Identity Services
> `AuthorizationClient`, `GoogleDriveBackupManager.kt`, `GoogleDriveSyncCoordinator.kt`,
> `GoogleDriveAutoBackupScheduler.kt` (`NetworkType.CONNECTED`, 24h period), and
> `GoogleDriveAutoBackupWorker.kt` (currently uploads unencrypted `mmbackup_yyyyMMdd_HHmm.db`
> snapshots with 5-day rolling retention, preserving at least the latest backup). Manual backups
> support optional AES-256-GCM password encryption (`.enc`).

```
app/
 ├── src/main/AndroidManifest.xml                              <-- [1] Permissions
 ├── build.gradle.kts                                          <-- [2] Dependencies
 └── java/com/fidluc/moneymanager/
      ├── core/
      │    ├── cloud/
      │    │    ├── GoogleDriveAuthHelper.kt                   <-- [3] Sign-in Launcher & Contracts
      │    │    ├── GoogleDriveBackupManager.kt                <-- [4] Drive REST API Client (CRUD)
      │    │    └── model/DriveBackupMetadata.kt               <-- [5] Data model (id, name, size, date)
      │    └── data/portability/
      │         └── DatabaseBackupEngine.kt                    <-- [6] Integration (Snapshot creation/restore)
      └── feature/portability/
           ├── DataPortabilityViewModel.kt                     <-- [7] Cloud state management
           └── components/
                ├── BackupRestoreTabContent.kt                 <-- [8] UI Tab integration
                └── GoogleDriveBackupCard.kt                   <-- [9] Drive Connection & File List Card
```

### Exact Code Responsibilities

#### [1] `app/src/main/AndroidManifest.xml`

Add network permissions:

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
```

#### [2] `app/build.gradle.kts`

Add Google Play Services Auth and Drive REST client:

```kotlin
dependencies {
    // Google Identity & Sign-In
    implementation("com.google.android.gms:play-services-auth:21.3.0")

    // Google Drive REST API v3
    implementation("com.google.api-client:google-api-client-android:2.7.0")
    implementation("com.google.apis:google-api-services-drive:v3-rev20231128-2.0.0")
    implementation("com.google.http-client:google-http-client-gson:1.44.1")
}
```

#### [3] `GoogleDriveAuthHelper.kt`

- Manages `GoogleSignInOptions` requesting `Scope(DriveScopes.DRIVE_FILE)` and email.
- Exposes `rememberGoogleDriveSignInLauncher` Composable helper.
- Checks `GoogleSignIn.getLastSignedInAccount(context)` to maintain persistent connection state
  across launches.

#### [4] `GoogleDriveBackupManager.kt`

- Uses `GoogleAccountCredential.usingOAuth2(...)` to build `com.google.api.services.drive.Drive`.
- `findOrCreateAppFolder(folderName: String = "MoneyManager Backups"): String`
- `uploadBackup(file: File, isEncrypted: Boolean, description: String): Result<DriveBackupMetadata>`
- `listBackups(): Result<List<DriveBackupMetadata>>`
- `downloadBackup(fileId: String, destinationFile: File): Result<File>`
- `deleteBackup(fileId: String): Result<Unit>`

#### [5] `DriveBackupMetadata.kt`

```kotlin
data class DriveBackupMetadata(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedTimeEpoch: Long,
    val isEncrypted: Boolean,
    val accountCount: Int? = null,
    val journalCount: Int? = null
)
```

#### [6] `DatabaseBackupEngine.kt` Integration

- **Upload**: Call `DatabaseBackupEngine.createSnapshotFile(...)` with temporary cache output,
  stream it via `GoogleDriveBackupManager.uploadBackup(...)`, then delete the local temporary file.
- **Restore**: Stream from Drive to a local temporary file, run
  `DatabaseBackupEngine.restoreDatabaseFromSnapshot(...)` (validating SQLite header and running
  pre-flight safety snapshot with rollback), then delete the temp file.

#### [7] `DataPortabilityViewModel.kt`

- Adds `driveAccountEmail: StateFlow<String?>`, `isDriveConnected: StateFlow<Boolean>`,
  `isDriveBusy: StateFlow<Boolean>`, `driveBackups: StateFlow<List<DriveBackupMetadata>>`.
- Methods: `connectDrive(account)`, `disconnectDrive()`, `backupToDrive(password?)`,
  `restoreFromDrive(fileId, password?)`, `deleteFromDrive(fileId)`.

#### [8] & [9] `GoogleDriveBackupCard.kt`

Compose card inside the Backup & Restore tab:

- **Header**: Google Drive logo / icon + connection status badge.
- **Signed-Out State**: "Connect Google Drive" button with informative privacy footnote ("Only files
  created by MoneyManager in your Drive are accessible").
- **Signed-In State**:
    - Displays connected account email (`user@gmail.com`) with a "Disconnect" option.
    - "Backup Now to Google Drive" button (triggers existing AES-256 encryption password dialog if
      enabled).
    - List of cloud backups stored in Drive with timestamp, file size, encryption badge, and one-tap
      **Restore** and **Delete** actions.

---

## 5. Comprehensive Checklists

### Pre-Flight & Cloud Console Checklist

- [ ] Google Cloud project created or selected.
- [ ] Google Drive API enabled in Google Cloud Console.
- [ ] OAuth Consent Screen configured with App Name, Support Email, and Developer Email.
- [ ] Privacy Policy URL entered and verified accessible online.
- [ ] `https://www.googleapis.com/auth/drive.file` scope added to consent screen.
- [ ] Test users added for development verification.
- [ ] Android OAuth 2.0 Client ID created for production (`com.fidluc.moneymanager`) with release
  SHA-1 fingerprint.
- [ ] Separate Android OAuth 2.0 Client ID created for debug (`com.fidluc.moneymanager.debug`) with
  debug SHA-1 fingerprint (`./gradlew :app:signingReport`).

### Legal, Policy & Play Store Checklist

- [ ] Privacy policy updated with dedicated Google Drive clause.
- [ ] Verbatim "Google API User Data Policy - Limited Use" statement included in privacy policy.
- [ ] Play Store Data Safety form filled out (Financial payload declared as encrypted in transit).
- [ ] OAuth App Verification submitted (if releasing to > 100 external users).
- [ ] Verification demo video recorded (showing sign-in, backup, Drive folder, and restore).

### Implementation Checklist

- [ ] Add `INTERNET` and `ACCESS_NETWORK_STATE` permissions to `AndroidManifest.xml`.
- [ ] Add Google Play Auth & Drive v3 client dependencies to `app/build.gradle.kts`.
- [ ] Create `core/cloud/model/DriveBackupMetadata.kt`.
- [ ] Create `core/cloud/GoogleDriveBackupManager.kt` handling all Drive REST operations on
  `Dispatchers.IO`.
- [ ] Create `core/cloud/GoogleDriveAuthHelper.kt` for Jetpack Compose Activity Result handling.
- [ ] Add Google Drive operations to `DataPortabilityViewModel.kt`.
- [ ] Create `feature/portability/components/GoogleDriveBackupCard.kt`.
- [ ] Integrate `GoogleDriveBackupCard` into `BackupRestoreTabContent.kt`.
- [ ] Verify ProGuard / R8 rules keep Google API client classes intact.

### Verification & Testing Checklist

- [ ] Sign in with test Google Account succeeds.
- [ ] "MoneyManager Backups" folder is automatically created in Google Drive root.
- [ ] Unencrypted backup `.db` upload and restore verified.
- [ ] AES-256-GCM encrypted backup `.enc` upload and restore with password prompt verified.
- [ ] Restoring invalid or corrupted cloud backup triggers automatic rollback without data loss.
- [ ] Deleting a cloud backup removes it from Drive immediately.
- [ ] Disconnecting Google account clears local session tokens securely.
- [ ] App functions 100% offline when network is disabled without crashes.
