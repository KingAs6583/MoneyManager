package com.fidluc.moneymanager.feature.debts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

@Immutable
data class PersonDebtDetailUiState(
    val summary: DebtLoanSummaryTuple? = null,
    val account: AccountEntity? = null,
    val repaidAmount: Double = 0.0,
    val settlementProgress: Float = 0.0f,
    val transactions: List<JournalWithLegs> = emptyList(),
    val accountMap: Map<Long, AccountEntity> = emptyMap(),
    val bankAccounts: List<AccountEntity> = emptyList(),
    val viewMode: AccountDetailViewMode = AccountDetailViewMode.ALL_TIME,
    val selectedDateLabel: String = "All Time",
    val selectedDateMillis: Long = System.currentTimeMillis(),
    val periodInflow: Double = 0.0,
    val periodOutflow: Double = 0.0,
    val unrecoveredWriteOffAmount: Double = 0.0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false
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

    private val isRepaymentInFlight = AtomicBoolean(false)
    private val isPrincipalInFlight = AtomicBoolean(false)
    private val isWriteOffInFlight = AtomicBoolean(false)
    private val isRecoveryInFlight = AtomicBoolean(false)
    private val isReopenInFlight = AtomicBoolean(false)
    private val isExtendDueInFlight = AtomicBoolean(false)

    private val monthFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    }
    private val dayFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    }

    private val _calendar = MutableStateFlow(Calendar.getInstance())
    private val _viewMode = MutableStateFlow(AccountDetailViewMode.ALL_TIME)
    private val _allTimeLimit = MutableStateFlow(100)

    // Resolved Target Account ID
    private val targetAccountIdFlow = MutableStateFlow(accountId)

    init {
        if (accountId == null && debtLoanId != null) {
            viewModelScope.launch {
                val debt = debtLoanRepository.getDebtLoanById(debtLoanId)
                targetAccountIdFlow.value = debt?.accountId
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
    }

    private data class DebtRangeQueryKey(
        val calendar: Calendar,
        val mode: AccountDetailViewMode,
        val accountId: Long?,
        val limit: Int
    )

    private data class DebtRangePeriodData(
        val mode: AccountDetailViewMode,
        val label: String,
        val dateMillis: Long,
        val transactions: List<JournalWithLegs>,
        val totalDebit: Double,
        val totalCredit: Double,
        val internalReinstatementDebit: Double,
        val hasMore: Boolean
    )

    private val rangeFlow = combine(
        _calendar,
        _viewMode,
        targetAccountIdFlow,
        _allTimeLimit
    ) { cal, mode, resolvedAccId, allTimeLimit ->
        DebtRangeQueryKey(cal, mode, resolvedAccId, allTimeLimit)
    }.flatMapLatest { (cal, mode, resolvedAccId, allTimeLimit) ->
        if (resolvedAccId == null || resolvedAccId <= 0L) {
            flowOf(DebtRangePeriodData(mode, "All Time", 0L, emptyList(), 0.0, 0.0, 0.0, false))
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
                    val monthCal = cal.clone() as Calendar
                    monthCal.set(Calendar.DAY_OF_MONTH, 1)
                    monthCal.set(Calendar.HOUR_OF_DAY, 0)
                    monthCal.set(Calendar.MINUTE, 0)
                    monthCal.set(Calendar.SECOND, 0)
                    monthCal.set(Calendar.MILLISECOND, 0)
                    startTime = monthCal.timeInMillis

                    val endCal = monthCal.clone() as Calendar
                    endCal.set(
                        Calendar.DAY_OF_MONTH,
                        endCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                    )
                    endCal.set(Calendar.HOUR_OF_DAY, 23)
                    endCal.set(Calendar.MINUTE, 59)
                    endCal.set(Calendar.SECOND, 59)
                    endCal.set(Calendar.MILLISECOND, 999)
                    endTime = endCal.timeInMillis

                    label = monthFormat.get()!!.format(monthCal.time)
                    queryLimit = 5000
                }

                AccountDetailViewMode.DAY -> {
                    val dayCal = cal.clone() as Calendar
                    dayCal.set(Calendar.HOUR_OF_DAY, 0)
                    dayCal.set(Calendar.MINUTE, 0)
                    dayCal.set(Calendar.SECOND, 0)
                    dayCal.set(Calendar.MILLISECOND, 0)
                    startTime = dayCal.timeInMillis

                    val endCal = dayCal.clone() as Calendar
                    endCal.set(Calendar.HOUR_OF_DAY, 23)
                    endCal.set(Calendar.MINUTE, 59)
                    endCal.set(Calendar.SECOND, 59)
                    endCal.set(Calendar.MILLISECOND, 999)
                    endTime = endCal.timeInMillis

                    label = dayFormat.get()!!.format(dayCal.time)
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
                    transactions = txList,
                    totalDebit = totalDebit,
                    totalCredit = totalCredit,
                    internalReinstatementDebit = internalReinstatementDebit,
                    hasMore = hasMore
                )
            }
        }
    }

    private val unrecoveredWriteOffFlow: Flow<Double> = targetAccountIdFlow.flatMapLatest { id ->
        if (id != null && id > 0L) debtLoanRepository.observeUnrecoveredBadDebtWriteOff(id)
        else flowOf(0.0)
    }

    val uiState: StateFlow<PersonDebtDetailUiState> = combine(
        resolvedSummaryFlow,
        targetAccountIdFlow.flatMapLatest { id ->
            if (id != null && id > 0L) accountRepository.observeAccount(id) else flowOf(null)
        },
        rangeFlow,
        accountRepository.observeAllAccountsIncludingArchived(),
        unrecoveredWriteOffFlow
    ) { summary, account, rangeData, allAccounts, unrecoveredWriteOff ->
        val mode = rangeData.mode
        val label = rangeData.label
        val dateMillis = rangeData.dateMillis
        val txList = rangeData.transactions
        val principal = summary?.principalAmount ?: (account?.creditLimit ?: 0.0)
        val balance = summary?.currentBalance ?: 0.0
        val repaid = (principal - balance).coerceAtLeast(0.0)
        val progress = if (principal > 0.0) (repaid / principal).toFloat().coerceIn(0f, 1f) else 0f

        val activeAccounts = allAccounts.filter { it.isActive }
        val liquidAccounts = activeAccounts.filter {
            it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH
        }

        val accountById = allAccounts.associateBy { it.id }

        // Exclude internal reinstatement debits strictly from identifiable bad debt recovery
        // postings aggregated in SQLite across the full selected period.
        val adjustedOutflow =
            (rangeData.totalDebit - rangeData.internalReinstatementDebit).coerceAtLeast(0.0)

        PersonDebtDetailUiState(
            summary = summary,
            account = account,
            repaidAmount = repaid,
            settlementProgress = progress,
            transactions = txList,
            accountMap = accountById,
            bankAccounts = liquidAccounts.ifEmpty { activeAccounts.filter { it.type == AccountType.ASSET } },
            viewMode = mode,
            selectedDateLabel = label,
            selectedDateMillis = dateMillis,
            // Cash-perspective Inflow/Outflow:
            // CREDIT on Receivable (repaid to you) or Payable (borrowed by you) = cash IN
            // DEBIT on Receivable (lent by you) or Payable (paid back by you) = cash OUT
            periodInflow = rangeData.totalCredit,
            periodOutflow = adjustedOutflow,
            unrecoveredWriteOffAmount = unrecoveredWriteOff.coerceAtLeast(0.0),
            hasMore = rangeData.hasMore,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PersonDebtDetailUiState(isLoading = true)
    )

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

    fun recordRepayment(
        amount: Double,
        bankAccountId: Long,
        notes: String
    ) {
        val state = uiState.value
        val summary = state.summary
        val targetAccId = summary?.accountId ?: state.account?.id ?: return
        val targetDebtId = summary?.id ?: 0L
        if (targetDebtId <= 0L) {
            _userMessage.trySend("Unable to resolve debt record for repayment.")
            return
        }
        val debtType = summary?.debtType
            ?: if (state.account?.subType == AccountSubType.RECEIVABLE) DebtType.LENT_TO_OTHER else DebtType.BORROWED_FROM_OTHER

        if (!isRepaymentInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                debtLoanRepository.recordRepayment(
                    debtId = targetDebtId,
                    accountId = targetAccId,
                    debtType = debtType,
                    repaymentAmount = amount,
                    bankAccountId = bankAccountId,
                    notes = notes
                )
                _userMessage.trySend("Repayment recorded successfully.")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to record repayment")
            } finally {
                isRepaymentInFlight.set(false)
            }
        }
    }

    fun recordAdditionalPrincipal(
        amount: Double,
        bankAccountId: Long,
        notes: String
    ) {
        val summary = uiState.value.summary
        val targetDebtId = summary?.id ?: 0L
        if (targetDebtId <= 0L) {
            _userMessage.trySend("Unable to resolve debt record.")
            return
        }
        if (!isPrincipalInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                debtLoanRepository.recordAdditionalPersonalPrincipal(
                    debtId = targetDebtId,
                    amount = amount,
                    bankAccountId = bankAccountId,
                    notes = notes
                )
                _userMessage.trySend(
                    if (summary?.debtType == DebtType.LENT_TO_OTHER) {
                        "Additional lending recorded."
                    } else {
                        "Additional borrowing recorded."
                    }
                )
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to record transaction")
            } finally {
                isPrincipalInFlight.set(false)
            }
        }
    }

    fun reopenDebt() {
        val targetDebtId = uiState.value.summary?.id ?: 0L
        if (targetDebtId <= 0L) return
        if (!isReopenInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                debtLoanRepository.updateDebtStatus(targetDebtId, DebtStatus.ACTIVE)
                _userMessage.trySend("Account reopened.")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to reopen")
            } finally {
                isReopenInFlight.set(false)
            }
        }
    }

    fun buildShareableStatementText(currencySymbol: String): String {
        val state = uiState.value
        val name = state.summary?.counterpartyName ?: state.account?.name ?: "Contact"
        val balance = state.summary?.currentBalance ?: 0.0
        val isLent =
            state.summary?.debtType == DebtType.LENT_TO_OTHER || state.account?.subType == AccountSubType.RECEIVABLE
        val statusText = when {
            abs(balance) <= 0.005 -> "Settled in Full ($currencySymbol 0.00)"
            isLent -> "Owes You: $currencySymbol${
                com.fidluc.moneymanager.core.utils.formatFixed(
                    balance,
                    2
                )
            }"

            else -> "You Owe: $currencySymbol${
                com.fidluc.moneymanager.core.utils.formatFixed(
                    balance,
                    2
                )
            }"
        }

        return """
            Statement with $name
            Status: $statusText
            Principal: $currencySymbol${
            com.fidluc.moneymanager.core.utils.formatFixed(
                state.summary?.principalAmount ?: 0.0,
                2
            )
        }
            Repaid to Date: $currencySymbol${
            com.fidluc.moneymanager.core.utils.formatFixed(
                state.repaidAmount,
                2
            )
        }
            Filter: ${state.selectedDateLabel}
            
            Generated via Money Manager
        """.trimIndent()
    }

    fun extendDueDate(newDueDate: Long) {
        val summary = uiState.value.summary ?: return
        if (!isExtendDueInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                debtLoanRepository.extendDueDate(summary.id, newDueDate)
                _userMessage.trySend("Due date updated")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to extend due date")
            } finally {
                isExtendDueInFlight.set(false)
            }
        }
    }

    fun writeOffBadDebt(amount: Double, notes: String) {
        val summary = uiState.value.summary ?: return
        if (!isWriteOffInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                debtLoanRepository.writeOffBadDebt(
                    debtId = summary.id,
                    amount = amount,
                    notes = notes
                )
                _userMessage.trySend("Bad debt written off")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to write off bad debt")
            } finally {
                isWriteOffInFlight.set(false)
            }
        }
    }

    fun recoverBadDebt(amount: Double, depositAccountId: Long, notes: String) {
        val summary = uiState.value.summary ?: return
        if (!isRecoveryInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                debtLoanRepository.recoverBadDebt(
                    debtId = summary.id,
                    amount = amount,
                    depositAccountId = depositAccountId,
                    notes = notes
                )
                _userMessage.trySend("Bad debt recovery recorded")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to record recovery")
            } finally {
                isRecoveryInFlight.set(false)
            }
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
