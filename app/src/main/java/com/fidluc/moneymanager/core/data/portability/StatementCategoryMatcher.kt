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

    private val creditCardPaymentKeywords = listOf(
        "payment received",
        "thank you",
        "bbps",
        "autopay",
        "auto pay",
        "billdesk",
        "cred",
        "card payment",
        "neft payment",
        "imps payment",
        "upi payment"
    )

    private val refDigitsRegex = Regex("\\b\\d{4,}\\b")
    private val multiSpaceRegex = Regex("\\s+")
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
        private val fullNameMap = HashMap<String, AccountEntity>(accounts.size * 2)
        private val uniqueTokenMap = HashMap<String, AccountEntity?>(accounts.size * 4)

        init {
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
        }

        fun findMatch(normalizedDesc: String, rawDescription: String): AccountEntity? {
            if (fullNameMap.isNotEmpty()) {
                for ((fullName, acc) in fullNameMap) {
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

    internal class CategoryMatcherIndex(
        expenseCategories: List<AccountEntity>,
        incomeCategories: List<AccountEntity>,
        formalLoans: List<AccountEntity>,
        brokerageAccounts: List<AccountEntity>,
        learnedRules: List<MerchantRuleEntity>
    ) {
        val expenseIndex = TokenPoolIndex(expenseCategories)
        val incomeIndex = TokenPoolIndex(incomeCategories)
        val formalLoanIndex = TokenPoolIndex(
            formalLoans.filter { it.subType == AccountSubType.LOAN }
        )
        val brokerageIndex = TokenPoolIndex(
            brokerageAccounts.filter { it.subType == AccountSubType.BROKERAGE && !it.isInternalSecurityAccount() }
        )
        val learnedExpenseByPattern = HashMap<String, MerchantRuleEntity>()
        val learnedIncomeByPattern = HashMap<String, MerchantRuleEntity>()

        init {
            for (rule in learnedRules) {
                if (rule.normalizedPattern.isBlank()) continue
                val target = if (rule.isExpense) learnedExpenseByPattern else learnedIncomeByPattern
                target[rule.normalizedPattern] = rule
            }
        }
    }

    /**
     * Extracts a canonical merchant pattern for saving & matching learned user overrides.
     */
    fun extractMerchantPattern(description: String): String {
        val cleaned = description.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]+"), " ")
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
        primaryCashAccount: AccountEntity? = null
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
        batchIndex = null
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

        val normalized = normalizeSpaces(description)
        val rawLower = description.lowercase(Locale.ROOT)
        val merchantPattern = extractMerchantPattern(description)

        // Tier 1: Learned user rules take highest priority (O(1) map lookup first)
        val learnedMap = if (batchIndex != null) {
            if (isCredit) batchIndex.learnedIncomeByPattern else batchIndex.learnedExpenseByPattern
        } else null
        val learnedMatch = learnedMap?.get(merchantPattern) ?: learnedRules.firstOrNull { rule ->
            rule.isExpense == !isCredit &&
                    rule.normalizedPattern.isNotBlank() &&
                    (rule.normalizedPattern == merchantPattern || rawLower.contains(rule.normalizedPattern))
        }
        if (learnedMatch != null) {
            val matchedCat = pool.firstOrNull { it.id == learnedMatch.categoryId }
            if (matchedCat != null) return matchedCat.id to matchedCat.name
            val matchedTransfer = formalLoans.firstOrNull { it.id == learnedMatch.categoryId }
                ?: brokerageAccounts.firstOrNull { it.id == learnedMatch.categoryId }
                ?: primaryCashAccount?.takeIf { it.id == learnedMatch.categoryId }
                ?: primaryBankAccount?.takeIf { it.id == learnedMatch.categoryId }
            if (matchedTransfer != null) {
                return matchedTransfer.id to "Transfer: ${matchedTransfer.name}"
            }
        }

        // Tier 3a: Credit Card bill payments (inflow/Cr on a card) -> suggest transfer from primary Bank account
        if (isCreditCard && isCredit) {
            if (primaryBankAccount != null && creditCardPaymentKeywords.any { rawLower.contains(it) }) {
                return primaryBankAccount.id to "Transfer: ${primaryBankAccount.name}"
            }
            return validFallbackId to fallbackName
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
        primaryPoolIndex.findMatch(normalized, description)?.let { return it.id to it.name }
        if (!isCredit) {
            index.formalLoanIndex.findMatch(normalized, description)?.let {
                return it.id to "Transfer: ${it.name}"
            }
            index.brokerageIndex.findMatch(normalized, description)?.let {
                return it.id to "Transfer: ${it.name}"
            }
        }

        // Tier 3b: ATM cash withdrawal -> suggest transfer to Cash account
        if (!isCredit && primaryCashAccount != null && atmKeywords.any { rawLower.contains(it) }) {
            return primaryCashAccount.id to "Transfer: ${primaryCashAccount.name}"
        }

        if (pool.isEmpty()) return validFallbackId to fallbackName

        // Tier 3c: High-confidence banking abbreviation & keyword rules
        val rules = if (isCredit) incomeRules else expenseRules
        for (rule in rules) {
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
        primaryCashAccount: AccountEntity? = null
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
