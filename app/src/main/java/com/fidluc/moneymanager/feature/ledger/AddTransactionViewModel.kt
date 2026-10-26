package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.ViewModel
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.domain.envelope.EnvelopeAllocationEngine
import com.fidluc.moneymanager.domain.envelope.IncomeAllocationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class IncomeAllocationPostSaveSummary(
    val journalId: Long,
    val categoryName: String,
    val totalAmount: Double,
    val allocationResult: IncomeAllocationResult?
)

@Immutable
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

    val assetAccountsState: StateFlow<List<AccountEntity>> =
        accountRepository.observeAccountsByType(AccountType.ASSET)
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val expenseCategoriesState: StateFlow<List<AccountEntity>> =
        accountRepository.observeAccountsByType(AccountType.EXPENSE)
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val incomeCategoriesState: StateFlow<List<AccountEntity>> =
        accountRepository.observeAccountsByType(AccountType.INCOME)
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val envelopesState: StateFlow<List<EnvelopeEntity>> =
        envelopeRepository.observeActiveEnvelopes()
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeAssetsState: StateFlow<List<AssetHoldingEntity>> =
        assetRepository.observeActiveAssets()
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _saveSuccessEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saveSuccessEvent: SharedFlow<Unit> = _saveSuccessEvent.asSharedFlow()

    private val _postIncomeAllocationEvent =
        MutableSharedFlow<IncomeAllocationPostSaveSummary>(extraBufferCapacity = 1)
    val postIncomeAllocationEvent: SharedFlow<IncomeAllocationPostSaveSummary> =
        _postIncomeAllocationEvent.asSharedFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun getDefaultEnvelopeForExpenseCategory(categoryId: Long): Long? {
        return expenseCategoriesState.value.firstOrNull { it.id == categoryId }?.defaultEnvelopeId
    }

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
                val categoryRules =
                    envelopeRepository.getRulesForIncomeCategorySync(categoryAccountId)
                val categoryName =
                    incomeCategoriesState.value.firstOrNull { it.id == categoryAccountId }?.name
                        ?: "Income"

                val (journalId, allocationResult) = if (categoryRules.isNotEmpty()) {
                    val activeEnvelopes =
                        envelopeRepository.observeActiveEnvelopes().first().associateBy { it.id }
                    val balances = envelopeRepository.observeEnvelopeBalances().first()
                        .associate { it.envelopeId to it.currentBalance }

                    val result = EnvelopeAllocationEngine.calculateAllocations(
                        incomeAmount = amount,
                        activeRules = categoryRules,
                        envelopeMap = activeEnvelopes,
                        currentBalances = balances
                    )

                    val allocationPairs = result.allocations.flatMap { alloc ->
                        val list = mutableListOf(Pair(alloc.envelopeId, alloc.allocatedAmount))
                        if (alloc.spilloverEnvelopeId != null && alloc.spilloverAmount > 0.0) {
                            list.add(Pair(alloc.spilloverEnvelopeId, alloc.spilloverAmount))
                        }
                        list
                    }

                    val id = transactionRepository.recordIncomeWithAllocations(
                        amount = amount,
                        toAccountId = toAccountId,
                        categoryAccountId = categoryAccountId,
                        description = description.ifBlank { "Income" },
                        allocations = allocationPairs,
                        notes = notes,
                        timestamp = timestamp
                    )
                    Pair(id, result)
                } else {
                    val id = transactionRepository.recordIncome(
                        amount = amount,
                        toAccountId = toAccountId,
                        categoryAccountId = categoryAccountId,
                        description = description.ifBlank { "Income" },
                        notes = notes,
                        timestamp = timestamp
                    )
                    Pair(id, null)
                }

                _postIncomeAllocationEvent.emit(
                    IncomeAllocationPostSaveSummary(
                        journalId = journalId,
                        categoryName = categoryName,
                        totalAmount = amount,
                        allocationResult = allocationResult
                    )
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
                transactionRepository.recordIncomeWithAllocations(
                    amount = amount,
                    toAccountId = toAccountId,
                    categoryAccountId = categoryAccountId,
                    description = description.ifBlank { "Income" },
                    allocations = allocations,
                    notes = notes,
                    timestamp = timestamp
                )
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

    fun loadTransactionForEdit(journalId: Long): Flow<JournalWithLegs?> {
        return transactionRepository.observeTransactionById(journalId)
    }

    fun updateExpense(
        journalId: Long,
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
                transactionRepository.updateExpense(
                    journalId = journalId,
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
                _errorMessage.value = e.message ?: "Failed to update transaction"
            }
        }
    }

    fun updateIncome(
        journalId: Long,
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            try {
                transactionRepository.updateIncome(
                    journalId = journalId,
                    amount = amount,
                    toAccountId = toAccountId,
                    categoryAccountId = categoryAccountId,
                    description = description.ifBlank { "Income" },
                    notes = notes,
                    timestamp = timestamp
                )
                _saveSuccessEvent.emit(Unit)
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to update income"
            }
        }
    }

    fun updateTransfer(
        journalId: Long,
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        description: String,
        notes: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            try {
                transactionRepository.updateTransfer(
                    journalId = journalId,
                    amount = amount,
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    description = description.ifBlank { "Transfer" },
                    notes = notes,
                    timestamp = timestamp
                )
                _saveSuccessEvent.emit(Unit)
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to update transfer"
            }
        }
    }

    suspend fun createInlineAccount(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        initialBalance: Double
    ): Long? {
        return try {
            val newId = accountRepository.createAccount(
                name = name,
                type = type,
                subType = subType
            )
            if (initialBalance > 0.0) {
                val accounts = accountRepository.observeAccountsByType(AccountType.EQUITY).first()
                val equityId = accounts.firstOrNull {
                    it.name.contains(
                        "Opening Balances Equity",
                        ignoreCase = true
                    )
                }?.id
                    ?: accounts.firstOrNull()?.id ?: 1L
                transactionRepository.recordOpeningBalance(
                    amount = initialBalance,
                    accountId = newId,
                    openingEquityAccountId = equityId,
                    accountName = name
                )
            }
            newId
        } catch (e: Exception) {
            _errorMessage.value = e.message ?: "Failed to create account"
            null
        }
    }

    suspend fun createInlineCategory(
        name: String,
        type: AccountType,
        parentId: Long?
    ): Long? {
        return try {
            accountRepository.createAccount(
                name = name,
                type = type,
                subType = if (type == AccountType.INCOME) AccountSubType.INCOME_CATEGORY else AccountSubType.EXPENSE_CATEGORY,
                parentId = parentId
            )
        } catch (e: Exception) {
            _errorMessage.value = e.message ?: "Failed to create category"
            null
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
