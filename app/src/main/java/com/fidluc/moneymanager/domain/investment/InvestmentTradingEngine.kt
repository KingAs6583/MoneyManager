package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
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
 * double-entry ledger settlement, and swing trade lifecycles.
 */
class InvestmentTradingEngine(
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
        val existing =
            investmentDao.getPositionBySymbolAndAccount(sym, brokerageAccountId, intentTag)

        val positionId = if (existing != null) {
            val newQty = existing.quantity + quantity
            val newAvgBuyPrice = if (newQty > 0.0) {
                ((existing.quantity * existing.averageBuyPrice) + (quantity * buyPrice)) / newQty
            } else buyPrice
            val newPnl = (existing.currentPrice - newAvgBuyPrice) * newQty
            investmentDao.updatePosition(
                existing.copy(
                    quantity = newQty,
                    averageBuyPrice = newAvgBuyPrice,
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
            val unrealizedPnl = 0.0
            investmentDao.insertPosition(
                InvestmentPositionEntity(
                    accountId = brokerageAccountId,
                    symbol = sym,
                    name = name.toStandardizedName(),
                    assetType = assetType,
                    intentTag = intentTag,
                    quantity = quantity,
                    averageBuyPrice = buyPrice,
                    currentPrice = buyPrice,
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
            val baseCost = quantity * buyPrice
            val totalCashOutflow = baseCost + brokerageFee + taxes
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
            val holdingAccId = accountDao.getAccountByName(holdingAccName)?.id
                ?: accountDao.insertAccount(
                    AccountEntity(
                        name = holdingAccName,
                        type = AccountType.ASSET,
                        subType = AccountSubType.BROKERAGE
                    )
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
                val feeAccId = accountDao.getAccountByName("Brokerage Commissions")?.id
                    ?: accountDao.insertAccount(
                        AccountEntity(
                            name = "Brokerage Commissions",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeAccId,
                        amount = brokerageFee,
                        entryType = EntryType.DEBIT,
                        notes = "Brokerage Fee"
                    )
                )
            }

            // 4. Debit STT / Taxes
            if (taxes > 0.0) {
                val taxAccId = accountDao.getAccountByName("Securities Transaction Tax & Cess")?.id
                    ?: accountDao.insertAccount(
                        AccountEntity(
                            name = "Securities Transaction Tax & Cess",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = taxAccId,
                        amount = taxes,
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
                    tradeStatus = TradeStatus.CLOSED,
                    journalId = journalId,
                    notes = notes.ifBlank { "Position added to portfolio" }
                )
            )
        } else if (isOpeningBalance && investmentTradeDao != null) {
            investmentTradeDao.insertTrade(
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
                    tradeStatus = TradeStatus.CLOSED,
                    journalId = null,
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

        val costBasisRelieved = sharesToSell * pos.averageBuyPrice
        val grossProceeds = sharesToSell * sellPrice
        val netProceeds = (grossProceeds - brokerageFee - taxes).coerceAtLeast(0.0)
        val realizedGainLoss = grossProceeds - costBasisRelieved

        val legs = mutableListOf<LedgerEntryEntity>()

        // 1. Debit Destination Cash Account (Net Proceeds)
        if (netProceeds > 0.0) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = destinationAccountId,
                    amount = netProceeds,
                    entryType = EntryType.DEBIT,
                    notes = "Net Sale Proceeds"
                )
            )
        }

        // 2. Debit Brokerage Commission
        if (brokerageFee > 0.0) {
            val feeAccId = accDao.getAccountByName("Brokerage Commissions")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Brokerage Commissions",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = brokerageFee,
                    entryType = EntryType.DEBIT,
                    notes = "Brokerage Fee"
                )
            )
        }

        // 3. Debit STT / Taxes
        if (taxes > 0.0) {
            val taxAccId = accDao.getAccountByName("Securities Transaction Tax & Cess")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Securities Transaction Tax & Cess",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = taxAccId,
                    amount = taxes,
                    entryType = EntryType.DEBIT,
                    notes = "STT & Regulatory Taxes"
                )
            )
        }

        // 4. Credit Portfolio Holdings Account
        val holdingAccName = "Portfolio: ${pos.symbol}"
        val holdingAccId = accDao.getAccountByName(holdingAccName)?.id
            ?: accDao.insertAccount(
                AccountEntity(
                    name = holdingAccName,
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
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
            val gainAccId = accDao.getAccountByName("Realized Capital Gain")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Gain",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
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
            val lossAccId = accDao.getAccountByName("Realized Capital Loss")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Loss",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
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
        val totalCharges = FinancialMathUtils.roundTo(
            brokerageFee + stt + stampDuty + exchangeCharges + gst + dpCharges,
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
            val holdingAccId = accDao.getAccountByName(holdingAccName)?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = holdingAccName,
                        type = AccountType.ASSET,
                        subType = AccountSubType.BROKERAGE
                    )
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
            if (brokerageFee > 0.0) {
                val feeAccId = accDao.getAccountByName("Brokerage Commissions")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Brokerage Commissions",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeAccId,
                        amount = brokerageFee,
                        entryType = EntryType.DEBIT,
                        notes = "Brokerage Fee"
                    )
                )
            }
            if (stt > 0.0) {
                val sttAccId = accDao.getAccountByName("Securities Transaction Tax & Cess")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Securities Transaction Tax & Cess",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = sttAccId,
                        amount = stt,
                        entryType = EntryType.DEBIT,
                        notes = "STT Tax"
                    )
                )
            }
            if (stampDuty > 0.0) {
                val stampAccId = accDao.getAccountByName("Stamp Duty")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Stamp Duty",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = stampAccId,
                        amount = stampDuty,
                        entryType = EntryType.DEBIT,
                        notes = "Stamp Duty"
                    )
                )
            }
            val otherCharges = FinancialMathUtils.roundTo(exchangeCharges + gst + dpCharges, 2)
            if (otherCharges > 0.0) {
                val otherAccId = accDao.getAccountByName("Exchange & Regulatory Fees")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Exchange & Regulatory Fees",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = otherAccId,
                        amount = otherCharges,
                        entryType = EntryType.DEBIT,
                        notes = "Exchange, SEBI & GST Fees"
                    )
                )
            }

            val journal = JournalEntryEntity(
                timestamp = tradeDate,
                description = "Buy $quantity $sym @ $price",
                sourceType = SourceType.MANUAL
            )
            val journalId = lDao.insertBalancedTransaction(journal, legs)

            // Update or Create Position
            val existing =
                investmentDao.getPositionBySymbolAndAccount(sym, brokerAccountId, intentTag)
            if (existing != null) {
                val newQty = existing.quantity + quantity
                val newAvgBuyPrice =
                    if (newQty > 0.0) ((existing.quantity * existing.averageBuyPrice) + baseCost) / newQty else price
                val newPnl = (price - newAvgBuyPrice) * newQty
                investmentDao.updatePosition(
                    existing.copy(
                        quantity = newQty,
                        averageBuyPrice = newAvgBuyPrice,
                        currentPrice = price,
                        unrealizedPnl = newPnl,
                        updatedAt = tradeDate,
                        sinkingFundAssetId = sinkingFundAssetId ?: existing.sinkingFundAssetId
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
                        notes = notes,
                        sinkingFundAssetId = sinkingFundAssetId
                    )
                )
            }

            // Record Trade
            val tradeEntity = InvestmentTradeEntity(
                accountId = brokerAccountId,
                symbol = sym,
                companyName = companyName,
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
                tradeStatus = TradeStatus.CLOSED,
                journalId = journalId,
                notes = notes,
                sinkingFundAssetId = sinkingFundAssetId
            )
            tDao.insertTrade(tradeEntity)
        } else {
            // SELL trade
            val existing =
                investmentDao.getPositionBySymbolAndAccount(sym, brokerAccountId, intentTag)
            require(existing != null) {
                "Cannot execute sell: No active position found for $sym in the selected broker account."
            }
            require(quantity <= existing.quantity + 0.0001) {
                "Cannot sell $quantity units of $sym: only ${existing.quantity} units held in this account."
            }

            val grossProceeds = FinancialMathUtils.roundTo(quantity * price, 2)
            val netProceeds =
                FinancialMathUtils.roundTo((grossProceeds - totalCharges).coerceAtLeast(0.0), 2)

            val avgBuy = existing.averageBuyPrice
            val costBasisRelieved = FinancialMathUtils.roundTo(quantity * avgBuy, 2)
            val grossPnl = FinancialMathUtils.roundTo(grossProceeds - costBasisRelieved, 2)
            val netPnl = FinancialMathUtils.roundTo(grossPnl - totalCharges, 2)

            val legs = mutableListOf<LedgerEntryEntity>()
            // 1. Debit Broker Cash (Net Proceeds)
            if (netProceeds > 0.0) {
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = brokerAccountId,
                        amount = netProceeds,
                        entryType = EntryType.DEBIT,
                        notes = "Sell $quantity $sym Net Proceeds"
                    )
                )
            }

            // 2. Debit Charges
            if (brokerageFee > 0.0) {
                val feeAccId = accDao.getAccountByName("Brokerage Commissions")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Brokerage Commissions",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeAccId,
                        amount = brokerageFee,
                        entryType = EntryType.DEBIT,
                        notes = "Brokerage Fee"
                    )
                )
            }
            if (stt > 0.0) {
                val sttAccId = accDao.getAccountByName("Securities Transaction Tax & Cess")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Securities Transaction Tax & Cess",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = sttAccId,
                        amount = stt,
                        entryType = EntryType.DEBIT,
                        notes = "STT Tax"
                    )
                )
            }
            val otherCharges =
                FinancialMathUtils.roundTo(stampDuty + exchangeCharges + gst + dpCharges, 2)
            if (otherCharges > 0.0) {
                val otherAccId = accDao.getAccountByName("Exchange & Regulatory Fees")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Exchange & Regulatory Fees",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = otherAccId,
                        amount = otherCharges,
                        entryType = EntryType.DEBIT,
                        notes = "Exchange, DP & GST Fees"
                    )
                )
            }

            // 3. Credit Portfolio Asset (Cost Basis Relieved)
            val holdingAccName = "Portfolio: $sym"
            val holdingAccId = accDao.getAccountByName(holdingAccName)?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = holdingAccName,
                        type = AccountType.ASSET,
                        subType = AccountSubType.BROKERAGE
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = holdingAccId,
                    amount = costBasisRelieved,
                    entryType = EntryType.CREDIT,
                    notes = "Relieve Cost Basis ($quantity @ $avgBuy)"
                )
            )

            // 4. Gain or Loss
            if (grossPnl > 0.0001) {
                val gainAccId = accDao.getAccountByName("Realized Capital Gain")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Realized Capital Gain",
                            type = AccountType.INCOME,
                            subType = AccountSubType.INCOME_CATEGORY
                        )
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
                val lossAccId = accDao.getAccountByName("Realized Capital Loss")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Realized Capital Loss",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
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

            // Update Position
            val remainingQty = existing.quantity - quantity
            if (remainingQty <= 0.0001) {
                investmentDao.deletePosition(existing)
            } else {
                val updatedPnl = (price - existing.averageBuyPrice) * remainingQty
                investmentDao.updatePosition(
                    existing.copy(
                        quantity = remainingQty,
                        currentPrice = price,
                        unrealizedPnl = updatedPnl,
                        updatedAt = tradeDate
                    )
                )
            }

            // Record Trade
            val tradeEntity = InvestmentTradeEntity(
                accountId = brokerAccountId,
                symbol = sym,
                companyName = companyName,
                assetType = assetType,
                intentTag = intentTag,
                tradeType = TradeType.SELL,
                tradeTimestamp = tradeDate,
                quantity = quantity,
                entryPrice = avgBuy,
                exitPrice = price,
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
        val sym = symbol.trim().uppercase()
        val totalCharges =
            FinancialMathUtils.roundTo(brokerageFee + stt + stampDuty + exchangeCharges + gst, 2)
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
        val tradingHoldingAccId = accDao.getAccountByName(tradingHoldingAccName)?.id
            ?: accDao.insertAccount(
                AccountEntity(
                    name = tradingHoldingAccName,
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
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
        if (brokerageFee > 0.0) {
            val feeAccId = accDao.getAccountByName("Brokerage Commissions")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Brokerage Commissions",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = brokerageFee,
                    entryType = EntryType.DEBIT,
                    notes = "Brokerage Fee"
                )
            )
        }
        val otherTaxes = FinancialMathUtils.roundTo(stt + stampDuty + exchangeCharges + gst, 2)
        if (otherTaxes > 0.0) {
            val taxAccId = accDao.getAccountByName("Securities Transaction Tax & Cess")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Securities Transaction Tax & Cess",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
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
        destinationAccountId: Long? = null
    ): Long = withContext(ioDispatcher) {
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")
        val trade = tDao.getTradeById(tradeId)
            ?: throw IllegalArgumentException("Trade not found: $tradeId")
        val destAccountId = destinationAccountId ?: trade.accountId
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")

        val exitChargesTotal =
            FinancialMathUtils.roundTo(exitBrokerage + exitStt + exitOtherCharges, 2)
        val grossProceeds = FinancialMathUtils.roundTo(trade.quantity * exitPrice, 2)
        val netProceeds =
            FinancialMathUtils.roundTo((grossProceeds - exitChargesTotal).coerceAtLeast(0.0), 2)
        val costBasis = FinancialMathUtils.roundTo(trade.quantity * trade.entryPrice, 2)
        val grossPnl = FinancialMathUtils.roundTo(grossProceeds - costBasis, 2)
        val allCharges = FinancialMathUtils.roundTo(trade.totalCharges + exitChargesTotal, 2)
        val netPnl = FinancialMathUtils.roundTo(grossPnl - allCharges, 2)

        val legs = mutableListOf<LedgerEntryEntity>()
        if (netProceeds > 0.0) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = destAccountId,
                    amount = netProceeds,
                    entryType = EntryType.DEBIT,
                    notes = "Close Swing Net Proceeds"
                )
            )
        }
        if (exitChargesTotal > 0.0) {
            val feeAccId = accDao.getAccountByName("Brokerage Commissions")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Brokerage Commissions",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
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
        val tradingHoldingAccId = accDao.getAccountByName(tradingHoldingAccName)?.id
            ?: accDao.insertAccount(
                AccountEntity(
                    name = tradingHoldingAccName,
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = tradingHoldingAccId,
                amount = costBasis,
                entryType = EntryType.CREDIT,
                notes = "Relieve Swing Cost Basis"
            )
        )

        if (grossPnl > 0.0001) {
            val gainAccId = accDao.getAccountByName("Realized Capital Gain")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Gain",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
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
            val lossAccId = accDao.getAccountByName("Realized Capital Loss")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Loss",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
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

        val journal = JournalEntryEntity(
            timestamp = exitTimestamp,
            description = "Close Swing ${trade.quantity} ${trade.symbol} @ $exitPrice",
            sourceType = SourceType.MANUAL
        )
        val journalId = lDao.insertBalancedTransaction(journal, legs)

        tDao.updateTrade(
            trade.copy(
                exitPrice = exitPrice,
                exitTimestamp = exitTimestamp,
                brokerageFee = trade.brokerageFee + exitBrokerage,
                stt = trade.stt + exitStt,
                exchangeTurnoverFee = trade.exchangeTurnoverFee + exitOtherCharges,
                totalCharges = allCharges,
                grossPnl = grossPnl,
                netPnl = netPnl,
                tradeStatus = TradeStatus.CLOSED,
                journalId = journalId
            )
        )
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
        val sym = symbol.trim().uppercase()
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")

        val costBasis = FinancialMathUtils.roundTo(quantity * entryPrice, 2)
        val grossProceeds = FinancialMathUtils.roundTo(quantity * exitPrice, 2)
        val grossPnl = FinancialMathUtils.roundTo(grossProceeds - costBasis, 2)
        val netPnl = FinancialMathUtils.roundTo(grossPnl - totalCharges, 2)
        val netProceeds =
            FinancialMathUtils.roundTo((grossProceeds - totalCharges).coerceAtLeast(0.0), 2)

        val tradingHoldingAccName = "Trading Asset: $sym"
        val tradingHoldingAccId = accDao.getAccountByName(tradingHoldingAccName)?.id
            ?: accDao.insertAccount(
                AccountEntity(
                    name = tradingHoldingAccName,
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )

        // 1. Double-Entry Journal for Trade Entry (at entryTimestamp)
        val entryJournal = JournalEntryEntity(
            timestamp = entryTimestamp,
            description = "Swing Buy $quantity $sym @ $entryPrice",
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
        if (netProceeds > 0.0) {
            exitLegs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = brokerAccountId,
                    amount = netProceeds,
                    entryType = EntryType.DEBIT,
                    notes = "Swing Exit Net Proceeds ($sym)"
                )
            )
        }

        if (totalCharges > 0.0) {
            val feeAccId = accDao.getAccountByName("Brokerage & Trade Charges")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Brokerage & Trade Charges",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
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
            val gainAccId = accDao.getAccountByName("Realized Capital Gain")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Gain",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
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
            val lossAccId = accDao.getAccountByName("Realized Capital Loss")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Loss",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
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
            timestamp = exitTimestamp,
            description = "Swing Exit $quantity $sym @ $exitPrice",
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
            exitTimestamp = exitTimestamp,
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
}

