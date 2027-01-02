package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Domain engine responsible for swing trade lifecycle execution:
 * opening swing trades, closing full or partial positions, recording completed roundtrips,
 * and reclassifying long-term holdings into swing trades.
 */
class SwingTradeLifecycleEngine(
    private val investmentDao: InvestmentDao,
    private val investmentTradeDao: InvestmentTradeDao? = null,
    private val ledgerDao: LedgerDao? = null,
    private val accountDao: AccountDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    suspend fun recordOpenSwingTradeWithDoubleEntry(
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        quantity: Double,
        entryPrice: Double,
        brokerageFee: Double = 0.0,
        stt: Double = 0.0,
        stampDuty: Double = 0.0,
        exchangeCharges: Double = 0.0,
        gst: Double = 0.0,
        tradeDate: Long = System.currentTimeMillis(),
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        FinancialMathUtils.requireFinitePositive(quantity, "Quantity")
        FinancialMathUtils.requireFinitePositive(entryPrice, "Entry price")
        FinancialMathUtils.requireFiniteNonNegative(brokerageFee, "Brokerage fee")
        FinancialMathUtils.requireFiniteNonNegative(stt, "STT")
        FinancialMathUtils.requireFiniteNonNegative(stampDuty, "Stamp duty")
        FinancialMathUtils.requireFiniteNonNegative(exchangeCharges, "Exchange charges")
        FinancialMathUtils.requireFiniteNonNegative(gst, "GST")
        val sym = symbol.trim().uppercase()
        val roundedBrokerage = FinancialMathUtils.roundTo(brokerageFee, 2)
        val otherTaxes = FinancialMathUtils.roundTo(stt + stampDuty + exchangeCharges + gst, 2)
        val totalCharges = FinancialMathUtils.roundTo(roundedBrokerage + otherTaxes, 2)
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")

        val baseCost = FinancialMathUtils.roundTo(quantity * entryPrice, 2)
        val totalOutflow = FinancialMathUtils.roundTo(baseCost + totalCharges, 2)

        val legs = mutableListOf<LedgerEntryEntity>()
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = brokerAccountId,
                amount = totalOutflow,
                entryType = EntryType.CREDIT,
                notes = "Swing Trade Open: $quantity $sym"
            )
        )
        val tradingHoldingAccName = "Trading Asset: $sym"
        val tradingHoldingAccId = SystemTradingAccounts.getOrCreateAccount(
            accDao,
            tradingHoldingAccName,
            AccountType.ASSET,
            AccountSubType.SECURITY_HOLDING
        )
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = tradingHoldingAccId,
                amount = baseCost,
                entryType = EntryType.DEBIT,
                notes = "Swing Basis ($quantity @ $entryPrice)"
            )
        )
        if (roundedBrokerage > 0.0) {
            val feeAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.BROKERAGE_COMMISSIONS,
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = roundedBrokerage,
                    entryType = EntryType.DEBIT,
                    notes = "Brokerage Fee"
                )
            )
        }
        if (otherTaxes > 0.0) {
            val taxAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.SECURITIES_TAXES,
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = taxAccId,
                    amount = otherTaxes,
                    entryType = EntryType.DEBIT,
                    notes = "Trading Taxes & STT"
                )
            )
        }

        val journal = JournalEntryEntity(
            timestamp = tradeDate,
            description = "Swing Buy $quantity $sym @ $entryPrice",
            sourceType = SourceType.MANUAL
        )
        val journalId = lDao.insertBalancedTransaction(journal, legs)

        tDao.insertTrade(
            InvestmentTradeEntity(
                accountId = brokerAccountId,
                symbol = sym,
                companyName = companyName,
                assetType = "EQUITY",
                intentTag = IntentTag.TRADING,
                tradeType = TradeType.SWING,
                tradeTimestamp = tradeDate,
                quantity = quantity,
                entryPrice = entryPrice,
                brokerageFee = brokerageFee,
                stt = stt,
                stampDuty = stampDuty,
                exchangeTurnoverFee = exchangeCharges,
                gst = gst,
                totalCharges = totalCharges,
                tradeStatus = TradeStatus.OPEN,
                journalId = journalId,
                notes = notes
            )
        )
    }

    suspend fun closeSwingTradeWithDoubleEntry(
        tradeId: Long,
        exitPrice: Double,
        exitTimestamp: Long = System.currentTimeMillis(),
        exitBrokerage: Double = 0.0,
        exitStt: Double = 0.0,
        exitOtherCharges: Double = 0.0,
        destinationAccountId: Long? = null,
        exitQuantity: Double? = null,
        exitExchangeCharges: Double = 0.0,
        exitGst: Double = 0.0,
        exitDpCharges: Double = 0.0
    ): Long = withContext(ioDispatcher) {
        FinancialMathUtils.requireFinitePositive(exitPrice, "Exit price")
        if (exitQuantity != null) {
            FinancialMathUtils.requireFinitePositive(exitQuantity, "Exit quantity")
        }
        FinancialMathUtils.requireFiniteNonNegative(exitBrokerage, "Exit brokerage")
        FinancialMathUtils.requireFiniteNonNegative(exitStt, "Exit STT")
        FinancialMathUtils.requireFiniteNonNegative(exitOtherCharges, "Exit other charges")
        FinancialMathUtils.requireFiniteNonNegative(exitExchangeCharges, "Exit exchange charges")
        FinancialMathUtils.requireFiniteNonNegative(exitGst, "Exit GST")
        FinancialMathUtils.requireFiniteNonNegative(exitDpCharges, "Exit DP charges")
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")
        val trade = tDao.getTradeById(tradeId)
            ?: throw IllegalArgumentException("Trade not found: $tradeId")
        if (trade.tradeStatus == TradeStatus.CLOSED) {
            throw IllegalStateException("Swing trade is already closed")
        }
        val entryDay =
            com.fidluc.moneymanager.core.utils.DateUtils.localMillisToUtcPickerMillis(trade.tradeTimestamp)
        val exitDay =
            com.fidluc.moneymanager.core.utils.DateUtils.localMillisToUtcPickerMillis(exitTimestamp)
        require(exitDay >= entryDay) { "Exit date cannot be earlier than entry date." }
        val effectiveExitTimestamp =
            if (exitDay == entryDay) maxOf(exitTimestamp, trade.tradeTimestamp) else exitTimestamp
        val qtyToClose = (exitQuantity ?: trade.quantity).coerceAtLeast(0.0)
        if (qtyToClose <= 0.0 || qtyToClose > trade.quantity + 1e-8) {
            throw IllegalArgumentException("Invalid exit quantity: $qtyToClose (open: ${trade.quantity})")
        }
        val isPartialExit = qtyToClose < trade.quantity - 1e-8
        val ratio = if (isPartialExit && trade.quantity > 0.0) qtyToClose / trade.quantity else 1.0

        val destAccountId = destinationAccountId ?: trade.accountId
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")

        val exitChargesTotal = FinancialMathUtils.roundTo(
            exitBrokerage + exitStt + exitOtherCharges + exitExchangeCharges + exitGst + exitDpCharges,
            2
        )
        val grossProceeds = FinancialMathUtils.roundTo(qtyToClose * exitPrice, 2)
        val rawNetProceeds = FinancialMathUtils.roundTo(grossProceeds - exitChargesTotal, 2)
        val costBasis = FinancialMathUtils.roundTo(qtyToClose * trade.entryPrice, 2)
        val grossPnl = FinancialMathUtils.roundTo(grossProceeds - costBasis, 2)

        val closedEntryBrokerage = FinancialMathUtils.roundTo(trade.brokerageFee * ratio, 2)
        val closedEntryStt = FinancialMathUtils.roundTo(trade.stt * ratio, 2)
        val closedEntryStamp = FinancialMathUtils.roundTo(trade.stampDuty * ratio, 2)
        val closedEntryExchange = FinancialMathUtils.roundTo(trade.exchangeTurnoverFee * ratio, 2)
        val closedEntryGst = FinancialMathUtils.roundTo(trade.gst * ratio, 2)
        val closedEntryDp = FinancialMathUtils.roundTo(trade.dpCharges * ratio, 2)
        val closedEntryTotalCharges = FinancialMathUtils.roundTo(trade.totalCharges * ratio, 2)

        val allCharges = FinancialMathUtils.roundTo(closedEntryTotalCharges + exitChargesTotal, 2)
        val netPnl = FinancialMathUtils.roundTo(grossPnl - allCharges, 2)

        val legs = mutableListOf<LedgerEntryEntity>()
        if (rawNetProceeds > 0.0) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = destAccountId,
                    amount = rawNetProceeds,
                    entryType = EntryType.DEBIT,
                    notes = "Close Swing Net Proceeds"
                )
            )
        } else if (rawNetProceeds < 0.0) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = destAccountId,
                    amount = kotlin.math.abs(rawNetProceeds),
                    entryType = EntryType.CREDIT,
                    notes = "Close Swing Charges Deficit"
                )
            )
        }
        if (exitChargesTotal > 0.0) {
            val feeAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.BROKERAGE_COMMISSIONS,
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = exitChargesTotal,
                    entryType = EntryType.DEBIT,
                    notes = "Exit Charges & Taxes"
                )
            )
        }
        val tradingHoldingAccName = "Trading Asset: ${trade.symbol}"
        val tradingHoldingAccId = SystemTradingAccounts.getOrCreateAccount(
            accDao,
            tradingHoldingAccName,
            AccountType.ASSET,
            AccountSubType.SECURITY_HOLDING
        )
        if (costBasis > 0.0) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = tradingHoldingAccId,
                    amount = costBasis,
                    entryType = EntryType.CREDIT,
                    notes = "Relieve Swing Cost Basis"
                )
            )
        }

        if (grossPnl > 0.0001) {
            val gainAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.REALIZED_CAPITAL_GAIN,
                AccountType.INCOME,
                AccountSubType.INCOME_CATEGORY
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = gainAccId,
                    amount = grossPnl,
                    entryType = EntryType.CREDIT,
                    notes = "Realized Swing Gain"
                )
            )
        } else if (grossPnl < -0.0001) {
            val lossAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.REALIZED_CAPITAL_LOSS,
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = lossAccId,
                    amount = kotlin.math.abs(grossPnl),
                    entryType = EntryType.DEBIT,
                    notes = "Realized Swing Loss"
                )
            )
        }

        val journalId = if (legs.isNotEmpty()) {
            val journal = JournalEntryEntity(
                timestamp = effectiveExitTimestamp,
                description = "Close Swing $qtyToClose ${trade.symbol} @ $exitPrice",
                sourceType = SourceType.MANUAL
            )
            lDao.insertBalancedTransaction(journal, legs)
        } else {
            null
        }

        if (isPartialExit) {
            val remainingQty = FinancialMathUtils.roundTo(trade.quantity - qtyToClose, 8)
            tDao.updateTrade(
                trade.copy(
                    quantity = remainingQty,
                    brokerageFee = FinancialMathUtils.roundTo(
                        trade.brokerageFee - closedEntryBrokerage,
                        2
                    ),
                    stt = FinancialMathUtils.roundTo(trade.stt - closedEntryStt, 2),
                    stampDuty = FinancialMathUtils.roundTo(trade.stampDuty - closedEntryStamp, 2),
                    exchangeTurnoverFee = FinancialMathUtils.roundTo(
                        trade.exchangeTurnoverFee - closedEntryExchange,
                        2
                    ),
                    gst = FinancialMathUtils.roundTo(trade.gst - closedEntryGst, 2),
                    dpCharges = FinancialMathUtils.roundTo(trade.dpCharges - closedEntryDp, 2),
                    totalCharges = FinancialMathUtils.roundTo(
                        trade.totalCharges - closedEntryTotalCharges,
                        2
                    )
                )
            )
            tDao.insertTrade(
                trade.copy(
                    id = 0,
                    quantity = qtyToClose,
                    exitPrice = exitPrice,
                    exitTimestamp = effectiveExitTimestamp,
                    brokerageFee = FinancialMathUtils.roundTo(
                        closedEntryBrokerage + exitBrokerage,
                        2
                    ),
                    stt = FinancialMathUtils.roundTo(closedEntryStt + exitStt, 2),
                    stampDuty = closedEntryStamp,
                    exchangeTurnoverFee = FinancialMathUtils.roundTo(
                        closedEntryExchange + exitExchangeCharges + exitOtherCharges,
                        2
                    ),
                    gst = FinancialMathUtils.roundTo(closedEntryGst + exitGst, 2),
                    dpCharges = FinancialMathUtils.roundTo(closedEntryDp + exitDpCharges, 2),
                    totalCharges = allCharges,
                    grossPnl = grossPnl,
                    netPnl = netPnl,
                    tradeStatus = TradeStatus.CLOSED,
                    journalId = journalId
                )
            )
        } else {
            tDao.updateTrade(
                trade.copy(
                    exitPrice = exitPrice,
                    exitTimestamp = effectiveExitTimestamp,
                    brokerageFee = FinancialMathUtils.roundTo(
                        trade.brokerageFee + exitBrokerage,
                        2
                    ),
                    stt = FinancialMathUtils.roundTo(trade.stt + exitStt, 2),
                    exchangeTurnoverFee = FinancialMathUtils.roundTo(
                        trade.exchangeTurnoverFee + exitExchangeCharges + exitOtherCharges,
                        2
                    ),
                    gst = FinancialMathUtils.roundTo(trade.gst + exitGst, 2),
                    dpCharges = FinancialMathUtils.roundTo(trade.dpCharges + exitDpCharges, 2),
                    totalCharges = allCharges,
                    grossPnl = grossPnl,
                    netPnl = netPnl,
                    tradeStatus = TradeStatus.CLOSED,
                    journalId = journalId
                )
            )
        }
        tradeId
    }

    suspend fun recordCompletedSwingTradeWithDoubleEntry(
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        quantity: Double,
        entryPrice: Double,
        exitPrice: Double,
        entryTimestamp: Long,
        exitTimestamp: Long = System.currentTimeMillis(),
        totalCharges: Double,
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        FinancialMathUtils.requireFinitePositive(quantity, "Quantity")
        FinancialMathUtils.requireFinitePositive(entryPrice, "Entry price")
        FinancialMathUtils.requireFinitePositive(exitPrice, "Exit price")
        FinancialMathUtils.requireFiniteNonNegative(totalCharges, "Total charges")
        val exitDayClose =
            com.fidluc.moneymanager.core.utils.DateUtils.localMillisToUtcPickerMillis(exitTimestamp)
        val entryDayClose =
            com.fidluc.moneymanager.core.utils.DateUtils.localMillisToUtcPickerMillis(entryTimestamp)
        require(exitDayClose >= entryDayClose) { "Exit date cannot be earlier than entry date." }
        val effectiveCompletedExitTs = if (exitDayClose == entryDayClose) maxOf(
            exitTimestamp,
            entryTimestamp
        ) else exitTimestamp
        val sym = symbol.trim().uppercase()
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")

        val costBasis = FinancialMathUtils.roundTo(quantity * entryPrice, 2)
        val grossProceeds = FinancialMathUtils.roundTo(quantity * exitPrice, 2)
        val grossPnl = FinancialMathUtils.roundTo(grossProceeds - costBasis, 2)
        val netPnl = FinancialMathUtils.roundTo(grossPnl - totalCharges, 2)
        val rawNetProceeds = FinancialMathUtils.roundTo(grossProceeds - totalCharges, 2)

        val tradingHoldingAccName = "Trading Asset: $sym"
        val tradingHoldingAccId = SystemTradingAccounts.getOrCreateAccount(
            accDao,
            tradingHoldingAccName,
            AccountType.ASSET,
            AccountSubType.SECURITY_HOLDING
        )

        // 1. Double-Entry Journal for Trade Entry (at entryTimestamp)
        val entryJournal = JournalEntryEntity(
            timestamp = entryTimestamp,
            description = "Swing Buy $quantity $sym @ $entryPrice",
            referenceNo = "SWING-ENTRY-$sym-$entryTimestamp",
            sourceType = SourceType.MANUAL
        )
        val entryLegs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = brokerAccountId,
                amount = costBasis,
                entryType = EntryType.CREDIT,
                notes = "Swing Entry Cash Outflow ($sym)"
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = tradingHoldingAccId,
                amount = costBasis,
                entryType = EntryType.DEBIT,
                notes = "Swing Position Cost Basis ($sym)"
            )
        )
        lDao.insertBalancedTransaction(entryJournal, entryLegs)

        // 2. Double-Entry Journal for Trade Exit & Realized P&L (at exitTimestamp)
        val exitLegs = mutableListOf<LedgerEntryEntity>()
        if (rawNetProceeds > 0.0) {
            exitLegs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = brokerAccountId,
                    amount = rawNetProceeds,
                    entryType = EntryType.DEBIT,
                    notes = "Swing Exit Net Proceeds ($sym)"
                )
            )
        } else if (rawNetProceeds < 0.0) {
            exitLegs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = brokerAccountId,
                    amount = kotlin.math.abs(rawNetProceeds),
                    entryType = EntryType.CREDIT,
                    notes = "Swing Charges Deficit ($sym)"
                )
            )
        }

        if (totalCharges > 0.0) {
            val feeAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.BROKERAGE_TRADE_CHARGES,
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            exitLegs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = totalCharges,
                    entryType = EntryType.DEBIT,
                    notes = "Swing Roundtrip Charges & Taxes ($sym)"
                )
            )
        }

        exitLegs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = tradingHoldingAccId,
                amount = costBasis,
                entryType = EntryType.CREDIT,
                notes = "Relieve Swing Cost Basis ($sym)"
            )
        )

        if (grossPnl > 0.0001) {
            val gainAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.REALIZED_CAPITAL_GAIN,
                AccountType.INCOME,
                AccountSubType.INCOME_CATEGORY
            )
            exitLegs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = gainAccId,
                    amount = grossPnl,
                    entryType = EntryType.CREDIT,
                    notes = "Realized Swing Gain ($sym)"
                )
            )
        } else if (grossPnl < -0.0001) {
            val lossAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.REALIZED_CAPITAL_LOSS,
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            exitLegs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = lossAccId,
                    amount = kotlin.math.abs(grossPnl),
                    entryType = EntryType.DEBIT,
                    notes = "Realized Swing Loss ($sym)"
                )
            )
        }

        val exitJournal = JournalEntryEntity(
            timestamp = effectiveCompletedExitTs,
            description = "Swing Exit $quantity $sym @ $exitPrice",
            referenceNo = "SWING-EXIT-$sym-$effectiveCompletedExitTs",
            sourceType = SourceType.MANUAL
        )
        val journalId = lDao.insertBalancedTransaction(exitJournal, exitLegs)

        val trade = InvestmentTradeEntity(
            accountId = brokerAccountId,
            symbol = sym,
            companyName = companyName,
            assetType = "EQUITY",
            intentTag = IntentTag.TRADING,
            tradeType = TradeType.SWING,
            tradeTimestamp = entryTimestamp,
            exitTimestamp = effectiveCompletedExitTs,
            quantity = quantity,
            entryPrice = entryPrice,
            exitPrice = exitPrice,
            totalCharges = totalCharges,
            grossPnl = grossPnl,
            netPnl = netPnl,
            tradeStatus = TradeStatus.CLOSED,
            journalId = journalId,
            notes = notes
        )
        tDao.insertTrade(trade)
    }

    suspend fun convertHoldingToSwingTrade(
        symbol: String,
        assetType: String? = null
    ): Int = withContext(ioDispatcher) {
        val sym = symbol.trim().uppercase()
        require(sym.isNotEmpty()) { "Symbol cannot be blank" }
        val normalizedType = assetType?.trim()?.takeIf { it.isNotEmpty() }
        val positions = investmentDao.getPositionsBySymbol(sym)
            .filter {
                it.intentTag == IntentTag.LONG_TERM &&
                        it.quantity > 0.0001 &&
                        (normalizedType == null || it.assetType.equals(
                            normalizedType,
                            ignoreCase = true
                        ))
            }
        if (positions.isEmpty()) {
            throw IllegalArgumentException("No active Long-Term holding found for $sym")
        }
        val tDao = investmentTradeDao
            ?: throw IllegalStateException("InvestmentTradeDao required for conversion")

        val now = System.currentTimeMillis()
        var convertedCount = 0

        for (pos in positions) {
            val costBasis = FinancialMathUtils.roundTo(pos.quantity * pos.averageBuyPrice, 2)
            var reclassJournalId: Long? = null
            if (costBasis > 0.0 && ledgerDao != null && accountDao != null) {
                val portfolioAccId = SystemTradingAccounts.getOrCreateAccount(
                    accountDao,
                    "Portfolio: $sym",
                    AccountType.ASSET,
                    AccountSubType.SECURITY_HOLDING
                )
                val tradingAccId = SystemTradingAccounts.getOrCreateAccount(
                    accountDao,
                    "Trading Asset: $sym",
                    AccountType.ASSET,
                    AccountSubType.SECURITY_HOLDING
                )
                val journal = JournalEntryEntity(
                    timestamp = now,
                    description = "Reclassify $sym Holding to Swing Trade",
                    sourceType = SourceType.MANUAL
                )
                val legs = listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = portfolioAccId,
                        amount = costBasis,
                        entryType = EntryType.CREDIT,
                        notes = "Relieve Portfolio cost basis (${pos.quantity} @ ${pos.averageBuyPrice})"
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = tradingAccId,
                        amount = costBasis,
                        entryType = EntryType.DEBIT,
                        notes = "Transfer cost basis to Trading Asset"
                    )
                )
                reclassJournalId = ledgerDao.insertBalancedTransaction(journal, legs)
            }

            tDao.insertTrade(
                InvestmentTradeEntity(
                    accountId = pos.accountId,
                    symbol = sym,
                    companyName = pos.name,
                    assetType = pos.assetType,
                    intentTag = IntentTag.TRADING,
                    tradeType = TradeType.SWING,
                    tradeTimestamp = pos.startDate,
                    quantity = pos.quantity,
                    entryPrice = pos.averageBuyPrice,
                    tradeStatus = TradeStatus.OPEN,
                    journalId = reclassJournalId,
                    notes = "Converted from Long-Term Holding"
                )
            )
            investmentDao.deletePosition(pos)
            convertedCount++
        }

        convertedCount
    }
}
