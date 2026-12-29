package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class CreateRecurringUiState(
    val assetAccounts: List<AccountEntity> = emptyList(),
    val creditCardAccounts: List<AccountEntity> = emptyList(),
    val expenseAccounts: List<AccountEntity> = emptyList(),
    val incomeAccounts: List<AccountEntity> = emptyList(),
    val categoryAccounts: List<AccountEntity> = emptyList(),
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val formalLoans: List<DebtLoanEntity> = emptyList(),
    val existingLinkedLoan: DebtLoanEntity? = null,
    val existingRule: RecurringTransactionEntity? = null,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false
)

class CreateRecurringTransactionViewModel(
    private val recurringRepo: RecurringTransactionRepository,
    private val accountRepo: AccountRepository,
    private val envelopeRepo: EnvelopeRepository,
    val initialRuleId: Long? = null,
    private val debtLoanRepo: DebtLoanRepository? = null
) : ViewModel() {

    private val _existingRule = MutableStateFlow<RecurringTransactionEntity?>(null)
    private val _existingLinkedLoan = MutableStateFlow<DebtLoanEntity?>(null)
    private val _isSaving = MutableStateFlow(false)
    private val _isSaved = MutableStateFlow(false)

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<CreateRecurringUiState> = combine(
        accountRepo.observeAllActiveAccounts(),
        envelopeRepo.observeActiveEnvelopes(),
        debtLoanRepo?.observeDebtsByType(DebtType.FORMAL_LOAN)
            ?: flowOf(emptyList<DebtLoanEntity>()),
        _existingLinkedLoan,
        _existingRule,
        _isSaving,
        _isSaved
    ) { args: Array<Any?> ->
        val accounts = args[0] as List<AccountEntity>
        val envelopes = args[1] as List<EnvelopeEntity>
        val formalLoans = args[2] as List<DebtLoanEntity>
        val existingLinkedLoan = args[3] as DebtLoanEntity?
        val existingRule = args[4] as RecurringTransactionEntity?
        val isSaving = args[5] as Boolean
        val isSaved = args[6] as Boolean

        val assetAccounts = ArrayList<AccountEntity>()
        val creditCardAccounts = ArrayList<AccountEntity>()
        val expenseAccounts = ArrayList<AccountEntity>()
        val incomeAccounts = ArrayList<AccountEntity>()
        val categoryAccounts = ArrayList<AccountEntity>()
        for (i in accounts.indices) {
            val acc = accounts[i]
            when (acc.type) {
                AccountType.ASSET -> {
                    if (!acc.isInternalSecurityAccount()) assetAccounts.add(acc)
                }

                AccountType.LIABILITY -> {
                    if (acc.subType == AccountSubType.CREDIT_CARD) {
                        creditCardAccounts.add(acc)
                    }
                }

                AccountType.EXPENSE -> {
                    expenseAccounts.add(acc)
                    categoryAccounts.add(acc)
                }

                AccountType.INCOME -> {
                    incomeAccounts.add(acc)
                    categoryAccounts.add(acc)
                }

                else -> {}
            }
        }
        CreateRecurringUiState(
            assetAccounts = assetAccounts,
            creditCardAccounts = creditCardAccounts,
            expenseAccounts = expenseAccounts,
            incomeAccounts = incomeAccounts,
            categoryAccounts = categoryAccounts,
            envelopes = envelopes,
            formalLoans = formalLoans,
            existingLinkedLoan = existingLinkedLoan,
            existingRule = existingRule,
            isSaving = isSaving,
            isSaved = isSaved
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CreateRecurringUiState()
    )

    private val _errorChannel = Channel<String>(Channel.BUFFERED)
    val errorMessage: Flow<String> = _errorChannel.receiveAsFlow()

    init {
        if (initialRuleId != null && initialRuleId > 0L) {
            viewModelScope.launch {
                val existing = recurringRepo.getRecurringById(initialRuleId)
                if (existing != null) {
                    val linkedLoanId = existing.debtLoanId
                    if (linkedLoanId != null && debtLoanRepo != null) {
                        _existingLinkedLoan.value = debtLoanRepo.getDebtLoanById(linkedLoanId)
                    }
                    _existingRule.value = existing
                }
            }
        }
    }

    fun saveRecurringRule(
        title: String,
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        envelopeId: Long?,
        frequency: RecurrenceFrequency,
        autoPost: Boolean,
        nextDueDate: Long = System.currentTimeMillis(),
        debtLoanId: Long? = null
    ) {
        if (title.isBlank()) {
            _errorChannel.trySend("Title cannot be blank")
            return
        }
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        if (!amount.isFinite() || !roundedAmount.isFinite() || roundedAmount <= 0.0) {
            _errorChannel.trySend("Amount must be greater than zero")
            return
        }
        if (fromAccountId <= 0L || toAccountId <= 0L) {
            _errorChannel.trySend("Please select both source and destination accounts")
            return
        }
        if (fromAccountId == toAccountId) {
            _errorChannel.trySend("Source and destination accounts must be different")
            return
        }
        if (debtLoanId != null && frequency != RecurrenceFrequency.MONTHLY) {
            _errorChannel.trySend("Loan-linked recurring rules require Monthly frequency for accurate amortization.")
            return
        }

        if (!_isSaving.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                if (debtLoanId != null && debtLoanRepo != null) {
                    val linkedLoan = debtLoanRepo.getDebtLoanById(debtLoanId)
                    if (linkedLoan == null || linkedLoan.accountId != toAccountId) {
                        _errorChannel.trySend("Destination account must match the linked loan account.")
                        return@launch
                    }
                }
                val existing = _existingRule.value
                if (existing != null) {
                    recurringRepo.updateRecurring(
                        existing.copy(
                            title = title.toStandardizedName(),
                            amount = roundedAmount,
                            fromAccountId = fromAccountId,
                            toAccountId = toAccountId,
                            envelopeId = envelopeId,
                            debtLoanId = debtLoanId,
                            frequency = frequency,
                            autoPost = autoPost,
                            nextDueDate = nextDueDate
                        )
                    )
                } else {
                    recurringRepo.createRecurring(
                        RecurringTransactionEntity(
                            title = title.toStandardizedName(),
                            amount = roundedAmount,
                            fromAccountId = fromAccountId,
                            toAccountId = toAccountId,
                            envelopeId = envelopeId,
                            debtLoanId = debtLoanId,
                            frequency = frequency,
                            autoPost = autoPost,
                            nextDueDate = nextDueDate,
                            isActive = true
                        )
                    )
                }
                _isSaved.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorChannel.trySend(e.message ?: "Failed to save recurring rule")
            } finally {
                _isSaving.value = false
            }
        }
    }

    companion object {
        fun Factory(
            recurringRepo: RecurringTransactionRepository,
            accountRepo: AccountRepository,
            envelopeRepo: EnvelopeRepository,
            initialRuleId: Long? = null,
            debtLoanRepo: DebtLoanRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CreateRecurringTransactionViewModel(
                    recurringRepo = recurringRepo,
                    accountRepo = accountRepo,
                    envelopeRepo = envelopeRepo,
                    initialRuleId = initialRuleId,
                    debtLoanRepo = debtLoanRepo
                )
            }
        }
    }
}

