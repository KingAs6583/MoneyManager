package com.fidluc.moneymanager.feature.debts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.database.model.AccountSubType
import com.fidluc.moneymanager.database.model.AccountType
import com.fidluc.moneymanager.database.model.DebtStatus
import com.fidluc.moneymanager.database.model.DebtType
import com.fidluc.moneymanager.database.model.JournalWithLegs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel orchestrating Personal Lending & Borrowing workflows,
 * ensuring automatic double-entry journal creation and native balance aggregation.
 */
class DebtLoanViewModel(
    private val debtLoanRepository: DebtLoanRepository,
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val _userMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DebtLoanUiState> = combine(
        debtLoanRepository.observeDebtLoanSummaries(),
        accountRepository.observeAccountsByType(AccountType.ASSET),
        _userMessage
    ) { summaries, assetAccounts, message ->
        val liquidAccounts = assetAccounts.filter {
            it.subType == AccountSubType.BANK ||
            it.subType == AccountSubType.CASH
        }

        val lent = summaries.filter { it.debtType == DebtType.LENT_TO_OTHER }
        val borrowed = summaries.filter { it.debtType == DebtType.BORROWED_FROM_OTHER }

        val totalLent = lent.filter { it.status == DebtStatus.ACTIVE }.sumOf { it.currentBalance }
        val totalBorrowed = borrowed.filter { it.status == DebtStatus.ACTIVE }.sumOf { it.currentBalance }

        DebtLoanUiState(
            lentDebts = lent,
            borrowedDebts = borrowed,
            bankAccounts = if (liquidAccounts.isNotEmpty()) liquidAccounts else assetAccounts,
            totalLentAmount = totalLent,
            totalBorrowedAmount = totalBorrowed,
            netLentBalance = totalLent - totalBorrowed,
            isLoading = false,
            userMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DebtLoanUiState(isLoading = true)
    )

    fun createLoan(
        counterpartyName: String,
        debtType: DebtType,
        amount: Double,
        bankAccountId: Long,
        dueDate: Long? = null,
        notes: String = ""
    ) {
        viewModelScope.launch {
            try {
                debtLoanRepository.createLoanWithLedgerEntry(
                    counterpartyName = counterpartyName,
                    debtType = debtType,
                    amount = amount,
                    bankAccountId = bankAccountId,
                    startDate = System.currentTimeMillis(),
                    dueDate = dueDate,
                    interestRate = 0.0,
                    notes = notes
                )
                _userMessage.value = if (debtType == DebtType.LENT_TO_OTHER) {
                    "Lent ₹$amount to $counterpartyName recorded."
                } else {
                    "Borrowed ₹$amount from $counterpartyName recorded."
                }
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record loan"
            }
        }
    }

    fun recordRepayment(
        debtId: Long,
        accountId: Long,
        debtType: DebtType,
        repaymentAmount: Double,
        bankAccountId: Long,
        notes: String = ""
    ) {
        viewModelScope.launch {
            try {
                debtLoanRepository.recordRepayment(
                    debtId = debtId,
                    accountId = accountId,
                    debtType = debtType,
                    repaymentAmount = repaymentAmount,
                    bankAccountId = bankAccountId,
                    notes = notes
                )
                _userMessage.value = "Repayment of ₹$repaymentAmount recorded."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record repayment"
            }
        }
    }

    fun observeRepaymentHistory(accountId: Long): Flow<List<JournalWithLegs>> =
        debtLoanRepository.observeRepaymentHistory(accountId)

    fun clearMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val debtLoanRepository: DebtLoanRepository,
        private val accountRepository: AccountRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DebtLoanViewModel(debtLoanRepository, accountRepository) as T
        }
    }
}
