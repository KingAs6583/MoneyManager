"""Rewrite all 54 test cases in MoneyManager_Manual_QA_Test_Suite.xlsx in-place
using exact Compose UI labels, compact `Field: Value` Example Data, and numbered Test Steps.

- Keeps `Pass` rows as `Pass` (preserving Actual Result, Tested By, Test Date, Bug ID / Notes).
- Resets all non-Pass rows (Fail / Skipped / Blocked / etc.) to `Not Run`.
- Never calls insert_rows() / delete_rows(); preserves all 9 merged SECTION header ranges.
"""
import math
import openpyxl

XLSX_PATH = "MoneyManager_Manual_QA_Test_Suite.xlsx"

# Key -> (nav_path, preconditions, example_data, test_steps, expected_result)
UPDATES = {
    # ==================== SECTION 1: ONBOARDING & SETUP ====================
    "TC-01-01": (
        "Fresh Install -> Onboarding Carousel",
        "App data cleared or fresh install.",
        "Slides: 3 feature slides\nAction: Skip (or swipe to last slide)",
        "1. Launch the app on a fresh install.\n2. Verify slide 1 ('Track Every Spend & Income'), slide 2 ('Plan with Virtual Envelopes'), and slide 3 ('100% Private & Offline').\n3. Swipe forward/back across slides.\n4. Tap 'Skip' (top-right) to jump straight to 'Quick Setup'.",
        "Carousel scrolls smoothly with no layout clipping, and 'Skip' navigates directly to the 'Quick Setup' screen."
    ),
    "TC-01-02": (
        "Onboarding -> Quick Setup",
        "On 'Quick Setup' screen after carousel/Skip.",
        "Base Currency Symbol: ₹\nBank Name: HDFC Bank\nOpening Bank Balance: 50000\nPhysical Cash Amount: 5000\nBiometric App Lock: ON",
        "1. Select 'Base Currency Symbol' = ₹.\n2. Under 'Primary Bank Account (Optional)', enter 'Bank Name' = HDFC Bank and 'Opening Bank Balance' = 50000.\n3. Under 'Cash in Hand (Optional)', enter 'Physical Cash Amount' = 5000.\n4. Toggle 'Biometric App Lock' ON.\n5. Tap 'Get Started'.",
        "Lands on Ledger with HDFC Bank (₹50,000) and Cash (₹5,000) created via balanced Opening Balances Equity entries; biometric lock preference is saved."
    ),
    "TC-01-03": (
        "Onboarding -> Quick Setup -> 'Already have a backup?' -> Local Folder",
        "A valid .db or .enc backup exists inside MoneyManager/Backups on device storage.",
        "Backup Source: Local Folder\nFolder: MoneyManager/Backups\nPassword (if .enc): your test password",
        "1. On 'Quick Setup', locate 'Already have a backup?' card.\n2. Tap 'Local Folder' and select the MoneyManager/Backups folder.\n3. Wait for 'Scanning folder for backups...' to list detected backups.\n4. Tap 'Restore' on a backup (enter password in 'Enter Backup Password' dialog if .enc).\n5. Restart the app after restore completes.",
        "No duplicate MoneyManager/ subfolder is created inside Backups/. Restored accounts and transactions appear immediately, and restarting the app lands on Ledger (not Onboarding)."
    ),

    # ==================== SECTION 2: ACCOUNTS & CATEGORIES ====================
    "TC-02-01": (
        "Bottom Bar -> Accounts -> FAB (+)",
        "Onboarding complete.",
        "Bank: Account Name: ICICI Savings | Category / Type: Bank | Balance: 25000 | Include in Net Worth: ON\nCash: Account Name: Wallet | Category / Type: Cash | Balance: 2000\nBroker: Account Name: Zerodha | Category / Type: Brokerage/Demat | Balance: 10000 | Include in Net Worth: OFF",
        "1. Open Accounts tab and tap FAB (+).\n2. Enter 'Account Name', pick 'Account Category / Type', enter opening balance ('0.00' field).\n3. Repeat for Bank, Cash, and Brokerage/Demat.\n4. On Zerodha, toggle 'Include in Net Worth' OFF and save.\n5. Return to Accounts list and inspect Zerodha row.",
        "All three accounts appear under their section headers. Zerodha shows the 'Excluded NW' pill and 'Tracking only' caption with balanced spacing, and is excluded from Net Worth."
    ),
    "TC-02-02": (
        "Bottom Bar -> Accounts -> FAB (+)",
        "On Accounts tab.",
        "Account Name: HDFC Regalia\nAccount Category / Type: Credit Card\nCredit Card Limit (₹): 100000\nStatement Date (Day 1-31): 15\nDue Date (Day 1-31): 5\nCurrent Due / Opening Balance: 15000",
        "1. Tap FAB (+) on Accounts tab.\n2. Enter 'Account Name' = HDFC Regalia and choose Credit Card type.\n3. Enter 'Credit Card Limit (₹)' = 100000.\n4. Under 'Billing Cycle & Due Dates', set 'Statement Date (Day 1-31)' = 15 and 'Due Date (Day 1-31)' = 5.\n5. Save and inspect card row under Credit Cards section.",
        "HDFC Regalia appears under Credit Cards showing limit, utilization bar, and statement/due day details accurately."
    ),
    "TC-02-03": (
        "Bottom Bar -> Accounts -> Search / 3-dot Menu",
        "At least 2 accounts exist (e.g., HDFC Bank, ICICI Savings).",
        "Search Query: ICICI\nAction: Archive Account -> Restore",
        "1. On Accounts tab, use search bar to filter 'ICICI'.\n2. Clear search, tap 3-dot menu on ICICI Savings -> edit screen -> tap 'Archive Account'.\n3. Confirm ICICI Savings disappears from active Accounts.\n4. Open Archived Items overflow menu -> find ICICI Savings under 'Accounts' tab -> tap 'Restore'.",
        "Search filters immediately. Archiving hides the account from active pickers without deleting history; restoring returns it cleanly to Accounts."
    ),
    "TC-02-04": (
        "Settings / Accounts -> Categories -> FAB (+)",
        "Category management screen open.",
        "Parent Expense: Category Name *: Dining | Type: Expense | Level: Top-level Category\nSubcategory: Category Name *: Cafes | Type: Expense | Level: Subcategory | Parent Category: Dining\nIncome: Category Name *: Monthly Salary | Type: Income | Level: Top-level Category",
        "1. Open Categories and tap FAB (+).\n2. Create 'Dining' with 'CATEGORY TYPE' = Expense and 'CATEGORY LEVEL' = Top-level Category.\n3. Tap FAB (+), enter 'Cafes', set 'CATEGORY LEVEL' = Subcategory, select 'Parent Category' = Dining.\n4. Create 'Monthly Salary' with 'CATEGORY TYPE' = Income.",
        "Parent/child hierarchy displays 'Cafes' nested under 'Dining', and 'Monthly Salary' appears under Income categories."
    ),
    "TC-02-05": (
        "Categories -> Tap 'Monthly Salary' -> Edit",
        "Income category 'Monthly Salary' exists.",
        "Category Name *: Monthly Salary\nCATEGORY TYPE: Income\nStealth Display Percentage (1-100%): 50",
        "1. Open 'Monthly Salary' edit screen.\n2. Expand 'Advanced Privacy (Stealth Scaling)'.\n3. Set 'Stealth Display Percentage (1-100%)' = 50 and save.\n4. Toggle the Privacy Eye icon ON in the Ledger/Accounts top bar.\n5. Inspect income amounts for 'Monthly Salary'.",
        "When Stealth Mode / Privacy Eye is enabled, 'Monthly Salary' displays scaled at 50%; underlying ledger totals remain unchanged."
    ),
    "TC-02-06": (
        "Categories / Accounts -> 3-dot Overflow Menu -> Archived Items",
        "At least 1 archived account and 1 archived category exist.",
        "Search: archived name\nTabs: Accounts | Categories",
        "1. Open 'Archived Items' from the overflow menu.\n2. Verify header shows 'Tap an item to inspect or restore it'.\n3. Switch between 'Accounts' and 'Categories' tabs.\n4. Test search field ('Search archived accounts, categories, envelopes...').\n5. Tap 'Restore' on one item.",
        "Both tabs show accurate counts, search filters live, and tapping 'Restore' returns the item to its active list immediately."
    ),
    "TC-02-07": (
        "Categories -> Tap 'Monthly Salary' (Category Detail)",
        "Category 'Monthly Salary' exists.",
        "Sections checked: SPEND SHARE | Subcategories | Envelope Allocation Rules | Transactions",
        "1. Open Category Detail for 'Monthly Salary'.\n2. Scroll to 'Envelope Allocation Rules' section.\n3. Tap the add/manage rules action to jump to Envelope Allocation Rules.\n4. Verify 'Monthly Salary' is automatically expanded and scrolled into view (all categories remain in the list).",
        "Category Detail shows 'Subcategories', 'Envelope Allocation Rules', and 'Direct Transactions', and navigating to rules expands 'Monthly Salary' and scrolls it into view without filtering out other categories."
    ),

    # ==================== SECTION 3: ENVELOPES & PRIVACY ====================
    "TC-03-01": (
        "Bottom Bar -> Envelopes -> FAB (+)",
        "Envelopes tab open.",
        "Normal: Envelope Name: Groceries | Purpose: Monthly Need | Cap: 10000 | Initial: 0 | Month-End: Sweep to Pool | Protected: OFF\nProtected: Envelope Name: Emergency Fund | Cap: 0 | Month-End: Accumulate / Retain | Protected: ON",
        "1. Tap FAB (+) on Envelopes tab.\n2. Enter 'Envelope Name' = Groceries, pick 'Purpose & Classification', set 'Max limit (or 0 for none)' = 10000, 'Initial amount' = 0, 'Month-End Handling' = Sweep to Pool, save.\n3. Repeat for 'Emergency Fund' with 'Month-End Handling' = Accumulate / Retain and toggle 'Protected Reserve Envelope' ON.",
        "Both envelopes appear; 'Emergency Fund' displays the Protected lock/badge indicator."
    ),
    "TC-03-02": (
        "Bottom Bar -> Envelopes -> FAB (+)",
        "Envelopes tab open (Goals merged into Envelopes).",
        "Envelope Name: Vacation Fund\nPurpose & Classification: Savings Goal\nMax limit (or 0 for none): 50000\nInitial amount: 10000\nMonth-End Handling: Accumulate / Retain",
        "1. Tap FAB (+) on Envelopes tab.\n2. Enter 'Envelope Name' = Vacation Fund.\n3. Set 'Purpose & Classification' = Savings Goal.\n4. Set cap 'Max limit (or 0 for none)' = 50000 and 'Initial amount' = 10000.\n5. Save and inspect progress bar on Envelopes tab.",
        "Vacation Fund displays as a Savings Goal envelope showing ₹10,000 / ₹50,000 (20%) progress without double-counting any migrated saved amount."
    ),
    "TC-03-03": (
        "Envelopes -> Open 'Groceries' / 'Emergency Fund' -> Move Funds",
        "Emergency Fund (Protected) has balance >= ₹5,000; Groceries exists.",
        "From: Emergency Fund (Protected)\nTo: Groceries\nAmount: 2000",
        "1. Attempt to move ₹2,000 from 'Emergency Fund' (Protected) to 'Groceries'.\n2. Observe the Protected Reserve Envelope warning/guard.\n3. Attempt to record an expense from 'Emergency Fund' and verify the guard prompt.\n4. Test moving ₹1,000 from 'Groceries' (non-protected) to another normal envelope.",
        "Normal moves succeed immediately. Spending/moving out of a Protected Reserve Envelope triggers the anti-stealing confirmation guard."
    ),
    "TC-03-04": (
        "Settings / Envelopes -> Envelope Allocation Rules -> 'New Rule'",
        "Income category 'Monthly Salary' and envelopes Bills, Wants, Emergency Fund exist.",
        "Rule 1: Triggering Income Category: Monthly Salary | Target: Bills | Mode: Percentage Split (%) | Value: 50 | Priority: 1\nRule 2: Monthly Salary -> Wants | 30% | Priority: 2\nRule 3: Monthly Salary -> Emergency Fund | 20% | Priority: 3 | Cap Spillover: Wants (optional)",
        "1. Open 'Envelope Allocation Rules' and tap 'New Rule' (or 'Add Rule for Monthly Salary').\n2. Select 'Triggering Income Category' = Monthly Salary, 'Target Virtual Envelope' = Bills, 'Allocation Mode' = Percentage Split (%), enter 50, 'Rule Priority' = 1.\n3. Repeat for Wants (30%, Priority 2) and Emergency Fund (20%, Priority 3, optional 'Cap Spillover Overflow Envelope').\n4. Confirm card header displays 'Total Split: 100%'.",
        "All three rules save cleanly, show '#1/#2/#3' priorities and 'Total Split: 100%', and tapping an envelope pre-selects it when creating a rule from Envelope Detail."
    ),
    "TC-03-05": (
        "Bottom Bar -> Envelopes -> Top Liquid Reconciliation Card",
        "Liquid bank/cash balance exceeds sum of envelopes.",
        "Unallocated Free Cash: e.g., ₹5,000\nAction: Distribute Free Cash -> split across envelopes",
        "1. Open Envelopes tab and inspect the Liquid Reconciliation Hero card.\n2. Confirm: Liquid Cash == Sum(Envelopes) + Unallocated Free Cash.\n3. Use Distribute Free Cash action to assign ₹5,000 to an envelope.\n4. Re-check totals.",
        "Reconciliation invariant holds before and after distribution; Free Cash decreases by ₹5,000 and target envelope increases by ₹5,000."
    ),
    "TC-03-06": (
        "Any Top Bar -> Privacy Eye Toggle & Settings -> Privacy Display Scaler",
        "Transactions and accounts exist with real balances.",
        "Toggle: Privacy Eye ON/OFF\nScaler: e.g., 10x or 100x (in Settings -> Privacy & Device Security -> Privacy Display Scaler)",
        "1. Tap the Privacy Eye icon in the top bar and confirm amounts mask/scale.\n2. Navigate to Settings -> 'Privacy & Device Security' -> 'Privacy Display Scaler' and pick a scale factor.\n3. Check Ledger, Accounts, and Envelopes totals.\n4. Toggle Privacy Eye back OFF.",
        "Display values consistently reflect the privacy mask/scaler across screens without altering stored DB balances."
    ),

    # ==================== SECTION 4: LEDGER & TRANSACTIONS ====================
    "TC-04-01": (
        "Bottom Bar -> Ledger -> FAB (+) -> '+ Income'",
        "50/30/20 rules exist on 'Monthly Salary' (TC-03-04); HDFC Bank exists.",
        "Amount: 100000\nDeposit Account: HDFC Bank\nIncome Category: Monthly Salary\nTitle / Payee: Acme Corp Salary\nNotes (Optional): April payroll",
        "1. Open Ledger -> tap FAB (+) -> '+ Income'.\n2. Enter Amount = 100000.\n3. Select 'Deposit Account' = HDFC Bank and 'Income Category' = Monthly Salary.\n4. Enter 'Title / Payee' = Acme Corp Salary and optional 'Notes (Optional)'.\n5. Inspect 'Auto-Allocation Preview' (Bills ₹50k, Wants ₹30k, Emergency ₹20k) and tap Save.\n6. Open the saved income -> Edit -> change Amount to 120000 -> Save and re-check envelopes.",
        "Initial save increases HDFC Bank by ₹1,00,000 and allocates 50k/30k/20k into envelopes. Editing to ₹1,20,000 cleanly re-runs EnvelopeAllocationEngine (60k/36k/24k) without duplicating allocations."
    ),
    "TC-04-02": (
        "Bottom Bar -> Ledger -> FAB (+) -> '- Expense'",
        "HDFC Bank, Groceries envelope, and Dining category exist.",
        "Amount: 1500\nPayment Account: HDFC Bank\nExpense Category: Dining\nBudget Envelope: Groceries\nTax Slab: 5% GST (no gold making charges on ordinary expense)\nTitle / Payee: Spice Garden",
        "1. Open Ledger -> FAB (+) -> '- Expense'.\n2. Enter Amount = 1500.\n3. Select 'Payment Account' = HDFC Bank, 'Expense Category' = Dining, and linked envelope.\n4. Apply tax if enabled (verify no 3% gold GST / making-charge clutter appears on normal expenses).\n5. Enter 'Title / Payee' = Spice Garden and Save.",
        "Expense saves cleanly, reduces HDFC Bank and linked envelope by total outflow, and records tax leg accurately without unexpected making-charge fields."
    ),
    "TC-04-03": (
        "Bottom Bar -> Ledger -> FAB (+) -> Transfer",
        "HDFC Bank and Wallet (Cash) exist.",
        "Amount: 3000\nFrom (Source Account): HDFC Bank\nTo (Destination Account): Wallet\nTitle / Payee: ATM Withdrawal",
        "1. Open Ledger -> FAB (+) -> Transfer.\n2. Enter Amount = 3000.\n3. Select source = HDFC Bank, destination = Wallet.\n4. Enter 'Title / Payee' = ATM Withdrawal and Save.",
        "HDFC Bank decreases by ₹3,000, Wallet increases by ₹3,000, and total Net Worth and Income/Expense totals remain unchanged."
    ),
    "TC-04-04": (
        "Bottom Bar -> Ledger -> Calendar Icon (Full-Screen Calendar)",
        "Transactions exist in the current month.",
        "Filters: All | Transactions | Recurring | Due Dates\nSummary pills: Inflow | Outflow | Net",
        "1. Open Calendar screen from Ledger top bar.\n2. Toggle filter chips: 'All', 'Transactions', 'Recurring', 'Due Dates'.\n3. Tap a day cell containing transactions to open Day Detail.\n4. Verify day 'Inflow', 'Outflow', and 'Net' match the listed entries.",
        "Calendar grid displays accurate +/- figures per day, filter chips switch visible markers, and tapping a day opens matching transactions."
    ),
    "TC-04-05": (
        "Settings -> 'Scheduled Transactions & Rules' -> FAB (+)",
        "HDFC Bank and Rent expense category exist.",
        "Rule Title: Monthly Rent\nAmount (₹): 15000\nBudget Envelope (Optional): Bills\nStart / Next Due Date: 1st of next month\nRecurrence Frequency: Monthly\nAuto-Post Transaction: OFF (Manual Confirm/Skip)",
        "1. Open Settings -> 'Scheduled Transactions & Rules' -> FAB (+).\n2. Enter 'Rule Title' = Monthly Rent, 'Amount (₹)' = 15000.\n3. Select 'Budget Envelope (Optional)' = Bills, 'Start / Next Due Date', and 'Recurrence Frequency' = Monthly.\n4. Leave 'Auto-Post Transaction' OFF and Save.\n5. Test Confirm and Skip actions when due.",
        "Rule saves and appears in schedule list. Confirm posts one ledger entry and advances next due date; Skip advances due date without posting."
    ),
    "TC-04-06": (
        "Settings -> 'Transaction & Tax Templates' -> 'Add Template'",
        "HDFC Bank and Dining category exist.",
        "Template Title *: Morning Coffee\nDefault Amount (Optional): 250\nSource Account: HDFC Bank\nEnable Tax Calculation: ON (optional)\nTax Rate Source: Profile Default (or Custom Rate)\nDefault Notes: Daily latte",
        "1. Open Settings -> 'Transaction & Tax Templates' -> tap 'Add Template'.\n2. Fill 'Template Title *' = Morning Coffee, 'Default Amount (Optional)' = 250, 'Select Source Account' = HDFC Bank.\n3. Optionally toggle 'Enable Tax Calculation' and select 'Tax Account *'.\n4. Tap 'Save Template'.\n5. Tap template -> verify 'Confirm Booking' sheet shows 'Debit:', 'Credit:', and optional 'Tax Split' -> book.",
        "Template saves and 1-tap booking posts the exact balanced transaction immediately."
    ),
    "TC-04-07": (
        "Bottom Bar -> Ledger -> FAB (+) -> '- Expense' -> 'Split this expense'",
        "Expense tab active; HDFC Bank exists.",
        "Amount: 1200\nPayment Account: HDFC Bank\nExpense Category: Dining\nTitle / Payee: Dinner\nSplit Toggle: 'Split this expense' ON\nMode: Equal\nParticipants: You + Rahul + Priya (₹400 each)",
        "1. Open Ledger -> FAB (+) -> '- Expense' and enter Amount = 1200, 'Payment Account' = HDFC Bank, 'Expense Category' = Dining, 'Title / Payee' = Dinner.\n2. Toggle 'Split this expense' ON (Expense tab only).\n3. Select 'Equal' mode (also verify 'Exact (₹)' mode updates 'My Share (Expense)').\n4. Add Rahul and Priya (confirm ₹400 each) and Save.\n5. Open the saved Dinner transaction in Ledger -> scroll to 'Linked P2P Splits' card.\n6. Tap Rahul's split row to navigate to its detail screen.",
        "Dinner expense records without doubling spend; two ₹400 P2P receivables are created linked via linked_parent_journal_id; Transaction Detail displays clickable 'Linked P2P Splits' card (no badge on Ledger rows)."
    ),
    "TC-04-08": (
        "Ledger -> Tap a transaction -> Void / Delete | Long-press for Bulk Selection",
        "At least 2 disposable test transactions exist.",
        "Single Action: Void / Reverse Transaction (then Delete on another)\nBulk Action: Long-press 2 rows -> Bulk Void",
        "1. Open a transaction detail screen -> tap 'Void / Reverse Transaction' -> confirm.\n2. Verify voided state shows 'Transaction Already Voided'.\n3. Open another test transaction -> tap 'Delete Transaction' -> confirm.\n4. Long-press 2 transactions in Ledger -> trigger Bulk Void.",
        "Void posts balanced reversal keeping audit trail; Delete removes the entry permanently; Bulk Void reverses all selected rows cleanly."
    ),
    "TC-04-09": (
        "Bottom Bar -> Ledger -> FAB (+) -> '+ Income'",
        "'Monthly Salary' has uncapped 50/30/20 rules (TC-03-04) and a child subcategory with no direct rule.",
        "Fixture A (Uncapped 50/30/20): Amount: 100000 | Deposit Account: HDFC Bank | Income Category: Monthly Salary\nFixture B (Capped + Spillover): Cap 'Bills' so 50000 overflows -> spillover target configured\nFixture C (Residual Cash): Rules total < 100% (e.g. 50% + 30% = 80%)",
        "1. Open Ledger -> FAB (+) -> '+ Income'.\n2. Enter Amount = 100000, Deposit Account = HDFC Bank, Income Category = Monthly Salary.\n3. Inspect 'Auto-Allocation Preview' for Fixture A (uncapped 50/30/20).\n4. Switch to the child subcategory with no own rule and re-check inherited preview.\n5. Test Fixture B (capped envelope with spillover target) and Fixture C (rules totaling < 100%) to verify spillover and Free Cash rows appear only when applicable.",
        "Fixture A shows ONLY Bills ₹50,000, Wants ₹30,000, and Emergency ₹20,000 (no spillover or Free Cash rows since all ₹100,000 is allocated). Fixture B shows '↳ Spillover: ...' only on overflow. Fixture C shows 'Free Cash (Unallocated)' only when unallocated funds remain. Switching to the child subcategory shows the inherited parent rule preview."
    ),
    "TC-04-10": (
        "Settings -> 'Scheduled Transactions & Rules' -> Inline Edit icon",
        "Recurring rule 'Monthly Rent' exists (TC-04-05).",
        "Updated Amount (₹): 16500\nUpdated Rule Title: Monthly Rent (2026)",
        "1. Open Settings -> 'Scheduled Transactions & Rules'.\n2. Tap the inline Edit icon on 'Monthly Rent'.\n3. Change 'Amount (₹)' to 16500 and 'Rule Title' to Monthly Rent (2026).\n4. Save and return to list.",
        "Edit screen pre-fills all existing rule values and saves the updated amount/title in place without creating a duplicate rule."
    ),

    # ==================== SECTION 5: DEBTS, LOANS & CREDIT CARDS ====================
    "TC-05-01": (
        "Bottom Bar -> Wealth -> Debts tab -> FAB (+) -> 'Bank Loan (EMI / New / Prepay)'",
        "HDFC Bank exists.",
        "Loan Name: Car Loan\nPrincipal: 500000\nInterest Rate (% p.a.): 9.5\nTenure (Months): 60\nMethod: Reducing Balance (or Flat)\nDeposit / Source Bank: HDFC Bank",
        "1. Open Wealth -> Debts tab -> tap FAB (+).\n2. Choose 'Bank Loan (EMI / New / Prepay)'.\n3. Fill loan name, principal, interest rate, tenure, and calculation method.\n4. Save and open Car Loan in Debts list.",
        "Car Loan displays on Loan Detail screen with 'REMAINING LIABILITY', 'Monthly EMI', 'Repaid', and 'Interest' calculated accurately."
    ),
    "TC-05-02": (
        "Wealth -> Debts -> Tap 'Car Loan' -> 'Record EMI / Principal'",
        "Car Loan exists (TC-05-01); HDFC Bank has sufficient funds.",
        "Pay From Bank: HDFC Bank\nTab 1 (Pay EMI): Principal + Interest pre-filled from EMI split | Optional Interest Expense Category | Notes: Monthly EMI #1\nTab 2 (Prepay / Foreclosure): Separate check using 'Full Foreclosure' fill chip (one-way fill; restore principal before saving EMI)",
        "1. Open Car Loan detail screen -> tap 'Record EMI / Principal'.\n2. Select 'Pay From Bank' = HDFC Bank.\n3. On the 'Pay EMI' tab, verify Principal and Interest are pre-filled from the loan's calculated EMI split (interest = 0 for 0% loans) and optionally choose an Interest Expense Category.\n4. Separately open the 'Prepay' tab to verify 'Remaining Balance', 'Accrued Interest', 'Foreclosure / Prepayment Charges', and the 'Full Foreclosure' fill chip (which fills remaining principal into the amount field).\n5. Return to the 'Pay EMI' tab, restore the intended EMI principal/interest split, verify 'Total Cash Outflow', and Save.\n6. Re-open Car Loan detail.",
        "Principal reduces 'REMAINING LIABILITY' (capped at remaining balance on EMI/Prepay), interest posts to the chosen Interest Expense category (or default if left empty), and HDFC Bank decreases by 'Total Cash Outflow'."
    ),
    "TC-05-03": (
        "Bottom Bar -> Accounts -> Credit Cards -> 'HDFC Regalia'",
        "HDFC Regalia card exists with ₹15,000 due; HDFC Bank exists.",
        "Expense: ₹5,000 on HDFC Regalia\nBill Payment: ₹15,000 from HDFC Bank -> HDFC Regalia",
        "1. Record a ₹5,000 expense using Payment Account = HDFC Regalia.\n2. Open Accounts tab and confirm HDFC Regalia utilization and balance due increase.\n3. Pay ₹15,000 from HDFC Bank to HDFC Regalia.\n4. Re-check both account balances and utilization.",
        "Expense increases card liability; bill payment decreases both HDFC Bank and card balance due without counting as a second expense."
    ),
    "TC-05-04": (
        "Wealth -> Debts -> FAB (+) -> 'Friend / Personal IOU'",
        "HDFC Bank exists.",
        "Entry 1 (Lent): Person / Counterparty: Amit | Direction: I Lent | Amount: 5000 | Account: HDFC Bank | Due Date (Optional): +30 days | Notes: Cash, UPI\nEntry 2 (Borrowed): Person / Counterparty: Amit | Direction: I Borrowed | Amount: 2000 | Account: HDFC Bank",
        "1. Open Wealth -> Debts -> tap FAB (+) -> 'Friend / Personal IOU'.\n2. Enter 'Person / Counterparty' = Amit (first time creates contact; 'Due Date (Optional)' is optional).\n3. Record ₹5,000 lent from HDFC Bank and Save.\n4. Re-open 'Friend / Personal IOU', select the SAME 'Amit', record ₹2,000 borrowed into HDFC Bank, and Save.\n5. Open Amit in Debts list.",
        "Both entries net under the single 'Amit' contact showing net receivable = ₹3,000 (Amit owes you ₹3,000). Cash/bank moves accurately for each entry."
    ),
    "TC-05-05": (
        "Wealth -> Debts -> Tap 'Amit' (PersonDebtDetailScreen)",
        "Amit P2P record exists with positive receivable (TC-05-04).",
        "Action 1: Extend Date -> '+7 Days' (or 'Pick Custom Date')\nAction 2: Record partial recovery/repayment ₹1,000 into HDFC Bank\nAction 3 (optional): Write Off Bad Debt -> Reason: Unrecoverable -> Recover Bad Debt -> Recovered Amount: 500 | Deposit To: HDFC Bank",
        "1. Open Wealth -> Debts tab and tap directly on 'Amit'.\n2. Tap 'Extend Date' -> select '+7 Days' (or 'Pick Custom Date') and confirm.\n3. Record a partial repayment or top-up and verify updated balance.\n4. Test 'Write Off Bad Debt' dialog ('Reason / Note (Optional)') and optional 'Recover Bad Debt' ('Recovered Amount', 'Deposit To', 'Note (Optional)').",
        "Each action navigates/opens cleanly on Amit's detail screen, updates due date or balance accurately, and keeps linked ledger entries balanced."
    ),
    "TC-05-06": (
        "Accounts -> Credit Cards Section Header 'Pay Bill' (or card 3-dot -> 'Pay Bill')",
        "HDFC Regalia exists with balance due > 0 (e.g., ₹15,000); HDFC Bank exists.",
        "Card: HDFC Regalia\nDue: ₹15,000\nPay From: HDFC Bank",
        "1. Open Accounts tab and scroll to Credit Cards section (verify section expands/collapses).\n2. Tap 'Pay Bill' on the Credit Cards section header (also check 3-dot menu on HDFC Regalia shows 'Pay Bill', while Cash & Banks cards do NOT).\n3. Confirm Transfer screen opens with HDFC Regalia pre-filled as destination and ₹15,000 pre-filled.\n4. Choose HDFC Bank as source and Save.",
        "Transfer screen opens pre-filled accurately; payment reduces HDFC Bank and HDFC Regalia balance due. Cash & Banks 3-dot menus do not show 'Pay Bill'."
    ),

    # ==================== SECTION 6: PHYSICAL ASSETS ====================
    "TC-06-01": (
        "Wealth -> Assets -> FAB (+) -> 'Buy Capitalized Asset'",
        "HDFC Bank exists with sufficient funds.",
        "Asset Category: Bullion / Gold\nAsset Name: Gold Chain\nPurchase Cost (₹): 70000\nQuantity: 10 | Unit: Grams\nPurity / Grade (Optional): 24K Gold / 999 Fine\nPayment / Financing Method: Bank / Cash Source -> HDFC Bank\nInclude in Net Worth: ON",
        "1. Open Wealth -> Assets -> tap FAB (+) -> 'Buy Capitalized Asset'.\n2. Fill 'Asset Category', 'Asset Name' = Gold Chain, 'Purchase Cost (₹)' = 70000, 'Purchase Date'.\n3. Enter 'Quantity' = 10, 'Unit' = Grams, 'Purity / Grade (Optional)' = 24K Gold / 999 Fine.\n4. Choose 'Payment / Financing Method' = HDFC Bank (and optionally verify 'Pre-Owned / Opening Balance' toggle & gold making-charge/GST fields).\n5. Save and inspect Gold Chain card.",
        "Gold Chain appears under Assets with 'Cost: ₹70,000', 'Net Book Value', and 'Capital Asset' badge; HDFC Bank decreases properly."
    ),
    "TC-06-02": (
        "Wealth -> Assets -> FAB (+) -> 'Buy Capitalized Asset' -> 'Amortization Period & Depreciation'",
        "On Wealth -> Assets tab.",
        "Asset Category: Electronics / Equipment\nAsset Name: Laptop\nPurchase Cost (₹): 80000\nSalvage / Scrap Value: 8000 (end-of-life resale value)\nAmortization Period: Years = 4 | Months = 0\nDepreciation & Replacement Method: Straight-Line or WDV\nInclude in Net Worth: ON",
        "1. Tap FAB (+) -> 'Buy Capitalized Asset'.\n2. Enter 'Asset Name' = Laptop, 'Purchase Cost (₹)' = 80000.\n3. In 'Amortization Period & Depreciation', enter Salvage / Scrap Value = 8000 (expected resale value at end of life) and 'Years' = 4, 'Months' = 0.\n4. Select 'Depreciation & Replacement Method' and Save.\n5. Tap Laptop card -> open 'Depreciation' tab.",
        "Asset saves using Years/Months (not a manual % input) and Salvage Value; Depreciation tab displays the accurate schedule calculated from cost, salvage value, and useful life."
    ),
    "TC-06-03": (
        "Wealth -> Assets -> Laptop card -> 'Service' (and Gold Chain -> Update Market Rate)",
        "Laptop and Gold Chain assets exist.",
        "Repair Amount: 2500\nExpense Category: Repairs & Maintenance (must start BLANK)\nPayment Account: HDFC Bank (must start BLANK)\nLinked Asset: Laptop (prefilled)\nDescription: Repairs & Maintenance: Laptop (prefilled)",
        "1. On Wealth -> Assets, tap 'Service' on Laptop card.\n2. Verify Add Transaction opens on Expense tab with Linked Asset = Laptop and Description prefilled, while BOTH Expense Category and Payment Account are BLANK.\n3. Explicitly select Category and HDFC Bank, enter Amount = 2500, and Save.\n4. Update market rate on Gold Chain.\n5. Open Laptop -> 'Repairs' tab.",
        "Neither an unknown category nor an unexpected account is auto-selected on Service. Saving logs ₹2,500 under Laptop's 'Repairs' tab (excluded from depreciation sums); Gold Chain value updates cleanly."
    ),
    "TC-06-04": (
        "Wealth -> Assets -> Laptop card -> 'Liquidate'",
        "Laptop asset exists (e.g., NBV ₹64,000).",
        "Disposal Type: Sell\nGross Sale Price (₹): 55000\nDeposit Net Proceeds To: HDFC Bank\nDisposal Notes (Optional): Sold to colleague",
        "1. Tap 'Liquidate' on Laptop card.\n2. Set 'Disposal Type' = Sell, 'Gross Sale Price (₹)' = 55000, 'Deposit Net Proceeds To' = HDFC Bank.\n3. Enter optional 'Disposal Notes (Optional)' and Confirm.\n4. Check Ledger entry and tap the disposed Laptop card in Assets.",
        "HDFC Bank increases by ₹55,000. Disposal loss (₹9,000) is recorded under 'Non-operating Capital Loss on Disposal' (Asset & Capital Expenses -> Loss on Asset Disposal). Tapping the disposed asset opens read-only AssetHistoryScreen with full details."
    ),

    # ==================== SECTION 7: INVESTMENTS & TRADING ====================
    "TC-07-01": (
        "Wealth -> Invest -> FAB (+) -> 'Record Stock / MF Trade'",
        "Zerodha demat account exists with cash balance.",
        "Trade Execution Mode: Buy Holding\nAsset Class: Equity (repeat ETF / MF / Crypto)\nPortfolio Target: New Scrip / Ticker\nDemat Cash Wallet: Zerodha\nSymbol / Ticker: TCS\nCompany Name: Tata Consultancy Services\nQuantity: 10\nPrice per Share: 3500",
        "1. Open Wealth -> Invest -> tap FAB (+) -> 'Record Stock / MF Trade'.\n2. Select 'Trade Execution Mode' = Buy Holding, 'Asset Class' = Equity, 'Portfolio Target' = New Scrip / Ticker.\n3. Select 'Demat Cash Wallet' = Zerodha.\n4. Enter 'Symbol / Ticker' = TCS, 'Company Name', 'Quantity' = 10, price = 3500.\n5. Save and inspect Holdings sub-tab (repeat for ETF, MF, Crypto if desired).",
        "TCS (10 qty @ ₹3,500) appears in Holdings under Zerodha; Demat cash balance decreases accurately."
    ),
    "TC-07-02": (
        "Wealth -> Invest -> Fixed Income sub-tab -> FAB (+)",
        "HDFC Bank exists. Note: FDs belong under Investments -> Fixed Income (NOT Receivables / I Lent Money).",
        "Instrument: Fixed Deposit (FD)\nPrincipal Amount (₹): 100000\nInterest Rate (% p.a.): 7.0\nTenure (Months): 12\nCompounding Frequency: Quarterly\nEarnings Mode: Cumulative (test Periodic Payout option too)\nSource / Payout Bank Account: HDFC Bank",
        "1. Open Wealth -> Invest -> Fixed Income sub-tab -> FAB (+).\n2. Enter 'Principal Amount (₹)' = 100000, 'Interest Rate (% p.a.)' = 7.0, 'Tenure (Months)' = 12.\n3. Pick 'Compounding Frequency' and 'Earnings Mode' = Cumulative.\n4. Inspect 'Maturity Calculation Preview' ('Principal Deposited:', 'Total Estimated Interest:', 'Maturity Value:') and Save.\n5. Tap the saved FD -> tap 'Liquidate Position' to preview 'Principal Deposited', 'Accrued Interest', 'Deposit Funds Into Bank', and 'Double-Entry Ledger Impact:' (cancel or confirm settlement).",
        "FD saves under Fixed Income (not Debts/Receivables). Maturity preview, accrued interest, and liquidation settlement proceeds calculate accurately."
    ),
    "TC-07-03": (
        "Wealth -> Invest -> FAB (+) -> 'Record Stock / MF Trade' (NEW INFY trade, separate from TCS)",
        "Zerodha demat account exists with cash balance.",
        "Open Swing: Trade Execution Mode: Open Swing | Portfolio Target: New Scrip / Ticker | Symbol / Ticker: INFY | Company Name: Infosys Ltd | Quantity: 5 | Buy Price: 1500\nClose Swing: Exit Price per Share (₹): 1620 | Credit Proceeds To: Zerodha | Exit Charges: 0.00 (optional)",
        "1. Open Wealth -> Invest -> FAB (+) -> 'Record Stock / MF Trade'.\n2. Choose 'Trade Execution Mode' = Open Swing and 'New Scrip / Ticker' (do NOT touch TCS from TC-07-01).\n3. Enter 'Symbol / Ticker' = INFY, 'Quantity' = 5, buy price = 1500, 'Demat Cash Wallet' = Zerodha, and Save.\n4. Open the INFY swing trade -> tap 'Close Swing Trade'.\n5. Enter 'Exit Price per Share (₹)' = 1620, pick 'Exit Date', 'Credit Proceeds To' = Zerodha, check 'In-Pocket Net P&L' (+₹600 before charges), and confirm.",
        "INFY swing closes cleanly with 'In-Pocket Net P&L' = +₹600 (minus any statutory charges entered); TCS holding remains untouched."
    ),
    "TC-07-04": (
        "Wealth -> Invest -> Tap 'TCS' -> Corporate Actions",
        "TCS holding (10 shares @ ₹3,500) exists (TC-07-01); HDFC Bank exists.",
        "Dividend Payout: Receiving Bank Account *: HDFC Bank | Gross Dividend (₹) *: 500 | TDS / Tax (₹): 50\nBonus Issue: Ratio 1 : 1 (Numerator = 1, Denominator = 1)",
        "1. Open TCS -> Corporate Actions.\n2. On 'Dividend Payout' chip, select 'Receiving Bank Account *' = HDFC Bank.\n3. Verify 'Gross Dividend (₹) *' and 'TDS / Tax (₹)' are stacked vertically as full-width fields with equal height.\n4. Enter Gross = 500, TDS = 50; verify 'Net Cash Received in Bank' = ₹450 -> submit.\n5. Switch to 'Bonus Issue' chip, confirm 'Position Quantity Impact' doubles 10 -> 20 for selected 'Holding Demat Account' -> confirm.",
        "Dividend credits ₹450 net to HDFC Bank with ₹50 TDS split; layout shows no height mismatch. Bonus doubles quantity to 20 @ ₹1,750 avg cost."
    ),
    "TC-07-05": (
        "Accounts -> Tap 'Zerodha' (BrokerDetailScreen) -> 'View Full Trading P&L History'",
        "Zerodha holds TCS (TC-07-01) and closed INFY swing (TC-07-03).",
        "Metrics checked: TOTAL BROKER ASSETS | Invested | Securities | Trading Cash\nActions checked: Transfer | Trade | Trade Window Filter",
        "1. Open Zerodha Broker Detail screen.\n2. Verify 'TOTAL BROKER ASSETS', 'Invested', 'Securities', and 'Trading Cash'.\n3. Toggle trade history date windows (or tap 'Show All').\n4. Open a closed trade's 'Contract Note' to inspect 'Gross Trade Profit', 'Total Statutory Charges Deducted', and 'REAL IN-POCKET NET P&L'.",
        "Broker totals reconcile with holdings + cash, and Contract Note displays itemized charges and net P&L accurately."
    ),

    # ==================== SECTION 8: REPORTS, TAX & SETTINGS ====================
    "TC-08-01": (
        "Bottom Bar -> Navigate all 5 Tabs -> Stats",
        "Transactions exist across categories.",
        "Tabs: Ledger | Envelopes | Accounts | Wealth | Stats",
        "1. Tap each bottom bar tab in order and verify fast switching with no flicker or state loss.\n2. On Stats, switch time ranges and inspect income/expense breakdowns and charts.",
        "All 5 tabs load cleanly and Stats figures match Ledger totals for the selected period."
    ),
    "TC-08-02": (
        "Settings -> 'Taxation & Profit/Loss (P&L)'",
        "Income, expenses, and realized equity LTCG exist.",
        "Mode Toggle: Personal (Income-Only) | Business (Income − Exp)\nExport: 'Export Tax & Annual P&L (.xlsx)'",
        "1. Open Settings -> 'Taxation & Profit/Loss (P&L)'.\n2. Switch between 'Personal (Income-Only)' and 'Business (Income − Exp)'.\n3. Verify TaxHarvestingCard displays uncapped 'Realized:' LTCG (separate from exemption utilization).\n4. Tap 'Export (.xlsx)' and verify file saves.",
        "Regime comparison, advance tax, and 'Realized:' equity LTCG display accurately without capping at the exemption limit; .xlsx export completes cleanly."
    ),
    "TC-08-03": (
        "Settings -> 'Financial Reports & Tax Statements'",
        "Ledger transactions exist.",
        "Formats: CSV | XLSX\nDate Range: Current Month / FY",
        "1. Open Settings -> 'Financial Reports & Tax Statements'.\n2. Select date range and export CSV and XLSX reports.\n3. Open exported files to verify headers, amounts, and totals.",
        "Both CSV and XLSX export without errors and match on-screen totals."
    ),
    "TC-08-04": (
        "Settings / Tools -> 'Financial Calculator' & 'Trophy Cabinet'",
        "App open.",
        "Calculator: 1200 + 18% GST -> 'Copy Result'\nTrophy Cabinet: Filter 'All' / verify streaks & badge detail sheet",
        "1. Open Financial Calculator, evaluate expression, verify 'CALCULATION TAPE', and tap 'Copy Result'.\n2. Open Trophy Cabinet -> inspect 'Current Active Streak', 'Best Streak Record', and tap a badge to open detail sheet ('HOW TO UNLOCK', 'Progress').",
        "Calculator computes live result and copies cleanly; Trophy Cabinet displays accurate unlock states and streak counters."
    ),
    "TC-08-05": (
        "Settings -> 'Privacy & Device Security' & 'Testing & QA Lab'",
        "Biometric / PIN enabled on device.",
        "Biometric / PIN Screen Lock: ON\nInactivity Lock Timeout: Immediate\nQA Audit: 'Run Double-Entry Parity Audit' | 'Run Liquid vs Envelope Pool Audit'",
        "1. Enable 'Biometric / PIN Screen Lock' and background/resume app to verify lock screen.\n2. Test 'Run Double-Entry Parity Audit' and 'Run Liquid vs Envelope Pool Audit' in QA Lab.\n3. Toggle 'Verbose App Console Logging' ON/OFF.",
        "Lock screen enforces authentication on resume. Parity audit confirms SUM(DEBIT) == SUM(CREDIT) and 0 orphan legs; Liquid vs Envelope Pool audit passes."
    ),

    # ==================== SECTION 9: IMPORT, BACKUP & ARCHIVING ====================
    "TC-09-01": (
        "Settings -> 'Import Bank Statement' (Steps 1 & 2)",
        "A sample bank statement CSV/Excel/PDF exists in Downloads.",
        "Target Account for Ingestion: HDFC Bank\nStep 1: 'Select CSV / OFX / Excel / PDF'\nStep 2: Header Row | Date Column | Description Column | Debit/Credit (or Amount + Dr/Cr) | Date Format | 'Flip +/-'",
        "1. Open Settings -> 'Import Bank Statement'.\n2. Verify file picker defaults to Downloads (or workspace Statements folder if configured).\n3. Select 'Target Account for Ingestion' = HDFC Bank and pick the file.\n4. On 'Confirm Header Mapping & Format', verify auto-detected columns and date format; tap 'Dry-Run Preview'.",
        "File picker opens in the expected folder, columns map cleanly, and Dry-Run Preview advances to Step 3."
    ),
    "TC-09-02": (
        "Import Bank Statement -> Step 3 ('Guided Triage') & Step 4 (Sandbox)",
        "Statement rows loaded from TC-09-01.",
        "Guided Stages: Stage A · Bank & Card Charges | Stage B · EMIs & Loans | Stage C · Structured Income | Stage D · Utilities & Bills\nSandbox Actions: Classify & Map | 'Check Dups' | 'Re-run Rules' | 'Move Uncategorized'",
        "1. Review Guided Triage stages A–D (or tap 'Skip to Sandbox ->').\n2. Classify an uncategorized row via 'Classify & Map' with optional 'Rule Keyword' + 'Apply across all matching Sandbox rows'.\n3. Run 'Check Dups' and 'Re-run Rules'.\n4. Commit ready rows and verify in Ledger.",
        "Triage stages classify matching rows accurately, duplicate check flags repeats, rules persist across matching rows (respecting direction), and committed rows match the statement."
    ),
    "TC-09-03": (
        "Wealth -> Invest -> Import Holdings (Portfolio CSV)",
        "A broker portfolio CSV exists on device.",
        "Broker Demat Account: Zerodha\nFile: sample holdings CSV",
        "1. Open Import Holdings flow.\n2. Select broker account and CSV file.\n3. Preview parsed symbols, quantities, and average prices.\n4. Confirm import and inspect Wealth -> Invest -> Holdings.",
        "Holdings import cleanly under the selected broker with accurate quantities and average buy prices."
    ),
    "TC-09-04": (
        "Settings -> 'Backup & Cloud Sync' -> 'Quick Backup'",
        "Transactions exist.",
        "Backup 1: Password Protection OFF (.db)\nBackup 2: Password Protection ON (.enc) with password",
        "1. Open Settings -> 'Backup & Cloud Sync'.\n2. Run 'Quick Backup' with 'Password Protection' OFF.\n3. Run 'Quick Backup' with 'Password Protection' ON and enter a password.\n4. Verify both appear under 'Saved Local Backups (X/5)' with 'ENC' badge on the encrypted one.",
        "Both local snapshots create successfully; max 5 rotation applies and encrypted backup displays 'ENC'."
    ),
    "TC-09-05": (
        "Settings -> 'Backup & Cloud Sync' -> 'Designated Workspace Folder' & 'External File Export & Restore'",
        "Device folder accessible via SAF.",
        "Folder: MoneyManager\nActions: 'Save to Folder Now' | 'Scan' | 'Export File'",
        "1. Select a 'Designated Workspace Folder' via SAF.\n2. Tap 'Save to Folder Now' and verify snapshot appears after 'Scan' under 'Detected Backups'.\n3. Confirm 'Daily Offline Auto-Backup (Keep 5)' toggle works.\n4. Test 'Export File' under 'External File Export & Restore'.",
        "Backup writes cleanly without creating duplicate nested MoneyManager/ subfolders, and Scan detects the saved backup."
    ),
    "TC-09-06": (
        "Settings -> 'Backup & Cloud Sync' -> 'Google Drive Cloud Backup'",
        "Google account available on device.",
        "Actions: 'Connect Google Drive' | 'Backup Now to Drive' | 'Daily Auto-Backup' | 'Disconnect'",
        "1. Tap 'Connect Google Drive' and sign in.\n2. Tap 'Backup Now to Drive' and confirm upload appears under 'Cloud Backups'.\n3. Inspect 'Daily Auto-Backup' warning dialog ('Enable Unencrypted Auto-Backup?').\n4. Test 'Disconnect'.",
        "Google Drive connects, uploads snapshot cleanly, lists cloud backup, and disconnects without crashing."
    ),
    "TC-09-07": (
        "Settings -> 'Backup & Cloud Sync' -> 'Restore' -> 'Select Database Restore Mode'",
        "A valid backup snapshot exists (TC-09-04).",
        "Mode 1: 'Smart Merge & Append Records'\nMode 2: 'Full Restore (Wipe & Replace)'",
        "1. Tap 'Restore' on a detected backup (enter password if .enc).\n2. Choose 'Smart Merge & Append Records' and confirm preview counts match committed records.\n3. Repeat selecting 'Full Restore (Wipe & Replace)'.\n4. Restart app and verify Ledger state.",
        "Smart Merge preserves existing data and appends only new records without duplicating; Full Restore cleanly replaces DB and lands on Ledger after restart."
    ),
    "TC-09-08": (
        "Settings -> 'Backup & Cloud Sync' / Archive -> Fiscal Year Snapshot Archive (.db)",
        "Ledger has historical transactions for a closed fiscal year.",
        "Action: Create Fiscal Year Snapshot (.db) & inspect 'FISCAL YEAR CATEGORY FLOWS'",
        "1. Trigger Fiscal Year Snapshot Archive for a prior FY.\n2. Verify the generated .db snapshot file is saved and readable.\n3. Inspect 'Operating Revenue Streams' and 'Operating Expenses' flows.",
        "Snapshot archives cleanly with balanced totals, and opening/querying the archived FY does not corrupt active Ledger balances."
    ),
}

wb = openpyxl.load_workbook(XLSX_PATH)
ws = wb["Test_Cases"]

# Columns: 1=Test ID, 4=Nav Path, 5=Preconditions, 6=Example Data, 7=Test Steps, 8=Expected Result, 10=Status
updated_ids = []
pass_kept = 0
reset_to_not_run = 0

for row in range(2, ws.max_row + 1):
    tid = str(ws.cell(row, 1).value or "").strip()
    if tid in UPDATES:
        nav, pre, ex, steps, exp = UPDATES[tid]
        ws.cell(row, 4, value=nav)
        ws.cell(row, 5, value=pre)
        ws.cell(row, 6, value=ex)
        ws.cell(row, 7, value=steps)
        ws.cell(row, 8, value=exp)

        cur_status = str(ws.cell(row, 10).value or "").strip()
        if cur_status == "Pass":
            pass_kept += 1
        else:
            ws.cell(row, 10, value="Not Run")
            reset_to_not_run += 1

        # Auto-fit row height for multi-line readability
        max_lines = max(
            nav.count("\n") + 1,
            pre.count("\n") + 1,
            ex.count("\n") + 1,
            steps.count("\n") + 1,
            exp.count("\n") + 1,
            math.ceil(len(steps) / 55),
            math.ceil(len(ex) / 45),
        )
        ws.row_dimensions[row].height = max(55, min(220, max_lines * 15 + 12))
        updated_ids.append(tid)

wb.save(XLSX_PATH)

# Verification pass
wb2 = openpyxl.load_workbook(XLSX_PATH)
ws2 = wb2["Test_Cases"]
merged = sorted(str(r) for r in ws2.merged_cells.ranges)
status_counts = {}
empty_cells = 0
tc_rows = 0
for row in range(2, ws2.max_row + 1):
    tid = str(ws2.cell(row, 1).value or "").strip()
    if tid.startswith("TC-"):
        tc_rows += 1
        st = str(ws2.cell(row, 10).value or "").strip()
        status_counts[st] = status_counts.get(st, 0) + 1
        for col in (4, 5, 6, 7, 8):
            if not str(ws2.cell(row, col).value or "").strip():
                empty_cells += 1

print(f"Updated IDs: {len(updated_ids)} / {len(UPDATES)}")
print(f"Pass kept: {pass_kept}, Reset/kept Not Run: {reset_to_not_run}")
print(f"Total TC rows: {tc_rows}")
print(f"Status counts: {status_counts}")
print(f"Empty required cells: {empty_cells}")
print(f"Merged ranges ({len(merged)}): {merged}")
missing = sorted(set(UPDATES.keys()) - set(updated_ids))
if missing:
    print(f"MISSING IDs: {missing}")
