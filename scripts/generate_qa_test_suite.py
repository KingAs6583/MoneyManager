"""Generate & sync MoneyManager_Manual_QA_Test_Suite.xlsx with live Compose UI labels,
full option/branch/validation combinations, UI/UX polish (readable comma formatting,
Light/Dark contrast, FlowRow badges, expanded 720p @ 1.5x font scale list), Round 3
Batch 1 & PR #12 / Batch 2 Tax regression fixes, the isolated src/debug/ 4-tab Testing
& QA Lab (6 audits, Perf & Plans, isolated Qa*TestWorker console), and cross-cutting
rotation/backstack/notification coverage (100 TCs across 9 sections).

- Resets ALL test case rows to 'Not Run' (clearing Actual Result, Tested By, Test Date,
  Bug ID / Notes) for a clean full pre-release QA pass.
- Leaves the 'issue not in sequene' tab completely untouched.
- Preserves existing template styles, borders, colors, and column widths.
- Recalculates all 9 merged SECTION header rows, Dashboard COUNTA/COUNTIF formulas,
  Status DataValidation, and FreezePanes (A2).
- Supports --verify-labels [--strict-labels] to cross-check quoted UI labels against
  app/src/main/java/**/*.kt and app/src/debug/java/**/*.kt, and --export-pdf to emit a
  companion Markdown + PDF summary via scripts/convert_md.py.
"""
import argparse
from copy import copy
import math
from pathlib import Path
import re
import subprocess
import sys
import tempfile

import openpyxl
from openpyxl.worksheet.datavalidation import DataValidation

DEFAULT_XLSX_PATH = "MoneyManager_Manual_QA_Test_Suite.xlsx"
REPO_ROOT = Path(__file__).resolve().parent.parent

# Tuple: (test_id, section_label, feature_screen, nav_path, preconditions, example_data, test_steps, expected_result, priority)
SECTIONS = [
    (
        "SECTION 1: ONBOARDING & INITIAL SETUP",
        "Section 1",
        [
            (
                "TC-01-01", "Section 1", "Feature Carousel & Skip",
                "Fresh Install -> Onboarding Carousel (Stage 0)",
                "App data cleared or fresh install.",
                "Slides: 3 feature slides\nActions: Swipe | Continue | Skip (jumps to Trans, NOT Quick Setup) | Quick Setup (on slide 3)",
                "1. Launch the app on a fresh install.\n"
                "2. Verify slide 1 ('Track Every Spend & Income'), slide 2 ('Plan with Virtual Envelopes'), and slide 3 ('Offline-First & Private').\n"
                "3. Swipe forward/back across slides.\n"
                "4. Tap 'Skip' (top-right) and confirm it completes onboarding and lands directly on the 'Trans' (Transactions) tab.\n"
                "5. Re-clear app data, advance with 'Continue' x2 to slide 3, and tap 'Quick Setup' (also check Quick Setup's Back and 'Skip' buttons).",
                "Carousel scrolls smoothly with no clipping. Tapping 'Skip' marks onboarding complete and navigates directly to 'Trans' (not 'Quick Setup'). Tapping 'Quick Setup' on slide 3 opens the Quick Setup form; Quick Setup's own 'Skip' also navigates straight to 'Trans'.",
                "High",
            ),
            (
                "TC-01-02", "Section 1", "Quick Setup: Currency, Bank, Cash & Biometric",
                "Onboarding -> Slide 3 -> 'Quick Setup'",
                "On 'Quick Setup' screen after tapping 'Quick Setup' on slide 3.",
                "Base Currency Symbol chips: ₹, $, €, £, ¥, C$, A$, CHF, ¤ (+ locale symbol if distinct)\n"
                "Bank Name: HDFC Bank | Opening Bank Balance: 50000\n"
                "Physical Cash Amount: 5000\n"
                "Biometric App Lock: ON (device enrolled) vs ON (no biometric hardware)",
                "1. Inspect 'Base Currency Symbol' chips and select ₹ (also verify all other currency chips are selectable).\n"
                "2. Under 'Primary Bank Account (Optional)', enter 'Bank Name' = HDFC Bank and 'Opening Bank Balance' = 50000.\n"
                "3. Under 'Cash in Hand (Optional)', enter 'Physical Cash Amount' = 5000.\n"
                "4. Toggle 'Biometric App Lock' ON.\n"
                "5. Tap 'Get Started'.\n"
                "6. (Edge case) Repeat on a device/emulator without enrolled biometrics.",
                "Lands on 'Trans' with HDFC Bank (₹50,000) and Cash Wallet (₹5,000) created via balanced Opening Balances Equity entries. Biometric lock preference is enabled when BiometricStatus.AVAILABLE; on devices without biometrics, setup silently skips enabling lock without crashing.",
                "High",
            ),
            (
                "TC-01-03", "Section 1", "Onboarding Restore Local / Drive Backup",
                "Onboarding -> Quick Setup -> 'Already have a backup?' -> 'Local Folder' | 'Google Drive'",
                "A valid .db or .enc backup exists inside Documents/MoneyManager (or Backups/ subfolder).",
                "Backup Sources: Local Folder | Google Drive\nFolder Hint: Documents/MoneyManager\nEncrypted (.enc) test: wrong password -> correct password",
                "1. On 'Quick Setup', locate 'Already have a backup?' card and confirm both 'Local Folder' and 'Google Drive' buttons appear.\n"
                "2. Tap 'Local Folder' and select Documents/MoneyManager (also test selecting a Backups/ subfolder directly).\n"
                "3. Wait for 'Scanning folder for backups...' and confirm ONLY the single latest backup is displayed (detectedBackups.first()). Also test an empty folder to verify 'No .db or .enc backups found in the selected folder.' appears.\n"
                "4. Tap 'Restore' on an .enc backup: first enter a wrong password (verify inline error banner with 'Dismiss'), then enter the correct password in 'Enter Backup Password' dialog.\n"
                "5. Restart the app after restore completes.",
                "No nested MoneyManager/MoneyManager/ subfolder is created even when selecting Backups/. Card displays the single latest detected backup. Wrong password fails safely; valid restore restores all accounts/transactions, and restarting lands on 'Trans' (not Onboarding).",
                "High",
            ),
        ],
    ),
    (
        "SECTION 2: ACCOUNTS & CATEGORIES",
        "Section 2",
        [
            (
                "TC-02-01", "Section 2", "Create Bank, Cash & Brokerage Accounts",
                "Bottom Bar -> Accounts -> FAB (+) -> 'Add to Accounts & Wealth' -> 'Bank, Cash & Credit Cards'",
                "Onboarding complete.",
                "Sheet options: Bank, Cash & Credit Cards | Physical Asset & Bullion | Personal Lending & Debt\n"
                "Account Category / Type (4): Bank Account (Savings / Current) | Cash in Hand / Physical Wallet | Credit Card | Brokerage & Demat (Stocks / Mutual Funds)\n"
                "Bank: ICICI Savings | Initial Opening Balance (₹): 25000 | Include in Net Worth: ON | Notes / Memo (Optional): Primary\n"
                "Cash: Wallet | 2000 | ON\n"
                "Broker: Zerodha | 10000 | Include in Net Worth: OFF",
                "1. Open 'Accounts' tab and tap FAB (+); verify 'Add to Accounts & Wealth' sheet shows all 3 choices.\n"
                "2. Pick 'Bank, Cash & Credit Cards' -> 'Create New Account'.\n"
                "3. Verify all 4 'Account Category / Type' dropdown options.\n"
                "4. Create ICICI Savings (Bank), Wallet (Cash), and Zerodha (Brokerage/Demat) using 'Initial Opening Balance (₹)' (placeholder '0.00') and optional 'Notes / Memo (Optional)'.\n"
                "5. Toggle 'Include in Net Worth' OFF on Zerodha and tap 'Create Account'.\n"
                "6. Return to Accounts list and inspect sections ('Cash & Banks' has 'Transfer' action; 'Loans & Payables' and 'Money Lent (Receivables)' have 'Manage' actions routing to Wealth -> Debts) and Zerodha row.",
                "Bank & Cash appear under 'Cash & Banks'; Brokerage/Demat appears under 'Investments & Other Accounts'. Zerodha displays the 'Excluded from Net Worth' pill and 'Tracking only' caption with balanced spacing, and is excluded from Net Worth totals. CreateAccountScreen validates non-negative opening balance/credit limit and statement/due days 1-31 via snackbars.",
                "High",
            ),
            (
                "TC-02-02", "Section 2", "Create & View Credit Card Account",
                "Bottom Bar -> Accounts -> FAB (+) -> 'Bank, Cash & Credit Cards' -> 'Create New Account'",
                "On Accounts tab.",
                "Account Name: HDFC Regalia\n"
                "Account Category / Type: Credit Card\n"
                "Credit Card Limit (₹): 100000\n"
                "Statement Date (Day 1-31): default 15\n"
                "Due Date (Day 1-31): default 5\n"
                "Initial Opening Balance (₹): 15000",
                "1. Tap FAB (+) -> 'Bank, Cash & Credit Cards'.\n"
                "2. Enter 'Account Name' = HDFC Regalia and choose 'Credit Card'.\n"
                "3. Enter 'Credit Card Limit (₹)' = 100000.\n"
                "4. Under 'Billing Cycle & Due Dates', confirm defaults: 'Statement Date (Day 1-31)' = 15 and 'Due Date (Day 1-31)' = 5.\n"
                "5. Enter 'Initial Opening Balance (₹)' = 15000 and tap 'Create Account'.\n"
                "6. Inspect the card row under 'Credit Cards'.",
                "HDFC Regalia saves atomically with its opening balance and appears under 'Credit Cards' showing 'Limit <amount>', '<pct>% used', and utilization progress bar (note: statement/due days are stored on the account and not displayed on the card row itself).",
                "High",
            ),
            (
                "TC-02-03", "Section 2", "Account Search, Archive & Restore Menu",
                "Bottom Bar -> Accounts -> Search / Card 3-dot Menu / Top-Bar 3-dot -> 'Archived Items'",
                "At least 2 active accounts exist (e.g., HDFC Bank, ICICI Savings).",
                "Search Query: ICICI\n"
                "Card 3-dot options (Bank/CC): Edit | View Ledger | Pay Bill (Credit Card only) | Import Statement (Bank/CC only) | Archive\n"
                "Top-bar 3-dot overflow: Envelope Rules | Transfer Funds | Personal Lending | Archived Items\n"
                "Archived Items tabs: Accounts (X) | Categories (X) | Envelopes (X)\n"
                "Alt path: Settings -> Maintenance & Reset -> Archived Accounts & Envelopes",
                "1. On 'Accounts' tab, search 'ICICI' and verify live filtering.\n"
                "2. Clear search, tap 3-dot menu on ICICI Savings, and confirm options ('Edit', 'View Ledger', 'Import Statement' for Bank/CC, 'Archive'; Credit Cards also show 'Pay Bill').\n"
                "3. Tap 'Archive' -> confirm in 'Archive Account' dialog (also verify 'Archive Account' exists in Edit screen overflow & bottom button).\n"
                "4. Confirm ICICI Savings disappears from active Accounts.\n"
                "5. Open top-bar 3-dot -> confirm 'Envelope Rules', 'Transfer Funds', 'Personal Lending', and 'Archived Items' -> tap 'Archived Items' -> 'Accounts (X)' tab -> tap 'Restore'.\n"
                "6. Verify contextual Help ('InfoIconButton') sheets open cleanly across Accounts, Categories, Envelopes, and Create/Detail screens.",
                "Search filters instantly. Archiving hides ICICI Savings from active pickers without deleting history. Restoring returns it to active Accounts with its balance and ledger intact.",
                "Medium",
            ),
            (
                "TC-02-04", "Section 2", "Create Parent & Subcategory (Expense & Income)",
                "Bottom Bar -> Accounts -> 'Categories' tab -> FAB (+)",
                "At least 1 active physical asset (optional) and 1 direct transaction on a parent category (for migration check).",
                "Category Types: Expense | Income\n"
                "Levels: Top-level Category | Subcategory\n"
                "Parent Expense: Dining | SUGGESTIONS chips | DEFAULT LINKED ASSET (OPTIONAL) (archived excluded)\n"
                "Subcategory: Cafes | Parent: Dining | Checkbox: Move N existing transaction(s) from \"Dining\"\n"
                "Income: Monthly Salary",
                "1. Open 'Accounts' -> 'Categories' tab -> tap FAB (+) -> 'New Parent Category'.\n"
                "2. Verify 'SUGGESTIONS' horizontal chips; create 'Dining' ('Expense', 'Top-level Category') and check 'DEFAULT LINKED ASSET (OPTIONAL)' chips exclude archived assets.\n"
                "3. Tap FAB (+), enter 'Cafes', pick 'Subcategory' ('New Subcategory'), select 'Parent Category' = Dining, inspect 'Move N existing transaction(s) from \"Dining\"' checkbox (unchecked vs checked), and tap 'Create Subcategory'.\n"
                "4. Create 'Monthly Salary' ('Income', 'Top-level Category') -> 'Create Category'.\n"
                "5. Open Edit on an Expense category that already has a saved archived default asset: confirm 'None' clearing option stays visible while archived assets remain unselectable.\n"
                "6. Open Edit on an archived Income category (with Stealth Display Percentage != 100): confirm stored type ('Income') and 'displayPercentage' load once without resetting pending user edits on background tree updates.\n"
                "7. On Categories tab, test 'Expenses (N)' / 'Income (N)' filter toggle-off ('All Categories'), 'Expand' / 'Collapse' all subcategories, inline 'This Month' / 'All Time' period toggle, parent 3-dot 'Subcategory', and child 3-dot ('Edit', 'View', 'Archive').",
                "Parent/child hierarchy nests 'Cafes' under 'Dining' and 'Monthly Salary' under Income. Checking migration reassigns parent direct transactions to the subcategory. Archived assets are never selectable, while 'None' stays visible to clear an existing archived default. Edit mode loads stored type & stealth % once (including archived categories) without clobbering pending edits. Long labels truncate cleanly with ellipsis.",
                "High",
            ),
            (
                "TC-02-05", "Section 2", "Income Category Stealth Scaling %",
                "Accounts -> 'Categories' -> 3-dot on 'Monthly Salary' -> 'Edit' (or Detail 3-dot -> 'Edit Category')",
                "Income category 'Monthly Salary' exists with recorded income.",
                "Stealth Display Percentage (1-100%): 50\n"
                "Control: Settings -> Privacy & Device Security -> 'Stealth Mode (Account Masking)' ON/OFF\n"
                "Contrast test: Top-bar Privacy Eye icon toggles NORMAL <-> MASKED (NOT Stealth Mode)",
                "1. Open 'Edit Category' for 'Monthly Salary' via 3-dot menu -> 'Edit'.\n"
                "2. Expand 'Advanced Privacy (Stealth Scaling)'.\n"
                "3. Set 'Stealth Display Percentage (1-100%)' = 50 and tap 'Save Changes'.\n"
                "4. Go to 'Settings' -> 'Privacy & Device Security' -> enable 'Stealth Mode (Account Masking)'.\n"
                "5. Inspect 'Monthly Salary' amounts in Trans/Accounts.\n"
                "6. Toggle top-bar Privacy Eye icon ON/OFF to confirm it masks to '••••••' (independent of Stealth Mode).",
                "With 'Stealth Mode' ON, 'Monthly Salary' displays scaled at 50% with '~' prefix and 'Stealth 50%' badge while DB balances stay untouched. Privacy Eye toggles NORMAL <-> MASKED independently.",
                "Medium",
            ),
            (
                "TC-02-06", "Section 2", "Archived Items Overflow Menu",
                "Accounts top-bar 3-dot -> 'Archived Items' (or Settings -> Maintenance & Reset -> 'Archived Accounts & Envelopes')",
                "At least 1 archived account, 1 archived category, and 1 archived envelope exist.",
                "Tabs (3): Accounts (X) | Categories (X) | Envelopes (X)\n"
                "Search placeholder: 'Search archived accounts, categories, envelopes...'",
                "1. Open 'Archived Items' from Accounts top-bar 3-dot (also verify Settings path).\n"
                "2. Verify subtitle 'Tap an item to inspect or restore it'.\n"
                "3. Switch across all 3 tabs: 'Accounts (X)', 'Categories (X)', 'Envelopes (X)'.\n"
                "4. Filter using search bar across names.\n"
                "5. Tap 'Restore' on one item, and tap another archived row (without Restore) to confirm it opens its detail screen for inspection.",
                "All 3 tabs display accurate counts, live search filters results, tapping an archived card inspects its detail screen, and tapping 'Restore' returns the item immediately to its active list.",
                "Medium",
            ),
            (
                "TC-02-07", "Section 2", "Category Details -> Envelope Rules (Expand & Scroll)",
                "Accounts -> 'Categories' -> Tap 'Monthly Salary' (and compare an Expense parent category)",
                "'Monthly Salary' (Income) and 'Dining' (Expense parent with 'Cafes' subcategory + direct tx) exist.",
                "Period chips: Month | This FY | All Time\n"
                "Conditional sections: SPEND SHARE (Expense only when > 0% spend share) | Subcategories (parent w/ children) | Direct Transactions (parent w/ direct tx) vs Transactions (leaf) | Envelope Allocation Rules (clickable card)",
                "1. Open Category Detail for 'Monthly Salary' (Income) and switch 'Month', 'This FY', 'All Time'.\n"
                "2. Confirm 'SPEND SHARE' is NOT rendered for Income categories (nor for Expense categories with 0 transactions / 0% spend share).\n"
                "3. Log at least one Expense transaction on 'Dining' (e.g. ₹500) before checking 'SPEND SHARE'.\n"
                "4. Tap the 'Envelope Allocation Rules' card (no separate add button).\n"
                "5. Confirm 'EnvelopeRulesScreen' opens with 'Monthly Salary' expanded and scrolled into view while all other categories remain visible.\n"
                "6. Repeat Detail check on 'Dining' (Expense parent with spend > 0%) to confirm 'SPEND SHARE' (4dp bar in finColors.expense), 'Subcategories' (stacked bar cycles [expense, income, walletBlue, gold, coral, transfer]), and 'Direct Transactions' appear. Test top-bar 3-dot ('Edit Category', 'Add Subcategory'), 'Subcategory' button (with '+' icon), and tapping a subcategory row to drill down while preserving period/offset.",
                "Conditional sections match category type (Income vs Expense, Parent vs Leaf). 'SPEND SHARE' is hidden for Income and for 0-spend Expense categories, and appears once at least one Expense transaction is logged. Tapping 'Envelope Allocation Rules' expands 'Monthly Salary' and scrolls it into view without filtering out other categories.",
                "Medium",
            ),
            (
                "TC-02-08", "Section 2", "Account Detail ALL_TIME Pagination & Carry-Over Balance",
                "Bottom Bar -> Accounts -> Tap an account with > 0 transactions (ideally > 200 for cap check)",
                "Account exists with historical transactions across multiple months.",
                "View modes: Day (default) | Month (shows SQLite carry-over balance) | All Time (person accounts only; initial cap = 200 rows)\n"
                "Tabs: Transactions | Category Slices\n"
                "Header actions: expandable card ('To Envelope', 'Transfer', 'Pay Card Bill' / 'Record Payment') | 3-dot ('Edit Account', 'Transfer to Account', 'Capitalize as Asset', 'Import Statement', 'Share Statement' for person accounts)",
                "1. Open a regular account's Detail screen and confirm it opens in default 'Day' mode (with date picker dialog on tapping the period label).\n"
                "2. Switch to 'Month' mode and verify opening/carry-over balance matches prior-month ending balance.\n"
                "3. Switch to 'Category Slices' sub-tab and verify category breakdown bars and '% of total account activity'.\n"
                "4. Expand AccountDetailHeaderCard to check quick actions ('To Envelope', 'Transfer', 'Pay Card Bill', 'Record Payment') and top-bar 3-dot menu options.\n"
                "5. Open a person account with > 200 transactions (e.g., via Archived Items/direct route), confirm 'All Time' chip renders only when isPersonAccount is true and hides carry-over header.\n"
                "6. Select 'All Time' on that person account and verify tapping 'Load More Transactions' loads additional rows when hasMore is true.\n"
                "7. Verify compact period stepper pills in PeriodSummaryHeader and 34.dp circular chevron pills in CategoryDetailScreen.",
                "Default 'Day' mode and 'Month' mode display accurate SQLite carry-over balance; 'Category Slices' reconciles cleanly; 'Load More Transactions' paginates when hasMore is true. 'All Time' is scoped to person accounts only. Period chevrons stay compact and aligned.",
                "Medium",
            ),
            (
                "TC-02-09", "Section 2", "Category Edit Prefill Guard & Max 2-Level Hierarchy",
                "Accounts -> 'Categories' tab -> Create / Edit Category",
                "At least one top-level category ('Food & Dining') and one subcategory ('Cafes') exist.",
                "New subcategory attempt under level-2 child ('Cafes')\n"
                "Edit existing Income category ('Monthly Salary') opened without parentId\n"
                "Expected Save state: disabled until async prefill completes (prefilledCategoryId == categoryId)",
                "1. Open 'Categories' -> edit 'Monthly Salary' (an Income category).\n"
                "2. Verify type does NOT flash/default to 'Expense' and 'Save Changes' remains disabled until prefill finishes (loading the real Income type and default asset link).\n"
                "3. Attempt to create a new subcategory specifying a level-2 subcategory as parent (verify the parent picker excludes child categories).\n"
                "4. (Unit check) Confirm max 2-level nesting is rejected with 'A subcategory cannot become a parent category (max 2 levels).'.\n"
                "5. Verify editing a parent category with existing children disables the 'Subcategory' chip ('Categories with subcategories cannot become subcategories.').",
                "Edit mode leaves type unresolved and Save disabled until prefill completes (no accidental Expense overwrite). Only top-level categories can be chosen as parents; 3-level nesting is blocked in both UI and ViewModel.",
                "High",
            ),
            (
                "TC-02-10", "Section 2", "Readable Number Formatting & Scale Systems",
                "Settings -> 'Number Scale System' | Accounts / Wealth / QA Lab Metrics",
                "Transactions, share quantities, or stress data (>= 10,000) exist.",
                "Scale systems (2): Indian (Lakhs / Crores) | International (Millions / Billions)\n"
                "Helpers: formatCount (10,000 vs 1,00,000) | formatQuantity (10,000.25)",
                "1. Open 'Settings' -> 'Number Scale System' and select 'Indian (Lakhs / Crores)'.\n"
                "2. Inspect large non-compact numbers, counts, and share/weight quantities across cards and detail screens.\n"
                "3. Switch to 'International (Millions / Billions)' and verify grouping separators update cleanly (1,00,000 -> 100,000).\n"
                "4. Verify tabular lining figures (tnum) prevent horizontal jitter and privacy masking still works independently.",
                "Non-compact counts and quantities show readable locale/system-aware comma grouping without leaking masked amounts or causing layout jitter.",
                "Medium",
            ),
        ],
    ),
    (
        "SECTION 3: ENVELOPES, INCOME RULES & PRIVACY MASKING",
        "Section 3",
        [
            (
                "TC-03-01", "Section 3", "Create Virtual Envelopes (Normal & Protected)",
                "Bottom Bar -> Accounts -> 'Envelopes' tab -> FAB (+)",
                "Accounts -> Envelopes tab open.",
                "Purpose / Classification (5): Spending / Expense | Savings Goal | Asset Reserve | Debt Payoff | Reserve\n"
                "Month-End Handling: Accumulate / Retain (default) | Sweep to Pool\n"
                "Normal: Groceries | Purpose: Spending / Expense | Monthly Budget Target (₹): 8000 | Cap Amount: 10000 | Starting Balance: 0 | Month-End: Sweep to Pool | Protected: OFF\n"
                "Protected: Safety Buffer | Cap: 0 | Month-End: Accumulate / Retain | Protected: ON\n"
                "(Avoid colliding with pre-seeded defaults: Emergency Fund, General Reserve, Living Essentials.)",
                "1. Open 'Accounts' -> 'Envelopes' tab -> tap FAB (+) -> 'Create Budget Envelope'.\n"
                "2. Verify all 5 'Envelope Purpose / Classification' options: 'Spending / Expense', 'Savings Goal', 'Asset Reserve', 'Debt Payoff', and 'Reserve'.\n"
                "3. Confirm 'Month-End Handling' defaults to 'Accumulate / Retain', that selecting 'Spending / Expense' auto-switches it to 'Sweep to Pool', and that Purpose vs Month-End info icons show two distinct help topics.\n"
                "4. Create 'Groceries' ('Spending / Expense', 'Monthly Budget Target (₹)' = 8000, 'Cap Amount / Max Allocation Limit (₹) (Optional)' = 10000, 'Starting Balance Allocation (₹) (Optional)' = 0, 'Sweep to Pool') -> 'Create Envelope'.\n"
                "5. Create 'Safety Buffer' with 'Protected Reserve Envelope' ON and 'Accumulate / Retain'.\n"
                "6. Validation check: try negative target budget or cap limit (triggers snackbar on save), and try negative/excess opening allocation exceeding available unallocated cash (disables 'Create Envelope' with inline supporting text 'Exceeds available unallocated cash'). Also verify card 'Fund' button opens FundEnvelopeBottomSheet ('Max' quick-fill).",
                "Both envelopes save atomically (including optional starting balance). 'Safety Buffer' displays compact pills ('RETAIN' / 'RESET', 'PROTECTED', 'GOAL' / 'ASSET' / 'DEBT' / 'RESERVE') with FlowRow wrapping and no verbose text clutter. Negative target/cap trigger snackbars; negative/excess opening allocations disable 'Create Envelope' with inline error text.",
                "High",
            ),
            (
                "TC-03-02", "Section 3", "Create Savings Goal Envelope & Cap Progress",
                "Bottom Bar -> Accounts -> 'Envelopes' tab -> FAB (+)",
                "Envelopes tab open (Goals created via CreateEnvelopeRoute).",
                "Envelope Name: Vacation Goal\n"
                "Envelope Purpose / Classification: Savings Goal\n"
                "Target Date (Optional): Asset-style OutlinedCard date picker (+6 months)\n"
                "Monthly Budget Target (₹): blank (0 -> progress falls back to capAmount)\n"
                "Cap Amount / Max Allocation Limit (₹) (Optional): 50000\n"
                "Starting Balance Allocation (₹) (Optional): 10000\n"
                "Month-End Handling: Accumulate / Retain",
                "1. Open 'Accounts' -> 'Envelopes' tab -> tap FAB (+) -> 'Create Budget Envelope'.\n"
                "2. Enter 'Envelope Name' = Vacation Goal and pick 'Savings Goal'.\n"
                "3. Tap 'Target Date (Optional)' OutlinedCard, pick a date via the calendar dialog, and verify inline Clear icon works.\n"
                "4. Leave 'Monthly Budget Target (₹)' blank; set 'Cap Amount / Max Allocation Limit (₹) (Optional)' = 50000 and 'Starting Balance Allocation (₹) (Optional)' = 10000.\n"
                "5. Tap 'Create Envelope' and inspect card on Envelopes tab.\n"
                "6. (Variant) Edit to set a non-zero Monthly Budget Target and confirm progress bar switches basis.",
                "Vacation Goal displays 'GOAL' pill, '₹10,000' Available balance, 'Cap: ₹50,000', and '20%' progress bar falling back cleanly to capAmount when Monthly Budget Target is 0/blank, with no double-counting.",
                "Medium",
            ),
            (
                "TC-03-03", "Section 3", "Move Funds & Protected Anti-Stealing Policy",
                "Accounts -> 'Envelopes' tab -> Card 'Move' button (or Envelope Detail 3-dot -> 'Transfer')",
                "Emergency Fund (Protected) has >= ₹5,000; Groceries (Normal) has >= ₹2,000.",
                "Sheet Quick Chips: +₹500 | +₹1000 | +₹2000 | Max Balance\n"
                "Case A (Protected source transfer): From Emergency Fund -> To Groceries\n"
                "Case B (Normal source transfer): From Groceries -> To Wants | ₹1,000\n"
                "Case C (Protected Expense): Trans -> FAB -> Expense linked to Emergency Fund",
                "1. On 'Envelopes' tab, tap 'Move' on Emergency Fund (Protected): confirm Source selector stays clickable (protected envelopes are disabled inside the picker list), red text 'Anti-stealing policy: This reserve envelope is protected. Funds cannot be transferred out of it.' renders, and 'Transfer Funds' button is disabled.\n"
                "2. Tap 'Move' on Groceries (Normal), test quick chips (+₹500, +₹1000, +₹2000, Max Balance), select destination, test 'Swap Direction' to reverse direction (verifying the other selected envelope is excluded to block self-transfer), and tap 'Transfer Funds'.\n"
                "3. Go to 'Trans' -> FAB -> Expense, select 'Emergency Fund' as Budget Envelope, and attempt to save -> verify 'Protected Reserve Envelope' confirmation dialog with 'Use Envelope' button.\n"
                "4. On an overspent envelope (balance < 0), verify 'Cover Deficit' button opens InterEnvelopeTransferSheet (or FundEnvelopeBottomSheet from Envelope Detail).",
                "Inter-envelope transfer HARD-BLOCKS moving funds out of a Protected envelope. Normal transfers succeed immediately, respect quick chips, and allow reversing direction via 'Swap Direction' while preventing same-envelope self-transfer. Expense from a Protected envelope shows the confirmation override dialog ('Use Envelope'). Sheet stays bounded without clipping.",
                "High",
            ),
            (
                "TC-03-04", "Section 3", "Create Income Allocation Rules (% Split, Fixed, Priority)",
                "Settings -> Automation & Rules -> 'Envelope Allocation Rules' (or Envelopes -> 'Auto-Rules ›' / 'Income Rules ›' / Accounts 3-dot -> 'Envelope Rules')",
                "Income category 'Monthly Salary' and envelopes Bills, Wants, Safety Buffer exist (created in TC-03-01).",
                "Modes: Percentage Split (%) | Fixed Amount (₹)\n"
                "Rule 1: Monthly Salary -> Bills | 50% | Priority: 1\n"
                "Rule 2: Monthly Salary -> Wants | 30% | Priority: 2\n"
                "Rule 3: Monthly Salary -> Safety Buffer | 20% | Priority: 3 | Cap Spillover Overflow Envelope (Optional): Wants\n"
                "Validation checks: Priority = 0 (rejected) | Self-spillover (rejected) | Active % sum > 100% (HARD-BLOCKED with remaining % error)",
                "1. Open 'Envelope Allocation Rules' and tap 'New Rule'.\n"
                "2. Test validation: try 'Rule Priority (1 = Highest / Evaluated First)' = 0 (disables 'Create Rule' button), confirm Target Envelope is excluded from 'Cap Spillover Overflow Envelope (Optional)', and verify 'Remaining available: X%' supporting text updates under percentage input.\n"
                "3. Verify 'Allocation Mode' supports both 'Percentage Split (%)' and 'Fixed Amount (₹)'.\n"
                "4. Create Rules 1–3 via 'Create Rule' (total = 100%).\n"
                "5. Try adding a 4th active rule with 10% -> confirm inline error 'Exceeds 100% total. Remaining available: 0%' disables Save.\n"
                "6. On EnvelopeRulesScreen, verify the explicit 'Edit Rule' icon button on each rule card (alongside Delete and active Switch), test editing a rule ('Edit Allocation Rule' -> 'Save Rule Changes'), toggling active/inactive, and deleting via 'Delete Allocation Rule' dialog.\n"
                "7. Open Envelope Detail -> '+ Add Rule' and confirm the envelope is pre-selected, and inspect archived-spillover edit preservation on an existing rule.",
                "All valid rules save and header shows 'Total Split: 100.0%' with '#1/#2/#3' priorities. Active percentage sums > 100% are hard-blocked (Save disabled with remaining % error; disabling/deleting stays allowed). Edit icon is clearly visible on each rule row.",
                "High",
            ),
            (
                "TC-03-05", "Section 3", "Liquid Reconciliation Hero & Distribute Free Cash",
                "Bottom Bar -> Accounts -> 'Envelopes' tab -> Top Liquid Reconciliation Card",
                "Liquid bank/cash balance exceeds sum of envelopes (Free Buffer > 0). Also test Deficit (< 0) if applicable.",
                "Hero labels: TOTAL LIQUID CASH | In Bank & Cash Accounts | Allocated (X%) | Free Buffer (or Deficit)\n"
                "CTA: 'Distribute Cash' (shown only when unallocatedCash > 0.0)\n"
                "Sheet title: 'Distribute Free Cash' | Quick chips: +500 | +1000 | +5000 | All Free Buffer | Buttons: Fund / Fund Envelope",
                "1. Open 'Accounts' -> 'Envelopes' tab and inspect the Liquid Reconciliation Hero card.\n"
                "2. Verify 'TOTAL LIQUID CASH' = Allocated + 'Free Buffer' (or shows 'Deficit' when negative and hides 'Distribute Cash').\n"
                "3. Tap 'Distribute Cash' (or tap the 'Free Buffer' chip) to open 'Distribute Free Cash' sheet.\n"
                "4. Test quick-fill chips (+500, +1000, +5000, All Free Buffer) and tap 'Fund' / 'Fund Envelope'.\n"
                "5. Re-check hero totals.",
                "Reconciliation invariant holds before and after funding. 'Free Buffer' decreases and target envelope increases by exact funded amount. Sheet respects max-height bounds with scrollable content.",
                "High",
            ),
            (
                "TC-03-06", "Section 3", "Global Privacy Eye Toggle & Privacy Display Scaler",
                "Any Top Bar with Privacy Eye (NOT Settings) & Settings -> 'Privacy & Device Security' -> 'Privacy Display Scaler' (sheet title: 'Default Privacy Scaler')",
                "Transactions and accounts exist with real balances.",
                "Default Privacy Scaler (4): Normal (1x) | Public Scaled (10x) | Public Scaled (100x) | Hidden (••••••)\n"
                "Privacy Eye behavior: toggles NORMAL <-> MASKED only (does NOT restore 10x/100x)",
                "1. Confirm 'Settings' itself has NO top-bar Privacy Eye icon.\n"
                "2. Go to 'Settings' -> 'Privacy & Device Security' -> 'Default Privacy Scaler'.\n"
                "3. Test 'Public Scaled (10x)', 'Public Scaled (100x)', 'Hidden (••••••)', and 'Normal (1x)' across Trans/Accounts/Envelopes.\n"
                "4. With '10x' selected, tap Privacy Eye in 'Trans' top bar once (switches to NORMAL), then tap again (switches to MASKED, NOT 10x).",
                "All 4 scaler modes update displayed values globally without changing stored DB balances. Privacy Eye strictly toggles NORMAL <-> MASKED and does not restore 10x/100x.",
                "Medium",
            ),
            (
                "TC-03-07", "Section 3", "Envelope Detail Drill-Down & Purpose / Rollover Variants",
                "Accounts -> 'Envelopes' tab -> Tap an envelope card ('Envelope Details' / 'Budget Movements')",
                "At least one envelope exists (plus test creating all 5 EnvelopeType values).",
                "Envelope Purpose / Classification (5): Spending / Expense | Savings Goal | Asset Reserve | Debt Payoff | Reserve\n"
                "Rollover modes (2): Accumulate / Retain | Sweep to Pool\n"
                "Overflow menu: Edit Envelope | Fund Envelope | Transfer | Release to Unallocated Pool (hidden if protected) | Backfill from History | Archive Envelope\n"
                "Movement traceability: source pill ('Asset Depr.', 'Auto-Rule', 'Ledger', 'Transfer', 'Manual'), tap journal row -> Transaction Detail, long-press manual non-transfer row -> Delete",
                "1. Open 'Envelope Details' (subtitle 'Budget Movements') from an envelope card.\n"
                "2. Verify budget movement history renders accurately with compact source pills, signed amounts, and (for Asset Reserve envelopes) linked asset 'Pre-Funded' summary chip and Accumulated Depreciation vs Reserve Balance status.\n"
                "3. Tap a journal-linked movement row -> confirm it opens 'Transaction Detail'. Long-press a manual non-transfer movement row -> confirm 'Delete Manual Movement?' dialog deletes it cleanly (while journal-linked and transfer rows do NOT trigger delete).\n"
                "4. Tap top-bar overflow menu and verify 'Edit Envelope', 'Fund Envelope', 'Transfer', 'Release to Unallocated Pool' ('Max' + 'Release', hidden when protected), 'Backfill from History', and 'Archive Envelope' ('Archive Envelope?' dialog) work cleanly.\n"
                "5. Archive an envelope, go to Settings -> 'Archived Accounts & Envelopes' (or Accounts -> 'Archived Items') -> 'Envelopes (X)' tab -> tap 'Delete permanently' icon -> confirm 'Delete Envelope Permanently?' ('Delete') removes the envelope while leaving physical ledger transactions intact.\n"
                "6. Edit an envelope to cycle through all 5 types ('Spending / Expense', 'Savings Goal', 'Asset Reserve', 'Debt Payoff', 'Reserve') and toggle 'Accumulate / Retain' vs 'Sweep to Pool' ('Reserve' locks rollover to 'Accumulate / Retain').",
                "Envelope Detail audits all movements with source pills, tap-to-open ledger detail, and manual-only long-press delete. Archived envelopes support permanent delete without affecting physical ledger transactions. All 5 types and both rollover modes persist cleanly.",
                "Medium",
            ),
            (
                "TC-03-08", "Section 3", "Envelope Rules >100.0% Hard-Block & Legacy Warning Banner",
                "Settings -> 'Envelope Allocation Rules' (or Envelopes -> 'Auto-Rules ›')",
                "One income category and 2 active envelopes exist (or seed pre-existing >100% 'QA-REG:' fixtures in Debug QA Lab).",
                "Rule A: 50.004% | Rule B: 50.004%\nRaw sum: 100.008% (> 100.0%)\nExpected: NEW/EDITED rules summing >100% are HARD-BLOCKED; pre-existing legacy DB rows still display the warning banner",
                "1. Create Rule A = 60% and try creating Rule B = 45% (or editing an existing 70% rule alongside a 20% rule up to 95%) -> confirm 'Create Rule' / 'Save Rule Changes' is hard-blocked with 'Exceeds 100% total. Remaining available: X%'.\n"
                "2. Using Debug QA Lab / seeded legacy DB rows summing just above 100.0% (e.g. 50.004% + 50.004% = 100.008%), inspect the category header on 'EnvelopeRulesScreen'.\n"
                "3. Verify the warning banner renders using the raw unrounded total while displayed percentage stays cleanly rounded.\n"
                "4. Disable one rule and confirm the warning clears immediately; re-enabling it is blocked until total <= 100.0%.",
                "New/edited/re-enabled percentage rules exceeding 100.0% are hard-blocked at both UI and repository layers. Legacy >100% rows still surface the unrounded warning banner so users can resolve them safely.",
                "High",
            ),
            (
                "TC-03-09", "Section 3", "Envelope Mutation-Guard Concurrency & Busy Feedback",
                "Accounts -> 'Envelopes' | Envelope Detail | 'Envelope Allocation Rules'",
                "Active envelopes and allocation rules exist.",
                "Actions guarded: transferBetweenEnvelopes | fundEnvelope | releaseToPool | archiveEnvelope | deleteRule | toggleRuleActive\n"
                "Busy messages: 'Another operation is in progress. Please try again.' | 'This rule is currently being updated. Please try again.'",
                "1. Rapidly trigger conflicting envelope transfer / fund actions from 'Envelopes' tab or 'Envelope Details'.\n"
                "2. Verify any rejected concurrent request emits the busy message, keeps the sheet/dialog open without discarding entered values, and succeeds on retry.\n"
                "3. Rapidly toggle/delete an allocation rule on 'EnvelopeRulesScreen'.\n"
                "4. Verify rejected conflicting action keeps the delete confirmation open and shows the busy message.",
                "Shared mutation guards return false on busy rejection; callers never silently dismiss sheets/dialogs or discard input, and retries work once the in-flight operation completes.",
                "High",
            ),
            (
                "TC-03-10", "Section 3", "Reserve (RESERVE), Floor Buffer & Protection Guards",
                "Accounts -> 'Envelopes' -> Create/Edit Envelope -> 'Envelope Details'",
                "At least 50,000 unallocated cash available in liquid pool.",
                "Type: 'Reserve' (RESERVE)\n"
                "Default rollover: 'Accumulate / Retain' (Sweep to Pool locked/disabled)\n"
                "Default protection: isProtected = true | Minimum Floor Buffer: 40,000 | Opening Balance: 50,000",
                "1. Create a new envelope with type 'Reserve' and verify rollover defaults to 'Accumulate / Retain' ('Sweep to Pool' disabled) and Protection defaults ON.\n"
                "2. Enter Minimum Floor Buffer = 40,000 and Opening Balance = 50,000 and save.\n"
                "3. Open 'Envelope Details' -> confirm 'RESERVE' badge, 'ABOVE FLOOR' status chip (+10,000 buffer), and that 'Move' button is disabled while 'Release to Unallocated Pool' is hidden in overflow menu.\n"
                "4. Verify programmatic/repository creation with SWEEP_TO_POOL is overridden to ACCUMULATE for RESERVE.\n"
                "5. Temporarily disable protection and reduce balance below 40,000 -> verify card flips to 'BELOW FLOOR' with negative delta.",
                "RESERVE enforces ACCUMULATE rollover on create/update, protects funds consistently across Hero ('Move' disabled), overflow ('Release' hidden), and Backfill ('Drain' disabled), and accurately shows ABOVE/BELOW FLOOR status.",
                "High",
            ),
            (
                "TC-03-11", "Section 3", "Backfill from History Sheet (Preview, Guards & Skip Existing)",
                "Envelope Details -> Overflow ('More Options') -> 'Backfill from History'",
                "An unprotected envelope exists; at least one 'Salary' income transaction (10,000 CREDIT) AND one outgoing/debit reversal (1,000 DEBIT) on 'Salary' exist within the date range.",
                "Category: 'Salary (INCOME)' | Effect: Fill (+) / Drain (-)\n"
                "Direction rule: INCOME = CREDIT legs only (ignores DEBIT outgoing legs); EXPENSE = DEBIT legs only (ignores CREDIT refunds)\n"
                "Calculation: Fixed (e.g. 2,000) or % of Tx (multi-leg journals summed per journalId)\n"
                "Checkbox: 'Skip transactions already linked to this envelope' ON",
                "1. Open 'Envelope Details' -> 'More Options' -> 'Backfill from History'.\n"
                "2. Open 'Select Category / Account', search 'Salary', pick 'Salary (INCOME)', enter 10% (or fixed '2000'), keep 'Skip transactions already linked...' checked, and tap 'Preview Matches'.\n"
                "3. Verify live preview matches ONLY the CREDIT inflow (ignores the 1,000 DEBIT outgoing leg on the Income category), shows '1 matching transaction (0 skipped)', net delta '+1,000' (or '+2,000'), and projected balance; tap 'Apply Backfill (1 entry)' and verify snackbar and updated balance.\n"
                "4. Reopen 'Backfill from History', repeat the same search/amount, tap 'Preview Matches' -> verify '0 matching transactions (1 skipped)' and Apply button disabled.\n"
                "5. Guard checks: Fill (+) exceeding Unallocated Pool disables Apply with red error; Drain (-) exceeding current envelope balance disables Apply with overdraft error; on a protected envelope, Drain (-) chip is disabled (and DAO blocks direct debit backfill).",
                "One-time backfill computes exact matches using local-timezone start/end-of-day bounds, filters INCOME to CREDIT inflows only and EXPENSE to DEBIT outflows only, groups multi-leg journals, skips already-linked rows, excludes positive BACKFILL rows from income-edit previousAllocations cap checks, and blocks pool overflow, debit overdraft, and protected-envelope debits.",
                "High",
            ),
            (
                "TC-03-12", "Section 3", "Type-Specific Goal & Health Cards (Savings Goal, Asset Reserve, Live Debt Payoff)",
                "Accounts -> 'Envelopes' -> 'Envelope Details'",
                "Envelopes exist for: (a) SAVINGS_GOAL with cap + target date, (b) ASSET_RESERVE linked to a depreciating asset, (c) DEBT_PAYOFF linked to an active formal loan.",
                "SAVINGS_GOAL: capAmount + targetDate + reactive trailing-90-day avgMonthlyInflow (excludes voided/reversal journals)\n"
                "ASSET_RESERVE: reserveBalance vs executed accumulated depreciation\n"
                "DEBT_PAYOFF: live DebtLoanRepository outstanding balance, interestRate, emiAmount (fallback to capAmount when unlinked)",
                "1. Open a 'SAVINGS_GOAL' envelope with Cap Amount and Target Date set -> verify remaining gap, required monthly pace, and estimated completion date render.\n"
                "2. Fund the goal envelope (without leaving/recreating the screen) -> verify trailing-90-day avgMonthlyInflow and ETA update reactively. Void a funded journal entry -> verify inflow excludes the voided entry.\n"
                "3. Open an 'ASSET_RESERVE' linked to a depreciating asset -> verify 'Accum. Depr.' line shows 'Underfunded by ...' when reserve < executed depreciation, or 'Fully Covered' otherwise.\n"
                "4. Open a 'DEBT_PAYOFF' envelope linked to a loan with interest rate > 0% -> verify coverage %, remaining principal (from live ledger balance), and 'Est. interest saved: ...' render cleanly.",
                "All three type-specific health cards compute accurately from live data, update reactively on mutations, exclude voided/reversal entries, and surface interest savings for linked loans.",
                "Medium",
            ),
        ],
    ),
    (
        "SECTION 4: CORE LEDGER, CALENDAR, RECURRING, TEMPLATES & P2P SPLIT",
        "Section 4",
        [
            (
                "TC-04-01", "Section 4", "Record Income & Verify Auto-Allocation",
                "Bottom Bar -> Trans -> FAB (+) -> '+ Income'",
                "50/30/20 rules exist on 'Monthly Salary' (TC-03-04); HDFC Bank exists.",
                "Amount: 100000 (edit to 120000)\n"
                "Deposit Account: HDFC Bank | Income Category: Monthly Salary\n"
                "Collapsible 'Tax / TDS': 'Paycheck Tax (TDS)' slabs 0%, 5%, 10%, 20%, 30% + 'PF / Retirals / Deductions' (no Tax Account picker in UI; selectedTaxAccountId is prefill/template only)\n"
                "Title / Payee: Acme Corp Salary | Notes (Optional): April payroll",
                "1. Open 'Trans' -> FAB (+) -> '+ Income'.\n"
                "2. Enter Amount = 100000, 'Deposit Account' = HDFC Bank, 'Income Category' = Monthly Salary, Title = Acme Corp Salary (also verify inline 'Add New Account' / 'Add New Category' inside selectors and Calculator button in header).\n"
                "3. Expand 'Tax / TDS', inspect 'Paycheck Tax (TDS)' chips (0%, 5%, 10%, 20%, 30%) and optional 'PF / Retirals / Deductions' fixed deduction field.\n"
                "4. Inspect 'Auto-Allocation Preview' (pre-save) and tap 'Save Income'.\n"
                "5. Confirm no redundant post-save allocation snackbar is required since preview already displayed exact splits.\n"
                "6. Edit saved income (including a TDS variant) -> verify it opens the transaction editor (NOT the tax withholding account editor), change Amount to 120000 -> tap 'Update Income' (and check unsaved-changes Discard dialog when closing dirty).\n"
                "NOTE: No manual 'Tax Account' picker exists in Add/Edit Transaction UI; selectedTaxAccountId is carried only from edit prefill or templates.",
                "Zero-TDS variant: initial save increases HDFC Bank by ₹1,00,000 and allocates 50k/30k/20k into envelopes; editing to ₹1,20,000 atomically replaces allocations with 60k/36k/24k via replaceIncomeAllocationsForJournal without duplicating rows. "
                "Nonzero-TDS variant (e.g., 10% TDS): initial save deposits net ₹90,000 into HDFC Bank and allocates 50/30/20 of net income (45k/27k/18k); editing to ₹1,20,000 (net ₹1,08,000) replaces allocations with 54k/32.4k/21.6k without duplicating rows.",
                "High",
            ),
            (
                "TC-04-02", "Section 4", "Record Expense with Envelope & Tax",
                "Bottom Bar -> Trans -> FAB (+) -> '- Expense'",
                "HDFC Bank, Groceries envelope, and Dining category exist.",
                "Amount: 1500 | Payment Account: HDFC Bank | Expense Category: Dining | Budget Envelope: Groceries\n"
                "Advanced Options -> 'Tax & Fees':\n"
                "Tax / GST Rate chips: 0%, 5%, 12%, 18%, 28% | Custom Rate (%)\n"
                "Fee / Making Charges (Optional): 100 (unconditionally visible; untaxed)\n"
                "Title / Payee: Spice Garden",
                "1. Open 'Trans' -> FAB (+) -> '- Expense'.\n"
                "2. Enter Amount = 1500, 'Payment Account' = HDFC Bank, 'Expense Category' = Dining, Title = Spice Garden.\n"
                "3. Expand 'Advanced Options' -> select Budget Envelope = Groceries and expand 'Tax & Fees'.\n"
                "4. Select 5% GST (also check 'Custom Rate (%)') and enter 'Fee / Making Charges (Optional)' = 100.\n"
                "5. Verify live breakdown ('Making / Fees:') shows tax applies ONLY to base amount (1500), NOT to the 100 fee.\n"
                "6. Tap 'Save Expense' and re-open Edit to verify tax rate/fee fields prefill cleanly.\n"
                "(Note: 'Linked Capital Asset (Optional)' only shows when launched via Asset Service, and no manual Tax Account picker exists in UI.)",
                "Expense saves cleanly; tax rate applies to base amount only while fee stays separate/untaxed. Editing preserves tax/fee prefill. GST slab chips are 0%, 5%, 12%, 18%, 28% (no 3% chip; use 'Custom Rate (%)') and uses 'Clear Deduction' vs 'Clear Fee'. Note: 'Fee / Making Charges (Optional)' currently renders for all normal expenses.",
                "High",
            ),
            (
                "TC-04-03", "Section 4", "Record Account Transfer",
                "Bottom Bar -> Trans -> FAB (+) -> 'Transfer'",
                "HDFC Bank and Wallet (Cash) exist (transfers also support Brokerage, Credit Card, and Loan accounts).",
                "Amount: 3000\nFrom Account: HDFC Bank\nTo Account: Wallet\nTitle / Payee: ATM Withdrawal",
                "1. Open 'Trans' -> FAB (+) -> 'Transfer'.\n"
                "2. Enter Amount = 3000.\n"
                "3. Select 'From Account' = HDFC Bank and 'To Account' = Wallet (verify Brokerage, Credit Card, and Loan accounts also appear in picker).\n"
                "4. Enter 'Title / Payee' = ATM Withdrawal and tap 'Save Transfer'.",
                "HDFC Bank decreases by ₹3,000, Wallet increases by ₹3,000; Net Worth and nominal Income/Expense KPIs remain unchanged.",
                "High",
            ),
            (
                "TC-04-04", "Section 4", "Full-Screen Calendar & Day Detail",
                "Bottom Bar -> Trans -> Top-bar 3-dot Overflow Menu -> 'Full-Screen Calendar'",
                "Transactions exist in the current month (note: there is NO Calendar icon button in top bar).",
                "Filters: All | Transactions | Recurring | Due Dates\nMonth Summary Bar: Inflow | Outflow | Net\nDay Detail Sheet: date, 'N item(s)', 'Add' button, grouped sections (Due Bills & Loans, Scheduled Recurring, Transactions)",
                "1. Open 'Trans' -> top-bar 3-dot menu -> 'Full-Screen Calendar'.\n"
                "2. Inspect 'Inflow', 'Outflow', and 'Net' on the month summary bar, and test '<' / '>' month steppers + 'Jump to Today' icon button.\n"
                "3. Toggle filter chips: 'All', 'Transactions', 'Recurring', 'Due Dates'.\n"
                "4. Tap a day cell containing entries to open Day Detail sheet, verify grouped sections + 'Add' button, and tap an item to verify detail routing.\n"
                "5. Toggle Privacy Eye ON on 'Trans' (or 'Settings' Privacy Scaler) BEFORE opening Calendar — CalendarScreen has no Privacy Eye icon in its own TopAppBar — and verify Calendar grid cells mask figures.",
                "Calendar grid displays accurate +/- figures, masked values under privacy mode, and month summary bar totals. Day Detail shows grouped items for that date cleanly with 'Add' shortcut (no summary pills inside Day Detail sheet).",
                "Medium",
            ),
            (
                "TC-04-05", "Section 4", "Recurring Rules (Auto-Post & Manual Confirm/Skip)",
                "Settings -> 'Scheduled Transactions & Rules' -> 'Scheduled Rules' -> FAB (+)",
                "HDFC Bank and Rent expense category exist.",
                "Types: Expense | Income | Transfer | Loan EMI (dynamic 4th chip when formal loans exist)\n"
                "Frequencies (6): Daily | Weekly | Bi-Weekly | Monthly | Quarterly | Yearly\n"
                "Rule Title: Monthly Rent | Amount (₹): 15000 | Pay From (Bank / Cash): HDFC Bank | Expense Category: Rent | Budget Envelope (Optional): Bills\n"
                "Auto-Post Transaction: DEFAULTS TO ON (toggle OFF for manual confirm/skip)",
                "1. Open 'Settings' -> 'Scheduled Transactions & Rules' ('Scheduled Rules') -> FAB (+) -> 'Create Recurring Rule'.\n"
                "2. Verify type chips ('Expense', 'Income', 'Transfer') and all 6 frequency chips.\n"
                "3. Fill 'Rule Title' = Monthly Rent, 'Amount (₹)' = 15000, accounts/category, 'Budget Envelope (Optional)' = Bills, 'Start / Next Due Date', 'Monthly'.\n"
                "4. Toggle 'Auto-Post Transaction' OFF (note: starts ON by default) and tap 'Save Recurring Rule'.\n"
                "5. Under 'Due for Confirmation (N)', test 'Confirm & Post' and 'Skip Cycle'. Also verify 'Active'/'Paused' Switch and 'Delete Scheduled Rule' action on ScheduledRulesScreen.\n"
                "6. Loan-linked recurring check: create/verify a loan-linked rule enforces MONTHLY frequency (non-monthly rejected on save; existing legacy non-monthly loan rule is auto-deactivated individually in StartupCatchUpEngine without blocking other valid due rules).",
                "Rule saves with Auto-Post OFF. 'Confirm & Post' writes one balanced ledger entry and advances next due date; 'Skip Cycle' advances due date without posting. Loan-linked recurring rules are strictly MONTHLY and cannot block other due rules.",
                "Medium",
            ),
            (
                "TC-04-06", "Section 4", "Transaction Templates & 1-Tap Booking",
                "Settings -> 'Transaction & Tax Templates' -> 'Saved Templates' -> 'Add Template' (empty) or '+' FAB ('New Template')",
                "HDFC Bank and Dining category exist.",
                "Types: EXPENSE | INCOME | TRANSFER\n"
                "Template Title *: Morning Coffee | Default Amount (Optional): 250 | Paid From Account *: HDFC Bank\n"
                "Budget Envelope (Optional)\n"
                "Tax modes: Exclusive (+ Tax) | Inclusive (In Total) | Source: Profile Default | Custom Rate ('Tax Rate (%) *')\n"
                "Booking Sheet: editable Amount + quick-add chips (+₹100/+₹500/+₹1000/+₹2000 or +5/+10/+20/+50)",
                "1. Open 'Settings' -> 'Transaction & Tax Templates' ('Saved Templates').\n"
                "2. Tap 'Add Template' (or '+' FAB -> 'New Template').\n"
                "3. Test type chips ('EXPENSE', 'INCOME', 'TRANSFER'); enter 'Morning Coffee', 250, 'Paid From Account *' = HDFC Bank.\n"
                "4. Toggle 'Enable Tax Calculation', test 'Exclusive (+ Tax)' vs 'Inclusive (In Total)', 'Profile Default' vs 'Custom Rate' ('Tax Rate (%) *'), optional 'Loan EMI Auto-Split (Optional)', and tap 'Save Template'.\n"
                "5. Tap 'Book Now' on saved template (tap card itself to edit) -> on 'Confirm Booking' sheet test editable Amount + quick-add chips, verify 'Debit:'/'Credit:'/'Tax Split', and book.\n"
                "6. On AddTransactionScreen, test blueprint bar ('Blueprints (N)' / 'Browse All (N)') searchable drawer, and on TransactionDetailScreen overflow test 'Save as Template'.\n"
                "7. Loan-linked template check: change destination account away from linked loan and verify debtLoanId clears consistently (same-account re-select retains it, including inactive/settled loans with Clear action visible); confirm tax settings are never silently ignored on loan-linked booking.",
                "Template saves and 1-tap booking posts the exact balanced transaction (including exclusive/inclusive tax split) immediately. Loan-linked templates keep destination and debtLoanId consistent and handle inactive loans & tax settings cleanly.",
                "Low",
            ),
            (
                "TC-04-07", "Section 4", "Split / P2P Expense (Equal & Exact)",
                "Bottom Bar -> Trans -> FAB (+) -> '- Expense' -> 'Split this expense'",
                "Expense tab active; HDFC Bank exists.",
                "Amount: 1200 | Payment Account: HDFC Bank | Expense Category: Dining | Title: Dinner\n"
                "Split modes: Equal | Exact (₹) (invalid sum or <=0 share blocks save)\n"
                "Participants: You + Rahul + Priya (₹400 each)\n"
                "Tax/fee check: allocated proportionally to 'My Share (Expense)'",
                "1. Open 'Trans' -> FAB (+) -> '- Expense'; enter 1200, HDFC Bank, Dining, Dinner.\n"
                "2. Toggle 'Split this expense' ON (confirm absent on Income tab).\n"
                "3. Select 'Equal', tap 'Add / Pick Friends' (becomes 'Edit Friends (N)'), add Rahul & Priya (₹400 each).\n"
                "4. Switch to 'Exact (₹)' to test invalid sum rejection and valid 'My Share (Expense)' update, then back to Equal.\n"
                "5. Tap 'Save Expense' -> open saved Dinner in 'Trans' -> scroll to 'Linked P2P Splits' card -> tap Rahul's row.\n"
                "6. Split tax/fee round-trip: record a split WITH tax/fees and a tax-free split (0.0); open Edit on each and save unchanged -> confirm total payment does NOT inflate.\n"
                "7. Void/Delete split check: void a split child and verify receivable principal reverses once; delete the already-voided split and confirm principal is NOT subtracted a second time.",
                "Dinner logs without doubling spend; two ₹400 P2P receivables link via linked_parent_journal_id. splitGrossTaxAmount & splitGrossFrictionAmount persist non-null (including 0.0 for tax-free splits) so unchanged edits never inflate totals. Voiding/deleting reverses principal exactly once. 'Linked P2P Splits' card opens Rahul's detail cleanly.",
                "High",
            ),
            (
                "TC-04-08", "Section 4", "Void/Reverse, Delete & Bulk Selection",
                "Trans -> Tap transaction -> Void / Delete | Long-press rows for Bulk Selection",
                "At least 2 disposable test transactions exist (test uniform Income/Expense vs mixed/voided selection).",
                "Single: 'Void / Reverse Transaction' (-> 'Transaction Already Voided') | 'Delete Transaction'\n"
                "Bulk bar: 'Select All' | 'Change Category' (uniform non-voided, non-reversal Income/Expense only) | 'Void Selected' -> 'Void All' | 'Delete Selected' -> 'Delete Permanently'",
                "1. Open a transaction detail -> tap 'Void / Reverse Transaction' -> confirm; verify 'Transaction Already Voided'.\n"
                "2. Open another transaction -> tap 'Delete Transaction' -> confirm.\n"
                "3. Long-press 2 uniform non-voided Expense rows (or use top-bar 'Select Multiple'): verify 'Select All', 'Change Category', 'Void Selected', 'Delete Selected'.\n"
                "4. Add a mixed type or voided row and confirm 'Change Category' disappears.\n"
                "5. Trigger 'Void Selected' -> confirm 'Void All' (and test 'Delete Selected' -> 'Delete Permanently' on disposable rows).",
                "Single void posts balanced reversal; Delete removes permanently. Bulk operations respect AtomicBoolean double-tap guard and uniform-type rule for 'Change Category'.",
                "High",
            ),
            (
                "TC-04-09", "Section 4", "Income Auto-Allocation Preview (Pre-Save)",
                "Bottom Bar -> Trans -> FAB (+) -> '+ Income'",
                "'Monthly Salary' has uncapped 50/30/20 rules (TC-03-04) and a child subcategory with no direct rule.",
                "Fixture A (Uncapped 50/30/20): Amount 100000 | Monthly Salary\n"
                "Fixture B (Capped + Spillover): Cap 'Bills' < 50000 with spillover target\n"
                "Fixture C (Residual Cash): Rules sum < 100% (e.g. 50% + 30% = 80%)\n"
                "Fixture D (Child subcategory): No direct rule -> shows 'Inherited (...)'",
                "1. Open 'Trans' -> FAB (+) -> '+ Income'.\n"
                "2. Enter 100000, HDFC Bank, 'Monthly Salary' -> check Fixture A in 'Auto-Allocation Preview'.\n"
                "3. Switch to child subcategory -> verify 'Inherited (<Parent>)'.\n"
                "4. Test Fixture B (capped envelope -> spillover) and Fixture C (sum < 100% -> residual).\n"
                "5. Tap 'Save Income' on desired fixture.\n"
                "6. Edit an existing income journal with retained BACKFILL rows -> verify previousAllocations excludes BACKFILL; test Calculator returning the same value twice -> verify amount updates each time; confirm prefilledAmount does NOT overwrite amountText when isEditMode is true.",
                "Fixture A shows ONLY Bills ₹50k, Wants ₹30k, Emergency ₹20k (no spillover/Free Cash rows). Fixture B shows '  ↳ Spillover: <name>' only on overflow. Fixture C shows 'Free Cash (Unallocated)' only when unallocated funds remain. Child shows inherited preview. Income edits preserve BACKFILL rows and calculator events always apply without overwriting edit mode.",
                "High",
            ),
            (
                "TC-04-10", "Section 4", "Inline Edit Recurring Rule & Archived Envelope Guard",
                "Settings -> 'Scheduled Transactions & Rules' -> Inline Edit icon",
                "Recurring rule 'Monthly Rent' exists (TC-04-05).",
                "Updated Amount (₹): 16500 | Updated Rule Title: Monthly Rent (2026)\n"
                "Edge case: archive linked envelope -> reopen Edit Recurring Rule -> shows 'Archived / Missing Envelope (Select or Clear)' + 'Clear' button",
                "1. Open 'Scheduled Rules' -> tap inline Edit icon on 'Monthly Rent' -> 'Edit Recurring Rule'.\n"
                "2. Verify all fields prefill; change 'Amount (₹)' = 16500 and 'Rule Title' = Monthly Rent (2026) -> tap 'Save Changes'.\n"
                "3. (Edge case) Archive the linked envelope, reopen Edit, confirm 'Archived / Missing Envelope (Select or Clear)' appears and 'Save Changes' is disabled until you tap 'Clear' or pick a replacement.\n"
                "4. (Settled loan edge case) Edit a rule linked to a settled loan: confirm stored loan identity & destination persist and turning Auto-Post OFF saves without requiring a replacement loan.",
                "Valid edit updates rule in place without duplicates. Archived envelope is never silently dropped to null; user must explicitly clear or replace it before saving. Settled linked loans retain identity when editing and allow disabling Auto-Post.",
                "Medium",
            ),
            (
                "TC-04-11", "Section 4", "Multi-Leg Journal Entry & Per-Leg Rounding",
                "Bottom Bar -> Trans -> FAB (+) -> Add Transaction -> Top Bar 'Journal'",
                "HDFC Bank and Expense/Tax categories exist.",
                "Example split: Food DR 100.00 | GST Input DR 18.00 | HDFC Bank CR 118.00\n"
                "Rounding test: 3-decimal leg inputs checked against displayed total & saved DB values",
                "1. Open Multi-Leg Journal Entry screen.\n"
                "2. Add balanced legs: Food DR 100, GST DR 18, HDFC Bank CR 118.\n"
                "3. Test sub-cent / 3-decimal amounts to confirm balance check, UI display, and persistence all use per-leg rounded amounts.\n"
                "4. Save and inspect entry in Transaction Detail.\n"
                "5. Void/delete a multi-leg journal and verify no unrelated P2P receivable principal is modified.",
                "Balanced multi-leg journal saves atomically with exact per-leg rounded debit/credit parity (SUM(DR) == SUM(CR)). Voiding or deleting reverses only its own ledger effect and never mutates P2P receivable principal.",
                "High",
            ),
            (
                "TC-04-12", "Section 4", "Top-Bar Search, Voided Filter & No Default Category on FAB Rule",
                "Bottom Bar -> Trans (top bar Search & Voided filter) | Rules -> FAB (+)",
                "At least 1 active and 1 voided transaction exist.",
                "Checks: (a) Search bar lives on top bar of Trans | (b) Voided transactions viewable in Ledger | (c) FAB -> New Rule starts with NO default category selected",
                "1. Open 'Trans' tab, tap the top-bar Search icon to expand the search field, and search by title/reference/notes (note: FTS4 does NOT index category names).\n"
                "2. Test 'Account: All Accounts' filter chip, Due-Reminders / Sandbox banners when applicable, and 'Load more transactions' pagination if > 1 page exists.\n"
                "3. Open Ledger filter/view to display Voided transactions and confirm voided entries (and reversals) are clearly labeled.\n"
                "4. Open Allocation Rules -> tap FAB (+) -> 'New Rule' and confirm Category field starts unselected (no default category pre-selected).",
                "Top-bar search expands cleanly and filters title/reference/notes with debounced updates. Voided transactions are inspectable directly from Ledger. New Rule FAB opens without pre-selecting any default category.",
                "Medium",
            ),
            (
                "TC-04-13", "Section 4", "Recurring Credit-Card Transfer Edit & Bulk Select-All Voided Handling",
                "Trans -> Recurring -> Edit | Trans -> Multi-Select -> Select All",
                "A recurring transfer rule sourced from a Credit Card exists; active and voided transactions exist.",
                "Recurring Rule: Source = SBI Card, Type = Transfer, Destination = Bank/Wallet\n"
                "Bulk Selection: Select All includes visible voided rows (bulk void skips already-voided safely)",
                "1. Open 'Recurring Transactions' and edit a Transfer rule whose source account is a Credit Card.\n"
                "2. Tap the 'Source Account' selector and confirm the Credit Card appears in the list alongside asset accounts.\n"
                "3. Save the rule unchanged and verify it preserves the Credit Card source.\n"
                "4. On 'Trans', switch to the Voided filter, enable multi-select, and tap 'Select All'. Confirm visible voided rows are selected.\n"
                "5. Trigger bulk Void (skips already-voided safely) or bulk Delete (runs debt-aware deletion without double-reversing split principal).",
                "Credit Card appears and remains selectable in Transfer mode on recurring edits. Select All includes visible voided rows, and bulk Void/Delete preserve protected-journal and debt-reversal invariants.",
                "High",
            ),
            (
                "TC-04-14", "Section 4", "Multi-Leg Journal Edit Routing & Validation Guards",
                "Trans -> FAB (+) -> Add Transaction -> Top Bar 'Journal' | Transaction Detail -> Edit",
                "Multiple accounts exist; ability to create both balanced and unbalanced multi-leg entries.",
                "Balanced 3-leg: Debit Expense A 600 + Debit Expense B 400 = Credit HDFC Bank 1000\n"
                "Unbalanced attempt: Debit 600 + Debit 300 != Credit 1000 (Save blocked)\n"
                "Recurring amount guard: NaN / Infinity / 0 / negative rejected (isFinite() check)",
                "1. Open Multi-Leg Journal Entry and enter an unbalanced 3-leg entry -> verify Save is blocked with imbalance hint.\n"
                "2. Balance legs to 1000 and save -> open from 'Trans' -> 'Transaction Detail' -> tap 'Edit'.\n"
                "3. Verify edit routes back to Multi-Leg Journal Entry with all 3 legs intact, updates cleanly, and preserves double-entry parity.\n"
                "4. On 'Create Recurring Rule' (or 'Edit Recurring Rule'), try entering invalid/non-positive/overflow values -> verify Save rejects non-finite or <= 0 amounts cleanly.\n"
                "5. Open a credit-side 3-leg journal touching a loan account -> verify Edit does NOT misroute to the EMI repayment editor or Top-Up tab.\n"
                "6. Open a voided, reversal, or asset-linked journal in Multi-Leg Journal Entry -> verify read-only edit-blocked banner disables Save.",
                "Unbalanced entries cannot save. Multi-leg edits round-trip with all legs preserved. Non-finite/invalid recurring amounts are rejected. Multi-leg loan journals keep their exact leg structure.",
                "High",
            ),
            (
                "TC-04-15", "Section 4", "Recurring Rule Edit Credit-Card Destination Prefill",
                "Settings -> 'Scheduled Transactions & Rules' -> Create / Edit Recurring Rule",
                "A Credit Card account (e.g. 'HDFC Regalia') and a Bank account exist.",
                "Rule type: Transfer | Source: HDFC Bank | Destination: HDFC Regalia (Credit Card)\n"
                "Expected on reopen Edit: selectedToAccount retains HDFC Regalia (NOT destination ID 0)",
                "1. Create a recurring Transfer rule whose destination is a Credit Card ('HDFC Regalia').\n"
                "2. Save and reopen the rule in Edit mode.\n"
                "3. Verify the destination picker retains 'HDFC Regalia' (searches creditCardAccounts alongside expense/asset destinations).\n"
                "4. Save unchanged and confirm destination account ID remains the Credit Card (never 0).",
                "Credit-card destinations prefill and persist accurately across recurring rule edit cycles.",
                "High",
            ),
            (
                "TC-04-16", "Section 4", "Multi-Leg Journal 'Advance / Estimated Tax' Exemption & Protected Filter",
                "Bottom Bar -> Trans -> FAB (+) -> Add Transaction -> Top Bar 'Journal'",
                "An 'Advance / Estimated Tax' account and a formal loan / protected debt account exist.",
                "Exempt tax account names: 'Advance / Estimated Tax' | 'advance tax'\n"
                "Create mode uiState.accounts: excludes non-exempt protected principal accounts",
                "1. Open Multi-Leg Journal Entry in create mode.\n"
                "2. Open the account picker and confirm 'Advance / Estimated Tax' (or 'advance tax') IS selectable and NOT flagged as protected debt principal.\n"
                "3. Confirm non-exempt protected debt principal accounts are excluded from create-mode uiState.accounts.\n"
                "4. Post a balanced entry using the tax account leg and confirm clean save.",
                "Tax-account exemption includes 'Advance / Estimated Tax' without weakening protection on real debt principal accounts.",
                "High",
            ),
        ],
    ),
    (
        "SECTION 5: LOANS, CREDIT CARDS & P2P LENDING / BORROWING",
        "Section 5",
        [
            (
                "TC-05-01", "Section 5", "Create Formal Bank Loan (Reducing vs Flat)",
                "Bottom Bar -> Wealth -> 'Debts' tab -> FAB (+) -> '+ Bank Loan'",
                "HDFC Bank exists.",
                "Step 1 buttons: I Lent | I Borrowed | Bank Loan\n"
                "Bank / Institution Name: Car Loan | Step 3 Origination: New (Updates Bank) | Existing (Opening)\n"
                "Pre-existing (Opening) Loan example: Home Loan | Remaining Balance Today: 2500000 | Rate (% p.a.): 8.5 | Remaining Months: 180 | Due Day: 5 (no bank inflow posted)\n"
                "Principal: 500000 | Rate (% p.a.): 9.5 | Tenure chips: 1 Yr–20 Yrs (60 mo) | Due Day of Month\n"
                "Method chips: Reducing Balance | Flat Rate (shows 'Effective Reducing APR: ~X.XX% p.a.')\n"
                "EMI override: editable 'Monthly EMI (₹)' + 'Use Auto' | Optional 'COLLATERAL / SECURITY' switch\n"
                "DEPOSITED TO (DESTINATION ACCOUNT): HDFC Bank",
                "1. Open 'Wealth' -> 'Debts' -> FAB (+) -> '+ Bank Loan' (opens 'Record Bank Loan' directly).\n"
                "2. Verify Step 1 choices, select 'Bank Loan', enter 'Bank / Institution Name' = Car Loan.\n"
                "3. Test 'New (Updates Bank)' vs 'Existing (Opening)' ('Remaining Balance Today' & 'Remaining Months') and 'Reducing Balance' vs 'Flat Rate' (check Effective Reducing APR).\n"
                "4. Test tenure chips, 'Due Day of Month', manual EMI override + 'Use Auto', and optional 'COLLATERAL / SECURITY'.\n"
                "5. Pick 'DEPOSITED TO (DESTINATION ACCOUNT)' = HDFC Bank and tap 'Save Loan Setup'.\n"
                "6. Async prefill guard: when editing a loan, verify the name field stays non-editable and Save is disabled until async prefill finishes.",
                "Car Loan saves with accurate 'REMAINING LIABILITY', 'Monthly EMI', 'Repaid', and 'Interest' figures on Loan Detail (2 tabs: 'Repayments (N)' and 'Loan & Collateral', plus 'View Collateral Asset', 'Est. Remaining EMIs', 'Owner Net Equity', and 'EMI Due' chip). Flat Rate shows accurate effective APR. Async prefill prevents saving/editing stale loan name prematurely.",
                "High",
            ),
            (
                "TC-05-02", "Section 5", "Bank Loan EMI Split, Prepay & Top-Up",
                "Wealth -> 'Debts' -> Tap 'Car Loan' -> 'Record EMI / Principal'",
                "Car Loan exists (TC-05-01); HDFC Bank has sufficient funds.",
                "Tabs (3): Pay EMI | Prepay | Top-Up\n"
                "Buttons: Save Pay EMI | Save Prepay | Save Top-Up\n"
                "Pay From Bank: HDFC Bank | Amount (₹) (principal)\n"
                "Pay EMI/Prepay: Interest Expense Category (Optional) | Over-repayment capped at remaining balance\n"
                "Prepay extras: 'Remaining: <amount>' | Accrued Interest (₹) - Optional | Foreclosure / Prepayment Charges (₹) - Optional | 'Full Foreclosure' chip | 'Total Cash Outflow' (Prepay only when interest>0 or charges>0)\n"
                "Top-Up: uncapped (adds to principal)",
                "1. Open Car Loan detail -> 'Record EMI / Principal' -> 'Loan Transaction'.\n"
                "2. Select 'Pay From Bank' = HDFC Bank.\n"
                "3. On 'Pay EMI': verify principal & interest prefill from calculated EMI split (interest = 0 for 0% loans); try entering > remaining balance (capped); optionally choose 'Interest Expense Category (Optional)'.\n"
                "4. Switch to 'Prepay': verify 'Remaining: <amount>', tap 'Full Foreclosure' (one-way fill), enter Accrued Interest / Foreclosure Charges, and confirm 'Total Cash Outflow' card appears ONLY here when interest/charges > 0.\n"
                "5. Switch to 'Top-Up' and verify no remaining-balance cap applies.\n"
                "6. Return to 'Pay EMI', restore intended EMI split, and tap 'Save Pay EMI'.\n"
                "7. Open the saved EMI from Ledger -> tap Edit -> confirm LoanTransactionRoute preserves journalId, loads existing payment fields, and updates in place without creating a second repayment.\n"
                "8. On Loan Detail, confirm foreclosure entries display 'Fee:' and include foreclosure fees in total cash outflow (post SmartEmiRepaymentSheet removal).",
                "EMI reduces 'REMAINING LIABILITY' (capped at remaining), posts interest to chosen category (or default if blank), and reduces HDFC Bank by total cash paid. 'Top-Up' allows increasing principal without repayment cap. Editing an existing EMI updates that journal instead of duplicating it. Foreclosure fee shows clearly and counts toward cash outflow.",
                "High",
            ),
            (
                "TC-05-03", "Section 5", "Credit Card Utilization & Bill Payment",
                "Bottom Bar -> Accounts -> Credit Cards -> 'HDFC Regalia'",
                "HDFC Regalia exists with ₹15,000 due; HDFC Bank exists.",
                "Expense: ₹5,000 on HDFC Regalia (via Trans -> FAB -> - Expense)\nBill Payment: ₹15,000 Transfer from HDFC Bank -> HDFC Regalia",
                "1. Open 'Trans' -> FAB -> '- Expense' and record ₹5,000 on Payment Account = HDFC Regalia.\n"
                "2. Open 'Accounts' and verify HDFC Regalia utilization and balance due increase.\n"
                "3. Transfer ₹15,000 from HDFC Bank to HDFC Regalia.\n"
                "4. Re-check both balances and utilization bar.",
                "Expense increases card liability and spend KPIs; bill payment lowers both HDFC Bank and card balance due without double-counting as an expense.",
                "High",
            ),
            (
                "TC-05-04", "Section 5", "P2P Lending & Borrowing (Auto-Netting)",
                "Trans -> FAB ('Add Transaction') -> 'Loans & Assets' -> 'Friend / Personal IOU' (4-tab Lend | Receive | Borrow | Pay Back)",
                "HDFC Bank exists.",
                "Tabs (4): Lend | Receive | Borrow | Pay Back\n"
                "First contact: tap Person/Counterparty selector -> 'Add New Person' (opens CreateDebtLoanScreen)\n"
                "Entry 1 (Lend): Amit | 5000 | Pay From Account: HDFC Bank | Due Date (Optional): +30 days\n"
                "Entry 2 (Borrow): Amit | 2000 | Deposit To Account: HDFC Bank | Due Date (Optional) visible on Lend/Borrow only\n"
                "Check: Live 'Net: ... -> After: ...' preview & over-settlement warning",
                "1. Open 'Trans' -> FAB ('Add Transaction') -> 'Loans & Assets' -> 'Friend / Personal IOU'.\n"
                "2. Tap 'Person / Counterparty' -> 'Add New Person' -> create 'Amit' (also verify Duplicate Contact banner and 'Browse All (N)' searchable sheet in CreateDebtLoanScreen, and 'Personal IOU & Debt Guide' info sheet).\n"
                "3. Verify 4 tabs ('Lend', 'Receive', 'Borrow', 'Pay Back') scroll cleanly with no ellipsis.\n"
                "4. Enter 5000, 'Pay From Account' = HDFC Bank, optional 'Due Date (Optional)' = +30 days (verify clear 'X' button), and tap 'Save Lend'.\n"
                "5. Re-open -> 'Borrow' tab -> pick existing 'Amit', enter 2000, 'Deposit To Account' = HDFC Bank, check 'Net -> After' preview -> tap 'Save Borrow'.\n"
                "6. Briefly check 'Receive' with 4000 to verify over-settlement balance-flip warning (do not save).\n"
                "7. Check Accounts list for Amit's P2P account naming: confirm short prefix ('Lent: Amit' / 'Owe: Amit', NOT 'Receivable:' / 'Payable:') and verify renaming the P2P account is enabled.",
                "Both entries auto-net under the single 'Amit' contact (net receivable = ₹3,000) using short P2P account names ('Lent:' / 'Owe:'). P2P account name edit is enabled. 'Due Date (Optional)' renders only on 'Lend'/'Borrow'. Over-settlement warns before flipping balance direction.",
                "Medium",
            ),
            (
                "TC-05-05", "Section 5", "P2P Top-Up, Extend Date, Write-Off & Recovery",
                "Wealth -> 'Debts' -> 'Personal IOUs (N)' -> Tap 'Amit' (PersonDebtDetailScreen)",
                "Amit P2P record exists with positive receivable (TC-05-04). To test 'Extend Date' / inline 'Write Off', due date MUST be overdue (< today).",
                "Period chips: Month | All Time\n"
                "Overdue-only inline buttons: 'Extend Date' (+7 Days | +15 Days | +30 Days | Pick Custom Date) | 'Write Off Bad Debt'\n"
                "Overflow menu: Share Statement | Lend More / Borrow More | Write Off Bad Debt (lent + active) | Recover Bad Debt (lent + settled) | Reopen (settled) | Edit Loan\n"
                "Bottom sheets: 'Receive Repayment' -> 'Confirm Repayment Transaction' | 'Write Off Bad Debt?' -> 'Write Off' | 'Recover Bad Debt' -> 'Record Recovery'",
                "1. Open 'Wealth' -> 'Debts' -> toggle 'Personal IOUs (N)' -> tap 'Amit' and toggle 'Month' / 'All Time'.\n"
                "2. Confirm 'Extend Date' is HIDDEN while due date is +30 days in future; set due date to past -> confirm 'Extend Date' and inline 'Write Off Bad Debt' appear.\n"
                "3. Test 'Extend Date' chips (+7/+15/+30 Days, Pick Custom Date).\n"
                "4. Tap 'Receive Payment' -> verify in-place 'Receive Repayment' sheet opens (test quick % chips 25%, 50%, 75%, 'Full Payoff' -> 'Confirm Full Payoff' / 'Settle Balance', or partial ₹1,000 into HDFC Bank -> 'Confirm Repayment Transaction').\n"
                "5. Open 3-dot overflow -> 'Share Statement', 'Lend More' / 'Borrow Again', 'Write Off Bad Debt' -> confirm 'Write Off' -> reopen overflow -> 'Recover Bad Debt' -> enter 500 into HDFC Bank -> 'Record Recovery' (also check 'Reopen' on settled contact and 'Settled (N)' toggle + UpcomingObligationsBanner on Debts tab).\n"
                "6. Verify PersonDebtDetail KPIs exclude internal reinstatement debit across the FULL selected period (not just the 100-entry UI slice) while preserving recovery history and keeping genuine lending+repayment outflows/inflows separate.",
                "Inline 'Extend Date' & 'Write Off' respect isOverdue visibility. Write-off settles receivable cleanly; recovery posts a balanced 4-leg entry through Amit's receivable account so it appears in history without inflating outflow totals.",
                "Medium",
            ),
            (
                "TC-05-06", "Section 5", "Credit Card Quick Pay Bill Flow",
                "Accounts -> Credit Cards header 'Pay Bill' (or card 3-dot -> 'Pay Bill')",
                "HDFC Regalia exists with balance due > 0; HDFC Bank exists. (Optionally test with 2 credit cards.)",
                "Header 'Pay Bill': prefills card + due ONLY when creditCardAccounts.size == 1 (blank if 2+)\n"
                "Card 3-dot 'Pay Bill': ALWAYS prefills card + due\n"
                "Cash & Banks 3-dot: must NOT show 'Pay Bill'\n"
                "Note: Credit Cards section header is static (NOT collapsible)",
                "1. Open 'Accounts' tab and scroll to 'Credit Cards'.\n"
                "2. Tap card 3-dot menu on HDFC Regalia -> 'Pay Bill' and confirm destination + due amount prefill.\n"
                "3. Go back and test section header 'Pay Bill' (1 card = prefilled; 2+ cards = blank Transfer screen).\n"
                "4. Verify Cash & Banks 3-dot menus do NOT contain 'Pay Bill'.\n"
                "5. Open HDFC Regalia's Account Detail screen and tap its 3-dot overflow menu; confirm 'Transfer from Card' (outgoing cash advance transfer) is available alongside 'Pay Card Bill'.",
                "Card 3-dot always prefills HDFC Regalia and due amount; Account Detail overflow menu shows 'Transfer from Card' alongside 'Pay Card Bill'; header 'Pay Bill' prefills only for single card; Cash & Banks omit 'Pay Bill'.",
                "High",
            ),
            (
                "TC-05-07", "Section 5", "Single-Source Asset + Loan Routing & Independent Lender Naming",
                "Wealth -> 'Assets' -> FAB (+) ('Capitalize Physical Asset') | Debts -> FAB (+) ('Bank Loan')",
                "HDFC Bank exists.",
                "Modes: Full Cash | Full Loan | Down Payment + Loan (Split) | Pre-Owned (Opening Balance)\n"
                "Example: Honda City | Cost: 1200000 | Down Payment: 200000 (HDFC Bank) | Financed: 1000000 | Lender: Apex Bank | Rate: 9.0% | Tenure: 60 mo\n"
                "Naming: 'Loan: Apex Bank - Honda City', second loan from same lender: 'Loan: Apex Bank - Honda City (2)'\n"
                "Direct-to-seller check: NO fake bank loan disbursement entry",
                "1. In 'Capitalize Physical Asset', select '100% Loan / Debt' -> verify lender name (or existing loan) is REQUIRED before Save enables.\n"
                "2. Tap the inline 'Switch to Split (Down Payment + Loan)' banner -> enter down payment + financed amount + bank/lender -> save.\n"
                "3. Verify direct-to-seller accounting: asset capitalized and loan liability created with NO inflated bank inflow/outflow disbursement.\n"
                "4. Create a second loan-financed asset with the same lender -> verify independent loan account with '(2)' suffix.\n"
                "5. Switch to 'Pre-Owned / Opening Balance' after typing values in another mode -> confirm stale values do not carry over.\n"
                "6. Tap Edit on the asset/loan and confirm routing goes cleanly to the single source of truth without creating duplicate legs.",
                "Asset + loan creation has zero cyclic deadlock. Lender validation works in both Full Loan and Split modes. Multiple loans per lender stay independent. Direct-to-seller financing avoids fake bank cashflow inflation. Pre-owned clears stale mode inputs.",
                "High",
            ),
            (
                "TC-05-08", "Section 5", "Formal Loan Top-Up Edit vs Multi-Leg Manual Journal Routing",
                "Wealth -> Debts -> Formal Loan -> Transaction Detail -> Edit",
                "A formal bank loan exists with: (a) a recorded Loan Top-Up, and (b) a 3-leg manual journal that credits the loan account (e.g., Bank DEBIT + Fee DEBIT = Loan CREDIT).",
                "Tagged Top-Up: Bank DEBIT 20000 / Loan CREDIT 20000 (posting_tag = LOAN_TOP_UP)\n"
                "Manual 3-Leg Journal: Bank DEBIT 9500 + Fee DEBIT 500 / Loan CREDIT 10000 (untagged)",
                "1. Open the recorded 'Loan Top-Up' journal and tap 'Edit'. Confirm it opens directly on the 'Top-Up' tab with prefilled amount and bank account.\n"
                "2. Update the top-up amount (e.g., 20000 -> 25000) and save. Confirm loan principal increases by +5000 and legs keep DEBIT Bank / CREDIT Loan direction.\n"
                "3. Open the 3-leg manual journal that credits the loan account (no LOAN_TOP_UP tag) and tap 'Edit'.\n"
                "4. Confirm it does NOT open the Top-Up editor or overwrite the 3 legs into a 2-leg Bank -> Loan journal.",
                "Tagged and legacy 2-leg 'Loan Top-Up' journals edit safely on the Top-Up tab and adjust principal by the delta. Multi-leg untagged journals touching a loan account are never misrouted into Top-Up edit or overwritten.",
                "High",
            ),
            (
                "TC-05-09", "Section 5", "Formal Loan 'Buying an Asset (Direct to Seller)' Handoff",
                "Wealth -> 'Debts' -> FAB (+) -> '+ Bank Loan' -> 'Buying an Asset (Direct to Seller)' -> 'Continue to Asset Screen'",
                "On Wealth -> Debts tab.",
                "Toggle: 'BUYING AN ASSET (DIRECT TO SELLER)' ON\n"
                "CTA button: 'Continue to Asset Screen'\n"
                "Handoff example: Honda City | Cost: 1200000 | Down Payment: 200000 (HDFC Bank) | Financed: 1000000 | Lender: Apex Bank | Rate: 9.0% | Tenure: 60 mo\n"
                "Destination: AddCapitalizedAssetScreen ('Asset Category' visible, zero fake bank disbursement)",
                "1. Open 'Wealth' -> 'Debts' -> tap FAB ('Add Debt / Loan') -> '+ Bank Loan' (opens 'Record Bank Loan' directly).\n"
                "2. Scroll to 'BUYING AN ASSET (DIRECT TO SELLER)' and toggle it ON.\n"
                "3. Verify the explanatory card appears stating asset-purchase loans are created on the Asset screen to stay in sync without fake bank transactions.\n"
                "4. Tap 'Continue to Asset Screen'.\n"
                "5. Verify navigation lands cleanly on AddCapitalizedAssetScreen ('Asset Category' visible) with no duplicate/circular loan creation.",
                "Handoff navigates seamlessly to AddCapitalizedAssetScreen without circular deadlock or fake bank cashflow entry. Ledger remains balanced.",
                "High",
            ),
            (
                "TC-05-10", "Section 5", "Loan Repayment Edit Mode, Validation Limit & Archived Categories",
                "Wealth -> 'Debts' -> Loan Detail -> Repayment Transaction -> Edit",
                "Two active formal loans exist; a repayment with interest & foreclosure charges exists; archive the interest expense category after recording.",
                "Edit tabs (repayment): 'Pay EMI' | 'Prepay' (Top-Up hidden/disabled during repayment edit)\n"
                "Edit tabs (top-up): locked to 'Top-Up' only\n"
                "Principal validation: includes original journal principal when keeping the same loan",
                "1. Record an EMI repayment with interest + foreclosure charges, then archive the interest expense category.\n"
                "2. Open the repayment from Loan Detail -> tap 'Edit'.\n"
                "3. Verify edit opens with ALL fields prefilled (including interest, foreclosure charges, and archived interest category remaining visible) and 'Top-Up' tab hidden.\n"
                "4. Verify 'Loan Account (Locked)' is read-only in edit mode (switching a repayment to a different loan is not allowed in UI) and principal validation allows up to (current balance + original edited principal).\n"
                "5. Update principal/interest and save -> verify the loan's status and balance re-sync accurately.\n"
                "6. Verify archived categories stay excluded when creating a brand-new repayment.",
                "Prefill resolves completely without overwriting user edits. Loan Account stays locked in edit mode. Original principal is credited back during edit validation. Archived expense legs remain visible on edit only.",
                "High",
            ),
            (
                "TC-05-11", "Section 5", "Bad Debt Recovery Accounting & Income-Only Fallback",
                "Wealth -> 'Debts' -> Person Debt Detail (after Write-Off + Recovery)",
                "A personal receivable is marked DEFAULTED/written off; an Income category 'Bad Debt Recovery' exists; also create a Bank account named 'Bad Debt Recovery Reserve' for negative test.",
                "Tagged recovery posting: posting_tag = BAD_DEBT_RECOVERY\n"
                "Negative test: untagged CREDIT to Bank/Asset account named 'Bad Debt Recovery Reserve'\n"
                "Expected: ONLY tagged postings OR untagged INCOME-type accounts count as recovery",
                "1. Write off a personal receivable and record a recovery against it (creating a BAD_DEBT_RECOVERY tagged leg + reinstatement debit).\n"
                "2. Open Person Debt Detail and verify recovery cash-flow totals and remaining balance match accurately.\n"
                "3. Rename the 'Bad Debt Recovery' income category and verify historical totals do NOT change.\n"
                "4. Also verify legacy untagged write-offs/recoveries remain recognized after category rename via description fallback ('bad debt write-off:' / 'bad debt recovery:').\n"
                "5. Post an untagged transfer/credit touching a Bank account named 'Bad Debt Recovery Reserve'.\n"
                "6. On Person Debt Detail, verify 'Load More Transactions' pagination and inline max-recoverable validation error when entering > unrecovered write-off amount.",
                "Tagged BAD_DEBT_RECOVERY postings and legacy description-matched entries remain authoritative after category renames. Legacy untagged fallback strictly requires AccountType.INCOME. Pagination and max-recoverable inline validation work accurately.",
                "High",
            ),
            (
                "TC-05-12", "Section 5", "Loan autoPrefilledEmi Clear on Calculator & Full Foreclosure",
                "Wealth -> 'Debts' -> Formal Loan -> 'Record EMI / Principal'",
                "Active formal loan with scheduled EMI exists.",
                "Manual principal replacement triggers: (a) Calculator result | (b) 'Full Foreclosure' chip\n"
                "Expected: autoPrefilledEmi clears so later state updates never overwrite manual/foreclosure value",
                "1. Open 'LoanTransactionScreen' and confirm principal auto-prefills from EMI.\n"
                "2. Replace principal using the inline Calculator result; switch tabs/state and verify the manual amount is NOT overwritten.\n"
                "3. Re-enter and tap the 'Full Foreclosure' chip; verify autoPrefilledEmi clears and the full foreclosure balance persists cleanly.",
                "autoPrefilledEmi stays set only while principal remains the automatic EMI prefill; calculator result and 'Full Foreclosure' both clear it cleanly.",
                "Medium",
            ),
        ],
    ),
    (
        "SECTION 6: PHYSICAL ASSETS, DEPRECIATION, REPAIRS & LIQUIDATION",
        "Section 6",
        [
            (
                "TC-06-01", "Section 6", "Capitalize Physical Asset (Gold + Frictional Costs)",
                "Bottom Bar -> Wealth -> 'Assets' tab -> FAB (+) ('Capitalize Physical Asset')",
                "HDFC Bank exists with sufficient funds.",
                "AssetCategory chips (5): ELECTRONICS | VEHICLE | GOLD | REAL ESTATE | OTHER\n"
                "GOLD auto-defaults: Unit = Grams | Purity = 24K (auto-expands qty section)\n"
                "Frictional Costs: single field 'Frictional Costs: GST / Registration / Delivery (₹) (Optional)'\n"
                "Financing chips (3): 100% Cash / Bank | 100% Loan / Debt | Down Payment + Loan\n"
                "Pre-Owned / Opening Balance toggle | Validation check: blank name/category/cost<=0/split mismatch",
                "1. Open 'Wealth' -> 'Assets' -> tap FAB (+) -> 'Capitalize Physical Asset'.\n"
                "2. Tap Save with blank fields to verify inline validation error message (not silently disabled).\n"
                "3. Pick 'GOLD' -> verify auto-defaults ('Grams', '24K') in '+ Add Quantity, Unit & Purity' section; inspect 'Purchase Date' picker and 'Include in Net Worth' switch. Enter 'Gold Chain', Cost 70000, Qty 10, 'Frictional Costs' = 5000.\n"
                "4. Verify all 3 financing chips; choose '100% Cash / Bank' -> HDFC Bank (also inspect 'Pre-Owned / Opening Balance' toggle).\n"
                "5. Save and inspect Gold Chain card.",
                "Gold Chain displays 'Purchase Cost:' (non-depreciating cards use 'Purchase Cost:', depreciating use 'Cost:') and 'Bullion / Gold' / 'Capital Asset' badge. Frictional costs book separately (The Gold Rule); HDFC Bank drops by total outflow.",
                "High",
            ),
            (
                "TC-06-02", "Section 6", "Asset Depreciation Methods & Posting",
                "Wealth -> 'Assets' -> FAB (+) -> 'Capitalize Physical Asset' -> Depreciation section",
                "On Wealth -> Assets tab.",
                "Methods (4): Straight Line (SLM) | Sinking Fund (SIP Hedge) (shows 'Expected SIP Return Rate (% p.a.)') | Reducing Balance | Annuity Method (TCO) (shows 'Capital Opportunity Rate (% p.a.)')\n"
                "Default Years: 3 | Lifespan chips: 6 Mos | 1 Yr | 2 Yrs | 3 Yrs | 5 Yrs | 7 Yrs | 10 Yrs | 15 Yrs | 20 Yrs\n"
                "Salvage / Scrap Value (₹) (Optional): 8000 | Laptop: 80000, 4 Yrs",
                "1. Open 'Capitalize Physical Asset'.\n"
                "2. Enter 'ELECTRONICS', 'Laptop', Cost = 80000.\n"
                "3. Verify default Years = 3 and inspect all 4 method chips (no 'WDV' label) + lifespan chips (6 Mos–20 Yrs).\n"
                "4. Tap 'Sinking Fund (SIP Hedge)' and 'Annuity Method (TCO)' to confirm conditional rate inputs appear.\n"
                "5. Set 'Straight Line (SLM)', 'Salvage / Scrap Value (₹) (Optional)' = 8000, Years = 4, and save.\n"
                "6. Open Laptop -> 'Depreciation' tab.",
                "Asset saves using Years/Months and Salvage Value. Depreciation schedule matches exact selected method.",
                "Medium",
            ),
            (
                "TC-06-03", "Section 6", "Asset Repair & Service + Market Rate Update",
                "Wealth -> 'Assets' -> Laptop card 'Service' | Gold Chain card -> 'AssetHistoryScreen' -> 'Update Rate'",
                "Laptop and Gold Chain assets exist.",
                "Service prefill: Linked Asset = Laptop | Description = 'Repairs & Maintenance: Laptop' | Category & Account MUST start BLANK\n"
                "Repair Amount: 2500 | Category: Repairs & Maintenance | Account: HDFC Bank\n"
                "Gold Chain rate: 'Update Rate' -> 'Update Market Rate' sheet -> 'Rate per <Unit>' (e.g. 'Rate per Grams' / 'Rate per Units') -> 'Save Rate'",
                "1. On 'Wealth' -> 'Assets', tap 'Service' on Laptop card.\n"
                "2. Verify Add Transaction opens on Expense tab with Linked Asset & Description prefilled, while BOTH Expense Category and Payment Account are BLANK.\n"
                "3. Select Category + HDFC Bank, enter 2500, and tap 'Save Expense'.\n"
                "4. Open Gold Chain card -> tap 'Update Rate' -> enter new rate -> 'Save Rate'.\n"
                "5. Open Laptop -> 'Repairs (N)' tab.",
                "No unexpected default category/account selected on Service. Repair appears under Laptop's 'Repairs (N)' tab without inflating purchase cost. Gold Chain market value updates immediately.",
                "Medium",
            ),
            (
                "TC-06-04", "Section 6", "Liquidate Physical Asset (Sell, Scrap, Donate)",
                "Wealth -> 'Assets' -> Laptop card -> 'Liquidate'",
                "Laptop asset exists (e.g., NBV ₹64,000).",
                "Disposal Type chips (3): Sold / Sold to Buyer | Scrapped / Written Off | Donated\n"
                "Gross Sale Price (₹): 55000 | Commission / Selling Fees (₹) (Optional): 0 (SOLD only — hidden on Scrapped/Donated)\n"
                "Deposit Net Proceeds To: HDFC Bank | Disposal Notes (Optional): Sold to colleague\n"
                "Confirm button: 'Confirm Sale' (Sold) | 'Confirm Disposal' (Scrapped/Donated)",
                "1. Tap 'Liquidate' on Laptop card.\n"
                "2. Check all 3 'Disposal Type' chips and 'Commission / Selling Fees (₹) (Optional)'.\n"
                "3. Select 'Sold / Sold to Buyer', Gross = 55000, HDFC Bank, note, and tap 'Confirm Sale' -> confirm dialog.\n"
                "4. Verify Ledger entry and tap disposed Laptop card to open 'AssetHistoryScreen'.",
                "HDFC Bank increases by net proceeds; disposal loss posts to 'Loss on Asset Disposal' with rounded balanced legs. Disposed asset opens 'AssetHistoryScreen', where legacy unexecuted depreciation schedules show a 'Stopped' badge with Approve disabled.",
                "Medium",
            ),
            (
                "TC-06-05", "Section 6", "Depreciation Reserve Force-Funding & Error Warning",
                "Wealth -> 'Assets' -> Capitalize Asset ('Replacement Sinking Fund' ON) -> AssetHistoryScreen -> 'Approve' / 'Post All Due Periods (N)'",
                "Depreciating asset linked to a Target Replacement Envelope; test with BOTH sufficient and insufficient 'Free Buffer'.",
                "Toggle: 'Replacement Sinking Fund' ON | 'Target Replacement Envelope' selected\n"
                "Actions: 'Approve' (single period) | 'Post All Due Periods (N)' (batch)\n"
                "Cases: Free Buffer >= reserve (transfers cleanly) | Free Buffer < reserve (force-funds reserve with enforcePoolLimit = false)",
                "1. Create/edit a depreciating asset with 'Replacement Sinking Fund' ON and pick a 'Target Replacement Envelope'.\n"
                "2. Ensure 'Free Buffer' < due reserve amount; open 'AssetHistoryScreen' -> 'Depreciation' tab.\n"
                "3. Tap 'Approve' -> verify snackbar reads 'Depreciation posted for <Asset Name>.', schedule is marked executed, AND the linked reserve envelope is credited with the depreciation amount (enforcePoolLimit = false).\n"
                "4. Double-tap guard check: verify repeated taps cannot double-post the same period.\n"
                "5. Repeat with sufficient 'Free Buffer' to verify envelope reserve transfer succeeds identically.",
                "Non-cash depreciation posts atomically and force-funds the linked reserve envelope even when Free Buffer < due amount (enforcePoolLimit = false). If an unexpected reserve error occurs, depreciation still commits with warning 'Sinking-fund reserve transfer failed (...)'.",
                "High",
            ),
            (
                "TC-06-06", "Section 6", "Capitalize Asset: 100% Loan (New & Existing)",
                "Wealth -> 'Assets' -> FAB (+) -> 'Capitalize Physical Asset' -> '100% Loan / Debt'",
                "At least one existing formal loan exists for the Existing Loan picker test.",
                "New loan terms: 'Interest Rate (%)', 'Tenure (Months)', 'EMI Due Day (1-31)', 'EMI Amount (Opt.)'\n"
                "Validation: invalid/negative/non-finite terms rejected for NEW loan; hidden terms must NOT block EXISTING loan\n"
                "Tag check: ASSET_FINANCED_LOAN_PRINCIPAL applied ONLY when an existing DebtLoanEntity is updated",
                "1. Open 'Capitalize Physical Asset', choose '100% Loan / Debt' -> New Loan.\n"
                "2. Enter invalid values in 'Interest Rate (%)' (e.g. -5), 'Tenure (Months)' (0), or 'EMI Due Day (1-31)' (32), then tap 'Capitalize Physical Asset' -> verify button stays enabled and shows inline validation error message above the button (and check 'Optional loan details (for EMI schedule)').\n"
                "3. Fix to valid terms and save -> verify asset + new loan created cleanly.\n"
                "4. Start a second '100% Loan / Debt' purchase, switch to an existing loan (after typing invalid hidden new-loan values earlier) -> verify hidden terms do NOT block Save.\n"
                "5. Confirm existing loan principal increases by the financed amount and the journal credit leg carries tag ASSET_FINANCED_LOAN_PRINCIPAL.",
                "New-loan validation blocks bad numeric terms. Existing-loan mode ignores hidden new-loan fields. ASSET_FINANCED_LOAN_PRINCIPAL is written only when a DebtLoanEntity principal update succeeds.",
                "High",
            ),
            (
                "TC-06-07", "Section 6", "Capitalize Asset: Split Down Payment + Loan & Same-Lender Naming",
                "Wealth -> 'Assets' -> FAB (+) -> 'Capitalize Physical Asset' -> 'Down Payment + Loan'",
                "HDFC Bank exists with sufficient funds for the down payment.",
                "Asset 1: Sedan | Cost 1000000 | Down Payment 200000 (HDFC Bank) | Financed 800000 | Lender: Apex Bank\n"
                "Asset 2: Bike | Same Lender: Apex Bank | Expected loan account suffix '(2)' if base name collides",
                "1. Choose 'Down Payment + Loan' (or tap 'Switch to Split (Down Payment + Loan)').\n"
                "2. Enter Cost = 1000000, Down Payment = 200000 (HDFC Bank), Financed = 800000, Lender = Apex Bank -> Save.\n"
                "3. Verify ledger legs: DEBIT Asset 1000000 | CREDIT HDFC Bank 200000 | CREDIT Loan 800000 (NO fake bank disbursement of 800000).\n"
                "4. Repeat with a second financed asset from the same lender (Apex Bank) -> verify a separate independent loan account is created without overwriting the first loan.",
                "Split financing stays balanced in a single journal without inflating bank inflows/outflows. Same-lender loans remain independent with unique collision-safe naming (including archived liability accounts).",
                "High",
            ),
            (
                "TC-06-08", "Section 6", "Asset Cost Edit Sync with Existing-Loan Principal",
                "Wealth -> 'Assets' -> Tap existing-loan-financed asset -> Overflow -> 'Edit Asset'",
                "An active asset bought via 100% existing loan (single credit leg tagged ASSET_FINANCED_LOAN_PRINCIPAL) with zero executed depreciation.",
                "Original cost & financed amount: 50000 -> Edit cost to 55000 (+5000 delta)\n"
                "Expected loan principal delta: +5000\n"
                "Follow-up void/delete: reverses 55000 and restores exact original loan principal\n"
                "NOTE (QA-06-07): Current app behavior for editing existing-loan-financed asset cost is flagged for re-verification on the Assets branch.",
                "1. Note the linked loan's current principalAmount before editing.\n"
                "2. Open the asset -> 'Edit Asset' -> update purchase cost from 50000 to 55000 -> Save.\n"
                "3. Open the linked Loan Detail screen and verify principalAmount increased by +5000 (matching the updated credit leg).\n"
                "4. Void (or delete) the acquisition journal from the Ledger.\n"
                "5. Verify loan principal drops by the full 55000 (back to its pre-acquisition value) and deleting an already-voided journal does NOT subtract twice.",
                "Purchase cost edits keep ASSET_FINANCED_LOAN_PRINCIPAL credit leg and DebtLoanEntity.principalAmount strictly synchronized. Void/delete restores original principal with zero double-reversal.",
                "High",
            ),
            (
                "TC-06-09", "Section 6", "Liquidate Asset: Switch SOLD → SCRAPPED / DONATED with Fees",
                "Wealth -> 'Assets' -> Active asset -> 'Liquidate'",
                "An active asset exists; a liquid bank/cash account exists for disposal fees.",
                "Step 1: Select 'Sold / Sold to Buyer' -> enter invalid Gross Sale Price (e.g. 0 or 'abc')\n"
                "Step 2: Switch to 'Scrapped / Written Off' or 'Donated'\n"
                "Step 3: Confirm 'Commission / Selling Fees' and funding account selector are hidden (current UI passes 0.0 / null)",
                "1. Open 'Liquidate' on an active asset.\n"
                "2. Select 'Sold / Sold to Buyer' and type invalid sale price ('abc' or 0).\n"
                "3. Switch chip to 'Scrapped / Written Off' (and also test 'Donated').\n"
                "4. Verify invalid sale-only fields do NOT block 'Confirm Disposal'.\n"
                "5. Verify 'Commission / Selling Fees' and 'Deposit Net Proceeds To' are hidden on 'Scrapped' / 'Donated' (KNOWN UI GAP: backend supports disposal fees on Scrapped/Donated, UI currently hardcodes 0.0 / null).\n"
                "6. Confirm disposal and verify navigation returns ONLY after disposal succeeds.",
                "Switching away from SOLD cleanly isolates sale-only validation and hides sale-only fields. Disposed asset moves into 'SOLD & DISPOSED ASSETS (N)' section cleanly.",
                "High",
            ),
        ],
    ),
    (
        "SECTION 7: INVESTMENTS, FIXED INCOME, SWING TRADING & CORPORATE ACTIONS",
        "Section 7",
        [
            (
                "TC-07-01", "Section 7", "Add Equity, ETF & Mutual Fund Holdings",
                "Bottom Bar -> Wealth -> 'Invest' -> FAB (+) -> 'Buy / Sell Trade'",
                "Zerodha demat account exists with cash balance.",
                "Sub-tabs: Stocks & ETFs | Mutual Funds | Fixed Income | Swing | Orders\n"
                "Trade Execution Mode (4): Buy Holding | Sell Holding | Open Swing | Past Swing\n"
                "Asset Class: Equity | ETF | Mutual Fund\n"
                "Portfolio Target (when existing holdings > 0): Existing Holding (N) | New Scrip / Ticker\n"
                "Extras: bidirectional Total Amount | Auto-Calculated Taxes & Fees (Brokerage, STT, Stamp Duty, Exchange+SEBI, GST 18%, DP) | Earmark for Sinking Fund Replacement (Optional) | Notes & Trade Rationale | Low-balance warning\n"
                "ETF example: NIFTYBEES | Class: ETF | Qty: 20 | Price: 260 | Broker: Zerodha\n"
                "Mutual Fund example: PPFC-FLEXI | Class: Mutual Fund | Qty: 100 | Price: 80 | Broker: Zerodha",
                "1. Open 'Wealth' -> 'Invest' -> FAB (+) -> 'Buy / Sell Trade'.\n"
                "2. Verify dynamic top-bar title, all 4 modes, and 'Mutual Fund' chip label.\n"
                "3. Pick 'Buy Holding', 'Equity', 'New Scrip / Ticker', Zerodha, Symbol = TCS, Company = Tata Consultancy Services, Qty = 10, Price = 3500.\n"
                "4. Check bidirectional 'Total Amount', expand 'Auto-Calculated Taxes & Fees', and test low-balance warning when outflow > broker cash.\n"
                "5. Tap 'Record Buy Execution' and verify under 'Stocks & ETFs' (also check 'All Demats (N)' dropdown, 'Available Cash' strip, 'Orders' Book window chips, Holdings filter 'All | Gainers | Losers', Sort options, and quick '+ Buy More' / 'Update Price').",
                "TCS (10 @ ₹3,500) appears under 'Stocks & ETFs' in Zerodha; cash decreases accurately; taxes/fees itemize cleanly; low-balance warning triggers when cash is insufficient.",
                "High",
            ),
            (
                "TC-07-02", "Section 7", "Fixed Deposit & Bond Coupon + Liquidation",
                "Wealth -> 'Invest' -> 'Fixed Income' sub-tab -> FAB (+) -> '+ Add Holding / FD'",
                "HDFC Bank exists (FDs live under Investments -> Fixed Income, NOT Debts).",
                "Asset chips (5, defaults to EQUITY -> switch to FIXED DEPOSIT or BOND): EQUITY | MUTUAL FUND | FIXED DEPOSIT | BOND | ETF\n"
                "FD Required: Deposit Identifier / Symbol = HDFC-FD-01 | Bank / Institution Name = HDFC Bank | Start / Issue Date = Today\n"
                "Principal: 100000 | Rate: 7.0% | Tenure: 12 mo | Compounding: QUARTERLY | Earnings Mode: Cumulative | Periodic Payout\n"
                "Bond example: Identifier = GOI-2030 | Issuer = RBI | Face Value: 1000 | Coupon Rate: 7.1% | Units: 10 | Maturity: +5 yrs\n"
                "Pre-Existing Position / Opening Balance: ON/OFF ('Deduct Principal From Bank / Cash Account' when OFF)",
                "1. Open 'Wealth' -> 'Invest' -> 'Fixed Income' -> FAB (+) -> '+ Add Holding / FD'.\n"
                "2. Switch default 'EQUITY' chip to 'FIXED DEPOSIT'.\n"
                "3. Confirm save stays disabled until 'Deposit Identifier / Symbol', 'Principal Amount' > 0, AND Bank Account (unless Pre-Existing ON) are all filled.\n"
                "4. Enter Principal = 100000, Rate = 7.0, Tenure = 12, 'QUARTERLY' (also inspect 'MONTHLY'/'SEMI_ANNUAL'/'ANNUAL'), 'Start / Issue Date', 'Cumulative' (also toggle 'Periodic Payout' to inspect payout bank picker).\n"
                "5. Inspect 'Maturity Calculation Preview' and tap 'Add Term Deposit'.\n"
                "6. Tap FD card -> verify dedicated Fixed Income Detail screen opens showing Earning Mode ('Cumulative (Compounded)') and accurate maturity badge ('Matured' ONLY when timestamp <= now; 'Less than 1 day' if future with 0 whole days). (Note: internal position.id is used for routing only and not rendered in UI.)\n"
                "7. Tap 'Liquidate / Settle' -> toggle 'Maturity / Refund' vs 'Early Break' -> test invalid nonblank Premature Break Penalty (e.g. 'abc') to confirm inline error & disabled Confirm -> enter valid 500 -> inspect double-entry preview -> 'Confirm Settlement'.\n"
                "8. Repeat creation with chip 'BOND' and verify it opens the dedicated Fixed Income Detail screen with Coupon Rate (and check 'Semi-Annual Coupon Preview'); confirm existing holding editor allows editing symbol/name/price while 'Avg Buy' is read-only (allowEditAvgBuy = false) for FD/Bond/SGB.",
                "FD and Bond save under Fixed Income and open the dedicated Fixed Income Detail screen with accurate maturity badge and position ID. Liquidation rejects invalid nonblank penalty text and posts explicit penalty expense leg on valid input.",
                "Medium",
            ),
            (
                "TC-07-03", "Section 7", "Record Trade & Close Swing Trade",
                "Wealth -> 'Invest' -> FAB (+) -> 'Buy / Sell Trade' (NEW INFY trade)",
                "Zerodha demat account exists with cash balance.",
                "Swing tab filters: All Trades | Open (N) | Closed\n"
                "Open: Mode = Open Swing | INFY | Qty 5 | Buy 1500 | Button: 'Open Swing Trade'\n"
                "Close ('Exit Trade' button -> 'Close Swing Trade'): Quantity to Exit chips (25% | 50% | 100% (Full)) | Delivery Swing vs Intraday | auto-calculated Exit Statutory Charges (zero manually if testing gross)\n"
                "Confirm: 'Confirm Exit Trade' -> dialog 'Confirm Full Swing Exit' / 'Confirm Loss Exit'",
                "1. Open 'Buy / Sell Trade' -> 'Open Swing' -> 'New Scrip / Ticker' INFY (5 @ 1500, Zerodha) -> 'Open Swing Trade'.\n"
                "2. Go to 'Swing' sub-tab; verify 'All Trades', 'Open (N)', 'Closed' chips.\n"
                "3. Tap 'Exit Trade' on INFY card.\n"
                "4. Test '25%'/'50%'/'100% (Full)' exit chips and 'Delivery Swing' vs 'Intraday' presets.\n"
                "5. Enter Exit Price = 1620, inspect auto-calculated 'Exit Statutory Charges' (zero to verify +₹600 gross), verify 'Exit Date' accessibility semantics on date control (TalkBack), test invalid/negative exit charges breakdown (error: \"Please enter valid non-negative numbers in the exit charges breakdown.\"), tap 'Confirm Exit Trade' -> confirm dialog.",
                "INFY closes cleanly with exact In-Pocket Net P&L (gross +₹600 minus charges); invalid/negative exit charges block exit with clear inline error; TCS holding remains untouched; full/loss exits show confirmation dialog.",
                "Medium",
            ),
            (
                "TC-07-04", "Section 7", "Corporate Actions (Dividend, Split, Bonus)",
                "Wealth -> 'Invest' -> Tap 'TCS' -> 'Action / Div' (or overflow -> 'Corporate Action')",
                "TCS holding (10 @ ₹3,500) exists; HDFC Bank exists.",
                "Mode chips (3): Dividend Payout | Stock Split | Bonus Issue\n"
                "Dividend: Receiving Bank * HDFC Bank | Gross 500 | TDS 50 -> Net ₹450 | 'Record Dividend Payout (<amt>)'\n"
                "Stock Split: 'New Shares (Ratio)' / 'Old Shares (Ratio)' -> 'Execute Stock Split' (button template: 'Confirm <actionLabel>')\n"
                "Bonus Issue: 'Bonus Shares' = 1 / 'Per Existing Shares' = 1 -> 'Apply Bonus Issue' (button template: 'Confirm <actionLabel>')\n"
                "Holding Demat Account picker: visible only when brokerAccounts.size > 1",
                "1. Open TCS -> tap 'Action / Div'.\n"
                "2. On 'Dividend Payout', confirm Gross & TDS fields are stacked full-width equal height; enter 500 / 50 -> 'Record Dividend Payout'.\n"
                "3. Inspect 'Stock Split' mode ('New Shares (Ratio)' / 'Old Shares (Ratio)').\n"
                "4. Switch to 'Bonus Issue', enter 'Bonus Shares' = 1 and 'Per Existing Shares' = 1, confirm 10 -> 20 preview -> 'Apply Bonus Issue' -> confirm 'Apply'.\n"
                "5. Validation check: verify invalid/non-finite TDS or zero split/bonus ratios (0/0) are safely rejected.",
                "Dividend credits ₹450 net to HDFC Bank with ₹50 TDS leg. Invalid TDS or 0/0 ratios cannot submit. Bonus doubles quantity to 20 @ ₹1,750 avg cost. Split/Bonus require confirmation dialog.",
                "Medium",
            ),
            (
                "TC-07-05", "Section 7", "Broker Detail & Trading Journal P&L",
                "Accounts -> Tap 'Zerodha' (BrokerDetailScreen) | Trading P&L: Investments top-bar 3-dot -> 'Trading History & P&L' (or Contract Note)",
                "Zerodha holds TCS and closed INFY swing trade.",
                "BrokerDetailScreen tabs (3): Holdings (N) | Trades (N) | Cash Ledger (N)\n"
                "Overflow: Edit Broker Account | Record Trade | Transfer Funds\n"
                "BrokerTradeWindow chips (4): Today | 7D | 30D (default) | All (N)\n"
                "BrokerCashTransferSheet: Deposit to <broker> / Withdraw to Bank | Confirm Deposit / Confirm Withdrawal\n"
                "Contract Note: SWING TRADE/DELIVERY pill, Acquisition/Execution Date, conditional DP Charges (>0 only)",
                "1. Open Zerodha 'BrokerDetailScreen'; check metrics ('TOTAL BROKER ASSETS', 'Invested', 'Securities', 'Trading Cash') and all 3 tabs (including 'Load More Transactions' on 'Cash Ledger (N)').\n"
                "2. Toggle trade window chips ('Today', '7D', '30D', 'All (N)').\n"
                "3. Open overflow -> 'Transfer Funds' to inspect Deposit/Withdraw sheet.\n"
                "4. Open a closed trade's 'Contract Note' from 'Wealth -> Invest -> Swing / Orders', 'TradingHistoryScreen', or 'StockDetailScreen' (NOTE: tapping a trade in BrokerDetailScreen is currently a no-op because onNavigateToContractNote is not wired in InvestmentsNavGraph.kt), verify 'Edit Trade' / 'Void Trade' flow, and inspect 'TradingHistoryScreen' ('Profit Factor', 'Payoff Ratio', 'Win Rate', 'Charges Drag', broker & status filter chips).",
                "Broker totals reconcile with holdings + cash; Contract Note displays itemized charges (DP Charges only when > 0) and exact net P&L.",
                "Low",
            ),
            (
                "TC-07-06", "Section 7", "Fixed Income Avg Buy Guard & Position Reclassification Routing",
                "Wealth -> 'Invest' -> 'Fixed Income' -> Tap holding -> 'Edit' | Equity/ETF Detail -> Edit symbol / asset type",
                "A trade-backed Fixed Income holding exists and a security position exists.",
                "Fixed Income Detail CTA: 'Liquidate / Settle' | 'Edit'\n"
                "Position rename / reclassification: change symbol or reclassify asset type (e.g. to EQUITY)",
                "1. Open a trade-backed Fixed Income holding and tap 'Edit'.\n"
                "2. Verify Avg Buy / cost basis cannot silently desync from its purchase journal (either ledger-aware adjustment or guarded on trade-backed positions).\n"
                "3. Confirm 'Liquidate / Settle' flow remains intact.\n"
                "4. Open another investment position -> edit its symbol/name and save -> verify the detail screen stays populated (does not go blank/not-found).\n"
                "5. Reclassify a position's asset type (e.g. to EQUITY) -> verify detail routing switches to the matching screen and stops exposing fixed-income settlement actions.\n"
                "6. Navigate to Fixed Income edit with a deleted/missing editPositionId -> verify MissingFixedIncomePositionState displays (does not fall back to Add mode). Attempt to rename a symbol shared by multiple sibling lots -> verify rename is blocked.",
                "Cost-basis edits preserve ledger consistency. Pinned-ID navigation survives renames, switches UI/actions cleanly when asset type changes, shows MissingFixedIncomePositionState for missing edit targets, and guards sibling-lot symbol renames.",
                "High",
            ),
            (
                "TC-07-07", "Section 7", "Investment Form Guards: Equity Hidden Fields & Record Trade Symbol Guard",
                "Wealth -> 'Invest' -> '+ Add Holding / FD' | 'Buy / Sell Trade'",
                "Existing holding exists (e.g. TCS).",
                "Case A (AddSecurityPositionScreen): type invalid Rate/Tenure on Fixed Deposit, switch to EQUITY -> Submit succeeds\n"
                "Case B (RecordTradeScreen): launch with initialSymbol matching holding, edit symbol to new scrip -> retains new-scrip mode",
                "1. Open 'AddSecurityPositionScreen', pick 'FIXED DEPOSIT', type invalid rate (-5) and tenure (0).\n"
                "2. Switch back to 'EQUITY', fill valid symbol/qty/price -> verify hidden fixed-income fields do NOT block submit.\n"
                "3. Open 'RecordTradeScreen' with an initialSymbol matching an existing holding; tap 'New Scrip / Ticker' chip (symbol field is hidden under 'Existing Holding (N)'), then edit the symbol text to a brand-new scrip.\n"
                "4. Verify holdings initialization does NOT overwrite the edited symbol or turn off new-scrip mode.",
                "Fixed-income rate/tenure are validated only for fixed-income positions. Edited symbols on RecordTradeScreen stay intact so displayed and submitted symbols always match.",
                "High",
            ),
            (
                "TC-07-08", "Section 7", "Broker / Stock / Crypto Mutation Guards & Asset-Type Swing Conversion",
                "Accounts -> Broker Detail | Wealth -> 'Invest' -> Stock / Crypto Detail",
                "A brokerage account with cash exists; Equity + Crypto pair sharing the same symbol (e.g. 'QAREG' via Debug QA Lab) exists.",
                "Guards: BrokerDetailViewModel.transferFunds | StockDetailViewModel (updateLtp, updateHoldingDetails, convertToSwingTrade)\n"
                "Busy messages: 'Another transfer is in progress. Please try again.' | 'Another operation is in progress. Please try again.'\n"
                "Asset-type filter: convertToSwingTrade matches BOTH symbol AND assetType",
                "1. Trigger concurrent transfer submissions on 'BrokerDetailScreen' -> verify rejected call shows busy feedback and keeps sheet open.\n"
                "2. Trigger concurrent Save/Update on 'UpdateLtpBottomSheet', 'EditHoldingBottomSheet', or swing conversion -> verify sheets remain open without discarding edits on rejection.\n"
                "3. Open the Crypto holding of a same-symbol Equity+Crypto pair -> convert to Swing Trade.\n"
                "4. Confirm ONLY the matching (symbol, assetType) Crypto holding is converted; the Equity holding stays untouched.",
                "In-flight guards keep forms open and visible with busy messages. Swing conversion filters strictly by both symbol and asset type.",
                "High",
            ),
            (
                "TC-07-09", "Section 7", "Wealth Overview Tab & Pending Depreciation Runs",
                "Bottom Bar -> 'Wealth' -> 'Overview' tab",
                "Cash/bank accounts, physical assets (with at least 1 due depreciation run), debts, and investments exist.",
                "Sections: NetWorthSummaryCard | 'WEALTH DISTRIBUTION' bar | 'PENDING DEPRECIATION RUNS' inline 'Post' | 4 tappable KPI cards",
                "1. Open 'Wealth' -> 'Overview' tab.\n"
                "2. Verify 'NetWorthSummaryCard' and 'WEALTH DISTRIBUTION' bar reconcile Cash / Physical / Invest totals accurately.\n"
                "3. Under 'PENDING DEPRECIATION RUNS', tap inline 'Post' on a due depreciation run and confirm it posts atomically and updates the list.\n"
                "4. Tap each of the 4 KPI shortcut cards and verify each switches to the corresponding sub-tab ('Assets', 'Debts', or 'Invest').",
                "Overview KPIs reconcile with all 3 Wealth sub-tabs; inline depreciation 'Post' executes cleanly; KPI cards navigate to matching Wealth tabs.",
                "Medium",
            ),
        ],
    ),
    (
        "SECTION 8: NAVIGATION, STATS, TAX, REPORTS, CALCULATOR & ACHIEVEMENTS",
        "Section 8",
        [
            (
                "TC-08-01", "Section 8", "5-Tab Bottom Navigation & Stats",
                "Bottom Bar -> 'Trans' | 'Accounts' | 'Wealth' | 'Stats' | 'Settings'",
                "Transactions exist across categories.",
                "Bottom bar tabs (5): Trans | Accounts | Wealth | Stats | Settings (NO Envelopes tab)\n"
                "Stats sub-tabs (3): Health | Split | Trends + top-bar 'Financial Reports & Tax Statements' icon",
                "1. Tap each bottom bar tab in order and verify fast switching with no flicker or lost state.\n"
                "2. On 'Stats', switch across 'Health', 'Split', and 'Trends' tabs.\n"
                "3. Verify income-bearing Savings Rate in 'Health' (including neutral score 10.0 for zero-limit credit card if present).\n"
                "4. Check category totals in 'Split' and compare periods in 'Trends'.",
                "All 5 tabs load cleanly; Stats figures match Ledger totals for the selected period with decoupled Split/Trends flows (no stale flash).",
                "Medium",
            ),
            (
                "TC-08-02", "Section 8", "Taxation & Annual P&L + Advance Tax",
                "Settings -> 'Taxation & Profit/Loss (P&L)' ('Tax & Profit/Loss')",
                "Income, expenses, and realized/unrealized equity gains exist.",
                "Tabs (2): Tax & Regimes | P&L & Flows\n"
                "Card chips: Salaried | Business | 'Annualize YTD Income' switch (ongoing FY)\n"
                "Benchmark: Compare / Change / Reset | India (in_) only: 'Adjust' Chapter VI-A | Non-India: UniversalTaxProgressiveCard\n"
                "Export sheet (top-bar Share icon): 'Personal (Income-Only)' | 'Business (Income − Exp)'\n"
                "Caveat: TaxHarvestingCard renders ONLY when open unrealized gains/losses exist",
                "1. Open 'Tax & Profit/Loss'.\n"
                "2. Toggle 'Salaried' vs 'Business' and 'Annualize YTD Income' (if ongoing FY).\n"
                "3. Test benchmark 'Compare' / 'Change' / 'Reset', FY '<' / '>' stepper, and Chapter VI-A 'Adjust' (for in_ profiles; verify 'Carried-Forward STCL' / 'Carried-Forward LTCL' and 'Auto-Detect' reset + 'LOSS SET-OFF & CARRY-FORWARD' card).\n"
                "4. Test 'Tax Deadline Reminders' toggle + lead-day chips ('3d before', '7d before', '14d before') and verify 'TaxHarvestingCard' (when open positions exist) shows uncapped 'Realized:' equity LTCG (including negative losses).\n"
                "5. Tap top-bar Share icon -> 'Export Tax & Annual P&L (.xlsx)' -> test 'Personal (Income-Only)' vs 'Business (Income − Exp)'.\n"
                "6. Concurrency & policy validation: verify double-submitting Advance Tax shows 'Another tax payment is in progress. Please try again.' (sheet stays open) and invalid values in TaxPolicyConfigDialog show inline validation errors.",
                "Regime comparison, advance tax, and signed 'Realized:' equity LTCG render accurately without clamping losses to zero. Busy advance-tax calls keep sheet open and policy dialog validates cleanly. .xlsx export completes cleanly.",
                "High",
            ),
            (
                "TC-08-03", "Section 8", "Financial Reports (CSV & XLSX Export)",
                "Settings -> 'Financial Reports & Tax Statements' ('Financial Reports')",
                "Ledger transactions exist.",
                "ReportTypes (6): Profit & Loss (P&L) [CSV] | Balance Sheet [CSV] | Detailed Ledger Audit [CSV] | Capital Gains & Tax Summary [CSV] | Category Spend Summary [CSV] | Fiscal-Year Workbook (.xlsx) [XLSX ONLY]\n"
                "DatePresets (7): Current FY | Previous FY | Current Year | Last 3M | This Month | Last Month | Custom",
                "1. Open 'Settings' -> 'Financial Reports & Tax Statements'.\n"
                "2. Test 'DatePreset' options (all 7 presets incl. 'Custom').\n"
                "3. Export at least 1 CSV report (e.g. 'Profit & Loss (P&L)') and 'Fiscal-Year Workbook (.xlsx)'.\n"
                "4. Confirm the exported report date range matches the exact previewed preset/custom range.\n"
                "5. Open exported files to inspect headers, totals, and live formulas.",
                "5 report types export valid CSV; only 'Fiscal-Year Workbook (.xlsx)' exports .xlsx. Exported ranges and numbers match previewed on-screen totals with zero formula errors.",
                "High",
            ),
            (
                "TC-08-04", "Section 8", "Calculator & GST + Trophy Cabinet",
                "Settings -> 'Financial Calculator & GST' | 'Achievements & Milestones'",
                "App open.",
                "Calculator: 1200+18% (arithmetic + and % keys) -> press '=' (reveals 'CALCULATION TAPE (N)' & 'Copy Result' when standalone & != 0) | Overflow: 'Clear Tape' | CTA: 'New Transaction'\n"
                "Trophy Cabinet: Locked sheet ('HOW TO UNLOCK', 'Progress', 'Got It') vs Unlocked sheet ('WHAT WAS ACCOMPLISHED', 'Replay Celebration', 'Close') | Debug-only: 'Milestone Test Lab'",
                "1. Open 'Financial Calculator & GST', enter expression, press '=' -> confirm 'CALCULATION TAPE (N)' and 'Copy Result' appear.\n"
                "2. Test 'Clear Tape' in overflow menu and 'New Transaction' button.\n"
                "3. Open 'Achievements & Milestones'; filter using category chips ('All (N)' + categories), tap a locked badge and an unlocked badge to compare sheet labels and streak counters. (Debug: check 'Milestone Test Lab' streak simulator, 'Unlock All', 'Lock All', 'Reset Celebrations'.)",
                "Calculator evaluates accurately and copies result cleanly. Trophy Cabinet shows accurate unlock states, streaks, and progress bars ('Milestone Test Lab' visible in Debug only).",
                "Low",
            ),
            (
                "TC-08-05", "Section 8", "Biometric Lockout & Settings Maintenance",
                "Settings -> 'Privacy & Device Security' section | Debug-only 'DEVELOPER & QA TESTING HUB' -> 'Open Developer & QA Hub' ('Testing & QA Lab')",
                "Biometric / PIN enabled on device.",
                "Inactivity Lock Timeout (4): Immediately | 30 seconds | 1 minute | 5 minutes\n"
                "QA Lab tabs (4, src/debug/ only): DB & Audits | Perf & Plans | Workers | Labs\n"
                "Audits (6): Run All 6 Audits | Double-Entry Parity Audit | Liquid vs Envelope Pool Audit | updated_at Timestamp Audit | Sandbox & Category Hierarchy Audit | PRAGMA Integrity & FK Audit | Bad-Debt & Asset Integrity Audit\n"
                "Stress presets: 1k | 10k | 25k | 50k (with confirmation dialog + elapsed ms & DB/WAL delta)",
                "1. On 'Settings', verify 'Privacy & Device Security' section (header, not separate screen); enable 'Biometric / PIN Screen Lock' (also test legacy device-credential fallback on PIN/pattern devices).\n"
                "2. Test 'Inactivity Lock Timeout' choices and background/resume app.\n"
                "3. Open 'Open Developer & QA Hub' ('Testing & QA Lab') in Debug build (compiled strictly in src/debug/ + uitest, absent in Release/Benchmark), inspect all 4 tabs ('DB & Audits', 'Perf & Plans', 'Workers', 'Labs'), and tap 'Run All 6 Audits'.\n"
                "4. On 'Perf & Plans', run 'Run Query Benchmarks & Plans', toggle 'Start Frame Sampler', check 'Main-Thread StrictMode', and test 'Seed QA-REG:' / 'Cleanup Only'.\n"
                "5. Verify repeated stress seeding ('1k') completes idempotently with elapsed ms & DB/WAL delta and no PK collision.\n"
                "6. Toggle 'Verbose App Console Logging' ON/OFF.",
                "Lock screen enforces authentication (with legacy device-credential fallback). All 6 audits pass across 21 Room entities and 12 updated_at tables (standalone financial_goals table removed). Debug QA Lab is excluded from release/benchmark builds.",
                "High",
            ),
            (
                "TC-08-06", "Section 8", "Country-Adaptive Tax Templates & Full Profile JSON Editor",
                "Tax & Profit/Loss -> Profile Picker | 'Policy' / 'New' / Edit -> 'TaxTemplateEditorScreen'",
                "On 'Tax & Profit/Loss' screen (Phase 1 adaptive DB/JSON tax templates).",
                "8 Seeded templates: in_new_2024 | in_old_2024 | us_federal_2024 | uk_hmrc_2024 | sg_iras_2024 (FY Jan, 9% GST, 0% CGT) | au_ato_2024 (FY Jul-Jun, 2% Medicare, applyCessToCapitalGains=0) | universal_custom | universal_flat_15\n"
                "Editor tabs (2): Multi-Row Builder | JSON Editor\n"
                "Adaptive Country Rules: No Rebate | Full Rebate | Marginal | Max Rebate (0=Full) | Other LTCG % | Toggles: Itemized | STCL→LTCG | Cess on CG\n"
                "JSON buttons: Copy Full Profile JSON | Import Profile JSON | Copy JSON | Paste JSON",
                "1. Open Tax profile picker and confirm all 8 seeded templates appear, including 'Singapore - IRAS (Zero Capital Gains)' and 'Australia - ATO (FY Jul-Jun + 2% Medicare)'.\n"
                "2. Select 'sg_iras_2024' (verify 0% CGT, FY Month 1) and 'au_ato_2024' (verify FY Month 7, 2% cess, Cess on CG OFF).\n"
                "3. Open 'TaxTemplateEditorScreen'; switch between 'Multi-Row Builder' and 'JSON Editor'.\n"
                "4. Inspect all 'Adaptive Country Rules' chips/toggles ('No Rebate'/'Full Rebate'/'Marginal', 'Itemized', 'STCL→LTCG', 'Cess on CG').\n"
                "5. Tap 'Copy Full Profile JSON', modify a field or paste malformed JSON -> tap 'Import Profile JSON' (verify error on malformed, clean load on valid).\n"
                "6. Validation guards: test empty display name, FY start month outside 1-12, equity 'Holding Days' < 1 day (note: otherAssetHoldingPeriodDays has no Multi-Row Builder field and is only editable via 'Import Profile JSON'), 'Add Slab' / delete slab row, unsaved-changes 'Discard Changes?' dialog, and busy Delete guard ('Another operation is in progress. Please try again.').",
                "All 8 templates compute with zero hardcoded country branches. Full Profile JSON round-trips cleanly and rejects malformed JSON. Inline field validation and busy Delete guards work cleanly.",
                "High",
            ),
            (
                "TC-08-07", "Section 8", "Tax .xlsx Export C5/C8 Cess Split & C9-C14 Integrity",
                "Tax & Profit/Loss -> Top-bar Share icon -> 'Export Tax & Annual P&L (.xlsx)'",
                "Ongoing FY with Salary income + STCG/LTCG realized trades (Phase 1 C5/C8 fix).",
                "Test A: India profile (cess 4%, applyCessToCapitalGains = true), Annualize YTD Income = ON\n"
                "Test B: au_ato_2024 (2% Medicare, applyCessToCapitalGains = false)\n"
                "Cells verified (Tax_and_Annual_PnL): C5 (Est. Income Tax) | C8 (Total CG Tax) | C11 (=SUM(C9:C10)) | C12 (=C5+C8-C11) | C13-C14 intact",
                "1. With 'Annualize YTD Income' ON and ongoing FY containing Salary + STCG/LTCG, export 'Tax & Annual P&L (.xlsx)'.\n"
                "2. Open 'Tax_and_Annual_PnL' sheet in Excel/LibreOffice.\n"
                "3. Verify C5 (actual non-annualized YTD income tax incl. proportional cess) + C8 (CG tax incl. cess when Cess on CG = true) equals exact YTD total tax.\n"
                "4. Verify C9–C14 references did NOT shift (C11 = SUM(C9:C10), C12 = C5+C8-C11).\n"
                "5. Repeat with 'au_ato_2024' (Cess on CG = false) and confirm C8 omits Medicare levy.",
                "C5 + C8 matches exact YTD total tax with zero formula errors; C9–C14 formulas remain intact. Cess applies to C8 ONLY when applyCessToCapitalGains != false.",
                "High",
            ),
            (
                "TC-08-08", "Section 8", "720p @ 1.5x Font Scale Visual Spot-Check (UX-01)",
                "Device Display Settings (720p / smallest width ~360dp, Font Scale 1.5x) -> updated UI screens",
                "Emulator or physical device configured to 720p and 1.5x font scale (Phase 7 UX-01 + Batch 2 polish).",
                "Screens checked:\n1. CreateCategoryScreen\n2. InterEnvelopeTransferSheet\n3. LiquidReconciliationHeroCard & Distribute Free Cash sheet\n4. InteractiveEnvelopeCard & EnvelopeHeroCard (FlowRow badges)\n5. CapitalizedAssetCard (FlowRow pills)\n6. PeriodSummaryHeader & CategoryDetailScreen chevrons\n7. CalendarScreen & BreakdownTabContent\n8. MoneyManagerDateRangeSheet & LastExportedFileBanner\n9. TaxTemplateEditorScreen",
                "1. Set device Font Size to 1.5x (or Largest) on a 720p viewport.\n"
                "2. Inspect 'CreateCategoryScreen', 'InterEnvelopeTransferSheet', 'LiquidReconciliationHeroCard', and 'Distribute Free Cash' sheet.\n"
                "3. Inspect FlowRow pill wrapping on 'InteractiveEnvelopeCard', 'EnvelopeHeroCard', and 'CapitalizedAssetCard'.\n"
                "4. Inspect compact chevrons/controls in 'PeriodSummaryHeader', 'CategoryDetailScreen', 'CalendarScreen', 'BreakdownTabContent', 'MoneyManagerDateRangeSheet', 'LastExportedFileBanner', and 'TaxTemplateEditorScreen'.",
                "Zero clipped text, zero broken word-wraps, and zero unreachable primary buttons across all checked screens at 720p @ 1.5x font scale.",
                "Medium",
            ),
            (
                "TC-08-09", "Section 8", "Stats Deep: Health Tab KPIs, Zero-Limit Card & Trajectory",
                "Bottom Bar -> 'Stats' -> 'Health' tab",
                "Demo or real transactions exist, plus a Credit Card with credit limit = 0.",
                "Stats tabs (3): 'Health' | 'Split' | 'Trends'\n"
                "Checks: Health score neutral state on 0-limit credit card | Trajectory timeframe chips | KPI shortcuts",
                "1. Open 'Stats' -> 'Health' tab (mirrors StatsTabsDeepUiTest st01 & st02).\n"
                "2. Cycle trajectory timeframe chips and verify KPI figures update smoothly.\n"
                "3. With a zero-limit Credit Card present, confirm Health utilization score renders neutral (no NaN / divide-by-zero / fake 100% alert).\n"
                "4. Tap KPI shortcut cards and verify each navigates to the correct detail destination.",
                "Health KPIs and trajectory charts respond cleanly to timeframes; zero-limit credit cards yield a neutral score without crashes or NaN.",
                "Medium",
            ),
            (
                "TC-08-10", "Section 8", "Stats Deep: Split & Trends Tabs Drill-Down & Custom Range",
                "Bottom Bar -> 'Stats' -> 'Split' tab | 'Trends' tab",
                "Multiple months of Expense and Income categories exist.",
                "Split tab (st03 & st04): domain toggle (Expense/Income), period presets, custom range, category drill-down -> Transaction Detail\n"
                "Trends tab (st05 & st06): chart modes, timeframes, custom range, expand point, custom comparison, Open in Split",
                "2. On 'Split' tab, toggle Expense vs Income domain, switch period presets (including 'Quarter' / 'FY'), pick a custom date range, check comparison baseline dropdown ('vs Previous Period', 'vs Same Period Last Year', 'vs Custom Period...') and 'Other (N smaller categories)' toggle.\n"
                "3. Tap a category slice/row to drill down -> tap a transaction to open Transaction Detail.\n"
                "4. Switch to 'Trends' tab; cycle 'Bar' / 'Line' / 'Combo' chart modes, timeframes, 'Invested' / 'Debt Paid' strip, and custom range.\n"
                "5. Expand a data point, run a custom comparison, and tap 'Open in Split' to confirm seamless handoff with preserved period context.",
                "Both tabs honor period/custom filters, match local date boundaries without cross-month bucket merging, and drill down cleanly to Transaction Detail.",
                "Medium",
            ),
            (
                "TC-08-11", "Section 8", "Help & Financial Glossary + Capital & Equity Lab",
                "Settings -> 'Help & Financial Glossary' | Debug: Settings -> 'Open Developer & QA Hub' -> 'Labs' -> 'Capital & Equity Inspector'",
                "HelpGlossary available in all builds; Capital & Equity Lab available in Debug builds only.",
                "HelpGlossaryScreen: subtitle '<N> plain-English guides with examples' | placeholder 'Search terms (e.g. Contra, STCG, Buffer)...' | empty state 'No Matching Topics'\n"
                "CapitalTestLabScreen: tabs 'Equity & Journals' | 'Assets & QA' | card button 'Clear QA' -> dialog confirm 'Clear QA Data'",
                "1. Open 'Settings' -> 'Help & Financial Glossary'.\n"
                "2. Verify subtitle displays total topic count, search 'STCG' / 'Buffer' filters topics accurately, and clear-search restores all entries.\n"
                "3. Verify dash normalization: search ASCII hyphen ranges (e.g. '0-100', '3-6', '2-3') and confirm topics containing en-dashes still match.\n"
                "4. Search a non-matching term ('zzzzzz') and verify 'No Matching Topics' + 'Try another keyword like Net Worth, Envelope, or Depreciation.'.\n"
                "5. (Debug build) Open 'Open Developer & QA Hub' -> 'Labs' tab -> 'Capital & Equity Inspector' (opens 'Capital & Equity Lab').\n"
                "6. Inspect both tabs ('Equity & Journals', 'Assets & QA'), seed QA sample data, tap a journal/asset row to drill in, and tap 'Clear QA' -> confirm 'Clear QA Data' (confirm real user records stay untouched). Also verify 'Onboarding Completed Flag', 'Replay Onboarding Tour', 'Particle & Animation Test Lab', and 'Display, Theme & Privacy Snapshot'.",
                "Glossary search, category chips, clear button, and empty state work cleanly. Capital & Equity Lab stays Debug-only and clears only QA-seeded records.",
                "Medium",
            ),
            (
                "TC-08-12", "Section 8", "Stats Negative / Refund-Only Totals & Credit Utilization Split",
                "Bottom Bar -> 'Stats' -> 'Split' | 'Trends' | 'Health' (CreditUtilizationCard)",
                "Seed refund-only category/month + zero-limit credit card + configured credit card (or 'QA-REG:' fixtures).",
                "Queries: HAVING ABS(total_amount) > 0.0001 | HAVING ABS(SUM(total)) > 0.0001\n"
                "CreditUtilizationCard: 'Total Used' sums ALL cards nonnegative balances | % numerator uses configuredCards only",
                "1. Inspect 'Stats' -> 'Split' and 'Trends' for a period containing only refunds/credits in an Expense category.\n"
                "2. Verify the negative category and month remain visible (not dropped by positive-only HAVING filters).\n"
                "3. Open 'Health' -> 'CreditUtilizationCard' with both a zero-limit card (balance 3000) and a 50000-limit card (balance 10000).\n"
                "4. Verify 'Total Used' equals 13,000 while utilization % equals 20% (10,000 / 50,000).\n"
                "5. Mark a credit card include_in_net_worth = false -> verify it stays visible on Debts/card management but is excluded from personal Health utilization totals. Archive a broker -> verify observeTradingChargesPaid excludes its fees from portfolio summary.",
                "Signed refund-only ranges remain visible in Split & Trends. 'Total Used' includes zero-limit cards while utilization % remains scoped to configured cards; personal utilization excludes net-worth-excluded cards and trading charges exclude archived brokers.",
                "High",
            ),
            (
                "TC-08-13", "Section 8", "Light & Dark Theme Color Contrast & Touch Target Audit",
                "Settings -> 'Theme Mode' (Light / Dark) -> Trans | Accounts (incl. Envelopes) | Wealth | Stats | Settings",
                "Check both Light and Dark themes on device.",
                "Updated tokens: Emerald700 | Rose700 | Amber700 | Coral800 | TransferLight | on* container pairs\n"
                "Touch targets: minimumInteractiveComponentSize across hero cards, pills, icon buttons, and bottom nav",
                "1. Switch to Light theme and inspect primary cards, hero pills, status badges, bottom nav icons (outlined/filled Settings + ellipsis), and buttons.\n"
                "2. Switch to Dark theme and repeat.\n"
                "3. Verify foreground/background contrast is crisp and comfortable to read without eye strain.\n"
                "4. Tap interactive pills, info icons, speed-dial ('Close menu' a11y label), and refresh icons to confirm comfortable touch targets.",
                "All Light and Dark surfaces exhibit crisp readable contrast and reliable interactive hit targets with zero cramped or clipped nav labels.",
                "Medium",
            ),
            (
                "TC-08-14", "Section 8", "Cross-Cutting: Rotation State Retention & Backstack Recovery",
                "Multi-field forms & multi-hop navigation stacks",
                "Device auto-rotate enabled.",
                "Forms rotated: AddTransactionScreen | AddSecurityPositionScreen | LoanTransactionScreen | TaxTemplateEditorScreen\n"
                "Backstack path: Accounts -> Detail -> Transaction Detail -> Edit -> Save/Back\n"
                "Note: AndroidManifest.xml has ONLY MAIN/LAUNCHER (no external deep links)",
                "1. Fill partial values in AddTransactionScreen, AddSecurityPositionScreen, LoanTransactionScreen, and TaxTemplateEditorScreen, then rotate portrait <-> landscape.\n"
                "2. Verify entered values, selected tabs, and open dialogs survive without crashes or resets.\n"
                "3. Navigate Accounts -> Account Detail -> Transaction Detail -> Edit -> Save/Back.\n"
                "4. Verify clean single-top backstack unwinding with zero duplicate screens or stale state.",
                "Configuration changes preserve form state cleanly and multi-hop backstack navigation unwinds without crashes or duplicate entries.",
                "Medium",
            ),
            (
                "TC-08-15", "Section 8", "Cross-Cutting: Offline Notifications & Isolated QA Worker Console",
                "Debug QA Lab -> 'Workers' tab (LocalAutoBackupWorker, GoogleDriveAutoBackupWorker, TaxReminderWorker)",
                "Debug build installed (isolated Qa*TestWorker console in src/debug/ only).",
                "Channel: default_channel_id (General Notifications) | Permission: POST_NOTIFICATIONS (API 33+, auto-refreshes ON_RESUME)\n"
                "Modes: 'Run Real' (untouched production worker) | 'Force Test' (debug Qa*TestWorker) | 'Simulate Failure (Test Retry)'\n"
                "Controls: 'Cancel Test' | 'Cancel Sched' | 'Recent Worker Runs (Last 10)' with HH:mm:ss timestamps",
                "1. Open Debug QA Lab -> 'Workers' tab and verify POST_NOTIFICATIONS status (grant/deny in Android Settings, return to app, confirm ON_RESUME refreshes badge).\n"
                "2. Tap 'Send Test Notification' and confirm notification renders on default_channel_id.\n"
                "3. Tap 'Run Real' on LocalAutoBackupWorker, GoogleDriveAutoBackupWorker, and TaxReminderWorker and verify untouched production workers execute cleanly.\n"
                "4. Tap 'Force Test' on each worker and confirm explicit outputData ('FORCE_SAVED', 'FORCE_UPLOADED', 'FORCE_NOTIFIED' or 'BLOCKED' when denied/unconfigured).\n"
                "5. Toggle 'Simulate Failure (Test Retry)', run a worker, verify attempt count increments then FAILED; test 'Cancel Test', 'Cancel Sched', 'Bypass Constraints (Immediate)', 'Time-Travel (Recurring & Depreciation)' ('+1d', '+7d', '+31d', custom date, 'Run Startup Catch-Up Engine'), and 'Clear Log' (cleared entries do not reappear).",
                "Notifications deliver cleanly when permitted; Run Real invokes pure production workers; Force Test / SimFail stay isolated in src/debug/, log HH:mm:ss timestamps, and separate Cancel Test vs Cancel Sched actions.",
                "High",
            ),
            (
                "TC-08-16", "Section 8", "Settings: Display, Regional, Maintenance & Notifications",
                "Bottom Bar -> 'Settings' ('Display & Regional' | 'Maintenance & Reset' | 'System & Motivation')",
                "App open with sample data.",
                "Display & Regional: 'Date Format' (4) | 'First Day of Week' ('Monday (ISO)' / 'Sunday') | 'Fiscal Year Start' (April/July/October/January) | 'Compact Figures on Cards' | 'Wrap Long Descriptions'\n"
                "Maintenance: 'Optimize & Compact Database' ('VACUUM') | 'Reset All Data'\n"
                "System: 'Notifications & Reminders' | 'Milestone Celebrations' | 'Privacy Policy' link",
                "1. Open 'Settings' -> 'Display & Regional' and cycle 'Date Format', 'First Day of Week', 'Fiscal Year Start', 'Compact Figures on Cards', and 'Wrap Long Descriptions'.\n"
                "2. Verify 'Trans', 'Accounts', and 'Calendar' immediately reflect the chosen formatting and wrapping.\n"
                "3. Under 'Maintenance & Reset', tap 'Optimize & Compact Database' ('VACUUM') and verify clean completion snackbar.\n"
                "4. Verify 'Reset All Data' opens destructive confirmation dialog (cancel unless doing final reset).\n"
                "5. Under 'System & Motivation', toggle 'Notifications & Reminders' and 'Milestone Celebrations', and verify 'Privacy Policy' opens external link cleanly.",
                "All Display & Regional preferences persist across restarts and propagate immediately; VACUUM completes cleanly; destructive reset requires confirmation; notification/celebration toggles update cleanly.",
                "Medium",
            ),
        ],
    ),
    (
        "SECTION 9: IMPORT, EXPORT, BACKUP, RESTORE & FISCAL YEAR ARCHIVE",
        "Section 9",
        [
            (
                "TC-09-01", "Section 9", "Statement Import: Step 1 & 2 (File & Columns)",
                "Settings -> 'Import Bank Statement' ('Import Statement')",
                "Sample CSV, multi-sheet XLSX, and PDF (normal + password-protected) statements exist in Downloads.",
                "Step headers: 1. Account | 2. Columns | 3. Triage | 4. Sandbox\n"
                "StatementKind: Bank Statement | Credit Card\n"
                "Workbook Sheet dropdown (when XLSX sheets > 1)\n"
                "Amount Format (3): Split Debit / Credit | Single Signed (+/-) | Amount + Dr/Cr Column | 'Flip +/-'\n"
                "Optional column: 'Reference / UTR Column (Optional)' (sample previews + duplicate-column conflict warning)\n"
                "Date Formats (7): dd/MM/yyyy | dd.MM.yyyy | yyyy-MM-dd | MM/dd/yyyy | dd-MMM-yyyy | dd MMM yyyy | dd-MM-yyyy\n"
                "Encrypted PDF: 'Unlock Protected PDF' ('PDF Password', 'Unlock') | Other encrypted: 'Password-Protected File'",
                "1. Open 'Import Statement'; confirm file picker defaults to Downloads (hardcoded default URI, not workspace Statements/).\n"
                "2. Select 'Bank Statement' (or 'Credit Card'), Target Account = HDFC Bank, and pick a password-protected PDF.\n"
                "3. Test wrong password -> correct password in 'Unlock Protected PDF' dialog.\n"
                "4. Repeat with multi-sheet XLSX to inspect 'Workbook Sheet' dropdown, verify all 3 'Amount Format' options, all 7 'Date Format' options, 'Flip +/-', and 'Reference / UTR Column (Optional)' (verify conflict warning when mapped to the same column as Date/Amount/Description).\n"
                "5. Verify 'Review Sandbox (N pending)' button when staged rows exist, then tap 'Dry-Run Preview'.",
                "Encrypted PDF unlocks cleanly; multi-sheet XLSX exposes sheet picker; column/format detection advances cleanly to Step 3.",
                "High",
            ),
            (
                "TC-09-02", "Section 9", "Statement Import: Step 3 & 4 (Triage & Sandbox)",
                "Import Statement -> Step 3 ('3. Triage') & Step 4 ('4. Sandbox')",
                "Statement rows staged from TC-09-01 (including duplicates and uncategorized rows).",
                "Guided Stages: A · Bank & Card Charges | B · EMIs & Loans | C · Structured Income | D · Utilities & Bills (or 'Skip to Sandbox ->')\n"
                "Tabs: Ready Preview (N) | Uncategorized (N)\n"
                "Narration switches (persist raw narration separately in bank_narration; keeps Notes clean & excluded from FTS): 'Save raw bank narration' | 'Save raw bank narration (Uncategorized)'\n"
                "Chips: All | Dups | Inflow | Outflow | Group | Select | Reconcile ('Statement Closing Balance (Optional)' + 'Asset Service' tab)\n"
                "Actions: Remove Dups | Rules (N) | Load More Rows (+60) | Save & Exit | Reset Account / Reset All | Move Ready (N) to Ledger\n"
                "SandboxClassificationScreen: Category | Transfer / P2P | Asset Service (if Reconcile ON) | Ignore | 'Ledger Title Override (Optional)' | Title & Options",
                "1. Review Guided Triage stages A–D (or 'Skip to Sandbox ->'); check Stage B 'Auto-split Principal & Interest', Stage C 'Employer Sub-category', Stage D 'All'/'None' + utility preset chips & inline 'New Category' / 'Create Loan Account' dialogs.\n"
                "2. In 'Uncategorized (N)', test all filter chips (All, Dups, Inflow, Outflow, Group, Select, Reconcile), 'AUTO-CLASSIFIED BREAKDOWN' category chips, and bulk multi-select ('Select Visible (N)', 'Re-classify (N)' / 'Uncategorize', 'Classify (N)' / 'Ignore').\n"
                "3. Open a row -> 'SandboxClassificationScreen': test 'Category', 'Transfer / P2P', 'Asset Service' (with Reconcile ON + 'Capitalize Asset'), 'Ignore', 'Ledger Title Override (Optional)', and 'Title & Options' ('Rule Keyword' + 'Apply across all matching Sandbox rows').\n"
                "4. Toggle narration switches and verify raw narration is stored separately in 'Original Bank Narration' (keeping user Notes clean and excluding raw narration from FTS search), while 'Payment Rail' and 'Reference #' remain preserved.\n"
                "5. Test 'Check Dups' / 'Remove Dups', 'Re-run Rules', 'Save & Exit' -> reopen Sandbox (verify pdfPassword cleared on stage/reset), then 'Move Ready (N) to Ledger'.",
                "Triage and rules apply accurately across matching rows (respecting direction). Duplicates flagged and prevented. Payment Rail & Reference # persist cleanly; raw bank narration is stored in bank_narration only when enabled (excluded from FTS). pdfPassword is cleared after stage success/reset/onCleared.",
                "High",
            ),
            (
                "TC-09-03", "Section 9", "Import Holdings (Portfolio CSV / Excel / PDF)",
                "Wealth -> Top-bar 3-dot Overflow Menu -> 'Import Holdings (CSV)'",
                "Broker portfolio CSV/XLSX/PDF exists on device; Zerodha demat account exists.",
                "Picker: 'Choose Statement File' / 'Change Statement File' (CSV, Excel, PDF)\n"
                "HoldingImportMode (3): Update & Insert | Insert New Only | Update Existing Only\n"
                "Intent: Long-Term | Trading | Asset types (3): EQUITY | ETF | MUTUAL FUND\n"
                "Toggle: 'Pre-existing (Opening Balance)' (default ON)\n"
                "3. FIELD MAPPING: Symbol / Share Name * | Quantity * | Buy / Avg Price | Current Price (LTP) | Company Name (Opt) | Asset Class (Opt)\n"
                "Submit: 'Import <N> Holdings'",
                "1. Open 'Wealth' -> 3-dot -> 'Import Holdings (CSV)'.\n"
                "2. Select Zerodha and tap 'Choose Statement File'.\n"
                "3. Inspect all 3 'HoldingImportMode' options, 'Long-Term' vs 'Trading', asset type chips, and 'Pre-existing (Opening Balance)' (default ON).\n"
                "4. Verify '3. FIELD MAPPING' columns and preview rows.\n"
                "5. Tap 'Import <N> Holdings' and inspect Holdings list.",
                "Holdings import accurately under Zerodha with exact quantities and average prices according to the chosen import mode.",
                "Medium",
            ),
            (
                "TC-09-04", "Section 9", "Local Quick Backup & AES-256 Encrypted Backup",
                "Settings -> 'Backup & Cloud Sync' -> 'Local & Export' tab",
                "Transactions exist.",
                "Backup 1: Password Protection OFF -> 'Create Quick Backup' (.db)\n"
                "Backup 2: Password Protection ON -> 'Create Encrypted Backup' (.enc)\n"
                "List card actions: Refresh | Restore | Share | Delete | Max 5 rotation",
                "1. Open 'Settings' -> 'Backup & Cloud Sync'.\n"
                "2. With 'Password Protection' OFF, tap 'Create Quick Backup'.\n"
                "3. Toggle 'Password Protection' ON, enter password, and tap 'Create Encrypted Backup'.\n"
                "4. Under 'Saved Local Backups (X/5)', verify 'ENC' badge and Refresh/Restore/Share/Delete icons.",
                "Both snapshots create cleanly; encrypted backup displays 'ENC' badge; rotation caps at 5 local snapshots.",
                "High",
            ),
            (
                "TC-09-05", "Section 9", "Custom SAF Folder Auto-Backup & Export",
                "Settings -> 'Backup & Cloud Sync' -> 'Local & Export' tab -> 'Designated Workspace Folder' & 'External File Export & Restore'",
                "Device folder accessible via SAF.",
                "Actions: Choose / Change | Save to Folder Now | Scan | Export File | Restore File\n"
                "Subtitle: 'Automatic backups are unencrypted .db snapshots' | 'Last saved:' timestamp",
                "1. Tap 'Choose' (becomes 'Change') on 'Designated Workspace Folder' and select MoneyManager.\n"
                "2. Tap 'Save to Folder Now' and verify 'Last saved:' timestamp updates.\n"
                "3. Tap 'Scan' and verify snapshot appears under 'Detected Backups'.\n"
                "4. Toggle 'Daily Offline Auto-Backup (Keep 5)' ON/OFF.\n"
                "5. Test 'Export File' and 'Restore File' under 'External File Export & Restore'.",
                "Backups write cleanly without creating nested MoneyManager/MoneyManager/ subfolders; Scan detects saved snapshots.",
                "Medium",
            ),
            (
                "TC-09-06", "Section 9", "Google Drive Cloud Sync",
                "Settings -> 'Backup & Cloud Sync' -> 'Cloud Sync' tab -> 'Google Drive Cloud Backup'",
                "Google account available on device.",
                "Status pill: Connected | Disconnected\n"
                "Actions: Connect Google Drive | Backup Now to Drive (respects Password Protection switch) | Daily Auto-Backup ('Unencrypted' badge -> dialog 'Enable Unencrypted Auto-Backup?' -> 'Enable Anyway') | 'Show N more' / 'Show less' (>3 backups) | Disconnect",
                "1. Tap 'Connect Google Drive' and sign in -> confirm 'Connected' pill.\n"
                "2. Test 'Backup Now to Drive' with Password Protection ON and OFF.\n"
                "3. Toggle 'Daily Auto-Backup' to inspect 'Unencrypted' badge and 'Enable Anyway' confirmation dialog.\n"
                "4. If > 3 backups exist, verify 'Show N more' / 'Show less'.\n"
                "5. Inspect 'Financial Vault' summary card on 'Cloud Sync' tab, test Drive backup delete confirmation, and tap 'Disconnect' to confirm 'Disconnected' pill.",
                "Drive connects, uploads manual snapshot cleanly (encrypted when password ON), lists cloud backups, and disconnects without crashing.",
                "High",
            ),
            (
                "TC-09-07", "Section 9", "Restore Modes: Full Restore vs Smart Merge",
                "Settings -> 'Backup & Cloud Sync' -> 'Restore' -> 'Select Database Restore Mode'",
                "Valid backup snapshot exists (TC-09-04). Optional: prepare backup with modified linked-asset journal to test blocking guard.",
                "Mode 1: 'Smart Merge & Append Records' -> 'Compare & Merge Preview' dialog (hot apply, ZERO app restart)\n"
                "Version banners: Same snapshot version | Older backup | Backup from another device | Legacy unversioned backup\n"
                "Confirm button: 'Merge Changes' | 'Nothing to Merge' | 'Blocked (Use Restore)' (when blockingLinkedAssetCount > 0)\n"
                "Mode 2: 'Full Restore (Wipe & Replace)' (restarts app)",
                "1. Tap 'Restore' on a backup (enter password if .enc).\n"
                "2. Choose 'Smart Merge & Append Records' and inspect 'Compare & Merge Preview': version banner, 'New accounts', 'Updated / renamed accounts', 'New transactions', 'Updated transactions', 'Duplicates skipped'.\n"
                "3. (Guard test) With modified linked-asset journal (blockingLinkedAssetCount > 0), verify message '<N> modified linked-asset journal(s) cannot be merged safely. Use Full Restore instead.' and disabled 'Blocked (Use Restore)'.\n"
                "4. Run normal merge ('Merge Changes') -> confirm hot update with NO restart.\n"
                "5. Test 'Full Restore (Wipe & Replace)' -> confirm app restarts and lands on 'Trans'.\n"
                "6. (Legacy schema test) Restore a pre-movement_source backup -> verify set-based SQL classification assigns TRANSFER / INCOME_RULE / EXPENSE_LINK / MANUAL (incl. NULL notes) / SYSTEM, syncs room_master_table identity_hash on the same handle, and discards/wipes the candidate on upgrade or hash failure.",
                "Smart Merge previews exact diffs, blocks unsafe linked-asset merges, preserves parent/reversal/account-hierarchy links via two-pass repair, and applies hot with zero restart. Full Restore wipes cleanly, upgrades legacy movement_source rows safely with verified identity hash, and restarts.",
                "High",
            ),
            (
                "TC-09-08", "Section 9", "FY Snapshot Export & P&L Flows",
                "Backup & Cloud Sync -> 'Local & Export' tab -> 'Archive <FY> Snapshot (.db)' | Settings -> Maintenance & Reset -> 'Reset Transactions (Keep Accounts)' | Tax & Profit/Loss -> 'P&L & Flows'",
                "Ledger has historical transactions for a fiscal year.",
                "Export file naming: <fyLabelClean>_snapshot_<timestamp>.db (or .enc when Password Protection is ON)\n"
                "NOTE: CloseFiscalYearSheet / closeFiscalYearAndArchive is NOT wired to SettingsScreen UI; 'Reset Transactions (Keep Accounts)' wipes ALL transactions (incl. bad debt) while keeping accounts\n"
                "Flows path: Tax & Profit/Loss -> 'P&L & Flows' -> 'FISCAL YEAR CATEGORY FLOWS' ('Operating Revenue Streams', 'Operating Expenses')",
                "1. In 'Backup & Cloud Sync' -> 'Local & Export', tap 'Archive <FY> Snapshot (.db)' with Password Protection OFF (.db), then ON (.enc).\n"
                "2. Verify saved snapshot file name and readability (note: no standalone FY archive viewer exists here).\n"
                "3. Navigate to 'Tax & Profit/Loss' -> 'P&L & Flows' tab.\n"
                "4. Inspect 'FISCAL YEAR CATEGORY FLOWS' ('Operating Revenue Streams' and 'Operating Expenses').\n"
                "5. Verify Balance Sheet historical date lookups use closed FY snapshots when matching the calendar day (YEAR, DAY_OF_YEAR) and reject unreconstructable dates preceding the latest closed FY.",
                "Snapshot exports as .db (unencrypted) or .enc (encrypted) matching active Password Protection toggle. 'P&L & Flows' displays balanced operating revenue and expense flows without corrupting active ledger. Historical Balance Sheet lookups match closed FY snapshots accurately and reject unreconstructable dates.",
                "Medium",
            ),
            (
                "TC-09-09", "Section 9", "Statement Credit Repayment Debt-Status Sync & Active-Write Backup Snapshot",
                "Import Statement -> Step 4 (Sandbox Commit) | Settings -> 'Backup & Cloud Sync'",
                "An active 'Lent: Rohan' receivable of 2000 and a DEFAULTED 'Lent: Vikram' receivable of 1500 exist.",
                "CSV credit rows: +2000 mapped to 'Lent: Rohan' | +1500 mapped to 'Lent: Vikram'\n"
                "Quick Backup immediately after recording/committing transactions",
                "1. Stage and commit a credit statement row of 2000 mapped to 'Lent: Rohan' (bringing balance to 0.00).\n"
                "2. Stage and commit a credit statement row of 1500 mapped to DEFAULTED 'Lent: Vikram'.\n"
                "3. Open 'Wealth' -> 'Debts' and verify 'Lent: Rohan' flipped to SETTLED while 'Lent: Vikram' remains DEFAULTED.\n"
                "4. Immediately trigger 'Create Quick Backup' (.db) and restore/verify it includes the newly committed transactions cleanly.",
                "Credit statement imports synchronize linked debt/receivable statuses (ACTIVE -> SETTLED at 0.00 balance, DEFAULTED preserved). Quick Backup captures a WAL-consistent snapshot with all committed rows.",
                "High",
            ),
            (
                "TC-09-10", "Section 9", "Statement CSV Edge Cases: 2-Digit Years & Delimited Quotes",
                "Settings -> 'Import Bank Statement' -> Select CSV",
                "Prepare 3 test CSVs: (a) MM/dd/yy dates like '03/04/26', (b) comma CSV containing ';\"quoted text' in unquoted narration, (c) unclosed quote exceeding multiline limit.",
                "Case A: primary format MM/dd/yyyy with row '03/04/26' -> must parse as Mar 4, 2026 (NOT Apr 3)\n"
                "Case B: comma CSV with embedded semicolon + quote inside narration\n"
                "Case C: unclosed quote spanning MAX_MULTILINE_CSV_LINES -> rejected cleanly",
                "1. Import CSV (a) selecting date format 'MM/dd/yyyy' and inspect Step 3 dates -> verify '03/04/26' resolves to March 4, 2026 (primary 2-digit-year variant tried before dd/MM/yy).\n"
                "2. Verify invalid century / non-4-digit year values still fail strict yyyy validation.\n"
                "3. Import CSV (b) with embedded ';' and '\"' inside an unquoted narration -> verify rows stay properly framed (not merged across lines).\n"
                "4. Import CSV (c) with an unclosed multiline quote (and single-logical-line unclosed quote) -> verify import rejects loudly without staging partial rows.\n"
                "5. Blank-date header guard: include a repeated header row 'Narration,Debit,Credit' with blank date -> verify it is NOT appended to the pending transaction, while wrapped narration containing words like 'details' still merges.",
                "Selected month/day order is preserved for 2-digit-year inputs. Delimiter-scoped quote framing prevents cross-delimiter row corruption. Unclosed quotes fail loudly. Explicit amount-column headings are rejected while ordinary wrapped narrations stay eligible.",
                "High",
            ),
            (
                "TC-09-11", "Section 9", "Backup Non-Blocking Snapshot, Rollback Accuracy & Atomic Merge Preview",
                "Settings -> 'Backup & Cloud Sync' | FY Snapshot Export | Smart Merge Preview",
                "Existing database with transactions, valid .db/.enc backup for merge preview, and another FY export test.",
                "Checks:\n1. Quick Backup / SAF Export copies snapshot inside lock, then encrypts/streams OUTSIDE lock\n"
                "2. FY Snapshot Export uses withConsistentSnapshotLock\n"
                "3. Smart Merge Preview runs off Room's pooled connection inside a single read transaction (zero room_table_modification_log errors)\n"
                "4. Restore rollback failure message accurate when no prior snapshot exists",
                "1. Trigger encrypted 'Create Quick Backup' (.enc) and encrypted SAF Export; confirm UI remains responsive and backup decrypts/restores cleanly.\n"
                "2. Run 'Smart Merge' preview immediately followed by 'Archive <FY> Snapshot (.db)' and 'Stats' -> verify ZERO 'no such table: room_table_modification_log' errors occur.\n"
                "3. Confirm Smart Merge preview counts (accounts, updated tx, new tx, duplicates) match the committed database snapshot consistently.\n"
                "4. (Edge/Unit check) Verify restore error messaging only says 'Live state was rolled back' when a safety snapshot was actually restored, and stale -wal/-shm deletion failures preserve the safety snapshot.",
                "Backups, FY exports, and merge previews never corrupt Room's invalidation tracker (room_table_modification_log). Encryption/SAF I/O runs outside the DB lock. Merge preview reads one consistent snapshot.",
                "High",
            ),
            (
                "TC-09-12", "Section 9", "FY Archive Bad-Debt Retention & Non-Dismissible Progress Sheet",
                "Settings -> Maintenance & Reset -> 'Reset Transactions (Keep Accounts)' | Unit Test: FiscalYearArchiveEngineTest",
                "Active database contains at least one bad-debt write-off / recovery journal and historical transactions.",
                "NOTE (UI Gap): CloseFiscalYearSheet / closeFiscalYearAndArchive() is NOT currently wired in SettingsScreen.kt — 'Reset Transactions (Keep Accounts)' wipes ALL transactions including bad-debt journals\n"
                "Archive engine check (unit test): getAllBadDebtJournalIds() retained in protectedIds / freshProtected\n"
                "Progress sheet: FyOperationProgressSheet confirmValueChange allows ONLY Expanded (blocks swipe-dismiss)",
                "1. Run 'Reset Transactions (Keep Accounts)' on disposable data and verify FyOperationProgressSheet stays expanded (blocks swipe-dismiss) until completion.\n"
                "2. Verify in unit tests that FiscalYearArchiveEngine.closeFiscalYearAndArchive retains bad-debt write-off and recovery journals (getAllBadDebtJournalIds()).\n"
                "3. (Once CloseFiscalYearSheet is wired in UI) Repeat on-device and confirm bad-debt journals survive FY pruning without double-counting carry-forward.",
                "FyOperationProgressSheet cannot be accidentally dismissed mid-operation. Unit tests confirm FiscalYearArchiveEngine retains bad-debt write-off/recovery journals with accurate carry-forward math.",
                "High",
            ),
            (
                "TC-09-13", "Section 9", "Statement Narration Extraction, Smart Matching & Reference Dedup",
                "Import Statement -> Step 2 (Columns) -> Step 4 ('4. Sandbox')",
                "Prepare CSV rows with: (a) UPI/NEFT/IMPS/POS/ATM/NACH narrations, (b) same ref with formatting ('REF- 123456' vs '123456') across different dates, (c) reused ref with different amounts, (d) phone/account/card numbers with no rail context, (e) tagged ref > 48 chars.",
                "Match sources: LEARNED_RULE | HISTORY | LOAN_EMI | TRANSFER_GUARD | USER_TOKEN | KEYWORD\n"
                "Title modes: default MERCHANT_AND_CATEGORY (customTitle prioritized in preview example)\n"
                "SourceType stored as STATEMENT_IMPORT ('Statement Import')",
                "1. Import the prepared CSV and inspect payment rail tags, clean merchant titles, narration quality (CLEAR/UNCLEAR), and match source badges in Sandbox.\n"
                "2. Confirm 'REF- 123456' and '123456' with identical signed amount on different dates are flagged as duplicates.\n"
                "3. Confirm identical ref with DIFFERENT signed amount is NOT falsely blocked as a duplicate.\n"
                "4. Confirm untagged phone/account/card numbers without rail context are NOT extracted as primary reference, and tagged refs > 48 chars are rejected instead of truncated.\n"
                "5. Toggle 'LEDGER TITLE STYLE' chips ('Merchant · Category', 'Merchant Only', 'Category Only', 'Bank Narration') and confirm preview sample prioritizes any row with a custom title override.",
                "Narration extractor parses rails/merchants accurately without false numeric refs or silent >48-char truncation. Reference+signed-cent dedup handles normalization across dates while allowing reused refs with different amounts. Multi-tier matcher applies learned rules and consistent history before keywords.",
                "High",
            ),
            (
                "TC-09-14", "Section 9", "Statement 'Attach Ref' Metadata Link & Envelope Preservation",
                "Import Statement -> Step 4 ('4. Sandbox') -> 'Attach Ref'",
                "Existing manual transaction in Ledger with envelope allocations assigned; matching staged statement row with ref/rail/raw narration.",
                "Action button: 'Attach Ref'\n"
                "Active tab toggle: 'Save raw bank narration' (Ready Preview) vs 'Save raw bank narration (Uncategorized)' (Uncategorized)",
                "1. In Sandbox, find a duplicate/matched row linked to the existing manual transaction.\n"
                "2. With the active-tab raw narration switch OFF, tap 'Attach Ref' -> open the transaction in Ledger and confirm Reference # / Payment Rail attached while 'Original Bank Narration' was NOT saved.\n"
                "3. Repeat on another matched row with the active-tab raw narration switch ON and row narration allowed -> confirm 'Original Bank Narration' IS saved.\n"
                "4. Verify existing envelope allocations on the matched transaction remain intact (not cleared/deleted).",
                "'Attach Ref' respects both the active tab narration preference and per-row setting, stores metadata cleanly without duplicating the transaction, and preserves existing envelope allocations.",
                "High",
            ),
            (
                "TC-09-15", "Section 9", "Imported Transaction Detail & 'Edit & Save Import Rule' Sheet",
                "Bottom Bar -> 'Trans' -> Tap Statement-Imported Transaction -> Inline 'Edit & Save Rule' button",
                "At least one committed non-voided 2-leg STATEMENT_IMPORT transaction exists (ideally with envelope allocations, payment rail, ref #, and raw bank narration).",
                "Detail rows: 'Statement Import' | 'Payment Rail' | 'Reference #' | 'Original Bank Narration'\n"
                "Overflow Edit: 'Full Editor (Date/Amount/Splits)' (opens AddTransactionRoute)\n"
                "Sheet: 'Edit & Save Import Rule' | 'Transaction Title' | 'Match Keyword' | 'Transfer / Loan' | 'Search account or category' | 'Save Changes' | 'Cancel'",
                "1. Open a statement-imported transaction and verify 'Statement Import', 'Payment Rail', 'Reference #', and 'Original Bank Narration' render cleanly while redundant semantic leg notes are suppressed.\n"
                "2. Tap the inline 'Edit & Save Rule' button (NOT overflow 'Full Editor (Date/Amount/Splits)'): rename 'Transaction Title', edit 'Match Keyword', and switch category or choose 'Transfer / Loan'.\n"
                "3. Verify the source bank account is excluded from 'Transfer / Loan' choices (same-account transfer rejected).\n"
                "4. Tap 'Save Changes' (verify double-tap while busy shows busy feedback instead of silently closing/dropping edits).\n"
                "5. Confirm transaction updates cleanly, existing envelope allocations are preserved, and the saved merchant rule applies on the next import.",
                "Imported detail view cleanly separates metadata from Notes. 'Edit & Save Import Rule' prevents self-transfers, guards concurrent saves, preserves envelope allocations, and persists reusable merchant rules.",
                "High",
            ),
            (
                "TC-09-16", "Section 9", "Saved Import Rules Management Screen",
                "Import Statement -> Step 4 ('4. Sandbox') -> 'Rules (N)' ('Saved Import Rules')",
                "Statement rows staged in Sandbox (with or without existing saved merchant rules).",
                "Directions: 'Debit / Outflow' | 'Credit / Inflow'\n"
                "Targets: 'Category' | 'Transfer (Bank / Cash / Demat)'\n"
                "Actions: 'Save & Apply' | 'Re-apply All' | Search | Delete rule | Inline category/account creation",
                "1. Open 'Rules (N)' from Sandbox to launch 'Saved Import Rules'.\n"
                "2. Create a new keyword rule specifying direction ('Debit / Outflow' vs 'Credit / Inflow') and target ('Category' vs 'Transfer (Bank / Cash / Demat)'); also verify inline category/account creation.\n"
                "3. Tap 'Save & Apply' and verify matching staged Sandbox rows update immediately.\n"
                "4. Test search filtering, 'Re-apply All', and deleting a rule.\n"
                "5. Return to Sandbox and confirm updated match badges/counts reflect the rule changes.",
                "Saved merchant rules respect transaction direction, apply cleanly across Sandbox rows, persist across imports, and support search/re-apply/delete cleanly.",
                "Medium",
            ),
        ],
    ),
]


def copy_style(src, dst):
    if src.has_style:
        dst.font = copy(src.font)
        dst.fill = copy(src.fill)
        dst.border = copy(src.border)
        dst.alignment = copy(src.alignment)
        dst.number_format = src.number_format


# Labels that are sample user data, dynamic templates, or prose fragments rather than literal Compose text.
LABEL_IGNORE_PATTERNS = (
    r"\(N\)",
    r"\(X",
    r"\(\.\.\.\)",
    r"<[^>]+>",
    r"^(?:Cafes|Gold Chain|HDFC Regalia|Morning Coffee|Zerodha|Lent: (?:Rohan|Amit)|Loan: Apex Bank.*|ICICI|REF- 123456)$",
    r"^\+(?:1|7|31)d$",
    r"^(?:3|7|14)d before$",
    r"^Other \(N smaller categories\)$",
    r"^Account: All Accounts$",
    r"^FAB \($",
    r"^'?\(reveals$",
    r"^and disabled$",
    r"^s Back and$",
    r"^s P2P account naming:",
    r"^Move N existing",
    r"^N item\(s\)$",
    r"^Show N more$",
    r"^Save (?:Expense|Income|Transfer|Lend|Borrow|Pay EMI)$",
    r"^Confirm (?:Bonus Issue|Stock Split)$",
    r"^Rate per ",
    r"^03/04/26$",
    r"^AccountCategoryHubViewModel\.createCategory$",
    r"^Bad Debt Recovery Reserve$",
    r"^Repairs & Maintenance: Laptop$",
    r"^Review Sandbox \(N pending\)$",
    r"^no such table: room_table_modification_log$",
    r"^zzzzzz$",
    r"^Narration,Debit,Credit$",
    r"^QA-REG:",
    r"^bad debt write-off:$",
    r"^bad debt recovery:$",
    r"^details$",
    r"^DEFAULT_CHANNEL_ID$",
    r"^FORCE_(?:SAVED|UPLOADED|NOTIFIED)$",
    r"^Total Split: 100\.0%$",
    r"^\+[0-9,]+$",
    r"^\d+ matching transactions? \(\d+ skipped\)$",
    r"^Apply Backfill \(\d+ entr(?:y|ies)\)$",
    r"^Est\. interest saved: \.\.\.$",
    r"^Underfunded by \.\.\.$",
    r"^Skip transactions already linked\.\.\.$",
    r"^Salary \(INCOME\)$",
    r"^Safety Buffer$",
)


def verify_ui_labels(sections, repo_root: Path) -> list[tuple[str, str]]:
    """Cross-check literal single-quoted UI strings against app/src/{main,debug}/java/**/*.kt."""
    kt_dirs = [repo_root / "app" / "src" / "main" / "java", repo_root / "app" / "src" / "debug" / "java"]
    all_kt_lower = "\n".join(
        p.read_text(encoding="utf-8", errors="ignore").lower()
        for kt_dir in kt_dirs if kt_dir.exists()
        for p in kt_dir.rglob("*.kt")
    )
    ignore_re = [re.compile(pat, re.IGNORECASE) for pat in LABEL_IGNORE_PATTERNS]
    drift: dict[str, list[str]] = {}
    for _header, _label, rows in sections:
        for tc in rows:
            tid = tc[0]
            blob = f"{tc[3]}\n{tc[5]}\n{tc[6]}"
            for line in blob.splitlines():
                # Strip possessive/contraction apostrophes so they don't pair with real label quotes.
                sanitized = re.sub(r"(?<=[A-Za-z])'(?=[A-Za-z])", " ", line)
                # Match all quoted spans (incl. 1-2 char tokens like '<', '>', 'X') so quotes stay paired.
                for m in re.finditer(r"'([^'\n]{1,120})'", sanitized):
                    s = m.group(1).strip()
                    if len(s) < 3 or any(ch in s for ch in ("=", "<", ">", "|", "₹", "%")) or s.isdigit():
                        continue
                    if any(rx.search(s) for rx in ignore_re):
                        continue
                    if s.lower() not in all_kt_lower:
                        drift.setdefault(s, []).append(tid)
    return sorted((lbl, ",".join(sorted(set(tids)))) for lbl, tids in drift.items())


def build_companion_markdown(sections, total_tcs: int) -> str:
    lines = [
        "# Money Manager Manual QA Test Suite",
        "",
        f"Total Test Cases: **{total_tcs}** across **{len(sections)}** sections (Status reset to `Not Run`).",
        "",
        "## Summary",
        "",
        "| Section | Count | High | Medium | Low |",
        "|---|---:|---:|---:|---:|",
    ]
    for sec_header, sec_label, rows in sections:
        hi = sum(1 for r in rows if r[8] == "High")
        med = sum(1 for r in rows if r[8] == "Medium")
        lo = sum(1 for r in rows if r[8] == "Low")
        lines.append(f"| {sec_label} ({sec_header.split(': ', 1)[-1]}) | {len(rows)} | {hi} | {med} | {lo} |")
    lines.append("")
    for sec_header, _sec_label, rows in sections:
        lines.append(f"## {sec_header}")
        lines.append("")
        lines.append("| ID | Feature / Screen | Navigation Path | Priority | Expected Result |")
        lines.append("|---|---|---|---|---|")
        for r in rows:
            def esc(val: str) -> str:
                return str(val).replace("|", "\\|").replace("\n", "<br>")
            lines.append(f"| {r[0]} | {esc(r[2])} | {esc(r[3])} | {r[8]} | {esc(r[7])} |")
        lines.append("")
    return "\n".join(lines)


def export_pdf_summary(sections, total_tcs: int, xlsx_path: Path, md_out: str | None) -> None:
    convert_script = REPO_ROOT / "scripts" / "convert_md.py"
    if not convert_script.exists():
        print(f"[WARN] convert_md.py not found at {convert_script}; skipping PDF export.")
        return
    md_text = build_companion_markdown(sections, total_tcs)
    out_dir = xlsx_path.resolve().parent
    if md_out:
        md_path = Path(md_out).resolve()
        md_path.write_text(md_text, encoding="utf-8")
        cleanup = False
    else:
        tmp = tempfile.NamedTemporaryFile(
            mode="w", suffix=".md", prefix="MoneyManager_Manual_QA_Test_Suite_",
            dir=str(out_dir), delete=False, encoding="utf-8"
        )
        tmp.write(md_text)
        tmp.close()
        md_path = Path(tmp.name)
        cleanup = True
    try:
        cmd = [sys.executable, str(convert_script), str(md_path), "--format", "pdf", "--out-dir", str(out_dir)]
        res = subprocess.run(cmd, check=False, capture_output=True, text=True)
        if res.returncode != 0:
            print(f"[WARN] PDF export failed (exit {res.returncode}): {res.stderr.strip()}")
            return
        generated_pdf = out_dir / f"{md_path.stem}.pdf"
        target_pdf = out_dir / f"{xlsx_path.stem}.pdf"
        if generated_pdf.exists() and generated_pdf != target_pdf:
            if target_pdf.exists():
                target_pdf.unlink()
            generated_pdf.rename(target_pdf)
        print(f"PDF exported: {target_pdf}")
    finally:
        if cleanup and md_path.exists():
            md_path.unlink(missing_ok=True)


def parse_args():
    parser = argparse.ArgumentParser(description="Generate MoneyManager_Manual_QA_Test_Suite.xlsx")
    parser.add_argument("--xlsx", default=DEFAULT_XLSX_PATH, help="Path to target .xlsx workbook")
    parser.add_argument("--verify-labels", action="store_true", help="Cross-check single-quoted UI labels against Kotlin source")
    parser.add_argument("--strict-labels", action="store_true", help="Exit non-zero if --verify-labels reports unmatched labels")
    parser.add_argument("--export-pdf", action="store_true", help="Export companion PDF summary via scripts/convert_md.py")
    parser.add_argument("--md-out", default=None, help="Optional path to keep companion Markdown summary when using --export-pdf")
    return parser.parse_args()


def main():
    args = parse_args()
    xlsx_path = Path(args.xlsx)

    if args.verify_labels or args.strict_labels:
        drift = verify_ui_labels(SECTIONS, REPO_ROOT)
        if drift:
            print(f"[LABEL CHECK] {len(drift)} unmatched literal label(s):")
            for lbl, tids in drift:
                print(f"  [{tids}]  {lbl!r}")
            if args.strict_labels:
                sys.exit(2)
        else:
            print("[LABEL CHECK] 0 unmatched literal labels.")

    wb = openpyxl.load_workbook(xlsx_path)
    ws = wb["Test_Cases"]

    # Capture template styles from Row 2 (section header) and Row 3 / Row 4 (alternating data rows)
    sec_styles = [
        (copy(ws.cell(2, c).font), copy(ws.cell(2, c).fill), copy(ws.cell(2, c).border),
         copy(ws.cell(2, c).alignment), ws.cell(2, c).number_format)
        for c in range(1, 15)
    ]
    data_styles_odd = [
        (copy(ws.cell(3, c).font), copy(ws.cell(3, c).fill), copy(ws.cell(3, c).border),
         copy(ws.cell(3, c).alignment), ws.cell(3, c).number_format)
        for c in range(1, 15)
    ]
    data_styles_even = [
        (copy(ws.cell(4, c).font), copy(ws.cell(4, c).fill), copy(ws.cell(4, c).border),
         copy(ws.cell(4, c).alignment), ws.cell(4, c).number_format)
        for c in range(1, 15)
    ]
    sec_row_height = ws.row_dimensions[2].height or 24

    def apply_style(cell, tpl):
        font, fill, border, alignment, num_fmt = tpl
        cell.font = copy(font)
        cell.fill = copy(fill)
        cell.border = copy(border)
        cell.alignment = copy(alignment)
        cell.number_format = num_fmt

    # Unmerge old SECTION headers and clear rows 2..max_row
    for mrange in list(ws.merged_cells.ranges):
        ws.unmerge_cells(str(mrange))
    old_max = ws.max_row
    for r in range(2, old_max + 1):
        for c in range(1, 15):
            ws.cell(r, c).value = None

    # Rebuild Test_Cases cleanly (ALL rows reset to 'Not Run')
    cur_row = 2
    section_bounds = []  # (start_row, end_row)
    total_written = 0

    for sec_header, _sec_label, rows in SECTIONS:
        # Section header row
        ws.cell(cur_row, 1, value=sec_header)
        for c in range(1, 15):
            apply_style(ws.cell(cur_row, c), sec_styles[c - 1])
        ws.merge_cells(start_row=cur_row, start_column=1, end_row=cur_row, end_column=14)
        ws.row_dimensions[cur_row].height = sec_row_height
        cur_row += 1

        sec_start = cur_row
        for idx, tc in enumerate(rows):
            tid, sec_lbl, feature, nav, pre, ex, steps, exp, prio = tc
            tpl_list = data_styles_odd if idx % 2 == 0 else data_styles_even

            vals = [tid, sec_lbl, feature, nav, pre, ex, steps, exp, prio, "Not Run", None, None, None, None]
            for c, val in enumerate(vals, start=1):
                cell = ws.cell(cur_row, c, value=val)
                apply_style(cell, tpl_list[c - 1])

            # Ensure wrapped text alignment for readable multi-line cells
            max_lines = max(
                len(str(nav).splitlines()),
                len(str(pre).splitlines()),
                len(str(ex).splitlines()),
                len(str(steps).splitlines()),
                len(str(exp).splitlines()),
                math.ceil(len(str(ex)) / 42),
                math.ceil(len(str(steps)) / 52),
                math.ceil(len(str(exp)) / 46),
            )
            ws.row_dimensions[cur_row].height = max(60, min(380, max_lines * 14 + 14))
            cur_row += 1
            total_written += 1

        sec_end = cur_row - 1
        section_bounds.append((sec_start, sec_end))

    final_max_row = cur_row - 1

    # Fix Status DataValidation to cover J2:J{final_max_row}
    ws.data_validations.dataValidation.clear()
    dv = DataValidation(type="list", formula1='"Not Run,Pass,Fail,Blocked,Skipped"', allow_blank=True)
    dv.add(f"J2:J{final_max_row}")
    ws.add_data_validation(dv)

    # Fix FreezePanes to header row
    ws.freeze_panes = "A2"

    # Ensure column D (Navigation Path) has a comfortable width
    if not ws.column_dimensions["D"].width or ws.column_dimensions["D"].width < 30:
        ws.column_dimensions["D"].width = 32.0

    # Update Dashboard formulas for Sections 1..9 (rows 5..13)
    dash = wb["Dashboard"]
    for i, (s_start, s_end) in enumerate(section_bounds):
        dr = 5 + i
        dash.cell(dr, 3, value=f"=COUNTA(Test_Cases!$A${s_start}:$A${s_end})")
        dash.cell(dr, 4, value=f'=COUNTIF(Test_Cases!$J${s_start}:$J${s_end},"Not Run")')
        dash.cell(dr, 5, value=f'=COUNTIF(Test_Cases!$J${s_start}:$J${s_end},"Pass")')
        dash.cell(dr, 6, value=f'=COUNTIF(Test_Cases!$J${s_start}:$J${s_end},"Fail")')
        dash.cell(dr, 7, value=f'=COUNTIF(Test_Cases!$J${s_start}:$J${s_end},"Blocked")')
        dash.cell(dr, 8, value=f'=COUNTIF(Test_Cases!$J${s_start}:$J${s_end},"Skipped")')
        dash.cell(dr, 9, value=f"=IF(C{dr}=0,0,(E{dr}+F{dr}+G{dr}+H{dr})/C{dr})")

    wb.save(xlsx_path)

    # Verification pass
    wb2 = openpyxl.load_workbook(xlsx_path, data_only=False)
    ws2 = wb2["Test_Cases"]
    dash2 = wb2["Dashboard"]
    merged = sorted(str(r) for r in ws2.merged_cells.ranges)
    status_counts = {}
    empty_cells = 0
    tc_rows = 0
    for r in range(2, ws2.max_row + 1):
        tid = str(ws2.cell(r, 1).value or "").strip()
        if tid.startswith("TC-"):
            tc_rows += 1
            st = str(ws2.cell(r, 10).value or "").strip()
            status_counts[st] = status_counts.get(st, 0) + 1
            for c in range(1, 11):
                if not str(ws2.cell(r, c).value or "").strip():
                    empty_cells += 1
    issues_rows = sum(
        1 for r in range(1, wb2["issue not in sequene"].max_row + 1)
        if any(wb2["issue not in sequene"].cell(r, c).value for c in range(1, wb2["issue not in sequene"].max_column + 1))
    )

    print(f"Total TC rows: {tc_rows} (max_row={ws2.max_row})")
    print(f"Status counts: {status_counts}")
    print(f"Empty required cells (cols 1-10): {empty_cells}")
    print(f"issue not in sequene non-empty rows: {issues_rows}")
    print(f"Merged SECTION ranges ({len(merged)}): {merged}")
    print(f"DataValidations: {[(str(d.sqref), d.type, d.formula1) for d in ws2.data_validations.dataValidation]}")
    print(f"FreezePanes: {ws2.freeze_panes}")
    print("Dashboard formulas:")
    for r in range(5, 15):
        print(f"  R{r:02d}: {dash2.cell(r,1).value} | {dash2.cell(r,3).value} | {dash2.cell(r,4).value} | {dash2.cell(r,5).value}")

    if args.export_pdf:
        export_pdf_summary(SECTIONS, total_written, xlsx_path, args.md_out)


if __name__ == "__main__":
    main()
