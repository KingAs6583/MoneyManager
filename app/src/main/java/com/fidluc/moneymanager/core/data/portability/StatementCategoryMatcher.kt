package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import java.util.Locale

/**
 * Lightweight offline rule-based category matcher for bank statement descriptions.
 * Matches merchant keywords and category names against active user categories.
 */
object StatementCategoryMatcher {

    private data class KeywordRule(
        val keywords: List<String>,
        val categoryHints: List<String>
    )

    private val expenseRules = listOf(
        KeywordRule(
            keywords = listOf(
                "petrol",
                "diesel",
                "fuel",
                "hpcl",
                "bpcl",
                "iocl",
                "indianoil",
                "bharat petroleum",
                "shell"
            ),
            categoryHints = listOf("fuel", "petrol", "transport", "travel", "auto")
        ),
        KeywordRule(
            keywords = listOf(
                "electricity",
                "power bill",
                "water bill",
                "gas bill",
                "broadband",
                "internet",
                "airtel",
                "jiofiber",
                "bescom",
                "tata power"
            ),
            categoryHints = listOf("utilit", "bill", "electric", "internet")
        ),
        KeywordRule(
            keywords = listOf("emi", "loan", "repayment", "mortgage"),
            categoryHints = listOf("emi", "loan", "debt")
        ),
        KeywordRule(
            keywords = listOf("atm", "cash withdrawal", "atm wdl"),
            categoryHints = listOf("cash", "atm", "withdrawal")
        )
    )

    private val incomeRules = listOf(
        KeywordRule(
            keywords = listOf("salary", "payroll", "sal cr", "monthly sal"),
            categoryHints = listOf("salary", "payroll", "income")
        ),
        KeywordRule(
            keywords = listOf(
                "interest",
                "int.pd",
                "int cr",
                "int-div",
                "savings int",
                "fd int",
                "dividend",
                "int "
            ),
            categoryHints = listOf("interest", "dividend", "investment")
        )
    )

    private val atmKeywords = listOf("atm", "atw", "cash wdl", "cash withdrawal", "atm wdl")
    private val atmFeeGuardKeywords = listOf("atm fee", "atm chg", "atm charge", "surcharge")

    private val creditCardPaymentKeywords = listOf(
        "payment received",
        "thank you",
        "bbps",
        "autopay",
        "auto pay",
        "billdesk",
        "cred pay",
        "cred club",
        "card payment",
        "neft payment",
        "imps payment",
        "upi payment"
    )

    private val refDigitsRegex = Regex("\\b\\d{4,}\\b")
    private val multiSpaceRegex = Regex("\\s+")
    private val nonAlnumSpaceRegex = Regex("[^a-z0-9\\s]+")
    private val noiseTokens =
        setOf("upi", "neft", "imps", "rtgs", "pos", "atm", "ach", "nach", "dr", "cr")
    private val categoryStopwords = setOf(
        "bank", "card", "cash", "upi", "neft", "imps", "rtgs", "ach", "ecs", "nach",
        "pay", "payment", "account", "expense", "income", "other", "misc", "general",
        "uncategorized", "refund"
    )

    private fun isExcludedName(name: String): Boolean {
        val lower = name.trim().lowercase(Locale.ROOT)
        return lower.isEmpty() ||
                lower == "uncategorized" ||
                lower == "uncategorized income" ||
                lower == "uncategorized refund"
    }

    /**
     * Zero-regex alphanumeric token scanner. Invokes [onToken] for each lowercased token;
     * stops early if [onToken] returns true.
     */
    private inline fun scanTokens(text: String, onToken: (String) -> Boolean): Boolean {
        val len = text.length
        var i = 0
        while (i < len) {
            while (i < len && !text[i].isLetterOrDigit()) i++
            if (i >= len) break
            val start = i
            while (i < len && text[i].isLetterOrDigit()) i++
            val token = text.substring(start, i).lowercase(Locale.ROOT)
            if (onToken(token)) return true
        }
        return false
    }

    private fun normalizeSpaces(text: String): String {
        val sb = StringBuilder(text.length)
        var lastWasSpace = true
        for (ch in text) {
            if (ch.isLetterOrDigit()) {
                sb.append(ch.lowercaseChar())
                lastWasSpace = false
            } else if (!lastWasSpace) {
                sb.append(' ')
                lastWasSpace = true
            }
        }
        if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') sb.setLength(sb.length - 1)
        return sb.toString()
    }

    internal class TokenPoolIndex(accounts: List<AccountEntity>) {
        private val fullNameEntries: List<Pair<String, AccountEntity>>
        private val uniqueTokenMap = HashMap<String, AccountEntity?>(accounts.size * 4)

        init {
            val fullNameMap = HashMap<String, AccountEntity>(accounts.size * 2)
            for (acc in accounts) {
                if (acc.isInternalSecurityAccount() || isExcludedName(acc.name)) continue
                val normFull = normalizeSpaces(acc.name)
                if (normFull.isNotEmpty() && normFull !in categoryStopwords) {
                    fullNameMap[normFull] = acc
                }
                scanTokens(acc.name) { token ->
                    if (token.length >= 4 && token !in categoryStopwords) {
                        if (uniqueTokenMap.containsKey(token)) {
                            if (uniqueTokenMap[token]?.id != acc.id) {
                                uniqueTokenMap[token] = null // ambiguous across 2+ categories
                            }
                        } else {
                            uniqueTokenMap[token] = acc
                        }
                    }
                    false
                }
            }
            fullNameEntries = fullNameMap.entries
                .map { it.key to it.value }
                .sortedWith(compareByDescending<Pair<String, AccountEntity>> { it.first.length }.thenBy { it.first })
        }

        fun findMatch(normalizedDesc: String, rawDescription: String): AccountEntity? {
            if (fullNameEntries.isNotEmpty()) {
                for ((fullName, acc) in fullNameEntries) {
                    if (fullName.length >= 4 && normalizedDesc.contains(fullName)) {
                        return acc
                    }
                }
            }
            var matched: AccountEntity? = null
            scanTokens(rawDescription) { token ->
                if (token.length >= 4 && token !in categoryStopwords) {
                    val candidate = uniqueTokenMap[token]
                    if (candidate != null) {
                        matched = candidate
                        return@scanTokens true
                    }
                }
                false
            }
            return matched
        }
    }

    class CategoryMatcherIndex(
        expenseCategories: List<AccountEntity>,
        incomeCategories: List<AccountEntity>,
        formalLoans: List<AccountEntity>,
        brokerageAccounts: List<AccountEntity>,
        learnedRules: List<MerchantRuleEntity>
    ) {
        internal val expenseIndex = TokenPoolIndex(expenseCategories)
        internal val incomeIndex = TokenPoolIndex(incomeCategories)
        internal val formalLoanIndex = TokenPoolIndex(
            formalLoans.filter { it.subType == AccountSubType.LOAN }
        )
        internal val brokerageIndex = TokenPoolIndex(
            brokerageAccounts.filter { it.subType == AccountSubType.BROKERAGE && !it.isInternalSecurityAccount() }
        )
        val learnedExpenseByPattern = HashMap<String, MerchantRuleEntity>()
        val learnedIncomeByPattern = HashMap<String, MerchantRuleEntity>()
        val learnedExpenseSorted: List<Pair<String, MerchantRuleEntity>>
        val learnedIncomeSorted: List<Pair<String, MerchantRuleEntity>>

        init {
            val expList = ArrayList<Pair<String, MerchantRuleEntity>>()
            val incList = ArrayList<Pair<String, MerchantRuleEntity>>()
            for (rule in learnedRules) {
                if (rule.normalizedPattern.isBlank()) continue
                val normPat = rule.normalizedPattern.trim().lowercase(Locale.ROOT)
                if (normPat.isEmpty()) continue
                if (rule.isExpense) {
                    learnedExpenseByPattern[normPat] = rule
                    expList.add(normPat to rule)
                } else {
                    learnedIncomeByPattern[normPat] = rule
                    incList.add(normPat to rule)
                }
            }
            // Longest pattern first so explicit user patterns override shorter tokens
            learnedExpenseSorted = expList.sortedByDescending { it.first.length }
            learnedIncomeSorted = incList.sortedByDescending { it.first.length }
        }
    }

    /**
     * Extracts a canonical merchant pattern for saving & matching learned user overrides.
     */
    fun extractMerchantPattern(description: String): String {
        val cleaned = description.lowercase(Locale.ROOT)
            .replace(nonAlnumSpaceRegex, " ")
            .replace(refDigitsRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()
        val meaningful = cleaned.split(' ')
            .filter { it.length >= 2 && it !in noiseTokens }
            .take(4)
        return if (meaningful.isNotEmpty()) meaningful.joinToString(" ") else cleaned.take(32)
    }

    fun matchCategory(
        description: String,
        isCredit: Boolean,
        expenseCategories: List<AccountEntity>,
        incomeCategories: List<AccountEntity>,
        fallbackExpenseId: Long,
        fallbackIncomeId: Long,
        learnedRules: List<MerchantRuleEntity> = emptyList(),
        allowUnrecognizedNull: Boolean = false,
        isCreditCard: Boolean = false,
        primaryBankAccount: AccountEntity? = null,
        formalLoans: List<AccountEntity> = emptyList(),
        brokerageAccounts: List<AccountEntity> = emptyList(),
        primaryCashAccount: AccountEntity? = null,
        allTransferAccounts: List<AccountEntity> = emptyList(),
        batchIndex: CategoryMatcherIndex? = null
    ): Pair<Long?, String> = matchCategoryInternal(
        description = description,
        isCredit = isCredit,
        expenseCategories = expenseCategories,
        incomeCategories = incomeCategories,
        fallbackExpenseId = fallbackExpenseId,
        fallbackIncomeId = fallbackIncomeId,
        learnedRules = learnedRules,
        allowUnrecognizedNull = allowUnrecognizedNull,
        isCreditCard = isCreditCard,
        primaryBankAccount = primaryBankAccount,
        formalLoans = formalLoans,
        brokerageAccounts = brokerageAccounts,
        primaryCashAccount = primaryCashAccount,
        allTransferAccounts = allTransferAccounts,
        batchIndex = batchIndex
    )

    private fun matchCategoryInternal(
        description: String,
        isCredit: Boolean,
        expenseCategories: List<AccountEntity>,
        incomeCategories: List<AccountEntity>,
        fallbackExpenseId: Long,
        fallbackIncomeId: Long,
        learnedRules: List<MerchantRuleEntity>,
        allowUnrecognizedNull: Boolean,
        isCreditCard: Boolean,
        primaryBankAccount: AccountEntity?,
        formalLoans: List<AccountEntity>,
        brokerageAccounts: List<AccountEntity>,
        primaryCashAccount: AccountEntity?,
        allTransferAccounts: List<AccountEntity>,
        batchIndex: CategoryMatcherIndex?
    ): Pair<Long?, String> {
        val pool = if (isCredit) incomeCategories else expenseCategories
        val fallbackId = if (isCredit) fallbackIncomeId else fallbackExpenseId
        val validFallbackId = if (allowUnrecognizedNull) null else fallbackId.takeIf { it > 0L }
        val fallbackName = validFallbackId?.let { id -> pool.firstOrNull { it.id == id }?.name }
            ?: if (isCredit) {
                if (isCreditCard) "Uncategorized Refund" else "Uncategorized Income"
            } else {
                "Uncategorized"
            }

        val normalizedDesc = normalizeSpaces(description)
        val rawLower = description.lowercase(Locale.ROOT)
        val merchantPattern = extractMerchantPattern(description)

        // Tier 1: Learned user rules take highest priority (O(1) map lookup first, then longest-pattern containment)
        val learnedMatch = findLearnedRuleMatch(
            merchantPattern = merchantPattern,
            normalizedDesc = normalizedDesc,
            rawLower = rawLower,
            isCredit = isCredit,
            learnedRules = learnedRules,
            batchIndex = batchIndex
        )
        if (learnedMatch != null) {
            val matchedCat = pool.firstOrNull { it.id == learnedMatch.categoryId }
            if (matchedCat != null) return matchedCat.id to matchedCat.name
            val matchedTransfer =
                allTransferAccounts.firstOrNull { it.id == learnedMatch.categoryId }
                    ?: formalLoans.firstOrNull { it.id == learnedMatch.categoryId }
                    ?: brokerageAccounts.firstOrNull { it.id == learnedMatch.categoryId }
                    ?: primaryCashAccount?.takeIf { it.id == learnedMatch.categoryId }
                    ?: primaryBankAccount?.takeIf { it.id == learnedMatch.categoryId }
            if (matchedTransfer != null) {
                val prefix = if (
                    matchedTransfer.subType == AccountSubType.RECEIVABLE ||
                    matchedTransfer.subType == AccountSubType.PAYABLE
                ) {
                    "P2P"
                } else {
                    "Transfer"
                }
                return matchedTransfer.id to "$prefix: ${matchedTransfer.name}"
            }
        }

        // Tier 3a: Credit Card bill payments (inflow/Cr on a card) -> suggest transfer from primary Bank account
        if (isCreditCard && isCredit) {
            if (primaryBankAccount != null && creditCardPaymentKeywords.any { rawLower.contains(it) }) {
                return primaryBankAccount.id to "Transfer: ${primaryBankAccount.name}"
            }
            return validFallbackId to fallbackName
        }

        // Tier 1b: ATM cash withdrawal -> suggest transfer to Cash Wallet before generic expense matching
        if (!isCredit &&
            primaryCashAccount != null &&
            atmKeywords.any { rawLower.contains(it) } &&
            atmFeeGuardKeywords.none { rawLower.contains(it) }
        ) {
            return primaryCashAccount.id to "Transfer: ${primaryCashAccount.name}"
        }

        // Tier 2: Batch-indexed User Category, Formal Loan, & Brokerage/SIP Token HashMap
        val index = batchIndex ?: CategoryMatcherIndex(
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            formalLoans = formalLoans,
            brokerageAccounts = brokerageAccounts,
            learnedRules = learnedRules
        )
        val primaryPoolIndex = if (isCredit) index.incomeIndex else index.expenseIndex
        primaryPoolIndex.findMatch(normalizedDesc, description)?.let { return it.id to it.name }
        if (!isCredit) {
            index.formalLoanIndex.findMatch(normalizedDesc, description)?.let {
                return it.id to "Transfer: ${it.name}"
            }
            index.brokerageIndex.findMatch(normalizedDesc, description)?.let {
                return it.id to "Transfer: ${it.name}"
            }
        }

        if (pool.isEmpty()) return validFallbackId to fallbackName

        // Tier 3c: High-confidence banking abbreviation & keyword rules
        val rules = if (isCredit) incomeRules else expenseRules
        for (rule in rules) {
            if ("atm" in rule.categoryHints && atmFeeGuardKeywords.any { rawLower.contains(it) }) continue
            if (rule.keywords.any { rawLower.contains(it) }) {
                val matched = pool.firstOrNull { cat ->
                    val catLower = cat.name.lowercase(Locale.ROOT)
                    rule.categoryHints.any { hint -> catLower.contains(hint) }
                }
                if (matched != null) return matched.id to matched.name
            }
        }

        return validFallbackId to fallbackName
    }

    internal fun findLearnedRuleMatch(
        merchantPattern: String,
        normalizedDesc: String,
        rawLower: String,
        isCredit: Boolean,
        learnedRules: List<MerchantRuleEntity>,
        batchIndex: CategoryMatcherIndex? = null
    ): MerchantRuleEntity? {
        val learnedMap = if (batchIndex != null) {
            if (isCredit) batchIndex.learnedIncomeByPattern else batchIndex.learnedExpenseByPattern
        } else null
        val exact = learnedMap?.get(merchantPattern)
        if (exact != null) return exact

        if (batchIndex != null) {
            val indexedCandidates =
                if (isCredit) batchIndex.learnedIncomeSorted else batchIndex.learnedExpenseSorted
            return indexedCandidates.firstOrNull { (pat, _) ->
                pat == merchantPattern || normalizedDesc.contains(pat) || rawLower.contains(pat)
            }?.second
        }
        val candidates = learnedRules
            .filter { it.isExpense == !isCredit && it.normalizedPattern.isNotBlank() }
            .map { it.normalizedPattern.trim().lowercase(Locale.ROOT) to it }
            .filter { it.first.isNotEmpty() }
            .sortedByDescending { it.first.length }
        return candidates.firstOrNull { (pat, _) ->
            pat == merchantPattern || normalizedDesc.contains(pat) || rawLower.contains(pat)
        }?.second
    }

    fun hasLearnedRuleMatch(
        description: String,
        isCredit: Boolean,
        learnedRules: List<MerchantRuleEntity>,
        batchIndex: CategoryMatcherIndex? = null
    ): Boolean {
        if (learnedRules.isEmpty()) return false
        val merchantPattern = extractMerchantPattern(description)
        val normalizedDesc = normalizeSpaces(description)
        val rawLower = description.lowercase(Locale.ROOT)
        return findLearnedRuleMatch(
            merchantPattern = merchantPattern,
            normalizedDesc = normalizedDesc,
            rawLower = rawLower,
            isCredit = isCredit,
            learnedRules = learnedRules,
            batchIndex = batchIndex
        ) != null
    }

    fun applyAutoCategorization(
        preview: StatementImportPreview,
        expenseCategories: List<AccountEntity>,
        incomeCategories: List<AccountEntity>,
        fallbackExpenseId: Long,
        fallbackIncomeId: Long,
        learnedRules: List<MerchantRuleEntity> = emptyList(),
        allowUnrecognizedNull: Boolean = false,
        isCreditCard: Boolean = false,
        primaryBankAccount: AccountEntity? = null,
        formalLoans: List<AccountEntity> = emptyList(),
        brokerageAccounts: List<AccountEntity> = emptyList(),
        primaryCashAccount: AccountEntity? = null,
        allTransferAccounts: List<AccountEntity> = emptyList()
    ): StatementImportPreview {
        val batchIndex = CategoryMatcherIndex(
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            formalLoans = formalLoans,
            brokerageAccounts = brokerageAccounts,
            learnedRules = learnedRules
        )
        val enrichedRows = preview.validRows.map { row ->
            val isCredit = row.creditAmount > 0.0 && row.debitAmount == 0.0
            val (catId, catName) = matchCategoryInternal(
                description = row.description,
                isCredit = isCredit,
                expenseCategories = expenseCategories,
                incomeCategories = incomeCategories,
                fallbackExpenseId = fallbackExpenseId,
                fallbackIncomeId = fallbackIncomeId,
                learnedRules = learnedRules,
                allowUnrecognizedNull = allowUnrecognizedNull,
                isCreditCard = isCreditCard,
                primaryBankAccount = primaryBankAccount,
                formalLoans = formalLoans,
                brokerageAccounts = brokerageAccounts,
                primaryCashAccount = primaryCashAccount,
                allTransferAccounts = allTransferAccounts,
                batchIndex = batchIndex
            )
            row.copy(
                suggestedCategoryId = catId,
                suggestedCategoryName = catName
            )
        }
        return preview.copy(validRows = enrichedRows)
    }
}
