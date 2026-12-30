package com.fidluc.moneymanager.feature.qalab

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.achievements.AchievementEvent
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import com.fidluc.moneymanager.domain.tax.UniversalCapitalGainsEngine
import com.fidluc.moneymanager.domain.tax.toFallbackProfile
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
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
import kotlinx.coroutines.flow.stateIn

@Immutable
data class CapitalEquityAccountItem(
    val account: AccountEntity,
    val balance: Double
)

@Immutable
data class CapitalTestLabUiState(
    val equityAccounts: ImmutableList<CapitalEquityAccountItem> = persistentListOf(),
    val totalEquityBalance: Double = 0.0,
    val equityJournals: ImmutableList<JournalWithLegs> = persistentListOf(),
    val capitalizedAssets: ImmutableList<AssetBookValueTuple> = persistentListOf(),
    val totalAssetPurchaseCost: Double = 0.0,
    val totalAssetNetBookValue: Double = 0.0,
    val stcgAmount: Double = 0.0,
    val ltcgAmount: Double = 0.0,
    val estimatedCapitalGainsTax: Double = 0.0,
    val accountNameMap: ImmutableMap<Long, String> = persistentMapOf(),
    val envelopeBalances: ImmutableList<EnvelopeBalanceTuple> = persistentListOf(),
    val isLoading: Boolean = true
)

/**
 * Debug-only ViewModel for the Capital & Equity Inspector Lab.
 * Delegates SQL seed/cleanup and simulated depreciation to [QaCapitalSeedHelper].
 */
class CapitalTestLabViewModel(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val assetRepository: AssetRepository,
    private val debtLoanRepository: DebtLoanRepository,
    private val investmentRepository: InvestmentRepository,
    private val envelopeRepository: EnvelopeRepository? = null,
    private val achievementEngine: AchievementEngine? = null,
    private val database: MoneyManagerDatabase? = null
) : ViewModel() {

    private val _statusMessage = Channel<String>(Channel.BUFFERED)
    val statusMessage: Flow<String> = _statusMessage.receiveAsFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val equityJournalsFlow = accountRepository.observeAllActiveAccounts()
        .map { accounts -> accounts.filter { it.type == AccountType.EQUITY }.map { it.id } }
        .distinctUntilChanged()
        .flatMapLatest { equityIds ->
            if (equityIds.isEmpty()) flowOf(emptyList())
            else transactionRepository.observeTransactionsForAccounts(equityIds, limit = 200)
        }

    val uiState: StateFlow<CapitalTestLabUiState> = combine(
        listOf(
            accountRepository.observeAllActiveAccounts(),
            accountRepository.observeAccountBalances(),
            equityJournalsFlow,
            assetRepository.observeAssetBookValues(),
            investmentRepository.observeTrades(),
            envelopeRepository?.observeEnvelopeBalances() ?: flowOf(emptyList())
        )
    ) { array ->
        @Suppress("UNCHECKED_CAST")
        val accounts = array[0] as List<AccountEntity>

        @Suppress("UNCHECKED_CAST")
        val balances = array[1] as List<AccountBalanceTuple>

        @Suppress("UNCHECKED_CAST")
        val journals = array[2] as List<JournalWithLegs>

        @Suppress("UNCHECKED_CAST")
        val assets = array[3] as List<AssetBookValueTuple>

        @Suppress("UNCHECKED_CAST")
        val trades = array[4] as List<InvestmentTradeEntity>

        @Suppress("UNCHECKED_CAST")
        val envelopes = array[5] as List<EnvelopeBalanceTuple>

        val balanceMap = HashMap<Long, Double>(balances.size)
        for (b in balances) balanceMap[b.accountId] = b.currentBalance

        val nameMap = HashMap<Long, String>(accounts.size)
        val equityAccounts = ArrayList<CapitalEquityAccountItem>()
        var totalEquity = 0.0
        for (acc in accounts) {
            nameMap[acc.id] = acc.name
            if (acc.type == AccountType.EQUITY) {
                val bal = balanceMap[acc.id] ?: 0.0
                equityAccounts.add(CapitalEquityAccountItem(acc, bal))
                totalEquity += bal
            }
        }

        val cgSummary = UniversalCapitalGainsEngine.computeCapitalGains(
            trades = trades,
            profile = TaxPolicyConfig().toFallbackProfile()
        )
        CapitalTestLabUiState(
            equityAccounts = equityAccounts.toImmutableList(),
            totalEquityBalance = totalEquity,
            equityJournals = journals.filter { !it.journal.isVoided }.toImmutableList(),
            capitalizedAssets = assets.toImmutableList(),
            totalAssetPurchaseCost = assets.sumOf { it.purchaseCost },
            totalAssetNetBookValue = assets.sumOf { it.netBookValue },
            stcgAmount = cgSummary.equityStcg,
            ltcgAmount = cgSummary.equityLtcg,
            estimatedCapitalGainsTax = cgSummary.totalCapitalGainsTax,
            accountNameMap = nameMap.toImmutableMap(),
            envelopeBalances = envelopes.toImmutableList(),
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CapitalTestLabUiState(isLoading = true)
    )

    fun seedSampleCapitalData() = runGuarded("Failed to seed QA Capital data") {
        QaCapitalSeedHelper.seedSampleCapitalData(
            accountRepository = accountRepository,
            assetRepository = assetRepository,
            debtLoanRepository = debtLoanRepository,
            investmentRepository = investmentRepository
        )
    }

    fun clearQaCapitalData() = runGuarded("Failed to clear QA Capital data") {
        QaCapitalSeedHelper.clearQaCapitalData(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            assetRepository = assetRepository,
            database = database
        )
    }

    fun simulateDepreciationRun() = runGuarded("Failed to simulate depreciation") {
        QaCapitalSeedHelper.simulateDepreciationRun(
            accountRepository = accountRepository,
            assetRepository = assetRepository,
            transactionRepository = transactionRepository
        )
    }

    fun simulateCelebration(badge: AchievementBadge) {
        if (achievementEngine != null) {
            achievementEngine.simulateTestCelebration(badge)
            _statusMessage.trySend("Triggered celebration modal for ${badge.title}")
        } else {
            _statusMessage.trySend("Achievement Engine not attached.")
        }
    }

    fun simulateCalibrateEnvelope(envelopeId: Long) = runGuarded("Failed to calibrate envelope") {
        val repo = envelopeRepository ?: return@runGuarded "Envelope Repository not available."
        repo.allocateFunds(
            envelopeId = envelopeId,
            amount = 1500.0,
            notes = "QA Envelope Calibration Allocation",
            enforcePoolLimit = false
        )
        val accounts = accountRepository.observeAllActiveAccounts().first()
        val cashAccount = accounts.find { it.subType == AccountSubType.CASH }
            ?: accounts.firstOrNull { it.type == AccountType.ASSET }
        val expenseCat = accounts.find { it.subType == AccountSubType.EXPENSE_CATEGORY }
        if (cashAccount != null && expenseCat != null) {
            transactionRepository.recordExpense(
                amount = 500.0,
                fromAccountId = cashAccount.id,
                categoryAccountId = expenseCat.id,
                description = "QA Envelope Test Expense",
                envelopeId = envelopeId
            )
        }
        achievementEngine?.emitEvent(AchievementEvent.EnvelopeUpdated)
        "Calibrated envelope with 1,500 allocation & 500 test expense."
    }

    private fun runGuarded(errorFallback: String, action: suspend () -> String) {
        runQaBusyAction(
            scope = viewModelScope,
            isBusy = _isBusy,
            emitStatus = { _statusMessage.trySend(it) },
            errorPrefix = errorFallback
        ) {
            _statusMessage.trySend(action())
        }
    }

    companion object {
        fun Factory(
            accountRepository: AccountRepository,
            transactionRepository: TransactionRepository,
            assetRepository: AssetRepository,
            debtLoanRepository: DebtLoanRepository,
            investmentRepository: InvestmentRepository,
            envelopeRepository: EnvelopeRepository? = null,
            achievementEngine: AchievementEngine? = null,
            database: MoneyManagerDatabase? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CapitalTestLabViewModel(
                    accountRepository = accountRepository,
                    transactionRepository = transactionRepository,
                    assetRepository = assetRepository,
                    debtLoanRepository = debtLoanRepository,
                    investmentRepository = investmentRepository,
                    envelopeRepository = envelopeRepository,
                    achievementEngine = achievementEngine,
                    database = database
                )
            }
        }
    }
}
