package com.fidluc.moneymanager.feature.ledger

import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.domain.envelope.EnvelopeAllocationEngine
import com.fidluc.moneymanager.domain.envelope.IncomeAllocationResult
import kotlinx.coroutines.flow.first

internal class AddTransactionPersistenceDelegate(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val envelopeRepository: EnvelopeRepository,
    private val debtLoanRepository: DebtLoanRepository?
) {

    suspend fun saveExpense(
        amount: Double,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        linkedAssetId: Long?,
        taxAmount: Double,
        frictionalCost: Double,
        taxAccountId: Long?,
        timestamp: Long
    ) {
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
    }

    suspend fun saveSplitExpense(
        myShare: Double,
        friendShares: List<Pair<String, Double>>,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        linkedAssetId: Long?,
        taxAmount: Double,
        frictionalCost: Double,
        taxAccountId: Long?,
        timestamp: Long,
        grossTaxAmount: Double?,
        grossFrictionalCost: Double?
    ) {
        val debtRepo = debtLoanRepository
            ?: throw IllegalStateException("DebtLoanRepository is required to split expenses")
        val cleanDesc = description.ifBlank { "Split Expense" }
        val splitNote = buildSplitNote(cleanDesc, notes)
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
    }

    suspend fun updateSplitExpense(
        journalId: Long,
        myShare: Double,
        friendShares: List<Pair<String, Double>>,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        linkedAssetId: Long?,
        taxAmount: Double,
        frictionalCost: Double,
        taxAccountId: Long?,
        timestamp: Long,
        grossTaxAmount: Double?,
        grossFrictionalCost: Double?
    ) {
        val debtRepo = debtLoanRepository
            ?: throw IllegalStateException("DebtLoanRepository is required to split expenses")
        val cleanDesc = description.ifBlank { "Split Expense" }
        val splitNote = buildSplitNote(cleanDesc, notes)
        debtRepo.runInTransaction {
            val existing = transactionRepository.observeTransactionById(journalId).first()
            val oldDebitLegs = existing?.legs?.filter { it.entryType == EntryType.DEBIT }
                ?: emptyList()
            val oldAccountIds = oldDebitLegs.map { it.accountId }.toSet()

            if (existing != null && transactionRepository.isSplitExpenseJournal(existing.journal)) {
                debtRepo.revertSplitExpensePrincipalAdjustments(oldDebitLegs)
            }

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
    }

    /**
     * Returns whether envelope allocation rules applied for this income entry.
     */
    suspend fun saveIncome(
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String,
        taxAmount: Double,
        frictionalCost: Double,
        taxAccountId: Long?,
        timestamp: Long,
        cachedIncomeCategories: List<AccountEntity>
    ): Boolean {
        val startMs = System.currentTimeMillis()
        val incomeCategories = cachedIncomeCategories.ifEmpty {
            accountRepository.observeAccountsByType(AccountType.INCOME).first()
        }
        val selectedCategory = incomeCategories.firstOrNull { it.id == categoryAccountId }
        val directRules = envelopeRepository.getRulesForIncomeCategorySync(categoryAccountId)
        val categoryRules = directRules.ifEmpty {
            selectedCategory?.parentId?.let { parentId ->
                envelopeRepository.getRulesForIncomeCategorySync(parentId)
            } ?: emptyList()
        }
        val rulesMs = System.currentTimeMillis() - startMs

        val journalId = if (categoryRules.isNotEmpty()) {
            val activeEnvelopes =
                envelopeRepository.observeActiveEnvelopes().first().associateBy { it.id }
            val balances = envelopeRepository.observeEnvelopeBalances().first()
                .associate { it.envelopeId to it.currentBalance }

            val netDeposit = FinancialMathUtils.roundFiat(amount - taxAmount - frictionalCost)
            val result = EnvelopeAllocationEngine.calculateAllocations(
                incomeAmount = netDeposit.coerceAtLeast(0.0),
                activeRules = categoryRules,
                envelopeMap = activeEnvelopes,
                currentBalances = balances
            )

            val (allocationPairs, spilloverFlags) = flattenAllocations(result)
            transactionRepository.recordIncomeWithAllocations(
                amount = amount,
                toAccountId = toAccountId,
                categoryAccountId = categoryAccountId,
                description = description.ifBlank { "Income" },
                allocations = allocationPairs,
                notes = notes,
                taxAmount = taxAmount,
                frictionalCost = frictionalCost,
                taxAccountId = taxAccountId,
                timestamp = timestamp,
                spilloverFlags = spilloverFlags
            )
        } else {
            transactionRepository.recordIncome(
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
        }

        val totalMs = System.currentTimeMillis() - startMs
        AppLogger.d(
            "SaveTiming",
            "saveIncome total=${totalMs}ms rules=${rulesMs}ms journalId=$journalId"
        )
        return categoryRules.isNotEmpty()
    }

    suspend fun saveTransfer(
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        envelopeId: Long?,
        description: String,
        notes: String,
        timestamp: Long
    ) {
        transactionRepository.recordTransfer(
            amount = amount,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            envelopeId = envelopeId,
            description = description.trim(),
            notes = notes,
            timestamp = timestamp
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
        linkedAssetId: Long?,
        taxAmount: Double,
        frictionalCost: Double,
        taxAccountId: Long?,
        timestamp: Long
    ) {
        val debtRepo = debtLoanRepository
        if (debtRepo != null) {
            debtRepo.runInTransaction {
                val existing = transactionRepository.observeTransactionById(journalId).first()
                val oldDebitLegs = existing?.legs?.filter { it.entryType == EntryType.DEBIT }
                    ?: emptyList()
                val oldAccountIds = oldDebitLegs.map { it.accountId }.toSet()
                if (existing != null && transactionRepository.isSplitExpenseJournal(existing.journal)) {
                    debtRepo.revertSplitExpensePrincipalAdjustments(oldDebitLegs)
                }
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
    }

    /**
     * Returns whether envelope allocation rules applied for this updated income entry.
     */
    suspend fun updateIncome(
        journalId: Long,
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String,
        taxAmount: Double,
        taxAccountId: Long?,
        frictionalCost: Double,
        timestamp: Long,
        cachedIncomeCategories: List<AccountEntity>
    ): Boolean {
        val incomeCategories = cachedIncomeCategories.ifEmpty {
            accountRepository.observeAccountsByType(AccountType.INCOME).first()
        }
        var hasRules = false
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
            val selectedCategory = incomeCategories.firstOrNull { it.id == categoryAccountId }
            val directRules = envelopeRepository.getRulesForIncomeCategorySync(categoryAccountId)
            val categoryRules = directRules.ifEmpty {
                selectedCategory?.parentId?.let { parentId ->
                    envelopeRepository.getRulesForIncomeCategorySync(parentId)
                } ?: emptyList()
            }
            hasRules = categoryRules.isNotEmpty()
            val (allocationPairs, spilloverFlags) = if (categoryRules.isNotEmpty()) {
                val activeEnvelopes =
                    envelopeRepository.observeActiveEnvelopes().first().associateBy { it.id }
                val previousAllocations = envelopeRepository
                    .getEnvelopeTransactionsByJournalId(journalId)
                    .filter {
                        it.transferToEnvelopeId == null &&
                                it.amount > 0.0 &&
                                it.movementSource != EnvelopeTransactionEntity.SOURCE_BACKFILL
                    }
                    .groupBy { it.envelopeId }
                    .mapValues { (_, list) -> list.sumOf { it.amount } }
                val balances = envelopeRepository.observeEnvelopeBalances().first()
                    .associate { tuple ->
                        val prev = previousAllocations[tuple.envelopeId] ?: 0.0
                        tuple.envelopeId to (tuple.currentBalance - prev)
                    }
                val netDeposit = FinancialMathUtils.roundFiat(
                    (amount - taxAmount - frictionalCost).coerceAtLeast(0.0)
                )
                val result = EnvelopeAllocationEngine.calculateAllocations(
                    incomeAmount = netDeposit,
                    activeRules = categoryRules,
                    envelopeMap = activeEnvelopes,
                    currentBalances = balances
                )
                flattenAllocations(result)
            } else {
                emptyList<Pair<Long, Double>>() to emptyList<Boolean>()
            }
            envelopeRepository.replaceIncomeAllocationsForJournal(
                journalId = journalId,
                allocations = allocationPairs,
                timestamp = timestamp,
                spilloverFlags = spilloverFlags
            )
        }
        return hasRules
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
    ) {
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
    }

    private fun buildSplitNote(cleanDesc: String, notes: String): String = buildString {
        append("Split: ")
        append(cleanDesc)
        if (notes.isNotBlank()) {
            append(" - ")
            append(notes.trim())
        }
    }

    private fun flattenAllocations(
        result: IncomeAllocationResult
    ): Pair<List<Pair<Long, Double>>, List<Boolean>> {
        val pairs = mutableListOf<Pair<Long, Double>>()
        val flags = mutableListOf<Boolean>()
        for (alloc in result.allocations) {
            pairs.add(Pair(alloc.envelopeId, alloc.allocatedAmount))
            flags.add(false)
            if (alloc.spilloverEnvelopeId != null && alloc.spilloverAmount > 0.0) {
                pairs.add(Pair(alloc.spilloverEnvelopeId, alloc.spilloverAmount))
                flags.add(true)
            }
        }
        return pairs to flags
    }
}
