package com.fidluc.moneymanager.domain.statements

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

enum class IncomeTriageKind(val defaultCategoryName: String) {
    SALARY("Salary & Wages"),
    DIVIDEND("Dividend Income"),
    INTEREST("Interest Income"),
    CASHBACK("Rewards & Cashback")
}

data class LoanMatchCandidate(
    val loanAccountId: Long,
    val loanName: String,
    val lenderName: String,
    val expectedEmi: Double?,
    val interestRate: Double,
    val score: Int
)

data class TriageClassification(
    val bucket: StagedTriageBucket,
    val suggestedLabel: String? = null,
    val matchedLoanCandidate: LoanMatchCandidate? = null,
    val incomeKind: IncomeTriageKind? = null,
    val utilitySubCategory: String? = null
)

/**
 * Pure Kotlin, brand-neutral classifier assigning each imported statement row to its
 * Guided Triage bucket (Bank Charges, EMIs & Loans, Structured Income, Utilities & Bills)
 * or leaving general/P2P items in Sandbox.
 * Specific lenders/utilities are matched dynamically from the user's own active loan/account names.
 */
object StatementTriageClassifier {

    private val bankChargeKeywords = listOf(
        "sms charge", "sms chg", "sms alert", "amc ", "amc-", "annual fee",
        "annual maint", "maintenance chg", "maint fee", "min bal", "non maint",
        "non-maintenance", "mab chg", "cheque bounce", "chq return", "ecs return",
        "nach return", "debit interest", "int charged", "int.chg", "finance charge",
        "late fee", "late payment", "overlimit", "forex markup", "markup fee",
        "conv fee", "convenience fee", "convenience", "processing fee", "penalty",
        "overdraft", "returned", "gst on fee", "gst on chg", "gst chg",
        "cgst", "sgst", "igst", "stamp duty", "commission", "renewal fee",
        "joining fee", "foreign txn", "currency conv", "card fee", "bank charge",
        "folio chg", "folio charge", "imps chg", "neft chg", "rtgs chg",
        "atm fee", "debit card fee", "issuance fee", "service charge"
    )

    private val emiKeywords = listOf(
        "emi", "loan", "instalment", "installment", "mortgage", "nach", "ach dr",
        "ecs", "auto debit", "mandate", "repayment", "housing fin", "car loan",
        "home loan", "auto loan", "personal loan", "education loan", "gold loan",
        "consumer durable"
    )

    private val salaryKeywords = listOf(
        "salary", "payroll", "sal cr", "monthly sal", "neft sal", "wages",
        "stipend", "sal-", "salary/", "bonus cr", "bonus", "reimbursement"
    )

    private val dividendKeywords = listOf(
        "dividend", "div cr", "ach div", "int-div", "interim div",
        "final div", "div payout", "nach div"
    )

    private val interestIncomeKeywords = listOf(
        "int.pd", "int pd", "int cr", "savings int", "fd int", "rd int",
        "sb int", "interest cr", "interest paid", "interest earned",
        "quarterly int", "int.credit"
    )

    private val cashbackKeywords = listOf(
        "cashback", "cash back", "cb credit", "cb cr",
        "reward credit", "reward points", "rewards"
    )

    private val creditCardRepaymentGuard = listOf(
        "payment received", "thank you", "autopay", "auto pay",
        "bbps", "card payment", "cc payment", "bill payment"
    )

    private data class UtilityRule(
        val subCategoryName: String,
        val keywords: List<String>
    )

    private val utilityRules = listOf(
        UtilityRule(
            subCategoryName = "Electricity",
            keywords = listOf("electricity", "power bill", "electric bill", "electric", "ebill")
        ),
        UtilityRule(
            subCategoryName = "Water",
            keywords = listOf("water bill", "municipal water", "water tax", "water supply")
        ),
        UtilityRule(
            subCategoryName = "Mobile & DTH Recharge",
            keywords = listOf(
                "recharge", "prepaid", "postpaid", "mobile bill",
                "dth", "cable tv", "toll", "telecom"
            )
        ),
        UtilityRule(
            subCategoryName = "Internet & Broadband",
            keywords = listOf("broadband", "wifi", "internet", "fiber", "fibernet", "dsl")
        ),
        UtilityRule(
            subCategoryName = "Gas",
            keywords = listOf("gas bill", "piped gas", "lpg", "png bill", "png")
        )
    )

    private val tokenSplitRegex = Regex("[^a-z0-9]+")
    private val lenderStopWords = setOf(
        "bank", "loan", "ltd", "limited", "finance", "fin", "india",
        "home", "personal", "auto", "emi", "account"
    )

    /**
     * Classifies a single statement row into its Guided Triage bucket.
     * Rows matching explicit user-learned merchant rules bypass Triage stages
     * and land in [StagedTriageBucket.SANDBOX_GENERAL] with their learned classification intact.
     */
    fun classifyRow(
        description: String,
        debitAmount: Double,
        creditAmount: Double,
        isCreditCard: Boolean = false,
        formalLoans: List<DebtLoanEntity> = emptyList(),
        loanAccounts: List<AccountEntity> = emptyList(),
        hasLearnedRuleMatch: Boolean = false,
        rawDescription: String? = null
    ): TriageClassification {
        if (hasLearnedRuleMatch) {
            return TriageClassification(bucket = StagedTriageBucket.SANDBOX_GENERAL)
        }

        val combined = if (!rawDescription.isNullOrBlank() && rawDescription != description) {
            "$description $rawDescription"
        } else {
            description
        }
        val lower = combined.lowercase(Locale.ROOT)
        val isDebit = debitAmount > 0.0 && creditAmount == 0.0
        val isCredit = creditAmount > 0.0 && debitAmount == 0.0

        if (isDebit) {
            if (bankChargeKeywords.any { lower.contains(it) }) {
                return TriageClassification(
                    bucket = StagedTriageBucket.BANK_CHARGES,
                    suggestedLabel = "Bank & Card Charges"
                )
            }

            val bestLoan = findBestLoanMatch(
                lowerDesc = lower,
                debitAmount = debitAmount,
                formalLoans = formalLoans,
                loanAccounts = loanAccounts
            )
            val matchesEmiKw = emiKeywords.any { lower.contains(it) }
            if (matchesEmiKw || (bestLoan != null && bestLoan.score >= 50)) {
                return TriageClassification(
                    bucket = StagedTriageBucket.EMI_LOAN,
                    matchedLoanCandidate = bestLoan
                )
            }

            val utilitySub = detectUtilitySubCategory(lower)
            if (utilitySub != null) {
                return TriageClassification(
                    bucket = StagedTriageBucket.UTILITIES,
                    utilitySubCategory = utilitySub
                )
            }
        } else if (isCredit) {
            val isCardPayment = isCreditCard && creditCardRepaymentGuard.any { lower.contains(it) }
            if (!isCardPayment && cashbackKeywords.any { lower.contains(it) }) {
                return TriageClassification(
                    bucket = StagedTriageBucket.INCOME,
                    incomeKind = IncomeTriageKind.CASHBACK
                )
            }
            if (!isCreditCard) {
                if (salaryKeywords.any { lower.contains(it) }) {
                    return TriageClassification(
                        bucket = StagedTriageBucket.INCOME,
                        incomeKind = IncomeTriageKind.SALARY
                    )
                }
                if (dividendKeywords.any { lower.contains(it) }) {
                    return TriageClassification(
                        bucket = StagedTriageBucket.INCOME,
                        incomeKind = IncomeTriageKind.DIVIDEND
                    )
                }
                if (interestIncomeKeywords.any { lower.contains(it) }) {
                    return TriageClassification(
                        bucket = StagedTriageBucket.INCOME,
                        incomeKind = IncomeTriageKind.INTEREST
                    )
                }
            }
        }

        return TriageClassification(bucket = StagedTriageBucket.SANDBOX_GENERAL)
    }

    fun detectUtilitySubCategory(descriptionLower: String): String? {
        for (rule in utilityRules) {
            if (rule.keywords.any { descriptionLower.contains(it) }) {
                return rule.subCategoryName
            }
        }
        return null
    }

    fun findBestLoanMatch(
        lowerDesc: String,
        debitAmount: Double,
        formalLoans: List<DebtLoanEntity>,
        loanAccounts: List<AccountEntity>
    ): LoanMatchCandidate? {
        val accountsById = loanAccounts.associateBy { it.id }
        val activeFormalLoans = formalLoans.filter {
            it.debtType == DebtType.FORMAL_LOAN && it.status == DebtStatus.ACTIVE
        }
        val descTokens = tokenSplitRegex.split(lowerDesc)
            .filter { it.length >= 3 && it !in lenderStopWords }
            .toHashSet()

        var best: LoanMatchCandidate? = null
        val seenAccountIds = HashSet<Long>(activeFormalLoans.size + loanAccounts.size)

        for (loan in activeFormalLoans) {
            seenAccountIds.add(loan.accountId)
            val accName = accountsById[loan.accountId]?.name ?: loan.counterpartyName
            var score = scoreNameTokens(descTokens, lowerDesc, loan.counterpartyName, accName)
            val expectedEmi = loan.emiAmount
            if (expectedEmi != null && expectedEmi > 0.0 && debitAmount > 0.0) {
                val tolerance = max(2.0, expectedEmi * 0.005)
                if (abs(debitAmount - expectedEmi) <= tolerance) {
                    score += 55
                }
            }
            if (score > 0 && (best == null || score > best.score)) {
                best = LoanMatchCandidate(
                    loanAccountId = loan.accountId,
                    loanName = accName,
                    lenderName = loan.counterpartyName,
                    expectedEmi = expectedEmi,
                    interestRate = loan.interestRate,
                    score = score
                )
            }
        }

        for (acc in loanAccounts) {
            if (acc.subType != AccountSubType.LOAN || acc.id in seenAccountIds) continue
            val score = scoreNameTokens(descTokens, lowerDesc, acc.name, acc.name)
            if (score > 0 && (best == null || score > best.score)) {
                best = LoanMatchCandidate(
                    loanAccountId = acc.id,
                    loanName = acc.name,
                    lenderName = acc.name,
                    expectedEmi = null,
                    interestRate = 0.0,
                    score = score
                )
            }
        }

        return best
    }

    private fun scoreNameTokens(
        descTokens: Set<String>,
        lowerDesc: String,
        lenderName: String,
        accountName: String
    ): Int {
        var score = 0
        val lenderLower = lenderName.trim().lowercase(Locale.ROOT)
        val accLower = accountName.trim().lowercase(Locale.ROOT)
        if (lenderLower.length >= 4 && lowerDesc.contains(lenderLower)) score += 60
        if (accLower.length >= 4 && lowerDesc.contains(accLower)) score += 50

        val nameTokens = (tokenSplitRegex.split(lenderLower) + tokenSplitRegex.split(accLower))
            .filter { it.length >= 4 && it !in lenderStopWords }
            .distinct()
        val matchedTokens = nameTokens.count { it in descTokens }
        if (matchedTokens > 0) {
            score += matchedTokens * 30
        }
        return score
    }
}
