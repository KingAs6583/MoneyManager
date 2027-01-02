package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.dao.SystemAccountResolver
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CorporateActionType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Domain processor handling corporate actions including dividends, stock splits,
 * and bonus share distributions with double-entry ledger integration.
 */
class CorporateActionProcessor(
    private val investmentDao: InvestmentDao,
    private val ledgerDao: LedgerDao? = null,
    private val accountDao: AccountDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    suspend fun recordCorporateAction(action: CorporateActionEntity): Long =
        withContext(ioDispatcher) {
            investmentDao.insertCorporateAction(action)
        }

    suspend fun recordDividendWithDoubleEntry(
        positionId: Long,
        destinationBankAccountId: Long,
        grossAmount: Double,
        taxWithheld: Double = 0.0,
        dividendDate: Long = System.currentTimeMillis(),
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        FinancialMathUtils.requireFinitePositive(grossAmount, "Gross dividend amount")
        require(taxWithheld.isFinite() && taxWithheld in 0.0..<grossAmount) {
            "TDS cannot exceed gross dividend amount"
        }

        val pos = investmentDao.getPositionById(positionId)
            ?: throw IllegalArgumentException("Position not found: $positionId")
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")

        val roundedGross = FinancialMathUtils.roundTo(grossAmount, 2)
        val roundedTax = FinancialMathUtils.roundTo(taxWithheld, 2)
        val netCash = FinancialMathUtils.roundTo(roundedGross - roundedTax, 2)

        val legs = mutableListOf<LedgerEntryEntity>()

        // 1. Debit Receiving Bank Account (Net Cash Proceeds)
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = destinationBankAccountId,
                amount = netCash,
                entryType = EntryType.DEBIT,
                notes = "Net Dividend received for ${pos.symbol}"
            )
        )

        // 2. Debit TDS / Tax Account (if tax was withheld)
        if (roundedTax > 0.0) {
            val taxAccId = SystemAccountResolver.getOrCreateTdsReceivableAccountId(accDao)
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = taxAccId,
                    amount = roundedTax,
                    entryType = EntryType.DEBIT,
                    notes = "TDS Withheld on Dividend (${pos.symbol})"
                )
            )
        }

        // 3. Credit Dividend Income Category
        val dividendIncomeAccId = SystemAccountResolver.getOrCreateAccount(
            accountDao = accDao,
            name = "Dividend Income",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = dividendIncomeAccId,
                amount = roundedGross,
                entryType = EntryType.CREDIT,
                notes = "Gross Dividend from ${pos.symbol}"
            )
        )

        val journal = JournalEntryEntity(
            timestamp = dividendDate,
            description = "Dividend: ${pos.symbol} (Gross $roundedGross ${pos.currency})",
            sourceType = SourceType.MANUAL
        )
        val journalId = lDao.insertBalancedTransaction(journal, legs)

        val action = CorporateActionEntity(
            positionId = positionId,
            actionType = CorporateActionType.DIVIDEND,
            timestamp = dividendDate,
            ratioNumerator = 1.0,
            ratioDenominator = 1.0,
            cashAmount = roundedGross,
            quantityDelta = 0.0,
            journalId = journalId,
            notes = notes
        )
        investmentDao.insertCorporateAction(action)
    }

    suspend fun recordDividendForSymbolWithDoubleEntry(
        symbol: String,
        brokerAccountId: Long?,
        destinationBankAccountId: Long,
        grossAmount: Double,
        taxWithheld: Double = 0.0,
        dividendDate: Long = System.currentTimeMillis(),
        notes: String = "",
        assetType: String? = null
    ): Long {
        val rawPositions = investmentDao.getPositionsBySymbol(symbol.trim().uppercase())
        val positions = if (!assetType.isNullOrBlank()) {
            rawPositions.filter { it.assetType.equals(assetType, ignoreCase = true) }
        } else {
            rawPositions
        }
        val targetPos = if (brokerAccountId != null) {
            positions.firstOrNull { it.accountId == brokerAccountId }
        } else {
            positions.firstOrNull()
        } ?: throw IllegalArgumentException("No investment position found for symbol $symbol")
        return recordDividendWithDoubleEntry(
            positionId = targetPos.id,
            destinationBankAccountId = destinationBankAccountId,
            grossAmount = grossAmount,
            taxWithheld = taxWithheld,
            dividendDate = dividendDate,
            notes = notes
        )
    }

    suspend fun recordStockSplit(
        symbol: String,
        brokerAccountId: Long? = null,
        ratioNumerator: Double,
        ratioDenominator: Double,
        splitDate: Long = System.currentTimeMillis(),
        notes: String = "",
        assetType: String? = null
    ): Long = withContext(ioDispatcher) {
        FinancialMathUtils.requireFinitePositive(ratioNumerator, "Split ratio numerator")
        FinancialMathUtils.requireFinitePositive(ratioDenominator, "Split ratio denominator")
        val multiplier = ratioNumerator / ratioDenominator
        val rawPositions = investmentDao.getPositionsBySymbol(symbol.trim().uppercase())
        val positions = if (!assetType.isNullOrBlank()) {
            rawPositions.filter { it.assetType.equals(assetType, ignoreCase = true) }
        } else {
            rawPositions
        }
        val targetPositions = if (brokerAccountId != null) {
            positions.filter { it.accountId == brokerAccountId }
        } else {
            positions
        }
        require(targetPositions.isNotEmpty()) { "No positions found for $symbol to split" }

        val updatedPositions = ArrayList<InvestmentPositionEntity>(targetPositions.size)
        val actions = ArrayList<CorporateActionEntity>(targetPositions.size)
        for (pos in targetPositions) {
            val newQty = FinancialMathUtils.roundTo(pos.quantity * multiplier, 4)
            val newAvgPrice = FinancialMathUtils.roundTo(pos.averageBuyPrice / multiplier, 4)
            val newCurrentPrice = FinancialMathUtils.roundTo(pos.currentPrice / multiplier, 4)
            val newPnl = FinancialMathUtils.roundTo((newCurrentPrice - newAvgPrice) * newQty, 2)
            val qtyDelta = newQty - pos.quantity

            updatedPositions.add(
                pos.copy(
                    quantity = newQty,
                    averageBuyPrice = newAvgPrice,
                    currentPrice = newCurrentPrice,
                    unrealizedPnl = newPnl,
                    updatedAt = splitDate
                )
            )
            actions.add(
                CorporateActionEntity(
                    positionId = pos.id,
                    actionType = CorporateActionType.STOCK_SPLIT,
                    timestamp = splitDate,
                    ratioNumerator = ratioNumerator,
                    ratioDenominator = ratioDenominator,
                    cashAmount = 0.0,
                    quantityDelta = qtyDelta,
                    journalId = null,
                    notes = notes.ifBlank {
                        "Stock Split ${formatRatioPart(ratioNumerator)}:${
                            formatRatioPart(
                                ratioDenominator
                            )
                        }"
                    }
                )
            )
        }
        investmentDao.applyPositionUpdatesAndActions(updatedPositions, actions)
    }

    suspend fun recordBonusShares(
        symbol: String,
        brokerAccountId: Long? = null,
        bonusRatioNumerator: Double,
        bonusRatioDenominator: Double,
        bonusDate: Long = System.currentTimeMillis(),
        notes: String = "",
        assetType: String? = null
    ): Long = withContext(ioDispatcher) {
        FinancialMathUtils.requireFinitePositive(bonusRatioNumerator, "Bonus ratio numerator")
        FinancialMathUtils.requireFinitePositive(bonusRatioDenominator, "Bonus ratio denominator")
        val bonusRatio = bonusRatioNumerator / bonusRatioDenominator
        val rawPositions = investmentDao.getPositionsBySymbol(symbol.trim().uppercase())
        val positions = if (!assetType.isNullOrBlank()) {
            rawPositions.filter { it.assetType.equals(assetType, ignoreCase = true) }
        } else {
            rawPositions
        }
        val targetPositions = if (brokerAccountId != null) {
            positions.filter { it.accountId == brokerAccountId }
        } else {
            positions
        }
        require(targetPositions.isNotEmpty()) { "No positions found for $symbol for bonus shares" }

        val updatedPositions = ArrayList<InvestmentPositionEntity>(targetPositions.size)
        val actions = ArrayList<CorporateActionEntity>(targetPositions.size)
        for (pos in targetPositions) {
            val bonusShares = FinancialMathUtils.roundTo(pos.quantity * bonusRatio, 4)
            val newTotalQty = pos.quantity + bonusShares
            val newAvgPrice = if (newTotalQty > 0.0) {
                FinancialMathUtils.roundTo((pos.quantity * pos.averageBuyPrice) / newTotalQty, 4)
            } else pos.averageBuyPrice
            val newPnl =
                FinancialMathUtils.roundTo((pos.currentPrice - newAvgPrice) * newTotalQty, 2)

            updatedPositions.add(
                pos.copy(
                    quantity = newTotalQty,
                    averageBuyPrice = newAvgPrice,
                    unrealizedPnl = newPnl,
                    updatedAt = bonusDate
                )
            )
            actions.add(
                CorporateActionEntity(
                    positionId = pos.id,
                    actionType = CorporateActionType.BONUS_SHARES,
                    timestamp = bonusDate,
                    ratioNumerator = bonusRatioNumerator,
                    ratioDenominator = bonusRatioDenominator,
                    cashAmount = 0.0,
                    quantityDelta = bonusShares,
                    journalId = null,
                    notes = notes.ifBlank {
                        "Bonus Shares ${formatRatioPart(bonusRatioNumerator)}:${
                            formatRatioPart(
                                bonusRatioDenominator
                            )
                        }"
                    }
                )
            )
        }
        investmentDao.applyPositionUpdatesAndActions(updatedPositions, actions)
    }

    private fun formatRatioPart(value: Double): String {
        if (value % 1.0 == 0.0) return value.toLong().toString()
        val rounded = FinancialMathUtils.roundTo(value, 4)
        return if (rounded == 0.0) {
            value.toString()
        } else {
            rounded.toString().trimEnd('0').trimEnd('.')
        }
    }
}

