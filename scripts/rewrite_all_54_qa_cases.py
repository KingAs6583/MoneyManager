"""Rebuild & sync MoneyManager_Manual_QA_Test_Suite.xlsx with live Compose UI labels,
full option/branch/validation combinations, and Phases 1-7 + QA Batch 3 / Single-Source
Asset-Loan / Multi-Leg / Review Remediation coverage (62 TCs).

- Keeps code-unaffected Pass rows as Pass (preserving Actual Result, Tested By, Test Date, Bug ID / Notes).
- Resets Pass rows affected by code changes back to Not Run.
- Adds new TC rows for uncovered flows: TC-02-08, TC-04-11, TC-04-12, TC-04-13, TC-05-07, TC-05-08, TC-06-05, TC-08-06, TC-08-07, TC-08-08, TC-09-09 (65 TCs total).
- Preserves existing template styles, borders, colors, and column widths.
- Recalculates all 9 merged SECTION header rows, Dashboard COUNTA/COUNTIF formulas, Status DataValidation, and FreezePanes (A2).
- Leaves the 'issue not in sequene' tab and MoneyManager_Manual_QA_Test_Suite.pdf untouched.
"""
from copy import copy
import math
import openpyxl
from openpyxl.worksheet.datavalidation import DataValidation

XLSX_PATH = "MoneyManager_Manual_QA_Test_Suite.xlsx"

# Previously-Pass rows touched by Phases 1-7 + subsequent QA/review fixes -> reset to Not Run
RESET_TO_NOT_RUN = {
    "TC-02-02", "TC-02-03", "TC-02-04", "TC-02-07",
    "TC-03-01", "TC-03-03", "TC-03-04", "TC-03-05",
    "TC-04-01", "TC-04-02", "TC-04-03", "TC-04-04",
    "TC-04-05", "TC-04-06", "TC-04-07", "TC-04-08", "TC-04-10",
    "TC-05-01", "TC-05-02", "TC-05-03", "TC-05-04", "TC-05-05",
    "TC-06-01",
    "TC-07-01", "TC-07-02", "TC-07-03",
    "TC-08-05",
    "TC-09-04",
}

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
                "2. Verify slide 1 ('Track Every Spend & Income'), slide 2 ('Plan with Virtual Envelopes'), and slide 3 ('100% Private & Offline').\n"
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
                "Lands on 'Trans' with HDFC Bank (₹50,000) and Cash (₹5,000) created via balanced Opening Balances Equity entries. Biometric lock preference is enabled when BiometricStatus.AVAILABLE; on devices without biometrics, setup silently skips enabling lock without crashing.",
                "High",
            ),
            (
                "TC-01-03", "Section 1", "Onboarding Restore Local / Drive Backup",
                "Onboarding -> Quick Setup -> 'Already have a backup?' -> 'Local Folder' | 'Google Drive'",
                "A valid .db or .enc backup exists inside Documents/MoneyManager (or Backups/ subfolder).",
                "Backup Sources: Local Folder | Google Drive\nFolder Hint: Documents/MoneyManager\nEncrypted (.enc) test: wrong password -> correct password",
                "1. On 'Quick Setup', locate 'Already have a backup?' card and confirm both 'Local Folder' and 'Google Drive' buttons appear.\n"
                "2. Tap 'Local Folder' and select Documents/MoneyManager (also test selecting a Backups/ subfolder directly).\n"
                "3. Wait for 'Scanning folder for backups...' and confirm ONLY the single latest backup is displayed (detectedBackups.first()).\n"
                "4. Tap 'Restore' on an .enc backup: first enter a wrong password, then the correct password in 'Enter Backup Password' dialog.\n"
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
                "6. Return to Accounts list and inspect sections and Zerodha row.",
                "Bank & Cash appear under 'Cash & Banks'; Brokerage/Demat appears under 'Investments & Other Accounts'. Zerodha displays the 'Excluded from Net Worth' pill and 'Tracking only' caption with balanced spacing, and is excluded from Net Worth totals.",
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
                "Card 3-dot options: Edit | View Ledger | Import Statement (Bank/CC only) | Archive\n"
                "Archived Items tabs: Accounts (X) | Categories (X) | Envelopes (X)\n"
                "Alt path: Settings -> Maintenance & Reset -> Archived Accounts & Envelopes",
                "1. On 'Accounts' tab, search 'ICICI' and verify live filtering.\n"
                "2. Clear search, tap 3-dot menu on ICICI Savings, and confirm options ('Edit', 'View Ledger', 'Import Statement' for Bank/CC, 'Archive').\n"
                "3. Tap 'Archive' -> confirm in 'Archive Account' dialog (also verify 'Archive Account' exists in Edit screen overflow & bottom button).\n"
                "4. Confirm ICICI Savings disappears from active Accounts.\n"
                "5. Open top-bar 3-dot -> 'Archived Items' -> 'Accounts (X)' tab -> tap 'Restore'.",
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
                "6. Open Edit on an archived Income category (with Stealth Display Percentage != 100): confirm stored type ('Income') and 'displayPercentage' load once without resetting pending user edits on background tree updates.",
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
                "5. Tap 'Restore' on one item.",
                "All 3 tabs display accurate counts, live search filters results, and tapping 'Restore' returns the item immediately to its active list.",
                "Medium",
            ),
            (
                "TC-02-07", "Section 2", "Category Details -> Envelope Rules (Expand & Scroll)",
                "Accounts -> 'Categories' -> Tap 'Monthly Salary' (and compare an Expense parent category)",
                "'Monthly Salary' (Income) and 'Dining' (Expense parent with 'Cafes' subcategory + direct tx) exist.",
                "Period chips: Month | This FY | All Time\n"
                "Conditional sections: SPEND SHARE (Expense only when > 0% spend share) | Subcategories (parent w/ children) | Direct Transactions (parent w/ direct tx) vs Transactions (leaf) | Envelope Allocation Rules (clickable card)",
                "1. Open Category Detail for 'Monthly Salary' (Income) and switch 'Month', 'This FY', 'All Time'.\n"
                "2. Confirm 'SPEND SHARE' is NOT rendered for Income categories (nor for Expense categories with 0% spend share).\n"
                "3. Tap the 'Envelope Allocation Rules' card (no separate add button).\n"
                "4. Confirm 'EnvelopeRulesScreen' opens with 'Monthly Salary' expanded and scrolled into view while all other categories remain visible.\n"
                "5. Repeat Detail check on 'Dining' (Expense parent with spend > 0%) to confirm 'SPEND SHARE', 'Subcategories', and 'Direct Transactions' appear.",
                "Conditional sections match category type (Income vs Expense, Parent vs Leaf). Tapping 'Envelope Allocation Rules' expands 'Monthly Salary' and scrolls it into view without filtering out other categories.",
                "Medium",
            ),
            (
                "TC-02-08", "Section 2", "Account Detail ALL_TIME Pagination & Carry-Over Balance",
                "Bottom Bar -> Accounts -> Tap an account with > 0 transactions (ideally > 200 for cap check)",
                "Account exists with historical transactions across multiple months.",
                "View modes: Month / Period (shows SQLite carry-over balance) | All Time (initial cap = 200 rows)\n"
                "Known UI Gap: AccountDetailViewModel.loadMoreTransactions() & hasMore are NOT yet wired to a 'Load More' button in AccountDetailScreen.kt",
                "1. Open an account's Detail screen.\n"
                "2. On default period mode (Month), verify opening/carry-over balance matches prior-month ending balance.\n"
                "3. Tap the 'All Time' chip and confirm no carry-over header row is shown and transactions render smoothly (capped at 200 rows).\n"
                "4. If > 200 transactions exist, inspect bottom of list for a 'Load More' button (document current absence as known UI gap).",
                "Period mode displays accurate SQLite carry-over balance; 'All Time' hides carry-over and loads up to 200 rows without jank. NOTE: No UI button currently triggers loadMoreTransactions() when hasMore is true.",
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
                "Purpose / Classification (4): Spending / Expense | Savings Goal | Asset Reserve | Debt Payoff\n"
                "Month-End Handling: Accumulate / Retain (default) | Sweep to Pool\n"
                "Normal: Groceries | Purpose: Spending / Expense | Monthly Budget Target (₹): 8000 | Cap Amount: 10000 | Starting Balance: 0 | Month-End: Sweep to Pool | Protected: OFF\n"
                "Protected: Emergency Fund | Cap: 0 | Month-End: Accumulate / Retain | Protected: ON",
                "1. Open 'Accounts' -> 'Envelopes' tab -> tap FAB (+) -> 'Create Budget Envelope'.\n"
                "2. Verify all 4 'Envelope Purpose / Classification' options (no 'Monthly Need').\n"
                "3. Confirm 'Month-End Handling' defaults to 'Accumulate / Retain'.\n"
                "4. Create 'Groceries' ('Spending / Expense', 'Monthly Budget Target (₹)' = 8000, 'Cap Amount / Max Allocation Limit (₹) (Optional)' = 10000, 'Starting Balance Allocation (₹) (Optional)' = 0, 'Sweep to Pool') -> 'Create Envelope'.\n"
                "5. Create 'Emergency Fund' with 'Protected Reserve Envelope' ON and 'Accumulate / Retain'.",
                "Both envelopes save atomically (including optional starting balance). 'Emergency Fund' displays gold text pill 'PROTECTED' (plus 'SINKING FUND' or 'MONTHLY RESET' badges, no lock icon).",
                "High",
            ),
            (
                "TC-03-02", "Section 3", "Create Savings Goal Envelope & Cap Progress",
                "Bottom Bar -> Accounts -> 'Envelopes' tab -> FAB (+)",
                "Envelopes tab open (Goals created via CreateEnvelopeRoute).",
                "Envelope Name: Vacation Fund\n"
                "Envelope Purpose / Classification: Savings Goal\n"
                "Monthly Budget Target (₹): blank (0 -> progress falls back to capAmount)\n"
                "Cap Amount / Max Allocation Limit (₹) (Optional): 50000\n"
                "Starting Balance Allocation (₹) (Optional): 10000\n"
                "Month-End Handling: Accumulate / Retain",
                "1. Open 'Accounts' -> 'Envelopes' tab -> tap FAB (+) -> 'Create Budget Envelope'.\n"
                "2. Enter 'Envelope Name' = Vacation Fund and pick 'Savings Goal'.\n"
                "3. Leave 'Monthly Budget Target (₹)' blank; set 'Cap Amount / Max Allocation Limit (₹) (Optional)' = 50000 and 'Starting Balance Allocation (₹) (Optional)' = 10000.\n"
                "4. Tap 'Create Envelope' and inspect card on Envelopes tab.\n"
                "5. (Variant) Edit to set a non-zero Monthly Budget Target and confirm progress bar switches basis.",
                "Vacation Fund displays 'GOAL' badge and ₹10,000 / ₹50,000 (20%) progress bar falling back cleanly to capAmount when Monthly Budget Target is 0/blank, with no double-counting.",
                "Medium",
            ),
            (
                "TC-03-03", "Section 3", "Move Funds & Protected Anti-Stealing Policy",
                "Accounts -> 'Envelopes' tab -> Card 'Move' button (or Detail 3-dot -> 'Transfer to Another Envelope')",
                "Emergency Fund (Protected) has >= ₹5,000; Groceries (Normal) has >= ₹2,000.",
                "Sheet Quick Chips: +₹500 | +₹1000 | +₹2000 | Max Balance\n"
                "Case A (Protected source transfer): From Emergency Fund -> To Groceries\n"
                "Case B (Normal source transfer): From Groceries -> To Wants | ₹1,000\n"
                "Case C (Protected Expense): Trans -> FAB -> Expense linked to Emergency Fund",
                "1. On 'Envelopes' tab, tap 'Move' on Emergency Fund (Protected) and verify source picker is disabled with red text 'Anti-stealing policy: This reserve envelope is protected. Funds cannot be transferred out of it.' and 'Transfer Funds' button disabled.\n"
                "2. Tap 'Move' on Groceries (Normal), test quick chips (+₹500, +₹1000, +₹2000, Max Balance), select destination, test swap/clear selection to reverse direction while verifying self-transfer is blocked, and tap 'Transfer Funds'.\n"
                "3. Go to 'Trans' -> FAB -> Expense, select 'Emergency Fund' as Budget Envelope, and attempt to save -> verify 'Protected Reserve Envelope' confirmation dialog with 'Use Envelope' button.",
                "Inter-envelope transfer HARD-BLOCKS moving funds out of a Protected envelope. Normal transfers succeed immediately, respect quick chips, and allow reversing direction via swap/clear while preventing same-envelope self-transfer. Expense from a Protected envelope shows the confirmation override dialog ('Use Envelope'). Sheet stays bounded without clipping.",
                "High",
            ),
            (
                "TC-03-04", "Section 3", "Create Income Allocation Rules (% Split, Fixed, Priority)",
                "Settings -> Automation & Rules -> 'Envelope Allocation Rules' (or Envelopes -> 'Auto-Rules ›' / 'Income Rules ›' / Accounts 3-dot -> 'Budget & Envelope Rules')",
                "Income category 'Monthly Salary' and envelopes Bills, Wants, Emergency Fund exist.",
                "Modes: Percentage Split (%) | Fixed Amount (₹)\n"
                "Rule 1: Monthly Salary -> Bills | 50% | Priority: 1\n"
                "Rule 2: Monthly Salary -> Wants | 30% | Priority: 2\n"
                "Rule 3: Monthly Salary -> Emergency Fund | 20% | Priority: 3 | Cap Spillover Overflow Envelope (Optional): Wants\n"
                "Validation checks: Priority = 0 (rejected) | Self-spillover (target == spillover, rejected)",
                "1. Open 'Envelope Allocation Rules' and tap 'New Rule'.\n"
                "2. Test validation: try 'Rule Priority (1 = Highest / Evaluated First)' = 0 and try setting 'Cap Spillover Overflow Envelope (Optional)' equal to Target Envelope -> confirm both rejected.\n"
                "3. Verify 'Allocation Mode' supports both 'Percentage Split (%)' and 'Fixed Amount (₹)' (labels switch between 'Allocation Percentage (%)' and 'Fixed Deduction Amount (₹)').\n"
                "4. Create Rules 1–3 via 'Create Rule'.\n"
                "5. Open Envelope Detail -> '+ Add Rule' and confirm the envelope is pre-selected (not forced to first income category).\n"
                "6. Inspect archived-spillover edit preservation on an existing rule.",
                "All valid rules save and header shows 'Total Split: 100.0%' with '#1/#2/#3' priorities. Priority < 1 and self-spillover are blocked. Launching from Envelope Detail pre-selects that envelope. Edit screen saves via 'Save Rule Changes'.",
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
                "Collapsible 'Tax / TDS': 'Paycheck Tax (TDS)' slabs 0%, 5%, 10%, 20%, 30% (test 0% and 10% + Tax Account)\n"
                "Title / Payee: Acme Corp Salary | Notes (Optional): April payroll",
                "1. Open 'Trans' -> FAB (+) -> '+ Income'.\n"
                "2. Enter Amount = 100000, 'Deposit Account' = HDFC Bank, 'Income Category' = Monthly Salary, Title = Acme Corp Salary.\n"
                "3. Expand 'Tax / TDS', inspect 'Paycheck Tax (TDS)' chips (0%, 5%, 10%, 20%, 30%), optionally apply TDS + Tax Account.\n"
                "4. Inspect 'Auto-Allocation Preview' (pre-save) and tap 'Save Income'.\n"
                "5. Confirm no redundant post-save allocation snackbar is required since preview already displayed exact splits.\n"
                "6. Edit saved income (including a TDS variant) -> verify it opens the transaction editor (NOT the tax withholding account editor), change Amount to 120000 (verify taxAccountId prefill if TDS was set) -> tap 'Update Income'.",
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
                "6. Tap 'Save Expense' and re-open Edit to verify taxAccountId prefills cleanly.\n"
                "(Note: 'Linked Capital Asset (Optional)' only shows when launched via Asset Service.)",
                "Expense saves cleanly; tax rate applies to base amount only while fee stays separate/untaxed. Editing preserves tax account prefill. Note: 'Fee / Making Charges (Optional)' currently renders for all normal expenses.",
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
                "2. Inspect 'Inflow', 'Outflow', and 'Net' on the month summary bar.\n"
                "3. Toggle filter chips: 'All', 'Transactions', 'Recurring', 'Due Dates'.\n"
                "4. Tap a day cell containing entries to open Day Detail sheet and verify grouped sections + 'Add' button.",
                "Calendar grid displays accurate +/- figures and month summary bar totals. Day Detail shows grouped items for that date cleanly with 'Add' shortcut (no summary pills inside Day Detail sheet).",
                "Medium",
            ),
            (
                "TC-04-05", "Section 4", "Recurring Rules (Auto-Post & Manual Confirm/Skip)",
                "Settings -> 'Scheduled Transactions & Rules' -> 'Scheduled Rules' -> FAB (+)",
                "HDFC Bank and Rent expense category exist.",
                "Types: Expense | Income | Transfer\n"
                "Frequencies (6): Daily | Weekly | Bi-Weekly | Monthly | Quarterly | Yearly\n"
                "Rule Title: Monthly Rent | Amount (₹): 15000 | Pay From (Bank / Cash): HDFC Bank | Expense Category: Rent | Budget Envelope (Optional): Bills\n"
                "Auto-Post Transaction: DEFAULTS TO ON (toggle OFF for manual confirm/skip)",
                "1. Open 'Settings' -> 'Scheduled Transactions & Rules' ('Scheduled Rules') -> FAB (+) -> 'Create Recurring Rule'.\n"
                "2. Verify type chips ('Expense', 'Income', 'Transfer') and all 6 frequency chips.\n"
                "3. Fill 'Rule Title' = Monthly Rent, 'Amount (₹)' = 15000, accounts/category, 'Budget Envelope (Optional)' = Bills, 'Start / Next Due Date', 'Monthly'.\n"
                "4. Toggle 'Auto-Post Transaction' OFF (note: starts ON by default) and tap 'Save Recurring Rule'.\n"
                "5. Under 'Due for Confirmation (N)', test 'Confirm & Post' and 'Skip Cycle'.\n"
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
                "4. Toggle 'Enable Tax Calculation', test 'Exclusive (+ Tax)' vs 'Inclusive (In Total)' and 'Custom Rate' ('Tax Rate (%) *'), select 'Tax Account *', and tap 'Save Template'.\n"
                "5. Tap saved template -> on 'Confirm Booking' sheet test editable Amount + quick-add chips, verify 'Debit:'/'Credit:'/'Tax Split', and book.\n"
                "6. Loan-linked template check: change destination account away from linked loan and verify debtLoanId clears consistently (same-account re-select retains it, including inactive/settled loans with Clear action visible); confirm tax settings are never silently ignored on loan-linked booking.",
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
                "3. Long-press 2 uniform non-voided Expense rows: verify 'Select All', 'Change Category', 'Void Selected', 'Delete Selected'.\n"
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
                "5. Tap 'Save Income' on desired fixture.",
                "Fixture A shows ONLY Bills ₹50k, Wants ₹30k, Emergency ₹20k (no spillover/Free Cash rows). Fixture B shows '  ↳ Spillover: <name>' only on overflow. Fixture C shows 'Free Cash (Unallocated)' only when unallocated funds remain. Child shows inherited preview.",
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
                "Bottom Bar -> Trans -> FAB (+) -> Multi-Leg Journal Entry",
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
                "1. Open 'Trans' tab and verify Search bar is accessible directly in the top bar; search by title/category.\n"
                "2. Open Ledger filter/view to display Voided transactions and confirm voided entries (and reversals) are clearly labeled.\n"
                "3. Open Allocation Rules -> tap FAB (+) -> 'New Rule' and confirm Category field starts unselected (no default category pre-selected).",
                "Top-bar search filters accurately with debounced updates. Voided transactions are inspectable directly from Ledger. New Rule FAB opens without pre-selecting any default category.",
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
                "Principal: 500000 | Rate (% p.a.): 9.5 | Tenure chips: 1 Yr–20 Yrs (60 mo) | Due Day of Month\n"
                "Method chips: Reducing Balance | Flat Rate (shows 'Effective Reducing APR: ~X.XX% p.a.')\n"
                "EMI override: editable 'Monthly EMI (₹)' + 'Use Auto' | Optional 'COLLATERAL / SECURITY' switch\n"
                "DEPOSITED TO (DESTINATION ACCOUNT): HDFC Bank",
                "1. Open 'Wealth' -> 'Debts' -> FAB (+) -> '+ Bank Loan' -> 'Record Bank Loan'.\n"
                "2. Verify Step 1 choices, select 'Bank Loan', enter 'Bank / Institution Name' = Car Loan.\n"
                "3. Test 'New (Updates Bank)' vs 'Existing (Opening)' and 'Reducing Balance' vs 'Flat Rate' (check Effective Reducing APR).\n"
                "4. Test tenure chips, 'Due Day of Month', manual EMI override + 'Use Auto', and optional 'COLLATERAL / SECURITY'.\n"
                "5. Pick 'DEPOSITED TO (DESTINATION ACCOUNT)' = HDFC Bank and tap 'Save Loan Setup'.\n"
                "6. Async prefill guard: when editing a loan, verify the name field stays non-editable and Save is disabled until async prefill finishes.",
                "Car Loan saves with accurate 'REMAINING LIABILITY', 'Monthly EMI', 'Repaid', and 'Interest' figures on Loan Detail. Flat Rate shows accurate effective APR. Async prefill prevents saving/editing stale loan name prematurely.",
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
                "7. Open the saved EMI from Ledger -> tap Edit -> confirm LoanTransactionRoute preserves journalId, loads existing payment fields, and updates in place without creating a second repayment.",
                "EMI reduces 'REMAINING LIABILITY' (capped at remaining), posts interest to chosen category (or default if blank), and reduces HDFC Bank by total cash paid. 'Top-Up' allows increasing principal without repayment cap. Editing an existing EMI updates that journal instead of duplicating it.",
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
                "2. Tap 'Person / Counterparty' -> 'Add New Person' -> create 'Amit'.\n"
                "3. Verify 4 tabs ('Lend', 'Receive', 'Borrow', 'Pay Back') scroll cleanly with no ellipsis.\n"
                "4. Enter 5000, 'Pay From Account' = HDFC Bank, optional 'Due Date (Optional)' = +30 days, and tap 'Save Lend'.\n"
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
                "4. Tap 'Receive Payment' -> verify in-place 'Receive Repayment' sheet opens (partial ₹1,000 into HDFC Bank -> 'Confirm Repayment Transaction').\n"
                "5. Open 3-dot overflow -> 'Write Off Bad Debt' -> confirm 'Write Off' -> reopen overflow -> 'Recover Bad Debt' -> enter 500 into HDFC Bank -> 'Record Recovery'.\n"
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
                "4. Verify Cash & Banks 3-dot menus do NOT contain 'Pay Bill'.",
                "Card 3-dot always prefills HDFC Regalia and due amount; header 'Pay Bill' prefills only for single card; Cash & Banks omit 'Pay Bill'.",
                "High",
            ),
            (
                "TC-05-07", "Section 5", "Single-Source Asset + Loan Routing & Independent Lender Naming",
                "Wealth -> 'Assets' -> FAB (+) ('Capitalize Physical Asset') | Debts -> FAB (+) ('Bank Loan')",
                "HDFC Bank exists.",
                "Modes: Full Cash | Full Loan | Down Payment + Loan (Split) | Pre-Owned (Opening Balance)\n"
                "Naming: 'Loan: Apex Bank - Sedan', second loan from same lender: 'Loan: Apex Bank - Sedan (2)'\n"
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
                "3. Pick 'GOLD' -> verify auto-defaults ('Grams', '24K'). Enter 'Gold Chain', Cost 70000, Qty 10, 'Frictional Costs' = 5000.\n"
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
                "Gold Chain rate: 'Update Rate' -> 'Update Market Rate' sheet -> 'Rate per Grams' -> 'Save Rate'",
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
                "Gross Sale Price (₹): 55000 | Commission / Selling Fees (₹) (Optional): 0 (also test > 0 on Scrapped/Donated)\n"
                "Deposit Net Proceeds To: HDFC Bank | Disposal Notes (Optional): Sold to colleague\n"
                "Confirm button: 'Confirm Sale' (Sold) | 'Confirm Disposal' (Scrapped/Donated)",
                "1. Tap 'Liquidate' on Laptop card.\n"
                "2. Check all 3 'Disposal Type' chips and 'Commission / Selling Fees (₹) (Optional)'.\n"
                "3. Select 'Sold / Sold to Buyer', Gross = 55000, HDFC Bank, note, and tap 'Confirm Sale' -> confirm dialog.\n"
                "4. Verify Ledger entry and tap disposed Laptop card to open 'AssetHistoryScreen'.",
                "HDFC Bank increases by net proceeds; disposal loss posts to 'Loss on Asset Disposal' with rounded balanced legs. Disposed asset opens 'AssetHistoryScreen' (NOTE: overflow menu currently still exposes 'Edit Asset' and Gold/RE 'Update Rate').",
                "Medium",
            ),
            (
                "TC-06-05", "Section 6", "Depreciation Reserve Transfer & Insufficient-Cash Warning",
                "Wealth -> 'Assets' -> Capitalize Asset ('Replacement Sinking Fund' ON) -> AssetHistoryScreen -> 'Approve' / 'Post All Due Periods (N)'",
                "Depreciating asset linked to a Target Replacement Envelope; test with BOTH sufficient and insufficient 'Free Buffer'.",
                "Toggle: 'Replacement Sinking Fund' ON | 'Target Replacement Envelope' selected\n"
                "Actions: 'Approve' (single period) | 'Post All Due Periods (N)' (batch)\n"
                "Cases: Free Buffer >= reserve (transfers cleanly) | Free Buffer < reserve (posts depreciation + warning)",
                "1. Create/edit a depreciating asset with 'Replacement Sinking Fund' ON and pick a 'Target Replacement Envelope'.\n"
                "2. Ensure 'Free Buffer' < due reserve amount; open 'AssetHistoryScreen' -> 'Depreciation' tab.\n"
                "3. Tap 'Approve' (or 'Post All Due Periods (N)') and check result message + envelope balance + depreciation schedule.\n"
                "4. Double-tap guard check: verify repeated taps cannot double-post the same period.\n"
                "5. Repeat with sufficient 'Free Buffer' to verify envelope reserve transfer succeeds.",
                "When Free Buffer is insufficient, non-cash depreciation STILL posts atomically (schedule marked executed) while showing warning 'Warning: Sinking-fund reserve transfer skipped (...)' (or batch warning count). Atomic guard prevents duplicate posts.",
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
                "Extras: bidirectional Total Amount | Auto-Calculated Taxes & Fees (Brokerage, STT, Stamp Duty, Exchange+SEBI, GST 18%, DP) | Earmark for Sinking Fund Replacement (Optional) | Notes & Trade Rationale | Low-balance warning",
                "1. Open 'Wealth' -> 'Invest' -> FAB (+) -> 'Buy / Sell Trade'.\n"
                "2. Verify dynamic top-bar title, all 4 modes, and 'Mutual Fund' chip label.\n"
                "3. Pick 'Buy Holding', 'Equity', 'New Scrip / Ticker', Zerodha, Symbol = TCS, Company = Tata Consultancy Services, Qty = 10, Price = 3500.\n"
                "4. Check bidirectional 'Total Amount', expand 'Auto-Calculated Taxes & Fees', and test low-balance warning when outflow > broker cash.\n"
                "5. Tap 'Record Buy Execution' and verify under 'Stocks & ETFs'.",
                "TCS (10 @ ₹3,500) appears under 'Stocks & ETFs' in Zerodha; cash decreases accurately; taxes/fees itemize cleanly; low-balance warning triggers when cash is insufficient.",
                "High",
            ),
            (
                "TC-07-02", "Section 7", "Fixed Deposit & Bond Coupon + Liquidation",
                "Wealth -> 'Invest' -> 'Fixed Income' sub-tab -> FAB (+) -> '+ Add Holding / FD'",
                "HDFC Bank exists (FDs live under Investments -> Fixed Income, NOT Debts).",
                "Asset chips (5, defaults to EQUITY -> switch to FIXED DEPOSIT or BOND): EQUITY | MUTUAL FUND | FIXED DEPOSIT | BOND | ETF\n"
                "FD Required: Deposit Identifier / Symbol | Optional: Bank / Institution Name | Start / Issue Date\n"
                "Principal: 100000 | Rate: 7.0% | Tenure: 12 mo | Compounding: QUARTERLY | Earnings Mode: Cumulative | Periodic Payout\n"
                "Bond: switch chip to BOND | Face Value | Coupon Rate % | Units | Maturity Date\n"
                "Pre-Existing Position / Opening Balance: ON/OFF ('Deduct Principal From Bank / Cash Account' when OFF)",
                "1. Open 'Wealth' -> 'Invest' -> 'Fixed Income' -> FAB (+) -> '+ Add Holding / FD'.\n"
                "2. Switch default 'EQUITY' chip to 'FIXED DEPOSIT'.\n"
                "3. Confirm save stays disabled until 'Deposit Identifier / Symbol' is filled.\n"
                "4. Enter Principal = 100000, Rate = 7.0, Tenure = 12, 'QUARTERLY', 'Cumulative' (also toggle 'Periodic Payout' to inspect payout bank picker).\n"
                "5. Inspect 'Maturity Calculation Preview' and tap 'Add Term Deposit'.\n"
                "6. Tap FD card -> verify dedicated Fixed Income Detail screen opens showing Earning Mode ('Cumulative (Compounded)'), accurate maturity badge ('Matured' ONLY when timestamp <= now; 'Less than 1 day' if future with 0 whole days), and position-specific ID.\n"
                "7. Tap 'Liquidate / Settle' -> toggle 'Maturity / Refund' vs 'Early Break' -> test invalid nonblank Premature Break Penalty (e.g. 'abc') to confirm inline error & disabled Confirm -> enter valid 500 -> inspect double-entry preview -> 'Confirm Settlement'.\n"
                "8. Repeat creation with chip 'BOND' and verify it opens the dedicated Fixed Income Detail screen with Coupon Rate; confirm existing holding editor (symbol, name, price, avg buy) remains accessible for FD/Bond/SGB.",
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
                "5. Enter Exit Price = 1620, inspect auto-calculated 'Exit Statutory Charges' (zero to verify +₹600 gross), verify 'Exit Date' accessibility semantics on date control (TalkBack), tap 'Confirm Exit Trade' -> confirm dialog.",
                "INFY closes cleanly with exact In-Pocket Net P&L (gross +₹600 minus charges); TCS holding remains untouched; full/loss exits show confirmation dialog.",
                "Medium",
            ),
            (
                "TC-07-04", "Section 7", "Corporate Actions (Dividend, Split, Bonus)",
                "Wealth -> 'Invest' -> Tap 'TCS' -> 'Action / Div' (or overflow -> 'Corporate Action')",
                "TCS holding (10 @ ₹3,500) exists; HDFC Bank exists.",
                "Mode chips (3): Dividend Payout | Stock Split | Bonus Issue\n"
                "Dividend: Receiving Bank * HDFC Bank | Gross 500 | TDS 50 -> Net ₹450 | 'Record Dividend Payout (<amt>)'\n"
                "Stock Split: 'New Shares (Ratio)' / 'Old Shares (Ratio)' -> 'Execute Stock Split' ('Confirm Stock Split')\n"
                "Bonus Issue: 'Bonus Shares' = 1 / 'Per Existing Shares' = 1 -> 'Apply Bonus Issue' ('Confirm Bonus Issue')\n"
                "Holding Demat Account picker: visible only when brokerAccounts.size > 1",
                "1. Open TCS -> tap 'Action / Div'.\n"
                "2. On 'Dividend Payout', confirm Gross & TDS fields are stacked full-width equal height; enter 500 / 50 -> 'Record Dividend Payout'.\n"
                "3. Inspect 'Stock Split' mode ('New Shares (Ratio)' / 'Old Shares (Ratio)').\n"
                "4. Switch to 'Bonus Issue', enter 'Bonus Shares' = 1 and 'Per Existing Shares' = 1, confirm 10 -> 20 preview -> 'Apply Bonus Issue' -> confirm 'Apply'.",
                "Dividend credits ₹450 net to HDFC Bank with ₹50 TDS leg. Bonus doubles quantity to 20 @ ₹1,750 avg cost. Split/Bonus require confirmation dialog.",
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
                "1. Open Zerodha 'BrokerDetailScreen'; check metrics ('TOTAL BROKER ASSETS', 'Invested', 'Securities', 'Trading Cash') and all 3 tabs.\n"
                "2. Toggle trade window chips ('Today', '7D', '30D', 'All (N)').\n"
                "3. Open overflow -> 'Transfer Funds' to inspect Deposit/Withdraw sheet.\n"
                "4. Open a closed trade's 'Contract Note' and tap 'View Full Trading P&L History' (also reachable via Investments 3-dot -> 'Trading History & P&L').",
                "Broker totals reconcile with holdings + cash; Contract Note displays itemized charges (DP Charges only when > 0) and exact net P&L.",
                "Low",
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
                "3. Test benchmark 'Compare' / 'Change' / 'Reset' and Chapter VI-A 'Adjust' (for in_ profiles).\n"
                "4. Verify 'TaxHarvestingCard' (when open positions exist) shows uncapped 'Realized:' equity LTCG (including negative losses).\n"
                "5. Tap top-bar Share icon -> 'Export Tax & Annual P&L (.xlsx)' -> test 'Personal (Income-Only)' vs 'Business (Income − Exp)'.",
                "Regime comparison, advance tax, and signed 'Realized:' equity LTCG render accurately without clamping losses to zero. .xlsx export completes cleanly.",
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
                "4. Open exported files to inspect headers, totals, and live formulas.",
                "5 report types export valid CSV; only 'Fiscal-Year Workbook (.xlsx)' exports .xlsx. Exported numbers match on-screen totals with zero formula errors.",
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
                "3. Open 'Achievements & Milestones'; tap a locked badge and an unlocked badge to compare sheet labels and streak counters.",
                "Calculator evaluates accurately and copies result cleanly. Trophy Cabinet shows accurate unlock states, streaks, and progress bars ('Milestone Test Lab' visible in Debug only).",
                "Low",
            ),
            (
                "TC-08-05", "Section 8", "Biometric Lockout & Settings Maintenance",
                "Settings -> 'Privacy & Device Security' section | Debug-only 'DEVELOPER & QA TESTING HUB' -> 'Open Developer & QA Hub' ('Testing & QA Lab')",
                "Biometric / PIN enabled on device.",
                "Inactivity Lock Timeout (4): Immediately | 30 seconds | 1 minute | 5 minutes\n"
                "QA Lab tabs (3): Overview & DB | Automation & Workers | Gamification & Labs\n"
                "Audits/Ops: Double-Entry Parity Audit | Liquid vs Envelope Pool Audit | updated_at Timestamp Audit | Sandbox & Category Hierarchy Audit | Seed Full Demo Ledger | Seed 10,000 Stress Transactions | Optimize & Defragment (VACUUM) | Reset to Production Defaults",
                "1. On 'Settings', verify 'Privacy & Device Security' section (header, not separate screen); enable 'Biometric / PIN Screen Lock'.\n"
                "2. Test 'Inactivity Lock Timeout' choices and background/resume app.\n"
                "3. Open 'Open Developer & QA Hub' ('Testing & QA Lab') in Debug build (confirm Testing Hub / AchievementTestLabRoute is hidden in Release builds via BuildConfig.DEBUG), inspect all 3 tabs, and run 'Double-Entry Parity Audit', 'Liquid vs Envelope Pool Audit', and 'updated_at Timestamp Audit'.\n"
                "4. Toggle 'Verbose App Console Logging' ON/OFF.",
                "Lock screen enforces authentication on resume. All audits pass (SUM(DEBIT) == SUM(CREDIT), 0 orphan legs, liquid == envelopes + buffer).",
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
                "5. Tap 'Copy Full Profile JSON', modify a field or paste malformed JSON -> tap 'Import Profile JSON' (verify error on malformed, clean load on valid).",
                "All 8 templates compute with zero hardcoded country branches. Full Profile JSON round-trips cleanly and rejects malformed JSON with a clear error message.",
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
                "Device Display Settings (720p / smallest width ~360dp, Font Scale 1.5x) -> 3 affected screens",
                "Emulator or physical device configured to 720p and 1.5x font scale (Phase 7 UX-01).",
                "Screens checked:\n1. CreateCategoryScreen (long category/chip names)\n2. InterEnvelopeTransferSheet (transfer form & quick chips)\n3. LiquidReconciliationHeroCard & Distribute Free Cash sheet",
                "1. Set device Font Size to 1.5x (or Largest) on a 720p viewport.\n"
                "2. Open 'CreateCategoryScreen' and inspect long labels/chips for ellipsis truncation.\n"
                "3. Open 'InterEnvelopeTransferSheet' and scroll through source/destination/amount/CTA.\n"
                "4. Open 'LiquidReconciliationHeroCard' and 'Distribute Free Cash' sheet and confirm max-height scrolling keeps footer CTAs reachable.",
                "Zero clipped text, zero broken word-wraps, and zero unreachable primary buttons across all 3 screens at 720p @ 1.5x font scale.",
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
                "Date Formats (7): dd/MM/yyyy | dd.MM.yyyy | yyyy-MM-dd | MM/dd/yyyy | dd-MMM-yyyy | dd MMM yyyy | dd-MM-yyyy\n"
                "Encrypted PDF: 'Unlock Protected PDF' ('PDF Password', 'Unlock') | Other encrypted: 'Password-Protected File'",
                "1. Open 'Import Statement'; confirm file picker defaults to Downloads (hardcoded default URI, not workspace Statements/).\n"
                "2. Select 'Bank Statement' (or 'Credit Card'), Target Account = HDFC Bank, and pick a password-protected PDF.\n"
                "3. Test wrong password -> correct password in 'Unlock Protected PDF' dialog.\n"
                "4. Repeat with multi-sheet XLSX to inspect 'Workbook Sheet' dropdown, verify all 3 'Amount Format' options, all 7 'Date Format' options, and 'Flip +/-'.\n"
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
                "Narration switches (persist raw_description/extracted_reference into Notes): 'Save full bank narration in Notes' | 'Keep bank narration in Notes (Uncategorized)'\n"
                "Chips: All | Dups | Inflow | Outflow | Group | Select | Reconcile ('Statement Closing Balance (Optional)' + 'Asset Service' tab)\n"
                "Actions: Remove Dups | Rules (N) | Load More Rows (+60) | Save & Exit | Reset Account / Reset All | Move Ready (N) to Ledger\n"
                "SandboxClassificationScreen: Category | Transfer / P2P | Asset Service (if Reconcile ON) | Ignore | Title & Options",
                "1. Review Guided Triage stages A–D (or 'Skip to Sandbox ->').\n"
                "2. In 'Uncategorized (N)', test all filter chips (All, Dups, Inflow, Outflow, Group, Select, Reconcile).\n"
                "3. Open a row -> 'SandboxClassificationScreen': test 'Category', 'Transfer / P2P', 'Asset Service' (with Reconcile ON), 'Ignore', and 'Title & Options' ('Rule Keyword' + 'Apply across all matching Sandbox rows').\n"
                "4. Toggle narration switches and verify raw narration/ref flows into Ledger Notes after commit.\n"
                "5. Test 'Check Dups' / 'Remove Dups', 'Re-run Rules', 'Save & Exit' -> reopen Sandbox (verify pdfPassword cleared on stage/reset), then 'Move Ready (N) to Ledger'.",
                "Triage and rules apply accurately across matching rows (respecting direction). Duplicates flagged and prevented. raw_description & extracted_reference survive staging into Ledger Notes. pdfPassword is cleared after stage success/reset/onCleared.",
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
                "Settings -> 'Backup & Cloud Sync' ('Data Portability & Backup')",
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
                "Settings -> 'Backup & Cloud Sync' -> 'Designated Workspace Folder' & 'External File Export & Restore'",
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
                "Settings -> 'Backup & Cloud Sync' -> 'Google Drive Cloud Backup'",
                "Google account available on device.",
                "Status pill: Connected | Disconnected\n"
                "Actions: Connect Google Drive | Backup Now to Drive (respects Password Protection switch) | Daily Auto-Backup ('Unencrypted' badge -> dialog 'Enable Unencrypted Auto-Backup?' -> 'Enable Anyway') | 'Show N more' / 'Show less' (>3 backups) | Disconnect",
                "1. Tap 'Connect Google Drive' and sign in -> confirm 'Connected' pill.\n"
                "2. Test 'Backup Now to Drive' with Password Protection ON and OFF.\n"
                "3. Toggle 'Daily Auto-Backup' to inspect 'Unencrypted' badge and 'Enable Anyway' confirmation dialog.\n"
                "4. If > 3 backups exist, verify 'Show N more' / 'Show less'.\n"
                "5. Tap 'Disconnect' and confirm 'Disconnected' pill.",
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
                "5. Test 'Full Restore (Wipe & Replace)' -> confirm app restarts and lands on 'Trans'.",
                "Smart Merge previews exact diffs, blocks unsafe linked-asset merges, preserves parent/reversal/account-hierarchy links via two-pass repair, and applies hot with zero restart. Full Restore wipes cleanly and restarts.",
                "High",
            ),
            (
                "TC-09-08", "Section 9", "FY Snapshot Export & P&L Flows",
                "Backup & Cloud Sync -> 'Archive <FY> Snapshot (.db)' | Settings -> Maintenance & Reset -> 'Reset Transactions (Keep Accounts)' | Tax & Profit/Loss -> 'P&L & Flows'",
                "Ledger has historical transactions for a fiscal year.",
                "Export file naming: <fyLabelClean>_snapshot_<timestamp>.db (or .enc when Password Protection is ON)\n"
                "Archive engine path: Settings -> Maintenance & Reset -> 'Reset Transactions (Keep Accounts)'\n"
                "Flows path: Tax & Profit/Loss -> 'P&L & Flows' -> 'FISCAL YEAR CATEGORY FLOWS' ('Operating Revenue Streams', 'Operating Expenses')",
                "1. In 'Backup & Cloud Sync', tap 'Archive <FY> Snapshot (.db)' with Password Protection OFF (.db), then ON (.enc).\n"
                "2. Verify saved snapshot file name and readability (note: no standalone FY archive viewer exists here).\n"
                "3. Navigate to 'Tax & Profit/Loss' -> 'P&L & Flows' tab.\n"
                "4. Inspect 'FISCAL YEAR CATEGORY FLOWS' ('Operating Revenue Streams' and 'Operating Expenses').",
                "Snapshot exports as .db (unencrypted) or .enc (encrypted) matching active Password Protection toggle. 'P&L & Flows' displays balanced operating revenue and expense flows without corrupting active ledger.",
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


def main():
    wb = openpyxl.load_workbook(XLSX_PATH)
    ws = wb["Test_Cases"]

    # Preserve existing metadata for kept Pass rows (Cols 10-14: Status, Actual Result, Tested By, Test Date, Bug ID / Notes)
    existing = {}
    for r in range(2, ws.max_row + 1):
        tid = str(ws.cell(r, 1).value or "").strip()
        if tid.startswith("TC-"):
            existing[tid] = {
                "status": str(ws.cell(r, 10).value or "").strip(),
                "actual": ws.cell(r, 11).value,
                "tested_by": ws.cell(r, 12).value,
                "test_date": ws.cell(r, 13).value,
                "notes": ws.cell(r, 14).value,
            }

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

    # Rebuild Test_Cases cleanly
    cur_row = 2
    section_bounds = []  # (start_row, end_row)
    pass_kept = 0
    reset_count = 0
    new_count = 0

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

            old = existing.get(tid)
            if old is None:
                status = "Not Run"
                actual = tested_by = test_date = notes = None
                new_count += 1
            elif old["status"] == "Pass" and tid not in RESET_TO_NOT_RUN:
                status = "Pass"
                actual = old["actual"]
                tested_by = old["tested_by"]
                test_date = old["test_date"]
                notes = old["notes"]
                pass_kept += 1
            else:
                status = "Not Run"
                actual = tested_by = test_date = notes = None
                if old["status"] == "Pass":
                    reset_count += 1

            vals = [tid, sec_lbl, feature, nav, pre, ex, steps, exp, prio, status, actual, tested_by, test_date, notes]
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

    wb.save(XLSX_PATH)

    # Verification pass
    wb2 = openpyxl.load_workbook(XLSX_PATH, data_only=False)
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

    print(f"Total TC rows: {tc_rows} (max_row={ws2.max_row})")
    print(f"Pass kept: {pass_kept}, Phase 1-7 Pass reset: {reset_count}, New TCs added: {new_count}")
    print(f"Status counts: {status_counts}")
    print(f"Empty required cells (cols 1-10): {empty_cells}")
    print(f"Merged SECTION ranges ({len(merged)}): {merged}")
    print(f"DataValidations: {[(str(d.sqref), d.type, d.formula1) for d in ws2.data_validations.dataValidation]}")
    print(f"FreezePanes: {ws2.freeze_panes}")
    print("Dashboard formulas:")
    for r in range(5, 15):
        print(f"  R{r:02d}: {dash2.cell(r,1).value} | {dash2.cell(r,3).value} | {dash2.cell(r,4).value} | {dash2.cell(r,5).value}")


if __name__ == "__main__":
    main()
