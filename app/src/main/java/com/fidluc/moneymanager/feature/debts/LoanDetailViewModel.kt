package com.fidluc.moneymanager.feature.debts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class LoanCoreUiState(
    val summary: DebtLoanSummaryTuple? = null,
    val linkedAsset: AssetHoldingEntity? = null,
    val totalPrincipalRepaid: Double = 0.0,
    val amortizationProgress: Float = 0.0f,
    val ownerNetEquity: Double = 0.0,
    val isLoading: Boolean = false
)

@Immutable
data class LoanRepaymentUiState(
    val repaymentHistory: List<JournalWithLegs> = emptyList(),
    val totalInterestPaid: Double = 0.0
)

@OptIn(ExperimentalCoroutinesApi::class)
class LoanDetailViewModel(
    private val debtLoanId: Long,
    private val debtLoanRepository: DebtLoanRepository,
    accountRepository: AccountRepository,
    private val assetRepository: AssetRepository
) : ViewModel() {

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val summaryFlow: Flow<DebtLoanSummaryTuple?> = debtLoanRepository
        .observeDebtLoanSummaries()
        .map { list -> list.firstOrNull { it.id == debtLoanId } }
        .distinctUntilChanged()

    private val linkedAssetWithSchedulesFlow = summaryFlow
        .map { it?.assetId }
        .distinctUntilChanged()
        .flatMapLatest { assetId ->
            if (assetId != null && assetId > 0L) {
                assetRepository.observeAssetWithSchedules(assetId)
            } else {
                flowOf(null)
            }
        }

    private val historyFlow: Flow<List<JournalWithLegs>> = summaryFlow
        .map { it?.accountId }
        .distinctUntilChanged()
        .flatMapLatest { accId ->
            if (accId != null && accId > 0L) {
                debtLoanRepository.observeRepaymentHistory(accId)
            } else {
                flowOf(emptyList())
            }
        }

    private val expenseCategoriesFlow: Flow<List<AccountEntity>> =
        accountRepository.observeAccountsByType(AccountType.EXPENSE)

    private val interestExpenseIdsFlow: Flow<Set<Long>> = expenseCategoriesFlow
        .map { expenses ->
            expenses
                .filter { it.name.contains("interest", ignoreCase = true) }
                .map { it.id }
                .toSet()
        }
        .distinctUntilChanged()

    val loanCoreState: StateFlow<LoanCoreUiState> = combine(
        summaryFlow,
        linkedAssetWithSchedulesFlow
    ) { summary, assetWithSchedules ->
        if (summary == null) {
            LoanCoreUiState(isLoading = false)
        } else {
            val principalRepaid =
                (summary.principalAmount - summary.currentBalance).coerceAtLeast(0.0)
            val amortizationProg = if (summary.principalAmount > 0.0) {
                (principalRepaid / summary.principalAmount).toFloat().coerceIn(0f, 1f)
            } else 1f

            val currentBookValue = assetWithSchedules?.let { aws ->
                val executedSchedules = aws.schedules.filter { it.isExecuted }
                val latest = executedSchedules.maxByOrNull { it.periodIndex }
                latest?.bookValue ?: aws.asset.purchaseCost
            } ?: 0.0

            val ownerNetEquity = if (assetWithSchedules != null) {
                currentBookValue - summary.currentBalance
            } else 0.0

            LoanCoreUiState(
                summary = summary,
                linkedAsset = assetWithSchedules?.asset,
                totalPrincipalRepaid = principalRepaid,
                amortizationProgress = amortizationProg,
                ownerNetEquity = ownerNetEquity,
                isLoading = false
            )
        }
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = LoanCoreUiState(isLoading = true)
        )

    val repaymentState: StateFlow<LoanRepaymentUiState> = combine(
        historyFlow,
        interestExpenseIdsFlow
    ) { history, interestExpenseIds ->
        val totalInterestPaid = history
            .filter { !it.journal.isVoided && it.journal.reversalOfId == null }
            .sumOf { journalWithLegs ->
                journalWithLegs.legs
                    .filter { leg ->
                        leg.entryType == EntryType.DEBIT &&
                                (leg.accountId in interestExpenseIds ||
                                        leg.notes.contains("interest", ignoreCase = true)) &&
                                !leg.notes.contains("foreclosure", ignoreCase = true) &&
                                !leg.notes.contains("frictional", ignoreCase = true)
                    }
                    .sumOf { it.amount }
            }
        LoanRepaymentUiState(
            repaymentHistory = history,
            totalInterestPaid = totalInterestPaid
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = LoanRepaymentUiState()
        )

    val eligibleBanks: StateFlow<List<AccountEntity>> = accountRepository
        .observeAccountsByType(AccountType.ASSET)
        .map { assets ->
            assets.filter {
                it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH
            }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val expenseCategories: StateFlow<List<AccountEntity>> = expenseCategoriesFlow
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val expenseAccountIds: StateFlow<Set<Long>> = expenseCategoriesFlow
        .map { expenses -> expenses.map { it.id }.toSet() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptySet()
        )

    fun recordLoanEmiRepayment(
        principalAmount: Double,
        interestAmount: Double,
        interestExpenseAccountId: Long?,
        bankAccountId: Long,
        notes: String = ""
    ) {
        val currentSummary = loanCoreState.value.summary ?: return
        viewModelScope.launch {
            try {
                debtLoanRepository.recordLoanEmiRepayment(
                    debtId = currentSummary.id,
                    loanAccountId = currentSummary.accountId,
                    principalAmount = principalAmount,
                    interestAmount = interestAmount,
                    interestExpenseAccountId = interestExpenseAccountId,
                    bankAccountId = bankAccountId,
                    notes = notes
                )
                _userMessage.trySend("EMI repayment recorded successfully.")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to record EMI repayment")
            }
        }
    }

    companion object {
        fun Factory(
            debtLoanId: Long,
            debtLoanRepository: DebtLoanRepository,
            accountRepository: AccountRepository,
            assetRepository: AssetRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LoanDetailViewModel(
                    debtLoanId = debtLoanId,
                    debtLoanRepository = debtLoanRepository,
                    accountRepository = accountRepository,
                    assetRepository = assetRepository
                )
            }
        }
    }
}
