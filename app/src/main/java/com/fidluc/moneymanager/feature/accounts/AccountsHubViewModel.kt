package com.fidluc.moneymanager.feature.accounts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.GoalRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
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
    val totalCash: Double = 0.0,
    val totalDebt: Double = 0.0,
    val totalLoans: Double = 0.0,
    val totalLent: Double = 0.0,
    val totalInvestments: Double = 0.0,
    val bankAndCashAccounts: List<AccountTreeNode> = emptyList(),
    val creditCardAccounts: List<AccountTreeNode> = emptyList(),
    val loanAndDebtAccounts: List<AccountTreeNode> = emptyList(),
    val lentAccounts: List<AccountTreeNode> = emptyList(),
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
 * Listens strictly to Envelope balances, Financial Goals, and aggregate liquid pool reconciliation.
 */
@Immutable
data class EnvelopesTabUiState(
    val envelopes: List<EnvelopeBalanceTuple> = emptyList(),
    val goals: List<GoalEntity> = emptyList(),
    val totalLiquidCash: Double = 0.0,
    val totalAllocatedEnvelopes: Double = 0.0,
    val unallocatedCash: Double = 0.0,
    val isLoading: Boolean = false
)

@OptIn(FlowPreview::class)
class AccountCategoryHubViewModel(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository,
    private val goalRepository: GoalRepository? = null
) : ViewModel() {

    private val _userMessage = MutableStateFlow<String?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _isLoading = MutableStateFlow(false)

    private val debouncedSearchQuery = _searchQuery
        .debounce(250L)
        .distinctUntilChanged()

    val searchQuery: StateFlow<String> = _searchQuery
    val userMessage: StateFlow<String?> = _userMessage
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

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
        debouncedSearchQuery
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
        val lentAccounts = allFinancial.filter {
            it.subType == AccountSubType.RECEIVABLE
        }
        val loansAndDebts = allFinancial.filter {
            (it.type == AccountType.LIABILITY && it.subType != AccountSubType.CREDIT_CARD) ||
                    it.subType == AccountSubType.PAYABLE || it.subType == AccountSubType.LOAN
        }
        val investmentsAndOther = allFinancial.filter {
            it !in bankAndCash && it !in creditCards && it !in loansAndDebts && it !in lentAccounts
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
        val filteredLent = if (query.isBlank()) lentAccounts else lentAccounts.filter {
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

        val totalCash = filteredBankAndCash.sumOf { it.directBalance }
        val totalDebt = filteredCreditCards.sumOf { it.directBalance }
        val totalLent = filteredLent.sumOf { it.directBalance }
        val totalLoans = filteredLoans.sumOf { it.directBalance }
        val totalInvestments = filteredInvestments.sumOf { it.directBalance }

        AccountsTabUiState(
            netWorth = netWorth,
            totalAssets = totalAssets,
            totalLiabilities = totalLiabilities,
            totalLiquidCash = totalLiquidCash,
            totalCash = totalCash,
            totalDebt = totalDebt,
            totalLoans = totalLoans,
            totalLent = totalLent,
            totalInvestments = totalInvestments,
            bankAndCashAccounts = filteredBankAndCash,
            creditCardAccounts = filteredCreditCards,
            loanAndDebtAccounts = filteredLoans,
            lentAccounts = filteredLent,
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
        debouncedSearchQuery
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
        goalRepository?.observeActiveGoals() ?: kotlinx.coroutines.flow.flowOf(emptyList()),
        _searchQuery
    ) { envs, accountBalances, goalsList, query ->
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

        val filteredGoals = if (query.isBlank()) goalsList else goalsList.filter {
            it.name.contains(query, ignoreCase = true)
        }

        EnvelopesTabUiState(
            envelopes = filteredEnvelopes,
            goals = filteredGoals,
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
        displayPercentage: Double = 100.0,
        defaultEnvelopeId: Long? = null
    ) {
        viewModelScope.launch {
            try {
                val newAccountId = accountRepository.createAccount(
                    name = name,
                    type = type,
                    subType = subType,
                    currency = currency,
                    includeInNetWorth = includeInNetWorth,
                    displayPercentage = displayPercentage,
                    defaultEnvelopeId = defaultEnvelopeId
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
                            displayPercentage = displayPercentage,
                            defaultEnvelopeId = defaultEnvelopeId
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
                        accountName = name,
                        accountType = type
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
        initialBalance: Double? = null,
        creditLimit: Double,
        billingCycleDay: Int,
        paymentDueDay: Int,
        notes: String,
        includeInNetWorth: Boolean = true,
        displayPercentage: Double = 100.0,
        defaultEnvelopeId: Long? = null
    ) {
        viewModelScope.launch {
            val existing = accountRepository.getAccountById(accountId)
            if (existing != null) {
                val standardizedName = name.toStandardizedName()
                accountRepository.updateAccount(
                    existing.copy(
                        name = standardizedName,
                        type = type,
                        subType = subType,
                        creditLimit = creditLimit,
                        billingCycleDay = billingCycleDay,
                        paymentDueDay = paymentDueDay,
                        notes = notes.trim(),
                        includeInNetWorth = includeInNetWorth,
                        displayPercentage = displayPercentage,
                        defaultEnvelopeId = defaultEnvelopeId
                    )
                )

                if (initialBalance != null) {
                    val accounts =
                        accountRepository.observeAccountsByType(AccountType.EQUITY).first()
                    val equityId = accounts.firstOrNull {
                        it.name.contains("Opening Balances Equity", ignoreCase = true)
                    }?.id ?: accounts.firstOrNull()?.id ?: 1L

                    transactionRepository.setOrUpdateOpeningBalance(
                        accountId = accountId,
                        amount = initialBalance,
                        openingEquityAccountId = equityId,
                        accountName = standardizedName,
                        accountType = type
                    )
                }

                _userMessage.value = "Account \"$standardizedName\" updated"
            }
        }
    }

    suspend fun getOpeningBalanceAmount(accountId: Long): Double? {
        val journalWithLegs =
            transactionRepository.getOpeningBalanceTransaction(accountId) ?: return null
        val leg = journalWithLegs.legs.firstOrNull { it.accountId == accountId }
        return leg?.amount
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

    suspend fun getAccountById(id: Long): AccountEntity? = accountRepository.getAccountById(id)

    fun createCategory(
        name: String,
        type: AccountType,
        parentId: Long? = null,
        displayPercentage: Double = 100.0
    ) {
        viewModelScope.launch {
            val standardizedName = name.toStandardizedName()
            val subType =
                if (type == AccountType.EXPENSE) AccountSubType.EXPENSE_CATEGORY else AccountSubType.INCOME_CATEGORY
            accountRepository.createAccount(
                name = standardizedName,
                type = type,
                subType = subType,
                parentId = parentId,
                displayPercentage = displayPercentage
            )
            _userMessage.value = "Category \"$standardizedName\" created successfully"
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
                val standardizedName = name.toStandardizedName()
                val subType =
                    if (type == AccountType.EXPENSE) AccountSubType.EXPENSE_CATEGORY else AccountSubType.INCOME_CATEGORY
                accountRepository.updateAccount(
                    existing.copy(
                        name = standardizedName,
                        type = type,
                        subType = subType,
                        parentId = parentId,
                        displayPercentage = displayPercentage
                    )
                )
                _userMessage.value = "Category \"$standardizedName\" updated successfully"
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
            val standardizedName = name.toStandardizedName()
            envelopeRepository.createEnvelope(
                name = standardizedName,
                colorHex = "#06423B",
                iconName = "Wallet",
                targetMonthlyBudget = targetAmount,
                capAmount = capAmount,
                rolloverMode = rolloverMode,
                envelopeType = envelopeType,
                isProtected = isProtected,
                initialBalance = initialBalance
            )
            _userMessage.value = "Virtual Envelope \"$standardizedName\" created successfully"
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
                val standardizedName = name.toStandardizedName()
                envelopeRepository.updateEnvelope(
                    existing.copy(
                        name = standardizedName,
                        targetMonthlyBudget = targetAmount,
                        capAmount = capAmount,
                        rolloverMode = rolloverMode,
                        envelopeType = envelopeType,
                        isProtected = isProtected
                    )
                )
                _userMessage.value = "Envelope \"$standardizedName\" updated successfully"
            }
        }
    }

    suspend fun getEnvelopeById(envelopeId: Long): EnvelopeEntity? {
        return envelopeRepository.getEnvelopeById(envelopeId)
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    fun deleteGoal(goal: GoalEntity) {
        viewModelScope.launch {
            goalRepository?.deleteGoal(goal)
            _userMessage.value = "Goal \"${goal.name}\" deleted"
        }
    }

    fun toggleGoalCompleted(goal: GoalEntity) {
        viewModelScope.launch {
            goalRepository?.setGoalCompleted(goal.id, !goal.isCompleted)
        }
    }

    class Factory(
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val envelopeRepository: EnvelopeRepository,
        private val goalRepository: GoalRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AccountCategoryHubViewModel(
                accountRepository = accountRepository,
                transactionRepository = transactionRepository,
                envelopeRepository = envelopeRepository,
                goalRepository = goalRepository
            ) as T
        }
    }
}
