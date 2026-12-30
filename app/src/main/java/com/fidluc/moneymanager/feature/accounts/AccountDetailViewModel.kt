package com.fidluc.moneymanager.feature.accounts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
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
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class AccountDetailViewMode {
    DAY,
    MONTH,
    ALL_TIME
}

@Immutable
data class AccountCategorySlice(
    val categoryId: Long,
    val categoryName: String,
    val totalAmount: Double,
    val percentageOfTotal: Double,
    val isExpense: Boolean
)

@Immutable
data class AccountDetailHeaderUiState(
    val account: AccountEntity? = null,
    val balance: Double = 0.0,
    val viewMode: AccountDetailViewMode = AccountDetailViewMode.DAY,
    val selectedDateLabel: String = "",
    val selectedDateMillis: Long = System.currentTimeMillis(),
    val periodInflow: Double = 0.0,
    val periodOutflow: Double = 0.0,
    val openingBalance: Double = 0.0,
    val closingBalance: Double = 0.0,
    val showCarryOver: Boolean = false,
    val isLoading: Boolean = false,
    val isPersonAccount: Boolean = false,
    val isCreditCard: Boolean = false,
    val isLoanAccount: Boolean = false,
    val creditLimit: Double = 0.0,
    val availableCredit: Double = 0.0,
    val creditUtilizationPercent: Double = 0.0,
    val billingCycleDay: Int = 0,
    val paymentDueDay: Int = 0
)

@Immutable
data class AccountTransactionsTabUiState(
    val transactions: ImmutableList<JournalWithLegs> = persistentListOf(),
    val accountMap: ImmutableMap<Long, AccountEntity> = persistentMapOf(),
    val runningBalances: ImmutableMap<Long, Double> = persistentMapOf(),
    val hasMore: Boolean = false,
    val isLoading: Boolean = false
)

@Immutable
data class AccountCategorySlicesTabUiState(
    val categorySlices: ImmutableList<AccountCategorySlice> = persistentListOf(),
    val isLoading: Boolean = false
)

@Immutable
data class AccountAuxiliaryPickersUiState(
    val activeEnvelopes: ImmutableList<EnvelopeEntity> = persistentListOf(),
    val otherAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val payFromBankAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val expenseCategories: ImmutableList<AccountEntity> = persistentListOf()
)


private data class RangePeriodData(
    val mode: AccountDetailViewMode,
    val label: String,
    val startTime: Long,
    val transactions: List<JournalWithLegs>,
    val totalDebit: Double,
    val totalCredit: Double,
    val openingBalance: Double,
    val hasMore: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDetailViewModel(
    val accountId: Long,
    accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository,
    dateFormatPatternFlow: Flow<String> = flowOf("dd MMM yyyy")
) : ViewModel() {

    private val dateFormatPatternDistinct = dateFormatPatternFlow.distinctUntilChanged()

    private val _calendar = MutableStateFlow(Calendar.getInstance())
    private val _viewMode = MutableStateFlow(AccountDetailViewMode.DAY)
    private val _allTimeLimit = MutableStateFlow(200)
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()
    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()
    private var hasAutoSelectedPersonMode = false

    init {
        viewModelScope.launch {
            val account = accountRepository.observeAccount(accountId).first { it != null }
            if (!hasAutoSelectedPersonMode && account != null) {
                hasAutoSelectedPersonMode = true
                val isPerson = account.subType == AccountSubType.RECEIVABLE ||
                        account.subType == AccountSubType.PAYABLE
                if (isPerson && _viewMode.value == AccountDetailViewMode.DAY) {
                    _viewMode.value = AccountDetailViewMode.MONTH
                }
            }
        }
    }

    fun loadMoreTransactions() {
        _allTimeLimit.value += 200
    }

    private data class RangeQueryKey(
        val mode: AccountDetailViewMode,
        val startTime: Long,
        val endTime: Long,
        val label: String,
        val allTimeLimit: Int
    )

    private fun resolvePeriodRange(
        cal: Calendar,
        mode: AccountDetailViewMode,
        dayPattern: String = "dd MMM yyyy"
    ): Triple<Long, Long, String> = when (mode) {
        AccountDetailViewMode.ALL_TIME -> Triple(0L, Long.MAX_VALUE, "All Time")

        AccountDetailViewMode.MONTH -> {
            val monthCal = (cal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = (monthCal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            Triple(
                monthCal.timeInMillis,
                endCal.timeInMillis,
                DateUtils.formatDate(
                    monthCal.timeInMillis,
                    DateUtils.MONTH_YEAR_FORMAT,
                    Locale.getDefault()
                )
            )
        }

        AccountDetailViewMode.DAY -> {
            val dayCal = (cal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = (dayCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            Triple(
                dayCal.timeInMillis,
                endCal.timeInMillis,
                DateUtils.formatDate(dayCal.timeInMillis, dayPattern)
            )
        }
    }

    private val rangeFlow =
        combine(
            _calendar,
            _viewMode,
            _allTimeLimit,
            dateFormatPatternDistinct
        ) { cal, mode, allTimeLimit, dayPattern ->
            val (startTime, endTime, label) = resolvePeriodRange(cal, mode, dayPattern)
            RangeQueryKey(mode, startTime, endTime, label, allTimeLimit)
        }.distinctUntilChanged().flatMapLatest { (mode, startTime, endTime, label, allTimeLimit) ->
            val queryLimit =
                if (mode == AccountDetailViewMode.ALL_TIME) allTimeLimit else Int.MAX_VALUE
            val txFlow = transactionRepository.observeTransactionsForAccountInRange(
                accountId,
                startTime,
                endTime,
                limit = queryLimit
            )
            val txWithOpeningFlow = txFlow.flatMapLatest { txs ->
                if (mode == AccountDetailViewMode.ALL_TIME) {
                    if (txs.size < queryLimit) {
                        flowOf(txs to 0.0)
                    } else {
                        val oldest = txs.minWithOrNull(
                            compareBy<JournalWithLegs> { it.journal.timestamp }.thenBy { it.journal.id }
                        )
                        if (oldest == null) {
                            flowOf(txs to 0.0)
                        } else {
                            transactionRepository.observeAccountSignedBalanceBefore(
                                accountId = accountId,
                                beforeTimestamp = oldest.journal.timestamp,
                                beforeJournalId = oldest.journal.id
                            ).map { openingBal -> txs to openingBal }
                        }
                    }
                } else {
                    transactionRepository.observeAccountSignedBalanceBefore(accountId, startTime)
                        .map { openingBal -> txs to openingBal }
                }
            }

            combine(
                txWithOpeningFlow,
                transactionRepository.observeAccountLegTotalInRange(
                    accountId,
                    EntryType.DEBIT,
                    startTime,
                    endTime
                ),
                transactionRepository.observeAccountLegTotalInRange(
                    accountId,
                    EntryType.CREDIT,
                    startTime,
                    endTime
                )
            ) { (txList, openingBal), totalDebit, totalCredit ->
                val hasMore = mode == AccountDetailViewMode.ALL_TIME && txList.size >= queryLimit
                RangePeriodData(
                    mode,
                    label,
                    startTime,
                    txList,
                    totalDebit,
                    totalCredit,
                    openingBal,
                    hasMore
                )
            }
        }.shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            replay = 1
        )

    private val accountFlow = accountRepository.observeAccount(accountId)
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            replay = 1
        )

    // --- Sliced Flows (Option B: Isolated StateFlows with WhileSubscribed(5000L)) ---

    val headerUiState: StateFlow<AccountDetailHeaderUiState> = combine(
        accountFlow,
        accountRepository.observeAccountBalance(accountId),
        rangeFlow
    ) { account, balanceTuple, periodData ->
        val balance = balanceTuple?.currentBalance ?: 0.0
        val subType = account?.subType
        val isPerson = subType == AccountSubType.RECEIVABLE || subType == AccountSubType.PAYABLE
        val isCc = subType == AccountSubType.CREDIT_CARD
        val isLoan = subType == AccountSubType.LOAN
        val limit = account?.creditLimit ?: 0.0
        val available = if (isCc) (limit - balance).coerceAtLeast(0.0) else 0.0
        val utilPct =
            if (isCc && limit > 0.0) ((balance / limit) * 100.0).coerceIn(0.0, 100.0) else 0.0

        val showCarryOver = periodData.mode != AccountDetailViewMode.ALL_TIME
        val periodDelta = if (account?.type == AccountType.LIABILITY) {
            periodData.totalCredit - periodData.totalDebit
        } else {
            periodData.totalDebit - periodData.totalCredit
        }
        val opening = FinancialMathUtils.roundFiat(periodData.openingBalance)
        val closing = FinancialMathUtils.roundFiat(opening + periodDelta)

        AccountDetailHeaderUiState(
            account = account,
            balance = balance,
            viewMode = periodData.mode,
            selectedDateLabel = periodData.label,
            selectedDateMillis = periodData.startTime,
            periodInflow = periodData.totalDebit,
            periodOutflow = periodData.totalCredit,
            openingBalance = opening,
            closingBalance = closing,
            showCarryOver = showCarryOver,
            isLoading = false,
            isPersonAccount = isPerson,
            isCreditCard = isCc,
            isLoanAccount = isLoan,
            creditLimit = limit,
            availableCredit = available,
            creditUtilizationPercent = utilPct,
            billingCycleDay = account?.billingCycleDay ?: 0,
            paymentDueDay = account?.paymentDueDay ?: 0
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountDetailHeaderUiState(isLoading = true)
    )

    val transactionsTabUiState: StateFlow<AccountTransactionsTabUiState> = combine(
        rangeFlow,
        accountRepository.observeAllAccountsIncludingArchived(),
        accountFlow
    ) { periodData, allAccounts, account ->
        val txList = periodData.transactions
        val runningMap = mutableMapOf<Long, Double>()
        var running = periodData.openingBalance
        val isLiability = account?.type == AccountType.LIABILITY
        txList.sortedWith(
            compareBy<JournalWithLegs> { it.journal.timestamp }.thenBy { it.journal.id }
        ).forEach { jwl ->
            for (leg in jwl.legs) {
                if (leg.accountId == accountId) {
                    val delta = if (isLiability) {
                        if (leg.entryType == EntryType.CREDIT) leg.amount else -leg.amount
                    } else {
                        if (leg.entryType == EntryType.DEBIT) leg.amount else -leg.amount
                    }
                    running += delta
                }
            }
            runningMap[jwl.journal.id] = FinancialMathUtils.roundFiat(running)
        }

        AccountTransactionsTabUiState(
            transactions = txList.toImmutableList(),
            accountMap = allAccounts.associateBy { it.id }.toImmutableMap(),
            runningBalances = runningMap.toImmutableMap(),
            hasMore = periodData.hasMore,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountTransactionsTabUiState(isLoading = true)
    )

    private val categorySlicesTransactionsFlow = combine(_calendar, _viewMode) { cal, mode ->
        val (startTime, endTime, _) = resolvePeriodRange(cal, mode)
        startTime to endTime
    }.distinctUntilChanged().flatMapLatest { (startTime, endTime) ->
        transactionRepository.observeAccountCategorySlicesInRange(
            accountId = accountId,
            startTime = startTime,
            endTime = endTime
        )
    }

    val categorySlicesTabUiState: StateFlow<AccountCategorySlicesTabUiState> =
        categorySlicesTransactionsFlow.map { tuples ->
            val grandTotal = tuples.sumOf { abs(it.totalAmount) }.coerceAtLeast(0.01)
            val slices = tuples.map { row ->
                AccountCategorySlice(
                    categoryId = row.categoryId,
                    categoryName = row.categoryName,
                    totalAmount = row.totalAmount,
                    percentageOfTotal = (abs(row.totalAmount) / grandTotal) * 100.0,
                    isExpense = row.accountType == AccountType.EXPENSE.name
                )
            }
            AccountCategorySlicesTabUiState(
                categorySlices = slices.toImmutableList(),
                isLoading = false
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AccountCategorySlicesTabUiState(isLoading = true)
        )

    val auxiliaryPickersUiState: StateFlow<AccountAuxiliaryPickersUiState> = combine(
        envelopeRepository.observeActiveEnvelopes(),
        accountRepository.observeAllActiveAccounts()
    ) { envelopes, allAccounts ->
        val filteredOthers = allAccounts.filter { acc ->
            acc.id != accountId &&
                    !acc.isInternalSecurityAccount() &&
                    (acc.type == AccountType.ASSET || acc.type == AccountType.LIABILITY) &&
                    acc.subType != AccountSubType.RECEIVABLE &&
                    acc.subType != AccountSubType.PAYABLE
        }
        val liquidBanks = allAccounts.filter { acc ->
            acc.id != accountId &&
                    !acc.isInternalSecurityAccount() &&
                    acc.type == AccountType.ASSET &&
                    (acc.subType == AccountSubType.BANK || acc.subType == AccountSubType.CASH)
        }
        AccountAuxiliaryPickersUiState(
            activeEnvelopes = envelopes.toImmutableList(),
            otherAccounts = filteredOthers.toImmutableList(),
            payFromBankAccounts = liquidBanks.toImmutableList(),
            expenseCategories = allAccounts.filter { it.type == AccountType.EXPENSE }
                .toImmutableList()
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountAuxiliaryPickersUiState()
    )


    fun setViewMode(mode: AccountDetailViewMode) {
        _viewMode.value = mode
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

    fun buildShareableStatementText(currencySymbol: String): String {
        val state = headerUiState.value
        val accName = state.account?.name ?: "Contact"
        val isPayable = state.account?.subType == AccountSubType.PAYABLE
        val receivableSigned = if (isPayable) -state.balance else state.balance
        val positionText = when {
            abs(receivableSigned) <= 0.005 -> "Settled in Full ($currencySymbol 0.00)"
            receivableSigned > 0.0 -> "Owes You: $currencySymbol${
                FinancialMathUtils.formatCurrency(
                    receivableSigned
                )
            }"

            else -> "You Owe: $currencySymbol${FinancialMathUtils.formatCurrency(-receivableSigned)}"
        }
        return """
            Statement with $accName
            Status: $positionText
            Period: ${state.selectedDateLabel}
            Inflow: $currencySymbol${FinancialMathUtils.formatCurrency(state.periodInflow)}
            Outflow: $currencySymbol${FinancialMathUtils.formatCurrency(state.periodOutflow)}
            
            Generated via Money Manager
        """.trimIndent()
    }

    fun onSelectDate(timestampMillis: Long) {
        val newCal = Calendar.getInstance()
        newCal.timeInMillis = timestampMillis
        _calendar.value = newCal
    }

    fun transferToEnvelope(
        envelopeId: Long,
        amount: Double,
        notes: String,
        onError: (String) -> Unit = { _userMessage.trySend(it) },
        onSuccess: () -> Unit = {}
    ) {
        if (!_isSaving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                require(envelopeId > 0L) { "Please select an envelope." }
                require(amount.isFinite() && amount > 0.0) { "Amount must be greater than zero." }
                envelopeRepository.allocateFunds(
                    envelopeId = envelopeId,
                    amount = amount,
                    notes = notes.ifBlank { "Allocated from account" }
                )
                _userMessage.trySend("Funds allocated to envelope successfully.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e.message ?: "Failed to allocate funds to envelope")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun transferToAccount(
        targetAccountId: Long,
        amount: Double,
        notes: String,
        onError: (String) -> Unit = { _userMessage.trySend(it) },
        onSuccess: () -> Unit = {}
    ) {
        if (!_isSaving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                require(targetAccountId > 0L) { "Please select a destination account." }
                require(amount.isFinite() && amount > 0.0) { "Transfer amount must be greater than zero." }
                transactionRepository.recordTransfer(
                    amount = amount,
                    fromAccountId = accountId,
                    toAccountId = targetAccountId,
                    description = notes.ifBlank { "Account Transfer" },
                    notes = notes
                )
                _userMessage.trySend("Transfer completed successfully.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e.message ?: "Failed to complete transfer")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun payCreditCardBill(
        fromBankAccountId: Long,
        amount: Double,
        notes: String,
        onError: (String) -> Unit = { _userMessage.trySend(it) },
        onSuccess: () -> Unit = {}
    ) {
        if (!_isSaving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                require(fromBankAccountId > 0L) { "Please select a source bank or cash account." }
                require(amount.isFinite() && amount > 0.0) { "Payment amount must be greater than zero." }
                transactionRepository.recordTransfer(
                    amount = amount,
                    fromAccountId = fromBankAccountId,
                    toAccountId = accountId,
                    description = notes.ifBlank { "Credit Card Bill Payment" },
                    notes = notes
                )
                _userMessage.trySend("Card bill payment recorded successfully.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e.message ?: "Failed to record card bill payment")
            } finally {
                _isSaving.value = false
            }
        }
    }

    companion object {
        fun Factory(
            accountId: Long,
            accountRepository: AccountRepository,
            transactionRepository: TransactionRepository,
            envelopeRepository: EnvelopeRepository,
            dateFormatPatternFlow: Flow<String> = flowOf("dd MMM yyyy")
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AccountDetailViewModel(
                    accountId,
                    accountRepository,
                    transactionRepository,
                    envelopeRepository,
                    dateFormatPatternFlow
                )
            }
        }
    }
}
