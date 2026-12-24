package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Domain engine handling fixed income settlements (FDs, Bonds) with balanced double-entry accounting.
 */
class FixedIncomeSettlementEngine(
    private val investmentDao: InvestmentDao,
    private val ledgerDao: LedgerDao? = null,
    private val accountDao: AccountDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    /**
     * Atomically liquidates/settles a Fixed Deposit or Bond into a designated checking/bank account.
     * Writes balanced double-entry ledger legs:
     * - Debit: Destination Bank (+settlementAmount)
     * - Credit: Investment Account (-principalCost)
     * - Credit: Interest Income Account (+realizedInterest) (if interest > 0)
     */
    suspend fun liquidateFixedIncomePosition(
        positionId: Long,
        destinationBankAccountId: Long,
        finalSettlementAmount: Double,
        settlementDate: Long = System.currentTimeMillis(),
        isEarlyBreak: Boolean = false,
        penaltyAmount: Double = 0.0
    ): Long = withContext(ioDispatcher) {
        val ledger = ledgerDao ?: throw IllegalStateException("LedgerDao required for liquidation")
        val accDao =
            accountDao ?: throw IllegalStateException("AccountDao required for liquidation")
        val pos = investmentDao.getPositionById(positionId)
            ?: throw IllegalArgumentException("Investment position $positionId not found")

        val principalCost = FinancialMathUtils.roundTo(pos.quantity * pos.averageBuyPrice, 2)
        val settlementProceeds = FinancialMathUtils.roundTo(finalSettlementAmount, 2)
        val explicitPenalty = if (isEarlyBreak) {
            FinancialMathUtils.roundTo(penaltyAmount.coerceAtLeast(0.0), 2)
        } else {
            0.0
        }
        val grossProceedsBeforePenalty =
            FinancialMathUtils.roundTo(settlementProceeds + explicitPenalty, 2)
        val realizedInterest = FinancialMathUtils.roundTo(
            (grossProceedsBeforePenalty - principalCost).coerceAtLeast(0.0), 2
        )
        val capitalLoss = FinancialMathUtils.roundTo(
            (principalCost - grossProceedsBeforePenalty).coerceAtLeast(0.0), 2
        )
        val penaltyLoss = FinancialMathUtils.roundTo(explicitPenalty + capitalLoss, 2)

        // 1. Resolve or create Investment Position's Asset Holding Account (Portfolio: SYMBOL)
        val holdingAccName = "Portfolio: ${pos.symbol}"
        val holdingAccId = accDao.getAccountByName(holdingAccName)?.id
            ?: accDao.insertAccount(
                AccountEntity(
                    name = holdingAccName,
                    type = AccountType.ASSET,
                    subType = AccountSubType.SECURITY_HOLDING,
                    currency = pos.currency,
                    createdAt = settlementDate,
                    updatedAt = settlementDate
                )
            )

        // 2. Resolve Interest Income or Early Penalty Expense accounts
        val entries = mutableListOf<LedgerEntryEntity>()

        // Leg 1: Debit Destination Bank (+settlementProceeds)
        entries.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = destinationBankAccountId,
                amount = settlementProceeds,
                entryType = EntryType.DEBIT,
                notes = "Maturity proceeds for ${pos.symbol}"
            )
        )

        // Leg 2: Relieve Principal Cost Basis by Crediting Holding Asset Account (-principalCost)
        entries.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = holdingAccId,
                amount = principalCost,
                entryType = EntryType.CREDIT,
                notes = "Relieve cost basis for ${pos.symbol}"
            )
        )

        // Leg 3A: Interest Earned (Credit Income)
        if (realizedInterest > 0.0001) {
            val interestIncomeAccId = accDao.getAccountByName("Interest Income")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Interest Income",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY,
                        currency = pos.currency,
                        createdAt = settlementDate,
                        updatedAt = settlementDate
                    )
                )
            entries.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = interestIncomeAccId,
                    amount = realizedInterest,
                    entryType = EntryType.CREDIT,
                    notes = "Interest income earned on ${pos.symbol}"
                )
            )
        }

        // Leg 3B: Premature Withdrawal Penalty / Loss (Debit Expense)
        if (penaltyLoss > 0.0001) {
            val penaltyAccId =
                accDao.getAccountByName("Early Withdrawal Penalty & Investment Loss")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Early Withdrawal Penalty & Investment Loss",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY,
                            currency = pos.currency,
                            createdAt = settlementDate,
                            updatedAt = settlementDate
                        )
                    )
            entries.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = penaltyAccId,
                    amount = penaltyLoss,
                    entryType = EntryType.DEBIT,
                    notes = "Early withdrawal penalty/loss on ${pos.symbol}"
                )
            )
        }

        // 3. Post Balanced Transaction
        val description = if (isEarlyBreak) {
            "Early Break Settlement: ${pos.name} (${pos.symbol})"
        } else {
            "Maturity Settlement: ${pos.name} (${pos.symbol})"
        }
        val journal = JournalEntryEntity(
            timestamp = settlementDate,
            description = description,
            referenceNo = "FD-SETTLE-${pos.id}",
            sourceType = SourceType.MANUAL,
            isVoided = false
        )
        val journalId = ledger.insertBalancedTransaction(journal, entries)

        // 4. Remove or zero out the position
        investmentDao.deletePosition(pos)

        journalId
    }
}

