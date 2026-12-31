package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.Locale

@Immutable
data class IncomeCategoryRulesItem(
    val category: AccountEntity,
    val rules: List<EnvelopeRuleEntity>,
    val totalPercentage: Double,
    val totalFixed: Double
)

class EnvelopeRulesViewModel(
    private val envelopeRepository: EnvelopeRepository,
    accountRepository: AccountRepository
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
        val activeCategories = categories.filter {
            it.isActive && it.subType == AccountSubType.INCOME_CATEGORY
        }
        val rulesByCatId = rules.groupBy { it.incomeCategoryId }

        activeCategories.map { cat ->
            val catRules = rulesByCatId[cat.id].orEmpty()
            val totalPct = catRules
                .filter { it.ruleType == RuleType.PERCENTAGE && it.isActive }
                .sumOf { it.allocationValue }
            val totalFixed = FinancialMathUtils.roundFiat(
                catRules
                    .filter { it.ruleType == RuleType.FIXED_AMOUNT && it.isActive }
                    .sumOf { it.allocationValue }
            )

            IncomeCategoryRulesItem(
                category = cat,
                rules = catRules,
                totalPercentage = totalPct,
                totalFixed = totalFixed
            )
        }.sortedWith(
            compareByDescending<IncomeCategoryRulesItem> { it.rules.isNotEmpty() }
                .thenBy { it.category.name.lowercase(Locale.ROOT) }
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()
    private val inFlightRuleIds = Collections.synchronizedSet(mutableSetOf<Long>())

    fun deleteRule(rule: EnvelopeRuleEntity): Boolean {
        if (!inFlightRuleIds.add(rule.id)) {
            _userMessage.trySend("This rule is currently being updated. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                envelopeRepository.deleteRule(rule)
                _userMessage.trySend("Rule deleted")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to delete rule")
            } finally {
                inFlightRuleIds.remove(rule.id)
            }
        }
        return true
    }

    fun toggleRuleActive(rule: EnvelopeRuleEntity): Boolean {
        if (!inFlightRuleIds.add(rule.id)) {
            _userMessage.trySend("This rule is currently being updated. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                envelopeRepository.updateRule(rule.copy(isActive = !rule.isActive))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to update rule")
            } finally {
                inFlightRuleIds.remove(rule.id)
            }
        }
        return true
    }

    companion object {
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
