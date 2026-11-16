package com.fidluc.moneymanager.feature.envelopes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.GoalRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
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
    private val goalRepository: GoalRepository
) : ViewModel() {

    private val monthTitleFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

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
        val monthTitle = monthTitleFormat.format(cal.time)

        val now = Calendar.getInstance()
        val isCurrentMonth = cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                cal.get(Calendar.MONTH) == now.get(Calendar.MONTH)

        val totalDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dayProgressText = if (isCurrentMonth) {
            "Day ${now.get(Calendar.DAY_OF_MONTH)} of $totalDays"
        } else {
            "Full Month"
        }

        // Current month date bounds (calculated from single clone)
        val curCal = (cal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startCurrent = curCal.timeInMillis
        curCal.set(Calendar.DAY_OF_MONTH, totalDays)
        curCal.set(Calendar.HOUR_OF_DAY, 23)
        curCal.set(Calendar.MINUTE, 59)
        curCal.set(Calendar.SECOND, 59)
        curCal.set(Calendar.MILLISECOND, 999)
        val endCurrent = curCal.timeInMillis

        // Previous month date bounds (calculated from single clone)
        val prevCal = (cal.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startPrev = prevCal.timeInMillis
        val prevTotalDays = prevCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        prevCal.set(Calendar.DAY_OF_MONTH, prevTotalDays)
        prevCal.set(Calendar.HOUR_OF_DAY, 23)
        prevCal.set(Calendar.MINUTE, 59)
        prevCal.set(Calendar.SECOND, 59)
        prevCal.set(Calendar.MILLISECOND, 999)
        val endPrev = prevCal.timeInMillis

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
    }.flowOn(Dispatchers.Default)

    // --- Option B: Discrete StateFlows exposed directly ---

    val momTrendsState: StateFlow<TrendsTabUiState> = trendsDataFlow
        .map { data ->
            TrendsTabUiState(
                trendsData = data,
                isLoading = false
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = TrendsTabUiState(isLoading = true)
        )

    val trendsTabUiState: StateFlow<TrendsTabUiState> = momTrendsState

    val envelopesState: StateFlow<EnvelopesTabUiState> =
        combine(
            envelopeRepository.observeEnvelopeBalances(),
            accountRepository.observeTotalLiquidCash()
        ) { list, liquidCash ->
            val totalAllocated = list.sumOf { it.currentBalance }
            val unallocated = liquidCash - totalAllocated
            EnvelopesTabUiState(
                envelopes = list,
                totalAvailable = totalAllocated,
                totalAllocated = list.sumOf { it.totalAllocated },
                totalSpent = list.sumOf { it.totalSpent },
                totalLiquidCash = liquidCash,
                unallocatedCash = unallocated,
                isLoading = false
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = EnvelopesTabUiState(isLoading = true)
        )

    val envelopesTabUiState: StateFlow<EnvelopesTabUiState> = envelopesState

    val goalsState: StateFlow<GoalsTabUiState> = combine(
        goalRepository.observeActiveGoals(),
        envelopeRepository.observeEnvelopeBalances()
    ) { goals, envBalances ->
        val envBalanceMap = envBalances.associate { it.envelopeId to it.currentBalance }
        val updatedGoals = goals.map { goal ->
            if (goal.envelopeId != null && envBalanceMap.containsKey(goal.envelopeId)) {
                val envBal = (envBalanceMap[goal.envelopeId] ?: 0.0).coerceAtLeast(0.0)
                val currentSaved = goal.savedAmount.coerceAtLeast(envBal)
                goal.copy(
                    savedAmount = currentSaved,
                    isCompleted = goal.isCompleted || (goal.targetAmount > 0.0 && currentSaved >= goal.targetAmount)
                )
            } else {
                goal
            }
        }
        GoalsTabUiState(
            goals = updatedGoals,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = GoalsTabUiState(isLoading = true)
    )

    val goalsTabUiState: StateFlow<GoalsTabUiState> = goalsState

    val rulesState: StateFlow<RulesTabUiState> = envelopeRepository.observeActiveRules()
        .map { list ->
            RulesTabUiState(
                rules = list,
                isLoading = false
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = RulesTabUiState(isLoading = true)
        )

    val rulesTabUiState: StateFlow<RulesTabUiState> = rulesState

    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    val isLoading: StateFlow<Boolean> = combine(
        envelopesState,
        momTrendsState,
        rulesState,
        goalsState
    ) { envelopes, trends, rules, goals ->
        envelopes.isLoading || trends.isLoading || rules.isLoading || goals.isLoading
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = true
    )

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
                _userMessage.value = "Allocated $amount to envelope successfully."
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
                _userMessage.value = "Transferred $amount between envelopes successfully."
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

    fun deleteRule(rule: EnvelopeRuleEntity) {
        viewModelScope.launch {
            try {
                envelopeRepository.deleteRule(rule)
                _userMessage.value = "Allocation rule deleted."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to delete rule"
            }
        }
    }

    fun observeEnvelopeTransactions(envelopeId: Long) =
        envelopeRepository.observeEnvelopeTransactions(envelopeId)

    fun deleteGoal(goal: GoalEntity) {
        viewModelScope.launch {
            try {
                goalRepository.deleteGoal(goal)
                _userMessage.value = "Goal deleted."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to delete goal"
            }
        }
    }

    fun toggleGoalCompleted(goal: GoalEntity) {
        viewModelScope.launch {
            try {
                goalRepository.setGoalCompleted(goal.id, !goal.isCompleted)
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to update goal"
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
        private val goalRepository: GoalRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EnvelopesViewModel(
                envelopeRepository = envelopeRepository,
                accountRepository = accountRepository,
                transactionRepository = transactionRepository,
                goalRepository = goalRepository
            ) as T
        }
    }
}
