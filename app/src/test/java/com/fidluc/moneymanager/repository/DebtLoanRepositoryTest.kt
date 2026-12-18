package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DebtLoanRepositoryTest : BaseDatabaseTest() {

    private lateinit var debtLoanRepository: DebtLoanRepository

    @Before
    override fun setUp() {
        super.setUp()
        debtLoanRepository = DebtLoanRepository(
            debtLoanDao = debtLoanDao,
            accountDao = accountDao,
            ledgerDao = ledgerDao,
            ioDispatcher = Dispatchers.Unconfined,
            database = db
        )
    }

    @Test
    fun repeatLoanToSameCounterparty_reusesAccountAndDoesNotCrash() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Main Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        // 1. Initial loan of 500 to "Rahul"
        val firstDebtId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Rahul",
            debtType = DebtType.LENT_TO_OTHER,
            amount = 500.0,
            bankAccountId = bankAccountId
        )
        assertTrue(firstDebtId > 0)

        val firstDebt = debtLoanRepository.getDebtLoanById(firstDebtId)
        assertNotNull(firstDebt)
        val initialAccountId = firstDebt!!.accountId

        var balance = debtLoanRepository.observeOutstandingBalance(initialAccountId).first()
        assertEquals(500.0, balance, 0.001)

        // 2. Second loan of 200 to the same person "Rahul" (without existingAccountId)
        val secondDebtId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Rahul",
            debtType = DebtType.LENT_TO_OTHER,
            amount = 200.0,
            bankAccountId = bankAccountId
        )
        // Should reuse existing debt record and account
        assertEquals(firstDebtId, secondDebtId)

        balance = debtLoanRepository.observeOutstandingBalance(initialAccountId).first()
        assertEquals(700.0, balance, 0.001)

        // Ensure accounts table only has 1 "Receivable: Rahul"
        val accounts = accountDao.getAllAccounts()
        val rahulAccounts = accounts.filter { it.name == "Receivable: Rahul" }
        assertEquals(1, rahulAccounts.size)

        // 3. Partial repayment of 300
        debtLoanRepository.recordRepayment(
            debtId = firstDebtId,
            accountId = initialAccountId,
            debtType = DebtType.LENT_TO_OTHER,
            repaymentAmount = 300.0,
            bankAccountId = bankAccountId
        )

        balance = debtLoanRepository.observeOutstandingBalance(initialAccountId).first()
        assertEquals(400.0, balance, 0.001)

        val debtAfterRepay = debtLoanRepository.getDebtLoanById(firstDebtId)
        assertNotNull(debtAfterRepay)
        assertEquals(DebtStatus.ACTIVE, debtAfterRepay!!.status)

        // 4. Final repayment of 400 settling the loan
        debtLoanRepository.recordRepayment(
            debtId = firstDebtId,
            accountId = initialAccountId,
            debtType = DebtType.LENT_TO_OTHER,
            repaymentAmount = 400.0,
            bankAccountId = bankAccountId
        )

        balance = debtLoanRepository.observeOutstandingBalance(initialAccountId).first()
        assertEquals(0.0, balance, 0.001)

        val settledDebt = debtLoanRepository.getDebtLoanById(firstDebtId)
        assertNotNull(settledDebt)
        assertEquals(DebtStatus.SETTLED, settledDebt!!.status)
    }

    @Test
    fun formalLoanCreation_updatesLiabilitiesAndSupportsRepayment() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Main Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        val loanId = debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "HDFC Auto",
            debtType = DebtType.FORMAL_LOAN,
            amount = 15000.0,
            bankAccountId = bankAccountId
        )
        assertTrue(loanId > 0)

        val loan = debtLoanRepository.getDebtLoanById(loanId)
        assertNotNull(loan)
        assertEquals(DebtType.FORMAL_LOAN, loan!!.debtType)

        val balance = debtLoanRepository.observeOutstandingBalance(loan.accountId).first()
        assertEquals(15000.0, balance, 0.001)
    }

    @Test
    fun createLoanWithLedgerEntry_invalidBankAccount_rollsBackAccountAndDebt() = runTest {
        val initialAccounts = accountDao.getAllAccounts().size
        val initialDebts = debtLoanDao.getAllDebts().size

        var failed = false
        try {
            debtLoanRepository.createLoanWithLedgerEntry(
                counterpartyName = "Rollback Test Person",
                debtType = DebtType.LENT_TO_OTHER,
                amount = 2500.0,
                bankAccountId = 999_999L
            )
        } catch (_: Exception) {
            failed = true
        }

        assertTrue(failed)
        assertEquals(initialAccounts, accountDao.getAllAccounts().size)
        assertEquals(initialDebts, debtLoanDao.getAllDebts().size)
    }
}
