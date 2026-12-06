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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class IncomeCategoryRulesItem(
    val category: AccountEntity,
    val rules: List<EnvelopeRuleEntity>,
    val totalPercentage: Double,
    val totalFixed: Double
)

class EnvelopeRulesViewModel(
    private val envelopeRepository: EnvelopeRepository,
    private val accountRepository: AccountRepository
) : ViewModel() {

    val envelopes: StateFlow<List<EnvelopeEntity>> = envelopeRepository
        .observeActiveEnvelopes()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val categoryRulesItems: StateFlow<List<IncomeCategoryRulesItem>> = combine(
        accountRepository.observeAccountsByType(AccountType.INCOME),
        envelopeRepository.observeAllRules()
    ) { categories, rules ->
        val activeCategories = categories.filter { it.isActive }
        val rulesByCatId = rules.groupBy { it.incomeCategoryId }

        activeCategories.map { cat ->
            val catRules = rulesByCatId[cat.id].orEmpty()
            val totalPct = catRules
                .filter { it.ruleType == RuleType.PERCENTAGE && it.isActive }
                .sumOf { it.allocationValue }
            val totalFixed = catRules
                .filter { it.ruleType == RuleType.FIXED_AMOUNT && it.isActive }
                .sumOf { it.allocationValue }

            IncomeCategoryRulesItem(
                category = cat,
                rules = catRules,
                totalPercentage = totalPct,
                totalFixed = totalFixed
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    fun deleteRule(rule: EnvelopeRuleEntity) {
        viewModelScope.launch {
            try {
                envelopeRepository.deleteRule(rule)
                _userMessage.value = "Rule deleted"
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to delete rule"
            }
        }
    }

    fun toggleRuleActive(rule: EnvelopeRuleEntity) {
        viewModelScope.launch {
            try {
                envelopeRepository.updateRule(rule.copy(isActive = !rule.isActive))
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to update rule"
            }
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    companion object {
        @Suppress("FunctionName")
        fun Factory(
            envelopeRepository: EnvelopeRepository,
            accountRepository: AccountRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                EnvelopeRulesViewModel(envelopeRepository, accountRepository)
            }
        }
    }
}
