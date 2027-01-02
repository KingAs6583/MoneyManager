package com.fidluc.moneymanager.feature.investments.brokers

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.feature.accounts.AccountDetailViewMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

@Immutable
data class BrokerSummaryUiState(
    val account: AccountEntity? = null,
    val cashBalance: Double = 0.0,
    val portfolioValue: Double = 0.0,
    val investedAmount: Double = 0.0,
    val unrealizedPnl: Double = 0.0,
    val returnPercentage: Double = 0.0,
    val totalWealth: Double = 0.0,
    val isLoading: Boolean = false
)

@Immutable
data class BrokerTabCountsUiState(
    val holdingCount: Int = 0,
    val tradeCount: Int = 0,
    val ledgerCount: Int = 0
)

@Immutable
data class BrokerPeriodUiState(
    val viewMode: AccountDetailViewMode = AccountDetailViewMode.MONTH,
    val selectedDateLabel: String = "",
    val selectedDateMillis: Long = System.currentTimeMillis()
)

private data class BrokerRangeKey(
    val mode: AccountDetailViewMode,
    val startTime: Long,
    val endTime: Long,
    val label: String
)

private data class LedgerQueryKey(
    val range: BrokerRangeKey,
    val effectiveLimit: Int
)

class BrokerDetailViewModel(
    val brokerId: Long,
    private val accountRepository: AccountRepository,
    private val investmentRepository: InvestmentRepository,
    private val transactionRepository: TransactionRepository
) : ViewModel() {

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()
    private val transferGuard = SingleFlightGuard()
    private val _ledgerLimit = MutableStateFlow(100)
    private val _calendar = MutableStateFlow(Calendar.getInstance())
    private val _viewMode = MutableStateFlow(AccountDetailViewMode.MONTH)
    private val _dateFormatPattern = MutableStateFlow(DateUtils.DISPLAY_DATE_FORMAT)

    private fun resolvePeriodRange(
        cal: Calendar,
        mode: AccountDetailViewMode,
        dayPattern: String
    ): BrokerRangeKey = when (mode) {
        AccountDetailViewMode.ALL_TIME -> BrokerRangeKey(
            mode = mode,
            startTime = 0L,
            endTime = Long.MAX_VALUE,
            label = "All Time"
        )

        AccountDetailViewMode.MONTH -> {
            val startCal = (cal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = (startCal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            BrokerRangeKey(
                mode = mode,
                startTime = startCal.timeInMillis,
                endTime = endCal.timeInMillis,
                label = DateUtils.formatDate(startCal.timeInMillis, DateUtils.MONTH_YEAR_FORMAT)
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
            BrokerRangeKey(
                mode = mode,
                startTime = dayCal.timeInMillis,
                endTime = endCal.timeInMillis,
                label = DateUtils.formatDate(dayCal.timeInMillis, dayPattern)
            )
        }
    }

    private val rangeFlow = combine(
        _calendar,
        _viewMode,
        _dateFormatPattern
    ) { cal, mode, dayPattern ->
        resolvePeriodRange(cal, mode, dayPattern)
    }
        .distinctUntilChanged()
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            replay = 1
        )

    val periodUiState: StateFlow<BrokerPeriodUiState> = rangeFlow
        .map { range ->
            BrokerPeriodUiState(
                viewMode = range.mode,
                selectedDateLabel = range.label,
                selectedDateMillis = if (range.mode == AccountDetailViewMode.ALL_TIME) {
                    System.currentTimeMillis()
                } else {
                    range.startTime
                }
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = BrokerPeriodUiState(
                viewMode = AccountDetailViewMode.MONTH,
                selectedDateLabel = DateUtils.formatDate(
                    System.currentTimeMillis(),
                    DateUtils.MONTH_YEAR_FORMAT
                )
            )
        )

    fun setDateFormatPattern(pattern: String) {
        if (pattern.isNotBlank() && pattern != _dateFormatPattern.value) {
            _dateFormatPattern.value = pattern
        }
    }

    fun setViewMode(mode: AccountDetailViewMode) {
        _viewMode.value = mode
    }

    fun onPreviousPeriod() {
        val current = _calendar.value.clone() as Calendar
        when (_viewMode.value) {
            AccountDetailViewMode.DAY -> current.add(Calendar.DAY_OF_YEAR, -1)
            AccountDetailViewMode.MONTH -> current.add(Calendar.MONTH, -1)
            AccountDetailViewMode.ALL_TIME -> return
        }
        _calendar.value = current
    }

    fun onNextPeriod() {
        val current = _calendar.value.clone() as Calendar
        when (_viewMode.value) {
            AccountDetailViewMode.DAY -> current.add(Calendar.DAY_OF_YEAR, 1)
            AccountDetailViewMode.MONTH -> current.add(Calendar.MONTH, 1)
            AccountDetailViewMode.ALL_TIME -> return
        }
        _calendar.value = current
    }

    fun onSelectDate(millis: Long) {
        val updated = Calendar.getInstance().apply { timeInMillis = millis }
        _calendar.value = updated
    }

    // Discrete Sliced StateFlow 1: Broker Wealth Summary
    val summaryUiState: StateFlow<BrokerSummaryUiState> = combine(
        accountRepository.observeAccount(brokerId),
        accountRepository.observeAccountBalance(brokerId),
        investmentRepository.observeTotalPortfolioValue(brokerId),
        investmentRepository.observeTotalInvestedAmount(brokerId),
        investmentRepository.observeTotalUnrealizedPnl(brokerId)
    ) { account, balanceTuple, portValue, invAmount, unPnl ->
        val cash = balanceTuple?.currentBalance ?: 0.0
        val retPct = if (invAmount > 0.0) (unPnl / invAmount) * 100.0 else 0.0
        BrokerSummaryUiState(
            account = account,
            cashBalance = cash,
            portfolioValue = portValue,
            investedAmount = invAmount,
            unrealizedPnl = unPnl,
            returnPercentage = retPct,
            totalWealth = portValue + cash,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BrokerSummaryUiState(isLoading = true)
    )

    // Discrete Sliced StateFlow 2: Aggregated Demat Holdings (point-in-time snapshot)
    val holdingsUiState: StateFlow<ImmutableList<AggregatedHolding>> =
        investmentRepository.observeAggregatedHoldings(
            brokerAccountId = brokerId,
            assetTypes = BROKER_HOLDING_ASSET_TYPES
        )
            .map { it.toImmutableList() }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = persistentListOf()
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val tabCountsState: StateFlow<BrokerTabCountsUiState> = combine(
        investmentRepository.observeHoldingCount(
            brokerAccountId = brokerId,
            assetTypes = BROKER_HOLDING_ASSET_TYPES
        ),
        rangeFlow.flatMapLatest { range ->
            if (range.mode == AccountDetailViewMode.ALL_TIME) {
                investmentRepository.observeTradeCount(accountId = brokerId)
            } else {
                investmentRepository.observeTradeCountBetween(
                    accountId = brokerId,
                    startTime = range.startTime,
                    endTime = range.endTime
                )
            }
        },
        rangeFlow.flatMapLatest { range ->
            transactionRepository.observeLedgerCountForAccountInRange(
                accountId = brokerId,
                startTime = range.startTime,
                endTime = range.endTime
            )
        }
    ) { holdingCount, tradeCount, ledgerCount ->
        BrokerTabCountsUiState(
            holdingCount = holdingCount,
            tradeCount = tradeCount,
            ledgerCount = ledgerCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BrokerTabCountsUiState()
    )

    // Discrete Sliced StateFlow 3: Broker Trades & Order Book (period-scoped)
    @OptIn(ExperimentalCoroutinesApi::class)
    val tradesUiState: StateFlow<ImmutableList<InvestmentTradeEntity>> = rangeFlow
        .flatMapLatest { range ->
            if (range.mode == AccountDetailViewMode.ALL_TIME) {
                investmentRepository.observeTrades(accountId = brokerId)
            } else {
                investmentRepository.observeTradesBetween(
                    startTime = range.startTime,
                    endTime = range.endTime,
                    accountId = brokerId
                )
            }
        }
        .map { it.toImmutableList() }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = persistentListOf()
        )

    // Discrete Sliced StateFlow 4: Broker Cash Ledger Transactions (period-scoped)
    @OptIn(ExperimentalCoroutinesApi::class)
    val ledgerUiState: StateFlow<ImmutableList<JournalWithLegs>> = combine(
        rangeFlow,
        _ledgerLimit
    ) { range, limit ->
        LedgerQueryKey(
            range = range,
            effectiveLimit = if (range.mode == AccountDetailViewMode.ALL_TIME) limit else Int.MAX_VALUE
        )
    }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            transactionRepository.observeTransactionsForAccountInRange(
                accountId = brokerId,
                startTime = key.range.startTime,
                endTime = key.range.endTime,
                limit = key.effectiveLimit
            )
        }
        .map { it.toImmutableList() }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = persistentListOf()
        )

    val hasMoreLedger: StateFlow<Boolean> = combine(
        tabCountsState,
        _ledgerLimit,
        _viewMode
    ) { counts, limit, mode ->
        mode == AccountDetailViewMode.ALL_TIME && counts.ledgerCount > limit && limit < 5000
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = false
    )

    fun loadMoreLedger() {
        _ledgerLimit.value = (_ledgerLimit.value + 100).coerceAtMost(5000)
    }

    // Discrete Sliced StateFlow 5: Bank Accounts for Fund Transfer (Deposit/Withdrawal)
    val bankAccountsUiState: StateFlow<ImmutableList<AccountEntity>> =
        accountRepository.observeAllActiveAccounts()
            .map { accounts ->
                accounts.filter { it.type == AccountType.ASSET && (it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH) }
                    .toImmutableList()
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = persistentListOf()
            )

    fun transferFunds(
        bankAccountId: Long,
        amount: Double,
        isDeposit: Boolean,
        notes: String
    ): Boolean {
        if (!amount.isFinite() || amount <= 0.0) {
            _userMessage.trySend("Transfer amount must be greater than zero")
            return false
        }
        if (!transferGuard.tryAcquire()) {
            _userMessage.trySend("Another transfer is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                val fromAcc = if (isDeposit) bankAccountId else brokerId
                val toAcc = if (isDeposit) brokerId else bankAccountId
                val desc = if (isDeposit) "Deposit to Broker" else "Withdrawal from Broker"

                transactionRepository.recordTransfer(
                    amount = amount,
                    fromAccountId = fromAcc,
                    toAccountId = toAcc,
                    description = desc,
                    notes = notes
                )
                _userMessage.trySend(
                    if (isDeposit) "Funds deposited successfully" else "Funds withdrawn successfully"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Transfer failed")
            } finally {
                transferGuard.release()
            }
        }
        return true
    }

    companion object {
        private val BROKER_HOLDING_ASSET_TYPES = listOf(
            "EQUITY",
            "MUTUAL_FUND",
            "ETF",
            "FIXED_DEPOSIT",
            "BOND",
            "SGB",
            "CRYPTO"
        )

        fun Factory(
            brokerId: Long,
            accountRepository: AccountRepository,
            investmentRepository: InvestmentRepository,
            transactionRepository: TransactionRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                BrokerDetailViewModel(
                    brokerId = brokerId,
                    accountRepository = accountRepository,
                    investmentRepository = investmentRepository,
                    transactionRepository = transactionRepository
                )
            }
        }
    }
}
