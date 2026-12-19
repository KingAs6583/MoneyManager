# Money Manager - Reusable Deep Codebase Audit Prompt

Use the prompt below whenever you want to re-run a **zero-code-change** audit on the **entire
codebase** or on a **single feature / file**, optimized for **low-budget Android devices (2–3 GB
RAM, ARM Cortex-A53/A55, eMMC 5.1, 720p @ 1.25x–1.5x font scale)**.

---

## Copy-Paste Prompt

```markdown
Perform a strict **READ-ONLY** (ZERO changes to `app/src/` or `baselineprofile/src/`) deep audit of Money Manager.

### Scope Selection
- **Target:** [REPLACE WITH: `FULL CODEBASE` OR a specific feature/file e.g. `feature/investments` or `RecordTradeScreen.kt`]
- **Reference Existing Audit:** First read `FULL_CODEBASE_AUDIT_REPORT.md` and `issues.md` so you do not repeat already-resolved items; verify whether listed open items are still present and discover any new regressions.

### Target Hardware Baseline (Low-Budget Android)
- **RAM / GC:** 2–3 GB LPDDR4X RAM (~16–32 MB ART GC nursery). Flag any hot-path allocations.
- **CPU / Cache:** Octa-core Cortex-A53/A55 (32 KB L1 cache). Flag main-thread CPU stalls.
- **Storage:** eMMC 5.1 flash. Flag N+1 SQLite queries or unbatched writes.
- **Display:** 720p HD (~360x780 dp) at 1.25x–1.5x font scale. Flag header starvation and clipped text.

### Mandatory 7-Dimension Audit Checklist (Check Every File in Scope)
1. **Security & Privacy:**
   - Check `AndroidManifest.xml`, `data_extraction_rules.xml`, `backup_rules.xml` (`allowBackup`, `device-transfer` exclusions for DB & DataStore).
   - Check biometric lock gating (`BiometricSecurityManager`), `FLAG_SECURE`, AES-256-GCM key/IV/salt handling, zero-byte temp cache wipe, and CSV formula injection sanitization (`=`, `+`, `-`, `@`).
2. **God Objects & File Modularity:**
   - Flag any Kotlin file > 600 lines (and highlight any > 850 lines) with a concrete split plan.
3. **Compose Recomposition & Recalculation:**
   - Flag un-remembered `.filter` / `.sortedBy` / `.groupBy` / `.map` / `.toDoubleOrNull()` / `.toIntOrNull()` in Composable bodies (should use `remember` / `derivedStateOf` or ViewModel).
   - Check `@Immutable` on `*UiState` classes and `ImmutableList` vs `List`.
   - Check `LazyColumn`/`LazyRow` `items(...)` for explicit `key =` and `contentType =`.
   - Check `collectAsState()` vs `collectAsStateWithLifecycle()`.
4. **Navigation Stack Cache, Granular `StateFlow`s & `combine` Discipline:**
   - Check `AppBottomNavBar.kt` / `*NavGraph.kt` for `saveState = true` / `restoreState = true` and verify `SharingStarted.WhileSubscribed(5000L)` (not `Eagerly`) is used so upstream SQLite queries stop when off-screen.
   - **Flag Monolithic or Nested `combine(...)` Churn:** Scan for any monolithic `combine(...)` merging unrelated UI sections into one giant `UiState`, AND flag nested `combine(..., ::Pair)` / `Triple(...)` wrappers that allocate intermediate heap objects on every sub-stream emission. Keep granular `StateFlow`s for GC friendliness, decoupling, and tight recomposition scoping.
5. **GC & Memory Efficiency:**
   - Flag `Brush.*Gradient`, `Path()`, `listOf()`, `SimpleDateFormat`, or `Date()` allocations inside `Canvas`, `drawBehind`, or Composable loops.
   - Flag nullable/boxed primitives (`Double?`, `Long?`) in hot calculation loops and list cards.
6. **Logical & Double-Entry Accounting Integrity:**
   - Verify $\sum \text{Debits} = \sum \text{Credits}$, `FinancialMathUtils` rounding, Room `@Transaction` on multi-table `JOIN`s, `.distinctUntilChanged()` on Repository `Flow`s, and `Channel` vs `StateFlow` for one-time UI events.
7. **Low-Budget UI/UX:**
   - Check for pinned non-scrolling headers > 250 dp on 720p screens, raw `AlertDialog` instead of `MoneyManagerAlertDialog`, and missing `TextOverflow.Ellipsis` on dense rows.

### Output Requirements
- Use `codebase-memory-mcp` (`search_graph`, `query_graph`, `search_code`) where available.
- Update `FULL_CODEBASE_AUDIT_REPORT.md` (grouped by feature) and `issues.md` (prioritized P0/P1/P2/P3 matrix) with **exact file paths and line numbers verified in this session**.
- Confirm `git status` shows **zero edits** to `app/src/` and `baselineprofile/src/`.
```

# Question

according you is this app is ready for production? and near to complete? and is performance
effective and gc friendly

# code review

Load and follow the `code-review-commons` skill (`.agent/skills/code-review-commons/SKILL.md`) along
with all relevant `.agent/skills/` standards in this workspace (double-entry accounting, Room,
Jetpack Compose, ViewModel, DataStore, and biometric security).

Perform a deep, feature-by-feature code review using `codebase-memory-mcp` (`search_graph`,
`trace_path`, `get_code_snippet`, `query_graph`) to trace cross-file call paths before reading
files. Fall back to targeted search only when MCP results are incomplete.

Rules:

- Ignore tests, icons/drawables, `.md` files, and Vico charts.
- Verify every finding against the actual code before reporting; skip false positives and style
  nitpicks.
- Focus on bugs, security flaws, race conditions, data/accounting corruption, resource leaks, and
  performance issues.
- Append confirmed findings (with file path, line number, severity, root cause, and minimal fix) to
  `CODE_REVIEW_AUDIT.md` — do not edit source code yet.

Review one feature at a time in this order, starting with Feature 1 now:

1. `core/security` & `core/data/portability`
2. `data/database` & `data/repository`
3. `feature/ledger` & `feature/accounts`
4. `feature/envelopes` & `feature/debts`
5. `feature/investments` & `feature/tax`
6. `feature/statements`, `feature/reports`, `feature/analytics`, & `feature/settings`

Start with Feature 1 (`core/security` & `core/data/portability`) now.