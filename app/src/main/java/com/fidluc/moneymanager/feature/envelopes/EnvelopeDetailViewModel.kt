package com.fidluc.moneymanager.feature.envelopes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeMovementLedgerItem
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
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

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()
    private val isMutationInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    fun transferBetweenEnvelopes(
        fromEnvelopeId: Long,
        toEnvelopeId: Long,
        amount: Double,
        notes: String
    ): Boolean {
        if (!isMutationInFlight.compareAndSet(false, true)) {
            _userMessage.trySend("Another operation is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                envelopeRepository.transferBetweenEnvelopes(
                    fromEnvelopeId = fromEnvelopeId,
                    toEnvelopeId = toEnvelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.trySend("Transferred successfully")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Transfer failed")
            } finally {
                isMutationInFlight.set(false)
            }
        }
        return true
    }

    fun fundEnvelope(amount: Double, notes: String): Boolean {
        if (!amount.isFinite() || amount <= 0.0) {
            _userMessage.trySend("Amount must be greater than zero")
            return false
        }
        if (com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(amount) >
            com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(unallocatedCash.value)
        ) {
            _userMessage.trySend("Amount exceeds available unallocated cash")
            return false
        }
        if (!isMutationInFlight.compareAndSet(false, true)) {
            _userMessage.trySend("Another operation is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                envelopeRepository.allocateFunds(
                    envelopeId = envelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.trySend("Funded envelope successfully")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Funding failed")
            } finally {
                isMutationInFlight.set(false)
            }
        }
        return true
    }

    fun releaseToPool(amount: Double, notes: String): Boolean {
        val currentBal = envelopeBalance.value?.currentBalance ?: 0.0
        if (!amount.isFinite() || amount <= 0.0 ||
            com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(amount) >
            com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(currentBal)
        ) {
            _userMessage.trySend("Amount exceeds envelope balance")
            return false
        }
        if (!isMutationInFlight.compareAndSet(false, true)) {
            _userMessage.trySend("Another operation is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                envelopeRepository.releaseToPool(
                    envelopeId = envelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.trySend("Released funds to unallocated pool")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Release failed")
            } finally {
                isMutationInFlight.set(false)
            }
        }
        return true
    }

    fun archiveEnvelope(onSuccess: () -> Unit): Boolean {
        if (!isMutationInFlight.compareAndSet(false, true)) {
            _userMessage.trySend("Another operation is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                val entity = envelopeRepository.getEnvelopeById(envelopeId)
                if (entity != null) {
                    envelopeRepository.archiveEnvelope(entity)
                    _userMessage.trySend("Envelope archived")
                    onSuccess()
                }
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to archive envelope")
            } finally {
                isMutationInFlight.set(false)
            }
        }
        return true
    }

    companion object {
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
