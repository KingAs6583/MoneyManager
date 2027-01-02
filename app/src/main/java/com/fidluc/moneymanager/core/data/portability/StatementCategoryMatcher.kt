package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.StatementMatchSource
import java.util.Locale

data class CategoryMatchResult(
    val categoryId: Long?,
    val categoryName: String,
    val matchSource: StatementMatchSource
)

/**
 * Offline, brand-neutral category matcher for bank and card statement descriptions.
 * Priority: Learned Rules -> Consistent Ledger History -> Transfer Guards (CC Payment / ATM)
 * -> Unique User Account/Loan/Category Tokens -> Generic Banking Keywords.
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
                "gas station",
                "filling station",
                "ev charging"
            ),
            categoryHints = listOf("fuel", "petrol", "transport", "travel", "auto")
        ),
        KeywordRule(
            keywords = listOf(
                "electricity",
                "power bill",
                "electric",
                "water bill",
                "municipal water",
                "water tax",
                "gas bill",
                "piped gas",
                "lpg",
                "png",
                "broadband",
                "internet",
                "fiber",
                "wifi",
                "recharge",
                "prepaid",
                "postpaid",
                "mobile bill",
                "dth",
                "cable tv",
                "toll",
                "utility",
                "bill pay",
                "ebill"
            ),
            categoryHints = listOf(
                "utilit",
                "bill",
                "electric",
                "internet",
                "broadband",
                "phone",
                "mobile"
            )
        ),
        KeywordRule(
            keywords = listOf("emi", "loan", "repayment", "mortgage", "instalment", "installment"),
            categoryHints = listOf("emi", "loan", "debt")
        ),
        KeywordRule(
            keywords = listOf("atm", "cash withdrawal", "atm wdl"),
            categoryHints = listOf("cash", "atm", "withdrawal")
        )
    )

    private val incomeRules = listOf(
        KeywordRule(
            keywords = listOf(
                "salary",
                "payroll",
                "sal cr",
                "monthly sal",
                "neft sal",
                "wages",
                "stipend"
            ),
            categoryHints = listOf("salary", "payroll", "income", "wages")
        ),
        KeywordRule(
            keywords = listOf(
                "interest",
                "int.pd",
                "int pd",
                "int cr",
                "int-div",
                "sb int",
                "savings int",
                "fd int",
                "rd int",
                "dividend",
                "div cr",
                "int "
            ),
            categoryHints = listOf("interest", "dividend", "investment", "passive")
        ),
        KeywordRule(
            keywords = listOf(
                "cashback",
                "cash back",
                "cb cr",
                "cb credit",
                "reward credit",
                "rewards"
            ),
            categoryHints = listOf("cashback", "reward", "other income", "income")
        )
    )

    private val atmKeywords = listOf(
        "atm",
        "atw",
        "cash wdl",
        "cash withdrawal",
        "atm wdl",
        "pos cash",
        "self withdrawal"
    )
    private val atmFeeGuardKeywords = listOf("atm fee", "atm chg", "atm charge", "surcharge")

    private val creditCardPaymentKeywords = listOf(
        "payment received",
        "thank you",
        "bbps",
        "autopay",
        "auto pay",
        "card payment",
        "neft payment",
        "imps payment",
        "upi payment",
        "bill payment",
        "cc payment"
    )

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
                                uniqueTokenMap[token] = null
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
        learnedRules: List<MerchantRuleEntity>,
        val historyMap: Map<Pair<String, Boolean>, Long> = emptyMap()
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
            learnedExpenseSorted = expList.sortedByDescending { it.first.length }
            learnedIncomeSorted = incList.sortedByDescending { it.first.length }
        }
    }

    /**
     * Extracts a canonical merchant pattern for saving & matching learned user rules and history.
     */
    fun extractMerchantPattern(description: String): String =
        StatementNarrationExtractor.extractMerchantPattern(description)

    fun matchCategoryWithSource(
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
        batchIndex: CategoryMatcherIndex? = null,
        rawDescription: String? = null,
        historyMap: Map<Pair<String, Boolean>, Long> = emptyMap()
    ): CategoryMatchResult = matchCategoryInternal(
        description = description,
        rawDescription = rawDescription,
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
        batchIndex = batchIndex,
        historyMap = historyMap
    )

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
        batchIndex: CategoryMatcherIndex? = null,
        rawDescription: String? = null,
        historyMap: Map<Pair<String, Boolean>, Long> = emptyMap()
    ): Pair<Long?, String> {
        val result = matchCategoryInternal(
            description = description,
            rawDescription = rawDescription,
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
            batchIndex = batchIndex,
            historyMap = historyMap
        )
        return result.categoryId to result.categoryName
    }

    private fun resolveAccountLabel(
        accountId: Long,
        pool: List<AccountEntity>,
        allTransferAccounts: List<AccountEntity>,
        formalLoans: List<AccountEntity>,
        brokerageAccounts: List<AccountEntity>,
        primaryCashAccount: AccountEntity?,
        primaryBankAccount: AccountEntity?
    ): Pair<Long, String>? {
        pool.firstOrNull { it.id == accountId }?.let { return it.id to it.name }
        val transfer = allTransferAccounts.firstOrNull { it.id == accountId }
            ?: formalLoans.firstOrNull { it.id == accountId }
            ?: brokerageAccounts.firstOrNull { it.id == accountId }
            ?: primaryCashAccount?.takeIf { it.id == accountId }
            ?: primaryBankAccount?.takeIf { it.id == accountId }
            ?: return null
        val prefix = if (
            transfer.subType == AccountSubType.RECEIVABLE ||
            transfer.subType == AccountSubType.PAYABLE
        ) {
            "P2P"
        } else {
            "Transfer"
        }
        return transfer.id to "$prefix: ${transfer.name}"
    }

    private fun matchCategoryInternal(
        description: String,
        rawDescription: String?,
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
        batchIndex: CategoryMatcherIndex?,
        historyMap: Map<Pair<String, Boolean>, Long>
    ): CategoryMatchResult {
        val pool = if (isCredit) incomeCategories else expenseCategories
        val fallbackId = if (isCredit) fallbackIncomeId else fallbackExpenseId
        val validFallbackId = if (allowUnrecognizedNull) null else fallbackId.takeIf { it > 0L }
        val fallbackName = validFallbackId?.let { id -> pool.firstOrNull { it.id == id }?.name }
            ?: if (isCredit) {
                if (isCreditCard) "Uncategorized Refund" else "Uncategorized Income"
            } else {
                "Uncategorized"
            }

        val combinedText = if (!rawDescription.isNullOrBlank() && rawDescription != description) {
            "$description $rawDescription"
        } else {
            description
        }
        val normalizedDesc = normalizeSpaces(combinedText)
        val rawLower = combinedText.lowercase(Locale.ROOT)
        val merchantPattern =
            extractMerchantPattern(rawDescription?.ifBlank { description } ?: description)

        // Tier 1: Learned user rules take highest priority
        val learnedMatch = findLearnedRuleMatch(
            merchantPattern = merchantPattern,
            normalizedDesc = normalizedDesc,
            rawLower = rawLower,
            isCredit = isCredit,
            learnedRules = learnedRules,
            batchIndex = batchIndex
        )
        if (learnedMatch != null) {
            resolveAccountLabel(
                accountId = learnedMatch.categoryId,
                pool = pool,
                allTransferAccounts = allTransferAccounts,
                formalLoans = formalLoans,
                brokerageAccounts = brokerageAccounts,
                primaryCashAccount = primaryCashAccount,
                primaryBankAccount = primaryBankAccount
            )?.let { (id, label) ->
                return CategoryMatchResult(id, label, StatementMatchSource.LEARNED_RULE)
            }
        }

        // Tier 2: Passive consistent Ledger History (>= 1 match, 100% single category)
        val effectiveHistory = batchIndex?.historyMap ?: historyMap
        if (merchantPattern.isNotBlank() && effectiveHistory.isNotEmpty()) {
            val histAccountId = effectiveHistory[merchantPattern to !isCredit]
            if (histAccountId != null) {
                resolveAccountLabel(
                    accountId = histAccountId,
                    pool = pool,
                    allTransferAccounts = allTransferAccounts,
                    formalLoans = formalLoans,
                    brokerageAccounts = brokerageAccounts,
                    primaryCashAccount = primaryCashAccount,
                    primaryBankAccount = primaryBankAccount
                )?.let { (id, label) ->
                    return CategoryMatchResult(id, label, StatementMatchSource.HISTORY)
                }
            }
        }

        // Tier 3a: Credit Card bill payments (inflow/Cr on a card) -> suggest transfer from primary Bank account
        if (isCreditCard && isCredit) {
            if (primaryBankAccount != null && creditCardPaymentKeywords.any { rawLower.contains(it) }) {
                return CategoryMatchResult(
                    primaryBankAccount.id,
                    "Transfer: ${primaryBankAccount.name}",
                    StatementMatchSource.TRANSFER_GUARD
                )
            }
            return CategoryMatchResult(validFallbackId, fallbackName, StatementMatchSource.NONE)
        }

        // Tier 3b: ATM cash withdrawal -> suggest transfer to Cash Wallet
        if (!isCredit &&
            primaryCashAccount != null &&
            atmKeywords.any { rawLower.contains(it) } &&
            atmFeeGuardKeywords.none { rawLower.contains(it) }
        ) {
            return CategoryMatchResult(
                primaryCashAccount.id,
                "Transfer: ${primaryCashAccount.name}",
                StatementMatchSource.TRANSFER_GUARD
            )
        }

        // Tier 4: User-defined Category, Formal Loan, & Brokerage/SIP Token Index
        val index = batchIndex ?: CategoryMatcherIndex(
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            formalLoans = formalLoans,
            brokerageAccounts = brokerageAccounts,
            learnedRules = learnedRules,
            historyMap = effectiveHistory
        )
        val primaryPoolIndex = if (isCredit) index.incomeIndex else index.expenseIndex
        primaryPoolIndex.findMatch(normalizedDesc, combinedText)?.let {
            return CategoryMatchResult(it.id, it.name, StatementMatchSource.USER_TOKEN)
        }
        if (!isCredit) {
            index.formalLoanIndex.findMatch(normalizedDesc, combinedText)?.let {
                return CategoryMatchResult(
                    it.id,
                    "Transfer: ${it.name}",
                    StatementMatchSource.USER_TOKEN
                )
            }
            index.brokerageIndex.findMatch(normalizedDesc, combinedText)?.let {
                return CategoryMatchResult(
                    it.id,
                    "Transfer: ${it.name}",
                    StatementMatchSource.USER_TOKEN
                )
            }
        }

        if (pool.isEmpty()) {
            return CategoryMatchResult(validFallbackId, fallbackName, StatementMatchSource.NONE)
        }

        // Tier 5: Brand-neutral generic banking abbreviation & keyword rules
        val rules = if (isCredit) incomeRules else expenseRules
        for (rule in rules) {
            if ("atm" in rule.categoryHints && atmFeeGuardKeywords.any { rawLower.contains(it) }) continue
            if (rule.keywords.any { rawLower.contains(it) }) {
                val matched = pool.firstOrNull { cat ->
                    val catLower = cat.name.lowercase(Locale.ROOT)
                    rule.categoryHints.any { hint -> catLower.contains(hint) }
                }
                if (matched != null) {
                    return CategoryMatchResult(
                        matched.id,
                        matched.name,
                        StatementMatchSource.KEYWORD
                    )
                }
            }
        }

        return CategoryMatchResult(validFallbackId, fallbackName, StatementMatchSource.NONE)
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
        val exact = if (merchantPattern.isNotBlank()) learnedMap?.get(merchantPattern) else null
        if (exact != null) return exact

        if (batchIndex != null) {
            val indexedCandidates =
                if (isCredit) batchIndex.learnedIncomeSorted else batchIndex.learnedExpenseSorted
            return indexedCandidates.firstOrNull { (pat, _) ->
                (merchantPattern.isNotBlank() && pat == merchantPattern) ||
                        normalizedDesc.contains(pat) ||
                        rawLower.contains(pat)
            }?.second
        }
        val candidates = learnedRules
            .filter { it.isExpense == !isCredit && it.normalizedPattern.isNotBlank() }
            .map { it.normalizedPattern.trim().lowercase(Locale.ROOT) to it }
            .filter { it.first.isNotEmpty() }
            .sortedByDescending { it.first.length }
        return candidates.firstOrNull { (pat, _) ->
            (merchantPattern.isNotBlank() && pat == merchantPattern) ||
                    normalizedDesc.contains(pat) ||
                    rawLower.contains(pat)
        }?.second
    }

    fun hasLearnedRuleMatch(
        description: String,
        isCredit: Boolean,
        learnedRules: List<MerchantRuleEntity>,
        batchIndex: CategoryMatcherIndex? = null,
        rawDescription: String? = null
    ): Boolean {
        if (learnedRules.isEmpty()) return false
        val combined = if (!rawDescription.isNullOrBlank() && rawDescription != description) {
            "$description $rawDescription"
        } else {
            description
        }
        val merchantPattern =
            extractMerchantPattern(rawDescription?.ifBlank { description } ?: description)
        val normalizedDesc = normalizeSpaces(combined)
        val rawLower = combined.lowercase(Locale.ROOT)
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
        allTransferAccounts: List<AccountEntity> = emptyList(),
        historyMap: Map<Pair<String, Boolean>, Long> = emptyMap()
    ): StatementImportPreview {
        val batchIndex = CategoryMatcherIndex(
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            formalLoans = formalLoans,
            brokerageAccounts = brokerageAccounts,
            learnedRules = learnedRules,
            historyMap = historyMap
        )
        val enrichedRows = preview.validRows.map { row ->
            val isCredit = row.creditAmount > 0.0 && row.debitAmount == 0.0
            val match = matchCategoryInternal(
                description = row.description,
                rawDescription = row.rawDescription,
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
                batchIndex = batchIndex,
                historyMap = historyMap
            )
            row.copy(
                suggestedCategoryId = match.categoryId,
                suggestedCategoryName = match.categoryName,
                matchSource = match.matchSource
            )
        }
        return preview.copy(validRows = enrichedRows)
    }
}
