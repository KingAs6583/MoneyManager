package com.fidluc.moneymanager.feature.debts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.core.utils.launchGuardedMutation
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn

data class CounterpartyOption(
    val accountId: Long,
    val name: String,
    val debtType: DebtType,
    val currentBalance: Double
)

/**
 * ViewModel orchestrating Personal Lending & Borrowing workflows and Institutional Bank Loans,
 * ensuring automatic double-entry journal creation and native balance aggregation.
 */
class DebtLoanViewModel(
    private val debtLoanRepository: DebtLoanRepository,
    accountRepository: AccountRepository,
    assetRepository: AssetRepository? = null
) : ViewModel() {

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val saveGuard = SingleFlightGuard()
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving

    val counterpartyOptions: StateFlow<ImmutableList<CounterpartyOption>> = combine(
        debtLoanRepository.observeDebtLoanSummaries(),
        accountRepository.observeAllActiveAccounts()
    ) { summaries, accounts ->
        val options = mutableListOf<CounterpartyOption>()
        val seenAccountIds = mutableSetOf<Long>()

        for (s in summaries) {
            options.add(
                CounterpartyOption(
                    accountId = s.accountId,
                    name = s.counterpartyName,
                    debtType = s.debtType,
                    currentBalance = s.currentBalance
                )
            )
            seenAccountIds.add(s.accountId)
        }

        for (a in accounts) {
            if (a.id !in seenAccountIds) {
                when (a.subType) {
                    AccountSubType.RECEIVABLE -> {
                        val cleanName = a.name
                            .removePrefix("Lent: ")
                            .removePrefix("Receivable: ")
                            .trim()
                        options.add(
                            CounterpartyOption(
                                accountId = a.id,
                                name = cleanName,
                                debtType = DebtType.LENT_TO_OTHER,
                                currentBalance = 0.0
                            )
                        )
                    }

                    AccountSubType.PAYABLE -> {
                        val cleanName = a.name
                            .removePrefix("Owe: ")
                            .removePrefix("Payable: ")
                            .trim()
                        options.add(
                            CounterpartyOption(
                                accountId = a.id,
                                name = cleanName,
                                debtType = DebtType.BORROWED_FROM_OTHER,
                                currentBalance = 0.0
                            )
                        )
                    }

                    AccountSubType.LOAN -> {
                        val cleanName = a.name.removePrefix("Loan: ").trim()
                        options.add(
                            CounterpartyOption(
                                accountId = a.id,
                                name = cleanName,
                                debtType = DebtType.FORMAL_LOAN,
                                currentBalance = 0.0
                            )
                        )
                    }

                    else -> Unit
                }
            }
        }
        options.distinctBy { it.debtType to it.name.lowercase() }.toImmutableList()
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = persistentListOf()
        )

    val bankAccountsUiState: StateFlow<DebtLoanBankAccountsUiState> =
        accountRepository.observeAccountsByType(AccountType.ASSET)
            .map { assetAccounts ->
                val liquidAccounts = assetAccounts.filter {
                    it.subType == AccountSubType.BANK ||
                            it.subType == AccountSubType.CASH
                }
                DebtLoanBankAccountsUiState(
                    bankAccounts = liquidAccounts.ifEmpty { assetAccounts }.toImmutableList(),
                    isLoading = false
                )
            }.flowOn(Dispatchers.Default).stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DebtLoanBankAccountsUiState(isLoading = true)
            )

    val activeAssets: StateFlow<List<AssetHoldingEntity>> =
        (assetRepository?.observeActiveAssets() ?: flowOf(emptyList()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )

    fun createLoan(
        counterpartyName: String,
        debtType: DebtType,
        amount: Double,
        bankAccountId: Long,
        startDate: Long = System.currentTimeMillis(),
        dueDate: Long? = null,
        interestRate: Double = 0.0,
        notes: String = "",
        existingAccountId: Long? = null,
        tenureMonths: Int? = null,
        emiAmount: Double? = null,
        paymentDueDay: Int? = null,
        assetId: Long? = null,
        isOpeningBalance: Boolean = false,
        openingRemainingAmount: Double? = null,
        interestType: InterestCalculationType = InterestCalculationType.REDUCING,
        isDirectToSeller: Boolean = false,
        directAssetAccountId: Long? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        launchGuardedMutation(
            guard = saveGuard,
            userMessage = _userMessage,
            errorMessage = "Failed to record loan",
            onStart = { _isSaving.value = true },
            onFinish = { _isSaving.value = false },
            onSuccess = onSuccess
        ) {
            debtLoanRepository.createLoanWithLedgerEntry(
                counterpartyName = counterpartyName,
                debtType = debtType,
                amount = amount,
                bankAccountId = bankAccountId,
                startDate = startDate,
                dueDate = dueDate,
                interestRate = interestRate,
                notes = notes,
                existingAccountId = existingAccountId,
                tenureMonths = tenureMonths,
                emiAmount = emiAmount,
                paymentDueDay = paymentDueDay,
                assetId = assetId,
                isOpeningBalance = isOpeningBalance,
                openingRemainingAmount = openingRemainingAmount,
                interestType = interestType,
                isDirectToSeller = isDirectToSeller,
                directAssetAccountId = directAssetAccountId
            )
            when (debtType) {
                DebtType.LENT_TO_OTHER -> "Lent to $counterpartyName recorded."
                DebtType.FORMAL_LOAN -> "Loan from $counterpartyName recorded."
                else -> "Borrowed from $counterpartyName recorded."
            }
        }
    }

    suspend fun getDebtLoanById(id: Long) = debtLoanRepository.getDebtLoanById(id)

    suspend fun getDebtLoanByAccountId(accountId: Long) =
        debtLoanRepository.getDebtLoanByAccountId(accountId)

    fun updateLoan(
        debtId: Long,
        counterpartyName: String,
        dueDate: Long?,
        interestRate: Double,
        notes: String,
        tenureMonths: Int? = null,
        paymentDueDay: Int? = null,
        emiAmount: Double? = null,
        assetId: Long? = null,
        interestType: InterestCalculationType? = null,
        clearAssetLink: Boolean = false,
        clearTenureMonths: Boolean = false,
        clearPaymentDueDay: Boolean = false,
        clearEmiAmount: Boolean = false,
        onSuccess: (() -> Unit)? = null
    ) {
        launchGuardedMutation(
            guard = saveGuard,
            userMessage = _userMessage,
            errorMessage = "Failed to update loan",
            onStart = { _isSaving.value = true },
            onFinish = { _isSaving.value = false },
            onSuccess = onSuccess
        ) {
            debtLoanRepository.updateDebtLoanDetails(
                debtId = debtId,
                counterpartyName = counterpartyName,
                dueDate = dueDate,
                interestRate = interestRate,
                notes = notes,
                tenureMonths = tenureMonths,
                paymentDueDay = paymentDueDay,
                emiAmount = emiAmount,
                assetId = assetId,
                interestType = interestType,
                clearAssetLink = clearAssetLink,
                clearTenureMonths = clearTenureMonths,
                clearPaymentDueDay = clearPaymentDueDay,
                clearEmiAmount = clearEmiAmount
            )
            "Loan for $counterpartyName updated successfully."
        }
    }

    companion object {
        fun Factory(
            debtLoanRepository: DebtLoanRepository,
            accountRepository: AccountRepository,
            assetRepository: AssetRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                DebtLoanViewModel(
                    debtLoanRepository,
                    accountRepository,
                    assetRepository
                )
            }
        }
    }
}
