package com.fidluc.moneymanager.feature.envelopes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel managing detailed financial state and transaction history
 * for a specific virtual budget envelope.
 * Strictly avoids God combined states by maintaining granular StateFlows.
 */
class EnvelopeDetailViewModel(
    val envelopeId: Long,
    private val envelopeRepository: EnvelopeRepository
) : ViewModel() {

    val envelopeBalance: StateFlow<EnvelopeBalanceTuple?> = envelopeRepository
        .observeEnvelopeBalance(envelopeId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val transactions: StateFlow<List<EnvelopeTransactionEntity>> = envelopeRepository
        .observeEnvelopeTransactions(envelopeId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val allEnvelopes: StateFlow<List<EnvelopeBalanceTuple>> = envelopeRepository
        .observeEnvelopeBalances()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    fun transferBetweenEnvelopes(toEnvelopeId: Long, amount: Double, notes: String) {
        viewModelScope.launch {
            try {
                envelopeRepository.transferBetweenEnvelopes(
                    fromEnvelopeId = envelopeId,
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

    class Factory(
        private val envelopeId: Long,
        private val envelopeRepository: EnvelopeRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EnvelopeDetailViewModel(envelopeId, envelopeRepository) as T
        }
    }
}
