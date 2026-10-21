package com.fidluc.moneymanager.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.model.AccountSubType
import com.fidluc.moneymanager.database.model.AccountType
import com.fidluc.moneymanager.database.model.EnvelopeBalanceTuple
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountCategoryHubUiState(
    val netWorth: Double = 0.0,
    val totalAssets: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val privacyMode: com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode = com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode.NORMAL,
    val financialAccountNodes: List<AccountTreeNode> = emptyList(),
    val expenseCategoryNodes: List<AccountTreeNode> = emptyList(),
    val incomeCategoryNodes: List<AccountTreeNode> = emptyList(),
    val envelopes: List<EnvelopeBalanceTuple> = emptyList(),
    val isLoading: Boolean = false,
    val userMessage: String? = null
)

class AccountCategoryHubViewModel(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository,
    private val appSettingsDataStore: com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
) : ViewModel() {

    private val _userMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<AccountCategoryHubUiState> = combine(
        accountRepository.observeHierarchicalTree(AccountType.ASSET),
        accountRepository.observeHierarchicalTree(AccountType.LIABILITY),
        accountRepository.observeHierarchicalTree(AccountType.EXPENSE),
        accountRepository.observeHierarchicalTree(AccountType.INCOME),
        envelopeRepository.observeEnvelopeBalances(),
        accountRepository.observeAccountBalances(),
        accountRepository.observeNetWorth(),
        appSettingsDataStore.privacyModeFlow,
        _userMessage
    ) { flows ->
        @Suppress("UNCHECKED_CAST")
        val assets = flows[0] as List<AccountTreeNode>
        @Suppress("UNCHECKED_CAST")
        val liabilities = flows[1] as List<AccountTreeNode>
        @Suppress("UNCHECKED_CAST")
        val expenseCats = flows[2] as List<AccountTreeNode>
        @Suppress("UNCHECKED_CAST")
        val incomeCats = flows[3] as List<AccountTreeNode>
        @Suppress("UNCHECKED_CAST")
        val envs = flows[4] as List<EnvelopeBalanceTuple>
        @Suppress("UNCHECKED_CAST")
        val accountBalances = flows[5] as List<com.fidluc.moneymanager.database.model.AccountBalanceTuple>
        val netWorth = flows[6] as Double
        val privacyMode = flows[7] as com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
        val msg = flows[8] as String?

        val totalAssets = accountBalances
            .filter { it.accountType == AccountType.ASSET }
            .sumOf { it.currentBalance }

        val totalLiabilities = accountBalances
            .filter { it.accountType == AccountType.LIABILITY }
            .sumOf { it.currentBalance }

        AccountCategoryHubUiState(
            netWorth = netWorth,
            totalAssets = totalAssets,
            totalLiabilities = totalLiabilities,
            privacyMode = privacyMode,
            financialAccountNodes = assets + liabilities,
            expenseCategoryNodes = expenseCats,
            incomeCategoryNodes = incomeCats,
            envelopes = envs,
            isLoading = false,
            userMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountCategoryHubUiState()
    )

    fun toggleMaskUnmask() {
        viewModelScope.launch {
            val current = uiState.value.privacyMode
            val next = if (current == com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode.NORMAL) {
                com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode.MASKED
            } else {
                com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode.NORMAL
            }
            appSettingsDataStore.setPrivacyMode(next)
        }
    }

    fun createAccount(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        initialBalance: Double,
        creditLimit: Double = 0.0,
        billingCycleDay: Int = 1,
        paymentDueDay: Int = 1,
        currency: String = "INR",
        notes: String = ""
    ) {
        viewModelScope.launch {
            val newAccountId = accountRepository.createAccount(
                name = name,
                type = type,
                subType = subType,
                currency = currency
            )

            // Update metadata if needed
            val created = accountRepository.getAccountById(newAccountId)
            if (created != null && (creditLimit > 0.0 || billingCycleDay != 1 || notes.isNotBlank())) {
                accountRepository.updateAccount(
                    created.copy(
                        creditLimit = creditLimit,
                        billingCycleDay = billingCycleDay,
                        paymentDueDay = paymentDueDay,
                        notes = notes
                    )
                )
            }

            if (initialBalance > 0.0) {
                val accounts = accountRepository.observeAccountsByType(AccountType.EQUITY).first()
                val equityId = accounts.firstOrNull { it.name.contains("Opening Balances Equity", ignoreCase = true) }?.id
                    ?: accounts.firstOrNull()?.id ?: 1L

                transactionRepository.recordOpeningBalance(
                    amount = initialBalance,
                    accountId = newAccountId,
                    openingEquityAccountId = equityId,
                    accountName = name
                )
            }

            _userMessage.value = "Account \"$name\" created successfully"
        }
    }

    fun updateAccount(
        accountId: Long,
        name: String,
        type: AccountType,
        subType: AccountSubType,
        creditLimit: Double,
        billingCycleDay: Int,
        paymentDueDay: Int,
        notes: String
    ) {
        viewModelScope.launch {
            val existing = accountRepository.getAccountById(accountId)
            if (existing != null) {
                accountRepository.updateAccount(
                    existing.copy(
                        name = name.trim(),
                        type = type,
                        subType = subType,
                        creditLimit = creditLimit,
                        billingCycleDay = billingCycleDay,
                        paymentDueDay = paymentDueDay,
                        notes = notes.trim()
                    )
                )
                _userMessage.value = "Account \"$name\" updated"
            }
        }
    }

    fun archiveAccount(accountId: Long) {
        viewModelScope.launch {
            val existing = accountRepository.getAccountById(accountId)
            if (existing != null) {
                accountRepository.archiveAccount(existing)
                _userMessage.value = "Account archived"
            }
        }
    }

    fun createCategory(
        name: String,
        type: AccountType,
        parentId: Long? = null
    ) {
        viewModelScope.launch {
            val subType = if (type == AccountType.EXPENSE) AccountSubType.EXPENSE_CATEGORY else AccountSubType.INCOME_CATEGORY
            accountRepository.createAccount(
                name = name,
                type = type,
                subType = subType,
                parentId = parentId
            )
            _userMessage.value = "Category \"$name\" created successfully"
        }
    }

    fun createEnvelope(
        name: String,
        targetAmount: Double,
        capAmount: Double = 0.0
    ) {
        viewModelScope.launch {
            envelopeRepository.createEnvelope(
                name = name,
                colorHex = "#06423B",
                iconName = "Wallet",
                targetMonthlyBudget = targetAmount,
                capAmount = capAmount
            )
            _userMessage.value = "Virtual Envelope \"$name\" created successfully"
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val envelopeRepository: EnvelopeRepository,
        private val appSettingsDataStore: com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AccountCategoryHubViewModel(
                accountRepository = accountRepository,
                transactionRepository = transactionRepository,
                envelopeRepository = envelopeRepository,
                appSettingsDataStore = appSettingsDataStore
            ) as T
        }
    }
}
