# Prioritized Codebase Audit Issues & Modularization Matrix

**Audit Date:** 2026-12-25 | **Base Commit:** `22f7979` (`fix/qa-issues-batch-2` + remediation
edits)  
**Hardware Baseline:** 2-3 GB RAM, ARM Cortex-A53 / Cortex-A55, eMMC 5.1, 720p @ 1.25x-1.5x font
scale.  
**Full
Report:** [FULL_CODEBASE_AUDIT_REPORT.md](file:///d:/Projects/MoneyManager/FULL_CODEBASE_AUDIT_REPORT.md) |
**Prompt:** [AUDIT_PROMPT.md](file:///d:/Projects/MoneyManager/AUDIT_PROMPT.md)

---

## 1. Open Audit Items (Updated 2026-12-25 After Remediation)

*No P0 (release-blocker) or P1 (functional/security defect) code issues found. `GC-01`, `GC-02`,
`REL-01` (debug route guard), `PERF-01` (batched `InvestmentDao.updatePositions`), and top-3
`MOD-01` delegate extractions are now **resolved**.*

| Priority        | ID        | Dimension / Feature          | Verified Location                                                                                                                                                                                                                                                                                                                                                                                                       | Issue & Recommended Fix                                                                                                                                                  |
|-----------------|-----------|------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Medium (P2)** | `MOD-01`  | Modularity (> 850 lines)     | `TransactionRepository.kt` (1166), `DatabaseMergeEngine.kt` (1135), `InvestmentsNavGraph.kt` (1059), `DebtLoanRepository.kt` (885), `LedgerDao.kt` (882), `AddTransactionViewModel.kt` (877), `TransactionDetailScreen.kt` (874), `HelpTopic.kt` (873), `AssetRepository.kt` (868), `StatementImportViewModel.kt` (863), `AddCapitalizedAssetScreen.kt` (857), `CreateCategoryScreen.kt` (857), `LedgerScreen.kt` (852) | Deferred low-ROI/high-risk splits (`DatabaseMergeEngine.kt`, `InvestmentsNavGraph.kt`) and files sitting just above 850 lines.                                           |
| **Low (P3)**    | `PERF-01` | Storage / Small Loop Queries | [DebtLoanAmendmentDelegate.kt:L134-L137](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/DebtLoanAmendmentDelegate.kt#L134-L137), [LedgerTransactionUpdateHelper.kt:L241-L249](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/LedgerTransactionUpdateHelper.kt#L241-L249)                                                        | Remaining loops are bounded to 1-2 accounts/legs inside infrequent edits (negligible impact; `InvestmentRepository` sibling updates were batched via `updatePositions`). |
| **Low (P3)**    | `REL-01`  | Hygiene / Intentional        | [DataPortabilityScreen.kt:L146](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityScreen.kt#L146), [AchievementEngine.kt:L496-L515](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/AchievementEngine.kt#L496-L515)                                                                                            | Intentional `Runtime.exit(0)` after DB restore; Kotlin 8-flow `combine(vararg)` cast (`@Suppress("UNCHECKED_CAST")`).                                                    |

---

## 2. Resolved on 2026-12-25 (`issues_md_remediation_plan.md`)

- **`GC-01` (0 remaining `Pair`/`Triple` in `combine` across ViewModels):** Replaced with typed
  `private data class` keys/tuples in `AccountDetailViewModel`, `CategoryDetailViewModel`,
  `LedgerViewModel`, `PersonDebtDetailViewModel`, `StatsHealthViewModel`, `StatsSplitViewModel`,
  `CreateRecurringTransactionViewModel`, and `CreateTemplateViewModel`.
- **`GC-02` (Compose inline allocations):** Hoisted `QUICK_REPAYMENT_PCTS` and memoized
  `parsedAmount` in `DebtDetailRepaymentSheet`; memoized `parsedAmount`/`parsedDueDay` in
  `DebtLoanPrincipalInterestCard`; wrapped `rows.flatMap(...).distinctBy(...)` in `remember(rows)`
  in `VisoHorizontalBarChart`.
- **`REL-01` (Debug nav lambda):** Guarded `onNavigateToTestLab` in `SettingsNavGraph.kt` with
  `if (BuildConfig.DEBUG)`.
- **`PERF-01` (Batched updates):** Added
  `@Update suspend fun updatePositions(positions: List<InvestmentPositionEntity>)` to
  `InvestmentDao` and used it in `InvestmentRepository.updatePrice` / `updatePriceForSymbol`.
- **`MOD-01` (Top-3 delegate splits, zero API change):**
    - `DebtLoanRepository.kt`: `1,137` → **`885`** lines via `FormalLoanEmiDelegate.kt` (also
      removed duplicate EMI leg-building).
    - `TransactionRepository.kt`: `1,343` → **`1,166`** lines via `MultiLegAndSplitDelegate.kt`.
    - `AddTransactionViewModel.kt`: `1,089` → **`877`** lines via `TransactionEditPrefillLoader.kt`.
