package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.core.utils.launchGuardedMutation
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Highly focused UI state for the Virtual Envelopes tab.
 * Listens strictly to Envelope balances and aggregate liquid pool reconciliation.
 */
@Immutable
data class EnvelopesTabUiState(
    val envelopes: ImmutableList<EnvelopeBalanceTuple> = persistentListOf(),
    val totalLiquidCash: Double = 0.0,
    val totalAllocatedEnvelopes: Double = 0.0,
    val unallocatedCash: Double = 0.0,
    val isLoading: Boolean = true
)

@OptIn(FlowPreview::class)
class EnvelopesHubViewModel(
    private val accountRepository: AccountRepository,
    private val envelopeRepository: EnvelopeRepository
) : ViewModel() {

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _searchQuery = MutableStateFlow("")
    private val debouncedSearchQuery = _searchQuery
        .debounce { query -> if (query.isBlank()) 0L else 250L }
        .distinctUntilChanged()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()
    private val mutationGuard = SingleFlightGuard()

    val allAccounts: StateFlow<List<AccountEntity>> = accountRepository
        .observeAllActiveAccounts()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val envelopesUiState: StateFlow<EnvelopesTabUiState> = combine(
        envelopeRepository.observeEnvelopeBalances(),
        accountRepository.observeAccountBalances(),
        debouncedSearchQuery
    ) { envs, accountBalances, query ->
        var liquidCash = 0.0
        for (b in accountBalances) {
            if ((b.accountSubType == AccountSubType.BANK || b.accountSubType == AccountSubType.CASH) && b.includeInNetWorth) {
                liquidCash += b.currentBalance
            }
        }
        var totalAllocated = 0.0
        for (env in envs) {
            totalAllocated += env.currentBalance
        }
        val unallocated = maxOf(0.0, liquidCash - totalAllocated)

        val filteredEnvelopes = if (query.isBlank()) envs else envs.filter {
            it.envelopeName.contains(query, ignoreCase = true)
        }

        EnvelopesTabUiState(
            envelopes = filteredEnvelopes.toImmutableList(),
            totalLiquidCash = liquidCash,
            totalAllocatedEnvelopes = totalAllocated,
            unallocatedCash = unallocated,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = EnvelopesTabUiState()
    )

    fun setSearchQuery(query: String) {
        if (_searchQuery.value != query) {
            _searchQuery.value = query
        }
    }

    fun transferBetweenEnvelopes(
        fromEnvelopeId: Long,
        toEnvelopeId: Long,
        amount: Double,
        notes: String = "Inter-envelope transfer"
    ): Boolean = launchGuardedMutation(
        guard = mutationGuard,
        userMessage = _userMessage,
        errorMessage = "Transfer failed",
        onBusy = { _userMessage.trySend("Another operation is in progress. Please try again.") },
        onStart = { _isSaving.value = true },
        onFinish = { _isSaving.value = false }
    ) {
        envelopeRepository.transferBetweenEnvelopes(
            fromEnvelopeId = fromEnvelopeId,
            toEnvelopeId = toEnvelopeId,
            amount = amount,
            notes = notes
        )
        "Transferred successfully between envelopes"
    }

    fun fundEnvelope(
        envelopeId: Long,
        amount: Double,
        notes: String = "Manual funding"
    ): Boolean {
        if (!amount.isFinite() || amount <= 0.0) {
            _userMessage.trySend("Amount must be greater than zero")
            return false
        }
        return launchGuardedMutation(
            guard = mutationGuard,
            userMessage = _userMessage,
            errorMessage = "Funding failed",
            onBusy = { _userMessage.trySend("Another operation is in progress. Please try again.") },
            onStart = { _isSaving.value = true },
            onFinish = { _isSaving.value = false }
        ) {
            // Rely on EnvelopeDao's atomic @Transaction pool check rather than a potentially
            // stale WhileSubscribed(5000L) cached StateFlow value.
            envelopeRepository.allocateFunds(
                envelopeId = envelopeId,
                amount = amount,
                notes = notes
            )
            "Funds allocated to envelope"
        }
    }

    fun createEnvelope(
        name: String,
        targetAmount: Double,
        capAmount: Double = 0.0,
        targetDate: Long? = null,
        floorAmount: Double = 0.0,
        linkedAccountId: Long? = null,
        rolloverMode: RolloverMode = RolloverMode.ACCUMULATE,
        envelopeType: EnvelopeType = EnvelopeType.SPENDING,
        isProtected: Boolean = false,
        initialBalance: Double = 0.0,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!targetAmount.isFinite() || targetAmount < 0.0) {
            _userMessage.trySend("Target budget must be a valid non-negative number")
            return
        }
        if (!capAmount.isFinite() || capAmount < 0.0) {
            _userMessage.trySend("Cap limit must be a valid non-negative number")
            return
        }
        if (!floorAmount.isFinite() || floorAmount < 0.0) {
            _userMessage.trySend("Floor buffer must be a valid non-negative number")
            return
        }
        if (!initialBalance.isFinite() || initialBalance < 0.0) {
            _userMessage.trySend("Initial allocation must be a valid non-negative number")
            return
        }
        launchGuardedMutation(
            guard = mutationGuard,
            userMessage = _userMessage,
            errorMessage = "Failed to create envelope",
            onStart = { _isSaving.value = true },
            onFinish = { _isSaving.value = false },
            onSuccess = onSuccess
        ) {
            val roundedInitial = FinancialMathUtils.roundFiat(initialBalance)
            val standardizedName = name.toStandardizedName()
            envelopeRepository.createEnvelope(
                name = standardizedName,
                colorHex = "#06423B",
                iconName = "Wallet",
                targetMonthlyBudget = targetAmount,
                capAmount = capAmount,
                targetDate = targetDate,
                floorAmount = floorAmount,
                linkedAccountId = linkedAccountId,
                rolloverMode = rolloverMode,
                envelopeType = envelopeType,
                isProtected = isProtected,
                initialBalance = roundedInitial
            )
            "Virtual Envelope \"$standardizedName\" created successfully"
        }
    }

    fun updateEnvelope(
        envelopeId: Long,
        name: String,
        targetAmount: Double,
        capAmount: Double = 0.0,
        targetDate: Long? = null,
        floorAmount: Double = 0.0,
        linkedAccountId: Long? = null,
        rolloverMode: RolloverMode = RolloverMode.ACCUMULATE,
        envelopeType: EnvelopeType = EnvelopeType.SPENDING,
        isProtected: Boolean = false,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!targetAmount.isFinite() || targetAmount < 0.0) {
            _userMessage.trySend("Target budget must be a valid non-negative number")
            return
        }
        if (!capAmount.isFinite() || capAmount < 0.0) {
            _userMessage.trySend("Cap limit must be a valid non-negative number")
            return
        }
        if (!floorAmount.isFinite() || floorAmount < 0.0) {
            _userMessage.trySend("Floor buffer must be a valid non-negative number")
            return
        }
        var updated = false
        launchGuardedMutation(
            guard = mutationGuard,
            userMessage = _userMessage,
            errorMessage = "Failed to update envelope",
            onStart = { _isSaving.value = true },
            onFinish = { _isSaving.value = false },
            onSuccess = { if (updated) onSuccess?.invoke() }
        ) {
            val existing = envelopeRepository.getEnvelopeById(envelopeId)
            if (existing != null) {
                val standardizedName = name.toStandardizedName()
                envelopeRepository.updateEnvelope(
                    existing.copy(
                        name = standardizedName,
                        targetMonthlyBudget = targetAmount,
                        capAmount = capAmount,
                        targetDate = targetDate,
                        floorAmount = floorAmount,
                        linkedAccountId = linkedAccountId,
                        rolloverMode = rolloverMode,
                        envelopeType = envelopeType,
                        isProtected = isProtected
                    )
                )
                updated = true
                "Envelope \"$standardizedName\" updated successfully"
            } else {
                "Envelope not found or was already removed"
            }
        }
    }

    suspend fun getEnvelopeById(envelopeId: Long): EnvelopeEntity? {
        return envelopeRepository.getEnvelopeById(envelopeId)
    }

    companion object {
        fun Factory(
            accountRepository: AccountRepository,
            envelopeRepository: EnvelopeRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                EnvelopesHubViewModel(
                    accountRepository = accountRepository,
                    envelopeRepository = envelopeRepository
                )
            }
        }
    }
}
