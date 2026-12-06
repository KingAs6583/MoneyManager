package com.fidluc.moneymanager.feature.envelopes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetWithSchedules
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeMovementLedgerItem
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel managing detailed financial state and transaction history
 * for a specific virtual budget envelope.
 * Strictly avoids God combined states by maintaining granular StateFlows.
 */
class EnvelopeDetailViewModel(
    val envelopeId: Long,
    private val envelopeRepository: EnvelopeRepository,
    private val assetRepository: AssetRepository? = null,
    private val accountRepository: AccountRepository? = null
) : ViewModel() {

    val envelopeBalance: StateFlow<EnvelopeBalanceTuple?> = envelopeRepository
        .observeEnvelopeBalance(envelopeId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    val transactions: StateFlow<List<EnvelopeMovementLedgerItem>> = envelopeRepository
        .observeEnvelopeMovementLedger(envelopeId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val linkedAsset: StateFlow<AssetHoldingEntity?> =
        (assetRepository?.observeAssetByReserveEnvelopeId(envelopeId) ?: flowOf(null))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = null
            )

    val linkedAssetWithSchedules: StateFlow<AssetWithSchedules?> =
        (assetRepository?.observeAssetWithSchedulesByReserveEnvelopeId(envelopeId) ?: flowOf(null))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = null
            )

    val feederRules: StateFlow<List<EnvelopeRuleEntity>> = envelopeRepository
        .observeRulesForEnvelope(envelopeId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val incomeCategoriesMap: StateFlow<Map<Long, String>> =
        (accountRepository?.observeAccountsByType(AccountType.INCOME) ?: flowOf(emptyList()))
            .map { list -> list.associate { it.id to it.name } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyMap()
            )

    val allEnvelopes: StateFlow<List<EnvelopeBalanceTuple>> = envelopeRepository
        .observeEnvelopeBalances()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val unallocatedCash: StateFlow<Double> = if (accountRepository != null) {
        combine(
            accountRepository.observeTotalLiquidCash(),
            envelopeRepository.observeTotalEnvelopeAllocatedCash()
        ) { liquidCash, totalAllocated ->
            liquidCash - totalAllocated
        }
    } else {
        flowOf(0.0)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = 0.0
    )

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    fun transferBetweenEnvelopes(
        fromEnvelopeId: Long,
        toEnvelopeId: Long,
        amount: Double,
        notes: String
    ) {
        viewModelScope.launch {
            try {
                envelopeRepository.transferBetweenEnvelopes(
                    fromEnvelopeId = fromEnvelopeId,
                    toEnvelopeId = toEnvelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.value = "Transferred successfully"
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Transfer failed"
            }
        }
    }

    fun fundEnvelope(amount: Double, notes: String) {
        if (amount > unallocatedCash.value + 0.0001) {
            _userMessage.value = "Amount exceeds available unallocated cash"
            return
        }
        viewModelScope.launch {
            try {
                envelopeRepository.allocateFunds(
                    envelopeId = envelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.value = "Funded envelope successfully"
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Funding failed"
            }
        }
    }

    fun releaseToPool(amount: Double, notes: String) {
        val currentBal = envelopeBalance.value?.currentBalance ?: 0.0
        if (amount <= 0.0 || amount > currentBal + 0.0001) {
            _userMessage.value = "Amount exceeds envelope balance"
            return
        }
        viewModelScope.launch {
            try {
                envelopeRepository.releaseToPool(
                    envelopeId = envelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.value = "Released funds to unallocated pool"
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Release failed"
            }
        }
    }

    fun archiveEnvelope(onSuccess: () -> Unit) {
        viewModelScope.launch {
            try {
                val entity = envelopeRepository.getEnvelopeById(envelopeId)
                if (entity != null) {
                    envelopeRepository.archiveEnvelope(entity)
                    _userMessage.value = "Envelope archived"
                    onSuccess()
                }
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to archive envelope"
            }
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    companion object {
        @Suppress("FunctionName")
        fun Factory(
            envelopeId: Long,
            envelopeRepository: EnvelopeRepository,
            assetRepository: AssetRepository? = null,
            accountRepository: AccountRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                EnvelopeDetailViewModel(
                    envelopeId = envelopeId,
                    envelopeRepository = envelopeRepository,
                    assetRepository = assetRepository,
                    accountRepository = accountRepository
                )
            }
        }
    }
}
