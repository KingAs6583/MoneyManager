package com.fidluc.moneymanager.feature.debts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.core.utils.launchGuardedMutation
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.feature.accounts.AccountDetailViewMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.abs

@Immutable
data class PersonDebtDetailUiState(
    val summary: DebtLoanSummaryTuple? = null,
    val account: AccountEntity? = null,
    val repaidAmount: Double = 0.0,
    val settlementProgress: Float = 0.0f,
    val transactions: ImmutableList<JournalWithLegs> = persistentListOf(),
    val viewMode: AccountDetailViewMode = AccountDetailViewMode.ALL_TIME,
    val selectedDateLabel: String = "All Time",
    val selectedDateMillis: Long = System.currentTimeMillis(),
    val periodInflow: Double = 0.0,
    val periodOutflow: Double = 0.0,
    val unrecoveredWriteOffAmount: Double = 0.0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false
)

@Immutable
data class PersonDebtAccountLookupState(
    val accountMap: ImmutableMap<Long, AccountEntity> = persistentMapOf()
)

@Immutable
data class PersonDebtBankAccountsState(
    val bankAccounts: ImmutableList<AccountEntity> = persistentListOf()
)

@OptIn(ExperimentalCoroutinesApi::class)
class PersonDebtDetailViewModel(
    private val debtLoanId: Long?,
    private val accountId: Long?,
    private val debtLoanRepository: DebtLoanRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository
) : ViewModel() {

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val repaymentGuard = SingleFlightGuard()
    private val principalGuard = SingleFlightGuard()
    private val writeOffGuard = SingleFlightGuard()
    private val recoveryGuard = SingleFlightGuard()
    private val reopenGuard = SingleFlightGuard()
    private val extendDueGuard = SingleFlightGuard()

    private val _activeMutationCount = MutableStateFlow(0)
    val isMutating: StateFlow<Boolean> = _activeMutationCount
        .map { it > 0 }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = false
        )

    private val _calendar = MutableStateFlow(Calendar.getInstance())
    private val _viewMode = MutableStateFlow(AccountDetailViewMode.ALL_TIME)
    private val _allTimeLimit = MutableStateFlow(100)
    private val _dateFormatPattern = MutableStateFlow(DateUtils.DISPLAY_DATE_FORMAT)

    private val targetAccountIdFlow = MutableStateFlow(accountId)

    init {
        if (accountId == null && debtLoanId != null) {
            viewModelScope.launch {
                try {
                    val debt = debtLoanRepository.getDebtLoanById(debtLoanId)
                    if (debt == null) {
                        _userMessage.trySend("Could not find the requested debt record.")
                    }
                    targetAccountIdFlow.value = debt?.accountId
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _userMessage.trySend(e.message ?: "Failed to load debt record.")
                }
            }
        }
    }

    private val resolvedSummaryFlow = combine(
        debtLoanRepository.observeDebtLoanSummaries(),
        targetAccountIdFlow
    ) { summaries, resolvedAccId ->
        summaries.firstOrNull {
            (debtLoanId != null && it.id == debtLoanId) ||
                    (resolvedAccId != null && it.accountId == resolvedAccId)
        }
    }.distinctUntilChanged()

    private data class DebtRangeQueryKey(
        val calendar: Calendar,
        val mode: AccountDetailViewMode,
        val accountId: Long?,
        val limit: Int,
        val datePattern: String
    )

    private data class DebtRangePeriodData(
        val mode: AccountDetailViewMode,
        val label: String,
        val dateMillis: Long,
        val transactions: ImmutableList<JournalWithLegs>,
        val totalDebit: Double,
        val totalCredit: Double,
        val internalReinstatementDebit: Double,
        val hasMore: Boolean
    )

    private val rangeFlow = combine(
        _calendar,
        _viewMode,
        targetAccountIdFlow,
        _allTimeLimit,
        _dateFormatPattern
    ) { cal, mode, resolvedAccId, allTimeLimit, datePattern ->
        DebtRangeQueryKey(cal, mode, resolvedAccId, allTimeLimit, datePattern)
    }.flatMapLatest { (cal, mode, resolvedAccId, allTimeLimit, datePattern) ->
        if (resolvedAccId == null || resolvedAccId <= 0L) {
            flowOf(
                DebtRangePeriodData(
                    mode = mode,
                    label = "All Time",
                    dateMillis = 0L,
                    transactions = persistentListOf(),
                    totalDebit = 0.0,
                    totalCredit = 0.0,
                    internalReinstatementDebit = 0.0,
                    hasMore = false
                )
            )
        } else {
            val startTime: Long
            val endTime: Long
            val label: String
            val queryLimit: Int

            when (mode) {
                AccountDetailViewMode.ALL_TIME -> {
                    startTime = 0L
                    endTime = Long.MAX_VALUE
                    label = "All Time"
                    queryLimit = allTimeLimit
                }

                AccountDetailViewMode.MONTH -> {
                    val (s, e) = DateUtils.monthRangeBoundsMillis(cal)
                    startTime = s
                    endTime = e
                    label = DateUtils.formatDate(s, DateUtils.MONTH_YEAR_FORMAT)
                    queryLimit = 5000
                }

                AccountDetailViewMode.DAY -> {
                    val (s, e) = DateUtils.dayRangeBoundsMillis(cal)
                    startTime = s
                    endTime = e
                    label = DateUtils.formatDate(s, datePattern)
                    queryLimit = 5000
                }
            }

            combine(
                transactionRepository.observeTransactionsForAccountInRange(
                    resolvedAccId,
                    startTime,
                    endTime,
                    limit = queryLimit
                ),
                transactionRepository.observeAccountLegTotalInRange(
                    resolvedAccId,
                    EntryType.DEBIT,
                    startTime,
                    endTime
                ),
                transactionRepository.observeAccountLegTotalInRange(
                    resolvedAccId,
                    EntryType.CREDIT,
                    startTime,
                    endTime
                ),
                transactionRepository.observeBadDebtRecoveryReinstatementDebitInRange(
                    resolvedAccId,
                    startTime,
                    endTime
                )
            ) { txList, totalDebit, totalCredit, internalReinstatementDebit ->
                val hasMore = mode == AccountDetailViewMode.ALL_TIME &&
                        txList.size >= queryLimit &&
                        queryLimit < 5000
                DebtRangePeriodData(
                    mode = mode,
                    label = label,
                    dateMillis = startTime,
                    transactions = txList.toImmutableList(),
                    totalDebit = totalDebit,
                    totalCredit = totalCredit,
                    internalReinstatementDebit = internalReinstatementDebit,
                    hasMore = hasMore
                )
            }
        }
    }

    private val unrecoveredWriteOffFlow: Flow<Double> = targetAccountIdFlow
        .flatMapLatest { id ->
            if (id != null && id > 0L) debtLoanRepository.observeUnrecoveredBadDebtWriteOff(id)
            else flowOf(0.0)
        }
        .distinctUntilChanged()

    private val targetAccountFlow: Flow<AccountEntity?> = targetAccountIdFlow
        .flatMapLatest { id ->
            if (id != null && id > 0L) accountRepository.observeAccount(id) else flowOf(null)
        }
        .distinctUntilChanged()

    val detailState: StateFlow<PersonDebtDetailUiState> = combine(
        resolvedSummaryFlow,
        targetAccountFlow,
        rangeFlow,
        unrecoveredWriteOffFlow
    ) { summary, account, rangeData, unrecoveredWriteOff ->
        val principal = summary?.principalAmount ?: (account?.creditLimit ?: 0.0)
        val balance = summary?.currentBalance ?: 0.0
        val repaid = (principal - balance).coerceAtLeast(0.0)
        val progress = if (principal > 0.0) (repaid / principal).toFloat().coerceIn(0f, 1f) else 0f

        val adjustedOutflow =
            (rangeData.totalDebit - rangeData.internalReinstatementDebit).coerceAtLeast(0.0)

        PersonDebtDetailUiState(
            summary = summary,
            account = account,
            repaidAmount = repaid,
            settlementProgress = progress,
            transactions = rangeData.transactions,
            viewMode = rangeData.mode,
            selectedDateLabel = rangeData.label,
            selectedDateMillis = rangeData.dateMillis,
            periodInflow = rangeData.totalCredit,
            periodOutflow = adjustedOutflow,
            unrecoveredWriteOffAmount = unrecoveredWriteOff.coerceAtLeast(0.0),
            hasMore = rangeData.hasMore,
            isLoading = false
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = PersonDebtDetailUiState(isLoading = true)
        )

    val accountLookupState: StateFlow<PersonDebtAccountLookupState> =
        accountRepository.observeAllAccountsIncludingArchived()
            .map { allAccounts ->
                PersonDebtAccountLookupState(
                    accountMap = allAccounts.associateBy { it.id }.toImmutableMap()
                )
            }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = PersonDebtAccountLookupState()
            )

    val bankAccountsState: StateFlow<PersonDebtBankAccountsState> =
        accountRepository.observeAccountsByType(AccountType.ASSET)
            .map { activeAssets ->
                val liquid = activeAssets.filter {
                    it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH
                }
                PersonDebtBankAccountsState(
                    bankAccounts = liquid.ifEmpty { activeAssets }.toImmutableList()
                )
            }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = PersonDebtBankAccountsState()
            )

    fun setDateFormatPattern(pattern: String) {
        if (pattern.isNotBlank() && _dateFormatPattern.value != pattern) {
            _dateFormatPattern.value = pattern
        }
    }

    fun setViewMode(mode: AccountDetailViewMode) {
        _allTimeLimit.value = 100
        _viewMode.value = mode
    }

    fun loadMoreTransactions() {
        _allTimeLimit.value = (_allTimeLimit.value + 100).coerceAtMost(5000)
    }

    fun onPreviousPeriod() {
        if (_viewMode.value == AccountDetailViewMode.ALL_TIME) return
        val newCal = _calendar.value.clone() as Calendar
        if (_viewMode.value == AccountDetailViewMode.MONTH) {
            newCal.add(Calendar.MONTH, -1)
        } else {
            newCal.add(Calendar.DAY_OF_YEAR, -1)
        }
        _calendar.value = newCal
    }

    fun onNextPeriod() {
        if (_viewMode.value == AccountDetailViewMode.ALL_TIME) return
        val newCal = _calendar.value.clone() as Calendar
        if (_viewMode.value == AccountDetailViewMode.MONTH) {
            newCal.add(Calendar.MONTH, 1)
        } else {
            newCal.add(Calendar.DAY_OF_YEAR, 1)
        }
        _calendar.value = newCal
    }

    fun onSelectDate(timestampMillis: Long) {
        val newCal = Calendar.getInstance()
        newCal.timeInMillis = timestampMillis
        _calendar.value = newCal
    }

    private inline fun runMutation(
        guard: SingleFlightGuard,
        errorMessage: String,
        noinline onSuccess: (() -> Unit)? = null,
        crossinline block: suspend () -> String
    ) {
        launchGuardedMutation(
            guard = guard,
            userMessage = _userMessage,
            errorMessage = errorMessage,
            onStart = { _activeMutationCount.update { it + 1 } },
            onFinish = { _activeMutationCount.update { (it - 1).coerceAtLeast(0) } },
            onSuccess = onSuccess
        ) {
            block()
        }
    }

    fun recordRepayment(
        amount: Double,
        bankAccountId: Long,
        notes: String,
        onSuccess: (() -> Unit)? = null
    ) {
        val state = detailState.value
        val summary = state.summary
        val targetAccId = summary?.accountId ?: state.account?.id ?: return
        val targetDebtId = summary?.id ?: 0L
        if (targetDebtId <= 0L) {
            _userMessage.trySend("Unable to resolve debt record for repayment.")
            return
        }
        val debtType = summary?.debtType
            ?: if (state.account?.subType == AccountSubType.RECEIVABLE) DebtType.LENT_TO_OTHER else DebtType.BORROWED_FROM_OTHER

        runMutation(repaymentGuard, "Failed to record repayment", onSuccess) {
            debtLoanRepository.recordRepayment(
                debtId = targetDebtId,
                accountId = targetAccId,
                debtType = debtType,
                repaymentAmount = amount,
                bankAccountId = bankAccountId,
                notes = notes
            )
            "Repayment recorded successfully."
        }
    }

    fun recordAdditionalPrincipal(
        amount: Double,
        bankAccountId: Long,
        notes: String,
        onSuccess: (() -> Unit)? = null
    ) {
        val summary = detailState.value.summary
        val targetDebtId = summary?.id ?: 0L
        if (targetDebtId <= 0L) {
            _userMessage.trySend("Unable to resolve debt record.")
            return
        }
        runMutation(principalGuard, "Failed to record transaction", onSuccess) {
            debtLoanRepository.recordAdditionalPersonalPrincipal(
                debtId = targetDebtId,
                amount = amount,
                bankAccountId = bankAccountId,
                notes = notes
            )
            if (summary?.debtType == DebtType.LENT_TO_OTHER) {
                "Additional lending recorded."
            } else {
                "Additional borrowing recorded."
            }
        }
    }

    fun reopenDebt(onSuccess: (() -> Unit)? = null) {
        val targetDebtId = detailState.value.summary?.id ?: 0L
        if (targetDebtId <= 0L) return
        runMutation(reopenGuard, "Failed to reopen", onSuccess) {
            debtLoanRepository.updateDebtStatus(targetDebtId, DebtStatus.ACTIVE)
            "Account reopened."
        }
    }

    fun buildShareableStatementText(currencySymbol: String): String {
        val state = detailState.value
        val name = state.summary?.counterpartyName ?: state.account?.name ?: "Contact"
        val balance = state.summary?.currentBalance ?: 0.0
        val isLent =
            state.summary?.debtType == DebtType.LENT_TO_OTHER || state.account?.subType == AccountSubType.RECEIVABLE
        val statusText = when {
            abs(balance) <= 0.005 -> "Settled in Full (${currencySymbol}0.00)"
            isLent -> "Owes You: $currencySymbol${formatFixed(balance, 2)}"
            else -> "You Owe: $currencySymbol${formatFixed(balance, 2)}"
        }

        return """
            Statement with $name
            Status: $statusText
            Principal: $currencySymbol${formatFixed(state.summary?.principalAmount ?: 0.0, 2)}
            Repaid to Date: $currencySymbol${formatFixed(state.repaidAmount, 2)}
            Filter: ${state.selectedDateLabel}
            
            Generated via Money Manager
        """.trimIndent()
    }

    fun extendDueDate(newDueDate: Long, onSuccess: (() -> Unit)? = null) {
        val summary = detailState.value.summary ?: return
        runMutation(extendDueGuard, "Failed to extend due date", onSuccess) {
            debtLoanRepository.extendDueDate(summary.id, newDueDate)
            "Due date updated"
        }
    }

    fun writeOffBadDebt(amount: Double, notes: String, onSuccess: (() -> Unit)? = null) {
        val summary = detailState.value.summary ?: return
        runMutation(writeOffGuard, "Failed to write off bad debt", onSuccess) {
            debtLoanRepository.writeOffBadDebt(
                debtId = summary.id,
                amount = amount,
                notes = notes
            )
            "Bad debt written off"
        }
    }

    fun recoverBadDebt(
        amount: Double,
        depositAccountId: Long,
        notes: String,
        onSuccess: (() -> Unit)? = null
    ) {
        val summary = detailState.value.summary ?: return
        runMutation(recoveryGuard, "Failed to record recovery", onSuccess) {
            debtLoanRepository.recoverBadDebt(
                debtId = summary.id,
                amount = amount,
                depositAccountId = depositAccountId,
                notes = notes
            )
            "Bad debt recovery recorded"
        }
    }

    companion object {
        fun Factory(
            debtLoanId: Long?,
            accountId: Long?,
            debtLoanRepository: DebtLoanRepository,
            accountRepository: AccountRepository,
            transactionRepository: TransactionRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PersonDebtDetailViewModel(
                    debtLoanId = debtLoanId,
                    accountId = accountId,
                    debtLoanRepository = debtLoanRepository,
                    accountRepository = accountRepository,
                    transactionRepository = transactionRepository
                )
            }
        }
    }
}
