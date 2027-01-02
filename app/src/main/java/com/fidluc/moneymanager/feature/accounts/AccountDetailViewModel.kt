package com.fidluc.moneymanager.feature.accounts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.core.utils.launchGuardedMutation
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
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
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class AccountDetailViewMode {
    DAY,
    MONTH,
    ALL_TIME
}

enum class AccountSliceGroup(val title: String) {
    EXPENSES("Expenses"),
    INCOME("Income"),
    PEOPLE_P2P("People / P2P"),
    TRANSFERS_AND_LOANS("Transfers & Loans")
}

enum class AccountFlowRange {
    FY,
    ALL_MONTHS
}

@Immutable
data class AccountCategorySlice(
    val categoryId: Long,
    val categoryName: String,
    val totalAmount: Double,
    val percentageOfTotal: Double,
    val isExpense: Boolean,
    val group: AccountSliceGroup = if (isExpense) AccountSliceGroup.EXPENSES else AccountSliceGroup.INCOME,
    val subTypeLabel: String = "",
    val isOutflow: Boolean = isExpense,
    val directionLabel: String = "",
    val directionKey: String = "NET"
)

@Immutable
data class AccountCategorySliceSection(
    val group: AccountSliceGroup,
    val totalAmount: Double,
    val items: ImmutableList<AccountCategorySlice> = persistentListOf(),
    val totalIn: Double = 0.0,
    val totalOut: Double = 0.0
)

@Immutable
data class AccountMonthlyFlowRow(
    val monthKey: String,
    val monthLabel: String,
    val primaryIn: Double,
    val primaryOut: Double,
    val netDelta: Double,
    val closingBalance: Double
)

@Immutable
data class AccountMonthlyFlowTabUiState(
    val range: AccountFlowRange = AccountFlowRange.FY,
    val fyLabel: String = "",
    val isLiability: Boolean = false,
    val rows: ImmutableList<AccountMonthlyFlowRow> = persistentListOf(),
    val isLoading: Boolean = false
)

@Immutable
data class AccountDetailHeaderUiState(
    val account: AccountEntity? = null,
    val balance: Double = 0.0,
    val viewMode: AccountDetailViewMode = AccountDetailViewMode.DAY,
    val selectedDateLabel: String = "",
    val selectedDateMillis: Long = System.currentTimeMillis(),
    val periodInflow: Double = 0.0,
    val periodOutflow: Double = 0.0,
    val openingBalance: Double = 0.0,
    val closingBalance: Double = 0.0,
    val showCarryOver: Boolean = false,
    val isLoading: Boolean = false,
    val isPersonAccount: Boolean = false,
    val isCreditCard: Boolean = false,
    val isLoanAccount: Boolean = false,
    val creditLimit: Double = 0.0,
    val availableCredit: Double = 0.0,
    val creditUtilizationPercent: Double = 0.0,
    val billingCycleDay: Int = 0,
    val paymentDueDay: Int = 0
)

@Immutable
data class AccountTransactionsTabUiState(
    val transactions: ImmutableList<JournalWithLegs> = persistentListOf(),
    val accountMap: ImmutableMap<Long, AccountEntity> = persistentMapOf(),
    val runningBalances: ImmutableMap<Long, Double> = persistentMapOf(),
    val hasMore: Boolean = false,
    val isLoading: Boolean = false
)

@Immutable
data class AccountCategorySlicesTabUiState(
    val categorySlices: ImmutableList<AccountCategorySlice> = persistentListOf(),
    val sections: ImmutableList<AccountCategorySliceSection> = persistentListOf(),
    val isLoading: Boolean = false
)

@Immutable
data class AccountAuxiliaryPickersUiState(
    val activeEnvelopes: ImmutableList<EnvelopeEntity> = persistentListOf(),
    val otherAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val payFromBankAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val expenseCategories: ImmutableList<AccountEntity> = persistentListOf()
)


private data class SliceDateRange(
    val startTime: Long,
    val endTime: Long
)

private data class PeriodQueryKey(
    val mode: AccountDetailViewMode,
    val startTime: Long,
    val endTime: Long,
    val label: String
)

private data class PeriodSummaryData(
    val mode: AccountDetailViewMode,
    val label: String,
    val startTime: Long,
    val totalDebit: Double,
    val totalCredit: Double,
    val openingBalance: Double
)

private data class TransactionsQueryKey(
    val mode: AccountDetailViewMode,
    val startTime: Long,
    val endTime: Long,
    val allTimeLimit: Int
)

private data class TransactionsQueryData(
    val transactions: ImmutableList<JournalWithLegs>,
    val openingBalance: Double,
    val hasMore: Boolean
)

private data class FlowQueryKey(
    val range: AccountFlowRange,
    val startTime: Long,
    val endTime: Long,
    val isLiability: Boolean,
    val fyLabel: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDetailViewModel(
    val accountId: Long,
    accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository,
    dateFormatPatternFlow: Flow<String> = flowOf("dd MMM yyyy"),
    private val fyStartMonthFlow: Flow<FiscalYearStartMonth> = flowOf(FiscalYearStartMonth.APRIL)
) : ViewModel() {

    private val dateFormatPatternDistinct = dateFormatPatternFlow.distinctUntilChanged()

    private val _calendar = MutableStateFlow(Calendar.getInstance())
    private val _viewMode = MutableStateFlow(AccountDetailViewMode.DAY)
    private val _allTimeLimit = MutableStateFlow(200)
    private val _flowRange = MutableStateFlow(AccountFlowRange.FY)
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()
    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()
    private var hasAutoSelectedPersonMode = false

    init {
        viewModelScope.launch {
            val account = accountRepository.observeAccount(accountId).first { it != null }
            if (!hasAutoSelectedPersonMode && account != null) {
                hasAutoSelectedPersonMode = true
                val isPerson = account.subType == AccountSubType.RECEIVABLE ||
                        account.subType == AccountSubType.PAYABLE
                if (isPerson && _viewMode.value == AccountDetailViewMode.DAY) {
                    _viewMode.value = AccountDetailViewMode.MONTH
                }
            }
        }
    }

    fun loadMoreTransactions() {
        _allTimeLimit.value += 200
    }

    private fun resolvePeriodRange(
        cal: Calendar,
        mode: AccountDetailViewMode,
        dayPattern: String = "dd MMM yyyy"
    ): Triple<Long, Long, String> = when (mode) {
        AccountDetailViewMode.ALL_TIME -> Triple(0L, Long.MAX_VALUE, "All Time")

        AccountDetailViewMode.MONTH -> {
            val monthCal = (cal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = (monthCal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            Triple(
                monthCal.timeInMillis,
                endCal.timeInMillis,
                DateUtils.formatDate(
                    monthCal.timeInMillis,
                    DateUtils.MONTH_YEAR_FORMAT,
                    Locale.getDefault()
                )
            )
        }

        AccountDetailViewMode.DAY -> {
            val dayCal = (cal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = (dayCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            Triple(
                dayCal.timeInMillis,
                endCal.timeInMillis,
                DateUtils.formatDate(dayCal.timeInMillis, dayPattern)
            )
        }
    }

    private val periodQueryKeyFlow =
        combine(
            _calendar,
            _viewMode,
            dateFormatPatternDistinct
        ) { cal, mode, dayPattern ->
            val (startTime, endTime, label) = resolvePeriodRange(cal, mode, dayPattern)
            PeriodQueryKey(mode, startTime, endTime, label)
        }.distinctUntilChanged().shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            replay = 1
        )

    private val periodSummaryFlow = periodQueryKeyFlow.flatMapLatest { key ->
        val openingFlow = if (key.mode == AccountDetailViewMode.ALL_TIME) {
            flowOf(0.0)
        } else {
            transactionRepository.observeAccountSignedBalanceBefore(accountId, key.startTime)
        }
        combine(
            openingFlow,
            transactionRepository.observeAccountLegTotalInRange(
                accountId,
                EntryType.DEBIT,
                key.startTime,
                key.endTime
            ),
            transactionRepository.observeAccountLegTotalInRange(
                accountId,
                EntryType.CREDIT,
                key.startTime,
                key.endTime
            )
        ) { openingBal, totalDebit, totalCredit ->
            PeriodSummaryData(
                mode = key.mode,
                label = key.label,
                startTime = key.startTime,
                totalDebit = totalDebit,
                totalCredit = totalCredit,
                openingBalance = openingBal
            )
        }
    }

    private val transactionsQueryFlow =
        combine(periodQueryKeyFlow, _allTimeLimit) { key, allTimeLimit ->
            TransactionsQueryKey(
                mode = key.mode,
                startTime = key.startTime,
                endTime = key.endTime,
                allTimeLimit = allTimeLimit
            )
        }.distinctUntilChanged().flatMapLatest { key ->
            val queryLimit =
                if (key.mode == AccountDetailViewMode.ALL_TIME) key.allTimeLimit else Int.MAX_VALUE
            val txFlow = transactionRepository.observeTransactionsForAccountInRange(
                accountId,
                key.startTime,
                key.endTime,
                limit = queryLimit
            )
            txFlow.flatMapLatest { txs ->
                val hasMore = key.mode == AccountDetailViewMode.ALL_TIME && txs.size >= queryLimit
                val openingFlow = if (key.mode == AccountDetailViewMode.ALL_TIME) {
                    if (txs.size < queryLimit) {
                        flowOf(0.0)
                    } else {
                        val oldest = txs.minWithOrNull(
                            compareBy<JournalWithLegs> { it.journal.timestamp }.thenBy { it.journal.id }
                        )
                        if (oldest == null) {
                            flowOf(0.0)
                        } else {
                            transactionRepository.observeAccountSignedBalanceBefore(
                                accountId = accountId,
                                beforeTimestamp = oldest.journal.timestamp,
                                beforeJournalId = oldest.journal.id
                            )
                        }
                    }
                } else {
                    transactionRepository.observeAccountSignedBalanceBefore(
                        accountId,
                        key.startTime
                    )
                }
                openingFlow.map { openingBal ->
                    TransactionsQueryData(
                        transactions = txs.toImmutableList(),
                        openingBalance = openingBal,
                        hasMore = hasMore
                    )
                }
            }
        }

    private val accountFlow = accountRepository.observeAccount(accountId)
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            replay = 1
        )

    // --- Sliced Flows (Option B: Isolated StateFlows with WhileSubscribed(5000L)) ---

    val headerUiState: StateFlow<AccountDetailHeaderUiState> = combine(
        accountFlow,
        accountRepository.observeAccountBalance(accountId),
        periodSummaryFlow
    ) { account, balanceTuple, periodData ->
        val balance = balanceTuple?.currentBalance ?: 0.0
        val subType = account?.subType
        val isPerson = subType == AccountSubType.RECEIVABLE || subType == AccountSubType.PAYABLE
        val isCc = subType == AccountSubType.CREDIT_CARD
        val isLoan = subType == AccountSubType.LOAN
        val limit = account?.creditLimit ?: 0.0
        val available = if (isCc) (limit - balance).coerceAtLeast(0.0) else 0.0
        val utilPct =
            if (isCc && limit > 0.0) ((balance / limit) * 100.0).coerceIn(0.0, 100.0) else 0.0

        val showCarryOver = periodData.mode != AccountDetailViewMode.ALL_TIME
        val periodDelta = if (account?.type == AccountType.LIABILITY) {
            periodData.totalCredit - periodData.totalDebit
        } else {
            periodData.totalDebit - periodData.totalCredit
        }
        val opening = FinancialMathUtils.roundFiat(periodData.openingBalance)
        val closing = FinancialMathUtils.roundFiat(opening + periodDelta)

        AccountDetailHeaderUiState(
            account = account,
            balance = balance,
            viewMode = periodData.mode,
            selectedDateLabel = periodData.label,
            selectedDateMillis = periodData.startTime,
            periodInflow = periodData.totalDebit,
            periodOutflow = periodData.totalCredit,
            openingBalance = opening,
            closingBalance = closing,
            showCarryOver = showCarryOver,
            isLoading = false,
            isPersonAccount = isPerson,
            isCreditCard = isCc,
            isLoanAccount = isLoan,
            creditLimit = limit,
            availableCredit = available,
            creditUtilizationPercent = utilPct,
            billingCycleDay = account?.billingCycleDay ?: 0,
            paymentDueDay = account?.paymentDueDay ?: 0
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountDetailHeaderUiState(isLoading = true)
    )

    val transactionsTabUiState: StateFlow<AccountTransactionsTabUiState> = combine(
        transactionsQueryFlow,
        accountRepository.observeAllAccountsIncludingArchived(),
        accountFlow
    ) { periodData, allAccounts, account ->
        val txList = periodData.transactions
        val runningMap = mutableMapOf<Long, Double>()
        var running = periodData.openingBalance
        val isLiability = account?.type == AccountType.LIABILITY
        txList.sortedWith(
            compareBy<JournalWithLegs> { it.journal.timestamp }.thenBy { it.journal.id }
        ).forEach { jwl ->
            for (leg in jwl.legs) {
                if (leg.accountId == accountId) {
                    val delta = if (isLiability) {
                        if (leg.entryType == EntryType.CREDIT) leg.amount else -leg.amount
                    } else {
                        if (leg.entryType == EntryType.DEBIT) leg.amount else -leg.amount
                    }
                    running += delta
                }
            }
            runningMap[jwl.journal.id] = FinancialMathUtils.roundFiat(running)
        }

        AccountTransactionsTabUiState(
            transactions = txList,
            accountMap = allAccounts.associateBy { it.id }.toImmutableMap(),
            runningBalances = runningMap.toImmutableMap(),
            hasMore = periodData.hasMore,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountTransactionsTabUiState(isLoading = true)
    )

    private val categorySlicesTransactionsFlow = combine(_calendar, _viewMode) { cal, mode ->
        val (startTime, endTime, _) = resolvePeriodRange(cal, mode)
        SliceDateRange(startTime = startTime, endTime = endTime)
    }.distinctUntilChanged().flatMapLatest { range ->
        transactionRepository.observeAccountCategorySlicesInRange(
            accountId = accountId,
            startTime = range.startTime,
            endTime = range.endTime
        )
    }

    val categorySlicesTabUiState: StateFlow<AccountCategorySlicesTabUiState> =
        combine(
            categorySlicesTransactionsFlow,
            accountFlow.map { it?.type }.distinctUntilChanged()
        ) { tuples, viewedAccountType ->
            val isViewedLiability = viewedAccountType == AccountType.LIABILITY
            val groupedTuples = tuples.groupBy { row ->
                when {
                    row.accountType == AccountType.EXPENSE.name -> AccountSliceGroup.EXPENSES
                    row.accountType == AccountType.INCOME.name -> AccountSliceGroup.INCOME
                    row.accountSubType == AccountSubType.RECEIVABLE.name ||
                            row.accountSubType == AccountSubType.PAYABLE.name -> AccountSliceGroup.PEOPLE_P2P

                    else -> AccountSliceGroup.TRANSFERS_AND_LOANS
                }
            }

            val sections = AccountSliceGroup.entries.mapNotNull { group ->
                val rows = groupedTuples[group].orEmpty()
                if (rows.isEmpty()) return@mapNotNull null
                val isGrossDirectionGroup =
                    group == AccountSliceGroup.PEOPLE_P2P ||
                            group == AccountSliceGroup.TRANSFERS_AND_LOANS
                val totalOut = if (isGrossDirectionGroup) {
                    var sum = 0.0
                    for (r in rows) {
                        if (r.directionKey == "OUT") sum += abs(r.totalAmount)
                    }
                    sum
                } else 0.0
                val totalIn = if (isGrossDirectionGroup) {
                    var sum = 0.0
                    for (r in rows) {
                        if (r.directionKey != "OUT") sum += abs(r.totalAmount)
                    }
                    sum
                } else 0.0
                val sectionGrossTotal = rows.sumOf { abs(it.totalAmount) }
                val sectionTotal = sectionGrossTotal.coerceAtLeast(0.01)
                val sectionDisplayTotal = if (isGrossDirectionGroup) {
                    sectionGrossTotal
                } else {
                    rows.sumOf { it.totalAmount }
                }
                val items = rows
                    .sortedByDescending { abs(it.totalAmount) }
                    .map { row ->
                        val isExpenseType = row.accountType == AccountType.EXPENSE.name
                        val isIncomeType = row.accountType == AccountType.INCOME.name
                        val isOutflow = when {
                            isExpenseType -> row.totalAmount >= 0.0
                            isIncomeType -> row.totalAmount < 0.0
                            else -> row.directionKey == "OUT"
                        }
                        val directionLabel = when {
                            isExpenseType -> if (row.totalAmount < 0.0) "Refund" else ""
                            isIncomeType -> if (row.totalAmount < 0.0) "Chargeback" else ""
                            isOutflow -> "Paid to"
                            isViewedLiability -> "Paid from"
                            else -> "Received from"
                        }
                        val subTypeLabel = if (isExpenseType || isIncomeType) {
                            ""
                        } else {
                            formatSliceSubTypeLabel(row.accountType, row.accountSubType)
                        }
                        val denominator = if (isGrossDirectionGroup) {
                            (if (isOutflow) totalOut else totalIn).coerceAtLeast(0.01)
                        } else {
                            sectionTotal
                        }
                        AccountCategorySlice(
                            categoryId = row.categoryId,
                            categoryName = row.categoryName,
                            totalAmount = row.totalAmount,
                            percentageOfTotal = (abs(row.totalAmount) / denominator) * 100.0,
                            isExpense = isOutflow,
                            group = group,
                            subTypeLabel = subTypeLabel,
                            isOutflow = isOutflow,
                            directionLabel = directionLabel,
                            directionKey = row.directionKey
                        )
                    }
                    .toImmutableList()
                AccountCategorySliceSection(
                    group = group,
                    totalAmount = sectionDisplayTotal,
                    items = items,
                    totalIn = totalIn,
                    totalOut = totalOut
                )
            }.toImmutableList()

            val allSlices = sections.flatMap { it.items }.toImmutableList()
            AccountCategorySlicesTabUiState(
                categorySlices = allSlices,
                sections = sections,
                isLoading = false
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AccountCategorySlicesTabUiState(isLoading = true)
        )

    private val monthlyFlowQueryKeyFlow = combine(
        _flowRange,
        fyStartMonthFlow.distinctUntilChanged(),
        accountFlow.map { it?.type }.distinctUntilChanged()
    ) { range, fyStartMonth, accountType ->
        val fyContext = FiscalYearContext(fyStartMonth)
        val now = System.currentTimeMillis()
        val fyLabel = fyContext.getFiscalYearLabel(now)
        val (startTime, endTime) = if (range == AccountFlowRange.FY) {
            fyContext.getFiscalYearRange(now)
        } else {
            0L to Long.MAX_VALUE
        }
        FlowQueryKey(
            range = range,
            startTime = startTime,
            endTime = endTime,
            isLiability = accountType == AccountType.LIABILITY,
            fyLabel = fyLabel
        )
    }.distinctUntilChanged()

    val monthlyFlowTabUiState: StateFlow<AccountMonthlyFlowTabUiState> =
        monthlyFlowQueryKeyFlow.flatMapLatest { key ->
            val openingFlow = if (key.range == AccountFlowRange.ALL_MONTHS) {
                flowOf(0.0)
            } else {
                transactionRepository.observeAccountSignedBalanceBefore(accountId, key.startTime)
            }
            combine(
                openingFlow,
                transactionRepository.observeAccountMonthlyFlowInRange(
                    accountId = accountId,
                    startTime = key.startTime,
                    endTime = key.endTime
                )
            ) { openingBalance, tuples ->
                var runningBalance = openingBalance
                val cal = Calendar.getInstance()
                val ascendingRows = ArrayList<AccountMonthlyFlowRow>(tuples.size)
                for (tuple in tuples) {
                    val primaryIn = if (key.isLiability) tuple.selfCredit else tuple.selfDebit
                    val primaryOut = if (key.isLiability) tuple.selfDebit else tuple.selfCredit
                    val delta = FinancialMathUtils.roundFiat(primaryIn - primaryOut)
                    runningBalance += delta
                    val closing = FinancialMathUtils.roundFiat(runningBalance)
                    ascendingRows.add(
                        AccountMonthlyFlowRow(
                            monthKey = tuple.monthKey,
                            monthLabel = formatMonthKeyLabel(tuple.monthKey, cal),
                            primaryIn = FinancialMathUtils.roundFiat(primaryIn),
                            primaryOut = FinancialMathUtils.roundFiat(primaryOut),
                            netDelta = delta,
                            closingBalance = closing
                        )
                    )
                }
                ascendingRows.reverse()
                AccountMonthlyFlowTabUiState(
                    range = key.range,
                    fyLabel = key.fyLabel,
                    isLiability = key.isLiability,
                    rows = ascendingRows.toImmutableList(),
                    isLoading = false
                )
            }
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AccountMonthlyFlowTabUiState(isLoading = true)
        )

    private fun formatMonthKeyLabel(monthKey: String, scratchCal: Calendar): String {
        val parts = monthKey.split('-')
        if (parts.size != 2) return monthKey
        val year = parts[0].toIntOrNull() ?: return monthKey
        val month1Based = parts[1].toIntOrNull() ?: return monthKey
        if (month1Based !in 1..12) return monthKey
        scratchCal.clear()
        scratchCal.set(year, month1Based - 1, 1, 0, 0, 0)
        return DateUtils.formatDate(scratchCal.timeInMillis, "MMM yyyy", Locale.getDefault())
    }

    private fun formatSliceSubTypeLabel(accountType: String, accountSubType: String): String =
        when (accountSubType) {
            AccountSubType.BANK.name -> "Bank"
            AccountSubType.CASH.name -> "Cash / Wallet"
            AccountSubType.CREDIT_CARD.name -> "Credit Card"
            AccountSubType.LOAN.name -> "Loan"
            AccountSubType.BROKERAGE.name -> "Broker"
            AccountSubType.SECURITY_HOLDING.name -> "Security"
            AccountSubType.PHYSICAL_ASSET.name -> "Physical Asset"
            AccountSubType.RECEIVABLE.name -> "Receivable"
            AccountSubType.PAYABLE.name -> "Payable"
            AccountSubType.CAPITAL.name -> "Equity"
            else -> accountType.lowercase().replaceFirstChar { it.uppercase() }
        }

    val auxiliaryPickersUiState: StateFlow<AccountAuxiliaryPickersUiState> = combine(
        envelopeRepository.observeActiveEnvelopes(),
        accountRepository.observeAllActiveAccounts()
    ) { envelopes, allAccounts ->
        val filteredOthers = allAccounts.filter { acc ->
            acc.id != accountId &&
                    !acc.isInternalSecurityAccount() &&
                    (acc.type == AccountType.ASSET || acc.type == AccountType.LIABILITY) &&
                    acc.subType != AccountSubType.RECEIVABLE &&
                    acc.subType != AccountSubType.PAYABLE
        }
        val liquidBanks = allAccounts.filter { acc ->
            acc.id != accountId &&
                    !acc.isInternalSecurityAccount() &&
                    acc.type == AccountType.ASSET &&
                    (acc.subType == AccountSubType.BANK || acc.subType == AccountSubType.CASH)
        }
        AccountAuxiliaryPickersUiState(
            activeEnvelopes = envelopes.toImmutableList(),
            otherAccounts = filteredOthers.toImmutableList(),
            payFromBankAccounts = liquidBanks.toImmutableList(),
            expenseCategories = allAccounts.filter { it.type == AccountType.EXPENSE }
                .toImmutableList()
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountAuxiliaryPickersUiState()
    )


    fun setViewMode(mode: AccountDetailViewMode) {
        _viewMode.value = mode
    }

    fun setFlowRange(range: AccountFlowRange) {
        _flowRange.value = range
    }

    fun jumpToMonth(monthKey: String) {
        val parts = monthKey.split('-')
        if (parts.size != 2) return
        val year = parts[0].toIntOrNull() ?: return
        val month1Based = parts[1].toIntOrNull() ?: return
        if (month1Based !in 1..12) return
        val cal = Calendar.getInstance().apply {
            clear()
            set(year, month1Based - 1, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        _calendar.value = cal
        _viewMode.value = AccountDetailViewMode.MONTH
    }

    fun onPreviousPeriod() {
        if (_viewMode.value == AccountDetailViewMode.ALL_TIME) return
        val newCal = _calendar.value.clone() as Calendar
        if (_viewMode.value == AccountDetailViewMode.MONTH) {
            newCal.add(Calendar.MONTH, -1)
        } else {
            newCal.add(Calendar.DAY_OF_YEAR, -1)
        }
        _calendar.value = newCal
    }

    fun onNextPeriod() {
        if (_viewMode.value == AccountDetailViewMode.ALL_TIME) return
        val newCal = _calendar.value.clone() as Calendar
        if (_viewMode.value == AccountDetailViewMode.MONTH) {
            newCal.add(Calendar.MONTH, 1)
        } else {
            newCal.add(Calendar.DAY_OF_YEAR, 1)
        }
        _calendar.value = newCal
    }

    fun buildShareableStatementText(currencySymbol: String): String {
        val state = headerUiState.value
        val accName = state.account?.name ?: "Contact"
        val isPayable = state.account?.subType == AccountSubType.PAYABLE
        val receivableSigned = if (isPayable) -state.balance else state.balance
        val positionText = when {
            abs(receivableSigned) <= 0.005 -> "Settled in Full (${currencySymbol}0.00)"
            receivableSigned > 0.0 -> "Owes You: $currencySymbol${
                FinancialMathUtils.formatCurrency(
                    receivableSigned
                )
            }"

            else -> "You Owe: $currencySymbol${FinancialMathUtils.formatCurrency(-receivableSigned)}"
        }
        return """
            Statement with $accName
            Status: $positionText
            Period: ${state.selectedDateLabel}
            Inflow: $currencySymbol${FinancialMathUtils.formatCurrency(state.periodInflow)}
            Outflow: $currencySymbol${FinancialMathUtils.formatCurrency(state.periodOutflow)}
            
            Generated via Money Manager
        """.trimIndent()
    }

    fun onSelectDate(timestampMillis: Long) {
        val newCal = Calendar.getInstance()
        newCal.timeInMillis = timestampMillis
        _calendar.value = newCal
    }

    private val saveGuard = SingleFlightGuard()

    private fun runSavingAction(
        onError: ((String) -> Unit)?,
        onSuccess: () -> Unit,
        fallbackError: String,
        action: suspend () -> String
    ) {
        launchGuardedMutation(
            guard = saveGuard,
            userMessage = _userMessage,
            errorMessage = fallbackError,
            onStart = { _isSaving.value = true },
            onFinish = { _isSaving.value = false },
            onSuccess = onSuccess,
            onError = onError,
            block = action
        )
    }

    fun transferToEnvelope(
        envelopeId: Long,
        amount: Double,
        notes: String,
        onError: ((String) -> Unit)? = null,
        onSuccess: () -> Unit = {}
    ) = runSavingAction(
        onError = onError,
        onSuccess = onSuccess,
        fallbackError = "Failed to allocate funds to envelope"
    ) {
        require(envelopeId > 0L) { "Please select an envelope." }
        require(amount.isFinite() && amount > 0.0) { "Amount must be greater than zero." }
        envelopeRepository.allocateFunds(
            envelopeId = envelopeId,
            amount = amount,
            notes = notes.ifBlank { "Allocated from account" }
        )
        "Funds allocated to envelope successfully."
    }

    fun transferToAccount(
        targetAccountId: Long,
        amount: Double,
        notes: String,
        onError: ((String) -> Unit)? = null,
        onSuccess: () -> Unit = {}
    ) = runSavingAction(
        onError = onError,
        onSuccess = onSuccess,
        fallbackError = "Failed to complete transfer"
    ) {
        require(targetAccountId > 0L) { "Please select a destination account." }
        require(amount.isFinite() && amount > 0.0) { "Transfer amount must be greater than zero." }
        transactionRepository.recordTransfer(
            amount = amount,
            fromAccountId = accountId,
            toAccountId = targetAccountId,
            description = notes.ifBlank { "Account Transfer" },
            notes = notes
        )
        "Transfer completed successfully."
    }

    fun payCreditCardBill(
        fromBankAccountId: Long,
        amount: Double,
        notes: String,
        onError: ((String) -> Unit)? = null,
        onSuccess: () -> Unit = {}
    ) = runSavingAction(
        onError = onError,
        onSuccess = onSuccess,
        fallbackError = "Failed to record card bill payment"
    ) {
        require(fromBankAccountId > 0L) { "Please select a source bank or cash account." }
        require(amount.isFinite() && amount > 0.0) { "Payment amount must be greater than zero." }
        transactionRepository.recordTransfer(
            amount = amount,
            fromAccountId = fromBankAccountId,
            toAccountId = accountId,
            description = notes.ifBlank { "Credit Card Bill Payment" },
            notes = notes
        )
        "Card bill payment recorded successfully."
    }

    companion object {
        fun Factory(
            accountId: Long,
            accountRepository: AccountRepository,
            transactionRepository: TransactionRepository,
            envelopeRepository: EnvelopeRepository,
            dateFormatPatternFlow: Flow<String> = flowOf("dd MMM yyyy"),
            fyStartMonthFlow: Flow<FiscalYearStartMonth> = flowOf(FiscalYearStartMonth.APRIL)
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AccountDetailViewModel(
                    accountId,
                    accountRepository,
                    transactionRepository,
                    envelopeRepository,
                    dateFormatPatternFlow,
                    fyStartMonthFlow
                )
            }
        }
    }
}
