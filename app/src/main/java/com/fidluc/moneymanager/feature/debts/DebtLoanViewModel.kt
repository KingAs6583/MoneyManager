package com.fidluc.moneymanager.feature.debts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.achievements.AchievementEvent
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtArchiveFilter
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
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
import kotlinx.coroutines.flow.flowOf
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
 * ViewModel orchestrating Personal Lending & Borrowing workflows and Institutional Bank Loans,
 * ensuring automatic double-entry journal creation and native balance aggregation.
 */
class DebtLoanViewModel(
    private val debtLoanRepository: DebtLoanRepository,
    private val accountRepository: AccountRepository,
    private val assetRepository: AssetRepository? = null,
    private val achievementEngine: AchievementEngine? = null
) : ViewModel() {

    private fun triggerAchievementCheck() {
        achievementEngine?.emitEvent(AchievementEvent.DebtUpdated)
    }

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

    // Personal Debt KPIs (strictly Personal Lending: Lent vs Borrowed, excluding institutional bank loans)
    val kpiUiState: StateFlow<DebtLoanKpiUiState> = debtLoanRepository.observeDebtLoanSummaries()
        .map { summaries ->
            val now = System.currentTimeMillis()
            val sevenDaysMillis = TimeUnit.DAYS.toMillis(7)

            var totalLent = 0.0
            var totalBorrowed = 0.0
            var activeLentCount = 0
            var settledLentCount = 0
            var activeBorrowedCount = 0
            var settledBorrowedCount = 0
            val urgentList = mutableListOf<DebtLoanSummaryTuple>()

            for (s in summaries) {
                val isLent = s.debtType == DebtType.LENT_TO_OTHER
                val isBorrowed = s.debtType == DebtType.BORROWED_FROM_OTHER
                if (!isLent && !isBorrowed) continue

                val isActive = s.status == DebtStatus.ACTIVE && s.currentBalance > 0.001
                val isSettled = s.status == DebtStatus.SETTLED || s.currentBalance <= 0.001

                if (isLent) {
                    if (isActive) {
                        activeLentCount++
                        totalLent += s.currentBalance
                    } else if (isSettled) {
                        settledLentCount++
                    }
                } else {
                    if (isActive) {
                        activeBorrowedCount++
                        totalBorrowed += s.currentBalance
                    } else if (isSettled) {
                        settledBorrowedCount++
                    }
                }

                if (isActive && s.dueDate != null && (s.dueDate < now || (s.dueDate - now) <= sevenDaysMillis)) {
                    urgentList.add(s)
                }
            }

            urgentList.sortWith(
                compareBy<DebtLoanSummaryTuple>(
                    { if (it.dueDate != null && it.dueDate < now) 0 else 1 },
                    { it.dueDate ?: Long.MAX_VALUE }
                ).thenByDescending { it.currentBalance }
            )

            DebtLoanKpiUiState(
                totalLentAmount = totalLent,
                totalBorrowedAmount = totalBorrowed,
                netLentBalance = totalLent - totalBorrowed,
                activeLentCount = activeLentCount,
                settledLentCount = settledLentCount,
                activeBorrowedCount = activeBorrowedCount,
                settledBorrowedCount = settledBorrowedCount,
                urgentDebts = urgentList,
                isLoading = false
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DebtLoanKpiUiState(isLoading = true)
        )

    // Institutional Bank Loans KPIs
    val bankLoanKpiUiState: StateFlow<BankLoanKpiUiState> =
        debtLoanRepository.observeDebtLoanSummaries()
            .map { summaries ->
                var totalPrincipal = 0.0
                var totalRemaining = 0.0
                var totalMonthlyEmi = 0.0
                var activeLoansCount = 0
                var settledLoansCount = 0

                for (s in summaries) {
                    if (s.debtType != DebtType.FORMAL_LOAN) continue
                    if (s.status == DebtStatus.ACTIVE && s.currentBalance > 0.001) {
                        activeLoansCount++
                        totalPrincipal += s.principalAmount
                        totalRemaining += s.currentBalance
                        totalMonthlyEmi += (s.emiAmount ?: 0.0)
                    } else if (s.status == DebtStatus.SETTLED || s.currentBalance <= 0.001) {
                        settledLoansCount++
                    }
                }

                BankLoanKpiUiState(
                    totalPrincipalAmount = totalPrincipal,
                    totalRemainingBalance = totalRemaining,
                    totalMonthlyEmi = totalMonthlyEmi,
                    activeLoansCount = activeLoansCount,
                    settledLoansCount = settledLoansCount,
                    isLoading = false
                )
            }.flowOn(Dispatchers.Default).stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = BankLoanKpiUiState(isLoading = true)
            )

    val lentTabUiState: StateFlow<DebtLoanLentTabUiState> = combine(
        debtLoanRepository.observeDebtLoanSummaries(),
        _archiveFilter,
        debouncedSearchQuery
    ) { summaries, filter, query ->
        val now = System.currentTimeMillis()
        val sevenDaysMillis = TimeUnit.DAYS.toMillis(7)
        val hasQuery = query.isNotBlank()

        val sorted = summaries.filter { s ->
            if (s.debtType != DebtType.LENT_TO_OTHER) return@filter false
            val matchesArchive = when (filter) {
                DebtArchiveFilter.ACTIVE -> s.status == DebtStatus.ACTIVE && s.currentBalance > 0.001
                DebtArchiveFilter.SETTLED -> s.status == DebtStatus.SETTLED || s.currentBalance <= 0.001
            }
            if (!matchesArchive) return@filter false
            if (hasQuery) {
                s.counterpartyName.contains(query, ignoreCase = true) ||
                        s.notes.contains(query, ignoreCase = true)
            } else {
                true
            }
        }.sortedWith(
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

    // Borrowed Tab List: strictly personal counterparty debts (excludes bank loans)
    val borrowedTabUiState: StateFlow<DebtLoanBorrowedTabUiState> = combine(
        debtLoanRepository.observeDebtLoanSummaries(),
        _archiveFilter,
        debouncedSearchQuery
    ) { summaries, filter, query ->
        val now = System.currentTimeMillis()
        val sevenDaysMillis = TimeUnit.DAYS.toMillis(7)
        val hasQuery = query.isNotBlank()

        val sorted = summaries.filter { s ->
            if (s.debtType != DebtType.BORROWED_FROM_OTHER) return@filter false
            val matchesArchive = when (filter) {
                DebtArchiveFilter.ACTIVE -> s.status == DebtStatus.ACTIVE && s.currentBalance > 0.001
                DebtArchiveFilter.SETTLED -> s.status == DebtStatus.SETTLED || s.currentBalance <= 0.001
            }
            if (!matchesArchive) return@filter false
            if (hasQuery) {
                s.counterpartyName.contains(query, ignoreCase = true) ||
                        s.notes.contains(query, ignoreCase = true)
            } else {
                true
            }
        }.sortedWith(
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

    // Bank Loans & EMIs Tab List
    val bankLoansTabUiState: StateFlow<DebtLoanBankLoansTabUiState> = combine(
        debtLoanRepository.observeDebtLoanSummaries(),
        _archiveFilter,
        debouncedSearchQuery
    ) { summaries, filter, query ->
        val now = System.currentTimeMillis()
        val sevenDaysMillis = TimeUnit.DAYS.toMillis(7)
        val hasQuery = query.isNotBlank()

        val sorted = summaries.filter { s ->
            if (s.debtType != DebtType.FORMAL_LOAN) return@filter false
            val matchesArchive = when (filter) {
                DebtArchiveFilter.ACTIVE -> s.status == DebtStatus.ACTIVE && s.currentBalance > 0.001
                DebtArchiveFilter.SETTLED -> s.status == DebtStatus.SETTLED || s.currentBalance <= 0.001
            }
            if (!matchesArchive) return@filter false
            if (hasQuery) {
                s.counterpartyName.contains(query, ignoreCase = true) ||
                        s.notes.contains(query, ignoreCase = true) ||
                        (s.assetName?.contains(query, ignoreCase = true) == true)
            } else {
                true
            }
        }.sortedWith(
            compareBy<DebtLoanSummaryTuple>(
                { d -> if (d.status == DebtStatus.ACTIVE && d.currentBalance > 0.001 && d.dueDate != null && d.dueDate < now) 0 else 1 },
                { d -> if (d.status == DebtStatus.ACTIVE && d.currentBalance > 0.001 && d.dueDate != null && (d.dueDate - now) in 0..sevenDaysMillis) 0 else 1 },
                { d -> d.dueDate ?: Long.MAX_VALUE }
            ).thenByDescending { it.currentBalance }
        )

        DebtLoanBankLoansTabUiState(
            bankLoans = sorted,
            archiveFilter = filter,
            searchQuery = query,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DebtLoanBankLoansTabUiState(isLoading = true)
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

    val expenseCategoriesUiState: StateFlow<DebtLoanExpenseCategoriesUiState> =
        accountRepository.observeAccountsByType(AccountType.EXPENSE)
            .map { accounts ->
                DebtLoanExpenseCategoriesUiState(
                    expenseCategories = accounts,
                    isLoading = false
                )
            }.flowOn(Dispatchers.Default).stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DebtLoanExpenseCategoriesUiState(isLoading = true)
            )

    val activeAssets: StateFlow<List<AssetHoldingEntity>> =
        (assetRepository?.observeActiveAssets() ?: flowOf(emptyList()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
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
        tenureMonths: Int? = null,
        emiAmount: Double? = null,
        paymentDueDay: Int? = null,
        assetId: Long? = null,
        isOpeningBalance: Boolean = false,
        openingRemainingAmount: Double? = null,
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
                    existingAccountId = existingAccountId,
                    tenureMonths = tenureMonths,
                    emiAmount = emiAmount,
                    paymentDueDay = paymentDueDay,
                    assetId = assetId,
                    isOpeningBalance = isOpeningBalance,
                    openingRemainingAmount = openingRemainingAmount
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
        tenureMonths: Int? = null,
        paymentDueDay: Int? = null,
        emiAmount: Double? = null,
        assetId: Long? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            try {
                debtLoanRepository.updateDebtLoanDetails(
                    debtId = debtId,
                    counterpartyName = counterpartyName,
                    dueDate = dueDate,
                    interestRate = interestRate,
                    notes = notes,
                    tenureMonths = tenureMonths,
                    paymentDueDay = paymentDueDay,
                    emiAmount = emiAmount,
                    assetId = assetId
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
                triggerAchievementCheck()
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record repayment"
            }
        }
    }

    fun recordLoanEmiRepayment(
        debtId: Long,
        loanAccountId: Long,
        principalAmount: Double,
        interestAmount: Double,
        interestExpenseAccountId: Long?,
        bankAccountId: Long,
        notes: String = ""
    ) {
        viewModelScope.launch {
            try {
                debtLoanRepository.recordLoanEmiRepayment(
                    debtId = debtId,
                    loanAccountId = loanAccountId,
                    principalAmount = principalAmount,
                    interestAmount = interestAmount,
                    interestExpenseAccountId = interestExpenseAccountId,
                    bankAccountId = bankAccountId,
                    notes = notes
                )
                _userMessage.value = "EMI repayment recorded successfully."
                triggerAchievementCheck()
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record EMI repayment"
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
        private val accountRepository: AccountRepository,
        private val assetRepository: AssetRepository? = null,
        private val achievementEngine: AchievementEngine? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DebtLoanViewModel(
                debtLoanRepository,
                accountRepository,
                assetRepository,
                achievementEngine
            ) as T
        }
    }
}
