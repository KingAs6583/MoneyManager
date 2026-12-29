package com.fidluc.moneymanager.data.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.TransactionRunner
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.DebtLoanDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * Repository for friend loans, IOUs, personal credit, and EMI debt obligations.
 * Manages dedicated counterparty accounts per friend per the grill-me architectural decision,
 * ensuring seamless double-entry ledger settlement without distorting income/expense metrics.
 */
class DebtLoanRepository(
    private val debtLoanDao: DebtLoanDao,
    private val accountDao: AccountDao,
    private val ledgerDao: LedgerDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val database: MoneyManagerDatabase? = null
) {

    suspend fun runInTransaction(block: suspend () -> Unit) = withContext(ioDispatcher) {
        if (database != null) {
            database.withTransaction { block() }
        } else {
            block()
        }
    }

    private suspend fun <T> runInTransactionWithResult(block: suspend () -> T): T {
        return if (database != null) {
            database.withTransaction { block() }
        } else {
            block()
        }
    }

    private val transactionRunner = object : TransactionRunner {
        override suspend fun <T> run(block: suspend () -> T): T =
            runInTransactionWithResult(block)
    }

    private val personalDelegate = PersonalDebtLedgerDelegate(
        debtLoanDao = debtLoanDao,
        accountDao = accountDao,
        ledgerDao = ledgerDao,
        ioDispatcher = ioDispatcher,
        transactionRunner = transactionRunner
    )

    private val amendmentDelegate = DebtLoanAmendmentDelegate(
        debtLoanDao = debtLoanDao,
        accountDao = accountDao,
        ledgerDao = ledgerDao,
        ioDispatcher = ioDispatcher,
        transactionRunner = transactionRunner
    )

    private val emiDelegate = FormalLoanEmiDelegate(
        debtLoanDao = debtLoanDao,
        accountDao = accountDao,
        ledgerDao = ledgerDao,
        ioDispatcher = ioDispatcher,
        transactionRunner = transactionRunner
    )

    fun observeActiveDebts(): Flow<List<DebtLoanEntity>> =
        debtLoanDao.observeDebtsByStatus(DebtStatus.ACTIVE).distinctUntilChanged()

    fun observeDebtsByType(type: DebtType): Flow<List<DebtLoanEntity>> =
        debtLoanDao.observeDebtsByType(type, DebtStatus.ACTIVE).distinctUntilChanged()

    fun observeDebtLoanSummaries(): Flow<List<DebtLoanSummaryTuple>> =
        debtLoanDao.observeDebtLoanSummaries().distinctUntilChanged()

    fun observeOutstandingBalance(accountId: Long): Flow<Double> =
        debtLoanDao.observeOutstandingBalance(accountId).distinctUntilChanged()

    fun observeRepaymentHistory(accountId: Long): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForAccount(accountId).distinctUntilChanged()

    fun observeTotalInterestPaidForLoan(accountId: Long): Flow<Double> =
        debtLoanDao.observeTotalInterestPaidForLoan(accountId).distinctUntilChanged()

    fun observeUnrecoveredBadDebtWriteOff(accountId: Long): Flow<Double> =
        debtLoanDao.observeUnrecoveredBadDebtWriteOff(accountId).distinctUntilChanged()

    /**
     * Create a friend loan or formal bank loan with an automatically provisioned dedicated account
     * (e.g. "Receivable: Alex", "Payable: Sam", or "Loan: City Bank") and atomic double-entry ledger funding.
     */
    suspend fun createLoanWithLedgerEntry(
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
        linkedParentJournalId: Long? = null,
        isDirectToSeller: Boolean = false,
        directAssetAccountId: Long? = null
    ): Long = withContext(ioDispatcher) {
        runInTransactionWithResult {
            require(amount.isFinite() && amount >= 0.0) {
                "Loan amount must be finite and non-negative: $amount"
            }
            require(interestRate.isFinite() && interestRate >= 0.0) {
                "Interest rate must be finite and non-negative: $interestRate"
            }
            require(emiAmount == null || (emiAmount.isFinite() && emiAmount >= 0.0)) {
                "EMI amount must be finite and non-negative: $emiAmount"
            }
            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            require(roundedAmount >= 0.0) { "Loan amount cannot be negative: $amount" }
            val nameTrimmed = counterpartyName.toStandardizedName()
            require(nameTrimmed.isNotEmpty()) { "Counterparty name must not be blank" }

            val accountType = when (debtType) {
                DebtType.LENT_TO_OTHER -> AccountType.ASSET
                DebtType.BORROWED_FROM_OTHER, DebtType.FORMAL_LOAN, DebtType.CREDIT_CARD -> AccountType.LIABILITY
            }
            val accountSubType = when (debtType) {
                DebtType.LENT_TO_OTHER -> AccountSubType.RECEIVABLE
                DebtType.BORROWED_FROM_OTHER -> AccountSubType.PAYABLE
                DebtType.FORMAL_LOAN -> AccountSubType.LOAN
                DebtType.CREDIT_CARD -> AccountSubType.CREDIT_CARD
            }
            val prefix = when (debtType) {
                DebtType.LENT_TO_OTHER -> "Lent: "
                DebtType.BORROWED_FROM_OTHER -> "Owe: "
                DebtType.FORMAL_LOAN -> "Loan: "
                DebtType.CREDIT_CARD -> "Card: "
            }

            val accountName = "$prefix$nameTrimmed"

            // Reuse existing account or provision a new one
            val counterpartyAccountId = if (existingAccountId != null && existingAccountId > 0L) {
                existingAccountId
            } else {
                val allAccounts = accountDao.getAllAccounts()
                if (debtType == DebtType.FORMAL_LOAN) {
                    val existingNames = allAccounts.map { it.name.lowercase() }.toSet()
                    var uniqueName = accountName
                    var suffix = 2
                    while (uniqueName.lowercase() in existingNames) {
                        uniqueName = "$accountName ($suffix)"
                        suffix++
                    }
                    accountDao.insertAccount(
                        AccountEntity(
                            name = uniqueName,
                            type = accountType,
                            subType = accountSubType
                        )
                    )
                } else {
                    val existingByCounterparty =
                        if (debtType == DebtType.LENT_TO_OTHER || debtType == DebtType.BORROWED_FROM_OTHER) {
                            debtLoanDao.getAllDebts().firstOrNull {
                                it.debtType == debtType &&
                                        it.counterpartyName.trim()
                                            .equals(nameTrimmed, ignoreCase = true)
                            }
                        } else {
                            null
                        }
                    if (existingByCounterparty != null) {
                        val linkedAcc =
                            allAccounts.firstOrNull { it.id == existingByCounterparty.accountId }
                        if (linkedAcc != null && !linkedAcc.isActive) {
                            throw IllegalArgumentException(
                                "An archived account named '${linkedAcc.name}' already exists. Restore it from Settings -> Archived Items first."
                            )
                        }
                        existingByCounterparty.accountId
                    } else {
                        val existingMatch = allAccounts.firstOrNull {
                            it.type == accountType && it.name.equals(accountName, ignoreCase = true)
                        }
                        if (existingMatch != null) {
                            if (!existingMatch.isActive) {
                                throw IllegalArgumentException(
                                    "An archived account named '$accountName' already exists. Restore it from Settings -> Archived Items first."
                                )
                            }
                            existingMatch.id
                        } else {
                            accountDao.insertAccount(
                                AccountEntity(
                                    name = accountName,
                                    type = accountType,
                                    subType = accountSubType
                                )
                            )
                        }
                    }
                }
            }

            // Reuse existing debt loan record or insert new one
            val existingDebt = debtLoanDao.getDebtLoanByAccountId(counterpartyAccountId)
            val debtId = if (existingDebt != null) {
                val updated = existingDebt.copy(
                    principalAmount = FinancialMathUtils.roundFiat(existingDebt.principalAmount + roundedAmount),
                    status = DebtStatus.ACTIVE,
                    dueDate = dueDate ?: existingDebt.dueDate,
                    interestRate = if (interestRate > 0.0) interestRate else existingDebt.interestRate,
                    interestType = if (interestRate > 0.0) interestType else existingDebt.interestType,
                    tenureMonths = tenureMonths ?: existingDebt.tenureMonths,
                    paymentDueDay = paymentDueDay ?: existingDebt.paymentDueDay,
                    emiAmount = emiAmount ?: existingDebt.emiAmount,
                    assetId = assetId ?: existingDebt.assetId,
                    notes = if (notes.isNotBlank()) notes.trim() else existingDebt.notes,
                    updatedAt = System.currentTimeMillis()
                )
                debtLoanDao.updateDebtLoan(updated)
                existingDebt.id
            } else {
                debtLoanDao.insertDebtLoan(
                    DebtLoanEntity(
                        accountId = counterpartyAccountId,
                        assetId = assetId,
                        counterpartyName = nameTrimmed,
                        debtType = debtType,
                        principalAmount = roundedAmount,
                        interestRate = interestRate,
                        interestType = interestType,
                        tenureMonths = tenureMonths,
                        paymentDueDay = paymentDueDay,
                        startDate = startDate,
                        dueDate = dueDate,
                        emiAmount = emiAmount,
                        status = DebtStatus.ACTIVE,
                        notes = notes.trim()
                    )
                )
            }

            // Post balanced initial funding transaction only when opening/principal > 0.0:
            if (roundedAmount > 0.0) {
                if (isOpeningBalance) {
                    val openingLedgerAmount = if (openingRemainingAmount != null) {
                        require(openingRemainingAmount.isFinite()) {
                            "Remaining balance must be finite: $openingRemainingAmount"
                        }
                        val roundedRemaining = FinancialMathUtils.roundFiat(openingRemainingAmount)
                        require(roundedRemaining > 0.0 && roundedRemaining <= roundedAmount) {
                            "Remaining balance must be positive and not exceed original amount"
                        }
                        roundedRemaining
                    } else {
                        roundedAmount
                    }
                    // Opening balance equity funding without touching bank accounts
                    val allAccounts = accountDao.getAllAccounts()
                    val equityAccount = allAccounts.firstOrNull {
                        it.type == AccountType.EQUITY && it.name.contains(
                            "Opening Balances Equity",
                            ignoreCase = true
                        )
                    } ?: allAccounts.firstOrNull { it.type == AccountType.EQUITY }
                    val equityAccountId = equityAccount?.id ?: accountDao.insertAccount(
                        AccountEntity(
                            name = "Opening Balances Equity",
                            type = AccountType.EQUITY,
                            subType = AccountSubType.CAPITAL
                        )
                    )

                    val journal = JournalEntryEntity(
                        timestamp = startDate,
                        description = "Opening Balance: $accountName",
                        sourceType = SourceType.MANUAL
                    )

                    val legs = if (debtType == DebtType.LENT_TO_OTHER) {
                        listOf(
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = counterpartyAccountId,
                                amount = openingLedgerAmount,
                                entryType = EntryType.DEBIT,
                                notes = "Opening balance receivable"
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = equityAccountId,
                                amount = openingLedgerAmount,
                                entryType = EntryType.CREDIT,
                                notes = "Opening balance equity credit"
                            )
                        )
                    } else {
                        listOf(
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = equityAccountId,
                                amount = openingLedgerAmount,
                                entryType = EntryType.DEBIT,
                                notes = "Opening balance equity debit"
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = counterpartyAccountId,
                                amount = openingLedgerAmount,
                                entryType = EntryType.CREDIT,
                                notes = "Opening balance liability"
                            )
                        )
                    }
                    ledgerDao.insertBalancedTransaction(journal, legs)
                } else if (isDirectToSeller && debtType == DebtType.FORMAL_LOAN) {
                    val resolvedAssetAccountId = directAssetAccountId?.takeIf { it > 0L }
                        ?: assetId?.takeIf { it > 0L }?.let { id ->
                            database?.assetDao()?.getAssetById(id)?.accountId
                        }
                    require(resolvedAssetAccountId != null && resolvedAssetAccountId > 0L) {
                        "A financed asset must be selected for Direct to Seller loans"
                    }

                    // Avoid double-debiting an asset that was already capitalized by the asset-creation flow.
                    val existingCapJournal = assetId?.let { targetAssetId ->
                        ledgerDao.getCapitalizationJournalForAccount(
                            assetAccountId = resolvedAssetAccountId,
                            assetId = targetAssetId
                        )
                    }
                    if (existingCapJournal != null) {
                        val existingCreditLeg = existingCapJournal.legs.firstOrNull {
                            it.entryType == EntryType.CREDIT &&
                                    it.accountId != resolvedAssetAccountId &&
                                    it.amount >= roundedAmount - 0.005
                        }
                        require(existingCreditLeg != null) {
                            "Existing asset capitalization journal cannot cover the direct-to-seller loan amount of $roundedAmount."
                        }
                        val updatedLegs = existingCapJournal.legs.flatMap { leg ->
                            if (leg.id == existingCreditLeg.id) {
                                val remainder =
                                    FinancialMathUtils.roundFiat(leg.amount - roundedAmount)
                                val loanLeg = LedgerEntryEntity(
                                    journalId = existingCapJournal.journal.id,
                                    accountId = counterpartyAccountId,
                                    amount = roundedAmount,
                                    entryType = EntryType.CREDIT,
                                    notes = notes.ifBlank { "Direct-to-seller loan liability" }
                                )
                                if (remainder > 0.005) {
                                    listOf(leg.copy(amount = remainder), loanLeg)
                                } else {
                                    listOf(loanLeg)
                                }
                            } else {
                                listOf(leg)
                            }
                        }
                        ledgerDao.updateBalancedTransaction(
                            journalId = existingCapJournal.journal.id,
                            journal = existingCapJournal.journal.copy(
                                linkedParentJournalId = linkedParentJournalId
                                    ?: existingCapJournal.journal.linkedParentJournalId,
                                updatedAt = System.currentTimeMillis()
                            ),
                            legs = updatedLegs
                        )
                    } else {
                        val journal = JournalEntryEntity(
                            timestamp = startDate,
                            description = "Loan disbursed to seller from $nameTrimmed",
                            sourceType = SourceType.MANUAL,
                            linkedAssetId = assetId,
                            linkedParentJournalId = linkedParentJournalId
                        )

                        val legs = listOf(
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = resolvedAssetAccountId,
                                amount = roundedAmount,
                                entryType = EntryType.DEBIT,
                                notes = notes.ifBlank { "Financed asset via $nameTrimmed" }
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = counterpartyAccountId,
                                amount = roundedAmount,
                                entryType = EntryType.CREDIT,
                                notes = notes.ifBlank { "Direct-to-seller loan liability" }
                            )
                        )
                        ledgerDao.insertBalancedTransaction(journal, legs)
                    }
                } else {
                    // Standard bank cash funding
                    val description = when (debtType) {
                        DebtType.LENT_TO_OTHER -> "Lent to $nameTrimmed"
                        DebtType.FORMAL_LOAN -> "Loan disbursed from $nameTrimmed"
                        else -> "Borrowed from $nameTrimmed"
                    }

                    val journal = JournalEntryEntity(
                        timestamp = startDate,
                        description = description,
                        sourceType = SourceType.MANUAL,
                        linkedParentJournalId = linkedParentJournalId
                    )

                    val legs = if (debtType == DebtType.LENT_TO_OTHER) {
                        listOf(
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = counterpartyAccountId,
                                amount = roundedAmount,
                                entryType = EntryType.DEBIT,
                                notes = notes
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = bankAccountId,
                                amount = roundedAmount,
                                entryType = EntryType.CREDIT,
                                notes = notes
                            )
                        )
                    } else {
                        listOf(
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = bankAccountId,
                                amount = roundedAmount,
                                entryType = EntryType.DEBIT,
                                notes = notes
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = counterpartyAccountId,
                                amount = roundedAmount,
                                entryType = EntryType.CREDIT,
                                notes = notes
                            )
                        )
                    }
                    ledgerDao.insertBalancedTransaction(journal, legs)
                }
            }

            debtId
        }
    }

    suspend fun extendDueDate(debtId: Long, newDueDate: Long) = withContext(ioDispatcher) {
        val existing = debtLoanDao.getDebtLoanById(debtId) ?: return@withContext
        debtLoanDao.updateDebtLoan(
            existing.copy(
                dueDate = newDueDate,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    /**
     * Record a partial or full loan repayment with double-entry precision.
     * Transitions status to SETTLED if remaining balance reaches zero.
     */
    suspend fun recordRepayment(
        debtId: Long,
        accountId: Long,
        debtType: DebtType,
        repaymentAmount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        linkedParentJournalId: Long? = null
    ): Long = withContext(ioDispatcher) {
        runInTransactionWithResult {
            require(repaymentAmount.isFinite() && repaymentAmount > 0.0) {
                "Repayment amount must be finite and positive: $repaymentAmount"
            }
            val roundedRepayment = FinancialMathUtils.roundFiat(repaymentAmount)
            require(roundedRepayment > 0.0) { "Repayment amount must be positive: $repaymentAmount" }

            val debt = debtLoanDao.getDebtLoanById(debtId) ?: return@runInTransactionWithResult 0L
            val description = if (debtType == DebtType.LENT_TO_OTHER) {
                "Repayment from ${debt.counterpartyName}"
            } else {
                "Repayment to ${debt.counterpartyName}"
            }

            val journal = JournalEntryEntity(
                timestamp = timestamp,
                description = description,
                sourceType = SourceType.MANUAL,
                linkedParentJournalId = linkedParentJournalId
            )

            // LENT repayment: Debit Bank (Receiving Cash), Credit Counterparty (Decreasing Receivable)
            // BORROWED repayment: Debit Counterparty (Decreasing Payable), Credit Bank (Paying Cash)
            val legs = if (debtType == DebtType.LENT_TO_OTHER) {
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankAccountId,
                        amount = roundedRepayment,
                        entryType = EntryType.DEBIT,
                        notes = notes
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = accountId,
                        amount = roundedRepayment,
                        entryType = EntryType.CREDIT,
                        notes = notes
                    )
                )
            } else {
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = accountId,
                        amount = roundedRepayment,
                        entryType = EntryType.DEBIT,
                        notes = notes
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankAccountId,
                        amount = roundedRepayment,
                        entryType = EntryType.CREDIT,
                        notes = notes
                    )
                )
            }

            val journalId = ledgerDao.insertBalancedTransaction(journal, legs)

            // Synchronize debt status using the same rule as FormalLoanEmiDelegate
            emiDelegate.syncDebtStatusesForAccounts(setOf(accountId))

            journalId
        }
    }

    /**
     * Record an institutional loan EMI repayment with split double-entry legs:
     * - Debit: Loan Liability Account (Principal reduction)
     * - Debit: Interest Expense Account (P&L finance cost)
     * - Credit: Bank Account (Total liquid cash outflow)
     */
    suspend fun recordLoanEmiRepayment(
        debtId: Long,
        loanAccountId: Long,
        principalAmount: Double,
        interestAmount: Double,
        interestExpenseAccountId: Long?,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        foreclosureCharges: Double = 0.0,
        foreclosureExpenseAccountId: Long? = null
    ): Long = emiDelegate.recordLoanEmiRepayment(
        debtId = debtId,
        loanAccountId = loanAccountId,
        principalAmount = principalAmount,
        interestAmount = interestAmount,
        interestExpenseAccountId = interestExpenseAccountId,
        bankAccountId = bankAccountId,
        notes = notes,
        timestamp = timestamp,
        foreclosureCharges = foreclosureCharges,
        foreclosureExpenseAccountId = foreclosureExpenseAccountId
    )

    suspend fun updateLoanEmiRepayment(
        journalId: Long,
        debtId: Long,
        loanAccountId: Long,
        principalAmount: Double,
        interestAmount: Double,
        interestExpenseAccountId: Long?,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        foreclosureCharges: Double = 0.0,
        foreclosureExpenseAccountId: Long? = null
    ): Long = emiDelegate.updateLoanEmiRepayment(
        journalId = journalId,
        debtId = debtId,
        loanAccountId = loanAccountId,
        principalAmount = principalAmount,
        interestAmount = interestAmount,
        interestExpenseAccountId = interestExpenseAccountId,
        bankAccountId = bankAccountId,
        notes = notes,
        timestamp = timestamp,
        foreclosureCharges = foreclosureCharges,
        foreclosureExpenseAccountId = foreclosureExpenseAccountId
    )

    suspend fun updateDebtStatus(debtId: Long, status: DebtStatus) = withContext(ioDispatcher) {
        debtLoanDao.updateDebtStatus(debtId, status)
    }

    suspend fun getDebtLoanById(id: Long): DebtLoanEntity? = withContext(ioDispatcher) {
        debtLoanDao.getDebtLoanById(id)
    }

    suspend fun getDebtLoanByAccountId(accountId: Long): DebtLoanEntity? =
        withContext(ioDispatcher) {
            debtLoanDao.getDebtLoanByAccountId(accountId)
        }

    suspend fun ensurePersonalDebtLoanForAccount(accountId: Long): DebtLoanEntity? =
        withContext(ioDispatcher) {
            runInTransactionWithResult {
                debtLoanDao.getDebtLoanByAccountId(accountId)
                    ?.let { return@runInTransactionWithResult it }
                val account =
                    accountDao.getAccountById(accountId) ?: return@runInTransactionWithResult null
                val debtType = when (account.subType) {
                    AccountSubType.RECEIVABLE -> DebtType.LENT_TO_OTHER
                    AccountSubType.PAYABLE -> DebtType.BORROWED_FROM_OTHER
                    else -> return@runInTransactionWithResult null
                }
                val cleanCounterparty = stripDebtAccountPrefix(account.name)
                val now = System.currentTimeMillis()
                val principal = kotlin.math.abs(debtLoanDao.getOutstandingBalance(accountId))
                    .takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                val initialStatus =
                    if (principal <= 0.005) DebtStatus.SETTLED else DebtStatus.ACTIVE
                val entity = DebtLoanEntity(
                    accountId = accountId,
                    counterpartyName = cleanCounterparty,
                    debtType = debtType,
                    principalAmount = principal,
                    interestRate = 0.0,
                    startDate = now,
                    status = initialStatus,
                    updatedAt = now
                )
                val newId = debtLoanDao.insertDebtLoan(entity)
                debtLoanDao.getDebtLoanById(newId) ?: entity.copy(id = newId)
            }
        }

    private fun stripDebtAccountPrefix(raw: String): String {
        val trimmed = raw.trim()
        val prefixes = listOf("lent:", "owe:", "receivable:", "payable:")
        val matched = prefixes.firstOrNull { trimmed.startsWith(it, ignoreCase = true) }
        val stripped = if (matched != null) trimmed.substring(matched.length).trim() else trimmed
        return stripped.ifEmpty { trimmed }
    }

    suspend fun getJournalWithLegsById(journalId: Long): JournalWithLegs? =
        withContext(ioDispatcher) {
            ledgerDao.getJournalWithLegsById(journalId)
        }

    suspend fun updatePersonalIouTransaction(
        journalId: Long,
        counterpartyName: String,
        action: PersonalIouAction,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        dueDate: Long? = null
    ): Long = amendmentDelegate.updatePersonalIouTransaction(
        journalId = journalId,
        counterpartyName = counterpartyName,
        action = action,
        amount = amount,
        bankAccountId = bankAccountId,
        notes = notes,
        timestamp = timestamp,
        dueDate = dueDate
    )

    suspend fun updateDebtLoanDetails(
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
        clearEmiAmount: Boolean = false
    ) = amendmentDelegate.updateDebtLoanDetails(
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

    /**
     * Writes off an unrecoverable LENT_TO_OTHER receivable as a Bad Debt Expense
     * without affecting bank/cash balances, and marks the debt as SETTLED.
     */
    suspend fun writeOffBadDebt(
        debtId: Long,
        amount: Double,
        notes: String = ""
    ): Long = personalDelegate.writeOffBadDebt(debtId, amount, notes)

    /**
     * Records recovery of a previously written-off bad debt as Income into the chosen Bank/Cash account.
     */
    suspend fun recoverBadDebt(
        debtId: Long,
        amount: Double,
        depositAccountId: Long,
        notes: String = ""
    ): Long = personalDelegate.recoverBadDebt(debtId, amount, depositAccountId, notes)

    /**
     * Records a loan top-up or additional disbursal into the selected Bank/Cash account.
     * Debits Bank (ASSET) and Credits Loan (LIABILITY), increasing the loan principal.
     */
    suspend fun recordLoanTopUp(
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = amendmentDelegate.recordLoanTopUp(
        debtId = debtId,
        amount = amount,
        bankAccountId = bankAccountId,
        notes = notes,
        timestamp = timestamp
    )

    suspend fun updateLoanTopUp(
        journalId: Long,
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = amendmentDelegate.updateLoanTopUp(
        journalId = journalId,
        debtId = debtId,
        amount = amount,
        bankAccountId = bankAccountId,
        notes = notes,
        timestamp = timestamp
    )

    /**
     * Records additional lending (Lend More) or additional borrowing (Borrow More)
     * against an existing personal IOU record.
     */
    suspend fun recordAdditionalPersonalPrincipal(
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        dueDate: Long? = null
    ): Long = personalDelegate.recordAdditionalPersonalPrincipal(
        debtId = debtId,
        amount = amount,
        bankAccountId = bankAccountId,
        notes = notes,
        timestamp = timestamp,
        dueDate = dueDate
    )

    enum class PersonalIouAction {
        LEND,
        RECEIVE,
        BORROW,
        PAY_BACK
    }

    /**
     * Records a personal IOU transaction for a single counterparty with automatic Dr/Cr net offsetting:
     * - Lending to someone you currently owe (Cr) settles/reduces your Payable first, then adds any excess to Receivable (Dr).
     * - Borrowing from someone who currently owes you (Dr) settles/reduces their Receivable first, then adds any excess to Payable (Cr).
     * - Receive / Pay Back records repayment against the corresponding Dr / Cr balance.
     */
    suspend fun recordPersonalIouWithNetting(
        counterpartyName: String,
        action: PersonalIouAction,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        dueDate: Long? = null,
        linkedParentJournalId: Long? = null
    ): Long = personalDelegate.recordPersonalIouWithNetting(
        counterpartyName = counterpartyName,
        action = action,
        amount = amount,
        bankAccountId = bankAccountId,
        notes = notes,
        timestamp = timestamp,
        dueDate = dueDate,
        linkedParentJournalId = linkedParentJournalId,
        onRecordRepayment = { debtId, accountId, debtType, repaymentAmount, bankId, txNotes, ts ->
            recordRepayment(
                debtId = debtId,
                accountId = accountId,
                debtType = debtType,
                repaymentAmount = repaymentAmount,
                bankAccountId = bankId,
                notes = txNotes,
                timestamp = ts,
                linkedParentJournalId = linkedParentJournalId
            )
        },
        onCreateNewPersonalDebt = { debtType, name, amt, bankId, startTs, dueTs, txNotes ->
            createLoanWithLedgerEntry(
                debtType = debtType,
                counterpartyName = name,
                amount = amt,
                bankAccountId = bankId,
                startDate = startTs,
                dueDate = dueTs,
                notes = txNotes,
                isOpeningBalance = false,
                linkedParentJournalId = linkedParentJournalId
            )
        }
    )

    /**
     * Resolves and provisions P2P debit legs for a single multi-leg split expense journal entry.
     * Supports auto-netting against an active Payable before adding to or creating a Receivable.
     * Must be called inside an active database transaction.
     */
    suspend fun resolveSplitExpenseDebitLegs(
        friendShares: List<Pair<String, Double>>,
        notes: String,
        timestamp: Long,
        excludedPayableOffsets: Map<Long, Double> = emptyMap()
    ): List<LedgerEntryEntity> {
        val legs = mutableListOf<LedgerEntryEntity>()
        val cleanNotes = notes.trim()
        val allDebts = debtLoanDao.getAllDebts()
        var cachedAccounts: List<AccountEntity>? = null

        for ((rawName, rawAmount) in friendShares) {
            if (!rawAmount.isFinite()) continue
            val roundedShare = FinancialMathUtils.roundFiat(rawAmount)
            if (roundedShare <= 0.005) continue
            val normalizedName = rawName.toStandardizedName()
            if (normalizedName.isBlank()) continue

            var remaining = roundedShare
            val matching = allDebts.filter {
                it.debtType != DebtType.FORMAL_LOAN &&
                        it.debtType != DebtType.CREDIT_CARD &&
                        it.counterpartyName.trim().equals(normalizedName, ignoreCase = true)
            }
            val borrowedRecord =
                matching.firstOrNull { it.debtType == DebtType.BORROWED_FROM_OTHER }
            val lentRecord = matching.firstOrNull { it.debtType == DebtType.LENT_TO_OTHER }

            if (borrowedRecord != null && borrowedRecord.status != DebtStatus.DEFAULTED) {
                val restoredOffset = excludedPayableOffsets[borrowedRecord.accountId] ?: 0.0
                val payableBalance = FinancialMathUtils.roundFiat(
                    debtLoanDao.getOutstandingBalance(borrowedRecord.accountId) + restoredOffset
                )
                if (payableBalance > 0.005) {
                    if (borrowedRecord.status == DebtStatus.SETTLED) {
                        debtLoanDao.updateDebtStatus(borrowedRecord.id, DebtStatus.ACTIVE)
                    }
                    val offset = FinancialMathUtils.roundFiat(minOf(remaining, payableBalance))
                    legs.add(
                        LedgerEntryEntity(
                            journalId = 0L,
                            accountId = borrowedRecord.accountId,
                            amount = offset,
                            entryType = EntryType.DEBIT,
                            notes = cleanNotes.ifBlank { "Split offset against Payable ($normalizedName)" }
                        )
                    )
                    remaining = FinancialMathUtils.roundFiat(remaining - offset)
                }
            }

            if (remaining > 0.005) {
                val targetAccountId = if (lentRecord != null) {
                    debtLoanDao.updateDebtLoan(
                        lentRecord.copy(
                            principalAmount = FinancialMathUtils.roundFiat(lentRecord.principalAmount + remaining),
                            status = DebtStatus.ACTIVE,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    lentRecord.accountId
                } else {
                    val accountName = "Lent: $normalizedName"
                    val allAccounts = cachedAccounts ?: accountDao.getAllAccounts().also {
                        cachedAccounts = it
                    }
                    val existingAccount = allAccounts.firstOrNull {
                        it.type == AccountType.ASSET && it.name.equals(
                            accountName,
                            ignoreCase = true
                        )
                    }
                    if (existingAccount != null && !existingAccount.isActive) {
                        throw IllegalArgumentException(
                            "Receivable account '$accountName' is archived. Restore it from Settings -> Archived Items."
                        )
                    }
                    val accId = existingAccount?.id ?: accountDao.insertAccount(
                        AccountEntity(
                            name = accountName,
                            type = AccountType.ASSET,
                            subType = AccountSubType.RECEIVABLE
                        )
                    ).also { cachedAccounts = null }
                    val existingDebt = debtLoanDao.getDebtLoanByAccountId(accId)
                    if (existingDebt != null) {
                        debtLoanDao.updateDebtLoan(
                            existingDebt.copy(
                                principalAmount = FinancialMathUtils.roundFiat(existingDebt.principalAmount + remaining),
                                status = DebtStatus.ACTIVE,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    } else {
                        debtLoanDao.insertDebtLoan(
                            DebtLoanEntity(
                                accountId = accId,
                                counterpartyName = normalizedName,
                                debtType = DebtType.LENT_TO_OTHER,
                                principalAmount = remaining,
                                startDate = timestamp,
                                status = DebtStatus.ACTIVE,
                                notes = cleanNotes
                            )
                        )
                    }
                    accId
                }
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = targetAccountId,
                        amount = remaining,
                        entryType = EntryType.DEBIT,
                        notes = cleanNotes.ifBlank { "Split: $normalizedName" }
                    )
                )
            }
        }
        return legs
    }

    /**
     * Adjusts DebtLoanEntity.principalAmount downward for old Receivable legs being replaced
     * during an in-place split expense edit. Must be called inside an active database transaction.
     */
    suspend fun revertSplitExpensePrincipalAdjustments(existingLegs: List<LedgerEntryEntity>) {
        for (leg in existingLegs) {
            if (leg.entryType != EntryType.DEBIT) continue
            val debt = debtLoanDao.getDebtLoanByAccountId(leg.accountId) ?: continue
            if (debt.debtType == DebtType.LENT_TO_OTHER) {
                val adjusted = FinancialMathUtils.roundFiat(
                    (debt.principalAmount - leg.amount).coerceAtLeast(0.0)
                )
                debtLoanDao.updateDebtLoan(
                    debt.copy(
                        principalAmount = adjusted,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    /**
     * Re-evaluates DebtStatus (ACTIVE vs SETTLED) for the supplied counterparty account IDs
     * based on live ledger balances. Leaves WRITTEN_OFF debts unchanged.
     */
    suspend fun syncDebtStatusesForAccounts(accountIds: Set<Long>) =
        emiDelegate.syncDebtStatusesForAccounts(accountIds)
}
