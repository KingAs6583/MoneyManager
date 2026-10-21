package com.fidluc.moneymanager.feature.envelopes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.database.model.AccountType
import com.fidluc.moneymanager.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.database.model.RuleType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * ViewModel managing virtual envelopes, bucket allocations, inter-envelope transfers,
 * automated income distribution rules, and Month-over-Month financial intelligence trends.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EnvelopesViewModel(
    private val envelopeRepository: EnvelopeRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val appSettingsDataStore: AppSettingsDataStore
) : ViewModel() {

    private val _userMessage = MutableStateFlow<String?>(null)

    private val _selectedCalendar = MutableStateFlow(
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    )

    fun onPreviousMonth() {
        val next = (_selectedCalendar.value.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }
        _selectedCalendar.value = next
    }

    fun onNextMonth() {
        val next = (_selectedCalendar.value.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
        }
        _selectedCalendar.value = next
    }

    fun onCurrentMonth() {
        _selectedCalendar.value = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private val trendsDataFlow = _selectedCalendar.flatMapLatest { cal ->
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val monthTitle = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)

        val now = Calendar.getInstance()
        val isCurrentMonth = cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                cal.get(Calendar.MONTH) == now.get(Calendar.MONTH)

        val totalDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dayProgressText = if (isCurrentMonth) {
            "Day ${now.get(Calendar.DAY_OF_MONTH)} of $totalDays"
        } else {
            "Full Month"
        }

        // Current month date bounds
        val startCurrent = (cal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endCurrent = (cal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, totalDays)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        // Previous month date bounds
        val prevCal = (cal.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }
        val prevTotalDays = prevCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val startPrev = (prevCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endPrev = (prevCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, prevTotalDays)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        combine(
            transactionRepository.observeDailyCashFlowBetween(startCurrent, endCurrent),
            transactionRepository.observeDailyCashFlowBetween(startPrev, endPrev),
            transactionRepository.observeCategorySpendingBetween(startCurrent, endCurrent),
            transactionRepository.observeCategorySpendingBetween(startPrev, endPrev),
            accountRepository.observeCreditCardUtilization()
        ) { currentFlows, prevFlows, currentCats, prevCats, ccList ->
            val curIncome = currentFlows.sumOf { it.incomeAmount }
            val curExpense = currentFlows.sumOf { it.expenseAmount }
            val curNet = curIncome - curExpense

            val prevIncome = prevFlows.sumOf { it.incomeAmount }
            val prevExpense = prevFlows.sumOf { it.expenseAmount }
            val prevNet = prevIncome - prevExpense

            val isEmpty = curIncome == 0.0 && curExpense == 0.0

            // Savings rate calculations
            val curSavingsRate = if (curIncome <= 0.0) {
                if (curExpense > 0.0) -100.0 else 0.0
            } else {
                (curNet / curIncome) * 100.0
            }

            val prevSavingsRate = if (prevIncome <= 0.0) {
                if (prevExpense > 0.0) -100.0 else 0.0
            } else {
                (prevNet / prevIncome) * 100.0
            }

            // MoM Deltas
            val incomeDelta = if (prevIncome == 0.0) {
                if (curIncome > 0.0) 100.0 else null
            } else {
                ((curIncome - prevIncome) / prevIncome) * 100.0
            }

            val expenseDelta = if (prevExpense == 0.0) {
                if (curExpense > 0.0) 100.0 else null
            } else {
                ((curExpense - prevExpense) / prevExpense) * 100.0
            }

            val savingsRateDeltaPts = curSavingsRate - prevSavingsRate

            // Top 5 Expense Categories comparison
            val prevCatMap = prevCats.associate { it.categoryId to it.totalAmount }
            val topCategories = currentCats.take(5).map { cur ->
                val prevAmount = prevCatMap[cur.categoryId] ?: 0.0
                val delta = if (prevAmount == 0.0) {
                    if (cur.totalAmount > 0.0) 100.0 else null
                } else {
                    ((cur.totalAmount - prevAmount) / prevAmount) * 100.0
                }
                CategoryTrendItem(
                    categoryId = cur.categoryId,
                    categoryName = cur.categoryName,
                    currentAmount = cur.totalAmount,
                    previousAmount = prevAmount,
                    deltaPercent = delta,
                    isNew = prevAmount == 0.0
                )
            }

            // Credit Card Aggregate Utilization
            val cardsWithLimits = ccList.filter { it.creditLimit > 0.0 }
            val ccAggregate = if (cardsWithLimits.isNotEmpty()) {
                val totalLim = cardsWithLimits.sumOf { it.creditLimit }
                val totalBal = cardsWithLimits.sumOf { it.currentBalance.coerceAtLeast(0.0) }
                val utilPct = if (totalLim > 0.0) (totalBal / totalLim) * 100.0 else 0.0
                CreditCardAggregateUtilization(
                    hasCards = true,
                    totalLimit = totalLim,
                    totalUsed = totalBal,
                    utilizationPercent = utilPct
                )
            } else {
                CreditCardAggregateUtilization(hasCards = false)
            }

            MonthTrendsData(
                selectedYear = year,
                selectedMonth = month,
                monthTitle = monthTitle,
                isCurrentMonth = isCurrentMonth,
                dayProgressText = dayProgressText,
                isEmptyMonth = isEmpty,
                currentIncome = curIncome,
                currentExpense = curExpense,
                currentNet = curNet,
                currentSavingsRate = curSavingsRate,
                previousIncome = prevIncome,
                previousExpense = prevExpense,
                previousNet = prevNet,
                previousSavingsRate = prevSavingsRate,
                incomeDeltaPercent = incomeDelta,
                expenseDeltaPercent = expenseDelta,
                savingsRateDeltaPoints = savingsRateDeltaPts,
                topCategories = topCategories,
                creditCardUtilization = ccAggregate
            )
        }
    }

    val uiState: StateFlow<EnvelopesUiState> = combine(
        envelopeRepository.observeEnvelopeBalances(),
        envelopeRepository.observeActiveRules(),
        accountRepository.observeAccountBalances(),
        accountRepository.observeNetWorth(),
        appSettingsDataStore.privacyModeFlow,
        trendsDataFlow,
        _userMessage
    ) { flows ->
        @Suppress("UNCHECKED_CAST")
        val envelopes = flows[0] as List<EnvelopeBalanceTuple>
        @Suppress("UNCHECKED_CAST")
        val rules = flows[1] as List<EnvelopeRuleEntity>
        @Suppress("UNCHECKED_CAST")
        val accounts = flows[2] as List<AccountBalanceTuple>
        val netWorth = flows[3] as Double
        val privacyMode = flows[4] as PrivacyScalerMode
        val trendsData = flows[5] as MonthTrendsData
        val message = flows[6] as String?

        val totalAvailable = envelopes.sumOf { it.currentBalance }
        val totalAllocated = envelopes.sumOf { it.totalAllocated }
        val totalSpent = envelopes.sumOf { it.totalSpent }

        val totalAssets = accounts
            .filter { it.accountType == AccountType.ASSET }
            .sumOf { it.currentBalance }

        val totalLiabilities = accounts
            .filter { it.accountType == AccountType.LIABILITY }
            .sumOf { it.currentBalance }

        EnvelopesUiState(
            netWorth = netWorth,
            totalAssets = totalAssets,
            totalLiabilities = totalLiabilities,
            privacyMode = privacyMode,
            envelopes = envelopes,
            totalAvailable = totalAvailable,
            totalAllocated = totalAllocated,
            totalSpent = totalSpent,
            rules = rules,
            trendsData = trendsData,
            isLoading = false,
            userMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = EnvelopesUiState()
    )

    fun toggleMaskUnmask() {
        viewModelScope.launch {
            val current = uiState.value.privacyMode
            val next = if (current == PrivacyScalerMode.NORMAL) PrivacyScalerMode.MASKED else PrivacyScalerMode.NORMAL
            appSettingsDataStore.setPrivacyMode(next)
        }
    }

    fun createEnvelope(
        name: String,
        targetMonthlyBudget: Double = 0.0,
        colorHex: String = "#10B981",
        iconName: String = "wallet"
    ) {
        viewModelScope.launch {
            try {
                envelopeRepository.createEnvelope(
                    name = name.trim(),
                    targetMonthlyBudget = targetMonthlyBudget,
                    colorHex = colorHex,
                    iconName = iconName
                )
                _userMessage.value = "Virtual Envelope '$name' created."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to create envelope"
            }
        }
    }

    fun allocateFunds(
        envelopeId: Long,
        amount: Double,
        notes: String = "Manual allocation"
    ) {
        viewModelScope.launch {
            try {
                envelopeRepository.allocateFunds(
                    envelopeId = envelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.value = "Allocated ₹$amount to envelope."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Allocation failed"
            }
        }
    }

    fun transferBetweenEnvelopes(
        fromEnvelopeId: Long,
        toEnvelopeId: Long,
        amount: Double,
        notes: String = "Manual envelope reallocation"
    ) {
        viewModelScope.launch {
            try {
                envelopeRepository.transferBetweenEnvelopes(
                    fromEnvelopeId = fromEnvelopeId,
                    toEnvelopeId = toEnvelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.value = "Transferred ₹$amount between envelopes."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Transfer failed"
            }
        }
    }

    fun createAllocationRule(
        envelopeId: Long,
        ruleType: RuleType,
        allocationValue: Double,
        priority: Int = 0
    ) {
        viewModelScope.launch {
            try {
                envelopeRepository.saveRule(
                    EnvelopeRuleEntity(
                        envelopeId = envelopeId,
                        ruleType = ruleType,
                        allocationValue = allocationValue,
                        priority = priority
                    )
                )
                _userMessage.value = "Allocation rule created."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to create rule"
            }
        }
    }

    fun clearMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val envelopeRepository: EnvelopeRepository,
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val appSettingsDataStore: AppSettingsDataStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EnvelopesViewModel(
                envelopeRepository = envelopeRepository,
                accountRepository = accountRepository,
                transactionRepository = transactionRepository,
                appSettingsDataStore = appSettingsDataStore
            ) as T
        }
    }
}
