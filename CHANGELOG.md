# Changelog

All notable changes to Money Manager are documented in this file.

## [Unreleased]

- Project documentation updates (`README.md`, `CHANGELOG.md`).

## [2026-12-18]

### Fixed
- `ci`: Reordered `.github/workflows/ci.yml` so Gradle (`:app:lintDebug` and `:app:testDebugUnitTest`) runs before `scripts/audit_seeder_schema.py`, ensuring Room's generated `1.json` schema export exists on clean CI runners (`543f4c7`).

### Added & Changed
- **Statement Sandbox & Guided Triage:** Added multi-stage triage workflow, merchant pattern grouping, deduplication improvements, and sandbox rule execution (`3a7231d`).
- **Split Expense & P2P Lending:** Added split expense engine, P2P lending/borrowing auto-netting, and unified party ledger presentation (`3a7231d`).
- **Categories & Loans:** Added parent-child system category hierarchy handling and Flat-Rate loan amortization engine (`3a7231d`).

## [2026-12-13]

### Added & Changed
- **Statement Sandbox & Portability:** Introduced the Statement Sandbox ingestion engine, streaming Excel (`.xlsx`) workbook export, versioned `.db` merge/restore compatibility, and Room schema updates (`1421066`).
- **Code Cleanup:** Removed unused parameters and dependencies and standardized Compose UI modifier ordering (`bae5679`).

## [2026-12-11]

### Added
- **Calendar & Analytics:** Added calendar ledger view, dedicated Expense/Income analytics split, and GitHub Actions CI workflows (`b129d3e`).

## [2026-12-07]

### Changed
- **Architecture & Performance:** Modularized large ViewModels and UI components, optimized Compose/Room runtime performance, and synchronized project audit documentation (`1fae739`).

## [2026-11-30]

### Added
- **Tax, Portfolio & Backup:** Implemented the multi-jurisdiction tax engine, portfolio trading workflows, and cloud backup integration (`d303acb`).

## [2026-11-22]

### Added & Changed
- **Design & Domain Separation:** Introduced the Deep Petrol Material 3 theme redesign, Google Drive AES-256-GCM cloud backup, multi-jurisdiction tax engine foundations, and domain separation across reports and statements (`e480090`).

## [2026-11-17]

### Changed
- **Compose & Lint Optimization:** Cleaned up unused UI components, optimized Compose primitive state modeling, and configured Android Lint rules (`164479a`, `35b2175`).

## [2026-10-26]

### Added & Changed
- **Sliced StateFlow & Trading Engine:** Migrated ViewModels to sliced `StateFlow` architecture, added the portfolio trading engine, and enhanced the double-entry ledger (`6b6ff28`).

## [2026-10-22]

### Added
- **Initial Foundation:** Initial foundation for the offline-first Money Manager Android application with Jetpack Compose, Room SQLite, DataStore, and double-entry accounting (`5b6361f`).
