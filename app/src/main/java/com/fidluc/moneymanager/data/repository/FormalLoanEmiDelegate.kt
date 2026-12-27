package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.TransactionRunner
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.DebtLoanDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Handles formal loan EMI / prepayment / foreclosure journal persistence and status syncing.
 * Extracted from [DebtLoanRepository] to keep the repository modular and remove duplicated
 * leg-building logic between record and update flows.
 */
internal class FormalLoanEmiDelegate(
    private val debtLoanDao: DebtLoanDao,
    private val accountDao: AccountDao,
    private val ledgerDao: LedgerDao,
    private val ioDispatcher: CoroutineDispatcher,
    private val transactionRunner: TransactionRunner
) {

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
    ): Long = withContext(ioDispatcher) {
        transactionRunner.run {
            val (roundedPrincipal, roundedInterest, roundedCharges, totalPayment) =
                validateAndRoundAmounts(principalAmount, interestAmount, foreclosureCharges)

            val debt = debtLoanDao.getDebtLoanById(debtId) ?: return@run 0L
            val description = buildDescription(roundedCharges, debt.counterpartyName)

            val journal = JournalEntryEntity(
                timestamp = timestamp,
                description = description,
                sourceType = SourceType.MANUAL
            )

            val legs = buildEmiLegs(
                journalId = 0L,
                loanAccountId = loanAccountId,
                bankAccountId = bankAccountId,
                roundedPrincipal = roundedPrincipal,
                roundedInterest = roundedInterest,
                roundedCharges = roundedCharges,
                totalPayment = totalPayment,
                interestExpenseAccountId = interestExpenseAccountId,
                foreclosureExpenseAccountId = foreclosureExpenseAccountId,
                notes = notes
            )

            val journalId = ledgerDao.insertBalancedTransaction(journal, legs)
            syncDebtStatusesForAccounts(setOf(loanAccountId))
            journalId
        }
    }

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
    ): Long = withContext(ioDispatcher) {
        transactionRunner.run {
            val (roundedPrincipal, roundedInterest, roundedCharges, totalPayment) =
                validateAndRoundAmounts(principalAmount, interestAmount, foreclosureCharges)

            val debt = debtLoanDao.getDebtLoanById(debtId) ?: return@run 0L
            val existingWithLegs = ledgerDao.getJournalWithLegsById(journalId) ?: return@run 0L
            require(!existingWithLegs.journal.isVoided && existingWithLegs.journal.reversalOfId == null) {
                "Voided or reversal transactions cannot be edited."
            }
            val originalAccountIds = existingWithLegs.legs.map { it.accountId }.toSet()
            val updatedJournal = existingWithLegs.journal.copy(
                timestamp = timestamp,
                description = buildDescription(roundedCharges, debt.counterpartyName),
                updatedAt = System.currentTimeMillis()
            )

            val legs = buildEmiLegs(
                journalId = journalId,
                loanAccountId = loanAccountId,
                bankAccountId = bankAccountId,
                roundedPrincipal = roundedPrincipal,
                roundedInterest = roundedInterest,
                roundedCharges = roundedCharges,
                totalPayment = totalPayment,
                interestExpenseAccountId = interestExpenseAccountId,
                foreclosureExpenseAccountId = foreclosureExpenseAccountId,
                notes = notes
            )

            ledgerDao.updateBalancedTransaction(journalId, updatedJournal, legs)
            syncDebtStatusesForAccounts(originalAccountIds + loanAccountId)
            journalId
        }
    }

    suspend fun syncDebtStatusesForAccounts(accountIds: Set<Long>) {
        for (accountId in accountIds) {
            val debt = debtLoanDao.getDebtLoanByAccountId(accountId) ?: continue
            if (debt.status == DebtStatus.DEFAULTED) continue
            val liveBalance = FinancialMathUtils.roundFiat(
                debtLoanDao.getOutstandingBalance(accountId)
            )
            val targetStatus = if (abs(liveBalance) <= 0.005) {
                DebtStatus.SETTLED
            } else {
                DebtStatus.ACTIVE
            }
            if (debt.status != targetStatus) {
                debtLoanDao.updateDebtStatus(debt.id, targetStatus)
            }
        }
    }

    private data class RoundedEmiAmounts(
        val principal: Double,
        val interest: Double,
        val charges: Double,
        val total: Double
    )

    private fun validateAndRoundAmounts(
        principalAmount: Double,
        interestAmount: Double,
        foreclosureCharges: Double
    ): RoundedEmiAmounts {
        require(principalAmount.isFinite() && principalAmount >= 0.0) {
            "Principal amount must be finite and non-negative: $principalAmount"
        }
        require(interestAmount.isFinite() && interestAmount >= 0.0) {
            "Interest amount must be finite and non-negative: $interestAmount"
        }
        require(foreclosureCharges.isFinite() && foreclosureCharges >= 0.0) {
            "Foreclosure charges must be finite and non-negative: $foreclosureCharges"
        }
        val roundedPrincipal = FinancialMathUtils.roundFiat(principalAmount)
        val roundedInterest = FinancialMathUtils.roundFiat(interestAmount)
        val roundedCharges = FinancialMathUtils.roundFiat(foreclosureCharges)
        val totalPayment =
            FinancialMathUtils.roundFiat(roundedPrincipal + roundedInterest + roundedCharges)
        require(totalPayment > 0.0) { "Total payment must be positive: $totalPayment" }
        return RoundedEmiAmounts(roundedPrincipal, roundedInterest, roundedCharges, totalPayment)
    }

    private fun buildDescription(roundedCharges: Double, counterpartyName: String): String =
        if (roundedCharges > 0.0) {
            "Prepayment / Foreclosure to $counterpartyName"
        } else {
            "EMI Payment to $counterpartyName"
        }

    private suspend fun buildEmiLegs(
        journalId: Long,
        loanAccountId: Long,
        bankAccountId: Long,
        roundedPrincipal: Double,
        roundedInterest: Double,
        roundedCharges: Double,
        totalPayment: Double,
        interestExpenseAccountId: Long?,
        foreclosureExpenseAccountId: Long?,
        notes: String
    ): List<LedgerEntryEntity> {
        val legs = mutableListOf<LedgerEntryEntity>()
        var cachedAccounts: List<com.fidluc.moneymanager.data.database.entity.AccountEntity>? = null

        suspend fun accounts() = cachedAccounts ?: accountDao.getAllAccounts().also {
            cachedAccounts = it
        }

        // 1. Principal leg (reduces liability)
        if (roundedPrincipal > 0.0) {
            legs.add(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = loanAccountId,
                    amount = roundedPrincipal,
                    entryType = EntryType.DEBIT,
                    notes = if (notes.isNotBlank()) "$notes (Principal)" else "EMI Principal",
                    postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_PRINCIPAL
                )
            )
        }

        // 2. Interest Expense leg (P&L expense)
        if (roundedInterest > 0.0) {
            val resolvedExpenseId =
                if (interestExpenseAccountId != null && interestExpenseAccountId > 0L) {
                    interestExpenseAccountId
                } else {
                    val allAccounts = accounts()
                    val matched = allAccounts.firstOrNull {
                        it.type == AccountType.EXPENSE && (it.name.contains(
                            "Interest",
                            ignoreCase = true
                        ) || it.name.contains("Finance", ignoreCase = true))
                    }
                    if (matched != null) {
                        if (!matched.isActive) {
                            accountDao.updateAccount(
                                matched.copy(
                                    isActive = true,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                            cachedAccounts = null
                        }
                        matched.id
                    } else {
                        SystemCategoryProvisioner.ensureSystemCategory(
                            accountDao = accountDao,
                            parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
                            childName = "Interest Expense",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY,
                            existingAccounts = allAccounts
                        ).also { cachedAccounts = null }
                    }
                }
            legs.add(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = resolvedExpenseId,
                    amount = roundedInterest,
                    entryType = EntryType.DEBIT,
                    notes = if (notes.isNotBlank()) "$notes (Interest)" else "Loan Interest Expense",
                    postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_INTEREST
                )
            )
        }

        // 2b. Foreclosure / Prepayment Charges Expense leg (P&L expense)
        if (roundedCharges > 0.0) {
            val resolvedChargeExpenseId =
                if (foreclosureExpenseAccountId != null && foreclosureExpenseAccountId > 0L) {
                    foreclosureExpenseAccountId
                } else {
                    val allAccounts = accounts()
                    val matched = allAccounts.firstOrNull {
                        it.type == AccountType.EXPENSE && (
                                it.name.contains("Foreclosure", ignoreCase = true) ||
                                        it.name.contains("Prepayment", ignoreCase = true) ||
                                        it.name.contains("Bank Charges", ignoreCase = true) ||
                                        it.name.contains("Finance", ignoreCase = true)
                                )
                    }
                    if (matched != null) {
                        if (!matched.isActive) {
                            accountDao.updateAccount(
                                matched.copy(
                                    isActive = true,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                            cachedAccounts = null
                        }
                        matched.id
                    } else {
                        SystemCategoryProvisioner.ensureSystemCategory(
                            accountDao = accountDao,
                            parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
                            childName = "Loan Foreclosure Charges",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY,
                            existingAccounts = allAccounts
                        ).also { cachedAccounts = null }
                    }
                }
            legs.add(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = resolvedChargeExpenseId,
                    amount = roundedCharges,
                    entryType = EntryType.DEBIT,
                    notes = if (notes.isNotBlank()) "$notes (Foreclosure Charges)" else "Loan Foreclosure / Prepayment Charges",
                    postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_FORECLOSURE_CHARGE
                )
            )
        }

        // 3. Bank cash outflow leg
        legs.add(
            LedgerEntryEntity(
                journalId = journalId,
                accountId = bankAccountId,
                amount = totalPayment,
                entryType = EntryType.CREDIT,
                notes = notes
            )
        )
        return legs
    }
}
