package com.fidluc.moneymanager.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.entity.AccountEntity
import com.fidluc.moneymanager.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.database.model.AccountType
import com.fidluc.moneymanager.database.model.EntryType
import com.fidluc.moneymanager.database.model.JournalWithLegs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class AccountDetailViewMode {
    DAY,
    MONTH
}

data class AccountCategorySlice(
    val categoryId: Long,
    val categoryName: String,
    val totalAmount: Double,
    val percentageOfTotal: Double,
    val isExpense: Boolean
)

data class AccountDetailUiState(
    val account: AccountEntity? = null,
    val balance: Double = 0.0,
    val viewMode: AccountDetailViewMode = AccountDetailViewMode.DAY,
    val selectedDateLabel: String = "",
    val selectedDateMillis: Long = System.currentTimeMillis(),
    val periodInflow: Double = 0.0,
    val periodOutflow: Double = 0.0,
    val transactions: List<JournalWithLegs> = emptyList(),
    val categorySlices: List<AccountCategorySlice> = emptyList(),
    val activeEnvelopes: List<EnvelopeEntity> = emptyList(),
    val otherAccounts: List<AccountEntity> = emptyList(),
    val expenseCategories: List<AccountEntity> = emptyList(),
    val isLoading: Boolean = true,
    val userMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDetailViewModel(
    val accountId: Long,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository
) : ViewModel() {

    private val dayFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

    private val _calendar = MutableStateFlow(Calendar.getInstance())
    private val _viewMode = MutableStateFlow(AccountDetailViewMode.DAY)
    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private val rangeFlow = combine(_calendar, _viewMode) { cal, mode ->
        Pair(cal, mode)
    }.flatMapLatest { (cal, mode) ->
        val startTime: Long
        val endTime: Long
        val label: String

        if (mode == AccountDetailViewMode.MONTH) {
            val monthCal = cal.clone() as Calendar
            monthCal.set(Calendar.DAY_OF_MONTH, 1)
            monthCal.set(Calendar.HOUR_OF_DAY, 0)
            monthCal.set(Calendar.MINUTE, 0)
            monthCal.set(Calendar.SECOND, 0)
            monthCal.set(Calendar.MILLISECOND, 0)
            startTime = monthCal.timeInMillis

            val endCal = monthCal.clone() as Calendar
            endCal.set(Calendar.DAY_OF_MONTH, endCal.getActualMaximum(Calendar.DAY_OF_MONTH))
            endCal.set(Calendar.HOUR_OF_DAY, 23)
            endCal.set(Calendar.MINUTE, 59)
            endCal.set(Calendar.SECOND, 59)
            endCal.set(Calendar.MILLISECOND, 999)
            endTime = endCal.timeInMillis

            label = monthFormat.format(monthCal.time)
        } else {
            val dayCal = cal.clone() as Calendar
            dayCal.set(Calendar.HOUR_OF_DAY, 0)
            dayCal.set(Calendar.MINUTE, 0)
            dayCal.set(Calendar.SECOND, 0)
            dayCal.set(Calendar.MILLISECOND, 0)
            startTime = dayCal.timeInMillis

            val endCal = dayCal.clone() as Calendar
            endCal.set(Calendar.HOUR_OF_DAY, 23)
            endCal.set(Calendar.MINUTE, 59)
            endCal.set(Calendar.SECOND, 59)
            endCal.set(Calendar.MILLISECOND, 999)
            endTime = endCal.timeInMillis

            label = dayFormat.format(dayCal.time)
        }

        combine(
            transactionRepository.observeTransactionsForAccountInRange(accountId, startTime, endTime, limit = 100),
            transactionRepository.observeAccountLegTotalInRange(accountId, EntryType.DEBIT, startTime, endTime),
            transactionRepository.observeAccountLegTotalInRange(accountId, EntryType.CREDIT, startTime, endTime)
        ) { txList, totalDebit, totalCredit ->
            Tuple5(mode, label, startTime, txList, Pair(totalDebit, totalCredit))
        }
    }

    val uiState: StateFlow<AccountDetailUiState> = combine(
        accountRepository.observeAccount(accountId),
        accountRepository.observeAccountBalance(accountId),
        rangeFlow,
        envelopeRepository.observeActiveEnvelopes(),
        accountRepository.observeAllActiveAccounts()
    ) { account, balanceTuple, (mode, dateLabel, dateMillis, txList, kpis), envelopes, allAccounts ->
        val allAccountsMap = allAccounts.associateBy { it.id }
        val slices = computeCategorySlices(accountId, txList, allAccountsMap)

        AccountDetailUiState(
            account = account,
            balance = balanceTuple?.currentBalance ?: 0.0,
            viewMode = mode,
            selectedDateLabel = dateLabel,
            selectedDateMillis = dateMillis,
            periodInflow = kpis.first,
            periodOutflow = kpis.second,
            transactions = txList,
            categorySlices = slices,
            activeEnvelopes = envelopes,
            otherAccounts = allAccounts.filter { it.id != accountId && (it.type == AccountType.ASSET || it.type == AccountType.LIABILITY) },
            expenseCategories = allAccounts.filter { it.type == AccountType.EXPENSE },
            isLoading = false,
            userMessage = _userMessage.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountDetailUiState()
    )

    fun setViewMode(mode: AccountDetailViewMode) {
        _viewMode.value = mode
    }

    fun onPreviousPeriod() {
        val newCal = _calendar.value.clone() as Calendar
        if (_viewMode.value == AccountDetailViewMode.MONTH) {
            newCal.add(Calendar.MONTH, -1)
        } else {
            newCal.add(Calendar.DAY_OF_YEAR, -1)
        }
        _calendar.value = newCal
    }

    fun onNextPeriod() {
        val newCal = _calendar.value.clone() as Calendar
        if (_viewMode.value == AccountDetailViewMode.MONTH) {
            newCal.add(Calendar.MONTH, 1)
        } else {
            newCal.add(Calendar.DAY_OF_YEAR, 1)
        }
        _calendar.value = newCal
    }

    fun onResetCurrentPeriod() {
        _calendar.value = Calendar.getInstance()
    }

    fun onSelectDate(timestampMillis: Long) {
        val newCal = Calendar.getInstance()
        newCal.timeInMillis = timestampMillis
        _calendar.value = newCal
    }

    private data class Tuple5<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )

    private fun computeCategorySlices(
        accountId: Long,
        txList: List<JournalWithLegs>,
        allAccountsMap: Map<Long, AccountEntity>
    ): List<AccountCategorySlice> {
        if (txList.isEmpty()) return emptyList()

        val categoryTotals = mutableMapOf<Long, Double>()
        for (tx in txList) {
            val otherLegs = tx.legs.filter { it.accountId != accountId }
            for (leg in otherLegs) {
                val targetAccount = allAccountsMap[leg.accountId]
                if (targetAccount != null && (targetAccount.type == AccountType.EXPENSE || targetAccount.type == AccountType.INCOME)) {
                    val current = categoryTotals.getOrDefault(targetAccount.id, 0.0)
                    categoryTotals[targetAccount.id] = current + leg.amount
                }
            }
        }

        val grandTotal = categoryTotals.values.sum().coerceAtLeast(0.01)

        return categoryTotals.mapNotNull { (catId, amount) ->
            val cat = allAccountsMap[catId] ?: return@mapNotNull null
            AccountCategorySlice(
                categoryId = catId,
                categoryName = cat.name,
                totalAmount = amount,
                percentageOfTotal = (amount / grandTotal) * 100.0,
                isExpense = cat.type == AccountType.EXPENSE
            )
        }.sortedByDescending { it.totalAmount }
    }

    fun transferToEnvelope(
        envelopeId: Long,
        categoryAccountId: Long,
        amount: Double,
        notes: String
    ) {
        viewModelScope.launch {
            try {
                transactionRepository.recordExpense(
                    amount = amount,
                    fromAccountId = accountId,
                    categoryAccountId = categoryAccountId,
                    envelopeId = envelopeId,
                    description = if (notes.isNotBlank()) notes else "Move to Envelope",
                    notes = notes
                )
                _userMessage.value = "Funds transferred to envelope successfully."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to transfer to envelope"
            }
        }
    }

    fun transferToAccount(
        targetAccountId: Long,
        amount: Double,
        notes: String
    ) {
        viewModelScope.launch {
            try {
                transactionRepository.recordTransfer(
                    amount = amount,
                    fromAccountId = accountId,
                    toAccountId = targetAccountId,
                    description = if (notes.isNotBlank()) notes else "Account Transfer",
                    notes = notes
                )
                _userMessage.value = "Transfer completed successfully."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to complete transfer"
            }
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val accountId: Long,
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val envelopeRepository: EnvelopeRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AccountDetailViewModel(accountId, accountRepository, transactionRepository, envelopeRepository) as T
        }
    }
}
