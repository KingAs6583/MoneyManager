package com.fidluc.moneymanager.feature.envelopes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CreateEnvelopeRuleViewModel(
    val initialCategoryId: Long?,
    val initialRuleId: Long?,
    val initialEnvelopeId: Long? = null,
    private val envelopeRepository: EnvelopeRepository,
    accountRepository: AccountRepository
) : ViewModel() {

    val incomeCategories: StateFlow<List<AccountEntity>> = accountRepository
        .observeAccountsByType(AccountType.INCOME)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val envelopes: StateFlow<List<EnvelopeEntity>> = envelopeRepository
        .observeActiveEnvelopes()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _existingRule = MutableStateFlow<EnvelopeRuleEntity?>(null)
    val existingRule: StateFlow<EnvelopeRuleEntity?> = _existingRule.asStateFlow()

    val allRules: StateFlow<List<EnvelopeRuleEntity>> = envelopeRepository
        .observeAllRules()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    init {
        if (initialRuleId != null && initialRuleId > 0) {
            viewModelScope.launch {
                _existingRule.value = envelopeRepository.getRuleById(initialRuleId)
            }
        }
    }

    fun saveRule(
        incomeCategoryId: Long,
        envelopeId: Long,
        ruleType: RuleType,
        allocationValue: Double,
        priority: Int,
        spilloverEnvelopeId: Long?,
        onSuccess: () -> Unit
    ) {
        if (!_isSaving.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                if (!allocationValue.isFinite() || allocationValue <= 0.0) {
                    _userMessage.trySend("Allocation value must be finite and positive.")
                    return@launch
                }
                if (ruleType == RuleType.PERCENTAGE && allocationValue > 100.0) {
                    _userMessage.trySend("Percentage cannot exceed 100%.")
                    return@launch
                }
                if (spilloverEnvelopeId != null && spilloverEnvelopeId == envelopeId) {
                    _userMessage.trySend("Spillover envelope cannot be the same as the target envelope.")
                    return@launch
                }
                val safePriority = priority.coerceAtLeast(1)

                val currentRule = _existingRule.value
                if (currentRule != null) {
                    envelopeRepository.updateRule(
                        currentRule.copy(
                            incomeCategoryId = incomeCategoryId,
                            envelopeId = envelopeId,
                            ruleType = ruleType,
                            allocationValue = allocationValue,
                            priority = safePriority,
                            spilloverEnvelopeId = spilloverEnvelopeId
                        )
                    )
                    _userMessage.trySend("Rule updated successfully")
                } else {
                    envelopeRepository.saveRule(
                        EnvelopeRuleEntity(
                            incomeCategoryId = incomeCategoryId,
                            envelopeId = envelopeId,
                            ruleType = ruleType,
                            allocationValue = allocationValue,
                            priority = safePriority,
                            spilloverEnvelopeId = spilloverEnvelopeId,
                            isActive = true
                        )
                    )
                    _userMessage.trySend("Rule created successfully")
                }
                onSuccess()
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to save rule")
            } finally {
                _isSaving.value = false
            }
        }
    }

    companion object {
        fun Factory(
            initialCategoryId: Long?,
            initialRuleId: Long?,
            initialEnvelopeId: Long? = null,
            envelopeRepository: EnvelopeRepository,
            accountRepository: AccountRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CreateEnvelopeRuleViewModel(
                    initialCategoryId,
                    initialRuleId,
                    initialEnvelopeId,
                    envelopeRepository,
                    accountRepository
                )
            }
        }
    }
}
