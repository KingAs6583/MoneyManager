package com.fidluc.moneymanager.feature.tax

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import com.fidluc.moneymanager.feature.tax.engine.CapitalGainsSummary
import com.fidluc.moneymanager.feature.tax.engine.RegimeComparison
import com.fidluc.moneymanager.feature.tax.engine.TaxBracketModel
import com.fidluc.moneymanager.feature.tax.engine.TaxDeductions
import com.fidluc.moneymanager.feature.tax.engine.TaxHarvestingEngine
import com.fidluc.moneymanager.feature.tax.engine.TaxPolicyConfig
import com.fidluc.moneymanager.feature.tax.engine.TaxProfileModel
import com.fidluc.moneymanager.feature.tax.engine.TaxProfileParser
import com.fidluc.moneymanager.feature.tax.engine.TaxRegime
import com.fidluc.moneymanager.feature.tax.engine.UniversalAdvanceTaxEngine
import com.fidluc.moneymanager.feature.tax.engine.UniversalCapitalGainsEngine
import com.fidluc.moneymanager.feature.tax.engine.UniversalTaxAssessment
import com.fidluc.moneymanager.feature.tax.engine.UniversalTaxEngine
import com.fidluc.moneymanager.feature.tax.engine.toTaxAssessmentResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

private val TDS_KEYWORD_REGEX =
    Regex("\\btds\\b|tax deducted|withholding", RegexOption.IGNORE_CASE)
private val ADVANCE_TAX_KEYWORD_REGEX =
    Regex("advance tax|estimated tax|challan 280", RegexOption.IGNORE_CASE)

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
    private val _comparisonProfileId = MutableStateFlow<String?>(null)
    val comparisonProfileId: StateFlow<String?> = _comparisonProfileId.asStateFlow()
    private val _userDeductions = MutableStateFlow<TaxDeductions?>(null)

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage = _userMessage.receiveAsFlow()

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
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    val fiscalYearLabel: StateFlow<String> = fyBoundaryFlow
        .map { it.label }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ""
        )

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

    val sharedCapitalGainsSummaryFlow: StateFlow<CapitalGainsSummary> = combine(
        activeFyTradesFlow,
        activeTaxProfile
    ) { trades, profile ->
        UniversalCapitalGainsEngine.computeCapitalGains(trades, profile = profile)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CapitalGainsSummary()
    )

    val capitalGainsUiState: StateFlow<CapitalGainsUiState> = combine(
        sharedCapitalGainsSummaryFlow,
        activeFyTradesFlow
    ) { summary, trades ->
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
        sharedCapitalGainsSummaryFlow,
        taxPolicyConfig,
        activeTaxProfile
    ) { positions, cgSummary, config, profile ->
        val harvestingSummary = TaxHarvestingEngine.computeHarvestingOpportunities(
            positions = positions,
            realizedCgSummary = cgSummary,
            config = config,
            profile = profile
        )
        TaxHarvestingUiState(summary = harvestingSummary, isLoading = false)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TaxHarvestingUiState(isLoading = true)
    )

    val assetAccountsFlow = accountRepository.observeAccountsByType(AccountType.ASSET)

    private val sharedPrepaidTaxesFlow: StateFlow<Pair<Double, Double>> = combine(
        activeFyTransactionsFlow,
        assetAccountsFlow
    ) { txs, assetAccounts ->
        extractPrepaidTaxes(txs, assetAccounts)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = 0.0 to 0.0
    )

    val bankAccountsFlow: StateFlow<List<AccountEntity>> = assetAccountsFlow
        .map { accounts ->
            accounts.filter { account ->
                when (account.subType) {
                    AccountSubType.BANK, AccountSubType.CASH -> true
                    else -> false
                }
            }.ifEmpty { accounts }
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
        combine(sharedCapitalGainsSummaryFlow, sharedPrepaidTaxesFlow, ::Pair),
        activeTaxProfile,
        combine(allTaxTemplates, _comparisonProfileId, ::Pair),
        combine(_selectedRegime, _userDeductions, ::Pair)
    ) { (incomeCats, spendingCats), (cgSummary, prepaidPair), activeProfile, (allTemplates, comparisonId), (chosenRegime, customDeductions) ->
        val grossIncome = incomeCats.sumOf { it.totalAmount }

        val (tdsWithheld, advanceTaxPaid) = prepaidPair
        val totalPrepaid = tdsWithheld + advanceTaxPaid

        // Detect or apply deductions
        val deductions = customDeductions ?: extractAutoDeductions(spendingCats, incomeCats)

        // Resolve comparison template dynamically
        val compEntity = if (!comparisonId.isNullOrBlank()) {
            allTemplates.find { it.id == comparisonId }
        } else {
            if (activeProfile.id == "in_new_2024") {
                allTemplates.find { it.id == "in_old_2024" }
            } else if (activeProfile.id == "in_old_2024") {
                allTemplates.find { it.id == "in_new_2024" }
            } else {
                allTemplates.find { it.id == "universal_flat_15" }
                    ?: allTemplates.find { it.id != activeProfile.id }
            }
        }
        val compProfile = compEntity?.let { TaxProfileParser.toDomain(it) } ?: TaxProfileModel(
            id = "universal_flat_15",
            displayName = "Flat 15% Universal Benchmark",
            countryCode = "GLOBAL",
            currencyCode = activeProfile.currencyCode,
            isCustom = false,
            isDefault = false,
            fiscalYearStartMonth = activeProfile.fiscalYearStartMonth,
            standardDeduction = 0.0,
            brackets = listOf(TaxBracketModel(1.7976931348623157E308, 15.0)),
            zeroTaxRebateLimit = 0.0,
            cessOrSurtaxPct = 0.0,
            equityHoldingPeriodDays = 365,
            otherAssetHoldingPeriodDays = 365,
            stcgRate = 0.15,
            ltcgRate = 0.15,
            ltcgAnnualExemption = 0.0,
            advanceTaxThreshold = 0.0,
            advanceTaxSchedule = emptyList(),
            defaultIndirectTaxRate = 0.0,
            defaultIndirectTaxMode = "EXCLUSIVE",
            indirectTaxName = "Tax",
            defaultWithholdingRate = 0.0,
            withholdingTaxName = "Withholding"
        )

        // Calculate Active Profile Assessment
        val activeAllowableDeductions =
            if (activeProfile.allowItemizedDeductions) deductions.totalAllowable else 0.0
        val activeUniversal = UniversalTaxEngine.calculateTax(
            grossIncome = grossIncome,
            allowableDeductions = activeAllowableDeductions,
            capitalGainsTax = cgSummary.totalCapitalGainsTax,
            prepaidCredits = totalPrepaid,
            profile = activeProfile
        )

        // Calculate Comparison Profile Assessment
        val compAllowableDeductions =
            if (compProfile.allowItemizedDeductions) deductions.totalAllowable else 0.0
        val compUniversal = UniversalTaxEngine.calculateTax(
            grossIncome = grossIncome,
            allowableDeductions = compAllowableDeductions,
            capitalGainsTax = cgSummary.totalCapitalGainsTax,
            prepaidCredits = totalPrepaid,
            profile = compProfile
        )

        val activeResult = activeUniversal.toTaxAssessmentResult(
            regime = TaxRegime.NEW,
            customProfileName = activeProfile.displayName,
            customProfileId = activeProfile.id
        )
        val compResult = compUniversal.toTaxAssessmentResult(
            regime = TaxRegime.OLD,
            customProfileName = compProfile.displayName,
            customProfileId = compProfile.id
        )

        val recommended = if (activeResult.totalTaxLiability <= compResult.totalTaxLiability) {
            TaxRegime.NEW
        } else {
            TaxRegime.OLD
        }

        val taxSavings = FinancialMathUtils.roundFiat(
            kotlin.math.abs(activeResult.totalTaxLiability - compResult.totalTaxLiability)
        )

        val comparison = RegimeComparison(
            newRegime = activeResult,
            oldRegime = compResult,
            recommendedRegime = recommended,
            taxSavings = taxSavings,
            activeProfileName = activeProfile.displayName,
            comparisonProfileName = compProfile.displayName,
            recommendedProfileName = if (activeResult.totalTaxLiability <= compResult.totalTaxLiability) {
                activeProfile.displayName
            } else {
                compProfile.displayName
            }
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
            .asSequence()
            .filter { it.journal.sourceType == SourceType.DEPRECIATION }
            .flatMap { it.legs.asSequence() }
            .filter { it.entryType == EntryType.DEBIT }
            .sumOf { it.amount }

        val pbt = FinancialMathUtils.roundTo(grossIncome - operatingExpenses - depreciation, 2)

        val comp = regimeState.comparison
        val isIndianActive =
            comp != null && (comp.newRegime.profileId.startsWith("in_") || comp.newRegime.profileId.contains(
                "_in_"
            ))
        val taxProvision = if (isIndianActive) {
            when (regimeState.selectedRegime) {
                TaxRegime.NEW -> comp.newRegime.totalTaxLiability
                TaxRegime.OLD -> comp.oldRegime.totalTaxLiability
            }
        } else if (comp != null) {
            comp.newRegime.totalTaxLiability
        } else {
            0.0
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
        fyBoundaryFlow,
        sharedPrepaidTaxesFlow,
        regimeComparisonUiState,
        activeTaxProfile,
        taxPolicyConfig
    ) { boundary, prepaidPair, regimeState, profile, config ->
        val chosenAssessment = if (profile.id.startsWith("in_")) {
            when (regimeState.selectedRegime) {
                TaxRegime.NEW -> regimeState.comparison?.newRegime
                TaxRegime.OLD -> regimeState.comparison?.oldRegime
            }
        } else {
            regimeState.comparison?.newRegime
        }

        val (tdsWithheld, advanceTaxPaid) = prepaidPair
        val liability = chosenAssessment?.totalTaxLiability ?: 0.0

        val milestones = if (profile.id.startsWith("in_")) {
            AdvanceTaxEngine.evaluateMilestones(
                totalTaxLiability = liability,
                tdsWithheld = tdsWithheld,
                advanceTaxPaid = advanceTaxPaid,
                currentTimestamp = System.currentTimeMillis()
                    .coerceIn(boundary.startTime, boundary.endTime),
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
        combine(capitalGainsUiState, sharedPrepaidTaxesFlow, ::Pair),
        activeTaxProfile,
        _userDeductions
    ) { (incomeCats, spendingCats), (cgState, prepaidPair), profile, userDeductions ->
        val grossOperating = incomeCats.sumOf { it.totalAmount }
        val baseDeductions = userDeductions ?: extractAutoDeductions(spendingCats, incomeCats)
        val allowableDeductions =
            if (profile.allowItemizedDeductions) baseDeductions.totalAllowable else 0.0
        val (tdsWithheld, advanceTaxPaid) = prepaidPair
        val totalPrepaid = tdsWithheld + advanceTaxPaid
        UniversalTaxEngine.calculateTax(
            grossIncome = grossOperating,
            allowableDeductions = allowableDeductions,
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

    fun selectComparisonProfile(id: String) {
        _comparisonProfileId.value = id
    }

    fun saveTaxTemplate(template: TaxTemplateEntity) {
        viewModelScope.launch {
            taxTemplateRepository.insertOrUpdateTemplate(template)
            _userMessage.trySend("Tax template '${template.displayName}' saved successfully")
        }
    }

    fun deleteCustomTemplate(id: String) {
        viewModelScope.launch {
            taxTemplateRepository.deleteCustomTemplate(id)
            if (_comparisonProfileId.value == id) {
                _comparisonProfileId.value = null
            }
            _userMessage.trySend("Custom tax template deleted")
        }
    }

    fun onSelectTaxProfile(id: String) {
        viewModelScope.launch {
            taxTemplateRepository.setActiveTemplateId(id)
            _userMessage.trySend("Active tax profile updated")
        }
    }

    fun updateDeductions(deductions: TaxDeductions) {
        _userDeductions.value = deductions
        _userMessage.trySend("Tax deductions updated successfully.")
    }

    fun resetDeductionsToAuto() {
        _userDeductions.value = null
        _userMessage.trySend("Deductions reset to auto-calculated ledger totals.")
    }

    fun clearUserMessage() {
        // Channel consumes messages upon receipt; maintained for API compatibility
    }

    fun recordAdvanceTaxPayment(
        amount: Double,
        bankAccountId: Long,
        challanRef: String = "",
        timestamp: Long = System.currentTimeMillis()
    ) {
        val rounded = FinancialMathUtils.roundFiat(amount)
        if (rounded <= 0.0) return
        viewModelScope.launch {
            try {
                val profile = activeTaxProfile.value
                val isIndia = profile.id.startsWith("in_")
                val label = if (isIndia) "Advance Tax (Challan 280)" else "Estimated Tax Payment"
                val advanceTaxAccount =
                    accountRepository.getOrCreateAdvanceTaxAccount(profile.currencyCode)
                transactionRepository.recordAdvanceTaxPayment(
                    amount = rounded,
                    bankAccountId = bankAccountId,
                    advanceTaxAccountId = advanceTaxAccount.id,
                    challanRef = challanRef,
                    labelPrefix = label,
                    timestamp = timestamp
                )
                _userMessage.trySend(
                    "Tax payment of ${FinancialMathUtils.formatCurrency(rounded)} recorded successfully."
                )
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to record tax payment")
            }
        }
    }

    fun updateTaxPolicyConfig(config: TaxPolicyConfig) {
        viewModelScope.launch {
            appSettingsDataStore.setTaxPolicyConfig(config)
            _userMessage.trySend("Tax policy limits updated successfully.")
        }
    }

    fun resetTaxPolicyConfigToDefaults() {
        viewModelScope.launch {
            appSettingsDataStore.resetTaxPolicyConfigToDefaults()
            _userMessage.trySend("Tax policy reset to statutory defaults.")
        }
    }

    // --- Private Helper Math & Data Extraction ---

    private fun extractPrepaidTaxes(
        txs: List<JournalWithLegs>,
        accounts: List<AccountEntity> = emptyList()
    ): Pair<Double, Double> {
        val tdsAccountIds = mutableSetOf<Long>()
        val advanceTaxAccountIds = mutableSetOf<Long>()
        for (it in accounts) {
            val isAsset = it.type == AccountType.ASSET
            if (it.id == 9L || (isAsset && (
                        it.name.contains("TDS", ignoreCase = true) ||
                                it.name.contains("Withholding", ignoreCase = true) ||
                                it.name.contains("Tax Deducted", ignoreCase = true) ||
                                it.name.contains("Tax Credit", ignoreCase = true)
                        ))
            ) {
                tdsAccountIds.add(it.id)
            }
            if (it.id == 8L || (isAsset && (
                        it.name.contains("Advance Tax", ignoreCase = true) ||
                                it.name.contains("Estimated Tax", ignoreCase = true) ||
                                it.name.contains("Challan 280", ignoreCase = true)
                        ))
            ) {
                advanceTaxAccountIds.add(it.id)
            }
        }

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
                val desc = item.journal.description
                // Strict isolation: Ignore GST & GSTR payments (indirect business tax)
                if (!desc.contains("gst", ignoreCase = true) && !desc.contains(
                        "gstr",
                        ignoreCase = true
                    )
                ) {
                    for (leg in item.legs) {
                        // Only inspect debit legs to avoid duplicate counting on credit legs
                        if (leg.entryType == EntryType.DEBIT) {
                            val notes = leg.notes
                            if (TDS_KEYWORD_REGEX.containsMatchIn(desc) || TDS_KEYWORD_REGEX.containsMatchIn(
                                    notes
                                )
                            ) {
                                tds += leg.amount
                                break
                            } else if (ADVANCE_TAX_KEYWORD_REGEX.containsMatchIn(desc) || ADVANCE_TAX_KEYWORD_REGEX.containsMatchIn(
                                    notes
                                )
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

    companion object {
        @Suppress("FunctionName")
        fun Factory(
            transactionRepository: TransactionRepository,
            accountRepository: AccountRepository,
            investmentRepository: InvestmentRepository,
            assetRepository: AssetRepository,
            appSettingsDataStore: AppSettingsDataStore,
            taxTemplateRepository: TaxTemplateRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TaxAndPnlViewModel(
                    transactionRepository,
                    accountRepository,
                    investmentRepository,
                    assetRepository,
                    appSettingsDataStore,
                    taxTemplateRepository
                )
            }
        }
    }
}
