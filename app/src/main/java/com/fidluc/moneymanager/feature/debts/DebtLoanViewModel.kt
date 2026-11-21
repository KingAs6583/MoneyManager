package com.fidluc.moneymanager.feature.debts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtArchiveFilter
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

data class CounterpartyOption(
    val accountId: Long,
    val name: String,
    val debtType: DebtType,
    val currentBalance: Double
)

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

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _archiveFilter = MutableStateFlow(DebtArchiveFilter.ACTIVE)
    val archiveFilter: StateFlow<DebtArchiveFilter> = _archiveFilter.asStateFlow()

    val counterpartyOptions: StateFlow<List<CounterpartyOption>> = combine(
        debtLoanRepository.observeDebtLoanSummaries(),
        accountRepository.observeAllActiveAccounts()
    ) { summaries, accounts ->
        val options = mutableListOf<CounterpartyOption>()
        val seenAccountIds = mutableSetOf<Long>()

        for (s in summaries) {
            options.add(
                CounterpartyOption(
                    accountId = s.accountId,
                    name = s.counterpartyName,
                    debtType = s.debtType,
                    currentBalance = s.currentBalance
                )
            )
            seenAccountIds.add(s.accountId)
        }

        for (a in accounts) {
            if (a.id !in seenAccountIds) {
                when (a.subType) {
                    AccountSubType.RECEIVABLE -> {
                        val cleanName = a.name.removePrefix("Receivable: ").trim()
                        options.add(
                            CounterpartyOption(
                                accountId = a.id,
                                name = cleanName,
                                debtType = DebtType.LENT_TO_OTHER,
                                currentBalance = 0.0
                            )
                        )
                    }

                    AccountSubType.PAYABLE -> {
                        val cleanName = a.name.removePrefix("Payable: ").trim()
                        options.add(
                            CounterpartyOption(
                                accountId = a.id,
                                name = cleanName,
                                debtType = DebtType.BORROWED_FROM_OTHER,
                                currentBalance = 0.0
                            )
                        )
                    }

                    AccountSubType.LOAN -> {
                        val cleanName = a.name.removePrefix("Loan: ").trim()
                        options.add(
                            CounterpartyOption(
                                accountId = a.id,
                                name = cleanName,
                                debtType = DebtType.FORMAL_LOAN,
                                currentBalance = 0.0
                            )
                        )
                    }

                    else -> Unit
                }
            }
        }
        options.distinctBy { "${it.debtType}_${it.name.lowercase()}" }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    @OptIn(FlowPreview::class)
    private val debouncedSearchQuery = _searchQuery
        .debounce(250L)
        .distinctUntilChanged()

    val kpiUiState: StateFlow<DebtLoanKpiUiState> = debtLoanRepository.observeDebtLoanSummaries()
        .map { summaries ->
            val now = System.currentTimeMillis()
            val sevenDaysMillis = TimeUnit.DAYS.toMillis(7)

            val activeLent =
                summaries.filter { it.debtType == DebtType.LENT_TO_OTHER && it.status == DebtStatus.ACTIVE && it.currentBalance > 0.001 }
            val settledLent =
                summaries.filter { it.debtType == DebtType.LENT_TO_OTHER && (it.status == DebtStatus.SETTLED || it.currentBalance <= 0.001) }
            val activeBorrowed =
                summaries.filter { (it.debtType == DebtType.BORROWED_FROM_OTHER || it.debtType == DebtType.FORMAL_LOAN) && it.status == DebtStatus.ACTIVE && it.currentBalance > 0.001 }
            val settledBorrowed =
                summaries.filter { (it.debtType == DebtType.BORROWED_FROM_OTHER || it.debtType == DebtType.FORMAL_LOAN) && (it.status == DebtStatus.SETTLED || it.currentBalance <= 0.001) }

            val totalLent = activeLent.sumOf { it.currentBalance }
            val totalBorrowed = activeBorrowed.sumOf { it.currentBalance }

            val allActive = activeLent + activeBorrowed
            val urgentList = allActive.filter { debt ->
                debt.dueDate != null && (debt.dueDate < now || (debt.dueDate - now) <= sevenDaysMillis)
            }.sortedWith(
                compareBy<DebtLoanSummaryTuple>(
                    { if (it.dueDate != null && it.dueDate < now) 0 else 1 },
                    { it.dueDate ?: Long.MAX_VALUE }
                ).thenByDescending { it.currentBalance }
            )

            DebtLoanKpiUiState(
                totalLentAmount = totalLent,
                totalBorrowedAmount = totalBorrowed,
                netLentBalance = totalLent - totalBorrowed,
                activeLentCount = activeLent.size,
                settledLentCount = settledLent.size,
                activeBorrowedCount = activeBorrowed.size,
                settledBorrowedCount = settledBorrowed.size,
                urgentDebts = urgentList,
                isLoading = false
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DebtLoanKpiUiState(isLoading = true)
        )

    val lentTabUiState: StateFlow<DebtLoanLentTabUiState> = combine(
        debtLoanRepository.observeDebtLoanSummaries(),
        _archiveFilter,
        debouncedSearchQuery
    ) { summaries, filter, query ->
        val now = System.currentTimeMillis()
        val sevenDaysMillis = TimeUnit.DAYS.toMillis(7)

        val filteredByType = summaries.filter { it.debtType == DebtType.LENT_TO_OTHER }
        val filteredByArchive = when (filter) {
            DebtArchiveFilter.ACTIVE -> filteredByType.filter { it.status == DebtStatus.ACTIVE && it.currentBalance > 0.001 }
            DebtArchiveFilter.SETTLED -> filteredByType.filter { it.status == DebtStatus.SETTLED || it.currentBalance <= 0.001 }
        }

        val filteredByQuery = if (query.isBlank()) {
            filteredByArchive
        } else {
            filteredByArchive.filter {
                it.counterpartyName.contains(query, ignoreCase = true) ||
                        it.notes.contains(query, ignoreCase = true)
            }
        }

        val sorted = filteredByQuery.sortedWith(
            compareBy<DebtLoanSummaryTuple>(
                { d -> if (d.status == DebtStatus.ACTIVE && d.currentBalance > 0.001 && d.dueDate != null && d.dueDate < now) 0 else 1 },
                { d -> if (d.status == DebtStatus.ACTIVE && d.currentBalance > 0.001 && d.dueDate != null && (d.dueDate - now) in 0..sevenDaysMillis) 0 else 1 },
                { d -> d.dueDate ?: Long.MAX_VALUE }
            ).thenByDescending { it.currentBalance }
        )

        DebtLoanLentTabUiState(
            lentDebts = sorted,
            archiveFilter = filter,
            searchQuery = query,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DebtLoanLentTabUiState(isLoading = true)
    )

    val borrowedTabUiState: StateFlow<DebtLoanBorrowedTabUiState> = combine(
        debtLoanRepository.observeDebtLoanSummaries(),
        _archiveFilter,
        debouncedSearchQuery
    ) { summaries, filter, query ->
        val now = System.currentTimeMillis()
        val sevenDaysMillis = TimeUnit.DAYS.toMillis(7)

        val filteredByType = summaries.filter {
            it.debtType == DebtType.BORROWED_FROM_OTHER || it.debtType == DebtType.FORMAL_LOAN
        }
        val filteredByArchive = when (filter) {
            DebtArchiveFilter.ACTIVE -> filteredByType.filter { it.status == DebtStatus.ACTIVE && it.currentBalance > 0.001 }
            DebtArchiveFilter.SETTLED -> filteredByType.filter { it.status == DebtStatus.SETTLED || it.currentBalance <= 0.001 }
        }

        val filteredByQuery = if (query.isBlank()) {
            filteredByArchive
        } else {
            filteredByArchive.filter {
                it.counterpartyName.contains(query, ignoreCase = true) ||
                        it.notes.contains(query, ignoreCase = true)
            }
        }

        val sorted = filteredByQuery.sortedWith(
            compareBy<DebtLoanSummaryTuple>(
                { d -> if (d.status == DebtStatus.ACTIVE && d.currentBalance > 0.001 && d.dueDate != null && d.dueDate < now) 0 else 1 },
                { d -> if (d.status == DebtStatus.ACTIVE && d.currentBalance > 0.001 && d.dueDate != null && (d.dueDate - now) in 0..sevenDaysMillis) 0 else 1 },
                { d -> d.dueDate ?: Long.MAX_VALUE }
            ).thenByDescending { it.currentBalance }
        )

        DebtLoanBorrowedTabUiState(
            borrowedDebts = sorted,
            archiveFilter = filter,
            searchQuery = query,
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
        startDate: Long = System.currentTimeMillis(),
        dueDate: Long? = null,
        interestRate: Double = 0.0,
        notes: String = "",
        existingAccountId: Long? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            try {
                debtLoanRepository.createLoanWithLedgerEntry(
                    counterpartyName = counterpartyName,
                    debtType = debtType,
                    amount = amount,
                    bankAccountId = bankAccountId,
                    startDate = startDate,
                    dueDate = dueDate,
                    interestRate = interestRate,
                    notes = notes,
                    existingAccountId = existingAccountId
                )
                _userMessage.value = when (debtType) {
                    DebtType.LENT_TO_OTHER -> "Lent to $counterpartyName recorded."
                    DebtType.FORMAL_LOAN -> "Loan from $counterpartyName recorded."
                    else -> "Borrowed from $counterpartyName recorded."
                }
                onSuccess?.invoke()
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record loan"
            }
        }
    }

    suspend fun getDebtLoanById(id: Long) = debtLoanRepository.getDebtLoanById(id)

    suspend fun getDebtLoanByAccountId(accountId: Long) =
        debtLoanRepository.getDebtLoanByAccountId(accountId)

    fun updateLoan(
        debtId: Long,
        counterpartyName: String,
        dueDate: Long?,
        interestRate: Double,
        notes: String,
        onSuccess: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            try {
                debtLoanRepository.updateDebtLoanDetails(
                    debtId = debtId,
                    counterpartyName = counterpartyName,
                    dueDate = dueDate,
                    interestRate = interestRate,
                    notes = notes
                )
                _userMessage.value = "Loan for $counterpartyName updated successfully."
                onSuccess?.invoke()
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to update loan"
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
                _userMessage.value = "Repayment of $repaymentAmount recorded successfully."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record repayment"
            }
        }
    }

    fun observeRepaymentHistory(accountId: Long): Flow<List<JournalWithLegs>> =
        debtLoanRepository.observeRepaymentHistory(accountId)

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun setArchiveFilter(filter: DebtArchiveFilter) {
        _archiveFilter.value = filter
    }

    fun clearSearch() {
        _searchQuery.value = ""
    }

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
