package com.fidluc.moneymanager.core.ui.help

import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter

enum class HelpCategory(val label: String) {
    BASICS("Everyday Basics"),
    ACCOUNTS_ENVELOPES("Accounts & Envelopes"),
    WEALTH_ASSETS("Wealth & Assets"),
    DEBTS_LOANS("Debts & Loans"),
    TAX_REPORTS("Tax, Reports & Backups")
}

/**
 * Centralized registry of plain-English contextual help topics for Money Manager.
 * Every topic uses everyday language and generic examples (no brand or company names),
 * formatted using the user's active currency and privacy scale.
 */
enum class HelpTopic(
    val category: HelpCategory,
    val title: String,
    val summary: String,
    val bullets: List<String>,
    private val exampleBuilder: (FinancialPrivacyFormatter) -> String
) {
    // --- Everyday Basics & Ledger ---
    ADD_TRANSACTION_GUIDE(
        category = HelpCategory.BASICS,
        title = "Income, Expense & Transfer",
        summary = "Pick the right transaction type so your reports and Net Worth stay accurate.",
        bullets = listOf(
            "Income: New money coming in (Salary, Bonus, Interest) - increases your Net Worth.",
            "Expense: Money leaving your hands (Food, Rent, Bills) - decreases your Net Worth.",
            "Transfer (Contra): Moving money between your own accounts (Bank to Cash, Card bill payment) - Net Worth stays the same."
        ),
        exampleBuilder = { f ->
            "Withdrawing ${f.formatExact(5000.0)} from an ATM is a Transfer (Bank -> Cash), NOT an Expense. Paying ${
                f.formatExact(
                    500.0
                )
            } for dinner IS an Expense."
        }
    ),

    LEDGER_STREAM(
        category = HelpCategory.BASICS,
        title = "Daily Ledger & Calendar",
        summary = "Your chronological record of every rupee/dollar that entered, left, or moved between your accounts.",
        bullets = listOf(
            "Switch between List and Calendar views to spot high-spend days at a glance.",
            "Tap any entry to inspect its full double-entry breakdown or void it safely.",
            "Use search and filters to isolate specific categories, accounts, or date ranges."
        ),
        exampleBuilder = { f ->
            "If you earn ${f.formatExact(50000.0)} and spend ${f.formatExact(18000.0)} in a week, the Ledger shows both the daily entries and your net weekly flow of +${
                f.formatExact(
                    32000.0
                )
            }."
        }
    ),

    DOUBLE_ENTRY_LEGS(
        category = HelpCategory.BASICS,
        title = "Double-Entry Legs & Voiding",
        summary = "Behind every simple entry, the app records two balanced sides (Debit and Credit) so your books never go out of sync.",
        bullets = listOf(
            "Debit = where the value went (e.g., Groceries category or Cash wallet).",
            "Credit = where the money came from (e.g., Bank account or Salary).",
            "Voiding reverses an entry with a full audit trail instead of silently erasing history."
        ),
        exampleBuilder = { f ->
            "Spending ${f.formatExact(1200.0)} on groceries from Bank records: Debit Groceries ${
                f.formatExact(
                    1200.0
                )
            } and Credit Bank ${f.formatExact(1200.0)}. Total Debits always equal Total Credits."
        }
    ),

    RECURRING_RULES(
        category = HelpCategory.BASICS,
        title = "Scheduled & Recurring Rules",
        summary = "Automate predictable monthly income or bills-like Rent, Salary, or Subscriptions-so you never forget to log them.",
        bullets = listOf(
            "Set frequency (Weekly, Monthly, Yearly) and next due date.",
            "Rules automatically create ledger entries when due without manual typing.",
            "Pause or edit a rule anytime without affecting past transactions."
        ),
        exampleBuilder = { f ->
            "Set a Monthly rule for Rent of ${f.formatExact(15000.0)} on the 1st of every month -> the app logs it automatically each month."
        }
    ),

    SAVED_TEMPLATES(
        category = HelpCategory.BASICS,
        title = "1-Tap Saved Templates",
        summary = "Reusable shortcuts for frequent expenses or transfers so you can log them in a single tap.",
        bullets = listOf(
            "Pre-fill account, category, amount, and optional envelope.",
            "Ideal for daily commutes, coffee, or fixed transfers.",
            "You can still tweak the amount before saving."
        ),
        exampleBuilder = { f ->
            "Create a 'Daily Commute' template for ${f.formatExact(120.0)} from Cash -> tap it once to log without picking accounts every time."
        }
    ),

    // --- Accounts, Categories & Envelopes ---
    ACCOUNTS_HUB(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Your Financial Accounts",
        summary = "All the real-world places where your money sits or is owed-Cash, Bank Accounts, Credit Cards, Loans, and Brokerage wallets.",
        bullets = listOf(
            "Liquid Cash & Banks: Money ready to spend today.",
            "Credit Cards & Loans: Money you owe (liabilities).",
            "Tap any account to view its statement history or reconcile its balance."
        ),
        exampleBuilder = { f ->
            "Bank ${f.formatExact(45000.0)} + Cash ${f.formatExact(5000.0)} = ${
                f.formatExact(
                    50000.0
                )
            } total liquid money available."
        }
    ),

    CATEGORIES_HUB(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Income & Expense Categories",
        summary = "Labels that answer 'Where did my money come from?' and 'What did I spend it on?'",
        bullets = listOf(
            "Expense categories (Food, Utilities, Travel) power your monthly spending breakdown.",
            "Income categories (Salary, Freelance, Interest) can trigger Auto-Allocation Rules into envelopes.",
            "Keep categories broad enough to spot trends easily."
        ),
        exampleBuilder = { f ->
            "Grouping restaurant meals and groceries under 'Food' lets you see your true monthly food spend (e.g., ${
                f.formatExact(
                    12000.0
                )
            }/month)."
        }
    ),

    ACCOUNT_TYPES_GUIDE(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Choosing an Account Type",
        summary = "Selecting the right account type ensures the app treats balances, limits, and Net Worth accurately.",
        bullets = listOf(
            "Cash / Bank: Positive balances add to your liquid cash and Net Worth.",
            "Credit Card: Tracks spending as a liability up to your credit limit.",
            "Loan / Payable: Tracks money you owe; Receivable tracks money others owe you.",
            "Brokerage / Demat: Holds cash earmarked for buying shares or funds."
        ),
        exampleBuilder = { f ->
            "A Credit Card with a ${f.formatExact(100000.0)} limit and ${f.formatExact(15000.0)} spent shows ${
                f.formatExact(
                    15000.0
                )
            } owed and ${f.formatExact(85000.0)} available credit."
        }
    ),

    ACCOUNT_RECONCILIATION(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Account Statement & Reconciliation",
        summary = "Compare your app's account balance with your real bank or card statement to catch missed entries.",
        bullets = listOf(
            "Every transaction affecting this account appears in chronological order.",
            "Credit Cards show current utilization and statement balance.",
            "If your real balance differs, check for missing fees, interest, or unlogged cash withdrawals."
        ),
        exampleBuilder = { f ->
            "If your bank app shows ${f.formatExact(24850.0)} and Money Manager shows ${
                f.formatExact(
                    25000.0
                )
            }, you likely missed a ${f.formatExact(150.0)} bank fee."
        }
    ),

    VIRTUAL_ENVELOPES(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Virtual Envelopes",
        summary = "Envelopes organize your liquid Bank & Cash money into spending and saving buckets without creating extra bank accounts.",
        bullets = listOf(
            "Total Liquid Cash always equals Allocated Envelopes + Free Buffer.",
            "Transfers between your own bank accounts or ATM withdrawals do not reduce envelopes.",
            "If envelopes exceed your bank cash, a Deficit banner alerts you to rebalance."
        ),
        exampleBuilder = { f ->
            "${f.formatExact(100000.0)} in Bank = ${f.formatExact(60000.0)} Essentials + ${
                f.formatExact(
                    25000.0
                )
            } Emergency + ${f.formatExact(15000.0)} Free Buffer."
        }
    ),

    LIQUID_RECONCILIATION(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Free Buffer & Deficit Explained",
        summary = "Shows how much of your real Bank & Cash balance is unassigned (Free Buffer) versus over-allocated (Deficit).",
        bullets = listOf(
            "Free Buffer: Real cash sitting in your accounts that is not locked into any envelope yet.",
            "Deficit: You allocated more to envelopes than the cash you actually have-rebalance by trimming an envelope.",
            "Keeping a positive Free Buffer gives you breathing room for unexpected expenses."
        ),
        exampleBuilder = { f ->
            "If you have ${f.formatExact(50000.0)} in Bank & Cash and ${f.formatExact(42000.0)} inside Envelopes, your Free Buffer is ${
                f.formatExact(
                    8000.0
                )
            }."
        }
    ),

    ENVELOPE_ALLOCATION_RULES(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Auto-Allocation Rules",
        summary = "Rules automatically split incoming income (Salary, Dividends, Freelance) into your virtual envelopes.",
        bullets = listOf(
            "Priority order controls which envelope is funded first.",
            "Choose Percentage (e.g., 50%) or Fixed Amount (e.g., monthly savings).",
            "Set a Cap + Spillover target so excess cash automatically overflows to another envelope."
        ),
        exampleBuilder = { f ->
            "Salary ${f.formatExact(100000.0)} -> 50% Essentials, 20% Emergency (caps at ${
                f.formatExact(
                    200000.0
                )
            }, excess spills into Investments)."
        }
    ),

    // --- Wealth, Investments & Assets ---
    WEALTH_OVERVIEW(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Wealth Overview & Net Worth",
        summary = "Your Net Worth is the true snapshot of what you own minus what you owe across all accounts, investments, and property.",
        bullets = listOf(
            "Total Assets = Liquid Cash + Investments + Gold & Physical Assets + Money Lent.",
            "Total Liabilities = Credit Card balances + Loans + Money Borrowed.",
            "Debt Ratio shows what percentage of your assets is financed by debt (lower is safer)."
        ),
        exampleBuilder = { f ->
            "If you have ${f.formatExact(500000.0)} in Cash & Assets and ${f.formatExact(100000.0)} in Loans, your Net Worth is ${
                f.formatExact(
                    400000.0
                )
            } (20% Debt Ratio)."
        }
    ),

    NET_WORTH_CARD(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Net Worth & Debt Ratio",
        summary = "Net Worth is your overall financial health score: everything you own minus everything you owe.",
        bullets = listOf(
            "Net Worth = Total Assets - Total Liabilities.",
            "Debt Ratio = (Total Liabilities / Total Assets) x 100%.",
            "A Debt Ratio under 40% is shown in green; above 40% is highlighted as high leverage."
        ),
        exampleBuilder = { f ->
            "${f.formatExact(1000000.0)} Assets - ${f.formatExact(250000.0)} Debts = ${
                f.formatExact(
                    750000.0
                )
            } Net Worth (25% Debt Ratio)."
        }
    ),

    WEALTH_ASSETS(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Gold & Physical Assets",
        summary = "Track high-value items you own-like Gold, Real Estate, Vehicles, or Electronics-separately from daily spending.",
        bullets = listOf(
            "Gold & Property track current local market rates that you can update offline anytime.",
            "Depreciating items (like laptops or vehicles) gradually lose book value over time instead of distorting one month's expenses.",
            "Repair & maintenance costs can be linked directly to an asset."
        ),
        exampleBuilder = { f ->
            "Buy an ${f.formatExact(80000.0)} laptop with 4-year depreciation -> it counts as an ${
                f.formatExact(
                    80000.0
                )
            } asset on day 1 and gradually depreciates each year."
        }
    ),

    ASSET_VALUATION_HISTORY(
        category = HelpCategory.WEALTH_ASSETS,
        title = "The Gold Rule",
        summary = "Money Manager separates realizable bullion value from sunk making charges and taxes so your Net Worth stays realistic.",
        bullets = listOf(
            "Base Gold Value is capitalized as an Asset and tracks weight, purity, and local market rate.",
            "Making charges and taxes are recorded as sunk Expenses at purchase time.",
            "Update the local market rate anytime offline to reflect current resale value."
        ),
        exampleBuilder = { f ->
            "Buy ${f.formatExact(100000.0)} jewelry (${f.formatExact(90000.0)} gold + ${
                f.formatExact(
                    10000.0
                )
            } making & tax) -> Net Worth counts ${f.formatExact(90000.0)} resale value while preserving ${
                f.formatExact(
                    100000.0
                )
            } total outlay."
        }
    ),

    CAPITALIZED_ASSET_DEPRECIATION(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Capitalized Assets & Depreciation",
        summary = "Instead of counting a big purchase as a single-day expense, depreciation spreads its value loss over its useful life.",
        bullets = listOf(
            "Straight-Line: Reduces value by the same fixed amount every period.",
            "Declining Balance: Reduces value faster in early years, slower later.",
            "Salvage Value: The estimated resale or scrap value at the end of its useful life."
        ),
        exampleBuilder = { f ->
            "A ${f.formatExact(60000.0)} device with ${f.formatExact(10000.0)} salvage value over 5 years loses ${
                f.formatExact(
                    10000.0
                )
            } per year under Straight-Line depreciation."
        }
    ),

    ASSET_LIQUIDATION(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Selling / Liquidating an Asset",
        summary = "Record the sale of a physical asset or gold item and move the proceeds into your Bank or Cash account.",
        bullets = listOf(
            "If you sell above current book value, the difference is recorded as a Gain.",
            "If you sell below book value, the difference is recorded as a Loss.",
            "The asset is marked liquidated so it no longer counts toward active holdings."
        ),
        exampleBuilder = { f ->
            "Sell an asset with ${f.formatExact(40000.0)} book value for ${f.formatExact(45000.0)} -> Bank increases by ${
                f.formatExact(
                    45000.0
                )
            } and +${f.formatExact(5000.0)} Gain is logged."
        }
    ),

    WEALTH_PORTFOLIO(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Investments & Portfolio",
        summary = "Monitor your Stocks, Mutual Funds, and Fixed Deposits in one offline portfolio with manual market-price updates.",
        bullets = listOf(
            "Unrealized P&L is the paper gain or loss on holdings you still own based on the latest price you entered.",
            "Realized P&L is actual profit or loss locked in after you sell a holding.",
            "Brokerage and taxes are tracked separately so your return numbers stay accurate."
        ),
        exampleBuilder = { f ->
            "Buy 10 shares at ${f.formatExact(1000.0)} each (${f.formatExact(10000.0)}). If you update the price to ${
                f.formatExact(
                    1200.0
                )
            }, Unrealized P&L is +${f.formatExact(2000.0)} (+20%)."
        }
    ),

    SECURITY_POSITION_GUIDE(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Adding a Security or Deposit",
        summary = "Add an existing or new Stock, Mutual Fund, or Fixed Deposit position with zero internet calls.",
        bullets = listOf(
            "Long-Term vs. Swing/Trading intent helps separate core wealth from short-term trades.",
            "Current Price defaults to your buy price and can be updated manually anytime.",
            "Fixed Deposits track principal, interest rate, and maturity date."
        ),
        exampleBuilder = { f ->
            "Add a Fixed Deposit of ${f.formatExact(100000.0)} at 7% annual interest -> it appears in your Portfolio and counts toward Net Worth."
        }
    ),

    TRADING_AND_FRICTIONAL_COSTS(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Recording Trades & Frictional Costs",
        summary = "Log buy or sell trades along with brokerage, exchange fees, and transaction taxes so your real return is never overstated.",
        bullets = listOf(
            "Frictional Costs (brokerage, stamp duty, taxes) are deducted from your net profit.",
            "Selling shares uses FIFO / average cost basis to compute Realized P&L automatically.",
            "Proceeds settle directly into your selected Brokerage or Bank account."
        ),
        exampleBuilder = { f ->
            "Sell shares for a ${f.formatExact(2000.0)} gross gain with ${f.formatExact(150.0)} in brokerage & fees -> Net Realized Profit is ${
                f.formatExact(
                    1850.0
                )
            }."
        }
    ),

    REALIZED_PNL_HISTORY(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Trading History & Realized P&L",
        summary = "See every closed trade, your actual locked-in profit or loss, and your overall Win Rate.",
        bullets = listOf(
            "Realized P&L only counts trades you have actually sold and settled.",
            "Win Rate = percentage of closed trades that ended in a net profit.",
            "Separate from Unrealized P&L, which reflects open holdings."
        ),
        exampleBuilder = { f ->
            "Out of 4 closed trades, 3 made +${f.formatExact(3000.0)} and 1 lost -${
                f.formatExact(
                    500.0
                )
            } -> Win Rate is 75% and Net Realized P&L is +${f.formatExact(2500.0)}."
        }
    ),

    // --- Debts & Loans ---
    WEALTH_DEBTS(
        category = HelpCategory.DEBTS_LOANS,
        title = "Debts, Loans & IOUs",
        summary = "Keep track of formal bank loans, credit cards, and informal money lent to or borrowed from friends.",
        bullets = listOf(
            "Payables (Money Borrowed / Loans) reduce your Net Worth until repaid.",
            "Receivables (Money Lent to friends) count toward your Assets until they pay you back.",
            "Recording an EMI or repayment automatically updates both your bank balance and loan balance."
        ),
        exampleBuilder = { f ->
            "Lend ${f.formatExact(5000.0)} to a friend -> your Bank drops by ${f.formatExact(5000.0)}, but Receivable increases by ${
                f.formatExact(
                    5000.0
                )
            }, so Net Worth stays unchanged."
        }
    ),

    LOAN_AMORTIZATION_EMI(
        category = HelpCategory.DEBTS_LOANS,
        title = "Loan EMI: Principal vs. Interest",
        summary = "Every loan payment splits into two parts: Principal (reduces what you owe) and Interest (the cost of borrowing).",
        bullets = listOf(
            "Only the Principal portion reduces your remaining loan balance.",
            "Interest is recorded as a financing Expense.",
            "Early in a loan, a larger share of each EMI goes toward Interest."
        ),
        exampleBuilder = { f ->
            "Pay a ${f.formatExact(10000.0)} EMI (${f.formatExact(7000.0)} Principal + ${
                f.formatExact(
                    3000.0
                )
            } Interest) -> your loan balance drops by ${f.formatExact(7000.0)}."
        }
    ),

    PERSON_IOU_GUIDE(
        category = HelpCategory.DEBTS_LOANS,
        title = "Friend IOUs (Lent vs. Borrowed)",
        summary = "Track informal money shared with friends or family without mixing it up with your daily expenses.",
        bullets = listOf(
            "Money Lent (Receivable): Someone owes you; when they pay back, your Bank rises and Receivable drops.",
            "Money Borrowed (Payable): You owe someone; repaying it reduces your Bank and clears the Payable.",
            "Partial repayments are tracked automatically until settled."
        ),
        exampleBuilder = { f ->
            "Split a ${f.formatExact(2000.0)} dinner where you paid for a friend (${
                f.formatExact(
                    1000.0
                )
            } Lent) -> when they pay ${f.formatExact(1000.0)} back, it settles the IOU without counting as Income."
        }
    ),

    // --- Stats, Tax, Reports & Backups ---
    STATS_OVERVIEW(
        category = HelpCategory.TAX_REPORTS,
        title = "Stats Overview & Savings Rate",
        summary = "See how much you earned, spent, and actually kept over any week, month, or year.",
        bullets = listOf(
            "Net Cashflow = Total Income minus Total Expenses (excluding internal transfers).",
            "Savings Rate = percentage of your Income left unspent.",
            "Compare trends across months to spot lifestyle creep early."
        ),
        exampleBuilder = { f ->
            "Earn ${f.formatExact(80000.0)} and spend ${f.formatExact(56000.0)} -> Net Cashflow is +${
                f.formatExact(
                    24000.0
                )
            } and Savings Rate is 30%."
        }
    ),

    STATS_BREAKDOWN(
        category = HelpCategory.TAX_REPORTS,
        title = "Category Spending Breakdown",
        summary = "Visualizes which categories take the biggest slice of your monthly income or spending.",
        bullets = listOf(
            "Tap any category slice or row to drill down into the exact transactions.",
            "Toggle between Expense and Income views.",
            "Use this to spot your top 2–3 areas for easy savings."
        ),
        exampleBuilder = { f ->
            "If Rent is ${f.formatExact(18000.0)} out of ${f.formatExact(45000.0)} total spending, Housing accounts for 40% of your monthly outflow."
        }
    ),

    TAX_AND_CAPITAL_GAINS(
        category = HelpCategory.TAX_REPORTS,
        title = "Taxation, STCG & LTCG",
        summary = "Estimates your annual taxable income and investment capital gains completely offline for your chosen Fiscal Year.",
        bullets = listOf(
            "STCG (Short-Term Capital Gains): Profit on investments sold before the long-term holding period.",
            "LTCG (Long-Term Capital Gains): Profit on investments held longer, often taxed at lower rates.",
            "Tax-Loss Harvesting: Selling losing holdings to offset taxable gains."
        ),
        exampleBuilder = { f ->
            "Make ${f.formatExact(50000.0)} profit on shares held 3 months (STCG) and ${
                f.formatExact(
                    40000.0
                )
            } on shares held 2 years (LTCG) -> the app groups them separately for your tax estimate."
        }
    ),

    TAX_PROFILE_RULES(
        category = HelpCategory.TAX_REPORTS,
        title = "Universal Tax Profile Editor",
        summary = "Customize tax slabs, holding-period thresholds, and exemptions to match your country's rules.",
        bullets = listOf(
            "Set your Fiscal Year start month (e.g., January or April).",
            "Configure STCG/LTCG rates and annual exemption limits.",
            "All calculations run locally on your device."
        ),
        exampleBuilder = { f ->
            "Set Fiscal Year to April–March and LTCG exemption to ${f.formatExact(100000.0)} -> gains below ${
                f.formatExact(
                    100000.0
                )
            } show zero estimated LTCG tax."
        }
    ),

    FINANCIAL_REPORTS_GUIDE(
        category = HelpCategory.TAX_REPORTS,
        title = "Financial Statements (P&L vs. Balance Sheet)",
        summary = "Generate clean, accountant-style summaries of your personal finances.",
        bullets = listOf(
            "P&L (Profit & Loss): Shows Income minus Expenses over a period-did you save or overspend?",
            "Balance Sheet: Shows Assets, Liabilities, and Net Worth on a specific date.",
            "Export CSV or PDF reports anytime for your personal records."
        ),
        exampleBuilder = { f ->
            "Your P&L might show +${f.formatExact(20000.0)} saved this month, while your Balance Sheet shows ${
                f.formatExact(
                    450000.0
                )
            } total Net Worth."
        }
    ),

    STATEMENT_IMPORT_GUIDE(
        category = HelpCategory.TAX_REPORTS,
        title = "Offline Bank Statement Import",
        summary = "Import CSV or OFX bank statements directly on your device without uploading anything to external servers.",
        bullets = listOf(
            "Map Date, Description, Debit, and Credit columns once.",
            "Automatic duplicate detection skips transactions you already logged.",
            "Review and confirm rows before they enter your ledger."
        ),
        exampleBuilder = { f ->
            "Import a 100-row monthly bank CSV -> 82 new entries are added and 18 already-logged entries are safely skipped."
        }
    ),

    ZERO_KNOWLEDGE_BACKUP(
        category = HelpCategory.TAX_REPORTS,
        title = "Encrypted Vault & Cloud Backup",
        summary = "Your entire financial database is encrypted with AES-256-GCM using your passphrase before leaving your device.",
        bullets = listOf(
            "Zero-Knowledge: Neither cloud storage nor anyone else can read your backup without your passphrase.",
            "Export locally to your phone storage or optionally sync to your own cloud drive.",
            "Never lose your passphrase-encrypted backups cannot be recovered without it."
        ),
        exampleBuilder = { _ ->
            "Even if someone accesses your backup file, they only see scrambled ciphertext unless they enter your exact passphrase."
        }
    );

    fun formatExample(formatter: FinancialPrivacyFormatter): String = exampleBuilder(formatter)
}
