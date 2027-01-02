package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.dao.BankUncategorizedTuple
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.isSuspenseUncategorizedAccount
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SuspenseFilterMode {
    ALL,
    EXPENSE,
    INCOME
}

@Immutable
data class UncategorizedClearingRow(
    val journalId: Long,
    val timestamp: Long,
    val bankAccountId: Long,
    val bankAccountName: String,
    val isOutflow: Boolean,
    val amount: Double,
    val description: String,
    val bankNarration: String,
    val isExpenseSuspense: Boolean
)

@Immutable
data class UncategorizedClearingListState(
    val rows: ImmutableList<UncategorizedClearingRow> = persistentListOf(),
    val bankOptions: ImmutableList<Pair<Long, String>> = persistentListOf(),
    val totalAmount: Double = 0.0,
    val filterMode: SuspenseFilterMode = SuspenseFilterMode.ALL,
    val selectedBankAccountId: Long? = null,
    val isLoading: Boolean = true
)

class UncategorizedClearingViewModel(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val _filterMode = MutableStateFlow(SuspenseFilterMode.ALL)
    private val _selectedBankAccountId = MutableStateFlow<Long?>(null)

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    val listState: StateFlow<UncategorizedClearingListState> = combine(
        transactionRepository.observeBankUncategorizedRows(),
        _filterMode,
        _selectedBankAccountId
    ) { tuples, mode, bankId ->
        val mapped = tuples.map { it.toRow() }
        val bankOptions = mapped
            .distinctBy { it.bankAccountId }
            .sortedBy { it.bankAccountName.lowercase() }
            .map { it.bankAccountId to it.bankAccountName }
            .toImmutableList()

        val activeBankId = bankId?.takeIf { id -> bankOptions.any { it.first == id } }
        val filtered = mapped.filter { row ->
            val modeOk = when (mode) {
                SuspenseFilterMode.ALL -> true
                SuspenseFilterMode.EXPENSE -> row.isExpenseSuspense
                SuspenseFilterMode.INCOME -> !row.isExpenseSuspense
            }
            val bankOk = activeBankId == null || row.bankAccountId == activeBankId
            modeOk && bankOk
        }

        var sum = 0.0
        for (row in filtered) {
            sum += row.amount
        }

        UncategorizedClearingListState(
            rows = filtered.toImmutableList(),
            bankOptions = bankOptions,
            totalAmount = FinancialMathUtils.roundFiat(sum),
            filterMode = mode,
            selectedBankAccountId = activeBankId,
            isLoading = false
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UncategorizedClearingListState()
        )

    val expenseCategories: StateFlow<ImmutableList<AccountEntity>> =
        accountRepository.observeAccountsByType(AccountType.EXPENSE)
            .map { list ->
                list.filter { it.isActive && !it.isSuspenseUncategorizedAccount() }
                    .sortedBy { it.name.lowercase() }
                    .toImmutableList()
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = persistentListOf()
            )

    val incomeCategories: StateFlow<ImmutableList<AccountEntity>> =
        accountRepository.observeAccountsByType(AccountType.INCOME)
            .map { list ->
                list.filter { it.isActive && !it.isSuspenseUncategorizedAccount() }
                    .sortedBy { it.name.lowercase() }
                    .toImmutableList()
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = persistentListOf()
            )

    fun setFilterMode(mode: SuspenseFilterMode) {
        _filterMode.value = mode
    }

    fun selectBankAccount(bankAccountId: Long?) {
        _selectedBankAccountId.value = bankAccountId
    }

    fun quickReclassify(row: UncategorizedClearingRow, categoryId: Long, categoryName: String) {
        val expectedType = if (row.isExpenseSuspense) AccountType.EXPENSE else AccountType.INCOME
        viewModelScope.launch {
            try {
                val updated = transactionRepository.reclassifyBankSuspenseRow(
                    journalId = row.journalId,
                    newCategoryId = categoryId,
                    expectedType = expectedType
                )
                if (updated > 0) {
                    _userMessage.send("Moved to $categoryName")
                } else {
                    _userMessage.send("Could not update this entry. Try Split / Journal.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.send(e.message ?: "Failed to reclassify transaction.")
            }
        }
    }

    private fun BankUncategorizedTuple.toRow(): UncategorizedClearingRow =
        UncategorizedClearingRow(
            journalId = journalId,
            timestamp = timestamp,
            bankAccountId = bankAccountId,
            bankAccountName = bankAccountName,
            isOutflow = bankEntryType == EntryType.CREDIT,
            amount = FinancialMathUtils.roundFiat(amount),
            description = description,
            bankNarration = bankNarration.orEmpty(),
            isExpenseSuspense = isExpenseSuspense == 1
        )

    class ViewModelFactory(
        private val transactionRepository: TransactionRepository,
        private val accountRepository: AccountRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return UncategorizedClearingViewModel(
                transactionRepository = transactionRepository,
                accountRepository = accountRepository
            ) as T
        }
    }
}
