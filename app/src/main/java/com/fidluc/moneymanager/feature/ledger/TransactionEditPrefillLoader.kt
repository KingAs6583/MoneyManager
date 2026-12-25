package com.fidluc.moneymanager.feature.ledger

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.domain.envelope.EnvelopeAllocationEngine
import com.fidluc.moneymanager.feature.ledger.components.SplitMode
import com.fidluc.moneymanager.feature.ledger.components.SplitParticipantUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import java.util.Locale

/**
 * Pure read/mapping helper for [AddTransactionViewModel] handling transaction edit prefill
 * reconstruction (including split-tax metadata) and live income envelope allocation previews.
 */
internal class TransactionEditPrefillLoader(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val envelopeRepository: EnvelopeRepository
) {

    suspend fun computeIncomeAllocationPreview(
        amount: Double,
        taxAmount: Double,
        frictionalCost: Double,
        categoryAccountId: Long?,
        incomeCategories: List<AccountEntity>
    ): IncomeAllocationPreview? {
        if (categoryAccountId == null || amount <= 0.0) return null
        return try {
            val selectedCategory = incomeCategories.firstOrNull { it.id == categoryAccountId }
            val directRules = envelopeRepository.getRulesForIncomeCategorySync(categoryAccountId)
            val isInherited = directRules.isEmpty() && selectedCategory?.parentId != null
            val categoryRules = directRules.ifEmpty {
                selectedCategory?.parentId?.let { parentId ->
                    envelopeRepository.getRulesForIncomeCategorySync(parentId)
                } ?: emptyList()
            }
            if (categoryRules.isEmpty()) return null

            val netDeposit = FinancialMathUtils.roundFiat(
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
                    incomeCategories.firstOrNull { it.id == pid }?.name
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

                    val isSplitProvenance =
                        journal.referenceNo == TransactionRepository.SPLIT_EXPENSE_REF ||
                                journal.splitGrossTaxAmount != null ||
                                journal.splitGrossFrictionAmount != null

                    val p2pDebitLegs = debitLegs.filter { leg ->
                        leg != expenseDebitLeg &&
                                accountsById[leg.accountId]?.let { acc ->
                                    val isP2pSubType = acc.subType == AccountSubType.RECEIVABLE ||
                                            acc.subType == AccountSubType.PAYABLE
                                    val hasKnownPrefix = acc.name.startsWith("Lent: ") ||
                                            acc.name.startsWith("Owe: ") ||
                                            acc.name.startsWith("Receivable: ") ||
                                            acc.name.startsWith("Payable: ")
                                    isP2pSubType && (isSplitProvenance || hasKnownPrefix)
                                } == true
                    }
                    val hasSplitLegs = p2pDebitLegs.isNotEmpty()
                    val splitByName = linkedMapOf<String, Double>()
                    if (hasSplitLegs) {
                        for (leg in p2pDebitLegs) {
                            val accName = accountsById[leg.accountId]?.name ?: continue
                            val personName = accName
                                .removePrefix("Lent: ")
                                .removePrefix("Owe: ")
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
                            String.format(Locale.US, "%.2f", share)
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
}
