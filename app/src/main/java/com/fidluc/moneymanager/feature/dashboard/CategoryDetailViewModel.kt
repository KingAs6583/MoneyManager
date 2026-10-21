package com.fidluc.moneymanager.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.entity.AccountEntity
import com.fidluc.moneymanager.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.database.model.AccountType
import com.fidluc.moneymanager.database.model.JournalWithLegs
import com.fidluc.moneymanager.database.model.RuleType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CategoryDetailUiState(
    val category: AccountEntity? = null,
    val totalAmount: Double = 0.0,
    val transactions: List<JournalWithLegs> = emptyList(),
    val envelopeRules: List<EnvelopeRuleEntity> = emptyList(),
    val activeEnvelopes: List<EnvelopeEntity> = emptyList(),
    val isIncome: Boolean = false,
    val isLoading: Boolean = true,
    val userMessage: String? = null
)

class CategoryDetailViewModel(
    val categoryId: Long,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository
) : ViewModel() {

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    val uiState: StateFlow<CategoryDetailUiState> = combine(
        accountRepository.observeAccount(categoryId),
        accountRepository.observeAccountBalance(categoryId),
        transactionRepository.observeTransactionsForAccount(categoryId, limit = 100),
        envelopeRepository.observeActiveRules(),
        envelopeRepository.observeActiveEnvelopes()
    ) { category, balanceTuple, txList, rules, envelopes ->
        val isIncome = category?.type == AccountType.INCOME
        CategoryDetailUiState(
            category = category,
            totalAmount = balanceTuple?.currentBalance ?: 0.0,
            transactions = txList,
            envelopeRules = rules,
            activeEnvelopes = envelopes,
            isIncome = isIncome,
            isLoading = false,
            userMessage = _userMessage.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CategoryDetailUiState()
    )

    fun saveAllocationRule(envelopeId: Long, percentage: Double) {
        viewModelScope.launch {
            try {
                envelopeRepository.saveRule(
                    EnvelopeRuleEntity(
                        envelopeId = envelopeId,
                        ruleType = RuleType.PERCENTAGE,
                        allocationValue = percentage,
                        isActive = true
                    )
                )
                _userMessage.value = "Envelope allocation rule saved."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to save rule"
            }
        }
    }

    fun deleteRule(rule: EnvelopeRuleEntity) {
        viewModelScope.launch {
            try {
                envelopeRepository.deleteRule(rule)
                _userMessage.value = "Allocation rule removed."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to delete rule"
            }
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val categoryId: Long,
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val envelopeRepository: EnvelopeRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CategoryDetailViewModel(categoryId, accountRepository, transactionRepository, envelopeRepository) as T
        }
    }
}
