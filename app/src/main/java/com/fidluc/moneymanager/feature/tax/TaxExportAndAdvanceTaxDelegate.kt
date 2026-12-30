package com.fidluc.moneymanager.feature.tax

import android.app.Application
import android.net.Uri
import com.fidluc.moneymanager.core.data.portability.ExcelWorkbookGenerator
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.ui.util.LastExportedFile
import com.fidluc.moneymanager.core.ui.util.resolveExportDisplayName
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.core.utils.openOutputStreamTruncated
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple
import com.fidluc.moneymanager.data.database.model.TopExpenseDriverTuple
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.domain.tax.AdvanceTaxEngine
import com.fidluc.moneymanager.domain.tax.CapitalGainsSummary
import com.fidluc.moneymanager.domain.tax.FiscalYearTaxRunner
import com.fidluc.moneymanager.domain.tax.TaxDeductions
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.domain.tax.TaxRegime
import com.fidluc.moneymanager.domain.tax.UniversalAdvanceTaxEngine
import com.fidluc.moneymanager.domain.tax.toPolicyConfig
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Handles Fiscal-Year XLSX export, advance-tax milestone evaluation, and advance-tax payment recording
 * on behalf of [TaxRegimesViewModel].
 */
internal class TaxExportAndAdvanceTaxDelegate(
    private val scope: CoroutineScope,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val appSettingsDataStore: AppSettingsDataStore,
    private val taxTemplateRepository: TaxTemplateRepository,
    private val application: Application?,
    private val dataPortabilityRepository: DataPortabilityRepository?,
    private val userMessage: Channel<String>
) {
    private val _lastExportedFile = MutableStateFlow<LastExportedFile?>(null)
    val lastExportedFile: StateFlow<LastExportedFile?> = _lastExportedFile.asStateFlow()

    private val exportGuard = SingleFlightGuard()
    private val _isExporting = MutableStateFlow(false)
    val isExportingFlow: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val advanceTaxGuard = SingleFlightGuard()

    fun clearLastExportedFile() {
        _lastExportedFile.value = null
    }

    fun exportFiscalYearXlsx(
        uri: Uri,
        exportTaxpayerType: TaxpayerType,
        loadBoundary: suspend () -> TaxFyBoundaryHelper.FyBoundary,
        loadIncomeCategories: suspend () -> List<CategorySpendingTuple>,
        loadSpendingCategories: suspend () -> List<CategorySpendingTuple>,
        loadCapitalGainsSummary: suspend () -> CapitalGainsSummary,
        loadPrepaidTaxes: suspend () -> PrepaidTaxTotalsTuple,
        userDeductions: TaxDeductions?
    ) {
        if (!exportGuard.tryAcquire()) {
            userMessage.trySend("An export is already in progress. Please wait.")
            return
        }
        _isExporting.value = true
        scope.launch {
            try {
                val appContext = application?.applicationContext
                val repo = dataPortabilityRepository
                if (appContext == null || repo == null) {
                    userMessage.send("Export unavailable.")
                    return@launch
                }
                val boundary = loadBoundary()
                val profile = taxTemplateRepository.activeProfileFlow.first()
                val policyConfig = appSettingsDataStore.taxPolicyConfigFlow.first()
                val incomeCats = loadIncomeCategories()
                val spendingCats = loadSpendingCategories()
                val cgSummary = loadCapitalGainsSummary()
                val prepaid = loadPrepaidTaxes()
                val runResult = FiscalYearTaxRunner.run(
                    profile = profile,
                    policyConfig = policyConfig,
                    incomeCats = incomeCats,
                    spendingCats = spendingCats,
                    prepaid = prepaid,
                    capitalGainsSummary = cgSummary,
                    userDeductions = userDeductions,
                    useItemizedDeductions = true,
                    taxpayerType = exportTaxpayerType
                )
                val taxContext = ExcelWorkbookGenerator.TaxWorkbookExportContext(
                    taxpayerType = exportTaxpayerType,
                    profileName = profile.displayName,
                    estimatedIncomeTax = runResult.ytdIncomeTaxOnly,
                    allowableDeductions = runResult.assessment.allowableDeductions,
                    standardDeduction = profile.standardDeduction,
                    priorYearStcl = userDeductions?.priorYearStcl ?: 0.0,
                    priorYearLtcl = userDeductions?.priorYearLtcl ?: 0.0,
                    taxProfile = profile,
                    taxPolicyConfig = runResult.effectivePolicy,
                    cessOrSurtaxPct = profile.cessOrSurtaxPct,
                    applyCessToCapitalGains = profile.applyCessToCapitalGains
                )
                val rowCount = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStreamTruncated(uri)?.use { os ->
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
                userMessage.send("Exported ${boundary.label} Excel workbook ($rowCount transactions).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                userMessage.send("Excel export failed: ${e.message ?: "Unknown error"}")
            } finally {
                _isExporting.value = false
                exportGuard.release()
            }
        }
    }

    fun buildAdvanceTaxUiState(
        boundary: TaxFyBoundaryHelper.FyBoundary,
        prepaid: PrepaidTaxTotalsTuple,
        recentPayments: List<TopExpenseDriverTuple>,
        regimeState: RegimeComparisonUiState,
        profile: TaxProfileModel,
        config: TaxPolicyConfig,
        taxpayerType: TaxpayerType
    ): AdvanceTaxUiState {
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
                config = profile.toPolicyConfig(config)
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
                    (nextDue.dueDateTimestamp - System.currentTimeMillis()).coerceAtLeast(0L)
                ).toInt()
            } else 0

        val netPayableOrRefund = chosenAssessment?.netTaxPayableOrRefund
            ?: (liability - prepaid.tdsWithheld - prepaid.advanceTaxPaid)

        return AdvanceTaxUiState(
            milestones = milestones.toImmutableList(),
            totalTaxLiability = liability,
            tdsWithheld = prepaid.tdsWithheld,
            advanceTaxPaid = prepaid.advanceTaxPaid,
            netTaxPayableOrRefund = netPayableOrRefund,
            nextDueMilestone = nextDue,
            daysUntilNextDue = daysUntil,
            recentPayments = recentPayments.toImmutableList(),
            showAdvanceTaxNotice = taxpayerType == TaxpayerType.BUSINESS ||
                    (liability - prepaid.tdsWithheld) >= profile.advanceTaxThreshold,
            isLoading = false
        )
    }

    fun recordAdvanceTaxPayment(
        amount: Double,
        bankAccountId: Long,
        challanRef: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Boolean {
        if (!amount.isFinite() || amount <= 0.0) {
            userMessage.trySend("Tax payment amount must be greater than zero.")
            return false
        }
        val rounded = FinancialMathUtils.roundFiat(amount)
        if (rounded <= 0.0) {
            userMessage.trySend("Tax payment amount must be at least 0.01.")
            return false
        }
        if (!advanceTaxGuard.tryAcquire()) {
            userMessage.trySend("Another tax payment is in progress. Please try again.")
            return false
        }
        scope.launch {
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
                userMessage.trySend("Tax payment of ${FinancialMathUtils.formatCurrency(rounded)} recorded.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                userMessage.trySend(e.message ?: "Failed to record tax payment")
            } finally {
                advanceTaxGuard.release()
            }
        }
        return true
    }
}
