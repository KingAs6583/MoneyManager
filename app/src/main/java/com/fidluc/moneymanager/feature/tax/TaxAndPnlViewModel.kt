package com.fidluc.moneymanager.feature.tax

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.feature.tax.engine.AdvanceTaxEngine
import com.fidluc.moneymanager.feature.tax.engine.CapitalGainsTaxEngine
import com.fidluc.moneymanager.feature.tax.engine.IndiaNewRegimeEngine
import com.fidluc.moneymanager.feature.tax.engine.IndiaOldRegimeEngine
import com.fidluc.moneymanager.feature.tax.engine.RegimeComparison
import com.fidluc.moneymanager.feature.tax.engine.TaxDeductions
import com.fidluc.moneymanager.feature.tax.engine.TaxHarvestingEngine
import com.fidluc.moneymanager.feature.tax.engine.TaxPolicyConfig
import com.fidluc.moneymanager.feature.tax.engine.TaxProfileModel
import com.fidluc.moneymanager.feature.tax.engine.TaxRegime
import com.fidluc.moneymanager.feature.tax.engine.UniversalAdvanceTaxEngine
import com.fidluc.moneymanager.feature.tax.engine.UniversalCapitalGainsEngine
import com.fidluc.moneymanager.feature.tax.engine.UniversalTaxAssessment
import com.fidluc.moneymanager.feature.tax.engine.UniversalTaxEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class TaxAndPnlViewModel(
    private val transactionRepository: TransactionRepository,
    val accountRepository: AccountRepository,
    private val investmentRepository: InvestmentRepository,
    val assetRepository: AssetRepository,
    val appSettingsDataStore: AppSettingsDataStore,
    val taxTemplateRepository: TaxTemplateRepository
) : ViewModel() {

    private val _fiscalYearOffset = MutableStateFlow(0)
    private val _selectedRegime = MutableStateFlow(TaxRegime.NEW)
    private val _userDeductions = MutableStateFlow<TaxDeductions?>(null)

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    data class FyBoundary(
        val startTime: Long,
        val endTime: Long,
        val label: String,
        val periodDescription: String,
        val fyContext: FiscalYearContext
    )

    private val fyBoundaryFlow = combine(
        _fiscalYearOffset,
        taxTemplateRepository.activeProfileFlow
    ) { offset, profile ->
        val startMonth = FiscalYearStartMonth.fromMonthNumber(profile.fiscalYearStartMonth)
        val fyContext = FiscalYearContext(startMonth = startMonth)
        val cal = Calendar.getInstance()
        if (offset != 0) {
            cal.add(Calendar.YEAR, offset)
        }
        val targetTimestamp = cal.timeInMillis
        val (start, end) = fyContext.getFiscalYearRange(targetTimestamp)
        val label = fyContext.getFiscalYearLabel(targetTimestamp)
        val periodDesc = fyContext.getFiscalYearPeriodDescription(targetTimestamp)
        FyBoundary(start, end, label, periodDesc, fyContext)
    }

    // --- Core Aggregated Streams for the Active Fiscal Year ---

    private val activeFyTradesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        investmentRepository.observeTradesBetween(boundary.startTime, boundary.endTime)
    }

    private val activeFyTransactionsFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeTransactionsForDateRange(boundary.startTime, boundary.endTime)
    }

    private val activeFyIncomeCategoriesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeCategoryIncomeBetween(boundary.startTime, boundary.endTime)
    }

    private val activeFySpendingCategoriesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeCategorySpendingBetween(boundary.startTime, boundary.endTime)
    }

    // --- Sliced Tab & Card StateFlows (Option B Architecture) ---

    val activeTaxProfile: StateFlow<TaxProfileModel> =
        taxTemplateRepository.activeProfileFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = TaxProfileModel(
                id = "in_new_2024",
                displayName = "India - New Regime (Sec 115BAC)",
                countryCode = "IN",
                currencyCode = "INR",
                isCustom = false,
                isDefault = true,
                fiscalYearStartMonth = 4,
                standardDeduction = 75000.0,
                brackets = emptyList(),
                zeroTaxRebateLimit = 700000.0,
                cessOrSurtaxPct = 4.0,
                equityHoldingPeriodDays = 365,
                otherAssetHoldingPeriodDays = 730,
                stcgRate = 0.20,
                ltcgRate = 0.125,
                ltcgAnnualExemption = 125000.0,
                advanceTaxThreshold = 10000.0,
                advanceTaxSchedule = emptyList(),
                defaultIndirectTaxRate = 18.0,
                defaultIndirectTaxMode = "EXCLUSIVE",
                indirectTaxName = "GST",
                defaultWithholdingRate = 10.0,
                withholdingTaxName = "TDS"
            )
        )

    val allTaxTemplates: StateFlow<List<TaxTemplateEntity>> =
        taxTemplateRepository.observeAllTemplates().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val taxPolicyConfig: StateFlow<TaxPolicyConfig> =
        appSettingsDataStore.taxPolicyConfigFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = TaxPolicyConfig()
        )

    val capitalGainsUiState: StateFlow<CapitalGainsUiState> = combine(
        activeFyTradesFlow,
        activeTaxProfile,
        taxPolicyConfig
    ) { trades, profile, config ->
        val summary = if (profile.id.startsWith("in_")) {
            CapitalGainsTaxEngine.computeCapitalGains(trades, config = config)
        } else {
            UniversalCapitalGainsEngine.computeCapitalGains(trades, profile = profile)
        }
        val closedCount = trades.count { it.tradeStatus.name == "CLOSED" }
        CapitalGainsUiState(
            summary = summary,
            totalClosedTradesCount = closedCount,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CapitalGainsUiState(isLoading = true)
    )

    val taxHarvestingUiState: StateFlow<TaxHarvestingUiState> = combine(
        investmentRepository.observeAllPositions(),
        activeFyTradesFlow,
        taxPolicyConfig
    ) { positions, trades, config ->
        val cgSummary = CapitalGainsTaxEngine.computeCapitalGains(trades, config = config)
        val harvestingSummary = TaxHarvestingEngine.computeHarvestingOpportunities(
            positions = positions,
            realizedCgSummary = cgSummary,
            config = config
        )
        TaxHarvestingUiState(summary = harvestingSummary, isLoading = false)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TaxHarvestingUiState(isLoading = true)
    )

    val assetAccountsFlow = accountRepository.observeAccountsByType(AccountType.ASSET)

    val bankAccountsFlow: StateFlow<List<AccountEntity>> = assetAccountsFlow
        .map { accounts ->
            accounts.filter { it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH }
                .ifEmpty { accounts }
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val categoryBreakdownUiState: StateFlow<TaxCategoryBreakdownUiState> = combine(
        activeFyIncomeCategoriesFlow,
        activeFySpendingCategoriesFlow
    ) { income, spending ->
        TaxCategoryBreakdownUiState(
            incomeCategories = income,
            expenseCategories = spending,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TaxCategoryBreakdownUiState(isLoading = true)
    )

    val regimeComparisonUiState: StateFlow<RegimeComparisonUiState> = combine(
        combine(activeFyIncomeCategoriesFlow, activeFySpendingCategoriesFlow, ::Pair),
        combine(activeFyTradesFlow, activeFyTransactionsFlow, ::Pair),
        combine(assetAccountsFlow, taxPolicyConfig, ::Pair),
        _selectedRegime,
        _userDeductions
    ) { (incomeCats, spendingCats), (trades, txs), (assetAccounts, config), chosenRegime, customDeductions ->
        val grossIncome = incomeCats.sumOf { it.totalAmount }
        val cgSummary = CapitalGainsTaxEngine.computeCapitalGains(trades, config = config)

        // Detect prepaid taxes (TDS + Advance Tax) from transactions using hybrid account heads
        val (tdsWithheld, advanceTaxPaid) = extractPrepaidTaxes(txs, assetAccounts)
        val totalPrepaid = tdsWithheld + advanceTaxPaid

        // Detect or apply Chapter VI-A deductions
        val deductions = customDeductions ?: extractAutoDeductions(spendingCats, incomeCats)

        val newRegimeResult = IndiaNewRegimeEngine.calculateTax(
            grossOperatingIncome = grossIncome,
            businessTradingGains = cgSummary.tradingBusinessGains,
            capitalGainsSummary = cgSummary,
            prepaidTaxes = totalPrepaid,
            config = config
        )

        val oldRegimeResult = IndiaOldRegimeEngine.calculateTax(
            grossOperatingIncome = grossIncome,
            businessTradingGains = cgSummary.tradingBusinessGains,
            deductions = deductions,
            capitalGainsSummary = cgSummary,
            prepaidTaxes = totalPrepaid,
            config = config
        )

        val recommended =
            if (newRegimeResult.totalTaxLiability <= oldRegimeResult.totalTaxLiability) {
                TaxRegime.NEW
            } else {
                TaxRegime.OLD
            }

        val taxSavings = FinancialMathUtils.roundTo(
            kotlin.math.abs(newRegimeResult.totalTaxLiability - oldRegimeResult.totalTaxLiability),
            2
        )

        val comparison = RegimeComparison(
            newRegime = newRegimeResult,
            oldRegime = oldRegimeResult,
            recommendedRegime = recommended,
            taxSavings = taxSavings
        )

        RegimeComparisonUiState(
            selectedRegime = chosenRegime,
            comparison = comparison,
            deductions = deductions,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = RegimeComparisonUiState(isLoading = true)
    )

    val pnlSummaryUiState: StateFlow<PnlSummaryUiState> = combine(
        fyBoundaryFlow,
        activeFyIncomeCategoriesFlow,
        activeFySpendingCategoriesFlow,
        activeFyTransactionsFlow,
        regimeComparisonUiState
    ) { boundary, incomeCats, spendingCats, txs, regimeState ->
        val grossIncome = incomeCats.sumOf { it.totalAmount }
        val operatingExpenses = spendingCats.sumOf { it.totalAmount }

        // Extract depreciation cost (journals with SourceType.DEPRECIATION)
        val depreciation = txs
            .filter { it.journal.sourceType == SourceType.DEPRECIATION }
            .sumOf { j -> j.legs.filter { it.entryType.name == "DEBIT" }.sumOf { it.amount } }

        val pbt = FinancialMathUtils.roundTo(grossIncome - operatingExpenses - depreciation, 2)

        val taxProvision = when (regimeState.selectedRegime) {
            TaxRegime.NEW -> regimeState.comparison?.newRegime?.totalTaxLiability ?: 0.0
            TaxRegime.OLD -> regimeState.comparison?.oldRegime?.totalTaxLiability ?: 0.0
        }

        val pat = FinancialMathUtils.roundTo(pbt - taxProvision, 2)
        val savingsRate =
            if (grossIncome > 0.0) ((pat / grossIncome) * 100.0).coerceIn(-100.0, 100.0) else 0.0

        PnlSummaryUiState(
            fiscalYearLabel = boundary.label,
            periodDescription = boundary.periodDescription,
            grossIncome = FinancialMathUtils.roundTo(grossIncome, 2),
            operatingExpenses = FinancialMathUtils.roundTo(operatingExpenses, 2),
            depreciationCost = FinancialMathUtils.roundTo(depreciation, 2),
            profitBeforeTax = pbt,
            taxProvision = FinancialMathUtils.roundTo(taxProvision, 2),
            profitAfterTax = pat,
            savingsRate = FinancialMathUtils.roundTo(savingsRate, 2),
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PnlSummaryUiState(isLoading = true)
    )

    val advanceTaxUiState: StateFlow<AdvanceTaxUiState> = combine(
        combine(fyBoundaryFlow, activeFyTransactionsFlow, ::Pair),
        combine(assetAccountsFlow, regimeComparisonUiState, ::Pair),
        combine(activeTaxProfile, taxPolicyConfig, ::Pair)
    ) { (boundary, txs), (assetAccounts, regimeState), (profile, config) ->
        val chosenAssessment = when (regimeState.selectedRegime) {
            TaxRegime.NEW -> regimeState.comparison?.newRegime
            TaxRegime.OLD -> regimeState.comparison?.oldRegime
        }

        val (tdsWithheld, advanceTaxPaid) = extractPrepaidTaxes(txs, assetAccounts)
        val liability = chosenAssessment?.totalTaxLiability ?: 0.0

        val milestones = if (profile.id.startsWith("in_")) {
            AdvanceTaxEngine.evaluateMilestones(
                totalTaxLiability = liability,
                tdsWithheld = tdsWithheld,
                advanceTaxPaid = advanceTaxPaid,
                currentTimestamp = System.currentTimeMillis(),
                fyContext = boundary.fyContext,
                config = config
            )
        } else {
            UniversalAdvanceTaxEngine.computeMilestones(
                netEstimatedTaxLiability = (liability - tdsWithheld).coerceAtLeast(0.0),
                cumulativeAdvanceTaxPaidSoFar = advanceTaxPaid,
                fiscalYearStartMillis = boundary.startTime,
                profile = profile
            )
        }

        val nextDue = milestones.firstOrNull { !it.isFulfilled }
        val daysUntil =
            if (nextDue != null && !nextDue.isPastDue && nextDue.dueDateTimestamp > 0L) {
                val diff = nextDue.dueDateTimestamp - System.currentTimeMillis()
                TimeUnit.MILLISECONDS.toDays(diff.coerceAtLeast(0L)).toInt()
            } else {
                0
            }

        val netPayableOrRefund =
            chosenAssessment?.netTaxPayableOrRefund ?: (liability - tdsWithheld - advanceTaxPaid)

        AdvanceTaxUiState(
            milestones = milestones,
            totalTaxLiability = liability,
            tdsWithheld = tdsWithheld,
            advanceTaxPaid = advanceTaxPaid,
            netTaxPayableOrRefund = netPayableOrRefund,
            nextDueMilestone = nextDue,
            daysUntilNextDue = daysUntil,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AdvanceTaxUiState(isLoading = true)
    )

    val universalTaxAssessmentUiState: StateFlow<UniversalTaxAssessment?> = combine(
        combine(activeFyIncomeCategoriesFlow, activeFySpendingCategoriesFlow, ::Pair),
        combine(capitalGainsUiState, activeFyTransactionsFlow, ::Pair),
        combine(assetAccountsFlow, activeTaxProfile, ::Pair)
    ) { (incomeCats, spendingCats), (cgState, txs), (assetAccounts, profile) ->
        val grossOperating = incomeCats.sumOf { it.totalAmount }
        val operatingExpenses = spendingCats.sumOf { it.totalAmount }
        val (tdsWithheld, advanceTaxPaid) = extractPrepaidTaxes(txs, assetAccounts)
        val totalPrepaid = tdsWithheld + advanceTaxPaid
        UniversalTaxEngine.calculateTax(
            grossIncome = grossOperating,
            allowableDeductions = operatingExpenses,
            capitalGainsTax = cgState.summary.totalCapitalGainsTax,
            prepaidCredits = totalPrepaid,
            profile = profile
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null
    )

    // --- Interactive User Actions ---

    fun onPreviousFiscalYear() {
        _fiscalYearOffset.update { it - 1 }
    }

    fun onNextFiscalYear() {
        _fiscalYearOffset.update { it + 1 }
    }

    fun selectRegime(regime: TaxRegime) {
        _selectedRegime.value = regime
    }

    fun onSelectTaxProfile(id: String) {
        viewModelScope.launch {
            taxTemplateRepository.setActiveTemplateId(id)
            _userMessage.value = "Active tax profile updated"
        }
    }

    fun updateDeductions(deductions: TaxDeductions) {
        _userDeductions.value = deductions
        _userMessage.value = "Tax deductions updated successfully."
    }

    fun resetDeductionsToAuto() {
        _userDeductions.value = null
        _userMessage.value = "Deductions reset to auto-calculated ledger totals."
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    fun recordAdvanceTaxPayment(
        amount: Double,
        bankAccountId: Long,
        challanRef: String = "",
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            try {
                val advanceTaxAccount = accountRepository.getOrCreateAdvanceTaxAccount()
                transactionRepository.recordAdvanceTaxPayment(
                    amount = amount,
                    bankAccountId = bankAccountId,
                    advanceTaxAccountId = advanceTaxAccount.id,
                    challanRef = challanRef,
                    timestamp = timestamp
                )
                _userMessage.value =
                    "Advance Tax payment of ${FinancialMathUtils.formatCurrency(amount)} recorded successfully."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record Advance Tax payment"
            }
        }
    }

    fun updateTaxPolicyConfig(config: TaxPolicyConfig) {
        viewModelScope.launch {
            appSettingsDataStore.setTaxPolicyConfig(config)
            _userMessage.value = "Tax policy limits updated successfully."
        }
    }

    fun resetTaxPolicyConfigToDefaults() {
        viewModelScope.launch {
            appSettingsDataStore.resetTaxPolicyConfigToDefaults()
            _userMessage.value = "Tax policy reset to statutory defaults."
        }
    }

    // --- Private Helper Math & Data Extraction ---

    private fun extractPrepaidTaxes(
        txs: List<JournalWithLegs>,
        accounts: List<AccountEntity> = emptyList()
    ): Pair<Double, Double> {
        val tdsAccountIds = accounts
            .filter {
                it.id == 9L || (it.type == AccountType.ASSET && (
                        it.name.contains("TDS", ignoreCase = true) ||
                                it.name.contains("Withholding", ignoreCase = true) ||
                                it.name.contains("Tax Deducted", ignoreCase = true) ||
                                it.name.contains("Tax Credit", ignoreCase = true)
                        ))
            }
            .map { it.id }.toSet()

        val advanceTaxAccountIds = accounts
            .filter {
                it.id == 8L || (it.type == AccountType.ASSET && (
                        it.name.contains("Advance Tax", ignoreCase = true) ||
                                it.name.contains("Estimated Tax", ignoreCase = true) ||
                                it.name.contains("Challan 280", ignoreCase = true)
                        ))
            }
            .map { it.id }.toSet()

        var tds = 0.0
        var advanceTax = 0.0

        for (item in txs) {
            // Tier 1: Check if this journal explicitly debits a formal tax asset account head (by fixed ID or account set)
            var matchedFormalTds = false
            var matchedFormalAdvanceTax = false

            for (leg in item.legs) {
                if (leg.entryType == EntryType.DEBIT) {
                    if (leg.accountId == 9L || leg.accountId in tdsAccountIds) {
                        tds += leg.amount
                        matchedFormalTds = true
                    }
                    if (leg.accountId == 8L || leg.accountId in advanceTaxAccountIds) {
                        advanceTax += leg.amount
                        matchedFormalAdvanceTax = true
                    }
                }
            }

            // Tier 2: Keyword fallback ONLY IF no formal tax account was matched in this journal
            if (!matchedFormalTds && !matchedFormalAdvanceTax) {
                val desc = item.journal.description.lowercase()
                // Strict isolation: Ignore GST & GSTR payments (indirect business tax)
                if (!desc.contains("gst") && !desc.contains("gstr")) {
                    for (leg in item.legs) {
                        // Only inspect debit legs to avoid duplicate counting on credit legs
                        if (leg.entryType == EntryType.DEBIT) {
                            val notes = leg.notes.lowercase()
                            if (desc.contains("tds") || notes.contains("tds") || notes.contains("tax deducted") || desc.contains(
                                    "withholding"
                                ) || notes.contains("withholding")
                            ) {
                                tds += leg.amount
                                break
                            } else if (desc.contains("advance tax") || notes.contains("advance tax") || desc.contains(
                                    "estimated tax"
                                ) || notes.contains("estimated tax") || desc.contains("challan 280")
                            ) {
                                advanceTax += leg.amount
                                break
                            }
                        }
                    }
                }
            }
        }

        return Pair(FinancialMathUtils.roundTo(tds, 2), FinancialMathUtils.roundTo(advanceTax, 2))
    }

    private fun extractAutoDeductions(
        spendingCats: List<CategorySpendingTuple>,
        incomeCats: List<CategorySpendingTuple>
    ): TaxDeductions {
        var sec80C = 0.0
        var sec80D = 0.0
        var sec80CCD = 0.0
        var sec24b = 0.0
        var sec80TTA = 0.0

        for (cat in spendingCats) {
            val name = cat.categoryName.lowercase()
            when {
                name.contains("80c") || name.contains("ppf") || name.contains("epf") ||
                        name.contains("elss") || name.contains("lic") || name.contains("life insurance") ||
                        name.contains("provident fund") -> {
                    sec80C += cat.totalAmount
                }

                name.contains("80d") || name.contains("health insurance") ||
                        name.contains("medical insurance") || name.contains("mediclaim") -> {
                    sec80D += cat.totalAmount
                }

                name.contains("nps") || name.contains("national pension") || name.contains("80ccd") -> {
                    sec80CCD += cat.totalAmount
                }

                name.contains("home loan interest") || name.contains("housing loan interest") ||
                        name.contains("sec 24") || name.contains("section 24") -> {
                    sec24b += cat.totalAmount
                }
            }
        }

        for (cat in incomeCats) {
            val name = cat.categoryName.lowercase()
            if (name.contains("savings interest") || name.contains("bank interest") || name.contains(
                    "80tta"
                )
            ) {
                sec80TTA += cat.totalAmount
            }
        }

        return TaxDeductions(
            section80C = FinancialMathUtils.roundTo(sec80C, 2),
            section80D = FinancialMathUtils.roundTo(sec80D, 2),
            section80CCD1B = FinancialMathUtils.roundTo(sec80CCD, 2),
            section24b = FinancialMathUtils.roundTo(sec24b, 2),
            section80TTA = FinancialMathUtils.roundTo(sec80TTA, 2)
        )
    }

    class Factory(
        private val transactionRepository: TransactionRepository,
        private val accountRepository: AccountRepository,
        private val investmentRepository: InvestmentRepository,
        private val assetRepository: AssetRepository,
        private val appSettingsDataStore: AppSettingsDataStore,
        private val taxTemplateRepository: TaxTemplateRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TaxAndPnlViewModel(
                transactionRepository,
                accountRepository,
                investmentRepository,
                assetRepository,
                appSettingsDataStore,
                taxTemplateRepository
            ) as T
        }
    }
}
