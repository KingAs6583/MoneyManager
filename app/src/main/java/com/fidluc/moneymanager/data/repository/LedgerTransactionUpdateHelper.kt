package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toSentenceCase
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.dao.SystemAccountResolver
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType

/**
 * Helper encapsulating atomic in-place double-entry transaction updates (expense, income, transfer).
 */
internal class LedgerTransactionUpdateHelper(
    private val ledgerDao: LedgerDao,
    private val accountDao: AccountDao?
) {

    suspend fun buildExpenseLegs(
        journalId: Long,
        amount: Double,
        grossTotal: Double,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        sanitizedNotes: String,
        taxAmount: Double,
        frictionalCost: Double,
        taxAccountId: Long?
    ): List<LedgerEntryEntity> {
        if (taxAccountId != null && taxAmount > 0.0) {
            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            val roundedTax = FinancialMathUtils.roundFiat(taxAmount)
            val roundedFee = FinancialMathUtils.roundFiat(frictionalCost)
            val list = mutableListOf(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = categoryAccountId,
                    envelopeId = envelopeId,
                    amount = roundedAmount,
                    entryType = EntryType.DEBIT,
                    notes = sanitizedNotes
                ),
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = taxAccountId,
                    amount = roundedTax,
                    entryType = EntryType.DEBIT,
                    notes = "Tax split"
                )
            )
            if (roundedFee > 0.0 && accountDao != null) {
                val feeAccountId =
                    SystemAccountResolver.getOrCreateBankingChargesAccountId(accountDao)
                list.add(
                    LedgerEntryEntity(
                        journalId = journalId,
                        accountId = feeAccountId,
                        amount = roundedFee,
                        entryType = EntryType.DEBIT,
                        notes = "Transaction / Banking Sunk Fee"
                    )
                )
            }
            val totalDebits = FinancialMathUtils.roundFiat(list.sumOf { it.amount })
            list.add(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = fromAccountId,
                    amount = totalDebits,
                    entryType = EntryType.CREDIT,
                    notes = sanitizedNotes
                )
            )
            return list
        }
        return listOf(
            LedgerEntryEntity(
                journalId = journalId,
                accountId = categoryAccountId,
                envelopeId = envelopeId,
                amount = grossTotal,
                entryType = EntryType.DEBIT,
                notes = sanitizedNotes
            ),
            LedgerEntryEntity(
                journalId = journalId,
                accountId = fromAccountId,
                amount = grossTotal,
                entryType = EntryType.CREDIT,
                notes = sanitizedNotes
            )
        )
    }

    suspend fun updateExpense(
        journalId: Long,
        amount: Double,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        referenceNo: String,
        linkedAssetId: Long?,
        taxAmount: Double,
        frictionalCost: Double,
        taxAccountId: Long?,
        timestamp: Long
    ): Long {
        require(amount.isFinite() && amount > 0.0) { "Expense amount must be positive: $amount" }
        require(taxAmount.isFinite() && taxAmount >= 0.0) { "Tax amount must be non-negative: $taxAmount" }
        require(frictionalCost.isFinite() && frictionalCost >= 0.0) { "Frictional cost must be non-negative: $frictionalCost" }
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        val roundedTax = FinancialMathUtils.roundFiat(taxAmount)
        val roundedFriction = FinancialMathUtils.roundFiat(frictionalCost)
        val grossTotal = FinancialMathUtils.roundFiat(roundedAmount + roundedTax + roundedFriction)
        val sanitizedDesc = description.toSentenceCase().ifBlank { "Expense" }
        val sanitizedNotes = notes.trim()
        val sanitizedRefNo = referenceNo.trim()

        val existingJournal = ledgerDao.getJournalEntryById(journalId)
        val journal = existingJournal?.copy(
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            linkedAssetId = linkedAssetId,
            taxAmount = roundedTax,
            frictionalCost = roundedFriction,
            splitGrossTaxAmount = null,
            splitGrossFrictionAmount = null
        ) ?: JournalEntryEntity(
            id = journalId,
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            sourceType = SourceType.MANUAL,
            isVoided = false,
            linkedAssetId = linkedAssetId,
            taxAmount = roundedTax,
            frictionalCost = roundedFriction,
            splitGrossTaxAmount = null,
            splitGrossFrictionAmount = null
        )

        val legs = buildExpenseLegs(
            journalId = journalId,
            amount = roundedAmount,
            grossTotal = grossTotal,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            sanitizedNotes = sanitizedNotes,
            taxAmount = roundedTax,
            frictionalCost = roundedFriction,
            taxAccountId = taxAccountId
        )

        val envelopeAllocations = if (envelopeId != null) {
            listOf(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    journalEntryId = journalId,
                    amount = -grossTotal,
                    timestamp = timestamp,
                    notes = sanitizedDesc
                )
            )
        } else {
            emptyList()
        }

        ledgerDao.updateBalancedTransaction(journalId, journal, legs, envelopeAllocations)
        return journalId
    }

    suspend fun updateIncome(
        journalId: Long,
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String,
        referenceNo: String,
        taxAmount: Double,
        taxAccountId: Long? = null,
        frictionalCost: Double,
        timestamp: Long
    ): Long {
        require(amount.isFinite() && amount > 0.0) { "Income amount must be positive: $amount" }
        require(taxAmount.isFinite() && taxAmount >= 0.0) { "Tax amount must be finite and non-negative: $taxAmount" }
        require(frictionalCost.isFinite() && frictionalCost >= 0.0) { "Frictional cost must be finite and non-negative: $frictionalCost" }
        val roundedGross = FinancialMathUtils.roundFiat(amount)
        val roundedTax = FinancialMathUtils.roundFiat(taxAmount)
        val roundedFriction = FinancialMathUtils.roundFiat(frictionalCost)
        val netDeposit = FinancialMathUtils.roundFiat(roundedGross - roundedTax - roundedFriction)
        require(netDeposit > 0.0) { "Net deposit after deductions must be positive: $netDeposit" }

        val sanitizedDesc = description.toSentenceCase().ifBlank { "Income" }
        val sanitizedNotes = notes.trim()
        val sanitizedRefNo = referenceNo.trim()

        val existingJournal = ledgerDao.getJournalEntryById(journalId)
        val journal = existingJournal?.copy(
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            taxAmount = roundedTax,
            frictionalCost = roundedFriction
        ) ?: JournalEntryEntity(
            id = journalId,
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            sourceType = SourceType.MANUAL,
            isVoided = false,
            taxAmount = roundedTax,
            frictionalCost = roundedFriction
        )

        val legs = mutableListOf<LedgerEntryEntity>()
        legs.add(
            LedgerEntryEntity(
                journalId = journalId,
                accountId = toAccountId,
                amount = netDeposit,
                entryType = EntryType.DEBIT,
                notes = sanitizedNotes
            )
        )

        if (roundedTax > 0.0 && accountDao != null) {
            val accDao = accountDao
            val resolvedTaxAccountId = taxAccountId
                ?: run {
                    val existingLegs = ledgerDao.getLedgerEntriesByJournalId(journalId)
                    val debitLegs = existingLegs.filter { it.entryType == EntryType.DEBIT }
                    val candidateLegs = debitLegs.filter { it.accountId != toAccountId }
                    // Identify the withholding leg by posting role (ASSET/RECEIVABLE account,
                    // excluding the original deposit bank/cash account) rather than free-text notes.
                    var matchedWithholdingAccountId: Long? = null
                    for (leg in candidateLegs) {
                        val acc = accDao.getAccountById(leg.accountId) ?: continue
                        if (acc.type == AccountType.ASSET && acc.subType == AccountSubType.RECEIVABLE) {
                            matchedWithholdingAccountId = acc.id
                            break
                        }
                    }
                    if (matchedWithholdingAccountId == null && existingJournal != null && existingJournal.taxAmount > 0.0) {
                        val nonDepositNonFee = candidateLegs.firstOrNull { leg ->
                            val acc = accDao.getAccountById(leg.accountId)
                            acc != null && acc.type == AccountType.ASSET &&
                                    acc.subType != AccountSubType.BANK &&
                                    acc.subType != AccountSubType.CASH
                        }
                        matchedWithholdingAccountId = nonDepositNonFee?.accountId
                    }
                    matchedWithholdingAccountId
                }
                ?: SystemAccountResolver.getOrCreateTdsReceivableAccountId(accDao)
            legs.add(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = resolvedTaxAccountId,
                    amount = roundedTax,
                    entryType = EntryType.DEBIT,
                    notes = "TDS / Advance Tax Withholding"
                )
            )
        }

        if (roundedFriction > 0.0 && accountDao != null) {
            val feeAccountId = SystemAccountResolver.getOrCreateBankingChargesAccountId(accountDao)
            legs.add(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = feeAccountId,
                    amount = roundedFriction,
                    entryType = EntryType.DEBIT,
                    notes = "Transaction / Banking Sunk Fee"
                )
            )
        }

        val totalDebited = legs.sumOf { it.amount }
        val grossCredit = FinancialMathUtils.roundFiat(totalDebited)
        legs.add(
            LedgerEntryEntity(
                journalId = journalId,
                accountId = categoryAccountId,
                amount = grossCredit,
                entryType = EntryType.CREDIT,
                notes = sanitizedNotes
            )
        )

        val existingAllocations = ledgerDao.getEnvelopeTransactionsByJournalId(journalId)
        ledgerDao.updateBalancedTransaction(journalId, journal, legs, existingAllocations)
        return journalId
    }

    suspend fun updateTransfer(
        journalId: Long,
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        timestamp: Long
    ): Long {
        require(amount.isFinite() && amount > 0.0) { "Transfer amount must be positive: $amount" }
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        require(roundedAmount > 0.0) { "Transfer amount must be at least 0.01: $amount" }
        require(fromAccountId != toAccountId) { "Source and destination accounts must be distinct." }

        val sanitizedDesc = description.toSentenceCase().ifBlank { "Self Transfer" }
        val sanitizedNotes = notes.trim()

        val existingJournal = ledgerDao.getJournalEntryById(journalId)
        val journal = existingJournal?.copy(
            timestamp = timestamp,
            description = sanitizedDesc
        ) ?: JournalEntryEntity(
            id = journalId,
            timestamp = timestamp,
            description = sanitizedDesc,
            sourceType = SourceType.MANUAL,
            isVoided = false
        )

        val legs = listOf(
            LedgerEntryEntity(
                journalId = journalId,
                accountId = toAccountId,
                envelopeId = envelopeId,
                amount = roundedAmount,
                entryType = EntryType.DEBIT,
                notes = sanitizedNotes
            ),
            LedgerEntryEntity(
                journalId = journalId,
                accountId = fromAccountId,
                envelopeId = envelopeId,
                amount = roundedAmount,
                entryType = EntryType.CREDIT,
                notes = sanitizedNotes
            )
        )

        val existingAllocations = ledgerDao.getEnvelopeTransactionsByJournalId(journalId)
        ledgerDao.updateBalancedTransaction(journalId, journal, legs, existingAllocations)
        return journalId
    }
}
