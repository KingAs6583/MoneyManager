package com.fidluc.moneymanager.feature.tax

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.domain.tax.FiscalYearTaxRunner
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.domain.tax.UniversalCapitalGainsEngine
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * Focused ViewModel for P&L & Flows Tab:
 * Uses scalar SQLite SUM queries for depreciation & category aggregates (zero full-year JournalWithLegs scan).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TaxPnlFlowsViewModel(
    private val transactionRepository: TransactionRepository,
    private val investmentRepository: InvestmentRepository,
    taxTemplateRepository: TaxTemplateRepository,
    private val appSettingsDataStore: AppSettingsDataStore? = null
) : ViewModel() {

    private val _fiscalYearOffset = MutableStateFlow(0)

    private val fyBoundaryFlow = combine(
        _fiscalYearOffset,
        taxTemplateRepository.activeProfileFlow
    ) { offset, profile ->
        TaxFyBoundaryHelper.compute(offset, profile.fiscalYearStartMonth)
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    private val activeFyIncomeCategoriesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeCategoryIncomeBetween(boundary.startTime, boundary.endTime)
    }

    private val activeFySpendingCategoriesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeCategorySpendingBetween(boundary.startTime, boundary.endTime)
    }

    private val activeFyOperatingSpendingCategoriesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeCategorySpendingExcludingDepreciationBetween(
            boundary.startTime,
            boundary.endTime
        )
    }

    private val activeFyDepreciationFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeDepreciationTotalBetween(boundary.startTime, boundary.endTime)
    }

    private val activeFyOperatingExpenseExclDepFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeOperatingExpenseTotalExcludingDepreciationBetween(
            boundary.startTime,
            boundary.endTime
        )
    }

    private val activeFyTaxSpendingCategoriesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeCategorySpendingExcludingTradingIntentBetween(
            boundary.startTime,
            boundary.endTime
        )
    }

    private val activeFyTradesFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        investmentRepository.observeTradesBetween(boundary.startTime, boundary.endTime)
    }

    private val activeFyPrepaidTaxFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observePrepaidTaxTotalsBetween(boundary.startTime, boundary.endTime)
    }

    private val policyConfigFlow =
        appSettingsDataStore?.taxPolicyConfigFlow ?: flowOf(TaxPolicyConfig())

    private val taxpayerTypeFlow =
        (appSettingsDataStore?.taxpayerTypeFlow ?: flowOf(TaxpayerType.SALARIED.name))
            .map { raw ->
                raw?.let { runCatching { TaxpayerType.valueOf(it) }.getOrNull() }
                    ?: TaxpayerType.SALARIED
            }

    private val activeFyTaxProvisionFlow = combine(
        activeFyTradesFlow,
        activeFyPrepaidTaxFlow,
        activeFyIncomeCategoriesFlow,
        activeFyTaxSpendingCategoriesFlow,
        taxTemplateRepository.activeProfileFlow
    ) { trades, prepaid, incomeCats, spendingCats, profile ->
        TaxPnlProvisionInputs(trades, prepaid, incomeCats, spendingCats, profile)
    }.combine(
        combine(policyConfigFlow, taxpayerTypeFlow, ::Pair)
    ) { inputs, (policyConfig, taxpayerType) ->
        val cg = UniversalCapitalGainsEngine.computeCapitalGains(
            inputs.trades,
            profile = inputs.profile
        )
        FiscalYearTaxRunner.run(
            profile = inputs.profile,
            policyConfig = policyConfig,
            incomeCats = inputs.incomeCats,
            spendingCats = inputs.spendingCats,
            prepaid = inputs.prepaid,
            capitalGainsSummary = cg,
            taxpayerType = taxpayerType
        ).assessment.totalTaxLiability
    }

    val categoryBreakdownUiState: StateFlow<TaxCategoryBreakdownUiState> = combine(
        activeFyIncomeCategoriesFlow,
        activeFyOperatingSpendingCategoriesFlow
    ) { income, operatingSpending ->
        TaxCategoryBreakdownUiState(
            incomeCategories = income.toImmutableList(),
            expenseCategories = operatingSpending.toImmutableList(),
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TaxCategoryBreakdownUiState(isLoading = true)
    )

    val pnlSummaryUiState: StateFlow<PnlSummaryUiState> = combine(
        fyBoundaryFlow,
        activeFyIncomeCategoriesFlow,
        activeFyOperatingExpenseExclDepFlow,
        activeFyDepreciationFlow,
        activeFyTaxProvisionFlow
    ) { boundary, incomeCats, operatingExpenseExclDep, depreciation, taxProvision ->
        val grossIncome = incomeCats.sumOf { it.totalAmount }
        val operatingExpenses = operatingExpenseExclDep
        val pbt = FinancialMathUtils.roundTo(grossIncome - operatingExpenses - depreciation, 2)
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

    fun onPreviousFiscalYear() {
        _fiscalYearOffset.update { it - 1 }
    }

    fun onNextFiscalYear() {
        _fiscalYearOffset.update { it + 1 }
    }

    private data class TaxPnlProvisionInputs(
        val trades: List<InvestmentTradeEntity>,
        val prepaid: PrepaidTaxTotalsTuple,
        val incomeCats: List<CategorySpendingTuple>,
        val spendingCats: List<CategorySpendingTuple>,
        val profile: TaxProfileModel
    )

    companion object {
        fun Factory(
            transactionRepository: TransactionRepository,
            investmentRepository: InvestmentRepository,
            taxTemplateRepository: TaxTemplateRepository,
            appSettingsDataStore: AppSettingsDataStore? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TaxPnlFlowsViewModel(
                    transactionRepository = transactionRepository,
                    investmentRepository = investmentRepository,
                    taxTemplateRepository = taxTemplateRepository,
                    appSettingsDataStore = appSettingsDataStore
                )
            }
        }
    }
}
