package com.fidluc.moneymanager.feature.qalab

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.feature.tax.engine.CapitalGainsTaxEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class CapitalEquityAccountItem(
    val account: AccountEntity,
    val balance: Double
)

@Immutable
data class CapitalTestLabUiState(
    val equityAccounts: List<CapitalEquityAccountItem> = emptyList(),
    val totalEquityBalance: Double = 0.0,
    val equityJournals: List<JournalWithLegs> = emptyList(),
    val capitalizedAssets: List<AssetBookValueTuple> = emptyList(),
    val totalAssetPurchaseCost: Double = 0.0,
    val totalAssetNetBookValue: Double = 0.0,
    val stcgAmount: Double = 0.0,
    val ltcgAmount: Double = 0.0,
    val estimatedCapitalGainsTax: Double = 0.0,
    val accountNameMap: Map<Long, String> = emptyMap(),
    val envelopeBalances: List<EnvelopeBalanceTuple> = emptyList(),
    val isLoading: Boolean = true
)

/**
 * ViewModel for the Developer & QA Capital & Equity Inspector Lab.
 * Aggregates AccountType.EQUITY accounts, Opening Balances Equity journal entries,
 * Capitalized Physical Assets, and Capital Gains (STCG / LTCG) in one view.
 */
class CapitalTestLabViewModel(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val assetRepository: AssetRepository,
    private val debtLoanRepository: DebtLoanRepository,
    private val investmentRepository: InvestmentRepository,
    private val envelopeRepository: EnvelopeRepository? = null,
    private val achievementEngine: AchievementEngine? = null
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        if (!BuildConfig.DEBUG) {
            throw SecurityException("QA Capital Lab is disabled in release builds")
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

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
            envelopeRepository?.observeEnvelopeBalances() ?: flowOf(
                emptyList()
            )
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
        val trades =
            array[4] as List<com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity>

        @Suppress("UNCHECKED_CAST")
        val envelopes = array[5] as List<EnvelopeBalanceTuple>

        val balanceMap = HashMap<Long, Double>(balances.size)
        for (b: AccountBalanceTuple in balances) {
            balanceMap[b.accountId] = b.currentBalance
        }

        val nameMap = HashMap<Long, String>(accounts.size)
        val equityAccounts = ArrayList<CapitalEquityAccountItem>()
        val equityIds = HashSet<Long>()
        var totalEquity = 0.0

        for (acc in accounts) {
            nameMap[acc.id] = acc.name
            if (acc.type == AccountType.EQUITY) {
                val bal = balanceMap[acc.id] ?: 0.0
                equityAccounts.add(CapitalEquityAccountItem(acc, bal))
                equityIds.add(acc.id)
                totalEquity += bal
            }
        }

        val equityJournals = journals.filter { !it.journal.isVoided }

        var totalPurchase = 0.0
        var totalNbv = 0.0
        for (asset in assets) {
            totalPurchase += asset.purchaseCost
            totalNbv += asset.netBookValue
        }

        val cgSummary = CapitalGainsTaxEngine.computeCapitalGains(trades)

        CapitalTestLabUiState(
            equityAccounts = equityAccounts,
            totalEquityBalance = totalEquity,
            equityJournals = equityJournals,
            capitalizedAssets = assets,
            totalAssetPurchaseCost = totalPurchase,
            totalAssetNetBookValue = totalNbv,
            stcgAmount = cgSummary.equityStcg,
            ltcgAmount = cgSummary.equityLtcg,
            estimatedCapitalGainsTax = cgSummary.totalCapitalGainsTax,
            accountNameMap = nameMap,
            envelopeBalances = envelopes,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CapitalTestLabUiState(isLoading = true)
    )

    fun seedSampleCapitalData() {
        viewModelScope.launch {
            try {
                // 1. Sample Pre-existing Capitalized Asset
                assetRepository.capitalizeAssetWithFinancing(
                    assetName = "QA Sample Laptop",
                    category = AssetCategory.ELECTRONICS,
                    purchaseDate = System.currentTimeMillis() - (90L * 86400000L),
                    purchaseCost = 120000.0,
                    usefulLifeMonths = 36,
                    depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
                    notes = "QA Capital Test Seed",
                    isOpeningBalance = true
                )

                // 2. Sample Pre-existing Bank Loan (Original 1,00,000, Remaining 65,000)
                debtLoanRepository.createLoanWithLedgerEntry(
                    counterpartyName = "QA Capital Bank",
                    debtType = DebtType.FORMAL_LOAN,
                    amount = 100000.0,
                    bankAccountId = 0L,
                    interestRate = 9.5,
                    tenureMonths = 24,
                    paymentDueDay = 5,
                    notes = "QA Capital Test Seed",
                    isOpeningBalance = true,
                    openingRemainingAmount = 65000.0
                )

                // 3. Sample Pre-existing Stock Holding
                val accounts = accountRepository.observeAllActiveAccounts().first()
                val brokerId = accounts.firstOrNull {
                    it.type == AccountType.ASSET &&
                            it.subType == AccountSubType.BROKERAGE &&
                            !it.isInternalSecurityAccount()
                }?.id ?: accountRepository.createAccount(
                    name = "QA Demat Vault",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )

                investmentRepository.buySecurityFromBrokerageWallet(
                    brokerageAccountId = brokerId,
                    symbol = "QAINFY",
                    name = "QA Equity Sample",
                    assetType = "EQUITY",
                    intentTag = IntentTag.LONG_TERM,
                    quantity = 10.0,
                    buyPrice = 1400.0,
                    currentPrice = 1650.0,
                    isOpeningBalance = true,
                    notes = "QA Capital Test Seed"
                )

                _statusMessage.value = "Seeded QA Capital sample records (Asset, Loan & Holding)."
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Failed to seed QA Capital data"
            }
        }
    }

    fun clearQaCapitalData() {
        viewModelScope.launch {
            try {
                // 1. Delete QA sample assets
                val assets = assetRepository.observeActiveAssets().first()
                assets.filter { it.assetName.startsWith("QA ", ignoreCase = true) }
                    .forEach { assetRepository.deleteAsset(it) }

                // 2. Delete QA sample Opening Balance journals
                val journals = transactionRepository.observeRecentTransactions(limit = 500).first()
                for (j in journals) {
                    val matchesQa = j.journal.description.contains("QA ", ignoreCase = true) ||
                            j.legs.any { leg ->
                                leg.notes.contains(
                                    "QA Capital",
                                    ignoreCase = true
                                )
                            }
                    if (matchesQa) {
                        transactionRepository.deleteTransaction(j.journal.id)
                    }
                }

                _statusMessage.value = "Cleared QA Capital sample records."
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Failed to clear QA Capital data"
            }
        }
    }

    /**
     * QA Simulation: Trigger immediate milestone celebration modal on demand.
     */
    fun simulateCelebration(badge: AchievementBadge) {
        if (achievementEngine != null) {
            achievementEngine.simulateTestCelebration(badge)
            _statusMessage.value = "Triggered celebration modal for ${badge.title}"
        } else {
            _statusMessage.value = "Achievement Engine not attached."
        }
    }

    /**
     * QA Simulation: Calibrate an envelope by allocating test funds and posting a test expense.
     * Demonstrates that ENVELOPE_MASTER only unlocks when an envelope is genuinely calibrated.
     */
    fun simulateCalibrateEnvelope(envelopeId: Long) {
        viewModelScope.launch {
            try {
                if (envelopeRepository == null) {
                    _statusMessage.value = "Envelope Repository not available."
                    return@launch
                }
                envelopeRepository.allocateFunds(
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

                achievementEngine?.emitEvent(
                    com.fidluc.moneymanager.core.achievements.AchievementEvent.EnvelopeUpdated
                )
                _statusMessage.value =
                    "Calibrated envelope with 1,500 allocation & 500 test expense."
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Failed to calibrate envelope"
            }
        }
    }

    /**
     * QA Simulation: Force run straight-line depreciation amortization on active QA assets.
     */
    fun simulateDepreciationRun() {
        viewModelScope.launch {
            try {
                val assets = assetRepository.observeActiveAssets().first()
                val qaAssets = assets.filter { it.assetName.startsWith("QA ", ignoreCase = true) }
                if (qaAssets.isEmpty()) {
                    _statusMessage.value = "No QA assets found. Please seed QA Capital first."
                    return@launch
                }

                val existingExpense = accountRepository.getAccountByName("Depreciation Expense")
                val expenseAccountId = existingExpense?.id ?: accountRepository.createAccount(
                    name = "Depreciation Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )

                var postedCount = 0
                for (asset in qaAssets) {
                    val monthlyDeprec = if (asset.usefulLifeMonths > 0) {
                        (asset.purchaseCost - asset.salvageValue) / asset.usefulLifeMonths
                    } else 1000.0

                    if (monthlyDeprec > 0.0) {
                        transactionRepository.recordExpense(
                            amount = monthlyDeprec,
                            fromAccountId = asset.accountId,
                            categoryAccountId = expenseAccountId,
                            description = "QA Simulated Depreciation: ${asset.assetName}",
                            timestamp = System.currentTimeMillis()
                        )
                        postedCount++
                    }
                }
                _statusMessage.value = "Simulated depreciation posted for $postedCount QA asset(s)."
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Failed to simulate depreciation"
            }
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
            achievementEngine: AchievementEngine? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CapitalTestLabViewModel(
                    accountRepository = accountRepository,
                    transactionRepository = transactionRepository,
                    assetRepository = assetRepository,
                    debtLoanRepository = debtLoanRepository,
                    investmentRepository = investmentRepository,
                    envelopeRepository = envelopeRepository,
                    achievementEngine = achievementEngine
                )
            }
        }
    }
}
