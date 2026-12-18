package com.fidluc.moneymanager.core.ui.components

import com.fidluc.moneymanager.data.database.model.AccountSubType
import org.junit.Assert.assertEquals
import org.junit.Test

class StandardTransactionCardHelperTest {

    @Test
    fun p2pReceivable_lendAndRepay_usesCashPerspectivePrefixColorAndLabel() {
        val bankId = 10L
        val rahulId = 20L

        val lendViewOnRahul = resolveTransferPresentation(
            isIncome = false,
            isExpense = false,
            isTransfer = true,
            viewingAccountId = rahulId,
            debitAccountId = rahulId,
            creditAccountId = bankId,
            sourceAcc = "HDFC Bank",
            destAcc = "Receivable: Rahul",
            viewingSubType = AccountSubType.RECEIVABLE,
            sourceSubType = AccountSubType.BANK,
            destSubType = AccountSubType.RECEIVABLE
        )
        assertEquals("-", lendViewOnRahul.prefix)
        assertEquals(TransferColorRole.EXPENSE, lendViewOnRahul.colorRole)
        assertEquals("Lent via HDFC Bank", lendViewOnRahul.routingString)

        val repayViewOnRahul = resolveTransferPresentation(
            isIncome = false,
            isExpense = false,
            isTransfer = true,
            viewingAccountId = rahulId,
            debitAccountId = bankId,
            creditAccountId = rahulId,
            sourceAcc = "Receivable: Rahul",
            destAcc = "HDFC Bank",
            viewingSubType = AccountSubType.RECEIVABLE,
            sourceSubType = AccountSubType.RECEIVABLE,
            destSubType = AccountSubType.BANK
        )
        assertEquals("+", repayViewOnRahul.prefix)
        assertEquals(TransferColorRole.INCOME, repayViewOnRahul.colorRole)
        assertEquals("Repaid into HDFC Bank", repayViewOnRahul.routingString)
    }

    @Test
    fun p2pPayable_borrowAndPayBack_usesCashPerspectivePrefixColorAndLabel() {
        val bankId = 10L
        val amitId = 30L

        val borrowViewOnAmit = resolveTransferPresentation(
            isIncome = false,
            isExpense = false,
            isTransfer = true,
            viewingAccountId = amitId,
            debitAccountId = bankId,
            creditAccountId = amitId,
            sourceAcc = "Payable: Amit",
            destAcc = "HDFC Bank",
            viewingSubType = AccountSubType.PAYABLE,
            sourceSubType = AccountSubType.PAYABLE,
            destSubType = AccountSubType.BANK
        )
        assertEquals("+", borrowViewOnAmit.prefix)
        assertEquals(TransferColorRole.INCOME, borrowViewOnAmit.colorRole)
        assertEquals("Borrowed into HDFC Bank", borrowViewOnAmit.routingString)

        val payBackViewOnAmit = resolveTransferPresentation(
            isIncome = false,
            isExpense = false,
            isTransfer = true,
            viewingAccountId = amitId,
            debitAccountId = amitId,
            creditAccountId = bankId,
            sourceAcc = "HDFC Bank",
            destAcc = "Payable: Amit",
            viewingSubType = AccountSubType.PAYABLE,
            sourceSubType = AccountSubType.BANK,
            destSubType = AccountSubType.PAYABLE
        )
        assertEquals("-", payBackViewOnAmit.prefix)
        assertEquals(TransferColorRole.EXPENSE, payBackViewOnAmit.colorRole)
        assertEquals("Paid back via HDFC Bank", payBackViewOnAmit.routingString)
    }

    @Test
    fun loanAndCreditCard_andBankToP2p_usesClearLabels() {
        val bankId = 10L
        val loanId = 40L
        val cardId = 50L
        val rahulId = 20L

        val loanPayment = resolveTransferPresentation(
            isIncome = false,
            isExpense = false,
            isTransfer = true,
            viewingAccountId = loanId,
            debitAccountId = loanId,
            creditAccountId = bankId,
            sourceAcc = "HDFC Bank",
            destAcc = "Auto Loan",
            viewingSubType = AccountSubType.LOAN,
            sourceSubType = AccountSubType.BANK,
            destSubType = AccountSubType.LOAN
        )
        assertEquals("-", loanPayment.prefix)
        assertEquals(TransferColorRole.EXPENSE, loanPayment.colorRole)
        assertEquals("Paid via HDFC Bank", loanPayment.routingString)

        val cardBillPay = resolveTransferPresentation(
            isIncome = false,
            isExpense = false,
            isTransfer = true,
            viewingAccountId = cardId,
            debitAccountId = cardId,
            creditAccountId = bankId,
            sourceAcc = "HDFC Bank",
            destAcc = "Credit Card",
            viewingSubType = AccountSubType.CREDIT_CARD,
            sourceSubType = AccountSubType.BANK,
            destSubType = AccountSubType.CREDIT_CARD
        )
        assertEquals("+", cardBillPay.prefix)
        assertEquals(TransferColorRole.INCOME, cardBillPay.colorRole)
        assertEquals("Bill paid from HDFC Bank", cardBillPay.routingString)

        val bankToRahul = resolveTransferPresentation(
            isIncome = false,
            isExpense = false,
            isTransfer = true,
            viewingAccountId = bankId,
            debitAccountId = rahulId,
            creditAccountId = bankId,
            sourceAcc = "HDFC Bank",
            destAcc = "Receivable: Rahul",
            viewingSubType = AccountSubType.BANK,
            sourceSubType = AccountSubType.BANK,
            destSubType = AccountSubType.RECEIVABLE
        )
        assertEquals("-", bankToRahul.prefix)
        assertEquals(TransferColorRole.EXPENSE, bankToRahul.colorRole)
        assertEquals("Lent to Receivable: Rahul", bankToRahul.routingString)
    }
}
