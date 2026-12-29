package com.fidluc.moneymanager.core.automation

import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.EnvelopeDao
import com.fidluc.moneymanager.data.database.dao.RecurringTransactionDao
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.SystemCategoryProvisioner
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.domain.debt.LoanAmortizationEngine
import com.fidluc.moneymanager.domain.envelope.EnvelopeAllocationEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone

/**
 * High-performance, zero-background-drain startup catch-up engine.
 * Executes on Dispatchers.Default upon app launch.
 * Deterministically stacks up and processes:
 * 1. Missed month-boundary rollover sweeps for SWEEP_TO_POOL envelopes.
 * 2. Due recurring transactions and their attached income envelope allocation rules.
 */
class StartupCatchUpEngine(
    private val appConfigDataStore: AppConfigDataStore,
    private val envelopeDao: EnvelopeDao,
    private val accountDao: AccountDao,
    private val recurringTransactionDao: RecurringTransactionDao,
    private val transactionRepository: TransactionRepository,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val debtLoanRepository: DebtLoanRepository? = null
) {

    suspend fun catchUpIfNecessary() = withContext(defaultDispatcher) {
        val now = System.currentTimeMillis()
        val lastCatchUp = appConfigDataStore.lastCatchUpTimestampFlow.first()

        if (lastCatchUp == 0L) {
            // First run: establish initial timestamp baseline
            appConfigDataStore.setLastCatchUpTimestamp(now)
            return@withContext
        }

        if (lastCatchUp >= now) {
            return@withContext
        }

        // 1. Process Monthly Rollovers (Sweeps for SWEEP_TO_POOL envelopes)
        processMonthlyRollovers(lastCatchUp, now)

        // 2. Process Auto-Post Recurring Transactions & Allocation Rules
        processDueRecurringTransactions(now)

        // 3. Update checkpoint timestamp
        appConfigDataStore.setLastCatchUpTimestamp(now)
    }

    private suspend fun processMonthlyRollovers(fromTimestamp: Long, toTimestamp: Long) {
        val sweepEnvelopes = envelopeDao.getActiveEnvelopesSync()
            .filter { it.rolloverMode == RolloverMode.SWEEP_TO_POOL }

        if (sweepEnvelopes.isEmpty()) return

        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = fromTimestamp
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, 1)
        }

        // Iterate through all month boundaries crossed while the app was closed
        while (cal.timeInMillis <= toTimestamp) {
            val boundaryTimestamp = cal.timeInMillis

            for (envelope in sweepEnvelopes) {
                val historicalBalance = envelopeDao.getEnvelopeBalanceBeforeTimestamp(
                    envelopeId = envelope.id,
                    timestamp = boundaryTimestamp
                )

                if (historicalBalance > 0.0) {
                    envelopeDao.insertEnvelopeTransaction(
                        EnvelopeTransactionEntity(
                            envelopeId = envelope.id,
                            amount = -FinancialMathUtils.roundTo(historicalBalance, 2),
                            timestamp = boundaryTimestamp,
                            notes = "Monthly rollover sweep to pool"
                        )
                    )
                }
            }

            cal.add(Calendar.MONTH, 1)
        }
    }

    private suspend fun processDueRecurringTransactions(currentTimestamp: Long) {
        val dueTransactions = recurringTransactionDao.getDueAutoPostRecurringSync(currentTimestamp)
        if (dueTransactions.isEmpty()) return

        val allEnvelopes = envelopeDao.getActiveEnvelopesSync().associateBy { it.id }

        for (recurring in dueTransactions) {
            try {
                var nextDue = recurring.nextDueDate
                while (nextDue <= currentTimestamp) {
                    executeSingleRecurringTransaction(recurring, nextDue, allEnvelopes)
                    nextDue = calculateNextDueDate(nextDue, recurring.frequency, recurring.interval)
                }
                recurringTransactionDao.markExecuted(recurring.id, nextDue, currentTimestamp)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                AppLogger.w(
                    "StartupCatchUpEngine",
                    "Deactivating invalid recurring rule #${recurring.id}: ${e.message}"
                )
                recurringTransactionDao.setRecurringActive(recurring.id, isActive = false)
            } catch (e: IllegalStateException) {
                AppLogger.w(
                    "StartupCatchUpEngine",
                    "Deactivating invalid recurring rule #${recurring.id}: ${e.message}"
                )
                recurringTransactionDao.setRecurringActive(recurring.id, isActive = false)
            }
        }
    }

    /**
     * Manually confirms and posts a non-auto (reminder) recurring rule and advances its next due date.
     */
    suspend fun confirmAndPostRule(
        recurring: RecurringTransactionEntity,
        executionTimestamp: Long = System.currentTimeMillis()
    ) {
        val allEnvelopes = envelopeDao.getActiveEnvelopesSync().associateBy { it.id }
        executeSingleRecurringTransaction(recurring, executionTimestamp, allEnvelopes)
        val nextDue =
            calculateNextDueDate(recurring.nextDueDate, recurring.frequency, recurring.interval)
        recurringTransactionDao.markExecuted(recurring.id, nextDue, executionTimestamp)
    }

    /**
     * Skips the current due cycle of a recurring reminder without posting a ledger transaction.
     */
    suspend fun skipRuleCycle(recurring: RecurringTransactionEntity) {
        val nextDue =
            calculateNextDueDate(recurring.nextDueDate, recurring.frequency, recurring.interval)
        recurringTransactionDao.updateRecurring(recurring.copy(nextDueDate = nextDue))
    }

    private suspend fun executeSingleRecurringTransaction(
        recurring: RecurringTransactionEntity,
        executionTimestamp: Long,
        envelopeMap: Map<Long, EnvelopeEntity>
    ) {
        val fromAccount = accountDao.getAccountById(recurring.fromAccountId)
        val toAccount = accountDao.getAccountById(recurring.toAccountId)

        if (fromAccount == null || toAccount == null) return

        val linkedLoanId = recurring.debtLoanId
        if (linkedLoanId != null && debtLoanRepository != null) {
            if (recurring.frequency != RecurrenceFrequency.MONTHLY) {
                throw IllegalStateException(
                    "Loan-linked recurring rule '${recurring.title}' requires MONTHLY frequency for accurate amortization."
                )
            }
            val loan = debtLoanRepository.getDebtLoanById(linkedLoanId)
            if (loan != null) {
                val liveBalance =
                    debtLoanRepository.observeOutstandingBalance(loan.accountId).first()
                val (principalPart, interestPart) = LoanAmortizationEngine.calculateSmartSplit(
                    totalPayment = recurring.amount,
                    outstandingBalance = liveBalance,
                    annualInterestRatePercent = loan.interestRate,
                    interestType = loan.interestType,
                    originalPrincipal = loan.principalAmount
                )
                val interestExpenseAccountId = if (interestPart > 0.0001) {
                    SystemCategoryProvisioner.ensureSystemCategory(
                        accountDao = accountDao,
                        parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
                        childName = "Interest Expense",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                } else null
                debtLoanRepository.recordLoanEmiRepayment(
                    debtId = loan.id,
                    loanAccountId = loan.accountId,
                    principalAmount = principalPart,
                    interestAmount = interestPart,
                    interestExpenseAccountId = interestExpenseAccountId,
                    bankAccountId = fromAccount.id,
                    notes = recurring.notes.ifBlank { recurring.title },
                    timestamp = executionTimestamp
                )
                return
            }
        }

        when {
            // Income Transaction: fromAccount is INCOME category, toAccount is ASSET
            fromAccount.type == AccountType.INCOME && toAccount.type == AccountType.ASSET -> {
                val categoryRules = envelopeDao.getRulesForIncomeCategorySync(fromAccount.id)
                if (categoryRules.isNotEmpty()) {
                    val currentBalances = envelopeDao.getAllEnvelopeBalancesSync()
                        .associate { it.envelopeId to it.currentBalance }

                    val result = EnvelopeAllocationEngine.calculateAllocations(
                        incomeAmount = recurring.amount,
                        activeRules = categoryRules,
                        envelopeMap = envelopeMap,
                        currentBalances = currentBalances
                    )

                    val allocationPairs = mutableListOf<Pair<Long, Double>>()
                    val spilloverFlags = mutableListOf<Boolean>()
                    for (alloc in result.allocations) {
                        allocationPairs.add(Pair(alloc.envelopeId, alloc.allocatedAmount))
                        spilloverFlags.add(false)
                        if (alloc.spilloverEnvelopeId != null && alloc.spilloverAmount > 0.0) {
                            allocationPairs.add(
                                Pair(
                                    alloc.spilloverEnvelopeId,
                                    alloc.spilloverAmount
                                )
                            )
                            spilloverFlags.add(true)
                        }
                    }

                    transactionRepository.recordIncomeWithAllocations(
                        amount = recurring.amount,
                        toAccountId = toAccount.id,
                        categoryAccountId = fromAccount.id,
                        description = recurring.title,
                        allocations = allocationPairs,
                        notes = recurring.notes,
                        timestamp = executionTimestamp,
                        spilloverFlags = spilloverFlags
                    )
                } else {
                    transactionRepository.recordIncome(
                        amount = recurring.amount,
                        toAccountId = toAccount.id,
                        categoryAccountId = fromAccount.id,
                        description = recurring.title,
                        notes = recurring.notes,
                        timestamp = executionTimestamp
                    )
                }
            }

            // Expense Transaction: fromAccount is ASSET or CREDIT_CARD, toAccount is EXPENSE category
            (fromAccount.type == AccountType.ASSET || fromAccount.subType == AccountSubType.CREDIT_CARD) &&
                    toAccount.type == AccountType.EXPENSE -> {
                val targetEnvelopeId = recurring.envelopeId ?: toAccount.defaultEnvelopeId
                transactionRepository.recordExpense(
                    amount = recurring.amount,
                    fromAccountId = fromAccount.id,
                    categoryAccountId = toAccount.id,
                    envelopeId = targetEnvelopeId,
                    description = recurring.title,
                    notes = recurring.notes,
                    timestamp = executionTimestamp
                )
            }

            // Self Transfer: between two ASSET accounts
            else -> {
                transactionRepository.recordTransfer(
                    amount = recurring.amount,
                    fromAccountId = fromAccount.id,
                    toAccountId = toAccount.id,
                    description = recurring.title,
                    notes = recurring.notes,
                    timestamp = executionTimestamp
                )
            }
        }
    }

    private fun calculateNextDueDate(
        currentDueDate: Long,
        frequency: RecurrenceFrequency,
        interval: Int
    ): Long {
        val safeInterval = if (interval <= 0) 1 else interval
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            .apply { timeInMillis = currentDueDate }

        when (frequency) {
            RecurrenceFrequency.DAILY -> cal.add(Calendar.DAY_OF_YEAR, safeInterval)
            RecurrenceFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, safeInterval)
            RecurrenceFrequency.BI_WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 2 * safeInterval)
            RecurrenceFrequency.MONTHLY -> cal.add(Calendar.MONTH, safeInterval)
            RecurrenceFrequency.QUARTERLY -> cal.add(Calendar.MONTH, 3 * safeInterval)
            RecurrenceFrequency.YEARLY -> cal.add(Calendar.YEAR, safeInterval)
        }

        return cal.timeInMillis
    }
}
