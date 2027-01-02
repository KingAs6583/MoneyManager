package com.fidluc.moneymanager.feature.investments.brokers

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    // Discrete Sliced StateFlow 2: Aggregated Demat Holdings
    val holdingsUiState: StateFlow<List<AggregatedHolding>> =
        investmentRepository.observeAggregatedHoldings(
            brokerAccountId = brokerId,
            assetTypes = listOf(
                "EQUITY",
                "MUTUAL_FUND",
                "ETF",
                "FIXED_DEPOSIT",
                "BOND",
                "SGB",
                "CRYPTO"
            )
        )
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )

    // Discrete Sliced StateFlow 3: Broker Trades & Order Book
    val tradesUiState: StateFlow<List<InvestmentTradeEntity>> =
        investmentRepository.observeTrades(accountId = brokerId)
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )

    // Discrete Sliced StateFlow 4: Broker Cash Ledger Transactions
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val ledgerUiState: StateFlow<List<JournalWithLegs>> = _ledgerLimit
        .flatMapLatest { limit ->
            transactionRepository.observeTransactionsForAccount(accountId = brokerId, limit = limit)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val hasMoreLedger: StateFlow<Boolean> = combine(ledgerUiState, _ledgerLimit) { list, limit ->
        list.size >= limit && limit < 5000
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = false
    )

    fun loadMoreLedger() {
        _ledgerLimit.value = (_ledgerLimit.value + 100).coerceAtMost(5000)
    }

    // Discrete Sliced StateFlow 5: Bank Accounts for Fund Transfer (Deposit/Withdrawal)
    val bankAccountsUiState: StateFlow<List<AccountEntity>> =
        accountRepository.observeAllActiveAccounts()
            .map { accounts ->
                accounts.filter { it.type == AccountType.ASSET && (it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH) }
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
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
