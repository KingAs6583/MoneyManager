package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.dao.TransactionBookmarkDao
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.domain.debt.LoanAmortizationEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Repository managing 1-Tap entry bookmarks and recurring templates.
 * Enforces manual drag-to-reorder ordering and atomic double-entry execution.
 */
class TransactionBookmarkRepository(
    private val bookmarkDao: TransactionBookmarkDao,
    private val ledgerDao: LedgerDao,
    private val taxTemplateRepository: TaxTemplateRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val debtLoanRepository: DebtLoanRepository? = null,
    private val accountDao: AccountDao? = null
) {

    fun observeAllBookmarks(): Flow<List<TransactionBookmarkEntity>> =
        bookmarkDao.observeAllBookmarks().distinctUntilChanged()

    suspend fun getBookmarkById(id: Long): TransactionBookmarkEntity? = withContext(ioDispatcher) {
        bookmarkDao.getBookmarkById(id)
    }

    suspend fun createBookmark(bookmark: TransactionBookmarkEntity): Long =
        withContext(ioDispatcher) {
            bookmarkDao.insertBookmark(bookmark)
        }

    suspend fun updateBookmark(bookmark: TransactionBookmarkEntity) = withContext(ioDispatcher) {
        bookmarkDao.updateBookmark(bookmark.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteBookmark(id: Long) = withContext(ioDispatcher) {
        bookmarkDao.deleteBookmarkById(id)
    }

    /**
     * Executes 1-tap template booking, constructing balanced double-entry legs.
     */
    suspend fun bookTemplate(
        templateId: Long,
        customAmount: Double? = null,
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        val template = bookmarkDao.getBookmarkById(templateId)
            ?: throw IllegalArgumentException("Template $templateId not found")

        require(customAmount == null || customAmount.isFinite()) {
            "Transaction amount must be a finite number"
        }
        val effectiveAmount = FinancialMathUtils.roundFiat(customAmount ?: template.amount)
        require(effectiveAmount > 0.0) { "Transaction amount must be strictly greater than 0" }

        val linkedLoanId = template.debtLoanId
        if (linkedLoanId != null && debtLoanRepository != null) {
            if (template.hasTax || template.inheritTaxFromProfile) {
                throw IllegalArgumentException(
                    "Tax settings are not supported on loan-linked EMI templates. Disable tax before booking."
                )
            }
            val loan = debtLoanRepository.getDebtLoanById(linkedLoanId)
            if (loan != null) {
                val liveBalance =
                    debtLoanRepository.observeOutstandingBalance(loan.accountId).first()
                val (principalPart, interestPart) = LoanAmortizationEngine.calculateSmartSplit(
                    totalPayment = effectiveAmount,
                    outstandingBalance = liveBalance,
                    annualInterestRatePercent = loan.interestRate,
                    interestType = loan.interestType,
                    originalPrincipal = loan.principalAmount
                )
                val interestExpenseAccountId = if (interestPart > 0.0001 && accountDao != null) {
                    SystemCategoryProvisioner.ensureSystemCategory(
                        accountDao = accountDao,
                        parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
                        childName = "Interest Expense",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                } else null
                return@withContext debtLoanRepository.recordLoanEmiRepayment(
                    debtId = loan.id,
                    loanAccountId = loan.accountId,
                    principalAmount = principalPart,
                    interestAmount = interestPart,
                    interestExpenseAccountId = interestExpenseAccountId,
                    bankAccountId = template.fromAccountId,
                    notes = template.notes.ifBlank { template.title },
                    timestamp = timestamp
                )
            }
        }

        val activeProfile = if (template.inheritTaxFromProfile && taxTemplateRepository != null) {
            taxTemplateRepository.activeProfileFlow.first()
        } else null

        val effectiveTaxRate = if (template.inheritTaxFromProfile && activeProfile != null) {
            if (template.transactionType.equals("INCOME", ignoreCase = true)) {
                activeProfile.defaultWithholdingRate
            } else {
                activeProfile.defaultIndirectTaxRate
            }
        } else {
            template.taxRate
        }
        require(effectiveTaxRate.isFinite() && effectiveTaxRate >= 0.0) {
            "Tax rate must be a finite non-negative number"
        }

        val effectiveTaxMode = if (template.inheritTaxFromProfile && activeProfile != null) {
            activeProfile.defaultIndirectTaxMode
        } else {
            template.taxMode
        }

        val taxAccountId = template.taxAccountId
        val hasTax =
            (template.hasTax || template.inheritTaxFromProfile) && taxAccountId != null && effectiveTaxRate > 0.0
        val taxAccId = taxAccountId ?: 0L
        val isInclusive = effectiveTaxMode.equals("INCLUSIVE", ignoreCase = true)

        val (principalAmount, taxAmount, totalAmount) = if (hasTax) {
            if (template.transactionType.equals("INCOME", ignoreCase = true)) {
                // Withholding Tax (TDS / PAYE): Deducted from Gross Income
                val roundedGross = effectiveAmount
                val roundedTax =
                    FinancialMathUtils.roundFiat(roundedGross * (effectiveTaxRate / 100.0))
                val netDeposit = FinancialMathUtils.roundFiat(roundedGross - roundedTax)
                if (roundedTax > 0.0 && netDeposit <= 0.0) {
                    throw IllegalArgumentException(
                        "Withholding tax rate ($effectiveTaxRate%) cannot leave a zero or negative net deposit."
                    )
                }
                Triple(netDeposit, roundedTax, roundedGross)
            } else if (isInclusive) {
                val breakdown =
                    FinancialMathUtils.extractInclusiveGst(effectiveAmount, effectiveTaxRate)
                Triple(breakdown.baseAmount, breakdown.gstAmount, breakdown.totalAmount)
            } else {
                val breakdown =
                    FinancialMathUtils.calculateGstAddition(effectiveAmount, effectiveTaxRate)
                Triple(breakdown.baseAmount, breakdown.gstAmount, breakdown.totalAmount)
            }
        } else {
            Triple(effectiveAmount, 0.0, effectiveAmount)
        }

        val effectiveHasTax = hasTax && taxAmount > 0.0 && principalAmount > 0.0
        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = template.title,
            referenceNo = "",
            sourceType = SourceType.MANUAL,
            taxAmount = if (effectiveHasTax) taxAmount else 0.0
        )

        val legs = when (template.transactionType.uppercase()) {
            "INCOME" -> {
                if (effectiveHasTax) {
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.toAccountId, // Destination liquid account (Debit Net)
                            amount = principalAmount,
                            entryType = EntryType.DEBIT,
                            notes = template.notes
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = taxAccId, // Tax Account: Prepaid / Advance Tax / TDS Asset (Debit)
                            amount = taxAmount,
                            entryType = EntryType.DEBIT,
                            notes = "Tax (${effectiveTaxRate}%) - ${template.title}"
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.fromAccountId, // Source income category (Credit Gross)
                            amount = totalAmount,
                            entryType = EntryType.CREDIT,
                            envelopeId = template.envelopeId,
                            notes = template.notes
                        )
                    )
                } else {
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.toAccountId,
                            amount = effectiveAmount,
                            entryType = EntryType.DEBIT,
                            notes = template.notes
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.fromAccountId,
                            amount = effectiveAmount,
                            entryType = EntryType.CREDIT,
                            envelopeId = template.envelopeId,
                            notes = template.notes
                        )
                    )
                }
            }

            "TRANSFER" -> {
                if (effectiveHasTax) {
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.toAccountId, // Destination account (Debit)
                            amount = principalAmount,
                            entryType = EntryType.DEBIT,
                            notes = template.notes
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = taxAccId, // Tax fee / duty (Debit)
                            amount = taxAmount,
                            entryType = EntryType.DEBIT,
                            notes = "Transfer Tax (${effectiveTaxRate}%)"
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.fromAccountId, // Source account (Credit total)
                            amount = totalAmount,
                            entryType = EntryType.CREDIT,
                            notes = template.notes
                        )
                    )
                } else {
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.toAccountId,
                            amount = effectiveAmount,
                            entryType = EntryType.DEBIT,
                            notes = template.notes
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.fromAccountId,
                            amount = effectiveAmount,
                            entryType = EntryType.CREDIT,
                            notes = template.notes
                        )
                    )
                }
            }

            else -> { // "EXPENSE"
                if (effectiveHasTax) {
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.toAccountId, // Expense category account (Debit Net)
                            amount = principalAmount,
                            entryType = EntryType.DEBIT,
                            envelopeId = template.envelopeId,
                            notes = template.notes
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = taxAccId, // Tax Account: Input Tax / Tax Expense (Debit)
                            amount = taxAmount,
                            entryType = EntryType.DEBIT,
                            notes = "Tax (${effectiveTaxRate}%) - ${template.title}"
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.fromAccountId, // Source liquid account (Credit total)
                            amount = totalAmount,
                            entryType = EntryType.CREDIT,
                            notes = template.notes
                        )
                    )
                } else {
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.toAccountId,
                            amount = effectiveAmount,
                            entryType = EntryType.DEBIT,
                            envelopeId = template.envelopeId,
                            notes = template.notes
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = template.fromAccountId,
                            amount = effectiveAmount,
                            entryType = EntryType.CREDIT,
                            notes = template.notes
                        )
                    )
                }
            }
        }

        val txTypeUpper = template.transactionType.uppercase()
        val envelopeAllocations =
            if (template.envelopeId != null && (txTypeUpper == "INCOME" || txTypeUpper == "EXPENSE")) {
                listOf(
                    EnvelopeTransactionEntity(
                        envelopeId = template.envelopeId,
                        journalEntryId = 0,
                        amount = if (txTypeUpper == "INCOME") principalAmount else -totalAmount,
                        timestamp = timestamp,
                        notes = template.notes,
                        movementSource = if (txTypeUpper == "INCOME") {
                            EnvelopeTransactionEntity.SOURCE_INCOME_RULE
                        } else {
                            EnvelopeTransactionEntity.SOURCE_EXPENSE_LINK
                        }
                    )
                )
            } else {
                emptyList()
            }

        ledgerDao.insertBalancedTransaction(journal, legs, envelopeAllocations)
    }
}
