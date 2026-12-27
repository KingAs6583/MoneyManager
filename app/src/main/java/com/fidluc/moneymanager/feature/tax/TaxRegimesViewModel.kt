package com.fidluc.moneymanager.feature.tax

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.data.portability.ExcelWorkbookGenerator
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.ui.util.LastExportedFile
import com.fidluc.moneymanager.core.ui.util.resolveExportDisplayName
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.domain.tax.AdvanceTaxEngine
import com.fidluc.moneymanager.domain.tax.CapitalGainsSummary
import com.fidluc.moneymanager.domain.tax.RegimeComparison
import com.fidluc.moneymanager.domain.tax.TaxDeductions
import com.fidluc.moneymanager.domain.tax.TaxHarvestingEngine
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.domain.tax.TaxProfileParser
import com.fidluc.moneymanager.domain.tax.TaxRegime
import com.fidluc.moneymanager.domain.tax.UniversalAdvanceTaxEngine
import com.fidluc.moneymanager.domain.tax.UniversalCapitalGainsEngine
import com.fidluc.moneymanager.domain.tax.UniversalTaxAssessment
import com.fidluc.moneymanager.domain.tax.UniversalTaxEngine
import com.fidluc.moneymanager.domain.tax.toPolicyConfig
import com.fidluc.moneymanager.domain.tax.toTaxAssessmentResult
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Shared Fiscal Year boundary helper for Tax ViewModels.
 */
internal object TaxFyBoundaryHelper {
    data class FyBoundary(
        val startTime: Long,
        val endTime: Long,
        val label: String,
        val periodDescription: String,
        val fyContext: FiscalYearContext,
        val isOngoing: Boolean,
        val annualizationMultiplier: Double
    )

    fun compute(
        offset: Int,
        fiscalYearStartMonth: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): FyBoundary {
        val startMonth = FiscalYearStartMonth.fromMonthNumber(fiscalYearStartMonth)
        val fyContext = FiscalYearContext(startMonth = startMonth)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            if (offset != 0) add(Calendar.YEAR, offset)
        }
        val targetTimestamp = cal.timeInMillis
        val (start, end) = fyContext.getFiscalYearRange(targetTimestamp)
        val label = fyContext.getFiscalYearLabel(targetTimestamp)
        val periodDesc = fyContext.getFiscalYearPeriodDescription(targetTimestamp)
        val isOngoing = nowMillis in start..end
        val totalDays = (((end - start) / TimeUnit.DAYS.toMillis(1)) + 1L).coerceAtLeast(1L)
        val elapsedDays = if (isOngoing) {
            (((nowMillis - start) / TimeUnit.DAYS.toMillis(1)) + 1L).coerceIn(1L, totalDays)
        } else {
            totalDays
        }
        val multiplier = if (isOngoing && elapsedDays >= 15L) {
            totalDays.toDouble() / elapsedDays.toDouble()
        } else {
            1.0
        }
        return FyBoundary(start, end, label, periodDesc, fyContext, isOngoing, multiplier)
    }
}

/**
 * Focused ViewModel for Tax & Regimes Tab:
 * Tax Profile Summary (Effective Rate, Marginal Slab, Headroom, Annualize YTD, Taxpayer Type),
 * Universal Side-by-Side Comparison, Capital Gains, Harvesting, and Advance Tax + 10-row History.
 * Uses SQLite-side prepaid tax & payment history queries (zero full-year JournalWithLegs heap scan).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TaxRegimesViewModel(
    private val transactionRepository: TransactionRepository,
    val accountRepository: AccountRepository,
    private val investmentRepository: InvestmentRepository,
    val appSettingsDataStore: AppSettingsDataStore,
    val taxTemplateRepository: TaxTemplateRepository,
    private val application: android.app.Application? = null,
    private val dataPortabilityRepository: DataPortabilityRepository? = null
) : ViewModel() {

    private val _fiscalYearOffset = MutableStateFlow(0)
    private val _selectedRegime = MutableStateFlow(TaxRegime.NEW)
    private val _comparisonProfileId = MutableStateFlow<String?>(null)
    private val _userDeductions = MutableStateFlow<TaxDeductions?>(null)
    private val _annualizeYtd = MutableStateFlow(true)
    private val _taxpayerType = MutableStateFlow(TaxpayerType.SALARIED)
    private val _lastExportedFile = MutableStateFlow<LastExportedFile?>(null)
    private val isExporting = java.util.concurrent.atomic.AtomicBoolean(false)
    private val _isExporting = MutableStateFlow(false)
    val isExportingFlow: StateFlow<Boolean> = _isExporting.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = appSettingsDataStore.taxpayerTypeFlow.first()
            if (saved != null) {
                runCatching { TaxpayerType.valueOf(saved) }.getOrNull()?.let {
                    _taxpayerType.value = it
                }
            }
        }
    }

    val comparisonProfileId: StateFlow<String?> = _comparisonProfileId.asStateFlow()
    val lastExportedFile: StateFlow<LastExportedFile?> = _lastExportedFile.asStateFlow()

    fun clearLastExportedFile() {
        _lastExportedFile.value = null
    }

    fun setComparisonProfile(profileId: String?) {
        _comparisonProfileId.value = profileId
    }

    fun exportFiscalYearXlsx(
        uri: android.net.Uri,
        exportTaxpayerType: TaxpayerType = _taxpayerType.value
    ) {
        if (!isExporting.compareAndSet(false, true)) {
            _userMessage.trySend("An export is already in progress. Please wait.")
            return
        }
        _isExporting.value = true
        viewModelScope.launch {
            try {
                val appContext = application?.applicationContext
                val repo = dataPortabilityRepository
                if (appContext == null || repo == null) {
                    _userMessage.send("Export unavailable.")
                    return@launch
                }
                val boundary = fyBoundaryFlow.first()
                val profile = activeTaxProfile.value
                val incomeCats = activeFyIncomeCategoriesFlow.first()
                val spendingCats = activeFySpendingCategoriesFlow.first()
                val ytdGross = incomeCats.sumOf { it.totalAmount }
                val deductions = _userDeductions.value ?: extractAutoTaxDeductions(
                    spendingCats,
                    incomeCats
                )
                val allowableDeductions =
                    if (profile.allowItemizedDeductions) deductions.totalAllowable else 0.0
                val cgSummary = sharedCapitalGainsSummaryFlow.first()
                val prepaid = sharedPrepaidTaxesFlow.first()
                val ytdAssessment = UniversalTaxEngine.calculateTax(
                    grossIncome = ytdGross,
                    allowableDeductions = allowableDeductions,
                    capitalGainsTax = cgSummary.totalCapitalGainsTax,
                    prepaidCredits = prepaid.tdsWithheld + prepaid.advanceTaxPaid,
                    profile = profile
                )
                val ytdIncomeTaxOnly = if (profile.cessOrSurtaxPct > 0.0) {
                    FinancialMathUtils.roundFiat(
                        ytdAssessment.taxAfterRebate * (1.0 + profile.cessOrSurtaxPct / 100.0)
                    )
                } else {
                    FinancialMathUtils.roundFiat(ytdAssessment.taxAfterRebate)
                }
                val taxContext = ExcelWorkbookGenerator.TaxWorkbookExportContext(
                    taxpayerType = exportTaxpayerType,
                    profileName = profile.displayName,
                    estimatedIncomeTax = ytdIncomeTaxOnly,
                    allowableDeductions = ytdAssessment.allowableDeductions,
                    taxPolicyConfig = profile.toPolicyConfig(taxPolicyConfig.value),
                    cessOrSurtaxPct = profile.cessOrSurtaxPct,
                    applyCessToCapitalGains = profile.applyCessToCapitalGains
                )
                val rowCount = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    (appContext.contentResolver.openOutputStream(uri, "wt")
                        ?: appContext.contentResolver.openOutputStream(uri))?.use { os ->
                        repo.exportFiscalYearWorkbookXlsx(
                            startTime = boundary.startTime,
                            endTime = boundary.endTime,
                            outputStream = os,
                            taxContext = taxContext
                        )
                    } ?: 0
                }
                val fileName = resolveExportDisplayName(
                    context = appContext,
                    uri = uri,
                    fallback = "MoneyManager_Tax_${boundary.label.replace(" ", "_")}.xlsx"
                )
                _lastExportedFile.value = LastExportedFile(
                    fileName = fileName,
                    uri = uri,
                    mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    canOpenDirectly = true
                )
                _userMessage.send("Exported ${boundary.label} Excel workbook ($rowCount transactions).")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.send("Excel export failed: ${e.message ?: "Unknown error"}")
            } finally {
                isExporting.set(false)
                _isExporting.value = false
            }
        }
    }

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage = _userMessage.receiveAsFlow()

    val activeTaxProfile: StateFlow<TaxProfileModel> =
        taxTemplateRepository.activeProfileFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = neutralLoadingProfile()
        )

    private val fyBoundaryFlow = combine(
        _fiscalYearOffset,
        taxTemplateRepository.activeProfileFlow
    ) { offset, profile ->
        TaxFyBoundaryHelper.compute(offset, profile.fiscalYearStartMonth)
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    val fiscalYearLabel: StateFlow<String> = fyBoundaryFlow
        .map { it.label }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ""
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

    val taxRemindersEnabled: StateFlow<Boolean> =
        appSettingsDataStore.taxRemindersEnabledFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = false
        )

    val taxReminderLeadDays: StateFlow<Int> =
        appSettingsDataStore.taxReminderLeadDaysFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = 7
        )

    private val activeFyTradesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        investmentRepository.observeTradesBetween(boundary.startTime, boundary.endTime)
    }

    private val activeFyIncomeCategoriesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeCategoryIncomeBetween(boundary.startTime, boundary.endTime)
    }

    private val activeFySpendingCategoriesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeCategorySpendingBetween(boundary.startTime, boundary.endTime)
    }

    private val sharedPrepaidTaxesFlow: StateFlow<PrepaidTaxTotalsTuple> = fyBoundaryFlow
        .flatMapLatest { boundary ->
            transactionRepository.observePrepaidTaxTotalsBetween(
                boundary.startTime,
                boundary.endTime
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = PrepaidTaxTotalsTuple()
        )

    private val recentTaxPaymentsFlow = fyBoundaryFlow
        .flatMapLatest { boundary ->
            transactionRepository.observeRecentTaxPaymentsBetween(
                boundary.startTime,
                boundary.endTime,
                limit = 10
            )
        }

    val bankAccountsFlow: StateFlow<List<AccountEntity>> = accountRepository
        .observeAccountsByType(AccountType.ASSET)
        .map { accounts ->
            accounts.filter { it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH }
                .ifEmpty { accounts }
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val sharedCapitalGainsSummaryFlow: StateFlow<CapitalGainsSummary> = combine(
        activeFyTradesFlow,
        activeTaxProfile,
        _userDeductions
    ) { trades, profile, userDeductions ->
        UniversalCapitalGainsEngine.computeCapitalGains(
            trades = trades,
            profile = profile,
            priorYearStcl = userDeductions?.priorYearStcl ?: 0.0,
            priorYearLtcl = userDeductions?.priorYearLtcl ?: 0.0
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CapitalGainsSummary()
    )

    val capitalGainsUiState: StateFlow<CapitalGainsUiState> = combine(
        sharedCapitalGainsSummaryFlow,
        activeFyTradesFlow,
        activeTaxProfile
    ) { summary, trades, profile ->
        CapitalGainsUiState(
            summary = summary,
            totalClosedTradesCount = trades.count { it.tradeStatus.name == "CLOSED" },
            ltcgExemptionLimit = profile.ltcgAnnualExemption,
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
            config = profile.toPolicyConfig(config),
            profile = profile
        )
        TaxHarvestingUiState(summary = harvestingSummary, isLoading = false)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TaxHarvestingUiState(isLoading = true)
    )

    private val projectedGrossIncomeFlow = combine(
        activeFyIncomeCategoriesFlow,
        fyBoundaryFlow,
        _annualizeYtd
    ) { incomeCats, boundary, annualize ->
        val ytdGross = incomeCats.sumOf { it.totalAmount }
        if (annualize && boundary.isOngoing) {
            FinancialMathUtils.roundFiat(ytdGross * boundary.annualizationMultiplier)
        } else {
            ytdGross
        }
    }

    private data class BaseTaxFlowTuple(
        val grossIncome: Double,
        val incomeCats: List<CategorySpendingTuple>,
        val spendingCats: List<CategorySpendingTuple>
    )

    private data class BaseTaxCgPrepaidTuple(
        val cgSummary: CapitalGainsSummary,
        val prepaid: PrepaidTaxTotalsTuple
    )

    private data class BaseTaxInputs(
        val grossIncome: Double,
        val incomeCats: List<CategorySpendingTuple>,
        val spendingCats: List<CategorySpendingTuple>,
        val cgSummary: CapitalGainsSummary,
        val prepaid: PrepaidTaxTotalsTuple,
        val activeProfile: TaxProfileModel,
        val deductions: TaxDeductions
    )

    private val baseTaxInputsFlow = combine(
        combine(
            projectedGrossIncomeFlow,
            activeFyIncomeCategoriesFlow,
            activeFySpendingCategoriesFlow,
            ::BaseTaxFlowTuple
        ),
        combine(sharedCapitalGainsSummaryFlow, sharedPrepaidTaxesFlow, ::BaseTaxCgPrepaidTuple),
        activeTaxProfile,
        _userDeductions
    ) { flowInputs, cgAndPrepaid, activeProfile, customDeductions ->
        BaseTaxInputs(
            grossIncome = flowInputs.grossIncome,
            incomeCats = flowInputs.incomeCats,
            spendingCats = flowInputs.spendingCats,
            cgSummary = cgAndPrepaid.cgSummary,
            prepaid = cgAndPrepaid.prepaid,
            activeProfile = activeProfile,
            deductions = customDeductions ?: extractAutoTaxDeductions(
                flowInputs.spendingCats,
                flowInputs.incomeCats
            )
        )
    }

    private data class RegimeTemplateSelectionTuple(
        val allTemplates: List<TaxTemplateEntity>,
        val comparisonId: String?
    )

    val universalTaxAssessmentUiState: StateFlow<UniversalTaxAssessment?> =
        baseTaxInputsFlow.map { inputs ->
            val allowableDeductions =
                if (inputs.activeProfile.allowItemizedDeductions) inputs.deductions.totalAllowable else 0.0
            val totalPrepaid = inputs.prepaid.tdsWithheld + inputs.prepaid.advanceTaxPaid
            UniversalTaxEngine.calculateTax(
                grossIncome = inputs.grossIncome,
                allowableDeductions = allowableDeductions,
                capitalGainsTax = inputs.cgSummary.totalCapitalGainsTax,
                prepaidCredits = totalPrepaid,
                profile = inputs.activeProfile
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    val regimeComparisonUiState: StateFlow<RegimeComparisonUiState> = combine(
        baseTaxInputsFlow,
        combine(allTaxTemplates, _comparisonProfileId, ::RegimeTemplateSelectionTuple),
        _selectedRegime
    ) { inputs, (allTemplates, comparisonId), chosenRegime ->
        val activeProfile = inputs.activeProfile
        val totalPrepaid = inputs.prepaid.tdsWithheld + inputs.prepaid.advanceTaxPaid
        val deductions = inputs.deductions

        val compEntity = if (!comparisonId.isNullOrBlank()) {
            allTemplates.find { it.id == comparisonId }
        } else {
            when (activeProfile.id) {
                "in_new_2024" -> allTemplates.find { it.id == "in_old_2024" }
                "in_old_2024" -> allTemplates.find { it.id == "in_new_2024" }
                else -> null
            }
        }
        val compProfile = compEntity?.let { TaxProfileParser.toDomain(it) } ?: activeProfile

        val activeAllowable =
            if (activeProfile.allowItemizedDeductions) deductions.totalAllowable else 0.0
        val activeUniversal = UniversalTaxEngine.calculateTax(
            grossIncome = inputs.grossIncome,
            allowableDeductions = activeAllowable,
            capitalGainsTax = inputs.cgSummary.totalCapitalGainsTax,
            prepaidCredits = totalPrepaid,
            profile = activeProfile
        )

        val compUniversal = if (compProfile.id == activeProfile.id) {
            activeUniversal
        } else {
            val compAllowable =
                if (compProfile.allowItemizedDeductions) deductions.totalAllowable else 0.0
            UniversalTaxEngine.calculateTax(
                grossIncome = inputs.grossIncome,
                allowableDeductions = compAllowable,
                capitalGainsTax = inputs.cgSummary.totalCapitalGainsTax,
                prepaidCredits = totalPrepaid,
                profile = compProfile
            )
        }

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

        val recommended =
            if (activeResult.totalTaxLiability <= compResult.totalTaxLiability) TaxRegime.NEW else TaxRegime.OLD
        val taxSavings =
            FinancialMathUtils.roundFiat(abs(activeResult.totalTaxLiability - compResult.totalTaxLiability))

        RegimeComparisonUiState(
            selectedRegime = chosenRegime,
            comparison = RegimeComparison(
                newRegime = activeResult,
                oldRegime = compResult,
                recommendedRegime = recommended,
                taxSavings = taxSavings,
                activeProfileName = activeProfile.displayName,
                comparisonProfileName = compProfile.displayName,
                recommendedProfileName = if (recommended == TaxRegime.NEW) activeProfile.displayName else compProfile.displayName
            ),
            deductions = deductions,
            isCustomComparison = compProfile.id != activeProfile.id,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = RegimeComparisonUiState(isLoading = true)
    )

    val taxProfileSummaryUiState: StateFlow<TaxProfileSummaryUiState> = combine(
        activeTaxProfile,
        universalTaxAssessmentUiState,
        fyBoundaryFlow,
        _annualizeYtd,
        _taxpayerType
    ) { profile, assessment, boundary, annualize, taxpayerType ->
        if (profile.id == "loading") {
            TaxProfileSummaryUiState(isLoading = true)
        } else {
            val gross = assessment?.grossIncome ?: 0.0
            val taxable = assessment?.taxableIncome ?: 0.0
            val marginalRate = profile.brackets
                .firstOrNull { taxable <= it.upTo }?.rate
                ?: profile.brackets.lastOrNull()?.rate
                ?: 0.0
            val taxableZeroLimit = maxOf(
                profile.zeroTaxRebateLimit,
                profile.brackets.firstOrNull { it.rate == 0.0 }?.upTo ?: 0.0
            )
            val headroom = (profile.standardDeduction + taxableZeroLimit - gross).coerceAtLeast(0.0)
            TaxProfileSummaryUiState(
                profileName = profile.displayName,
                countryCode = profile.countryCode,
                effectiveRatePct = assessment?.effectiveRatePct ?: 0.0,
                marginalRatePct = marginalRate,
                taxFreeHeadroom = headroom,
                projectedGrossIncome = gross,
                estimatedTotalTax = assessment?.totalTaxLiability ?: 0.0,
                isOngoingFy = boundary.isOngoing,
                isAnnualized = annualize && boundary.isOngoing,
                taxpayerType = taxpayerType,
                isLoading = false
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TaxProfileSummaryUiState(isLoading = true)
    )

    val advanceTaxUiState: StateFlow<AdvanceTaxUiState> = combine(
        combine(
            fyBoundaryFlow,
            sharedPrepaidTaxesFlow,
            recentTaxPaymentsFlow
        ) { boundary, prepaid, recentPayments ->
            AdvanceTaxScheduleInputs(boundary, prepaid, recentPayments)
        },
        regimeComparisonUiState,
        activeTaxProfile,
        taxPolicyConfig,
        _taxpayerType
    ) { scheduleInputs, regimeState, profile, config, taxpayerType ->
        val boundary = scheduleInputs.boundary
        val prepaid = scheduleInputs.prepaid
        val recentPayments = scheduleInputs.recentPayments
        val chosenAssessment = if (profile.id.startsWith("in_")) {
            when (regimeState.selectedRegime) {
                TaxRegime.NEW -> regimeState.comparison?.newRegime
                TaxRegime.OLD -> regimeState.comparison?.oldRegime
            }
        } else {
            regimeState.comparison?.newRegime
        }

        val liability = chosenAssessment?.totalTaxLiability ?: 0.0
        val milestones = if (profile.id.startsWith("in_")) {
            AdvanceTaxEngine.evaluateMilestones(
                totalTaxLiability = liability,
                tdsWithheld = prepaid.tdsWithheld,
                advanceTaxPaid = prepaid.advanceTaxPaid,
                currentTimestamp = System.currentTimeMillis()
                    .coerceIn(boundary.startTime, boundary.endTime),
                fyContext = boundary.fyContext,
                config = config
            )
        } else {
            UniversalAdvanceTaxEngine.computeMilestones(
                netEstimatedTaxLiability = (liability - prepaid.tdsWithheld).coerceAtLeast(0.0),
                cumulativeAdvanceTaxPaidSoFar = prepaid.advanceTaxPaid,
                fiscalYearStartMillis = boundary.startTime,
                profile = profile
            )
        }

        val nextDue = milestones.firstOrNull { !it.isFulfilled }
        val daysUntil =
            if (nextDue != null && !nextDue.isPastDue && nextDue.dueDateTimestamp > 0L) {
                TimeUnit.MILLISECONDS.toDays(
                    (nextDue.dueDateTimestamp - System.currentTimeMillis()).coerceAtLeast(
                        0L
                    )
                ).toInt()
            } else 0

        val netPayableOrRefund = chosenAssessment?.netTaxPayableOrRefund
            ?: (liability - prepaid.tdsWithheld - prepaid.advanceTaxPaid)

        AdvanceTaxUiState(
            milestones = milestones.toImmutableList(),
            totalTaxLiability = liability,
            tdsWithheld = prepaid.tdsWithheld,
            advanceTaxPaid = prepaid.advanceTaxPaid,
            netTaxPayableOrRefund = netPayableOrRefund,
            nextDueMilestone = nextDue,
            daysUntilNextDue = daysUntil,
            recentPayments = recentPayments.toImmutableList(),
            showAdvanceTaxNotice = taxpayerType == TaxpayerType.BUSINESS || netPayableOrRefund >= profile.advanceTaxThreshold,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AdvanceTaxUiState(isLoading = true)
    )

    fun onPreviousFiscalYear() {
        _fiscalYearOffset.update { it - 1 }
    }

    fun onNextFiscalYear() {
        _fiscalYearOffset.update { it + 1 }
    }

    fun toggleAnnualizeYtd() {
        _annualizeYtd.update { !it }
    }

    fun setTaxpayerType(type: TaxpayerType) {
        _taxpayerType.value = type
        viewModelScope.launch {
            try {
                appSettingsDataStore.setTaxpayerType(type.name)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend("Failed to save taxpayer type: ${e.message ?: "Unknown error"}")
            }
        }
    }

    fun selectRegime(regime: TaxRegime) {
        _selectedRegime.value = regime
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

    private val isAdvanceTaxInFlight = AtomicBoolean(false)

    fun recordAdvanceTaxPayment(
        amount: Double,
        bankAccountId: Long,
        challanRef: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Boolean {
        if (!amount.isFinite() || amount <= 0.0) {
            _userMessage.trySend("Tax payment amount must be greater than zero.")
            return false
        }
        val rounded = FinancialMathUtils.roundFiat(amount)
        if (rounded <= 0.0) {
            _userMessage.trySend("Tax payment amount must be at least 0.01.")
            return false
        }
        if (!isAdvanceTaxInFlight.compareAndSet(false, true)) {
            _userMessage.trySend("Another tax payment is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                val profile = taxTemplateRepository.activeProfileFlow.first()
                val label =
                    if (profile.id.startsWith("in_")) "Advance Tax (Challan 280)" else "Estimated Tax Payment"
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
                _userMessage.trySend("Tax payment of ${FinancialMathUtils.formatCurrency(rounded)} recorded.")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to record tax payment")
            } finally {
                isAdvanceTaxInFlight.set(false)
            }
        }
        return true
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

    fun setTaxRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setTaxRemindersEnabled(enabled)
            val appContext = application?.applicationContext ?: return@launch
            if (enabled) {
                com.fidluc.moneymanager.core.automation.TaxReminderScheduler.schedule(appContext)
            } else {
                com.fidluc.moneymanager.core.automation.TaxReminderScheduler.cancel(appContext)
            }
        }
    }

    fun setTaxReminderLeadDays(days: Int) {
        viewModelScope.launch {
            appSettingsDataStore.setTaxReminderLeadDays(days)
        }
    }

    private fun neutralLoadingProfile(): TaxProfileModel = TaxProfileModel(
        id = "loading",
        displayName = "Loading Tax Profile...",
        countryCode = "GLOBAL",
        currencyCode = "USD",
        isCustom = false,
        isDefault = true,
        fiscalYearStartMonth = 1,
        standardDeduction = 0.0,
        brackets = emptyList(),
        zeroTaxRebateLimit = 0.0,
        cessOrSurtaxPct = 0.0,
        equityHoldingPeriodDays = 365,
        otherAssetHoldingPeriodDays = 365,
        stcgRate = 0.0,
        ltcgRate = 0.0,
        ltcgAnnualExemption = 0.0,
        advanceTaxThreshold = 0.0,
        advanceTaxSchedule = emptyList(),
        defaultIndirectTaxRate = 0.0,
        defaultIndirectTaxMode = "EXCLUSIVE",
        indirectTaxName = "Tax",
        defaultWithholdingRate = 0.0,
        withholdingTaxName = "Withholding"
    )

    private data class AdvanceTaxScheduleInputs<B>(
        val boundary: B,
        val prepaid: PrepaidTaxTotalsTuple,
        val recentPayments: List<com.fidluc.moneymanager.data.database.model.TopExpenseDriverTuple>
    )

    companion object {
        fun Factory(
            transactionRepository: TransactionRepository,
            accountRepository: AccountRepository,
            investmentRepository: InvestmentRepository,
            appSettingsDataStore: AppSettingsDataStore,
            taxTemplateRepository: TaxTemplateRepository,
            application: android.app.Application? = null,
            dataPortabilityRepository: DataPortabilityRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TaxRegimesViewModel(
                    transactionRepository = transactionRepository,
                    accountRepository = accountRepository,
                    investmentRepository = investmentRepository,
                    appSettingsDataStore = appSettingsDataStore,
                    taxTemplateRepository = taxTemplateRepository,
                    application = application,
                    dataPortabilityRepository = dataPortabilityRepository
                )
            }
        }
    }
}

internal fun extractAutoTaxDeductions(
    spendingCats: List<CategorySpendingTuple>,
    incomeCats: List<CategorySpendingTuple>
): TaxDeductions {
    var sec80C = 0.0
    var sec80D = 0.0
    var sec80CCD = 0.0
    var sec24b = 0.0
    var sec80TTA = 0.0
    val licRegex = Regex("\\blic\\b")
    for (cat in spendingCats) {
        val name = cat.categoryName.lowercase()
        when {
            name.contains("nps") || name.contains("national pension") || name.contains("80ccd") -> sec80CCD += cat.totalAmount
            name.contains("80c") || name.contains("ppf") || name.contains("epf") ||
                    name.contains("elss") || licRegex.containsMatchIn(name) || name.contains("life insurance") ||
                    name.contains("provident fund") -> sec80C += cat.totalAmount

            name.contains("80d") || name.contains("health insurance") ||
                    name.contains("medical insurance") || name.contains("mediclaim") -> sec80D += cat.totalAmount

            name.contains("home loan interest") || name.contains("housing loan interest") ||
                    name.contains("sec 24") || name.contains("section 24") -> sec24b += cat.totalAmount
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
