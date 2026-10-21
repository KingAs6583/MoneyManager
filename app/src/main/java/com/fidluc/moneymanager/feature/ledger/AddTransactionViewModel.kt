package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.database.entity.AccountEntity
import com.fidluc.moneymanager.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.database.model.AccountType
import com.fidluc.moneymanager.database.entity.EnvelopeRuleEntity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AddTransactionUiState(
    val assetAccounts: List<AccountEntity> = emptyList(),
    val expenseCategories: List<AccountEntity> = emptyList(),
    val incomeCategories: List<AccountEntity> = emptyList(),
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val envelopeRules: List<EnvelopeRuleEntity> = emptyList(),
    val activeAssets: List<AssetHoldingEntity> = emptyList(),
    val bookmarks: List<TransactionBookmarkEntity> = emptyList(),
    val isLoading: Boolean = true
)

class AddTransactionViewModel(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val envelopeRepository: EnvelopeRepository,
    private val assetRepository: AssetRepository,
    private val bookmarkRepository: TransactionBookmarkRepository
) : ViewModel() {

    val uiState: StateFlow<AddTransactionUiState> = combine(
        accountRepository.observeAccountsByType(AccountType.ASSET),
        accountRepository.observeAccountsByType(AccountType.EXPENSE),
        accountRepository.observeAccountsByType(AccountType.INCOME),
        envelopeRepository.observeActiveEnvelopes(),
        envelopeRepository.observeActiveRules(),
        assetRepository.observeActiveAssets(),
        bookmarkRepository.observeAllBookmarks()
    ) { flows: Array<Any> ->
        @Suppress("UNCHECKED_CAST")
        AddTransactionUiState(
            assetAccounts = flows[0] as List<AccountEntity>,
            expenseCategories = flows[1] as List<AccountEntity>,
            incomeCategories = flows[2] as List<AccountEntity>,
            envelopes = flows[3] as List<EnvelopeEntity>,
            envelopeRules = flows[4] as List<EnvelopeRuleEntity>,
            activeAssets = flows[5] as List<AssetHoldingEntity>,
            bookmarks = flows[6] as List<TransactionBookmarkEntity>,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AddTransactionUiState()
    )

    private val _saveSuccessEvent = MutableSharedFlow<Unit>()
    val saveSuccessEvent: SharedFlow<Unit> = _saveSuccessEvent.asSharedFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun saveExpense(
        amount: Double,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            try {
                transactionRepository.recordExpense(
                    amount = amount,
                    fromAccountId = fromAccountId,
                    categoryAccountId = categoryAccountId,
                    envelopeId = envelopeId,
                    description = description.ifBlank { "Expense" },
                    notes = notes,
                    linkedAssetId = linkedAssetId,
                    taxAmount = taxAmount,
                    frictionalCost = frictionalCost,
                    timestamp = timestamp
                )
                _saveSuccessEvent.emit(Unit)
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to save transaction"
            }
        }
    }

    fun saveIncome(
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            try {
                transactionRepository.recordIncome(
                    amount = amount,
                    toAccountId = toAccountId,
                    categoryAccountId = categoryAccountId,
                    description = description.ifBlank { "Income" },
                    notes = notes,
                    timestamp = timestamp
                )
                _saveSuccessEvent.emit(Unit)
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to save income"
            }
        }
    }

    fun saveIncomeWithAllocations(
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String,
        allocations: List<Pair<Long, Double>>,
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            try {
                transactionRepository.recordIncome(
                    amount = amount,
                    toAccountId = toAccountId,
                    categoryAccountId = categoryAccountId,
                    description = description.ifBlank { "Income" },
                    notes = notes,
                    timestamp = timestamp
                )
                allocations.forEach { (envelopeId, allocatedAmt) ->
                    if (allocatedAmt > 0.0) {
                        envelopeRepository.allocateFunds(
                            envelopeId = envelopeId,
                            amount = allocatedAmt,
                            notes = "Auto-allocation: ${description.ifBlank { "Income" }}",
                            timestamp = timestamp
                        )
                    }
                }
                _saveSuccessEvent.emit(Unit)
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to save income with allocations"
            }
        }
    }

    fun saveTransfer(
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        description: String,
        notes: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            try {
                transactionRepository.recordTransfer(
                    amount = amount,
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    description = description.ifBlank { "Transfer" },
                    notes = notes,
                    timestamp = timestamp
                )
                _saveSuccessEvent.emit(Unit)
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to save transfer"
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    class Factory(
        private val transactionRepository: TransactionRepository,
        private val accountRepository: AccountRepository,
        private val envelopeRepository: EnvelopeRepository,
        private val assetRepository: AssetRepository,
        private val bookmarkRepository: TransactionBookmarkRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AddTransactionViewModel(transactionRepository, accountRepository, envelopeRepository, assetRepository, bookmarkRepository) as T
        }
    }
}
