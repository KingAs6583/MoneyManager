package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.core.data.portability.HoldingImportMode
import com.fidluc.moneymanager.core.data.portability.ParsedHoldingRow
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Canonical system account constants and naming generators for investment trading.
 */
object SystemTradingAccounts {
    const val REALIZED_CAPITAL_GAIN = "Realized Capital Gain"
    const val REALIZED_CAPITAL_LOSS = "Realized Capital Loss"
    const val BROKERAGE_COMMISSIONS = "Brokerage Commissions"
    const val BROKERAGE_TRADE_CHARGES = "Brokerage & Trade Charges"
    const val SECURITIES_TAXES = "Securities Transaction Tax & Cess"
    const val STAMP_DUTY = "Stamp Duty"
    const val EXCHANGE_REGULATORY_FEES = "Exchange & Regulatory Fees"
    const val DIVIDEND_INCOME = "Dividend Income"
    const val INTEREST_INCOME = "Interest Income"

    fun holdingAccountName(symbol: String): String = "Portfolio: $symbol"
    fun swingAssetAccountName(symbol: String): String = "Trading Asset: $symbol"

    suspend fun getOrCreateAccount(
        accDao: AccountDao,
        name: String,
        type: AccountType,
        subType: AccountSubType
    ): Long {
        return accDao.getAccountByName(name)?.id ?: accDao.insertAccount(
            AccountEntity(
                name = name,
                type = type,
                subType = subType
            )
        )
    }
}

/**
 * Unified facade coordinator for investment security trading, order book updates,
 * double-entry ledger settlement, and swing trade lifecycles.
 *
 * Decomposed into specialized domain engines:
 * - [SecurityTradeExecutionEngine]: Handles buy/sell orders, double-entry allocations, and portfolio CSV ingestion.
 * - [SwingTradeLifecycleEngine]: Handles opening, closing (full & partial), and reclassifying swing trades.
 */
class InvestmentTradingEngine(
    private val investmentDao: InvestmentDao,
    private val investmentTradeDao: InvestmentTradeDao? = null,
    private val ledgerDao: LedgerDao? = null,
    private val accountDao: AccountDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    private val securityTradeExecutionEngine = SecurityTradeExecutionEngine(
        investmentDao = investmentDao,
        investmentTradeDao = investmentTradeDao,
        ledgerDao = ledgerDao,
        accountDao = accountDao,
        ioDispatcher = ioDispatcher
    )

    private val swingTradeLifecycleEngine = SwingTradeLifecycleEngine(
        investmentDao = investmentDao,
        investmentTradeDao = investmentTradeDao,
        ledgerDao = ledgerDao,
        accountDao = accountDao,
        ioDispatcher = ioDispatcher
    )

    private val tradeReversalAndEditEngine = TradeReversalAndEditEngine(
        investmentDao = investmentDao,
        investmentTradeDao = investmentTradeDao,
        ledgerDao = ledgerDao,
        securityTradeExecutionEngine = securityTradeExecutionEngine,
        swingTradeLifecycleEngine = swingTradeLifecycleEngine,
        ioDispatcher = ioDispatcher
    )

    data class PortfolioImportResult(
        val insertedCount: Int,
        val updatedCount: Int,
        val skippedCount: Int
    )

    // --- Security Trade Execution ---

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
    ): Long = securityTradeExecutionEngine.buySecurityFromBrokerageWallet(
        brokerageAccountId = brokerageAccountId,
        symbol = symbol,
        name = name,
        assetType = assetType,
        intentTag = intentTag,
        quantity = quantity,
        buyPrice = buyPrice,
        currentPrice = currentPrice,
        brokerageFee = brokerageFee,
        taxes = taxes,
        currency = currency,
        notes = notes,
        isOpeningBalance = isOpeningBalance,
        purchaseDate = purchaseDate,
        interestRate = interestRate,
        maturityDate = maturityDate,
        startDate = startDate,
        compoundingFrequency = compoundingFrequency,
        isCumulative = isCumulative,
        faceValue = faceValue,
        payoutBankAccountId = payoutBankAccountId
    )

    suspend fun sellSecurityToBrokerageWallet(
        positionId: Long,
        sharesToSell: Double,
        sellPrice: Double,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        destinationAccountId: Long,
        notes: String = "",
        saleDate: Long = System.currentTimeMillis()
    ): Long = securityTradeExecutionEngine.sellSecurityToBrokerageWallet(
        positionId = positionId,
        sharesToSell = sharesToSell,
        sellPrice = sellPrice,
        brokerageFee = brokerageFee,
        taxes = taxes,
        destinationAccountId = destinationAccountId,
        notes = notes,
        saleDate = saleDate
    )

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
    ): Long = securityTradeExecutionEngine.recordTradeWithDoubleEntry(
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

    suspend fun importPortfolioHoldings(
        brokerageAccountId: Long,
        rows: List<ParsedHoldingRow>,
        mode: HoldingImportMode,
        intentTag: IntentTag = IntentTag.LONG_TERM,
        isOpeningBalance: Boolean = true
    ): PortfolioImportResult {
        val result = securityTradeExecutionEngine.importPortfolioHoldings(
            brokerageAccountId = brokerageAccountId,
            rows = rows,
            mode = mode,
            intentTag = intentTag,
            isOpeningBalance = isOpeningBalance
        )
        return PortfolioImportResult(
            insertedCount = result.insertedCount,
            updatedCount = result.updatedCount,
            skippedCount = result.skippedCount
        )
    }

    // --- Swing Trade Lifecycle ---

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
    ): Long = swingTradeLifecycleEngine.recordOpenSwingTradeWithDoubleEntry(
        brokerAccountId = brokerAccountId,
        symbol = symbol,
        companyName = companyName,
        quantity = quantity,
        entryPrice = entryPrice,
        brokerageFee = brokerageFee,
        stt = stt,
        stampDuty = stampDuty,
        exchangeCharges = exchangeCharges,
        gst = gst,
        tradeDate = tradeDate,
        notes = notes
    )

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
    ): Long = swingTradeLifecycleEngine.closeSwingTradeWithDoubleEntry(
        tradeId = tradeId,
        exitPrice = exitPrice,
        exitTimestamp = exitTimestamp,
        exitBrokerage = exitBrokerage,
        exitStt = exitStt,
        exitOtherCharges = exitOtherCharges,
        destinationAccountId = destinationAccountId,
        exitQuantity = exitQuantity,
        exitExchangeCharges = exitExchangeCharges,
        exitGst = exitGst,
        exitDpCharges = exitDpCharges
    )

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
    ): Long = swingTradeLifecycleEngine.recordCompletedSwingTradeWithDoubleEntry(
        brokerAccountId = brokerAccountId,
        symbol = symbol,
        companyName = companyName,
        quantity = quantity,
        entryPrice = entryPrice,
        exitPrice = exitPrice,
        entryTimestamp = entryTimestamp,
        exitTimestamp = exitTimestamp,
        totalCharges = totalCharges,
        notes = notes
    )

    suspend fun convertHoldingToSwingTrade(
        symbol: String
    ): Int = swingTradeLifecycleEngine.convertHoldingToSwingTrade(symbol)

    suspend fun voidTrade(
        tradeId: Long,
        reason: String = "Voided by user"
    ) = tradeReversalAndEditEngine.voidTrade(tradeId = tradeId, reason = reason)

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
    ): Long = tradeReversalAndEditEngine.replaceTrade(
        oldTradeId = oldTradeId,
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
