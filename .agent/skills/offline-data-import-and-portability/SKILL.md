---
name: offline-data-import-and-portability
description: Governs privacy-first on-device CSV/Excel statement parsing, interactive column-mapping previews, AES-256 encrypted SQLite/JSON backups, and Storage Access Framework (SAF) portability workflows for Money Manager.
---

# Offline File Import, Portability & Encrypted Backup Standards

This skill defines the technical standards for on-device statement ingestion, configuration
portability, and zero-knowledge encrypted backups in Money Manager.

---

## 1. On-Device Privacy-First File Ingestion

- **Zero Cloud Ingestion:** Financial statement files (bank CSVs, broker trade books from
  Zerodha/Angel One, Excel sheets) must **never** be sent to any cloud server or API. All parsing
  occurs strictly on-device in Kotlin coroutines on `Dispatchers.IO`.
- **Memory-Safe Streaming:** Use streaming line-by-line reading (e.g.,
  `BufferedReader.lineSequence()`) rather than reading entire large statement files into a single
  in-memory string, preventing Out-Of-Memory (OOM) crashes.

---

## 2. Interactive Column-Mapping Preview Flow

Because every bank and brokerage formats CSV headers differently, file import requires a 3-step
interactive wizard:

1. **Header Detection & Auto-Mapping:** Scan the first 5 rows to identify columns (`Date`,
   `Description`, `Debit/Withdrawal`, `Credit/Deposit`, `Balance`, `Asset Symbol`, `Trade Type`).
2. **Interactive Mapping UI:** Display a composable sheet allowing the user to confirm or reassign
   column mappings, specify date formats (e.g., `dd/MM/yyyy`, `yyyy-MM-dd`), and select the target
   Bank/Brokerage account.
3. **Dry-Run Validation:**
    - Parse all rows in memory and display a preview summary (e.g., "142 transactions ready to
      import, 0 errors, net flow: -₹42,300").
    - Flag any duplicate rows (matching timestamp, amount, and description already existing in Room
      DB).
    - Only write to the Room database when the user taps "Confirm & Import".

---

## 3. Atomic Database Insertion with Duplicate Protection

- **Room `@Transaction` Batching:** Insert all parsed entries inside a single database transaction.
  If any critical constraint fails, rollback the entire batch cleanly.
- **Deduplication Hashing:** Calculate a SHA-256 fingerprint from
  `accountId + timestamp + amount + normalizedDescription` to detect and filter out previously
  imported statement rows.

---

## 4. Encrypted Backup & Restore Architecture

Money Manager supports complete data portability via two export modes:

1. **Full SQLite Snapshot Backup:** Complete copy of the Room database file (`.db`).
2. **Portable JSON Export:** Standardized JSON containing custom allocation rules, envelope
   definitions, category trees, and depreciation schedules.

### Encryption Standards (AES-256-GCM)

- Backups are encrypted using **AES-256-GCM** with a key derived from a user-provided passphrase via
  **PBKDF2** (or Argon2) with a random 128-bit salt and 100,000+ iterations.
- An unencrypted backup option is available with explicit user confirmation and warning.

---

## 5. Storage Access Framework (SAF) Compliance

- Do **not** request deprecated `READ_EXTERNAL_STORAGE` or `WRITE_EXTERNAL_STORAGE` permissions.
- Always use the modern Android **Storage Access Framework (SAF)** via Jetpack Compose activity
  result launchers:
  ```kotlin
  val exportLauncher = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/octet-stream")
  ) { uri ->
      uri?.let { viewModel.exportEncryptedBackup(it, passphrase) }
  }

  val importLauncher = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
      uri?.let { viewModel.startCsvImportPreview(it) }
  }
  ```

---

## 5. Schema Migration Parity for `.db` Restore & Hot-Merge

- Whenever `MoneyManagerDatabase` `version` increases or a Room migration is added:
    - **`DatabaseBackupEngine.kt` (`.db` / `.db.enc` Restore):** Pre-reopen validation must remain
      compatible with older exported `.db` files so Room can execute `Migration(old, new)` cleanly
      upon reopening.
    - **`DatabaseMergeEngine.kt` (`ATTACH` Hot-Merge):** Always update merge preview and commit SQL
      for new tables/columns, and guard against missing columns when merging an older-version backup
      `.db` (e.g., via `PRAGMA table_info` / explicit column lists with defaults).
    - **Tests:** Add/update `DatabaseBackupEngineTest`, `DatabaseMergeEngineTest`, and
      `DataPortabilityRepositoryTest` to verify restoring and merging an older-version `.db` into
      the migrated schema. See `.agent/rules/DATABASE_MIGRATION_AND_BACKUP_PARITY.md`.
