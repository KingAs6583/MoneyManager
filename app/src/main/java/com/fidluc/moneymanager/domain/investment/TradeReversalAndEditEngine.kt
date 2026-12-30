package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Single-responsibility domain engine for atomically voiding and replacing
 * investment trades while keeping ledger legs, trade logs, and holding cost
 * basis synchronized.
 */
class TradeReversalAndEditEngine(
    private val investmentDao: InvestmentDao,
    private val investmentTradeDao: InvestmentTradeDao? = null,
    private val ledgerDao: LedgerDao? = null,
    private val securityTradeExecutionEngine: SecurityTradeExecutionEngine,
    private val swingTradeLifecycleEngine: SwingTradeLifecycleEngine,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    suspend fun voidTrade(
        tradeId: Long,
        reason: String = "Voided by user"
    ) = withContext(ioDispatcher) {
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")
        val trade = tDao.getTradeById(tradeId)
            ?: throw IllegalStateException("Trade not found.")

        validateTradeEditable(trade)
        reversePositionForTrade(trade, investmentDao)

        tDao.updateTrade(trade.copy(tradeStatus = TradeStatus.CANCELLED))

        val jId = trade.journalId
        if (jId != null && ledgerDao != null) {
            val journal = ledgerDao.getJournalEntryById(jId)
            if (journal != null && !journal.isVoided && journal.reversalOfId == null) {
                ledgerDao.voidTradeLinkedTransaction(jId, reason)
            }
        }
    }

    suspend fun replaceTrade(
        oldTradeId: Long,
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        assetType: String,
        intentTag: IntentTag,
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
        FinancialMathUtils.requireFinitePositive(quantity, "Quantity")
        FinancialMathUtils.requireFinitePositive(price, "Price")
        FinancialMathUtils.requireFiniteNonNegative(brokerageFee, "Brokerage fee")
        FinancialMathUtils.requireFiniteNonNegative(stt, "STT")
        FinancialMathUtils.requireFiniteNonNegative(stampDuty, "Stamp duty")
        FinancialMathUtils.requireFiniteNonNegative(exchangeCharges, "Exchange charges")
        FinancialMathUtils.requireFiniteNonNegative(gst, "GST")
        FinancialMathUtils.requireFiniteNonNegative(dpCharges, "DP charges")
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")
        val oldTrade = tDao.getTradeById(oldTradeId)
            ?: throw IllegalStateException("Original trade not found.")
        validateTradeEditable(oldTrade)

        voidTrade(oldTradeId, "Replaced by edited trade")

        if (intentTag == IntentTag.TRADING && tradeType == TradeType.SWING) {
            swingTradeLifecycleEngine.recordOpenSwingTradeWithDoubleEntry(
                brokerAccountId = brokerAccountId,
                symbol = symbol,
                companyName = companyName,
                quantity = quantity,
                entryPrice = price,
                brokerageFee = brokerageFee,
                stt = stt,
                stampDuty = stampDuty,
                exchangeCharges = exchangeCharges,
                gst = gst,
                tradeDate = tradeDate,
                notes = notes
            )
        } else {
            securityTradeExecutionEngine.recordTradeWithDoubleEntry(
                brokerAccountId = brokerAccountId,
                symbol = symbol,
                companyName = companyName,
                assetType = assetType,
                intentTag = intentTag,
                tradeType = tradeType,
                quantity = quantity,
                price = price,
                brokerageFee = brokerageFee,
                stt = stt,
                stampDuty = stampDuty,
                exchangeCharges = exchangeCharges,
                gst = gst,
                dpCharges = dpCharges,
                tradeDate = tradeDate,
                notes = notes,
                sinkingFundAssetId = sinkingFundAssetId
            )
        }
    }

    companion object {
        private const val QTY_EPSILON = 0.0001

        private fun isConvertedSwingTrade(trade: InvestmentTradeEntity): Boolean {
            return trade.intentTag == IntentTag.TRADING &&
                    trade.notes.contains("Converted from Long-Term Holding", ignoreCase = true)
        }

        fun isTradeEditable(trade: InvestmentTradeEntity): Boolean {
            if (trade.tradeStatus == TradeStatus.CANCELLED) return false
            if (trade.intentTag == IntentTag.TRADING && trade.tradeStatus == TradeStatus.CLOSED) {
                return false
            }
            if (isConvertedSwingTrade(trade)) return false
            return true
        }

        fun validateTradeEditable(trade: InvestmentTradeEntity) {
            if (trade.tradeStatus == TradeStatus.CANCELLED) {
                throw IllegalStateException("Trade is already voided.")
            }
            if (trade.intentTag == IntentTag.TRADING && trade.tradeStatus == TradeStatus.CLOSED) {
                throw IllegalStateException("Closed swing trades cannot be edited or voided.")
            }
            if (isConvertedSwingTrade(trade)) {
                throw IllegalStateException(
                    "Converted swing trades cannot be edited or voided directly."
                )
            }
        }

        /**
         * Reverses the holding position impact of a single trade using zero-allocation
         * primitive arithmetic. Shared with TransactionRepository for Ledger-initiated
         * void and delete operations.
         */
        suspend fun reversePositionForTrade(
            trade: InvestmentTradeEntity,
            investmentDao: InvestmentDao
        ) {
            if (trade.intentTag == IntentTag.TRADING) return

            val position = investmentDao.getPositionBySymbolAndAccount(
                symbol = trade.symbol,
                accountId = trade.accountId,
                intentTag = trade.intentTag
            )

            when (trade.tradeType) {
                TradeType.BUY -> {
                    if (position == null) return
                    val newQty = position.quantity - trade.quantity
                    if (newQty < -QTY_EPSILON) {
                        throw IllegalStateException(
                            "Cannot reverse buy trade for ${trade.symbol}: shares have already been sold."
                        )
                    }
                    if (newQty <= QTY_EPSILON) {
                        investmentDao.deletePosition(position)
                    } else {
                        val remainingCost =
                            (position.quantity * position.averageBuyPrice) -
                                    (trade.quantity * trade.entryPrice)
                        val newAvg = if (remainingCost > 0.0) remainingCost / newQty else 0.0
                        val newPnl = FinancialMathUtils.roundFiat(
                            (position.currentPrice - newAvg) * newQty
                        )
                        investmentDao.updatePosition(
                            position.copy(
                                quantity = newQty,
                                averageBuyPrice = newAvg,
                                unrealizedPnl = newPnl,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }

                TradeType.SELL -> {
                    if (position != null) {
                        val newQty = position.quantity + trade.quantity
                        val newPnl = FinancialMathUtils.roundFiat(
                            (position.currentPrice - position.averageBuyPrice) * newQty
                        )
                        investmentDao.updatePosition(
                            position.copy(
                                quantity = newQty,
                                unrealizedPnl = newPnl,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    } else {
                        investmentDao.insertPosition(
                            InvestmentPositionEntity(
                                accountId = trade.accountId,
                                symbol = trade.symbol,
                                name = trade.companyName.ifBlank { trade.symbol },
                                assetType = trade.assetType,
                                intentTag = trade.intentTag,
                                quantity = trade.quantity,
                                averageBuyPrice = trade.entryPrice,
                                currentPrice = trade.entryPrice,
                                unrealizedPnl = 0.0
                            )
                        )
                    }
                }

                TradeType.SWING -> Unit
            }
        }
    }
}
