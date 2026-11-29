package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.core.data.portability.HoldingImportMode
import com.fidluc.moneymanager.core.data.portability.ParsedHoldingRow
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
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
 * Domain engine responsible for investment security trading execution, order book updates,
 * double-entry ledger settlement, and portfolio holdings ingestion.
 */
class SecurityTradeExecutionEngine(
    private val investmentDao: InvestmentDao,
    private val investmentTradeDao: InvestmentTradeDao? = null,
    private val ledgerDao: LedgerDao? = null,
    private val accountDao: AccountDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    suspend fun buySecurityFromBrokerageWallet(
        brokerageAccountId: Long,
        symbol: String,
        name: String,
        assetType: String = "EQUITY",
        intentTag: IntentTag = IntentTag.LONG_TERM,
        quantity: Double,
        buyPrice: Double,
        currentPrice: Double = buyPrice,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        currency: String = "INR",
        notes: String = "",
        isOpeningBalance: Boolean = false,
        purchaseDate: Long = System.currentTimeMillis(),
        interestRate: Double = 0.0,
        maturityDate: Long? = null,
        startDate: Long = purchaseDate,
        compoundingFrequency: String = "QUARTERLY",
        isCumulative: Boolean = true,
        faceValue: Double = 0.0,
        payoutBankAccountId: Long? = null
    ): Long = withContext(ioDispatcher) {
        val sym = symbol.trim().uppercase()
        val effectiveCurrentPrice = if (currentPrice > 0.0) currentPrice else buyPrice
        val existing =
            investmentDao.getPositionBySymbolAndAccount(sym, brokerageAccountId, intentTag)

        val positionId = if (existing != null) {
            val newQty = existing.quantity + quantity
            val newAvgBuyPrice = if (newQty > 0.0) {
                ((existing.quantity * existing.averageBuyPrice) + (quantity * buyPrice)) / newQty
            } else buyPrice
            val resolvedCurrPrice = if (currentPrice > 0.0) currentPrice else existing.currentPrice
            val newPnl = (resolvedCurrPrice - newAvgBuyPrice) * newQty
            investmentDao.updatePosition(
                existing.copy(
                    quantity = newQty,
                    averageBuyPrice = newAvgBuyPrice,
                    currentPrice = resolvedCurrPrice,
                    unrealizedPnl = newPnl,
                    updatedAt = purchaseDate,
                    interestRate = if (interestRate > 0.0) interestRate else existing.interestRate,
                    maturityDate = maturityDate ?: existing.maturityDate,
                    faceValue = if (faceValue > 0.0) faceValue else existing.faceValue,
                    payoutBankAccountId = payoutBankAccountId ?: existing.payoutBankAccountId
                )
            )
            existing.id
        } else {
            val unrealizedPnl =
                FinancialMathUtils.roundFiat((effectiveCurrentPrice - buyPrice) * quantity)
            investmentDao.insertPosition(
                InvestmentPositionEntity(
                    accountId = brokerageAccountId,
                    symbol = sym,
                    name = name.toStandardizedName(),
                    assetType = assetType,
                    intentTag = intentTag,
                    quantity = quantity,
                    averageBuyPrice = buyPrice,
                    currentPrice = effectiveCurrentPrice,
                    unrealizedPnl = unrealizedPnl,
                    currency = currency,
                    notes = notes,
                    interestRate = interestRate,
                    maturityDate = maturityDate,
                    startDate = startDate,
                    compoundingFrequency = compoundingFrequency,
                    isCumulative = isCumulative,
                    faceValue = faceValue,
                    payoutBankAccountId = payoutBankAccountId
                )
            )
        }

        // Post Double-Entry Journal Entry if not opening balance
        if (!isOpeningBalance && ledgerDao != null && accountDao != null) {
            val baseCost = FinancialMathUtils.roundFiat(quantity * buyPrice)
            val roundedFee = FinancialMathUtils.roundFiat(brokerageFee)
            val roundedTaxes = FinancialMathUtils.roundFiat(taxes)
            val totalCashOutflow =
                FinancialMathUtils.roundFiat(baseCost + roundedFee + roundedTaxes)
            val legs = mutableListOf<LedgerEntryEntity>()

            // 1. Credit Brokerage Cash Account
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = brokerageAccountId,
                    amount = totalCashOutflow,
                    entryType = EntryType.CREDIT,
                    notes = "Stock Buy Outflow ($sym)"
                )
            )

            // 2. Debit Investment Holding Account
            val holdingAccName = "Portfolio: $sym"
            val holdingAccId = SystemTradingAccounts.getOrCreateAccount(
                accountDao,
                holdingAccName,
                AccountType.ASSET,
                AccountSubType.SECURITY_HOLDING
            )

            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = holdingAccId,
                    amount = baseCost,
                    entryType = EntryType.DEBIT,
                    notes = "Cost Basis ($quantity @ $buyPrice)"
                )
            )

            // 3. Debit Brokerage Commission
            if (brokerageFee > 0.0) {
                val feeAccId = SystemTradingAccounts.getOrCreateAccount(
                    accountDao,
                    SystemTradingAccounts.BROKERAGE_COMMISSIONS,
                    AccountType.EXPENSE,
                    AccountSubType.EXPENSE_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeAccId,
                        amount = roundedFee,
                        entryType = EntryType.DEBIT,
                        notes = "Brokerage Fee"
                    )
                )
            }

            // 4. Debit STT / Taxes
            if (taxes > 0.0) {
                val taxAccId = SystemTradingAccounts.getOrCreateAccount(
                    accountDao,
                    SystemTradingAccounts.SECURITIES_TAXES,
                    AccountType.EXPENSE,
                    AccountSubType.EXPENSE_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = taxAccId,
                        amount = roundedTaxes,
                        entryType = EntryType.DEBIT,
                        notes = "STT & Regulatory Taxes"
                    )
                )
            }

            val journal = JournalEntryEntity(
                timestamp = purchaseDate,
                description = "Buy $quantity $sym @ $buyPrice",
                sourceType = SourceType.MANUAL
            )

            val journalId = ledgerDao.insertBalancedTransaction(journal, legs)

            // Record Trade in investment_trades so order book & history tracks this position
            investmentTradeDao?.insertTrade(
                InvestmentTradeEntity(
                    accountId = brokerageAccountId,
                    symbol = sym,
                    companyName = name.toStandardizedName(),
                    assetType = assetType,
                    intentTag = intentTag,
                    tradeType = TradeType.BUY,
                    tradeTimestamp = purchaseDate,
                    quantity = quantity,
                    entryPrice = buyPrice,
                    brokerageFee = brokerageFee,
                    stt = taxes,
                    stampDuty = 0.0,
                    exchangeTurnoverFee = 0.0,
                    gst = 0.0,
                    dpCharges = 0.0,
                    totalCharges = brokerageFee + taxes,
                    grossPnl = 0.0,
                    netPnl = 0.0,
                    tradeStatus = if (intentTag == IntentTag.TRADING) TradeStatus.OPEN else TradeStatus.CLOSED,
                    journalId = journalId,
                    notes = notes.ifBlank { "Position added to portfolio" }
                )
            )
        } else if (isOpeningBalance) {
            var openingJournalId: Long? = null
            if (ledgerDao != null && accountDao != null) {
                val baseCost = FinancialMathUtils.roundFiat(quantity * buyPrice)
                if (baseCost > 0.0) {
                    val holdingAccId = SystemTradingAccounts.getOrCreateAccount(
                        accountDao,
                        "Portfolio: $sym",
                        AccountType.ASSET,
                        AccountSubType.SECURITY_HOLDING
                    )
                    val equityAccId = SystemTradingAccounts.getOrCreateAccount(
                        accountDao,
                        "Opening Balances Equity",
                        AccountType.EQUITY,
                        AccountSubType.CAPITAL
                    )
                    val journal = JournalEntryEntity(
                        timestamp = purchaseDate,
                        description = "Opening Balance: $sym",
                        sourceType = SourceType.MANUAL
                    )
                    val legs = listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = holdingAccId,
                            amount = baseCost,
                            entryType = EntryType.DEBIT,
                            notes = "Opening balance holding ($quantity @ $buyPrice)"
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = equityAccId,
                            amount = baseCost,
                            entryType = EntryType.CREDIT,
                            notes = "Opening balance equity credit"
                        )
                    )
                    openingJournalId = ledgerDao.insertBalancedTransaction(journal, legs)
                }
            }
            investmentTradeDao?.insertTrade(
                InvestmentTradeEntity(
                    accountId = brokerageAccountId,
                    symbol = sym,
                    companyName = name.toStandardizedName(),
                    assetType = assetType,
                    intentTag = intentTag,
                    tradeType = TradeType.BUY,
                    tradeTimestamp = purchaseDate,
                    quantity = quantity,
                    entryPrice = buyPrice,
                    brokerageFee = 0.0,
                    stt = 0.0,
                    stampDuty = 0.0,
                    exchangeTurnoverFee = 0.0,
                    gst = 0.0,
                    dpCharges = 0.0,
                    totalCharges = 0.0,
                    grossPnl = 0.0,
                    netPnl = 0.0,
                    tradeStatus = if (intentTag == IntentTag.TRADING) TradeStatus.OPEN else TradeStatus.CLOSED,
                    journalId = openingJournalId,
                    notes = notes.ifBlank { "Opening balance holding" }
                )
            )
        }

        positionId
    }

    suspend fun sellSecurityToBrokerageWallet(
        positionId: Long,
        sharesToSell: Double,
        sellPrice: Double,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        destinationAccountId: Long,
        notes: String = "",
        saleDate: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        val pos = investmentDao.getPositionById(positionId)
            ?: throw IllegalArgumentException("Position not found: $positionId")
        require(sharesToSell > 0.0 && sharesToSell <= pos.quantity) {
            "Invalid shares to sell: $sharesToSell (Held: ${pos.quantity})"
        }

        val lDao =
            ledgerDao ?: throw IllegalStateException("LedgerDao required for selling security")
        val accDao =
            accountDao ?: throw IllegalStateException("AccountDao required for selling security")

        val roundedFee = FinancialMathUtils.roundFiat(brokerageFee)
        val roundedTaxes = FinancialMathUtils.roundFiat(taxes)
        val costBasisRelieved = FinancialMathUtils.roundFiat(sharesToSell * pos.averageBuyPrice)
        val grossProceeds = FinancialMathUtils.roundFiat(sharesToSell * sellPrice)
        val rawNetProceeds = FinancialMathUtils.roundFiat(grossProceeds - roundedFee - roundedTaxes)
        val realizedGainLoss = FinancialMathUtils.roundFiat(grossProceeds - costBasisRelieved)

        val legs = mutableListOf<LedgerEntryEntity>()

        // 1. Destination Cash Account (Net Proceeds Debit or Trade Deficit Credit)
        if (rawNetProceeds > 0.0001) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = destinationAccountId,
                    amount = rawNetProceeds,
                    entryType = EntryType.DEBIT,
                    notes = "Net Sale Proceeds"
                )
            )
        } else if (rawNetProceeds < -0.0001) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = destinationAccountId,
                    amount = kotlin.math.abs(rawNetProceeds),
                    entryType = EntryType.CREDIT,
                    notes = "Net Trade Deficit (Fees Exceed Proceeds)"
                )
            )
        }

        // 2. Debit Brokerage Commission
        if (roundedFee > 0.0) {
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
                    amount = roundedFee,
                    entryType = EntryType.DEBIT,
                    notes = "Brokerage Fee"
                )
            )
        }

        // 3. Debit STT / Taxes
        if (roundedTaxes > 0.0) {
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
                    amount = roundedTaxes,
                    entryType = EntryType.DEBIT,
                    notes = "STT & Regulatory Taxes"
                )
            )
        }

        // 4. Credit Portfolio Holdings Account
        val holdingAccName = "Portfolio: ${pos.symbol}"
        val holdingAccId = SystemTradingAccounts.getOrCreateAccount(
            accDao,
            holdingAccName,
            AccountType.ASSET,
            AccountSubType.SECURITY_HOLDING
        )

        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = holdingAccId,
                amount = costBasisRelieved,
                entryType = EntryType.CREDIT,
                notes = "Relieve Cost Basis ($sharesToSell shares)"
            )
        )

        // 5. Gain or Loss
        if (realizedGainLoss > 0.0001) {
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
                    amount = realizedGainLoss,
                    entryType = EntryType.CREDIT,
                    notes = "Realized Capital Gain"
                )
            )
        } else if (realizedGainLoss < -0.0001) {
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
                    amount = kotlin.math.abs(realizedGainLoss),
                    entryType = EntryType.DEBIT,
                    notes = "Realized Capital Loss"
                )
            )
        }

        val journal = JournalEntryEntity(
            timestamp = saleDate,
            description = "Sell $sharesToSell ${pos.symbol} @ $sellPrice",
            sourceType = SourceType.MANUAL
        )

        val journalId = lDao.insertBalancedTransaction(journal, legs)

        // Update or Delete Position
        val remainingQty = pos.quantity - sharesToSell
        if (remainingQty <= 0.000001) {
            investmentDao.deletePosition(pos)
        } else {
            val updatedPnl = (pos.currentPrice - pos.averageBuyPrice) * remainingQty
            investmentDao.updatePosition(
                pos.copy(
                    quantity = remainingQty,
                    unrealizedPnl = updatedPnl,
                    updatedAt = saleDate
                )
            )
        }

        journalId
    }

    suspend fun recordTradeWithDoubleEntry(
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        assetType: String = "EQUITY",
        intentTag: IntentTag = IntentTag.LONG_TERM,
        tradeType: TradeType,
        quantity: Double,
        price: Double,
        brokerageFee: Double = 0.0,
        stt: Double = 0.0,
        stampDuty: Double = 0.0,
        exchangeCharges: Double = 0.0,
        gst: Double = 0.0,
        dpCharges: Double = 0.0,
        tradeDate: Long = System.currentTimeMillis(),
        notes: String = "",
        sinkingFundAssetId: Long? = null
    ): Long = withContext(ioDispatcher) {
        val sym = symbol.trim().uppercase()
        val roundedFee = FinancialMathUtils.roundTo(brokerageFee, 2)
        val roundedStt = FinancialMathUtils.roundTo(stt, 2)
        val roundedStamp = FinancialMathUtils.roundTo(stampDuty, 2)
        val otherCharges = FinancialMathUtils.roundTo(exchangeCharges + gst + dpCharges, 2)
        val totalCharges = FinancialMathUtils.roundTo(
            roundedFee + roundedStt + roundedStamp + otherCharges,
            2
        )
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")

        if (tradeType == TradeType.BUY) {
            val baseCost = FinancialMathUtils.roundTo(quantity * price, 2)
            val totalCashOutflow = FinancialMathUtils.roundTo(baseCost + totalCharges, 2)

            val legs = mutableListOf<LedgerEntryEntity>()
            // 1. Credit Broker Cash Account
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = brokerAccountId,
                    amount = totalCashOutflow,
                    entryType = EntryType.CREDIT,
                    notes = "Buy $quantity $sym Outflow"
                )
            )

            // 2. Debit Portfolio Asset Account
            val holdingAccName = "Portfolio: $sym"
            val holdingAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                holdingAccName,
                AccountType.ASSET,
                AccountSubType.SECURITY_HOLDING
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = holdingAccId,
                    amount = baseCost,
                    entryType = EntryType.DEBIT,
                    notes = "Cost Basis ($quantity @ $price)"
                )
            )

            // 3. Debit Regulatory Charges
            if (roundedFee > 0.0) {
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
                        amount = roundedFee,
                        entryType = EntryType.DEBIT,
                        notes = "Brokerage Fee"
                    )
                )
            }
            if (roundedStt > 0.0) {
                val sttAccId = SystemTradingAccounts.getOrCreateAccount(
                    accDao,
                    SystemTradingAccounts.SECURITIES_TAXES,
                    AccountType.EXPENSE,
                    AccountSubType.EXPENSE_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = sttAccId,
                        amount = roundedStt,
                        entryType = EntryType.DEBIT,
                        notes = "STT"
                    )
                )
            }
            if (roundedStamp > 0.0) {
                val stampAccId = SystemTradingAccounts.getOrCreateAccount(
                    accDao,
                    SystemTradingAccounts.STAMP_DUTY,
                    AccountType.EXPENSE,
                    AccountSubType.EXPENSE_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = stampAccId,
                        amount = roundedStamp,
                        entryType = EntryType.DEBIT,
                        notes = "Stamp Duty"
                    )
                )
            }
            if (otherCharges > 0.0) {
                val feeAccId = SystemTradingAccounts.getOrCreateAccount(
                    accDao,
                    SystemTradingAccounts.EXCHANGE_REGULATORY_FEES,
                    AccountType.EXPENSE,
                    AccountSubType.EXPENSE_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeAccId,
                        amount = otherCharges,
                        entryType = EntryType.DEBIT,
                        notes = "Exchange & Regulatory Fees"
                    )
                )
            }

            val journal = JournalEntryEntity(
                timestamp = tradeDate,
                description = "Buy $quantity $sym @ $price",
                sourceType = SourceType.MANUAL
            )
            val journalId = lDao.insertBalancedTransaction(journal, legs)

            // Update or Create Position in investment_positions
            val existing =
                investmentDao.getPositionBySymbolAndAccount(sym, brokerAccountId, intentTag)
            if (existing != null) {
                val newQty = existing.quantity + quantity
                val newAvg = ((existing.quantity * existing.averageBuyPrice) + baseCost) / newQty
                investmentDao.updatePosition(
                    existing.copy(
                        quantity = newQty,
                        averageBuyPrice = newAvg,
                        updatedAt = tradeDate
                    )
                )
            } else {
                investmentDao.insertPosition(
                    InvestmentPositionEntity(
                        accountId = brokerAccountId,
                        symbol = sym,
                        name = companyName.toStandardizedName(),
                        assetType = assetType,
                        intentTag = intentTag,
                        quantity = quantity,
                        averageBuyPrice = price,
                        currentPrice = price,
                        unrealizedPnl = 0.0,
                        updatedAt = tradeDate,
                        sinkingFundAssetId = sinkingFundAssetId
                    )
                )
            }

            // Insert into investment_trades
            val tradeEntity = InvestmentTradeEntity(
                accountId = brokerAccountId,
                symbol = sym,
                companyName = companyName.toStandardizedName(),
                assetType = assetType,
                intentTag = intentTag,
                tradeType = TradeType.BUY,
                tradeTimestamp = tradeDate,
                quantity = quantity,
                entryPrice = price,
                brokerageFee = brokerageFee,
                stt = stt,
                stampDuty = stampDuty,
                exchangeTurnoverFee = exchangeCharges,
                gst = gst,
                dpCharges = dpCharges,
                totalCharges = totalCharges,
                tradeStatus = if (intentTag == IntentTag.TRADING) TradeStatus.OPEN else TradeStatus.CLOSED,
                journalId = journalId,
                notes = notes,
                sinkingFundAssetId = sinkingFundAssetId
            )
            tDao.insertTrade(tradeEntity)
        } else {
            // TradeType.SELL
            val existing =
                investmentDao.getPositionBySymbolAndAccount(sym, brokerAccountId, intentTag)
                    ?: throw IllegalArgumentException("No existing position found for $sym in this brokerage account to sell.")

            require(existing.quantity >= quantity) {
                "Cannot sell $quantity $sym: currently holding only ${existing.quantity}"
            }

            val grossProceeds = FinancialMathUtils.roundTo(quantity * price, 2)
            val costBasisRelieved =
                FinancialMathUtils.roundTo(quantity * existing.averageBuyPrice, 2)
            val grossPnl = FinancialMathUtils.roundTo(grossProceeds - costBasisRelieved, 2)
            val netPnl = FinancialMathUtils.roundTo(grossPnl - totalCharges, 2)
            val rawNetProceeds = FinancialMathUtils.roundTo(grossProceeds - totalCharges, 2)

            val legs = mutableListOf<LedgerEntryEntity>()

            // 1. Debit/Credit Broker Cash Account for Net Proceeds
            if (rawNetProceeds > 0.0001) {
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = brokerAccountId,
                        amount = rawNetProceeds,
                        entryType = EntryType.DEBIT,
                        notes = "Sell $quantity $sym Net Inflow"
                    )
                )
            } else if (rawNetProceeds < -0.0001) {
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = brokerAccountId,
                        amount = kotlin.math.abs(rawNetProceeds),
                        entryType = EntryType.CREDIT,
                        notes = "Sell $quantity $sym Charges Deficit"
                    )
                )
            }

            // 2. Debit Brokerage & Regulatory Charges
            if (roundedFee > 0.0) {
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
                        amount = roundedFee,
                        entryType = EntryType.DEBIT,
                        notes = "Brokerage Fee"
                    )
                )
            }
            if (roundedStt > 0.0) {
                val sttAccId = SystemTradingAccounts.getOrCreateAccount(
                    accDao,
                    SystemTradingAccounts.SECURITIES_TAXES,
                    AccountType.EXPENSE,
                    AccountSubType.EXPENSE_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = sttAccId,
                        amount = roundedStt,
                        entryType = EntryType.DEBIT,
                        notes = "STT"
                    )
                )
            }
            if (roundedStamp > 0.0) {
                val stampAccId = SystemTradingAccounts.getOrCreateAccount(
                    accDao,
                    SystemTradingAccounts.STAMP_DUTY,
                    AccountType.EXPENSE,
                    AccountSubType.EXPENSE_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = stampAccId,
                        amount = roundedStamp,
                        entryType = EntryType.DEBIT,
                        notes = "Stamp Duty"
                    )
                )
            }
            if (otherCharges > 0.0) {
                val feeAccId = SystemTradingAccounts.getOrCreateAccount(
                    accDao,
                    SystemTradingAccounts.EXCHANGE_REGULATORY_FEES,
                    AccountType.EXPENSE,
                    AccountSubType.EXPENSE_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeAccId,
                        amount = otherCharges,
                        entryType = EntryType.DEBIT,
                        notes = "Exchange & Regulatory Fees"
                    )
                )
            }

            // 3. Credit Portfolio Asset Account to relieve Cost Basis
            val holdingAccName = "Portfolio: $sym"
            val holdingAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                holdingAccName,
                AccountType.ASSET,
                AccountSubType.SECURITY_HOLDING
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = holdingAccId,
                    amount = costBasisRelieved,
                    entryType = EntryType.CREDIT,
                    notes = "Relieve Cost Basis ($quantity @ ${existing.averageBuyPrice})"
                )
            )

            // 4. Record Realized Capital Gain or Loss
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
                        notes = "Realized Capital Gain"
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
                        notes = "Realized Capital Loss"
                    )
                )
            }

            val journal = JournalEntryEntity(
                timestamp = tradeDate,
                description = "Sell $quantity $sym @ $price",
                sourceType = SourceType.MANUAL
            )
            val journalId = lDao.insertBalancedTransaction(journal, legs)

            // Update or Delete Position
            val remainingQty = existing.quantity - quantity
            if (remainingQty <= 0.000001) {
                investmentDao.deletePosition(existing)
            } else {
                investmentDao.updatePosition(
                    existing.copy(
                        quantity = remainingQty,
                        unrealizedPnl = (existing.currentPrice - existing.averageBuyPrice) * remainingQty,
                        updatedAt = tradeDate
                    )
                )
            }

            // Insert into investment_trades
            val tradeEntity = InvestmentTradeEntity(
                accountId = brokerAccountId,
                symbol = sym,
                companyName = companyName.toStandardizedName(),
                assetType = assetType,
                intentTag = intentTag,
                tradeType = TradeType.SELL,
                tradeTimestamp = tradeDate,
                quantity = quantity,
                entryPrice = existing.averageBuyPrice,
                exitPrice = price,
                exitTimestamp = tradeDate,
                brokerageFee = brokerageFee,
                stt = stt,
                stampDuty = stampDuty,
                exchangeTurnoverFee = exchangeCharges,
                gst = gst,
                dpCharges = dpCharges,
                totalCharges = totalCharges,
                grossPnl = grossPnl,
                netPnl = netPnl,
                tradeStatus = TradeStatus.CLOSED,
                journalId = journalId,
                notes = notes,
                sinkingFundAssetId = sinkingFundAssetId ?: existing.sinkingFundAssetId
            )
            tDao.insertTrade(tradeEntity)
        }
    }

    suspend fun importPortfolioHoldings(
        brokerageAccountId: Long,
        rows: List<ParsedHoldingRow>,
        mode: HoldingImportMode,
        intentTag: IntentTag = IntentTag.LONG_TERM,
        isOpeningBalance: Boolean = true
    ): InvestmentTradingEngine.PortfolioImportResult = withContext(ioDispatcher) {
        var inserted = 0
        var updated = 0
        var skipped = 0
        val now = System.currentTimeMillis()

        for (row in rows) {
            val sym = row.symbol.trim().uppercase()
            if (sym.isBlank() || row.quantity <= 0.0) {
                skipped++
                continue
            }

            val existing =
                investmentDao.getPositionBySymbolAndAccount(sym, brokerageAccountId, intentTag)
            if (existing != null) {
                when (mode) {
                    HoldingImportMode.INSERT_ONLY -> {
                        skipped++
                        continue
                    }

                    HoldingImportMode.UPDATE_ONLY, HoldingImportMode.UPSERT -> {
                        val resolvedPrice =
                            if (row.currentPrice > 0.0) row.currentPrice else existing.currentPrice
                        val newPnl =
                            FinancialMathUtils.roundFiat((resolvedPrice - row.buyPrice) * row.quantity)
                        investmentDao.updatePosition(
                            existing.copy(
                                name = row.companyName.toStandardizedName()
                                    .ifBlank { existing.name },
                                quantity = row.quantity,
                                averageBuyPrice = row.buyPrice,
                                currentPrice = resolvedPrice,
                                unrealizedPnl = newPnl,
                                updatedAt = now
                            )
                        )
                        updated++
                    }
                }
            } else {
                when (mode) {
                    HoldingImportMode.UPDATE_ONLY -> {
                        skipped++
                        continue
                    }

                    HoldingImportMode.INSERT_ONLY, HoldingImportMode.UPSERT -> {
                        buySecurityFromBrokerageWallet(
                            brokerageAccountId = brokerageAccountId,
                            symbol = sym,
                            name = row.companyName.ifBlank { sym },
                            assetType = row.assetType.ifBlank { "EQUITY" },
                            intentTag = intentTag,
                            quantity = row.quantity,
                            buyPrice = row.buyPrice,
                            currentPrice = row.currentPrice,
                            isOpeningBalance = isOpeningBalance,
                            purchaseDate = now
                        )
                        inserted++
                    }
                }
            }
        }

        InvestmentTradingEngine.PortfolioImportResult(
            insertedCount = inserted,
            updatedCount = updated,
            skippedCount = skipped
        )
    }
}
