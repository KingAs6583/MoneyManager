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
        title = "Transactions & Calendar",
        summary = "Your chronological record of every unit of money that entered, left, or moved between your accounts.",
        bullets = listOf(
            "Use the Day/Month switcher at the top, or open the 3-dot menu for the Full-Screen Calendar view.",
            "Tap any entry to inspect its full double-entry breakdown, edit it, or void it safely.",
            "Tap Search to find entries by title, reference, or notes, or filter by Type (All, Income, Expense, Transfer, Voided) and Account."
        ),
        exampleBuilder = { f ->
            "If you earn ${f.formatExact(50000.0)} and spend ${f.formatExact(18000.0)} in a week, Transactions shows both the daily entries and your net weekly flow of +${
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
        summary = "Automate predictable income or bills-like Rent, Salary, or Subscriptions-so you never forget to log them.",
        bullets = listOf(
            "Set frequency (Daily, Weekly, Bi-Weekly, Monthly, Quarterly, Yearly) and next due date.",
            "Keep Auto-Post ON to book entries automatically when due, or turn it OFF to manually Confirm & Post or Skip Cycle from due reminders.",
            "Pause or edit a rule anytime without affecting past transactions."
        ),
        exampleBuilder = { f ->
            "Set a Monthly rule for Rent of ${f.formatExact(15000.0)} on the 1st of every month -> the app logs it automatically each month."
        }
    ),

    SAVED_TEMPLATES(
        category = HelpCategory.BASICS,
        title = "Saved Templates",
        summary = "Reusable shortcuts for frequent expenses, income, or transfers so you do not have to pick accounts every time.",
        bullets = listOf(
            "Pre-fill account, category, amount, and optional envelope.",
            "Ideal for daily commutes, coffee, or fixed transfers.",
            "Tap Book Now to confirm or tweak the amount in the booking sheet and post immediately."
        ),
        exampleBuilder = { f ->
            "Create a 'Daily Commute' template for ${f.formatExact(120.0)} from Cash -> tap Book Now, confirm ${
                f.formatExact(
                    120.0
                )
            }, and post immediately."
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
            "Brokerage / Demat: Holds cash earmarked for buying shares or funds.",
            "Loan / Payable and Receivable are created via Personal Lending & Debts."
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
        summary = "Compare your app's balance with your real bank, cash, or card statement to catch missed entries.",
        bullets = listOf(
            "Bank & Cash: Compare the running balance against your bank app. Small differences usually mean a missed bank fee, SMS charge, or interest credit.",
            "Credit Card: Check current balance against your credit limit (utilization %).",
            "Tap any entry to verify or edit its double-entry legs."
        ),
        exampleBuilder = { f ->
            "If your bank app shows ${f.formatExact(24850.0)} and Money Manager shows ${
                f.formatExact(
                    25000.0
                )
            }, you likely missed a ${f.formatExact(150.0)} bank fee."
        }
    ),

    OPENING_BALANCE(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Initial Opening Balance",
        summary = "Your real-world starting balance on the day you begin tracking this account in Money Manager.",
        bullets = listOf(
            "Bank & Cash: Enter how much money is currently in this account. It is offset against Opening Balances Equity so it is not counted as fake income.",
            "Credit Card: Enter any existing unpaid statement/unbilled balance you already owe today.",
            "Leave 0.00 if you are opening a brand-new account with zero balance."
        ),
        exampleBuilder = { f ->
            "Bank has ${f.formatExact(25000.0)} today → enter ${f.formatExact(25000.0)}. Your Net Worth rises by ${
                f.formatExact(
                    25000.0
                )
            } without inflating this month's Income."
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
        summary = "Instead of counting a big purchase as a single-day expense, capitalization tracks it as an asset and spreads its value loss over its useful life.",
        bullets = listOf(
            "Purchase Cost: Enter the net price you actually paid (after any discounts).",
            "Frictional / Sunk Cost: Extra fees like making charges, stamp duty, or delivery. Logged as an immediate expense so your asset's true value isn't inflated.",
            "Salvage Value: Estimated resale or scrap value at the end of its useful life.",
            "Straight-Line vs. Reducing Balance: Straight-Line spreads loss equally each month; Reducing Balance charges more early on and tapers down toward salvage value.",
            "Sinking Fund & Annuity: Post equal Straight-Line schedules to the ledger while showing SIP replacement hedge or opportunity-cost guidance.",
            "Financing Split: Pay in full from one account, or split between a Down Payment and a Loan."
        ),
        exampleBuilder = { f ->
            "Buy a laptop for ${f.formatExact(80000.0)} (net after discount) with ${
                f.formatExact(
                    10000.0
                )
            } salvage value over 5 years -> Straight-Line depreciation is ${
                f.formatExact(14000.0)
            }/year, and linking a 'Tech Replacement' envelope helps you save for the next one."
        }
    ),

    ASSET_LIQUIDATION(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Selling / Liquidating an Asset",
        summary = "Record a sale, scrap write-off, or donation of a physical asset or gold item and clear its remaining book value.",
        bullets = listOf(
            "Sold: Proceeds move into your selected Bank/Cash account; selling above book value books a Gain, below books a Loss.",
            "Scrapped or Donated: Writes off remaining book value as a disposal loss with optional disposal fees paid from a chosen account.",
            "Commission / Disposal Fees: Recorded separately as an expense and factored into net proceeds.",
            "The asset is marked disposed so it stops depreciating and leaves active holdings."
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

    FIXED_INCOME_GUIDE(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Fixed Deposits, Bonds & Accrual",
        summary = "Track cumulative Fixed Deposits, periodic-payout deposits, and Bonds/SGBs with offline interest calculations.",
        bullets = listOf(
            "Cumulative FD: Uses your selected compounding frequency (Monthly, Quarterly, Semi-Annual, or Annual) to estimate accrued interest and maturity value.",
            "Periodic-Payout FD & Bonds: Estimates simple accrued interest using Face Value (or principal) without compounding reinvested payouts.",
            "Liquidation & Settlement: Moves proceeds to your chosen bank account, records excess over principal as Interest Income, and records any shortfall as Early Withdrawal Penalty."
        ),
        exampleBuilder = { f ->
            "Invest ${f.formatExact(100000.0)} in a 7.1% quarterly FD -> accrued interest grows automatically offline and settles cleanly into your bank account at maturity."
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

    SWING_TRADE_GUIDE(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Swing Trades & Holding Badges",
        summary = "Track short-to-medium-term trades separately from your core Long-Term portfolio so cost basis and P&L stay clean.",
        bullets = listOf(
            "Isolated Ledger: Swing positions are tagged TRADING and do not alter your Long-Term average buy price.",
            "Partial Exits: Exiting part of an open trade automatically prorates entry brokerage and taxes into the closed portion.",
            "Round-Trip Net P&L: Entry charges and exit charges are both deducted so profits reflect actual in-pocket returns.",
            "STCG / LTCG Badge: Closed trades show STCG or LTCG badges based on your holding period and Tax Profile rules."
        ),
        exampleBuilder = { f ->
            "Buy 100 shares at ${f.formatExact(100.0)} and sell 50 at ${f.formatExact(120.0)} -> half the entry charges move to the closed trade, leaving 50 shares open with the remaining entry charges."
        }
    ),

    BROKER_ACCOUNT_GUIDE(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Brokerage Cash & Holdings",
        summary = "Track cash held with your broker separately from the value of your shares and funds.",
        bullets = listOf(
            "Brokerage Cash: Money sitting idle with your broker ready to buy shares or withdraw to your bank.",
            "Trade Settlement: Recording a buy deducts from Brokerage Cash; recording a sell adds proceeds back after fees.",
            "Offline Valuation: Update holding prices anytime manually to refresh your portfolio P&L without internet calls."
        ),
        exampleBuilder = { f ->
            "Transfer ${f.formatExact(25000.0)} from Bank to Broker, then buy ${
                f.formatExact(
                    15000.0
                )
            } of shares -> Brokerage Cash is ${f.formatExact(10000.0)} and Holdings are ${
                f.formatExact(
                    15000.0
                )
            }."
        }
    ),

    SECURITY_DETAIL_GUIDE(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Holding Details, Cost Basis & Actions",
        summary = "Inspect one investment's average buy price, current value, and full trade history in one place.",
        bullets = listOf(
            "Average Cost Basis: Automatically updates as you buy more units or sell shares.",
            "Unrealized vs. Realized P&L: Open paper gain/loss stays separate from profit or loss locked in on sold units.",
            "Offline Price Update: Update the latest market price manually anytime to keep your Net Worth current.",
            "Isolated Intents: Long-Term holdings stay separate from short-term Swing/Trading positions."
        ),
        exampleBuilder = { f ->
            "Buy 10 shares at ${f.formatExact(100.0)} and 10 more at ${f.formatExact(140.0)} -> your Average Cost Basis is ${
                f.formatExact(
                    120.0
                )
            } per share across 20 shares."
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
            "Auto-Netting: Lending to someone you owe automatically offsets your Payable first, and borrowing from someone who owes you offsets their Receivable first.",
            "Bad Debt: If a Receivable is uncollectible, use Write Off Bad Debt to expense it without touching Bank cash; later repayments can be recorded via Recover Bad Debt.",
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
            "Use this to spot your top 2-3 areas for easy savings."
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
            "Tax-Loss Harvesting: Selling losing holdings to offset taxable gains.",
            "Estimates for informational use only — not tax, legal, or financial advice. Verify figures with a qualified advisor before filing."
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
            "All calculations run locally on your device.",
            "Estimates for informational use only — not tax, legal, or financial advice. Verify figures with a qualified advisor before filing."
        ),
        exampleBuilder = { f ->
            "Set Fiscal Year to April-March and LTCG exemption to ${f.formatExact(100000.0)} -> gains below ${
                f.formatExact(
                    100000.0
                )
            } show zero estimated LTCG tax."
        }
    ),

    ADVANCE_TAX(
        category = HelpCategory.TAX_REPORTS,
        title = "Prepaid Credits & Advance / Estimated Tax",
        summary = "Track tax withheld at source and quarterly estimated tax payments as prepaid assets, not personal spending.",
        bullets = listOf(
            "Paying estimated or advance tax is recorded as an Asset transfer to your Prepaid Tax account, keeping your P&L Expenses accurate.",
            "Milestones adapt automatically to your active Tax Profile's threshold, Fiscal Year, and quarterly schedule.",
            "Compare cumulative paid credits + withholding against estimated liability to spot any quarterly shortfall early."
        ),
        exampleBuilder = { f ->
            "Estimated annual tax ${f.formatExact(40000.0)} minus ${f.formatExact(12000.0)} withheld = ${
                f.formatExact(28000.0)
            } net tax. A 45% mid-year milestone targets ${f.formatExact(12600.0)} cumulative paid."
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
        title = "Guided Statement Import & Review",
        summary = "Import Bank or Credit Card statements completely offline, sort common entries automatically, and review everything before it posts to your ledger.",
        bullets = listOf(
            "Credit Card Detection: Picking a Credit Card switches to card mode automatically; switch back anytime.",
            "Guided Sorting: Groups bank fees, EMIs, salary, dividends, interest, cashback, and utility bills into clean categories (or skip straight to review).",
            "Organized Review Area: Pending rows stay grouped by account with fast scrolling for large files, separate Ready vs Uncategorized tabs, and optional clean titles while keeping the original bank description in Notes.",
            "Smart Rules: Save keyword rules once to automatically match future entries to Categories, Brokerage accounts, Loans, or Friends.",
            "Duplicate Protection: Automatically checks date, amount, and account against both your Ledger and pending imports."
        ),
        exampleBuilder = { _ ->
            "Import a 100-row CSV -> bank fees, EMIs, and utility bills sort into ready groups while unknown transfers wait safely in Review."
        }
    ),

    ZERO_KNOWLEDGE_BACKUP(
        category = HelpCategory.TAX_REPORTS,
        title = "Encrypted Vault & Cloud Backup",
        summary = "Manual backups support optional AES-256-GCM passphrase encryption before leaving your device. Scheduled daily Google Drive and folder auto-backups upload unencrypted database snapshots.",
        bullets = listOf(
            "Manual Encrypted Backups: When you choose a passphrase, your backup file is encrypted with AES-256-GCM so others cannot read it without the passphrase.",
            "Scheduled Auto-Backups: Daily Google Drive and user-folder snapshots are uploaded as unencrypted .db files for hands-free recovery.",
            "Export locally to your phone storage or optionally sync to your own cloud drive.",
            "Never lose your passphrase: encrypted backups cannot be recovered without it."
        ),
        exampleBuilder = { _ ->
            "If you export a manual backup with a passphrase, anyone opening the file only sees scrambled ciphertext unless they enter your exact passphrase."
        }
    ),

    LOAN_INTEREST_TYPE(
        category = HelpCategory.DEBTS_LOANS,
        title = "Flat Rate vs. Reducing Balance",
        summary = "Choose how your bank calculates interest on this loan so your EMI preview and Effective APR stay accurate.",
        bullets = listOf(
            "Reducing Balance: Interest is charged only on your remaining unpaid principal each month (standard for home & bank loans).",
            "Flat Rate: Interest is calculated on the full original principal for the entire tenure (common for auto & consumer loans).",
            "Effective Reducing APR shows the true reducing-equivalent annual cost of a flat-rate loan."
        ),
        exampleBuilder = { f ->
            "A ${f.formatExact(100000.0)} loan at 10% Flat for 12 months costs ${
                f.formatExact(
                    10000.0
                )
            } interest (Effective APR ~17.97% Reducing)."
        }
    ),

    LOAN_FORECLOSURE_CHARGES(
        category = HelpCategory.DEBTS_LOANS,
        title = "Loan Prepayment & Foreclosure Charges",
        summary = "Record partial principal prepayments or full loan closure including accrued interest and bank foreclosure penalties.",
        bullets = listOf(
            "Full Foreclosure quick-fill populates your exact remaining principal balance.",
            "Foreclosure / Prepayment Charges are booked as a finance expense rather than reducing principal.",
            "When remaining principal reaches zero, the loan automatically switches to Settled."
        ),
        exampleBuilder = { f ->
            "Foreclose ${f.formatExact(50000.0)} principal + ${f.formatExact(500.0)} interest + ${
                f.formatExact(
                    1500.0
                )
            } foreclosure fee -> Bank pays ${f.formatExact(52000.0)} and loan settles."
        }
    ),

    TAX_CHARGES(
        category = HelpCategory.BASICS,
        title = "Tax, GST & Frictional Fees",
        summary = "Track indirect taxes (0/5/12/18/28% slabs or custom %) and extra fees (making charges, convenience fees, bank charges) alongside your base amount.",
        bullets = listOf(
            "For normal Expenses: Base amount + Tax + Fees = Total deducted from your payment account, kept inside the selected Expense category (use Multi-Leg Journal if you need GST/fees split into separate accounts).",
            "For Income: Tax / TDS records tax withheld before net pay hits your bank account.",
            "Leave both at 0.00 for everyday bills where you just want to record the final total."
        ),
        exampleBuilder = { f ->
            "Dinner ${f.formatExact(1000.0)} + 5% GST (${f.formatExact(50.0)}) + ${
                f.formatExact(
                    30.0
                )
            } service fee -> Total paid ${f.formatExact(1080.0)}."
        }
    ),

    SPLIT_EXPENSE(
        category = HelpCategory.DEBTS_LOANS,
        title = "Split This Expense",
        summary = "When you pay the full bill for a group outing, record only your share as an Expense while tracking friends' shares in Personal Debts.",
        bullets = listOf(
            "Your Payment Account is reduced by the full bill you actually paid.",
            "Only Your Share counts toward your Expense Category and Budget Envelope.",
            "Friends' shares post to Personal Debts (if you already owe a friend, their share automatically nets off against what you owe first).",
            "When friends pay you back later, use 'Receive Money' in Personal Debts; it won't double-count as Income."
        ),
        exampleBuilder = { f ->
            "You pay ${f.formatExact(3000.0)} for dinner split equally with 2 friends -> ${
                f.formatExact(
                    1000.0
                )
            } Food Expense + ${f.formatExact(1000.0)} each owed by your 2 friends."
        }
    ),

    CREDIT_CARD_DATES(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Statement Date vs. Due Date",
        summary = "Set your card's monthly billing cycle close day and payment due day so statement cycles and in-app due-date markers on Calendar & Debts stay accurate.",
        bullets = listOf(
            "Statement Date (Billing Cycle Day): The day each month when your bank generates your credit card bill.",
            "Due Date: The last day to pay that statement balance without interest or late fees (usually 15-20 days after the statement date).",
            "Credit Limit is used to compute your live card utilization percentage."
        ),
        exampleBuilder = { f ->
            "Statement on the 15th, Due on the 5th -> Purchases from 16 Jan to 15 Feb appear on your 15 Feb bill, due on 5 Mar (e.g. ${
                f.formatExact(
                    12000.0
                )
            })."
        }
    ),

    INCLUDE_IN_NET_WORTH(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Include in Net Worth",
        summary = "Control whether this account's balance is counted in your personal Net Worth and Liquid Cash (for Bank/Cash accounts).",
        bullets = listOf(
            "Keep ON for your own Bank, Cash, Cards, Investments, and Loans.",
            "Turn OFF for pass-through accounts, corporate reimbursement accounts, or someone else's account you manage.",
            "Turning it OFF does NOT stop transaction tracking; its full ledger still works normally."
        ),
        exampleBuilder = { f ->
            "A ${f.formatExact(50000.0)} office petty-cash account with Net Worth OFF stays tracked in Ledger without inflating your personal Net Worth."
        }
    ),

    STEALTH_SCALING(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Stealth Display Percentage",
        summary = "Optionally scale down how much of this income or account is displayed when Stealth Mode is ON without changing real accounting.",
        bullets = listOf(
            "100% shows the full real amount everywhere.",
            "Lower values (e.g. 70%) only scale the visible figure when Stealth Mode is ON in Settings. The top-bar Privacy Eye independently masks numbers as ••••••.",
            "Real ledger balances, bank cash, and tax calculations always use 100% of the actual transaction."
        ),
        exampleBuilder = { f ->
            "A ${f.formatExact(100000.0)} salary at 70% stealth displays ${f.formatExact(70000.0)} when Stealth Mode is ON while crediting the full ${
                f.formatExact(
                    100000.0
                )
            } to your bank."
        }
    ),

    DEFAULT_BUDGET_ENVELOPE(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Default Budget Envelope",
        summary = "Automatically pre-select a virtual envelope whenever you choose this Expense category in New Expense.",
        bullets = listOf(
            "Saves taps on recurring categories like Groceries -> Essentials or Fuel -> Transport.",
            "You can still override or clear the envelope on any individual transaction.",
            "Leave as 'None (Unassigned)' for mixed categories."
        ),
        exampleBuilder = { f ->
            "Link 'Groceries' to your 'Essentials' envelope -> logging a ${f.formatExact(1500.0)} grocery bill auto-deducts from Essentials."
        }
    ),

    ENVELOPE_PURPOSE(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Envelope Purpose & Classification",
        summary = "Choose what this virtual bucket is meant for so the app picks sensible defaults and tracks the right metrics.",
        bullets = listOf(
            "Spending / Expense: Everyday monthly budgets like Groceries, Dining, or Utilities.",
            "Savings Goal: Multi-month targets with an optional target date and required monthly pace.",
            "Asset Reserve: Cash earmarked alongside depreciating physical assets for future replacement.",
            "Debt Payoff: Dedicated buffer linked to a loan or liability payoff plan.",
            "Reserve: General-purpose ring-fenced contingency reserve (always retains balance, optionally protected)."
        ),
        exampleBuilder = { f ->
            "Create a Savings Goal for ${f.formatExact(60000.0)} due in 12 months -> tracks a ${
                f.formatExact(
                    5000.0
                )
            }/month pace."
        }
    ),

    ENVELOPE_ROLLOVER(
        category = HelpCategory.ACCOUNTS_ENVELOPES,
        title = "Month-End Rollover Policy",
        summary = "Decide what happens to unspent balance inside this envelope when the month rolls over.",
        bullets = listOf(
            "Accumulate / Retain: Unspent balance carries forward into next month (best for Goals, Reserves & Sinking Funds).",
            "Sweep Unspent to Pool: Leftover cash returns to your Unallocated Pool at month-end so you start the new month fresh."
        ),
        exampleBuilder = { f ->
            "Monthly target ${f.formatExact(5000.0)} with ${f.formatExact(4200.0)} spent -> Retain keeps ${
                f.formatExact(
                    800.0
                )
            } for next month; Reset returns ${f.formatExact(800.0)} to Unallocated."
        }
    ),

    ASSET_REPLACEMENT_SINKING_FUND(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Replacement Sinking Fund",
        summary = "Pair non-cash asset depreciation with a virtual cash reserve so money is ready when it is time to replace the item.",
        bullets = listOf(
            "Depreciation lowers the asset's Net Worth value over its useful life, but doesn't lock away bank cash.",
            "Turning ON Replacement Sinking Fund links a virtual Asset Reserve envelope to earmark monthly cash toward buying a replacement.",
            "Your real bank balance stays untouched; only your virtual envelope allocation shifts."
        ),
        exampleBuilder = { f ->
            "A ${f.formatExact(60000.0)} laptop over 36 months reserves ~${f.formatExact(1667.0)}/month into your Replacement envelope."
        }
    ),

    ASSET_DEPRECIATION_VS_REPAIR(
        category = HelpCategory.WEALTH_ASSETS,
        title = "Depreciation vs. Repair & Maintenance",
        summary = "Understand why Depreciation and Repairs affect your Net Worth and Bank Cash differently.",
        bullets = listOf(
            "Depreciation (Non-Cash): Gradually lowers the asset's Book Value on your Net Worth sheet without spending bank cash.",
            "Repair & Maintenance (Cash Expense): Real money spent from your Bank/Cash on servicing, fuel, or parts.",
            "Repairs increase Lifetime TCO (Total Cost of Ownership) without inflating the asset's resale value."
        ),
        exampleBuilder = { f ->
            "A ${f.formatExact(800000.0)} car depreciates by ${f.formatExact(10000.0)}/month (non-cash), while a ${
                f.formatExact(
                    6500.0
                )
            } service leaves your bank and adds to Repair TCO."
        }
    ),

    FINANCIAL_HEALTH_SCORE(
        category = HelpCategory.BASICS,
        title = "Digest Grade & MTD Pace",
        summary = "The headline 0-100 Grade (A+ to D) in your Monthly Digest summarizes your overall financial resilience at a glance.",
        bullets = listOf(
            "MTD (Month-To-Date) Badge: Uses your live current-month pace from the 1st of the month to today when last month has no full-month history yet.",
            "Grade Scale: Combines savings discipline, emergency cash buffer, debt leverage, and net worth direction into one quick score.",
            "Aim for 75+ (Grade B or A) by saving 20%+ of income and keeping 3-6 months of expenses in liquid cash."
        ),
        exampleBuilder = { f ->
            "Earning ${f.formatExact(80000.0)} and spending ${f.formatExact(55000.0)} MTD gives a 31.3% savings rate, lifting your Digest Grade."
        }
    ),

    FINANCIAL_HEALTH_SCORECARD(
        category = HelpCategory.BASICS,
        title = "Financial Health Scorecard",
        summary = "Six individual vital metrics that explain exactly what is driving your Digest Grade up or down.",
        bullets = listOf(
            "Savings Rate & Monthly Burn: Share of income kept unspent and average monthly outflow compared with last month.",
            "Emergency Runway: Number of months your liquid Bank & Cash balances can cover your current monthly burn.",
            "Debt Burden & Net Worth Delta: Total liabilities relative to assets and whether your Net Worth grew or dipped this period."
        ),
        exampleBuilder = { f ->
            "With ${f.formatExact(180000.0)} in liquid cash and ${f.formatExact(30000.0)} monthly burn, your Emergency Runway is 6.0 months."
        }
    );

    fun formatExample(formatter: FinancialPrivacyFormatter): String = exampleBuilder(formatter)
}
