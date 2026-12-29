package com.fidluc.moneymanager.feature.accounts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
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
import kotlin.time.Duration.Companion.milliseconds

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
    val bankAndCashAccounts: ImmutableList<AccountTreeNode> = persistentListOf(),
    val creditCardAccounts: ImmutableList<AccountTreeNode> = persistentListOf(),
    val loanAndDebtAccounts: ImmutableList<AccountTreeNode> = persistentListOf(),
    val lentAccounts: ImmutableList<AccountTreeNode> = persistentListOf(),
    val investmentAndOtherAccounts: ImmutableList<AccountTreeNode> = persistentListOf(),
    val creditCardLimits: ImmutableMap<Long, CreditCardUtilizationTuple> = persistentMapOf(),
    val allFinancialNodes: ImmutableList<AccountTreeNode> = persistentListOf(),
    val isLoading: Boolean = false
)

/**
 * Highly focused UI state for the Categories tab.
 * Listens strictly to Expense and Income hierarchical category trees.
 */
@Immutable
data class CategoriesTabUiState(
    val expenseCategoryNodes: ImmutableList<AccountTreeNode> = persistentListOf(),
    val incomeCategoryNodes: ImmutableList<AccountTreeNode> = persistentListOf(),
    val periodFilter: CategoryPeriodFilter = CategoryPeriodFilter.THIS_MONTH,
    val isLoading: Boolean = false
)

/**
 * Highly focused UI state for the Virtual Envelopes tab.
 * Listens strictly to Envelope balances and aggregate liquid pool reconciliation.
 */
@Immutable
data class EnvelopesTabUiState(
    val envelopes: ImmutableList<EnvelopeBalanceTuple> = persistentListOf(),
    val totalLiquidCash: Double = 0.0,
    val totalAllocatedEnvelopes: Double = 0.0,
    val unallocatedCash: Double = 0.0,
    val isLoading: Boolean = false
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class AccountCategoryHubViewModel(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository,
    private val assetRepository: AssetRepository? = null
) : ViewModel() {

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    private val _searchQuery = MutableStateFlow("")
    private val _activeTab = MutableStateFlow(0)
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()
    private val _categoryPeriodFilter = MutableStateFlow(CategoryPeriodFilter.THIS_MONTH)

    private val debouncedSearchQuery = _searchQuery
        .debounce(250L.milliseconds)
        .distinctUntilChanged()

    private fun queryForTab(tabIndex: Int): Flow<String> = _activeTab
        .map { it == tabIndex }
        .distinctUntilChanged()
        .flatMapLatest { isActive ->
            if (isActive) debouncedSearchQuery else flowOf("")
        }

    fun setActiveTab(index: Int) {
        if (_activeTab.value != index) {
            _activeTab.value = index
        }
    }

    val searchQuery: StateFlow<String> = _searchQuery
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()
    val isLoading: StateFlow<Boolean> = _isSaving.asStateFlow()

    val activePhysicalAssets: StateFlow<List<AssetHoldingEntity>> =
        (assetRepository?.observeActiveUnarchivedAssets() ?: flowOf(emptyList()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )

    // Shared upstream streams so Accounts, Categories & Envelopes never duplicate SQL queries.
    private val sharedActiveAccounts = accountRepository
        .observeAllActiveAccounts()
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            replay = 1
        )

    private val sharedAccountBalances = accountRepository
        .observeAccountBalances()
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            replay = 1
        )

    private val accountsBaseFlow: Flow<AccountsTabUiState> = combine(
        sharedActiveAccounts,
        sharedAccountBalances,
        accountRepository.observeNetWorth(),
        accountRepository.observeTotalLiquidCash(),
        accountRepository.observeCreditCardUtilization()
    ) { entities, accountBalances, netWorth, totalLiquidCash, creditUtils ->
        val assets =
            AccountHubMappers.buildAccountTree(entities, accountBalances, AccountType.ASSET)
        val liabilities =
            AccountHubMappers.buildAccountTree(entities, accountBalances, AccountType.LIABILITY)
        AccountHubMappers.buildAccountsTabUiState(
            assets = assets,
            liabilities = liabilities,
            accountBalances = accountBalances,
            creditUtilizations = creditUtils,
            netWorth = netWorth,
            totalLiquidCash = totalLiquidCash,
            query = ""
        )
    }.flowOn(Dispatchers.Default)

    // 1. Decoupled Accounts State Flow (search filters pre-built state without rebuilding trees)
    val accountsUiState: StateFlow<AccountsTabUiState> = combine(
        accountsBaseFlow,
        queryForTab(0)
    ) { base, query ->
        AccountHubMappers.filterAccountsTabUiState(base, query)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountsTabUiState()
    )

    val allAccounts: StateFlow<List<AccountEntity>> = sharedActiveAccounts
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    // 2. Decoupled Categories State Flow (search filters pre-built period trees)
    private val categoriesBaseFlow: Flow<CategoriesTabUiState> = _categoryPeriodFilter
        .flatMapLatest { period ->
            val (expensePeriodFlow, incomePeriodFlow) = if (period == CategoryPeriodFilter.THIS_MONTH) {
                val (monthStart, monthEnd) = AccountHubMappers.currentMonthRangeMillis()
                transactionRepository.observeCategorySpendingBetween(monthStart, monthEnd) to
                        transactionRepository.observeCategoryIncomeBetween(monthStart, monthEnd)
            } else {
                flowOf(null) to flowOf(null)
            }
            combine(
                sharedActiveAccounts,
                sharedAccountBalances,
                expensePeriodFlow,
                incomePeriodFlow
            ) { entities, balances, expPeriod, incPeriod ->
                val expenseCats =
                    AccountHubMappers.buildAccountTree(entities, balances, AccountType.EXPENSE)
                val incomeCats =
                    AccountHubMappers.buildAccountTree(entities, balances, AccountType.INCOME)
                val scopedExpenses =
                    AccountHubMappers.overlayCategoryPeriodTotals(expenseCats, expPeriod)
                val scopedIncome =
                    AccountHubMappers.overlayCategoryPeriodTotals(incomeCats, incPeriod)
                CategoriesTabUiState(
                    expenseCategoryNodes = scopedExpenses.toImmutableList(),
                    incomeCategoryNodes = scopedIncome.toImmutableList(),
                    periodFilter = period,
                    isLoading = false
                )
            }
        }.flowOn(Dispatchers.Default)

    val categoriesUiState: StateFlow<CategoriesTabUiState> = combine(
        categoriesBaseFlow,
        queryForTab(1)
    ) { base, query ->
        if (query.isBlank()) {
            base
        } else {
            base.copy(
                expenseCategoryNodes = AccountHubMappers.filterCategoryNodes(
                    base.expenseCategoryNodes,
                    query
                ).toImmutableList(),
                incomeCategoryNodes = AccountHubMappers.filterCategoryNodes(
                    base.incomeCategoryNodes,
                    query
                ).toImmutableList()
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CategoriesTabUiState()
    )

    // 3. Decoupled Envelopes State Flow (reuses sharedAccountBalances)
    val envelopesUiState: StateFlow<EnvelopesTabUiState> = combine(
        envelopeRepository.observeEnvelopeBalances(),
        sharedAccountBalances,
        queryForTab(2)
    ) { envs, accountBalances, query ->
        var liquidCash = 0.0
        for (b in accountBalances) {
            if ((b.accountSubType == AccountSubType.BANK || b.accountSubType == AccountSubType.CASH) && b.includeInNetWorth) {
                liquidCash += b.currentBalance
            }
        }
        var totalAllocated = 0.0
        for (env in envs) {
            totalAllocated += env.currentBalance
        }
        val unallocated = maxOf(0.0, liquidCash - totalAllocated)

        val filteredEnvelopes = if (query.isBlank()) envs else envs.filter {
            it.envelopeName.contains(query, ignoreCase = true)
        }

        EnvelopesTabUiState(
            envelopes = filteredEnvelopes.toImmutableList(),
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

    fun setCategoryPeriodFilter(filter: CategoryPeriodFilter) {
        _categoryPeriodFilter.value = filter
    }


    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun transferBetweenEnvelopes(
        fromEnvelopeId: Long,
        toEnvelopeId: Long,
        amount: Double,
        notes: String = "Inter-envelope transfer"
    ): Boolean {
        if (!_isSaving.compareAndSet(false, true)) {
            _userMessage.trySend("Another operation is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                envelopeRepository.transferBetweenEnvelopes(
                    fromEnvelopeId = fromEnvelopeId,
                    toEnvelopeId = toEnvelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.trySend("Transferred successfully between envelopes")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Transfer failed")
            } finally {
                _isSaving.value = false
            }
        }
        return true
    }

    fun fundEnvelope(
        envelopeId: Long,
        amount: Double,
        notes: String = "Manual funding"
    ): Boolean {
        if (!_isSaving.compareAndSet(false, true)) {
            _userMessage.trySend("Another operation is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                val availablePool = envelopesUiState.value.unallocatedCash
                if (!amount.isFinite() || FinancialMathUtils.roundFiat(amount) > FinancialMathUtils.roundFiat(
                        availablePool
                    )
                ) {
                    _userMessage.trySend("Cannot allocate more than available unallocated cash")
                    return@launch
                }
                envelopeRepository.allocateFunds(
                    envelopeId = envelopeId,
                    amount = amount,
                    notes = notes
                )
                _userMessage.trySend("Funds allocated to envelope")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Funding failed")
            } finally {
                _isSaving.value = false
            }
        }
        return true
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
        defaultEnvelopeId: Long? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!_isSaving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                if (name.isBlank()) {
                    _userMessage.trySend("Account name cannot be blank")
                    return@launch
                }
                if (!initialBalance.isFinite() || initialBalance < 0.0) {
                    _userMessage.trySend("Initial balance must be a valid non-negative number")
                    return@launch
                }
                if (!creditLimit.isFinite() || creditLimit < 0.0) {
                    _userMessage.trySend("Credit limit must be a valid non-negative number")
                    return@launch
                }
                if (subType == AccountSubType.CREDIT_CARD && billingCycleDay !in 1..31) {
                    _userMessage.trySend("Statement date must be a day between 1 and 31")
                    return@launch
                }
                if (subType == AccountSubType.CREDIT_CARD && paymentDueDay !in 1..31) {
                    _userMessage.trySend("Due date must be a day between 1 and 31")
                    return@launch
                }
                if (!displayPercentage.isFinite() || displayPercentage !in 1.0..100.0) {
                    _userMessage.trySend("Display percentage must be between 1 and 100")
                    return@launch
                }
                transactionRepository.runInTransaction {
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
                    if (created != null && (creditLimit > 0.0 || billingCycleDay != 1 || paymentDueDay != 1 || notes.isNotBlank() || !includeInNetWorth || displayPercentage != 100.0)) {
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
                            accountRepository.observeAllAccountsIncludingArchived().first()
                                .filter { it.type == AccountType.EQUITY }
                                .sortedByDescending { it.isActive }
                        val equityId = accounts.firstOrNull {
                            it.name.contains(
                                "Opening Balances Equity",
                                ignoreCase = true
                            )
                        }?.id
                            ?: accounts.firstOrNull()?.id
                            ?: accountRepository.createAccount(
                                name = "Opening Balances Equity",
                                type = AccountType.EQUITY,
                                subType = AccountSubType.CAPITAL
                            )

                        val openingTimestamp = DateUtils.startOfTodayMillis() - 1L
                        transactionRepository.recordOpeningBalance(
                            amount = initialBalance,
                            accountId = newAccountId,
                            openingEquityAccountId = equityId,
                            accountName = name,
                            accountType = type,
                            timestamp = openingTimestamp
                        )
                    }
                }

                _userMessage.trySend("Account \"$name\" created successfully")
                onSuccess?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to create account")
            } finally {
                _isSaving.value = false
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
        defaultEnvelopeId: Long? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!_isSaving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                if (name.isBlank()) {
                    _userMessage.trySend("Account name cannot be blank")
                    return@launch
                }
                if (initialBalance != null && (!initialBalance.isFinite() || initialBalance < 0.0)) {
                    _userMessage.trySend("Opening balance must be a valid non-negative number")
                    return@launch
                }
                if (!creditLimit.isFinite() || creditLimit < 0.0) {
                    _userMessage.trySend("Credit limit must be a valid non-negative number")
                    return@launch
                }
                if (subType == AccountSubType.CREDIT_CARD && billingCycleDay !in 1..31) {
                    _userMessage.trySend("Statement date must be a day between 1 and 31")
                    return@launch
                }
                if (subType == AccountSubType.CREDIT_CARD && paymentDueDay !in 1..31) {
                    _userMessage.trySend("Due date must be a day between 1 and 31")
                    return@launch
                }
                if (!displayPercentage.isFinite() || displayPercentage !in 1.0..100.0) {
                    _userMessage.trySend("Display percentage must be between 1 and 100")
                    return@launch
                }
                val updatedName = transactionRepository.runInTransaction {
                    val existing = accountRepository.getAccountById(accountId)
                        ?: return@runInTransaction null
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
                            accountRepository.observeAllAccountsIncludingArchived().first()
                                .filter { it.type == AccountType.EQUITY }
                                .sortedByDescending { it.isActive }
                        val equityId = accounts.firstOrNull {
                            it.name.contains("Opening Balances Equity", ignoreCase = true)
                        }?.id ?: accounts.firstOrNull()?.id ?: accountRepository.createAccount(
                            name = "Opening Balances Equity",
                            type = AccountType.EQUITY,
                            subType = AccountSubType.CAPITAL
                        )

                        transactionRepository.setOrUpdateOpeningBalance(
                            accountId = accountId,
                            amount = initialBalance,
                            openingEquityAccountId = equityId,
                            accountName = standardizedName,
                            accountType = type
                        )
                    }
                    standardizedName
                }
                if (updatedName != null) {
                    _userMessage.trySend("Account \"$updatedName\" updated")
                    onSuccess?.invoke()
                }
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to update account")
            } finally {
                _isSaving.value = false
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
                _userMessage.trySend("Account archived")
            }
        }
    }

    suspend fun getAccountById(id: Long): AccountEntity? = accountRepository.getAccountById(id)

    suspend fun getDirectTransactionCount(categoryId: Long): Int =
        transactionRepository.getDirectTransactionCountForCategory(categoryId)

    fun createCategory(
        name: String,
        type: AccountType,
        parentId: Long? = null,
        displayPercentage: Double = 100.0,
        defaultAssetId: Long? = null,
        migrateParentTransactions: Boolean = false,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!_isSaving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                if (name.isBlank()) {
                    _userMessage.trySend("Category name cannot be blank")
                    return@launch
                }
                if (!displayPercentage.isFinite() || displayPercentage !in 1.0..100.0) {
                    _userMessage.trySend("Display percentage must be between 1 and 100")
                    return@launch
                }
                val standardizedName = name.toStandardizedName()
                val subType =
                    if (type == AccountType.EXPENSE) AccountSubType.EXPENSE_CATEGORY else AccountSubType.INCOME_CATEGORY
                if (parentId != null) {
                    val parent = accountRepository.getAccountById(parentId)
                    if (parent == null || !parent.isActive) {
                        _userMessage.trySend("Selected parent category is unavailable or archived.")
                        return@launch
                    }
                    if (parent.type != type) {
                        _userMessage.trySend("Subcategory type must match its parent category.")
                        return@launch
                    }
                    if (parent.parentId != null) {
                        _userMessage.trySend("A subcategory cannot become a parent category (max 2 levels).")
                        return@launch
                    }
                }
                val movedCount = transactionRepository.runInTransaction {
                    val newCategoryId = accountRepository.createAccount(
                        name = standardizedName,
                        type = type,
                        subType = subType,
                        parentId = parentId,
                        displayPercentage = displayPercentage,
                        defaultAssetId = if (type == AccountType.EXPENSE) defaultAssetId else null
                    )
                    if (parentId != null && migrateParentTransactions) {
                        transactionRepository.reassignCategoryTransactions(
                            fromCategoryId = parentId,
                            toCategoryId = newCategoryId
                        )
                    } else {
                        0
                    }
                }
                _userMessage.trySend(
                    if (movedCount > 0) {
                        "Category \"$standardizedName\" created ($movedCount transactions moved)"
                    } else {
                        "Category \"$standardizedName\" created successfully"
                    }
                )
                onSuccess?.invoke()
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to create category")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun updateCategory(
        categoryId: Long,
        name: String,
        type: AccountType,
        parentId: Long? = null,
        displayPercentage: Double = 100.0,
        defaultAssetId: Long? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!_isSaving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                if (name.isBlank()) {
                    _userMessage.trySend("Category name cannot be blank")
                    return@launch
                }
                if (!displayPercentage.isFinite() || displayPercentage !in 1.0..100.0) {
                    _userMessage.trySend("Display percentage must be between 1 and 100")
                    return@launch
                }
                val existing = accountRepository.getAccountById(categoryId)
                if (existing == null) {
                    _userMessage.trySend("Category not found.")
                    return@launch
                }
                if (existing.type != type) {
                    _userMessage.trySend("Cannot change category type after creation to preserve ledger history.")
                    return@launch
                }
                if (parentId != null) {
                    if (parentId == categoryId) {
                        _userMessage.trySend("A category cannot be its own parent.")
                        return@launch
                    }
                    val parent = accountRepository.getAccountById(parentId)
                    if (parent == null || !parent.isActive) {
                        _userMessage.trySend("Selected parent category is unavailable or archived.")
                        return@launch
                    }
                    if (parent.type != type) {
                        _userMessage.trySend("Subcategory type must match its parent category.")
                        return@launch
                    }
                    if (parent.parentId != null) {
                        _userMessage.trySend("A subcategory cannot become a parent category (max 2 levels).")
                        return@launch
                    }
                    if (existing.parentId == null &&
                        accountRepository.observeSubAccounts(categoryId).first().isNotEmpty()
                    ) {
                        _userMessage.trySend("A category with subcategories cannot be moved under another parent.")
                        return@launch
                    }
                }
                val standardizedName = name.toStandardizedName()
                val subType =
                    if (type == AccountType.EXPENSE) AccountSubType.EXPENSE_CATEGORY else AccountSubType.INCOME_CATEGORY
                accountRepository.updateAccount(
                    existing.copy(
                        name = standardizedName,
                        type = type,
                        subType = subType,
                        parentId = parentId,
                        displayPercentage = displayPercentage,
                        defaultAssetId = if (type == AccountType.EXPENSE) defaultAssetId else null
                    )
                )
                _userMessage.trySend("Category \"$standardizedName\" updated successfully")
                onSuccess?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to update category")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun archiveCategory(categoryId: Long) {
        viewModelScope.launch {
            val existing = accountRepository.getAccountById(categoryId)
            if (existing != null) {
                accountRepository.archiveAccount(existing)
                _userMessage.trySend("Category archived")
            }
        }
    }

    fun createEnvelope(
        name: String,
        targetAmount: Double,
        capAmount: Double = 0.0,
        targetDate: Long? = null,
        floorAmount: Double = 0.0,
        linkedAccountId: Long? = null,
        rolloverMode: RolloverMode = RolloverMode.ACCUMULATE,
        envelopeType: EnvelopeType = EnvelopeType.SPENDING,
        isProtected: Boolean = false,
        initialBalance: Double = 0.0,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!_isSaving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                if (!targetAmount.isFinite() || targetAmount < 0.0) {
                    _userMessage.trySend("Target budget must be a valid non-negative number")
                    return@launch
                }
                if (!capAmount.isFinite() || capAmount < 0.0) {
                    _userMessage.trySend("Cap limit must be a valid non-negative number")
                    return@launch
                }
                if (!initialBalance.isFinite() || initialBalance < 0.0) {
                    _userMessage.trySend("Initial allocation must be a valid non-negative number")
                    return@launch
                }
                val roundedInitial = FinancialMathUtils.roundFiat(initialBalance)
                if (roundedInitial > 0.0) {
                    val availablePool = FinancialMathUtils.roundFiat(
                        envelopesUiState.value.unallocatedCash
                    )
                    if (roundedInitial > availablePool) {
                        _userMessage.trySend("Initial allocation cannot exceed available unallocated cash")
                        return@launch
                    }
                }
                val standardizedName = name.toStandardizedName()
                envelopeRepository.createEnvelope(
                    name = standardizedName,
                    colorHex = "#06423B",
                    iconName = "Wallet",
                    targetMonthlyBudget = targetAmount,
                    capAmount = capAmount,
                    targetDate = targetDate,
                    floorAmount = floorAmount,
                    linkedAccountId = linkedAccountId,
                    rolloverMode = rolloverMode,
                    envelopeType = envelopeType,
                    isProtected = isProtected,
                    initialBalance = roundedInitial
                )
                _userMessage.trySend("Virtual Envelope \"$standardizedName\" created successfully")
                onSuccess?.invoke()
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to create envelope")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun updateEnvelope(
        envelopeId: Long,
        name: String,
        targetAmount: Double,
        capAmount: Double = 0.0,
        targetDate: Long? = null,
        floorAmount: Double = 0.0,
        linkedAccountId: Long? = null,
        rolloverMode: RolloverMode = RolloverMode.ACCUMULATE,
        envelopeType: EnvelopeType = EnvelopeType.SPENDING,
        isProtected: Boolean = false,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!_isSaving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                if (!targetAmount.isFinite() || targetAmount < 0.0) {
                    _userMessage.trySend("Target budget must be a valid non-negative number")
                    return@launch
                }
                if (!capAmount.isFinite() || capAmount < 0.0) {
                    _userMessage.trySend("Cap limit must be a valid non-negative number")
                    return@launch
                }
                val existing = envelopeRepository.getEnvelopeById(envelopeId)
                if (existing != null) {
                    val standardizedName = name.toStandardizedName()
                    envelopeRepository.updateEnvelope(
                        existing.copy(
                            name = standardizedName,
                            targetMonthlyBudget = targetAmount,
                            capAmount = capAmount,
                            targetDate = targetDate,
                            floorAmount = floorAmount,
                            linkedAccountId = linkedAccountId,
                            rolloverMode = rolloverMode,
                            envelopeType = envelopeType,
                            isProtected = isProtected
                        )
                    )
                    _userMessage.trySend("Envelope \"$standardizedName\" updated successfully")
                    onSuccess?.invoke()
                }
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to update envelope")
            } finally {
                _isSaving.value = false
            }
        }
    }

    suspend fun getEnvelopeById(envelopeId: Long): EnvelopeEntity? {
        return envelopeRepository.getEnvelopeById(envelopeId)
    }

    companion object {
        fun Factory(
            accountRepository: AccountRepository,
            transactionRepository: TransactionRepository,
            envelopeRepository: EnvelopeRepository,
            assetRepository: AssetRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AccountCategoryHubViewModel(
                    accountRepository = accountRepository,
                    transactionRepository = transactionRepository,
                    envelopeRepository = envelopeRepository,
                    assetRepository = assetRepository
                )
            }
        }
    }
}
