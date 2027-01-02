package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.achievements.AchievementEvent
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.core.utils.launchGuardedMutation
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.isSuspenseUncategorizedAccount
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.domain.envelope.IncomeAllocationResult
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.feature.ledger.components.CategoryDisplayItem
import com.fidluc.moneymanager.feature.ledger.components.PersonalDebtContactOption
import com.fidluc.moneymanager.feature.ledger.components.SplitMode
import com.fidluc.moneymanager.feature.ledger.components.SplitParticipantUi
import com.fidluc.moneymanager.feature.ledger.components.buildCategoryDisplayItems
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn

@Immutable
data class IncomeAllocationPreview(
    val result: IncomeAllocationResult,
    val isInheritedFromParent: Boolean,
    val parentCategoryName: String? = null
)

@Immutable
data class TransactionEditPrefill(
    val tabIndex: Int, // 0 = Income, 1 = Expense, 2 = Transfer
    val baseAmount: Double,
    val primaryAccountId: Long?, // Payment (Expense) / Deposit (Income) / From (Transfer)
    val secondaryAccountId: Long?, // Expense Cat / Income Cat / To (Transfer)
    val envelopeId: Long?,
    val description: String,
    val notes: String,
    val taxAmount: Double,
    val taxAccountId: Long? = null,
    val frictionalCost: Double,
    val linkedAssetId: Long?,
    val timestamp: Long,
    val isSplitEnabled: Boolean = false,
    val splitMode: SplitMode = SplitMode.EXACT,
    val splitParticipants: ImmutableList<SplitParticipantUi> = persistentListOf()
)

class AddTransactionViewModel(
    transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    envelopeRepository: EnvelopeRepository,
    assetRepository: AssetRepository,
    bookmarkRepository: TransactionBookmarkRepository,
    private val achievementEngine: AchievementEngine? = null,
    taxTemplateRepository: TaxTemplateRepository? = null,
    debtLoanRepository: DebtLoanRepository? = null
) : ViewModel() {

    private val prefillLoader = TransactionEditPrefillLoader(
        transactionRepository = transactionRepository,
        accountRepository = accountRepository,
        envelopeRepository = envelopeRepository
    )

    private val persistence = AddTransactionPersistenceDelegate(
        transactionRepository = transactionRepository,
        accountRepository = accountRepository,
        envelopeRepository = envelopeRepository,
        debtLoanRepository = debtLoanRepository
    )

    private val inlineHelper = AddTransactionInlineHelper(
        transactionRepository = transactionRepository,
        accountRepository = accountRepository
    )

    private class ContactAccumulator(
        val displayName: String,
        var netBalance: Double
    )

    val personalDebtContacts: StateFlow<List<PersonalDebtContactOption>> =
        (debtLoanRepository?.observeDebtLoanSummaries() ?: flowOf(emptyList()))
            .map { summaries ->
                val byName = linkedMapOf<String, ContactAccumulator>()
                for (row in summaries) {
                    if (row.debtType == DebtType.FORMAL_LOAN || row.debtType == DebtType.CREDIT_CARD) continue
                    val displayName = row.counterpartyName.trim()
                    if (displayName.isBlank()) continue
                    val key = displayName.lowercase()
                    val signedBalance = when {
                        row.status != DebtStatus.ACTIVE -> 0.0
                        row.debtType == DebtType.LENT_TO_OTHER -> row.currentBalance.coerceAtLeast(
                            0.0
                        )

                        row.debtType == DebtType.BORROWED_FROM_OTHER -> -row.currentBalance.coerceAtLeast(
                            0.0
                        )

                        else -> 0.0
                    }
                    val existing = byName[key]
                    if (existing == null) {
                        byName[key] = ContactAccumulator(displayName, signedBalance)
                    } else {
                        existing.netBalance += signedBalance
                    }
                }
                byName.values
                    .map { acc ->
                        PersonalDebtContactOption(
                            name = acc.displayName,
                            netBalance = acc.netBalance
                        )
                    }
                    .sortedBy { it.name.lowercase() }
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeTaxProfile: StateFlow<TaxProfileModel?> =
        (taxTemplateRepository?.activeProfileFlow ?: flowOf(null))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = null
            )

    val paymentAccountsState: StateFlow<List<AccountEntity>> =
        accountRepository.observeAllActiveAccounts()
            .map { accounts ->
                accounts.filter { account ->
                    !account.isInternalSecurityAccount() && (
                            (account.type == AccountType.ASSET && (account.subType == AccountSubType.BANK || account.subType == AccountSubType.CASH || account.subType == AccountSubType.BROKERAGE)) ||
                                    (account.type == AccountType.LIABILITY && account.subType == AccountSubType.CREDIT_CARD)
                            )
                }.sortedWith(
                    compareBy<AccountEntity> {
                        when (it.subType) {
                            AccountSubType.CASH -> 0
                            AccountSubType.BANK -> 1
                            AccountSubType.CREDIT_CARD -> 2
                            AccountSubType.BROKERAGE -> 3
                            else -> 4
                        }
                    }.thenBy { it.name.lowercase() }
                )
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val depositAccountsState: StateFlow<List<AccountEntity>> =
        accountRepository.observeAllActiveAccounts()
            .map { accounts ->
                accounts.filter { account ->
                    !account.isInternalSecurityAccount() &&
                            account.type == AccountType.ASSET &&
                            (account.subType == AccountSubType.BANK || account.subType == AccountSubType.CASH || account.subType == AccountSubType.BROKERAGE)
                }.sortedWith(
                    compareBy<AccountEntity> {
                        when (it.subType) {
                            AccountSubType.BANK -> 0
                            AccountSubType.CASH -> 1
                            AccountSubType.BROKERAGE -> 2
                            else -> 3
                        }
                    }.thenBy { it.name.lowercase() }
                )
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val transferAccountsState: StateFlow<List<AccountEntity>> =
        accountRepository.observeAllActiveAccounts()
            .map { accounts ->
                accounts.filter { account ->
                    !account.isInternalSecurityAccount() && (
                            (account.type == AccountType.ASSET && (account.subType == AccountSubType.BANK || account.subType == AccountSubType.CASH || account.subType == AccountSubType.BROKERAGE)) ||
                                    (account.type == AccountType.LIABILITY && (account.subType == AccountSubType.CREDIT_CARD || account.subType == AccountSubType.LOAN))
                            )
                }.sortedWith(
                    compareBy<AccountEntity> {
                        when (it.subType) {
                            AccountSubType.BANK -> 0
                            AccountSubType.CASH -> 1
                            AccountSubType.CREDIT_CARD -> 2
                            AccountSubType.BROKERAGE -> 3
                            AccountSubType.LOAN -> 4
                            else -> 5
                        }
                    }.thenBy { it.name.lowercase() }
                )
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val expenseCategoriesState: StateFlow<ImmutableList<AccountEntity>> =
        accountRepository.observeAccountsByType(AccountType.EXPENSE)
            .map { accounts ->
                accounts.filterNot { it.isSuspenseUncategorizedAccount() }.toImmutableList()
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), persistentListOf())

    val incomeCategoriesState: StateFlow<ImmutableList<AccountEntity>> =
        accountRepository.observeAccountsByType(AccountType.INCOME)
            .map { accounts ->
                accounts.filterNot { it.isSuspenseUncategorizedAccount() }.toImmutableList()
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), persistentListOf())

    val expenseCategoryDisplayItemsState: StateFlow<List<CategoryDisplayItem>> =
        expenseCategoriesState
            .map { buildCategoryDisplayItems(it) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val incomeCategoryDisplayItemsState: StateFlow<List<CategoryDisplayItem>> =
        incomeCategoriesState
            .map { buildCategoryDisplayItems(it) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val envelopesState: StateFlow<List<EnvelopeEntity>> =
        envelopeRepository.observeActiveEnvelopes()
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeAssetsState: StateFlow<List<AssetHoldingEntity>> =
        assetRepository.observeActiveAssets()
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val bookmarksState: StateFlow<List<TransactionBookmarkEntity>> =
        bookmarkRepository.observeAllBookmarks()
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val mutationGuard = SingleFlightGuard()

    private val _saveSuccessChannel = Channel<Unit>(Channel.BUFFERED)
    val saveSuccessEvent: Flow<Unit> = _saveSuccessChannel.receiveAsFlow()

    private val _errorChannel = Channel<String>(Channel.BUFFERED)
    val errorMessage: Flow<String> = _errorChannel.receiveAsFlow()

    private fun triggerAchievementCheck(hasEnvelope: Boolean = false) {
        achievementEngine?.emitEvent(
            AchievementEvent.TransactionSaved(hasEnvelope = hasEnvelope)
        )
    }

    private fun runGuardedMutation(
        fallbackError: String,
        block: suspend () -> Boolean
    ) {
        var savedHasEnvelope = false
        launchGuardedMutation(
            guard = mutationGuard,
            userMessage = _errorChannel,
            errorMessage = fallbackError,
            dispatcher = Dispatchers.Default,
            onSuccess = {
                _saveSuccessChannel.trySend(Unit)
                triggerAchievementCheck(hasEnvelope = savedHasEnvelope)
            }
        ) {
            savedHasEnvelope = block()
            null
        }
    }

    fun getDefaultEnvelopeForExpenseCategory(categoryId: Long): Long? {
        return expenseCategoriesState.value.firstOrNull { it.id == categoryId }?.defaultEnvelopeId
    }

    fun saveExpense(
        amount: Double,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis()
    ) = runGuardedMutation("Failed to save transaction") {
        persistence.saveExpense(
            amount = amount,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            description = description,
            notes = notes,
            linkedAssetId = linkedAssetId,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost,
            taxAccountId = taxAccountId,
            timestamp = timestamp
        )
        envelopeId != null
    }

    fun saveSplitExpense(
        myShare: Double,
        friendShares: List<Pair<String, Double>>,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis(),
        grossTaxAmount: Double? = null,
        grossFrictionalCost: Double? = null
    ) = runGuardedMutation("Failed to save split expense") {
        persistence.saveSplitExpense(
            myShare = myShare,
            friendShares = friendShares,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            description = description,
            notes = notes,
            linkedAssetId = linkedAssetId,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost,
            taxAccountId = taxAccountId,
            timestamp = timestamp,
            grossTaxAmount = grossTaxAmount,
            grossFrictionalCost = grossFrictionalCost
        )
        envelopeId != null
    }

    fun updateSplitExpense(
        journalId: Long,
        myShare: Double,
        friendShares: List<Pair<String, Double>>,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis(),
        grossTaxAmount: Double? = null,
        grossFrictionalCost: Double? = null
    ) = runGuardedMutation("Failed to update split expense") {
        persistence.updateSplitExpense(
            journalId = journalId,
            myShare = myShare,
            friendShares = friendShares,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            description = description,
            notes = notes,
            linkedAssetId = linkedAssetId,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost,
            taxAccountId = taxAccountId,
            timestamp = timestamp,
            grossTaxAmount = grossTaxAmount,
            grossFrictionalCost = grossFrictionalCost
        )
        envelopeId != null
    }

    suspend fun computeIncomeAllocationPreview(
        amount: Double,
        taxAmount: Double,
        frictionalCost: Double,
        categoryAccountId: Long?
    ): IncomeAllocationPreview? = prefillLoader.computeIncomeAllocationPreview(
        amount = amount,
        taxAmount = taxAmount,
        frictionalCost = frictionalCost,
        categoryAccountId = categoryAccountId,
        incomeCategories = incomeCategoriesState.value
    )

    fun saveIncome(
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis()
    ) = runGuardedMutation("Failed to save income") {
        persistence.saveIncome(
            amount = amount,
            toAccountId = toAccountId,
            categoryAccountId = categoryAccountId,
            description = description,
            notes = notes,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost,
            taxAccountId = taxAccountId,
            timestamp = timestamp,
            cachedIncomeCategories = incomeCategoriesState.value
        )
    }

    fun saveTransfer(
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        envelopeId: Long? = null,
        description: String,
        notes: String,
        timestamp: Long = System.currentTimeMillis()
    ) = runGuardedMutation("Failed to save transfer") {
        persistence.saveTransfer(
            amount = amount,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            envelopeId = envelopeId,
            description = description,
            notes = notes,
            timestamp = timestamp
        )
        envelopeId != null
    }

    fun loadTransactionForEdit(journalId: Long): Flow<TransactionEditPrefill?> =
        prefillLoader.loadTransactionForEdit(journalId)

    fun updateExpense(
        journalId: Long,
        amount: Double,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis()
    ) = runGuardedMutation("Failed to update transaction") {
        persistence.updateExpense(
            journalId = journalId,
            amount = amount,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            description = description,
            notes = notes,
            linkedAssetId = linkedAssetId,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost,
            taxAccountId = taxAccountId,
            timestamp = timestamp
        )
        envelopeId != null
    }

    fun updateIncome(
        journalId: Long,
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String,
        taxAmount: Double = 0.0,
        taxAccountId: Long? = null,
        frictionalCost: Double = 0.0,
        timestamp: Long = System.currentTimeMillis()
    ) = runGuardedMutation("Failed to update income") {
        persistence.updateIncome(
            journalId = journalId,
            amount = amount,
            toAccountId = toAccountId,
            categoryAccountId = categoryAccountId,
            description = description,
            notes = notes,
            taxAmount = taxAmount,
            taxAccountId = taxAccountId,
            frictionalCost = frictionalCost,
            timestamp = timestamp,
            cachedIncomeCategories = incomeCategoriesState.value
        )
    }

    fun updateTransfer(
        journalId: Long,
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        envelopeId: Long? = null,
        description: String,
        notes: String,
        timestamp: Long = System.currentTimeMillis()
    ) = runGuardedMutation("Failed to update transfer") {
        persistence.updateTransfer(
            journalId = journalId,
            amount = amount,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            envelopeId = envelopeId,
            description = description,
            notes = notes,
            timestamp = timestamp
        )
        envelopeId != null
    }

    suspend fun createInlineAccount(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        initialBalance: Double
    ): Long? = try {
        inlineHelper.createInlineAccount(name, type, subType, initialBalance)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        _errorChannel.trySend(e.message ?: "Failed to create account")
        null
    }

    suspend fun createInlineCategory(
        name: String,
        type: AccountType,
        parentId: Long?
    ): Long? = try {
        inlineHelper.createInlineCategory(name, type, parentId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        _errorChannel.trySend(e.message ?: "Failed to create category")
        null
    }

    companion object {
        fun Factory(
            transactionRepository: TransactionRepository,
            accountRepository: AccountRepository,
            envelopeRepository: EnvelopeRepository,
            assetRepository: AssetRepository,
            bookmarkRepository: TransactionBookmarkRepository,
            achievementEngine: AchievementEngine? = null,
            taxTemplateRepository: TaxTemplateRepository? = null,
            debtLoanRepository: DebtLoanRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AddTransactionViewModel(
                    transactionRepository,
                    accountRepository,
                    envelopeRepository,
                    assetRepository,
                    bookmarkRepository,
                    achievementEngine,
                    taxTemplateRepository,
                    debtLoanRepository
                )
            }
        }
    }
}
