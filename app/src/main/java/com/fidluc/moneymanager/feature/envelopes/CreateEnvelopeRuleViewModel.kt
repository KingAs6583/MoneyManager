package com.fidluc.moneymanager.feature.envelopes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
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
        .map { list ->
            list.filter { it.isActive && it.subType == AccountSubType.INCOME_CATEGORY }
        }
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

    private val _ruleNotFound = MutableStateFlow(false)
    val ruleNotFound: StateFlow<Boolean> = _ruleNotFound.asStateFlow()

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
                val loaded = envelopeRepository.getRuleById(initialRuleId)
                _existingRule.value = loaded
                if (loaded == null) {
                    _ruleNotFound.value = true
                }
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
                if (incomeCategoryId <= 0L) {
                    _userMessage.trySend("Please select a valid income category.")
                    return@launch
                }
                if (envelopeId <= 0L) {
                    _userMessage.trySend("Please select a valid target envelope.")
                    return@launch
                }
                if (priority < 1) {
                    _userMessage.trySend("Priority must be 1 or higher.")
                    return@launch
                }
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

                val currentRule = _existingRule.value
                if (currentRule != null) {
                    envelopeRepository.updateRule(
                        currentRule.copy(
                            incomeCategoryId = incomeCategoryId,
                            envelopeId = envelopeId,
                            ruleType = ruleType,
                            allocationValue = allocationValue,
                            priority = priority,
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
                            priority = priority,
                            spilloverEnvelopeId = spilloverEnvelopeId,
                            isActive = true
                        )
                    )
                    _userMessage.trySend("Rule created successfully")
                }
                onSuccess()
            } catch (e: CancellationException) {
                throw e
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
