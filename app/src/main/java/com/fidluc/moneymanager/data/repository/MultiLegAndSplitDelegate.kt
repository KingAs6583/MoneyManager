package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toSentenceCase
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Handles multi-leg manual journals and split-expense + P2P persistence logic.
 * Extracted from [TransactionRepository] to keep the repository cohesive and maintainable.
 */
internal class MultiLegAndSplitDelegate(
    private val ledgerDao: LedgerDao,
    private val updateHelper: LedgerTransactionUpdateHelper,
    private val ioDispatcher: CoroutineDispatcher
) {

    suspend fun recordSplitExpense(
        myShare: Double,
        additionalDebitLegs: List<LedgerEntryEntity>,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long? = null,
        description: String,
        notes: String = "",
        referenceNo: String = "",
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis(),
        sourceType: SourceType = SourceType.MANUAL,
        grossTaxAmount: Double? = null,
        grossFrictionalCost: Double? = null
    ): Long = withContext(ioDispatcher) {
        val rounded = validateAndRoundSplit(
            myShare = myShare,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost,
            grossTaxAmount = grossTaxAmount,
            grossFrictionalCost = grossFrictionalCost
        )
        val sanitizedDesc = description.toSentenceCase().ifBlank { "Split Expense" }
        val sanitizedNotes = notes.trim()
        val sanitizedRefNo = referenceNo.trim().ifBlank { TransactionRepository.SPLIT_EXPENSE_REF }

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            sourceType = sourceType,
            linkedAssetId = linkedAssetId,
            taxAmount = rounded.tax,
            frictionalCost = rounded.friction,
            splitGrossTaxAmount = rounded.grossTax,
            splitGrossFrictionAmount = rounded.grossFriction
        )

        val baseLegs = updateHelper.buildExpenseLegs(
            journalId = 0L,
            amount = rounded.myShare,
            grossTotal = rounded.myGrossTotal,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            sanitizedNotes = sanitizedNotes,
            taxAmount = rounded.tax,
            frictionalCost = rounded.friction,
            taxAccountId = taxAccountId
        )

        val allDebits = baseLegs.filter { it.entryType == EntryType.DEBIT } + additionalDebitLegs
        val totalCredit = FinancialMathUtils.roundFiat(allDebits.sumOf { it.amount })
        val creditLeg = LedgerEntryEntity(
            journalId = 0L,
            accountId = fromAccountId,
            amount = totalCredit,
            entryType = EntryType.CREDIT,
            notes = sanitizedNotes
        )

        val envelopeAllocations = if (envelopeId != null) {
            listOf(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    amount = -rounded.myGrossTotal,
                    timestamp = timestamp,
                    notes = sanitizedDesc,
                    movementSource = EnvelopeTransactionEntity.SOURCE_EXPENSE_LINK
                )
            )
        } else {
            emptyList()
        }

        ledgerDao.insertBalancedTransaction(journal, allDebits + creditLeg, envelopeAllocations)
    }

    suspend fun updateSplitExpense(
        journalId: Long,
        myShare: Double,
        additionalDebitLegs: List<LedgerEntryEntity>,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long? = null,
        description: String,
        notes: String = "",
        referenceNo: String = "",
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis(),
        grossTaxAmount: Double? = null,
        grossFrictionalCost: Double? = null
    ): Long = withContext(ioDispatcher) {
        val rounded = validateAndRoundSplit(
            myShare = myShare,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost,
            grossTaxAmount = grossTaxAmount,
            grossFrictionalCost = grossFrictionalCost
        )
        val sanitizedDesc = description.toSentenceCase().ifBlank { "Split Expense" }
        val sanitizedNotes = notes.trim()
        val sanitizedRefNo = referenceNo.trim().ifBlank { TransactionRepository.SPLIT_EXPENSE_REF }

        val existingJournal = ledgerDao.getJournalEntryById(journalId)
            ?: throw IllegalArgumentException("Transaction $journalId not found")
        require(!existingJournal.isVoided && existingJournal.reversalOfId == null) {
            "Voided or reversal transactions cannot be edited."
        }
        val journal = existingJournal.copy(
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            linkedAssetId = linkedAssetId,
            taxAmount = rounded.tax,
            frictionalCost = rounded.friction,
            splitGrossTaxAmount = rounded.grossTax,
            splitGrossFrictionAmount = rounded.grossFriction
        )

        val baseLegs = updateHelper.buildExpenseLegs(
            journalId = journalId,
            amount = rounded.myShare,
            grossTotal = rounded.myGrossTotal,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            sanitizedNotes = sanitizedNotes,
            taxAmount = rounded.tax,
            frictionalCost = rounded.friction,
            taxAccountId = taxAccountId
        )

        val normalizedExtra = additionalDebitLegs.map { it.copy(journalId = journalId) }
        val allDebits = baseLegs.filter { it.entryType == EntryType.DEBIT } + normalizedExtra
        val totalCredit = FinancialMathUtils.roundFiat(allDebits.sumOf { it.amount })
        val creditLeg = LedgerEntryEntity(
            journalId = journalId,
            accountId = fromAccountId,
            amount = totalCredit,
            entryType = EntryType.CREDIT,
            notes = sanitizedNotes
        )

        val envelopeAllocations = if (envelopeId != null) {
            listOf(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    journalEntryId = journalId,
                    amount = -rounded.myGrossTotal,
                    timestamp = timestamp,
                    notes = sanitizedDesc,
                    movementSource = EnvelopeTransactionEntity.SOURCE_EXPENSE_LINK
                )
            )
        } else {
            emptyList()
        }

        ledgerDao.updateBalancedTransaction(
            journalId,
            journal,
            allDebits + creditLeg,
            envelopeAllocations
        )
        journalId
    }

    suspend fun recordMultiLegJournal(
        description: String,
        timestamp: Long = System.currentTimeMillis(),
        legs: List<MultiLegInput>,
        referenceNo: String = TransactionRepository.MULTI_LEG_JOURNAL_REF
    ): Long = withContext(ioDispatcher) {
        val (cleanDescription, validatedLegs) = validateAndBuildMultiLegEntries(description, legs)
        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = cleanDescription,
            referenceNo = referenceNo.ifBlank { TransactionRepository.MULTI_LEG_JOURNAL_REF },
            sourceType = SourceType.MANUAL
        )
        ledgerDao.insertBalancedTransaction(journal = journal, legs = validatedLegs)
    }

    suspend fun updateMultiLegJournal(
        journalId: Long,
        description: String,
        timestamp: Long,
        legs: List<MultiLegInput>,
        referenceNo: String? = null
    ) = withContext(ioDispatcher) {
        val (cleanDescription, validatedLegs) = validateAndBuildMultiLegEntries(description, legs)
        val existingWithLegs = ledgerDao.getJournalWithLegsById(journalId)
            ?: throw IllegalArgumentException("Transaction $journalId not found")
        val existing = existingWithLegs.journal
        require(!existing.isVoided && existing.reversalOfId == null) {
            "Voided or reversal transactions cannot be edited."
        }
        require(existing.linkedAssetId == null) {
            "Capitalized asset journals cannot be edited in the multi-leg editor."
        }
        require(
            existingWithLegs.legs.none { it.envelopeId != null } &&
                    ledgerDao.getEnvelopeTransactionsByJournalId(journalId).isEmpty()
        ) {
            "Envelope-linked journals cannot be edited in the multi-leg editor."
        }
        require(ledgerDao.findTradeLinkedJournalIds(listOf(journalId)).isEmpty()) {
            "Investment trade journals cannot be edited in the multi-leg editor."
        }
        require(ledgerDao.findDepreciationLinkedJournalIds(listOf(journalId)).isEmpty()) {
            "Depreciation journals cannot be edited in the multi-leg editor."
        }
        val journal = existing.copy(
            timestamp = timestamp,
            description = cleanDescription,
            referenceNo = referenceNo ?: existing.referenceNo,
            updatedAt = System.currentTimeMillis()
        )
        ledgerDao.updateBalancedTransaction(
            journalId = journalId,
            journal = journal,
            legs = validatedLegs
        )
    }

    private data class RoundedSplitAmounts(
        val myShare: Double,
        val tax: Double,
        val friction: Double,
        val grossTax: Double,
        val grossFriction: Double,
        val myGrossTotal: Double
    )

    private fun validateAndRoundSplit(
        myShare: Double,
        taxAmount: Double,
        frictionalCost: Double,
        grossTaxAmount: Double?,
        grossFrictionalCost: Double?
    ): RoundedSplitAmounts {
        require(myShare.isFinite() && myShare > 0.0) { "Your share must be positive: $myShare" }
        require(taxAmount.isFinite() && taxAmount >= 0.0) { "Tax amount must be non-negative: $taxAmount" }
        require(frictionalCost.isFinite() && frictionalCost >= 0.0) { "Frictional cost must be non-negative: $frictionalCost" }
        if (grossTaxAmount != null) {
            require(grossTaxAmount.isFinite() && grossTaxAmount >= 0.0) { "Gross tax amount must be non-negative: $grossTaxAmount" }
        }
        if (grossFrictionalCost != null) {
            require(grossFrictionalCost.isFinite() && grossFrictionalCost >= 0.0) { "Gross frictional cost must be non-negative: $grossFrictionalCost" }
        }
        val roundedMyShare = FinancialMathUtils.roundFiat(myShare)
        val roundedTax = FinancialMathUtils.roundFiat(taxAmount)
        val roundedFriction = FinancialMathUtils.roundFiat(frictionalCost)
        val roundedGrossTax = FinancialMathUtils.roundFiat(grossTaxAmount ?: roundedTax)
        val roundedGrossFriction =
            FinancialMathUtils.roundFiat(grossFrictionalCost ?: roundedFriction)
        val myGrossTotal =
            FinancialMathUtils.roundFiat(roundedMyShare + roundedTax + roundedFriction)
        return RoundedSplitAmounts(
            myShare = roundedMyShare,
            tax = roundedTax,
            friction = roundedFriction,
            grossTax = roundedGrossTax,
            grossFriction = roundedGrossFriction,
            myGrossTotal = myGrossTotal
        )
    }

    private fun validateAndBuildMultiLegEntries(
        description: String,
        legs: List<MultiLegInput>
    ): Pair<String, List<LedgerEntryEntity>> {
        val cleanDescription = description.trim().ifBlank { "Journal Entry" }.toSentenceCase()
        require(legs.size >= 2) { "A journal entry requires at least 2 legs." }

        var totalDebits = 0.0
        var totalCredits = 0.0
        val entities = ArrayList<LedgerEntryEntity>(legs.size)
        for (leg in legs) {
            require(leg.accountId > 0L) { "Please select an account for every leg." }
            require(leg.amount.isFinite() && leg.amount > 0.0) {
                "Each leg amount must be greater than 0."
            }
            val roundedAmount = FinancialMathUtils.roundFiat(leg.amount)
            require(roundedAmount > 0.0) {
                "Each leg amount must be greater than 0."
            }
            when (leg.entryType) {
                EntryType.DEBIT -> totalDebits += roundedAmount
                EntryType.CREDIT -> totalCredits += roundedAmount
            }
            entities.add(
                LedgerEntryEntity(
                    journalId = 0L,
                    accountId = leg.accountId,
                    entryType = leg.entryType,
                    amount = roundedAmount,
                    notes = leg.notes.trim()
                )
            )
        }
        require(totalDebits > 0.0) { "Total debits must be greater than 0." }
        require(abs(totalDebits - totalCredits) < 0.005) {
            "Journal entry is unbalanced: Debits ($totalDebits) != Credits ($totalCredits)."
        }
        return cleanDescription to entities
    }
}
