package com.fidluc.moneymanager.feature.debts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    val kpiUiState: StateFlow<DebtLoanKpiUiState> = debtLoanRepository.observeDebtLoanSummaries()
        .map { summaries ->
            val lent =
                summaries.filter { it.debtType == DebtType.LENT_TO_OTHER && it.status == DebtStatus.ACTIVE }
            val borrowed =
                summaries.filter { it.debtType == DebtType.BORROWED_FROM_OTHER && it.status == DebtStatus.ACTIVE }
            val totalLent = lent.sumOf { it.currentBalance }
            val totalBorrowed = borrowed.sumOf { it.currentBalance }
            DebtLoanKpiUiState(
                totalLentAmount = totalLent,
                totalBorrowedAmount = totalBorrowed,
                netLentBalance = totalLent - totalBorrowed,
                isLoading = false
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DebtLoanKpiUiState(isLoading = true)
        )

    val lentTabUiState: StateFlow<DebtLoanLentTabUiState> =
        debtLoanRepository.observeDebtLoanSummaries()
            .map { summaries ->
                DebtLoanLentTabUiState(
                    lentDebts = summaries.filter { it.debtType == DebtType.LENT_TO_OTHER },
                    isLoading = false
                )
            }.flowOn(Dispatchers.Default).stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DebtLoanLentTabUiState(isLoading = true)
            )

    val borrowedTabUiState: StateFlow<DebtLoanBorrowedTabUiState> =
        debtLoanRepository.observeDebtLoanSummaries()
            .map { summaries ->
                DebtLoanBorrowedTabUiState(
                    borrowedDebts = summaries.filter { it.debtType == DebtType.BORROWED_FROM_OTHER },
                    isLoading = false
                )
            }.flowOn(Dispatchers.Default).stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DebtLoanBorrowedTabUiState(isLoading = true)
            )

    val bankAccountsUiState: StateFlow<DebtLoanBankAccountsUiState> =
        accountRepository.observeAccountsByType(AccountType.ASSET)
            .map { assetAccounts ->
                val liquidAccounts = assetAccounts.filter {
                    it.subType == AccountSubType.BANK ||
                            it.subType == AccountSubType.CASH
                }
                DebtLoanBankAccountsUiState(
                    bankAccounts = if (liquidAccounts.isNotEmpty()) liquidAccounts else assetAccounts,
                    isLoading = false
                )
            }.flowOn(Dispatchers.Default).stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DebtLoanBankAccountsUiState(isLoading = true)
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
