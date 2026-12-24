package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.domain.envelope.EnvelopeAllocationEngine
import com.fidluc.moneymanager.domain.envelope.IncomeAllocationResult
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.feature.ledger.components.CategoryDisplayItem
import com.fidluc.moneymanager.feature.ledger.components.PersonalDebtContactOption
import com.fidluc.moneymanager.feature.ledger.components.SplitMode
import com.fidluc.moneymanager.feature.ledger.components.SplitParticipantUi
import com.fidluc.moneymanager.feature.ledger.components.buildCategoryDisplayItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class IncomeAllocationPostSaveSummary(
    val journalId: Long,
    val categoryName: String,
    val totalAmount: Double,
    val allocationResult: IncomeAllocationResult?
)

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
    val splitParticipants: List<SplitParticipantUi> = emptyList()
)

class AddTransactionViewModel(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val envelopeRepository: EnvelopeRepository,
    assetRepository: AssetRepository,
    bookmarkRepository: TransactionBookmarkRepository,
    private val achievementEngine: AchievementEngine? = null,
    taxTemplateRepository: TaxTemplateRepository? = null,
    private val debtLoanRepository: DebtLoanRepository? = null
) : ViewModel() {

    val personalDebtContacts: StateFlow<List<PersonalDebtContactOption>> =
        (debtLoanRepository?.observeDebtLoanSummaries() ?: flowOf(emptyList()))
            .map { summaries ->
                val byName = linkedMapOf<String, Pair<String, Double>>()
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
                    byName[key] = if (existing == null) {
                        displayName to signedBalance
                    } else {
                        existing.first to (existing.second + signedBalance)
                    }
                }
                byName.values
                    .map { (name, net) -> PersonalDebtContactOption(name = name, netBalance = net) }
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

    val expenseCategoriesState: StateFlow<List<AccountEntity>> =
        accountRepository.observeAccountsByType(AccountType.EXPENSE)
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val incomeCategoriesState: StateFlow<List<AccountEntity>> =
        accountRepository.observeAccountsByType(AccountType.INCOME)
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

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

    private val _saveSuccessEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saveSuccessEvent: SharedFlow<Unit> = _saveSuccessEvent.asSharedFlow()

    private val _postIncomeAllocationEvent =
        MutableSharedFlow<IncomeAllocationPostSaveSummary>(extraBufferCapacity = 1)
    val postIncomeAllocationEvent: SharedFlow<IncomeAllocationPostSaveSummary> =
        _postIncomeAllocationEvent.asSharedFlow()

    private val _errorChannel = Channel<String>(Channel.BUFFERED)
    val errorMessage: Flow<String> = _errorChannel.receiveAsFlow()

    private fun triggerAchievementCheck(hasEnvelope: Boolean = false) {
        achievementEngine?.emitEvent(
            com.fidluc.moneymanager.core.achievements.AchievementEvent.TransactionSaved(
                hasEnvelope = hasEnvelope
            )
        )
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
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                transactionRepository.recordExpense(
                    amount = amount,
                    fromAccountId = fromAccountId,
                    categoryAccountId = categoryAccountId,
                    envelopeId = envelopeId,
                    description = description.ifBlank { "Expense" },
                    notes = notes,
                    linkedAssetId = linkedAssetId,
                    taxAmount = taxAmount,
                    frictionalCost = frictionalCost,
                    taxAccountId = taxAccountId,
                    timestamp = timestamp
                )
                _saveSuccessEvent.emit(Unit)
                triggerAchievementCheck()
            } catch (e: Exception) {
                _errorChannel.trySend(e.message ?: "Failed to save transaction")
            }
        }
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
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val debtRepo = debtLoanRepository
                    ?: throw IllegalStateException("DebtLoanRepository is required to split expenses")
                val cleanDesc = description.ifBlank { "Split Expense" }
                val splitNote = buildString {
                    append("Split: ")
                    append(cleanDesc)
                    if (notes.isNotBlank()) {
                        append(" - ")
                        append(notes.trim())
                    }
                }
                debtRepo.runInTransaction {
                    val p2pDebitLegs = debtRepo.resolveSplitExpenseDebitLegs(
                        friendShares = friendShares,
                        notes = splitNote,
                        timestamp = timestamp
                    )
                    transactionRepository.recordSplitExpense(
                        myShare = myShare,
                        additionalDebitLegs = p2pDebitLegs,
                        fromAccountId = fromAccountId,
                        categoryAccountId = categoryAccountId,
                        envelopeId = envelopeId,
                        description = cleanDesc,
                        notes = notes,
                        linkedAssetId = linkedAssetId,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        taxAccountId = taxAccountId,
                        timestamp = timestamp,
                        grossTaxAmount = grossTaxAmount,
                        grossFrictionalCost = grossFrictionalCost
                    )
                    debtRepo.syncDebtStatusesForAccounts(
                        p2pDebitLegs.map { it.accountId }.toSet()
                    )
                }
                _saveSuccessEvent.emit(Unit)
                triggerAchievementCheck()
            } catch (e: Exception) {
                _errorChannel.trySend(e.message ?: "Failed to save split expense")
            }
        }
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
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val debtRepo = debtLoanRepository
                    ?: throw IllegalStateException("DebtLoanRepository is required to split expenses")
                val cleanDesc = description.ifBlank { "Split Expense" }
                val splitNote = buildString {
                    append("Split: ")
                    append(cleanDesc)
                    if (notes.isNotBlank()) {
                        append(" - ")
                        append(notes.trim())
                    }
                }
                debtRepo.runInTransaction {
                    val existing = transactionRepository.observeTransactionById(journalId).first()
                    val oldDebitLegs = existing?.legs?.filter { it.entryType == EntryType.DEBIT }
                        ?: emptyList()
                    val oldAccountIds = oldDebitLegs.map { it.accountId }.toSet()

                    debtRepo.revertSplitExpensePrincipalAdjustments(oldDebitLegs)

                    val excludedPayableOffsets = oldDebitLegs
                        .groupBy { it.accountId }
                        .mapValues { (_, legsForAcc) ->
                            FinancialMathUtils.roundFiat(legsForAcc.sumOf { it.amount })
                        }

                    val p2pDebitLegs = debtRepo.resolveSplitExpenseDebitLegs(
                        friendShares = friendShares,
                        notes = splitNote,
                        timestamp = timestamp,
                        excludedPayableOffsets = excludedPayableOffsets
                    )
                    transactionRepository.updateSplitExpense(
                        journalId = journalId,
                        myShare = myShare,
                        additionalDebitLegs = p2pDebitLegs,
                        fromAccountId = fromAccountId,
                        categoryAccountId = categoryAccountId,
                        envelopeId = envelopeId,
                        description = cleanDesc,
                        notes = notes,
                        linkedAssetId = linkedAssetId,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        taxAccountId = taxAccountId,
                        timestamp = timestamp,
                        grossTaxAmount = grossTaxAmount,
                        grossFrictionalCost = grossFrictionalCost
                    )
                    val newAccountIds = p2pDebitLegs.map { it.accountId }.toSet()
                    debtRepo.syncDebtStatusesForAccounts(oldAccountIds + newAccountIds)
                }
                _saveSuccessEvent.emit(Unit)
                triggerAchievementCheck()
            } catch (e: Exception) {
                _errorChannel.trySend(e.message ?: "Failed to update split expense")
            }
        }
    }

    suspend fun computeIncomeAllocationPreview(
        amount: Double,
        taxAmount: Double,
        frictionalCost: Double,
        categoryAccountId: Long?
    ): IncomeAllocationPreview? {
        if (categoryAccountId == null || amount <= 0.0) return null
        return try {
            val selectedCategory =
                incomeCategoriesState.value.firstOrNull { it.id == categoryAccountId }
            val directRules = envelopeRepository.getRulesForIncomeCategorySync(categoryAccountId)
            val isInherited = directRules.isEmpty() && selectedCategory?.parentId != null
            val categoryRules = directRules.ifEmpty {
                selectedCategory?.parentId?.let { parentId ->
                    envelopeRepository.getRulesForIncomeCategorySync(parentId)
                } ?: emptyList()
            }
            if (categoryRules.isEmpty()) return null

            val netDeposit = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                (amount - taxAmount - frictionalCost).coerceAtLeast(0.0)
            )
            if (netDeposit <= 0.0) return null

            val activeEnvelopes =
                envelopeRepository.observeActiveEnvelopes().first().associateBy { it.id }
            val balances = envelopeRepository.observeEnvelopeBalances().first()
                .associate { it.envelopeId to it.currentBalance }
            val result = EnvelopeAllocationEngine.calculateAllocations(
                incomeAmount = netDeposit,
                activeRules = categoryRules,
                envelopeMap = activeEnvelopes,
                currentBalances = balances
            )
            val parentName = if (isInherited) {
                selectedCategory.parentId.let { pid ->
                    incomeCategoriesState.value.firstOrNull { it.id == pid }?.name
                }
            } else null

            IncomeAllocationPreview(
                result = result,
                isInheritedFromParent = isInherited,
                parentCategoryName = parentName
            )
        } catch (_: Exception) {
            null
        }
    }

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
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            val startMs = System.currentTimeMillis()
            try {
                val selectedCategory =
                    incomeCategoriesState.value.firstOrNull { it.id == categoryAccountId }
                val directRules =
                    envelopeRepository.getRulesForIncomeCategorySync(categoryAccountId)
                val categoryRules = directRules.ifEmpty {
                    selectedCategory?.parentId?.let { parentId ->
                        envelopeRepository.getRulesForIncomeCategorySync(parentId)
                    } ?: emptyList()
                }
                val rulesMs = System.currentTimeMillis() - startMs
                val categoryName = selectedCategory?.name ?: "Income"

                val (journalId, allocationResult) = if (categoryRules.isNotEmpty()) {
                    val activeEnvelopes =
                        envelopeRepository.observeActiveEnvelopes().first().associateBy { it.id }
                    val balances = envelopeRepository.observeEnvelopeBalances().first()
                        .associate { it.envelopeId to it.currentBalance }

                    val netDeposit =
                        com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                            amount - taxAmount - frictionalCost
                        )
                    val result = EnvelopeAllocationEngine.calculateAllocations(
                        incomeAmount = netDeposit.coerceAtLeast(0.0),
                        activeRules = categoryRules,
                        envelopeMap = activeEnvelopes,
                        currentBalances = balances
                    )

                    val allocationPairs = result.allocations.flatMap { alloc ->
                        val list = mutableListOf(Pair(alloc.envelopeId, alloc.allocatedAmount))
                        if (alloc.spilloverEnvelopeId != null && alloc.spilloverAmount > 0.0) {
                            list.add(Pair(alloc.spilloverEnvelopeId, alloc.spilloverAmount))
                        }
                        list
                    }

                    val id = transactionRepository.recordIncomeWithAllocations(
                        amount = amount,
                        toAccountId = toAccountId,
                        categoryAccountId = categoryAccountId,
                        description = description.ifBlank { "Income" },
                        allocations = allocationPairs,
                        notes = notes,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        taxAccountId = taxAccountId,
                        timestamp = timestamp
                    )
                    Pair(id, result)
                } else {
                    val id = transactionRepository.recordIncome(
                        amount = amount,
                        toAccountId = toAccountId,
                        categoryAccountId = categoryAccountId,
                        description = description.ifBlank { "Income" },
                        notes = notes,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        taxAccountId = taxAccountId,
                        timestamp = timestamp
                    )
                    Pair(id, null)
                }

                val netDeposit = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                    amount - taxAmount - frictionalCost
                ).coerceAtLeast(0.0)
                _postIncomeAllocationEvent.emit(
                    IncomeAllocationPostSaveSummary(
                        journalId = journalId,
                        categoryName = categoryName,
                        totalAmount = allocationResult?.totalIncome ?: netDeposit,
                        allocationResult = allocationResult
                    )
                )
                val totalMs = System.currentTimeMillis() - startMs
                com.fidluc.moneymanager.core.utils.AppLogger.d(
                    "SaveTiming",
                    "saveIncome total=${totalMs}ms rules=${rulesMs}ms journalId=$journalId"
                )
                _saveSuccessEvent.emit(Unit)
                triggerAchievementCheck()
            } catch (e: Exception) {
                _errorChannel.trySend(e.message ?: "Failed to save income")
            }
        }
    }

    fun saveTransfer(
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        envelopeId: Long? = null,
        description: String,
        notes: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                transactionRepository.recordTransfer(
                    amount = amount,
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    envelopeId = envelopeId,
                    description = description.trim(),
                    notes = notes,
                    timestamp = timestamp
                )
                _saveSuccessEvent.emit(Unit)
                triggerAchievementCheck()
            } catch (e: Exception) {
                _errorChannel.trySend(e.message ?: "Failed to save transfer")
            }
        }
    }

    fun loadTransactionForEdit(journalId: Long): Flow<TransactionEditPrefill?> {
        return combine(
            transactionRepository.observeTransactionById(journalId),
            accountRepository.observeAllAccountsIncludingArchived()
        ) { journalWithLegs, accounts ->
            if (journalWithLegs == null) return@combine null

            val journal = journalWithLegs.journal
            val legs = journalWithLegs.legs
            val accountsById = accounts.associateBy { it.id }

            val debitLegs = legs.filter { it.entryType == EntryType.DEBIT }
            val creditLegs = legs.filter { it.entryType == EntryType.CREDIT }

            val hasIncomeCategory =
                creditLegs.any { accountsById[it.accountId]?.type == AccountType.INCOME }
            val hasExpenseCategory =
                debitLegs.any { accountsById[it.accountId]?.type == AccountType.EXPENSE }

            val notes = legs.firstOrNull { it.notes.isNotBlank() }?.notes ?: ""
            val legEnvelopeId = legs.firstOrNull { it.envelopeId != null }?.envelopeId

            when {
                hasIncomeCategory -> {
                    val incomeCreditLeg =
                        creditLegs.firstOrNull { accountsById[it.accountId]?.type == AccountType.INCOME }
                            ?: creditLegs.firstOrNull()
                    val depositDebitLeg = debitLegs.firstOrNull {
                        val acc = accountsById[it.accountId]
                        acc != null && acc.type == AccountType.ASSET && (acc.subType == AccountSubType.BANK || acc.subType == AccountSubType.CASH || acc.subType == AccountSubType.BROKERAGE)
                    } ?: debitLegs.firstOrNull()
                    val incomeTaxDebitLeg = debitLegs.firstOrNull { leg ->
                        leg != depositDebitLeg &&
                                accountsById[leg.accountId]?.type == AccountType.ASSET
                    }

                    val baseAmount = incomeCreditLeg?.amount ?: debitLegs.sumOf { it.amount }

                    TransactionEditPrefill(
                        tabIndex = 0,
                        baseAmount = baseAmount,
                        primaryAccountId = depositDebitLeg?.accountId,
                        secondaryAccountId = incomeCreditLeg?.accountId,
                        envelopeId = legEnvelopeId,
                        description = journal.description,
                        notes = notes,
                        taxAmount = journal.taxAmount,
                        taxAccountId = incomeTaxDebitLeg?.accountId,
                        frictionalCost = journal.frictionalCost,
                        linkedAssetId = journal.linkedAssetId,
                        timestamp = journal.timestamp
                    )
                }

                hasExpenseCategory -> {
                    val expenseDebitLeg =
                        debitLegs.firstOrNull { accountsById[it.accountId]?.type == AccountType.EXPENSE }
                            ?: debitLegs.firstOrNull()
                    val paymentCreditLeg = creditLegs.firstOrNull {
                        val acc = accountsById[it.accountId]
                        acc != null && (
                                (acc.type == AccountType.ASSET && (acc.subType == AccountSubType.BANK || acc.subType == AccountSubType.CASH || acc.subType == AccountSubType.BROKERAGE)) ||
                                        (acc.type == AccountType.LIABILITY && acc.subType == AccountSubType.CREDIT_CARD)
                                )
                    } ?: creditLegs.firstOrNull()

                    val p2pDebitLegs = debitLegs.filter { leg ->
                        leg != expenseDebitLeg &&
                                accountsById[leg.accountId]?.let { acc ->
                                    (acc.subType == AccountSubType.RECEIVABLE && acc.name.startsWith(
                                        "Receivable: "
                                    )) ||
                                            (acc.subType == AccountSubType.PAYABLE && acc.name.startsWith(
                                                "Payable: "
                                            ))
                                } == true
                    }
                    val hasSplitLegs = p2pDebitLegs.isNotEmpty()
                    val splitByName = linkedMapOf<String, Double>()
                    if (hasSplitLegs) {
                        for (leg in p2pDebitLegs) {
                            val accName = accountsById[leg.accountId]?.name ?: continue
                            val personName = accName
                                .removePrefix("Receivable: ")
                                .removePrefix("Payable: ")
                                .trim()
                            if (personName.isNotBlank()) {
                                splitByName[personName] = FinancialMathUtils.roundFiat(
                                    (splitByName[personName] ?: 0.0) + leg.amount
                                )
                            }
                        }
                    }
                    val splitParticipants = splitByName.map { (name, share) ->
                        val formatted = if (share % 1.0 == 0.0) {
                            share.toLong().toString()
                        } else {
                            String.format(java.util.Locale.US, "%.2f", share)
                        }
                        SplitParticipantUi(name = name, exactShareText = formatted)
                    }
                    val totalFriendShares = FinancialMathUtils.roundFiat(
                        splitByName.values.sum()
                    )

                    val grossAmount = expenseDebitLeg?.amount ?: paymentCreditLeg?.amount ?: 0.0
                    val isLumpedSingleDebit = debitLegs.size <= 1
                    val myBaseAmount = if (isLumpedSingleDebit) {
                        (grossAmount - journal.taxAmount - journal.frictionalCost).coerceAtLeast(0.0)
                    } else {
                        grossAmount
                    }
                    val preSplitTax = journal.splitGrossTaxAmount ?: journal.taxAmount
                    val preSplitFriction =
                        journal.splitGrossFrictionAmount ?: journal.frictionalCost
                    val friendTaxAndFriction = if (hasSplitLegs) {
                        ((preSplitTax - journal.taxAmount) + (preSplitFriction - journal.frictionalCost))
                            .coerceAtLeast(0.0)
                    } else {
                        0.0
                    }
                    val baseAmount = if (hasSplitLegs) {
                        FinancialMathUtils.roundFiat(myBaseAmount + totalFriendShares - friendTaxAndFriction)
                            .coerceAtLeast(0.0)
                    } else {
                        myBaseAmount
                    }

                    val p2pSet = p2pDebitLegs.toSet()
                    val expenseTaxDebitLeg = if (debitLegs.size > 1) {
                        debitLegs.firstOrNull { leg ->
                            leg != expenseDebitLeg && leg !in p2pSet &&
                                    accountsById[leg.accountId]?.let { acc ->
                                        acc.type == AccountType.EXPENSE ||
                                                acc.type == AccountType.LIABILITY ||
                                                acc.type == AccountType.ASSET
                                    } == true
                        }
                    } else {
                        null
                    }

                    TransactionEditPrefill(
                        tabIndex = 1,
                        baseAmount = baseAmount,
                        primaryAccountId = paymentCreditLeg?.accountId,
                        secondaryAccountId = expenseDebitLeg?.accountId,
                        envelopeId = legEnvelopeId,
                        description = journal.description,
                        notes = notes,
                        taxAmount = preSplitTax,
                        taxAccountId = expenseTaxDebitLeg?.accountId,
                        frictionalCost = preSplitFriction,
                        linkedAssetId = journal.linkedAssetId,
                        timestamp = journal.timestamp,
                        isSplitEnabled = hasSplitLegs,
                        splitMode = SplitMode.EXACT,
                        splitParticipants = splitParticipants
                    )
                }

                else -> {
                    val fromLeg = creditLegs.firstOrNull()
                    val toLeg = debitLegs.firstOrNull()
                    val baseAmount = fromLeg?.amount ?: toLeg?.amount ?: 0.0

                    TransactionEditPrefill(
                        tabIndex = 2,
                        baseAmount = baseAmount,
                        primaryAccountId = fromLeg?.accountId,
                        secondaryAccountId = toLeg?.accountId,
                        envelopeId = legEnvelopeId,
                        description = journal.description,
                        notes = notes,
                        taxAmount = journal.taxAmount,
                        frictionalCost = journal.frictionalCost,
                        linkedAssetId = journal.linkedAssetId,
                        timestamp = journal.timestamp
                    )
                }
            }
        }.flowOn(Dispatchers.Default)
    }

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
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val debtRepo = debtLoanRepository
                if (debtRepo != null) {
                    debtRepo.runInTransaction {
                        val existing =
                            transactionRepository.observeTransactionById(journalId).first()
                        val oldDebitLegs =
                            existing?.legs?.filter { it.entryType == EntryType.DEBIT }
                                ?: emptyList()
                        val oldAccountIds = oldDebitLegs.map { it.accountId }.toSet()
                        debtRepo.revertSplitExpensePrincipalAdjustments(oldDebitLegs)
                        transactionRepository.updateExpense(
                            journalId = journalId,
                            amount = amount,
                            fromAccountId = fromAccountId,
                            categoryAccountId = categoryAccountId,
                            envelopeId = envelopeId,
                            description = description.ifBlank { "Expense" },
                            notes = notes,
                            linkedAssetId = linkedAssetId,
                            taxAmount = taxAmount,
                            frictionalCost = frictionalCost,
                            taxAccountId = taxAccountId,
                            timestamp = timestamp
                        )
                        debtRepo.syncDebtStatusesForAccounts(oldAccountIds)
                    }
                } else {
                    transactionRepository.updateExpense(
                        journalId = journalId,
                        amount = amount,
                        fromAccountId = fromAccountId,
                        categoryAccountId = categoryAccountId,
                        envelopeId = envelopeId,
                        description = description.ifBlank { "Expense" },
                        notes = notes,
                        linkedAssetId = linkedAssetId,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        taxAccountId = taxAccountId,
                        timestamp = timestamp
                    )
                }
                _saveSuccessEvent.emit(Unit)
                triggerAchievementCheck()
            } catch (e: Exception) {
                _errorChannel.trySend(e.message ?: "Failed to update transaction")
            }
        }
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
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                transactionRepository.runInTransaction {
                    transactionRepository.updateIncome(
                        journalId = journalId,
                        amount = amount,
                        toAccountId = toAccountId,
                        categoryAccountId = categoryAccountId,
                        description = description.ifBlank { "Income" },
                        notes = notes,
                        taxAmount = taxAmount,
                        taxAccountId = taxAccountId,
                        frictionalCost = frictionalCost,
                        timestamp = timestamp
                    )
                    val selectedCategory =
                        incomeCategoriesState.value.firstOrNull { it.id == categoryAccountId }
                    val directRules =
                        envelopeRepository.getRulesForIncomeCategorySync(categoryAccountId)
                    val categoryRules = directRules.ifEmpty {
                        selectedCategory?.parentId?.let { parentId ->
                            envelopeRepository.getRulesForIncomeCategorySync(parentId)
                        } ?: emptyList()
                    }
                    val allocationPairs = if (categoryRules.isNotEmpty()) {
                        val activeEnvelopes =
                            envelopeRepository.observeActiveEnvelopes().first()
                                .associateBy { it.id }
                        val previousAllocations = envelopeRepository
                            .getEnvelopeTransactionsByJournalId(journalId)
                            .filter { it.transferToEnvelopeId == null && it.amount > 0.0 }
                            .groupBy { it.envelopeId }
                            .mapValues { (_, list) -> list.sumOf { it.amount } }
                        val balances = envelopeRepository.observeEnvelopeBalances().first()
                            .associate { tuple ->
                                val prev = previousAllocations[tuple.envelopeId] ?: 0.0
                                tuple.envelopeId to (tuple.currentBalance - prev)
                            }
                        val netDeposit =
                            com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                                (amount - taxAmount - frictionalCost).coerceAtLeast(0.0)
                            )
                        val result = EnvelopeAllocationEngine.calculateAllocations(
                            incomeAmount = netDeposit,
                            activeRules = categoryRules,
                            envelopeMap = activeEnvelopes,
                            currentBalances = balances
                        )
                        result.allocations.flatMap { alloc ->
                            val list = mutableListOf(Pair(alloc.envelopeId, alloc.allocatedAmount))
                            if (alloc.spilloverEnvelopeId != null && alloc.spilloverAmount > 0.0) {
                                list.add(Pair(alloc.spilloverEnvelopeId, alloc.spilloverAmount))
                            }
                            list
                        }
                    } else {
                        emptyList()
                    }
                    envelopeRepository.replaceIncomeAllocationsForJournal(
                        journalId = journalId,
                        allocations = allocationPairs,
                        timestamp = timestamp
                    )
                }
                _saveSuccessEvent.emit(Unit)
                triggerAchievementCheck()
            } catch (e: Exception) {
                _errorChannel.trySend(e.message ?: "Failed to update income")
            }
        }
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
    ) {
        viewModelScope.launch {
            try {
                transactionRepository.updateTransfer(
                    journalId = journalId,
                    amount = amount,
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    envelopeId = envelopeId,
                    description = description.trim(),
                    notes = notes,
                    timestamp = timestamp
                )
                _saveSuccessEvent.emit(Unit)
                triggerAchievementCheck()
            } catch (e: Exception) {
                _errorChannel.trySend(e.message ?: "Failed to update transfer")
            }
        }
    }

    suspend fun createInlineAccount(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        initialBalance: Double
    ): Long? {
        return try {
            require(initialBalance.isFinite() && initialBalance >= 0.0) {
                "Initial balance must be finite and non-negative"
            }
            val stdName = name.toStandardizedName()
            transactionRepository.runInTransaction {
                val newId = accountRepository.createAccount(
                    name = stdName,
                    type = type,
                    subType = subType
                )
                if (initialBalance > 0.0) {
                    val allAccounts =
                        accountRepository.observeAllAccountsIncludingArchived().first()
                    val accounts = allAccounts.filter { it.type == AccountType.EQUITY }
                    val equityId = accounts.firstOrNull {
                        it.isActive && it.name.contains(
                            "Opening Balances Equity",
                            ignoreCase = true
                        )
                    }?.id
                        ?: accounts.firstOrNull {
                            it.name.contains("Opening Balances Equity", ignoreCase = true)
                        }?.id
                        ?: accounts.firstOrNull { it.isActive }?.id
                        ?: accounts.firstOrNull()?.id
                        ?: accountRepository.createAccount(
                            name = "Opening Balances Equity",
                            type = AccountType.EQUITY,
                            subType = AccountSubType.CAPITAL
                        )
                    transactionRepository.recordOpeningBalance(
                        amount = initialBalance,
                        accountId = newId,
                        openingEquityAccountId = equityId,
                        accountName = stdName,
                        accountType = type
                    )
                }
                newId
            }
        } catch (e: Exception) {
            _errorChannel.trySend(e.message ?: "Failed to create account")
            null
        }
    }

    suspend fun createInlineCategory(
        name: String,
        type: AccountType,
        parentId: Long?
    ): Long? {
        return try {
            val stdName = name.toStandardizedName()
            accountRepository.createAccount(
                name = stdName,
                type = type,
                subType = if (type == AccountType.INCOME) AccountSubType.INCOME_CATEGORY else AccountSubType.EXPENSE_CATEGORY,
                parentId = parentId
            )
        } catch (e: Exception) {
            _errorChannel.trySend(e.message ?: "Failed to create category")
            null
        }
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
