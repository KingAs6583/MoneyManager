package com.fidluc.moneymanager.feature.tax

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.feature.tax.engine.UniversalCapitalGainsEngine
import com.fidluc.moneymanager.feature.tax.engine.UniversalTaxEngine
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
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
    taxTemplateRepository: TaxTemplateRepository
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

    private val activeFyDepreciationFlow = fyBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeDepreciationTotalBetween(boundary.startTime, boundary.endTime)
    }

    private val activeFyTaxProvisionFlow = combine(
        fyBoundaryFlow,
        taxTemplateRepository.activeProfileFlow
    ) { boundary, profile -> boundary to profile }
        .flatMapLatest { (boundary, profile) ->
            combine(
                activeFyIncomeCategoriesFlow,
                activeFySpendingCategoriesFlow,
                investmentRepository.observeTradesBetween(boundary.startTime, boundary.endTime),
                transactionRepository.observePrepaidTaxTotalsBetween(
                    boundary.startTime,
                    boundary.endTime
                )
            ) { incomeCats, spendingCats, trades, prepaid ->
                val grossIncome = incomeCats.sumOf { it.totalAmount }
                val allowableDeductions = if (profile.allowItemizedDeductions) {
                    extractAutoTaxDeductions(spendingCats, incomeCats).totalAllowable
                } else {
                    0.0
                }
                val cg = UniversalCapitalGainsEngine.computeCapitalGains(trades, profile = profile)
                UniversalTaxEngine.calculateTax(
                    grossIncome = grossIncome,
                    allowableDeductions = allowableDeductions,
                    capitalGainsTax = cg.totalCapitalGainsTax,
                    prepaidCredits = prepaid.tdsWithheld + prepaid.advanceTaxPaid,
                    profile = profile
                ).totalTaxLiability
            }
        }

    val categoryBreakdownUiState: StateFlow<TaxCategoryBreakdownUiState> = combine(
        activeFyIncomeCategoriesFlow,
        activeFySpendingCategoriesFlow
    ) { income, spending ->
        TaxCategoryBreakdownUiState(
            incomeCategories = income.toImmutableList(),
            expenseCategories = spending.toImmutableList(),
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
        activeFySpendingCategoriesFlow,
        activeFyDepreciationFlow,
        activeFyTaxProvisionFlow
    ) { boundary, incomeCats, spendingCats, depreciation, taxProvision ->
        val grossIncome = incomeCats.sumOf { it.totalAmount }
        val operatingExpenses = spendingCats.sumOf { it.totalAmount }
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

    companion object {
        fun Factory(
            transactionRepository: TransactionRepository,
            investmentRepository: InvestmentRepository,
            taxTemplateRepository: TaxTemplateRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TaxPnlFlowsViewModel(
                    transactionRepository = transactionRepository,
                    investmentRepository = investmentRepository,
                    taxTemplateRepository = taxTemplateRepository
                )
            }
        }
    }
}
