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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class LoanDetailUiState(
    val summary: DebtLoanSummaryTuple? = null,
    val linkedAsset: AssetHoldingEntity? = null,
    val bankAccounts: List<AccountEntity> = emptyList(),
    val expenseCategories: List<AccountEntity> = emptyList(),
    val expenseAccountIds: Set<Long> = emptySet(),
    val repaymentHistory: List<JournalWithLegs> = emptyList(),
    val totalPrincipalRepaid: Double = 0.0,
    val totalInterestPaid: Double = 0.0,
    val amortizationProgress: Float = 0.0f,
    val ownerNetEquity: Double = 0.0,
    val isLoading: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class LoanDetailViewModel(
    private val debtLoanId: Long,
    private val debtLoanRepository: DebtLoanRepository,
    private val accountRepository: AccountRepository,
    private val assetRepository: AssetRepository
) : ViewModel() {

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private val summaryFlow: Flow<DebtLoanSummaryTuple?> = debtLoanRepository
        .observeDebtLoanSummaries()
        .map { list -> list.firstOrNull { it.id == debtLoanId } }

    private val linkedAssetWithSchedulesFlow = summaryFlow
        .flatMapLatest { summary ->
            val assetId = summary?.assetId
            if (assetId != null && assetId > 0L) {
                assetRepository.observeAssetWithSchedules(assetId)
            } else {
                flowOf(null)
            }
        }

    private val historyFlow: Flow<List<JournalWithLegs>> = summaryFlow
        .flatMapLatest { summary ->
            val accId = summary?.accountId
            if (accId != null && accId > 0L) {
                debtLoanRepository.observeRepaymentHistory(accId)
            } else {
                flowOf(emptyList())
            }
        }

    val uiState: StateFlow<LoanDetailUiState> = combine(
        summaryFlow,
        linkedAssetWithSchedulesFlow,
        accountRepository.observeAccountsByType(AccountType.ASSET),
        accountRepository.observeAccountsByType(AccountType.EXPENSE),
        historyFlow
    ) { summary, assetWithSchedules, assets, expenses, history ->
        if (summary == null) {
            LoanDetailUiState(isLoading = false)
        } else {
            val eligibleBanks = assets.filter {
                it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH
            }
            val principalRepaid =
                (summary.principalAmount - summary.currentBalance).coerceAtLeast(0.0)
            val amortizationProg = if (summary.principalAmount > 0.0) {
                (principalRepaid / summary.principalAmount).toFloat().coerceIn(0f, 1f)
            } else 1f

            val expenseAccountIds = expenses.map { it.id }.toSet()
            val totalInterestPaid = history.sumOf { journalWithLegs ->
                journalWithLegs.legs
                    .filter { it.entryType == EntryType.DEBIT && it.accountId in expenseAccountIds }
                    .sumOf { it.amount }
            }

            val now = System.currentTimeMillis()
            val currentBookValue = assetWithSchedules?.let { aws ->
                val pastSchedules = aws.schedules.filter { it.periodTimestamp <= now }
                val latest = pastSchedules.maxByOrNull { it.periodTimestamp }
                latest?.bookValue ?: aws.asset.purchaseCost
            } ?: 0.0

            val ownerNetEquity = if (assetWithSchedules != null) {
                currentBookValue - summary.currentBalance
            } else 0.0

            LoanDetailUiState(
                summary = summary,
                linkedAsset = assetWithSchedules?.asset,
                bankAccounts = eligibleBanks,
                expenseCategories = expenses,
                expenseAccountIds = expenseAccountIds,
                repaymentHistory = history,
                totalPrincipalRepaid = principalRepaid,
                totalInterestPaid = totalInterestPaid,
                amortizationProgress = amortizationProg,
                ownerNetEquity = ownerNetEquity,
                isLoading = false
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LoanDetailUiState(isLoading = true)
    )

    fun recordLoanEmiRepayment(
        principalAmount: Double,
        interestAmount: Double,
        interestExpenseAccountId: Long?,
        bankAccountId: Long,
        notes: String = ""
    ) {
        val currentSummary = uiState.value.summary ?: return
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
                _userMessage.value = "EMI repayment recorded successfully."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record EMI repayment"
            }
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    companion object {
        @Suppress("FunctionName")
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
