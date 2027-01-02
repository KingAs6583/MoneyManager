package com.fidluc.moneymanager.domain.statements

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StatementTriageClassifierTest {

    private val loanAccount = AccountEntity(
        id = 101L,
        name = "HDFC Home Loan",
        type = AccountType.LIABILITY,
        subType = AccountSubType.LOAN
    )

    private val formalLoan = DebtLoanEntity(
        id = 1L,
        accountId = 101L,
        counterpartyName = "HDFC Home Finance",
        debtType = DebtType.FORMAL_LOAN,
        principalAmount = 2_500_000.0,
        interestRate = 8.5,
        emiAmount = 24500.0,
        startDate = 1700000000000L,
        status = DebtStatus.ACTIVE
    )

    @Test
    fun classifyRow_detectsBankAndCardCharges() {
        val smsFee = StatementTriageClassifier.classifyRow(
            description = "SMS ALERT CHARGES QTR",
            debitAmount = 17.70,
            creditAmount = 0.0
        )
        assertEquals(StagedTriageBucket.BANK_CHARGES, smsFee.bucket)

        val amcFee = StatementTriageClassifier.classifyRow(
            description = "ANNUAL CARD AMC FEE GST",
            debitAmount = 590.0,
            creditAmount = 0.0,
            isCreditCard = true
        )
        assertEquals(StagedTriageBucket.BANK_CHARGES, amcFee.bucket)
    }

    @Test
    fun classifyRow_detectsEmiByKeywordAndAmountMatchAgainstLoan() {
        val byKeyword = StatementTriageClassifier.classifyRow(
            description = "NACH HDFC HOME FINANCE EMI 12",
            debitAmount = 24500.0,
            creditAmount = 0.0,
            formalLoans = listOf(formalLoan),
            loanAccounts = listOf(loanAccount)
        )
        assertEquals(StagedTriageBucket.EMI_LOAN, byKeyword.bucket)
        assertNotNull(byKeyword.matchedLoanCandidate)
        assertEquals(101L, byKeyword.matchedLoanCandidate!!.loanAccountId)

        val byExactEmiAmountOnly = StatementTriageClassifier.classifyRow(
            description = "AUTODEBIT MANDATE 99210 HDFC",
            debitAmount = 24500.0,
            creditAmount = 0.0,
            formalLoans = listOf(formalLoan),
            loanAccounts = listOf(loanAccount)
        )
        assertEquals(StagedTriageBucket.EMI_LOAN, byExactEmiAmountOnly.bucket)
        assertEquals(101L, byExactEmiAmountOnly.matchedLoanCandidate?.loanAccountId)
    }

    @Test
    fun classifyRow_detectsIncomeAndLeavesP2pInSandbox() {
        val salary = StatementTriageClassifier.classifyRow(
            description = "NEFT SALARY CREDIT ACME TECH",
            debitAmount = 0.0,
            creditAmount = 95000.0
        )
        assertEquals(StagedTriageBucket.INCOME, salary.bucket)
        assertEquals(IncomeTriageKind.SALARY, salary.incomeKind)

        val dividend = StatementTriageClassifier.classifyRow(
            description = "ACH DIV INFOSYS LTD",
            debitAmount = 0.0,
            creditAmount = 1400.0
        )
        assertEquals(StagedTriageBucket.INCOME, dividend.bucket)
        assertEquals(IncomeTriageKind.DIVIDEND, dividend.incomeKind)

        val interest = StatementTriageClassifier.classifyRow(
            description = "INT.PD SAVINGS 01APR-30JUN",
            debitAmount = 0.0,
            creditAmount = 320.50
        )
        assertEquals(StagedTriageBucket.INCOME, interest.bucket)
        assertEquals(IncomeTriageKind.INTEREST, interest.incomeKind)

        val p2pCredit = StatementTriageClassifier.classifyRow(
            description = "UPI/RAHUL SHARMA/552109/SPLIT",
            debitAmount = 0.0,
            creditAmount = 850.0
        )
        assertEquals(StagedTriageBucket.SANDBOX_GENERAL, p2pCredit.bucket)
        assertNull(p2pCredit.incomeKind)

        val ccPayment = StatementTriageClassifier.classifyRow(
            description = "NEFT INT.PD PAYMENT THANK YOU",
            debitAmount = 0.0,
            creditAmount = 5000.0,
            isCreditCard = true
        )
        assertEquals(StagedTriageBucket.SANDBOX_GENERAL, ccPayment.bucket)
    }

    @Test
    fun classifyRow_detectsUtilitiesSubCategories() {
        assertEquals(
            "Electricity",
            StatementTriageClassifier.classifyRow(
                "CITY ELECTRICITY BILL",
                1850.0,
                0.0
            ).utilitySubCategory
        )
        assertEquals(
            "Water",
            StatementTriageClassifier.classifyRow(
                "MUNICIPAL WATER BILL",
                420.0,
                0.0
            ).utilitySubCategory
        )
        assertEquals(
            "Mobile & DTH Recharge",
            StatementTriageClassifier.classifyRow(
                "UPI/PREPAID RECHARGE",
                299.0,
                0.0
            ).utilitySubCategory
        )
        assertEquals(
            "Internet & Broadband",
            StatementTriageClassifier.classifyRow(
                "FIBERNET BROADBAND",
                1179.0,
                0.0
            ).utilitySubCategory
        )
        assertEquals(
            "Gas",
            StatementTriageClassifier.classifyRow(
                "PIPED GAS PNG BILL",
                650.0,
                0.0
            ).utilitySubCategory
        )
    }

    @Test
    fun classifyRow_learnedUserRuleBypassesTriage() {
        val overridden = StatementTriageClassifier.classifyRow(
            description = "SMS ALERT CHARGES",
            debitAmount = 20.0,
            creditAmount = 0.0,
            hasLearnedRuleMatch = true
        )
        assertEquals(StagedTriageBucket.SANDBOX_GENERAL, overridden.bucket)
    }

    @Test
    fun classifyRow_detectsCashbackOnBankAndCreditCardAndExcludesRepayment() {
        val bankCashback = StatementTriageClassifier.classifyRow(
            description = "GPAY CASHBACK CREDIT",
            debitAmount = 0.0,
            creditAmount = 150.0,
            isCreditCard = false
        )
        assertEquals(StagedTriageBucket.INCOME, bankCashback.bucket)
        assertEquals(IncomeTriageKind.CASHBACK, bankCashback.incomeKind)

        val cardCashback = StatementTriageClassifier.classifyRow(
            description = "CRED CASHBACK REWARD CREDIT",
            debitAmount = 0.0,
            creditAmount = 320.0,
            isCreditCard = true
        )
        assertEquals(StagedTriageBucket.INCOME, cardCashback.bucket)
        assertEquals(IncomeTriageKind.CASHBACK, cardCashback.incomeKind)

        val cardPaymentWithRewardText = StatementTriageClassifier.classifyRow(
            description = "PAYMENT RECEIVED THANK YOU CASHBACK",
            debitAmount = 0.0,
            creditAmount = 5000.0,
            isCreditCard = true
        )
        assertEquals(StagedTriageBucket.SANDBOX_GENERAL, cardPaymentWithRewardText.bucket)
    }
}
