package com.fidluc.moneymanager.feature.templates

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class CreateTemplateUiState(
    val templateId: Long? = null,
    val title: String = "",
    val amountInput: String = "",
    val transactionType: String = "EXPENSE",
    val fromAccountId: Long? = null,
    val toAccountId: Long? = null,
    val envelopeId: Long? = null,
    val debtLoanId: Long? = null,
    val formalLoans: List<DebtLoanEntity> = emptyList(),
    val hasTax: Boolean = false,
    val inheritTaxFromProfile: Boolean = false,
    val taxRateInput: String = "18.0",
    val taxMode: String = "EXCLUSIVE", // EXCLUSIVE or INCLUSIVE
    val taxAccountId: Long? = null,
    val notes: String = "",
    val accounts: List<AccountEntity> = emptyList(),
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val activeTaxProfile: TaxProfileModel? = null,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false
)

class CreateTemplateViewModel(
    private val templateId: Long?,
    private val prefillJournalId: Long?,
    private val bookmarkRepository: TransactionBookmarkRepository,
    private val accountRepository: AccountRepository,
    private val envelopeRepository: EnvelopeRepository,
    private val ledgerDao: LedgerDao,
    private val taxTemplateRepository: TaxTemplateRepository? = null,
    private val debtLoanRepository: DebtLoanRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateTemplateUiState(templateId = templateId))
    val uiState: StateFlow<CreateTemplateUiState> = _uiState.asStateFlow()

    private val _errorChannel = Channel<String>(Channel.BUFFERED)
    val errorMessage: Flow<String> = _errorChannel.receiveAsFlow()
    private val saveGuard = SingleFlightGuard()

    init {
        loadInitialData()
    }

    private data class InitialTemplateData(
        val accounts: List<AccountEntity>,
        val envelopes: List<EnvelopeEntity>
    )

    private fun loadInitialData() {
        viewModelScope.launch {
            val (accounts, envelopes) = combine(
                accountRepository.observeAllActiveAccounts(),
                envelopeRepository.observeActiveEnvelopes()
            ) { accounts, envelopes ->
                InitialTemplateData(accounts, envelopes)
            }.first()

            _uiState.update { current ->
                current.copy(
                    accounts = accounts,
                    envelopes = envelopes
                )
            }
        }

        if (debtLoanRepository != null) {
            viewModelScope.launch {
                debtLoanRepository.observeDebtsByType(DebtType.FORMAL_LOAN).collect { loans ->
                    _uiState.update { it.copy(formalLoans = loans) }
                }
            }
        }

        if (taxTemplateRepository != null) {
            viewModelScope.launch {
                taxTemplateRepository.activeProfileFlow.collect { profile ->
                    _uiState.update { it.copy(activeTaxProfile = profile) }
                }
            }
        }

        if (templateId != null && templateId > 0) {
            viewModelScope.launch {
                val template = bookmarkRepository.getBookmarkById(templateId)
                if (template != null) {
                    _uiState.update {
                        it.copy(
                            title = template.title,
                            amountInput = if (template.amount > 0.0) template.amount.toString() else "",
                            transactionType = template.transactionType,
                            fromAccountId = template.fromAccountId,
                            toAccountId = template.toAccountId,
                            envelopeId = template.envelopeId,
                            debtLoanId = template.debtLoanId,
                            hasTax = template.hasTax || template.inheritTaxFromProfile,
                            inheritTaxFromProfile = template.inheritTaxFromProfile,
                            taxRateInput = if (template.taxRate > 0.0) template.taxRate.toString() else "18.0",
                            taxMode = template.taxMode,
                            taxAccountId = template.taxAccountId,
                            notes = template.notes
                        )
                    }
                }
            }
        } else if (prefillJournalId != null && prefillJournalId > 0) {
            viewModelScope.launch(Dispatchers.Default) {
                val journalWithLegs = ledgerDao.observeJournalWithLegs(prefillJournalId).first()
                if (journalWithLegs != null) {
                    val journal = journalWithLegs.journal
                    val legs = journalWithLegs.legs
                    val accounts =
                        accountRepository.observeAllAccountsIncludingArchived().first()
                            .associateBy { it.id }

                    val debitLegs = legs.filter { it.entryType == EntryType.DEBIT }
                    val creditLegs = legs.filter { it.entryType == EntryType.CREDIT }

                    val hasIncomeCategory =
                        creditLegs.any { accounts[it.accountId]?.type == AccountType.INCOME }
                    val hasExpenseCategory =
                        debitLegs.any { accounts[it.accountId]?.type == AccountType.EXPENSE }

                    val detectedType = when {
                        hasIncomeCategory -> "INCOME"
                        hasExpenseCategory -> "EXPENSE"
                        else -> "TRANSFER"
                    }

                    val (fromId, toId, baseAmt) = when (detectedType) {
                        "INCOME" -> {
                            val incomeCreditLeg =
                                creditLegs.firstOrNull { accounts[it.accountId]?.type == AccountType.INCOME }
                                    ?: creditLegs.firstOrNull()
                            val depositDebitLeg = debitLegs.firstOrNull {
                                val acc = accounts[it.accountId]
                                acc != null && acc.type == AccountType.ASSET && (acc.subType == AccountSubType.BANK || acc.subType == AccountSubType.CASH || acc.subType == AccountSubType.BROKERAGE)
                            } ?: debitLegs.firstOrNull()
                            val amount = incomeCreditLeg?.amount ?: debitLegs.sumOf { it.amount }
                            Triple(incomeCreditLeg?.accountId, depositDebitLeg?.accountId, amount)
                        }

                        "EXPENSE" -> {
                            val expenseDebitLeg =
                                debitLegs.firstOrNull { accounts[it.accountId]?.type == AccountType.EXPENSE }
                                    ?: debitLegs.firstOrNull()
                            val paymentCreditLeg = creditLegs.firstOrNull {
                                val acc = accounts[it.accountId]
                                acc != null && (
                                        (acc.type == AccountType.ASSET && (acc.subType == AccountSubType.BANK || acc.subType == AccountSubType.CASH || acc.subType == AccountSubType.BROKERAGE)) ||
                                                (acc.type == AccountType.LIABILITY && acc.subType == AccountSubType.CREDIT_CARD)
                                        )
                            } ?: creditLegs.firstOrNull()
                            val gross = paymentCreditLeg?.amount ?: expenseDebitLeg?.amount ?: 0.0
                            val net =
                                (gross - journal.taxAmount - journal.frictionalCost).coerceAtLeast(
                                    0.0
                                )
                            Triple(
                                paymentCreditLeg?.accountId,
                                expenseDebitLeg?.accountId,
                                if (net > 0.0) net else gross
                            )
                        }

                        else -> { // TRANSFER
                            val fromLeg = creditLegs.firstOrNull()
                            val toLeg = debitLegs.firstOrNull()
                            Triple(
                                fromLeg?.accountId,
                                toLeg?.accountId,
                                fromLeg?.amount ?: toLeg?.amount ?: 0.0
                            )
                        }
                    }

                    val hasTax = journal.taxAmount > 0.0
                    val taxLeg = debitLegs.firstOrNull {
                        val acc = accounts[it.accountId]
                        acc?.name?.contains(
                            "tax",
                            ignoreCase = true
                        ) == true || (acc?.type == AccountType.EXPENSE && it.notes.contains(
                            "tax",
                            ignoreCase = true
                        ))
                    }
                    val taxRate = if (hasTax && baseAmt > 0.0) {
                        FinancialMathUtils.roundTo((journal.taxAmount / baseAmt) * 100.0, 1)
                    } else 18.0

                    val legEnvelopeId = legs.firstOrNull { it.envelopeId != null }?.envelopeId
                    val notes = legs.firstOrNull { it.notes.isNotBlank() }?.notes ?: ""

                    _uiState.update {
                        it.copy(
                            title = journal.description,
                            amountInput = if (baseAmt > 0.0) baseAmt.toString() else "",
                            transactionType = detectedType,
                            fromAccountId = fromId ?: it.fromAccountId,
                            toAccountId = toId ?: it.toAccountId,
                            envelopeId = legEnvelopeId,
                            hasTax = hasTax,
                            taxRateInput = if (hasTax) taxRate.toString() else "18.0",
                            taxAccountId = taxLeg?.accountId,
                            notes = notes
                        )
                    }
                }
            }
        }
    }

    fun onTitleChange(title: String) = _uiState.update { it.copy(title = title) }
    fun onAmountChange(amount: String) = _uiState.update { it.copy(amountInput = amount) }
    fun onTransactionTypeChange(type: String) = _uiState.update { current ->
        val accounts = current.accounts
        val fromValid = when (type.uppercase()) {
            "INCOME" -> accounts.any { it.id == current.fromAccountId && it.type == AccountType.INCOME }
            else -> accounts.any {
                it.id == current.fromAccountId && (it.type == AccountType.ASSET || it.type == AccountType.LIABILITY)
            }
        }
        val toValid = when (type.uppercase()) {
            "INCOME" -> accounts.any { it.id == current.toAccountId && it.type == AccountType.ASSET }
            "TRANSFER" -> accounts.any {
                it.id == current.toAccountId && it.id != current.fromAccountId &&
                        (it.type == AccountType.ASSET || it.type == AccountType.LIABILITY)
            }

            else -> accounts.any { it.id == current.toAccountId && it.type == AccountType.EXPENSE }
        }
        current.copy(
            transactionType = type,
            fromAccountId = if (fromValid) current.fromAccountId else null,
            toAccountId = if (toValid) current.toAccountId else null,
            debtLoanId = if (type.equals(
                    "TRANSFER",
                    ignoreCase = true
                )
            ) current.debtLoanId else null
        )
    }

    fun onFromAccountChange(id: Long) = _uiState.update { it.copy(fromAccountId = id) }
    fun onToAccountChange(id: Long) = _uiState.update { current ->
        val linkedLoan = current.debtLoanId?.let { loanId ->
            current.formalLoans.firstOrNull { it.id == loanId }
        }
        val shouldClearLoan = current.debtLoanId != null &&
                id != current.toAccountId &&
                (linkedLoan == null || linkedLoan.accountId != id)
        current.copy(
            toAccountId = id,
            debtLoanId = if (shouldClearLoan) null else current.debtLoanId
        )
    }

    fun onEnvelopeChange(id: Long?) = _uiState.update { it.copy(envelopeId = id) }
    fun onDebtLoanChange(loan: DebtLoanEntity?) = _uiState.update { current ->
        if (loan == null) {
            current.copy(debtLoanId = null)
        } else {
            val prefillAmt = if (current.amountInput.isBlank() && (loan.emiAmount ?: 0.0) > 0.0) {
                val emi = loan.emiAmount ?: 0.0
                if (emi % 1.0 == 0.0) emi.toLong().toString() else emi.toString()
            } else {
                current.amountInput
            }
            current.copy(
                debtLoanId = loan.id,
                transactionType = "TRANSFER",
                toAccountId = loan.accountId,
                title = if (current.title.isBlank()) "${loan.counterpartyName} EMI" else current.title,
                amountInput = prefillAmt,
                envelopeId = null,
                hasTax = false,
                inheritTaxFromProfile = false
            )
        }
    }

    fun onNotesChange(notes: String) = _uiState.update { it.copy(notes = notes) }
    fun onToggleTax(enabled: Boolean) = _uiState.update { it.copy(hasTax = enabled) }
    fun onToggleInheritTax(inherit: Boolean) =
        _uiState.update { it.copy(inheritTaxFromProfile = inherit) }

    fun onTaxRateChange(rate: String) = _uiState.update { it.copy(taxRateInput = rate) }
    fun onTaxModeChange(mode: String) = _uiState.update { it.copy(taxMode = mode) }
    fun onTaxAccountChange(id: Long?) = _uiState.update { it.copy(taxAccountId = id) }

    fun onSaveTemplate() {
        val state = _uiState.value
        if (state.title.isBlank()) {
            _errorChannel.trySend("Title is required")
            return
        }
        val fromId = state.fromAccountId
        val toId = state.toAccountId
        if (fromId == null || toId == null) {
            _errorChannel.trySend("Both accounts must be selected")
            return
        }
        if (fromId == toId) {
            _errorChannel.trySend("Source and destination accounts cannot be identical")
            return
        }

        val hasTax = state.hasTax
        val inheritTax = state.hasTax && state.inheritTaxFromProfile
        if (state.debtLoanId != null && (hasTax || inheritTax)) {
            _errorChannel.trySend("Tax settings are not supported for loan-linked EMI templates. Disable tax first.")
            return
        }
        if (state.debtLoanId != null) {
            val linkedLoan = state.formalLoans.firstOrNull { it.id == state.debtLoanId }
            if (linkedLoan != null && linkedLoan.accountId != toId) {
                _errorChannel.trySend("Destination account must match the linked loan account.")
                return
            }
        }
        val profile = state.activeTaxProfile

        val effectiveTaxRate = if (hasTax && inheritTax) {
            if (state.transactionType.equals("INCOME", ignoreCase = true)) {
                profile?.defaultWithholdingRate ?: 10.0
            } else {
                profile?.defaultIndirectTaxRate ?: 18.0
            }
        } else if (hasTax) {
            FinancialMathUtils.parseDecimalInput(state.taxRateInput) ?: 0.0
        } else {
            0.0
        }

        val effectiveTaxMode = if (hasTax && inheritTax) {
            profile?.defaultIndirectTaxMode ?: state.taxMode
        } else {
            state.taxMode
        }

        val taxAccountId = if (hasTax) state.taxAccountId else null

        if (hasTax) {
            if (!inheritTax && (!effectiveTaxRate.isFinite() || effectiveTaxRate <= 0.0 || effectiveTaxRate > 100.0)) {
                _errorChannel.trySend("Tax rate must be between 0% and 100%")
                return
            }
            if (taxAccountId == null) {
                _errorChannel.trySend("Please select a Tax Account")
                return
            }
            if (taxAccountId == fromId || taxAccountId == toId) {
                _errorChannel.trySend("Tax account cannot be identical to source or destination account")
                return
            }
        }

        val parsedAmount = if (state.amountInput.isBlank()) {
            0.0
        } else {
            FinancialMathUtils.parseDecimalInput(state.amountInput)
        }
        if (parsedAmount == null || parsedAmount < 0.0) {
            _errorChannel.trySend("Please enter a valid non-negative amount")
            return
        }
        val amount = FinancialMathUtils.roundFiat(parsedAmount)

        if (!saveGuard.tryAcquire()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                val entity = TransactionBookmarkEntity(
                    id = state.templateId ?: 0,
                    title = state.title.trim(),
                    amount = amount,
                    transactionType = state.transactionType,
                    fromAccountId = fromId,
                    toAccountId = toId,
                    envelopeId = state.envelopeId,
                    debtLoanId = state.debtLoanId,
                    hasTax = hasTax,
                    taxRate = effectiveTaxRate,
                    taxMode = effectiveTaxMode,
                    taxAccountId = taxAccountId,
                    inheritTaxFromProfile = inheritTax,
                    notes = state.notes.trim()
                )
                if (state.templateId != null && state.templateId > 0) {
                    bookmarkRepository.updateBookmark(entity)
                } else {
                    bookmarkRepository.createBookmark(entity)
                }
                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                _errorChannel.trySend("Failed to save: ${e.message}")
            } finally {
                saveGuard.release()
            }
        }
    }

    companion object {
        fun provideFactory(
            templateId: Long?,
            prefillJournalId: Long?,
            bookmarkRepository: TransactionBookmarkRepository,
            accountRepository: AccountRepository,
            envelopeRepository: EnvelopeRepository,
            ledgerDao: LedgerDao,
            taxTemplateRepository: TaxTemplateRepository? = null,
            debtLoanRepository: DebtLoanRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CreateTemplateViewModel(
                    templateId,
                    prefillJournalId,
                    bookmarkRepository,
                    accountRepository,
                    envelopeRepository,
                    ledgerDao,
                    taxTemplateRepository,
                    debtLoanRepository
                )
            }
        }
    }
}
