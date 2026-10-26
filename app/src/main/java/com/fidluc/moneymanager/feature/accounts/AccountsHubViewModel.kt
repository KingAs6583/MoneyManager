package com.fidluc.moneymanager.feature.accounts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Highly focused UI state for the Accounts tab.
 * Listens strictly to Asset and Liability account balance streams.
 */
@Immutable
data class AccountsTabUiState(
    val netWorth: Double = 0.0,
    val totalAssets: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val totalLiquidCash: Double = 0.0,
    val bankAndCashAccounts: List<AccountTreeNode> = emptyList(),
    val creditCardAccounts: List<AccountTreeNode> = emptyList(),
    val loanAndDebtAccounts: List<AccountTreeNode> = emptyList(),
    val investmentAndOtherAccounts: List<AccountTreeNode> = emptyList(),
    val allFinancialNodes: List<AccountTreeNode> = emptyList(),
    val isLoading: Boolean = false
)

/**
 * Highly focused UI state for the Categories tab.
 * Listens strictly to Expense and Income hierarchical category trees.
 */
@Immutable
data class CategoriesTabUiState(
    val expenseCategoryNodes: List<AccountTreeNode> = emptyList(),
    val incomeCategoryNodes: List<AccountTreeNode> = emptyList(),
    val isLoading: Boolean = false
)

/**
 * Highly focused UI state for the Virtual Envelopes tab.
 * Listens strictly to Envelope balances and aggregate liquid pool reconciliation.
 */
@Immutable
data class EnvelopesTabUiState(
    val envelopes: List<EnvelopeBalanceTuple> = emptyList(),
    val totalLiquidCash: Double = 0.0,
    val totalAllocatedEnvelopes: Double = 0.0,
    val unallocatedCash: Double = 0.0,
    val isLoading: Boolean = false
)

class AccountCategoryHubViewModel(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository,
    private val appSettingsDataStore: AppSettingsDataStore
) : ViewModel() {

    private val _userMessage = MutableStateFlow<String?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _isLoading = MutableStateFlow(false)

    val searchQuery: StateFlow<String> = _searchQuery
    val userMessage: StateFlow<String?> = _userMessage
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    val privacyMode: StateFlow<PrivacyScalerMode> = appSettingsDataStore.privacyModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PrivacyScalerMode.NORMAL)

    // 1. Decoupled Accounts State Flow (Changes to categories/envelopes NEVER trigger this flow)
    val accountsUiState: StateFlow<AccountsTabUiState> = combine(
        accountRepository.observeHierarchicalTree(AccountType.ASSET),
        accountRepository.observeHierarchicalTree(AccountType.LIABILITY),
        accountRepository.observeAccountBalances(),
        combine(
            accountRepository.observeNetWorth(),
            accountRepository.observeTotalLiquidCash(),
            ::Pair
        ),
        _searchQuery
    ) { assets, liabilities, accountBalances, (netWorth, totalLiquidCash), query ->
        val totalAssets = accountBalances
            .filter { it.accountType == AccountType.ASSET && it.includeInNetWorth }
            .sumOf { it.currentBalance }

        val totalLiabilities = accountBalances
            .filter { it.accountType == AccountType.LIABILITY }
            .sumOf { it.currentBalance }

        val allFinancial = assets + liabilities
        val bankAndCash = allFinancial.filter {
            it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH
        }
        val creditCards = allFinancial.filter {
            it.subType == AccountSubType.CREDIT_CARD
        }
        val loansAndDebts = allFinancial.filter {
            it.type == AccountType.LIABILITY && it.subType != AccountSubType.CREDIT_CARD
        }
        val investmentsAndOther = allFinancial.filter {
            it !in bankAndCash && it !in creditCards && it !in loansAndDebts
        }

        val filteredBankAndCash = if (query.isBlank()) bankAndCash else bankAndCash.filter {
            it.name.contains(
                query,
                ignoreCase = true
            )
        }
        val filteredCreditCards = if (query.isBlank()) creditCards else creditCards.filter {
            it.name.contains(
                query,
                ignoreCase = true
            )
        }
        val filteredLoans = if (query.isBlank()) loansAndDebts else loansAndDebts.filter {
            it.name.contains(
                query,
                ignoreCase = true
            )
        }
        val filteredInvestments =
            if (query.isBlank()) investmentsAndOther else investmentsAndOther.filter {
                it.name.contains(
                    query,
                    ignoreCase = true
                )
            }

        AccountsTabUiState(
            netWorth = netWorth,
            totalAssets = totalAssets,
            totalLiabilities = totalLiabilities,
            totalLiquidCash = totalLiquidCash,
            bankAndCashAccounts = filteredBankAndCash,
            creditCardAccounts = filteredCreditCards,
            loanAndDebtAccounts = filteredLoans,
            investmentAndOtherAccounts = filteredInvestments,
            allFinancialNodes = allFinancial,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountsTabUiState()
    )

    // 2. Decoupled Categories State Flow (Changes to banks/envelopes NEVER trigger this flow)
    val categoriesUiState: StateFlow<CategoriesTabUiState> = combine(
        accountRepository.observeHierarchicalTree(AccountType.EXPENSE),
        accountRepository.observeHierarchicalTree(AccountType.INCOME),
        _searchQuery
    ) { expenseCats, incomeCats, query ->
        val filteredExpenseCats = if (query.isBlank()) expenseCats else expenseCats.filter {
            it.name.contains(query, ignoreCase = true) || it.children.any { c ->
                c.name.contains(
                    query,
                    ignoreCase = true
                )
            }
        }
        val filteredIncomeCats = if (query.isBlank()) incomeCats else incomeCats.filter {
            it.name.contains(query, ignoreCase = true) || it.children.any { c ->
                c.name.contains(
                    query,
                    ignoreCase = true
                )
            }
        }

        CategoriesTabUiState(
            expenseCategoryNodes = filteredExpenseCats,
            incomeCategoryNodes = filteredIncomeCats,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CategoriesTabUiState()
    )

    // 3. Decoupled Envelopes State Flow (Changes to categories NEVER trigger this flow)
    val envelopesUiState: StateFlow<EnvelopesTabUiState> = combine(
        envelopeRepository.observeEnvelopeBalances(),
        accountRepository.observeAccountBalances(),
        _searchQuery
    ) { envs, accountBalances, query ->
        val liquidCash = accountBalances
            .filter { (it.accountSubType == AccountSubType.BANK || it.accountSubType == AccountSubType.CASH) && it.includeInNetWorth }
            .sumOf { it.currentBalance }
        val totalAllocated = envs.sumOf { it.currentBalance }
        val unallocated = maxOf(0.0, liquidCash - totalAllocated)

        val filteredEnvelopes = if (query.isBlank()) envs else envs.filter {
            it.envelopeName.contains(
                query,
                ignoreCase = true
            )
        }

        EnvelopesTabUiState(
            envelopes = filteredEnvelopes,
            totalLiquidCash = liquidCash,
            totalAllocatedEnvelopes = totalAllocated,
            unallocatedCash = unallocated,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = EnvelopesTabUiState()
    )


    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleMaskUnmask() {
        viewModelScope.launch {
            val current = privacyMode.value
            val next = if (current == PrivacyScalerMode.NORMAL) {
                PrivacyScalerMode.MASKED
            } else {
                PrivacyScalerMode.NORMAL
            }
            appSettingsDataStore.setPrivacyMode(next)
        }
    }

    fun transferBetweenEnvelopes(
        fromEnvelopeId: Long,
        toEnvelopeId: Long,
        amount: Double,
        notes: String = "Inter-envelope transfer"
    ) {
        viewModelScope.launch {
            try {
                envelopeRepository.transferBetweenEnvelopes(
                    fromEnvelopeId = fromEnvelopeId,
                    toEnvelopeId = toEnvelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.value = "Transferred successfully between envelopes"
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Transfer failed"
            }
        }
    }

    fun fundEnvelope(
        envelopeId: Long,
        amount: Double,
        notes: String = "Manual funding"
    ) {
        viewModelScope.launch {
            try {
                envelopeRepository.allocateFunds(
                    envelopeId = envelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.value = "Funds allocated to envelope"
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Funding failed"
            }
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
        notes: String = "",
        includeInNetWorth: Boolean = true,
        displayPercentage: Double = 100.0
    ) {
        viewModelScope.launch {
            try {
                val newAccountId = accountRepository.createAccount(
                    name = name,
                    type = type,
                    subType = subType,
                    currency = currency,
                    includeInNetWorth = includeInNetWorth,
                    displayPercentage = displayPercentage
                )

                val created = accountRepository.getAccountById(newAccountId)
                if (created != null && (creditLimit > 0.0 || billingCycleDay != 1 || notes.isNotBlank() || !includeInNetWorth || displayPercentage != 100.0)) {
                    accountRepository.updateAccount(
                        created.copy(
                            creditLimit = creditLimit,
                            billingCycleDay = billingCycleDay,
                            paymentDueDay = paymentDueDay,
                            notes = notes,
                            includeInNetWorth = includeInNetWorth,
                            displayPercentage = displayPercentage
                        )
                    )
                }

                if (initialBalance > 0.0) {
                    val accounts =
                        accountRepository.observeAccountsByType(AccountType.EQUITY).first()
                    val equityId = accounts.firstOrNull {
                        it.name.contains(
                            "Opening Balances Equity",
                            ignoreCase = true
                        )
                    }?.id
                        ?: accounts.firstOrNull()?.id ?: 1L

                    transactionRepository.recordOpeningBalance(
                        amount = initialBalance,
                        accountId = newAccountId,
                        openingEquityAccountId = equityId,
                        accountName = name
                    )
                }

                _userMessage.value = "Account \"$name\" created successfully"
            } catch (e: IllegalArgumentException) {
                _userMessage.value = e.message
            }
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
        notes: String,
        includeInNetWorth: Boolean = true,
        displayPercentage: Double = 100.0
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
                        notes = notes.trim(),
                        includeInNetWorth = includeInNetWorth,
                        displayPercentage = displayPercentage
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
        parentId: Long? = null,
        displayPercentage: Double = 100.0
    ) {
        viewModelScope.launch {
            val subType =
                if (type == AccountType.EXPENSE) AccountSubType.EXPENSE_CATEGORY else AccountSubType.INCOME_CATEGORY
            accountRepository.createAccount(
                name = name,
                type = type,
                subType = subType,
                parentId = parentId,
                displayPercentage = displayPercentage
            )
            _userMessage.value = "Category \"$name\" created successfully"
        }
    }

    fun updateCategory(
        categoryId: Long,
        name: String,
        type: AccountType,
        parentId: Long? = null,
        displayPercentage: Double = 100.0
    ) {
        viewModelScope.launch {
            val existing = accountRepository.getAccountById(categoryId)
            if (existing != null) {
                val subType =
                    if (type == AccountType.EXPENSE) AccountSubType.EXPENSE_CATEGORY else AccountSubType.INCOME_CATEGORY
                accountRepository.updateAccount(
                    existing.copy(
                        name = name.trim(),
                        type = type,
                        subType = subType,
                        parentId = parentId,
                        displayPercentage = displayPercentage
                    )
                )
                _userMessage.value = "Category \"$name\" updated successfully"
            }
        }
    }

    fun archiveCategory(categoryId: Long) {
        viewModelScope.launch {
            val existing = accountRepository.getAccountById(categoryId)
            if (existing != null) {
                accountRepository.archiveAccount(existing)
                _userMessage.value = "Category archived"
            }
        }
    }

    fun createEnvelope(
        name: String,
        targetAmount: Double,
        capAmount: Double = 0.0,
        rolloverMode: RolloverMode = RolloverMode.ACCUMULATE,
        envelopeType: EnvelopeType = EnvelopeType.SPENDING,
        isProtected: Boolean = false,
        initialBalance: Double = 0.0
    ) {
        viewModelScope.launch {
            envelopeRepository.createEnvelope(
                name = name,
                colorHex = "#06423B",
                iconName = "Wallet",
                targetMonthlyBudget = targetAmount,
                capAmount = capAmount,
                rolloverMode = rolloverMode,
                envelopeType = envelopeType,
                isProtected = isProtected,
                initialBalance = initialBalance
            )
            _userMessage.value = "Virtual Envelope \"$name\" created successfully"
        }
    }

    fun updateEnvelope(
        envelopeId: Long,
        name: String,
        targetAmount: Double,
        capAmount: Double = 0.0,
        rolloverMode: RolloverMode = RolloverMode.ACCUMULATE,
        envelopeType: EnvelopeType = EnvelopeType.SPENDING,
        isProtected: Boolean = false
    ) {
        viewModelScope.launch {
            val existing = envelopeRepository.getEnvelopeById(envelopeId)
            if (existing != null) {
                envelopeRepository.updateEnvelope(
                    existing.copy(
                        name = name.trim(),
                        targetMonthlyBudget = targetAmount,
                        capAmount = capAmount,
                        rolloverMode = rolloverMode,
                        envelopeType = envelopeType,
                        isProtected = isProtected
                    )
                )
                _userMessage.value = "Envelope \"$name\" updated successfully"
            }
        }
    }

    suspend fun getEnvelopeById(envelopeId: Long): EnvelopeEntity? {
        return envelopeRepository.getEnvelopeById(envelopeId)
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val envelopeRepository: EnvelopeRepository,
        private val appSettingsDataStore: AppSettingsDataStore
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
