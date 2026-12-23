---
name: room-database-optimization
description: Provides expert guidance, architectural patterns, and performance optimization rules for Android Room databases in Money Manager. Covers financial schema normalization, Double-precision modeling with standardized math utilities, atomic multi-legged transactions, composite indexes for ledger queries, FTS5 search, and zero-loss DDL-only schema migrations.
---

# Room Database Optimization & High-Performance Financial Engineering

This skill defines the mandatory performance, normalization, financial precision, indexing, deep
search, and migration standards for Room databases in Money Manager.

---

## 1. Financial Schema Normalization & Entity Design

- **Third Normal Form (3NF):** Avoid data duplication across entities. Store relational data in
  separate tables connected via Foreign Keys (`AccountEntity`, `JournalEntryEntity`,
  `LedgerEntryEntity`, `EnvelopeEntity`, `AssetHoldingEntity`).
- **Foreign Key Constraints with Cascading Rules:** Always declare foreign keys explicitly with
  appropriate cascading rules to maintain referential integrity:
  ```kotlin
  @Entity(
      tableName = "ledger_entries",
      foreignKeys = [
          ForeignKey(
              entity = JournalEntryEntity::class,
              parentColumns = ["id"],
              childColumns = ["journalId"],
              onDelete = ForeignKey.CASCADE
          ),
          ForeignKey(
              entity = AccountEntity::class,
              parentColumns = ["id"],
              childColumns = ["accountId"],
              onDelete = ForeignKey.RESTRICT
          )
      ],
      indices = [
          Index(value = ["journalId"]),
          Index(value = ["accountId", "timestamp"])
      ]
  )
  ```

---

## 2. Financial Precision & Atomic Ledger Transactions

- **Double Storage with Standardized Rounding:** Monetary amounts are stored as `Double` in SQLite
  tables. Calculations must be normalized using `FinancialMathUtils` (standard 2 decimal places for
  fiat, 4–6 for assets/crypto).
- **Atomic Balanced Transactions (`@Transaction`):** Any operation involving multi-legged splits
  (e.g., transfers, asset purchases with frictional charges) must be wrapped in `@Transaction` in
  the DAO:
  ```kotlin
  @Transaction
  suspend fun insertBalancedJournal(
      journal: JournalEntryEntity,
      entries: List<LedgerEntryEntity>
  ) {
      val debitSum = entries.filter { it.type == EntryType.DEBIT }.sumOf { it.amount }
      val creditSum = entries.filter { it.type == EntryType.CREDIT }.sumOf { it.amount }
      require(kotlin.math.abs(debitSum - creditSum) < 0.0001) { "Debit sum ($debitSum) must equal Credit sum ($creditSum)" }
      
      val journalId = insertJournal(journal)
      insertLedgerEntries(entries.map { it.copy(journalId = journalId) })
  }
  ```
- **Immutable Audit Trail:** Primary ledger records are audit logs. Reversals or corrections should
  insert compensatory journal entries rather than modifying historical entries in place.

---

## 3. Indexing (`@Index`) for Fast Financial Queries

- **Composite Indexes:** Filter and order predicates are indexed together to ensure blazing-fast
  query execution without full-table scans:
    - `Index(value = ["accountId", "timestamp"])` for account statement views.
    - `Index(value = ["holdingId", "intentTag"])` for separating `LONG_TERM` vs `TRADING`
      portfolios.
    - `Index(value = ["envelopeId", "timestamp"])` for envelope spending lookups.

---

## 4. High-Performance Deep Searching (FTS5 Full-Text Search)

- **FTS5 Virtual Tables:** For fast searching across thousands of transaction notes, payees, and
  category tags:
  ```kotlin
  @Entity(tableName = "transactions_fts")
  @Fts5
  data class TransactionFtsEntity(
      @ColumnInfo(name = "rowid") val id: Long,
      val payee: String,
      val notes: String
  )
  ```
- **FTS Search Query:**
  ```kotlin
  @Query("SELECT * FROM journal_entries WHERE id IN (SELECT rowid FROM transactions_fts WHERE transactions_fts MATCH :query) ORDER BY timestamp DESC")
  fun searchTransactions(query: String): Flow<List<JournalEntryWithLegs>>
  ```

---

## 5. Query & Memory Optimization

- **Never Select `*` in Summary Queries:** Explicitly select only aggregated columns (e.g.,
  `SELECT SUM(amount) FROM ledger_entries WHERE accountId = :id AND type = 'DEBIT'`) to minimize
  cursor parsing overhead.
- **Flow & Coroutines:** Always observe queries returning `Flow<T>` or suspend functions executed on
  `Dispatchers.IO`.

---

## 6. Safe Schema Migrations & Consolidated Holder Pattern

- **Never Use Destructive Migration in Production:** `fallbackToDestructiveMigration()` is strictly
  prohibited in release builds.
- **DDL-Only Migrations:** Migrations must strictly contain **DDL (Data Definition Language)**
  statements only (`ALTER TABLE`, `CREATE TABLE`, `CREATE INDEX`, `DROP TABLE`).
- **Consolidated Migration Holder (`DatabaseMigrations.kt`):**
  ```kotlin
  object DatabaseMigrations {
      val MIGRATION_1_2 = object : Migration(1, 2) {
          override fun migrate(database: SupportSQLiteDatabase) {
              database.execSQL("ALTER TABLE accounts ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR'")
              database.execSQL("CREATE INDEX index_accounts_currency ON accounts(currency)")
          }
      }
      
      val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2)
  }
  ```
- **Testing Migrations:** Validate migrations using `MigrationTestHelper` in unit tests.
- **`.db` Import, Restore & Merge Parity (Mandatory):** Because Money Manager supports
  importing/restoring/merging `.db` and `.db.enc` files (`DatabaseBackupEngine.kt`,
  `DatabaseMergeEngine.kt`), every schema migration **MUST** also:
    1. Ensure restoring an older `.db` backup runs Room `Migration(old, new)` cleanly without
       failing pre-reopen checks on newly added tables/columns.
    2. Update `DatabaseMergeEngine` `ATTACH` SQL queries for new tables/columns and handle older
       `backup_db` schemas safely (explicit column lists + defaults or schema checks).
    3. Update seeders (`DefaultDataSeeder`, `DatabaseSeeder`, `StressDataSeeder`),
       `scripts/generate_stress_db.py`, `scripts/audit_seeder_schema.py`, and add `.db`
       restore/merge tests for the older version. See
       `.agent/rules/DATABASE_MIGRATION_AND_BACKUP_PARITY.md`.
