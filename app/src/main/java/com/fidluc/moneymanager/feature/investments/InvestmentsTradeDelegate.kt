package com.fidluc.moneymanager.feature.investments

import com.fidluc.moneymanager.core.data.portability.HoldingImportMode
import com.fidluc.moneymanager.core.data.portability.ParsedHoldingRow
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.feature.investments.trading.PortfolioTradingDelegate
import com.fidluc.moneymanager.feature.investments.trading.components.TradeEntryMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Domain delegate handling security positions, fixed-income settlements,
 * portfolio imports, and trade editing/voiding for [InvestmentsViewModel].
 */
internal class InvestmentsTradeDelegate(
    private val investmentRepository: InvestmentRepository,
    private val accountRepository: AccountRepository,
    private val portfolioTradingDelegate: PortfolioTradingDelegate,
    private val coroutineScope: CoroutineScope,
    private val onMessage: (String) -> Unit,
    private val onTradeRecorded: (String) -> Unit
) {
    private val addSecurityGuard = SingleFlightGuard()
    private val liquidateGuard = SingleFlightGuard()
    private val sellGuard = SingleFlightGuard()
    private val editTradeGuard = SingleFlightGuard()
    private val voidTradeGuard = SingleFlightGuard()
    private val _isImportingHoldings = MutableStateFlow(false)
    val isImportingHoldings: StateFlow<Boolean> = _isImportingHoldings.asStateFlow()

    fun createDefaultBrokerageAccount(name: String = "Demat Brokerage Vault") {
        coroutineScope.launch {
            try {
                accountRepository.createAccount(
                    name = name,
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
                onMessage("Brokerage Vault created successfully")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to create brokerage account")
            }
        }
    }

    fun addSecurityPosition(
        symbol: String,
        name: String,
        assetType: String,
        intentTag: IntentTag,
        quantity: Double,
        buyPrice: Double,
        currentPrice: Double,
        brokerageAccountId: Long? = null,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        isOpeningBalance: Boolean = false,
        interestRate: Double = 0.0,
        maturityDate: Long? = null,
        startDate: Long = System.currentTimeMillis(),
        compoundingFrequency: String = "QUARTERLY",
        isCumulative: Boolean = true,
        faceValue: Double = 0.0,
        payoutBankAccountId: Long? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (!addSecurityGuard.tryAcquire()) return
        coroutineScope.launch {
            try {
                val targetBrokerAccountId = brokerageAccountId ?: run {
                    val defaultVaultName =
                        if (assetType == "FIXED_DEPOSIT") "Term Deposit Vault" else "Demat Brokerage Vault"
                    accountRepository.createAccount(
                        name = defaultVaultName,
                        type = AccountType.ASSET,
                        subType = AccountSubType.BROKERAGE
                    )
                }

                investmentRepository.buySecurityFromBrokerageWallet(
                    brokerageAccountId = targetBrokerAccountId,
                    symbol = symbol,
                    name = name,
                    assetType = assetType,
                    intentTag = intentTag,
                    quantity = quantity,
                    buyPrice = buyPrice,
                    currentPrice = currentPrice,
                    brokerageFee = brokerageFee,
                    taxes = taxes,
                    isOpeningBalance = isOpeningBalance,
                    purchaseDate = startDate,
                    interestRate = interestRate,
                    maturityDate = maturityDate,
                    startDate = startDate,
                    compoundingFrequency = compoundingFrequency,
                    isCumulative = isCumulative,
                    faceValue = faceValue,
                    payoutBankAccountId = payoutBankAccountId
                )
                onMessage("Security $symbol added to portfolio.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to add security")
            } finally {
                addSecurityGuard.release()
            }
        }
    }

    fun importPortfolioHoldings(
        brokerageAccountId: Long,
        rows: List<ParsedHoldingRow>,
        mode: HoldingImportMode,
        intentTag: IntentTag = IntentTag.LONG_TERM,
        isOpeningBalance: Boolean = true,
        onComplete: () -> Unit = {}
    ) {
        if (!_isImportingHoldings.compareAndSet(false, true)) return
        coroutineScope.launch {
            try {
                val result = investmentRepository.importPortfolioHoldings(
                    brokerageAccountId = brokerageAccountId,
                    rows = rows,
                    mode = mode,
                    intentTag = intentTag,
                    isOpeningBalance = isOpeningBalance
                )
                onMessage(
                    "Import complete: ${result.insertedCount} added, ${result.updatedCount} updated, ${result.skippedCount} skipped."
                )
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to import holdings")
            } finally {
                _isImportingHoldings.value = false
            }
        }
    }

    fun liquidateFixedIncomePosition(
        positionId: Long,
        destinationBankAccountId: Long,
        finalSettlementAmount: Double,
        settlementDate: Long = System.currentTimeMillis(),
        isEarlyBreak: Boolean = false,
        penaltyAmount: Double = 0.0,
        onSuccess: () -> Unit = {}
    ) {
        if (!liquidateGuard.tryAcquire()) return
        coroutineScope.launch {
            try {
                investmentRepository.liquidateFixedIncomePosition(
                    positionId = positionId,
                    destinationBankAccountId = destinationBankAccountId,
                    finalSettlementAmount = finalSettlementAmount,
                    settlementDate = settlementDate,
                    isEarlyBreak = isEarlyBreak,
                    penaltyAmount = penaltyAmount
                )
                onMessage("Fixed income position settled and funds credited to bank.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to settle fixed income position")
            } finally {
                liquidateGuard.release()
            }
        }
    }

    fun sellSecurityPosition(
        positionId: Long,
        sharesToSell: Double,
        sellPrice: Double,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        destinationAccountId: Long
    ) {
        if (!sellGuard.tryAcquire()) return
        coroutineScope.launch {
            try {
                investmentRepository.sellSecurityToBrokerageWallet(
                    positionId = positionId,
                    sharesToSell = sharesToSell,
                    sellPrice = sellPrice,
                    brokerageFee = brokerageFee,
                    taxes = taxes,
                    destinationAccountId = destinationAccountId
                )
                onMessage("Sale recorded successfully.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to sell security")
            } finally {
                sellGuard.release()
            }
        }
    }

    fun updateSecurityPrice(positionId: Long, newPrice: Double) {
        coroutineScope.launch {
            try {
                investmentRepository.updatePrice(positionId, newPrice)
                onMessage("Market price updated.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to update price")
            }
        }
    }

    fun updateSecurityPriceForSymbol(symbol: String, newPrice: Double) {
        coroutineScope.launch {
            try {
                investmentRepository.updatePriceForSymbol(symbol, newPrice)
                onMessage("Updated $symbol market price to $newPrice")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to update price")
            }
        }
    }

    fun recordTradeFromMode(
        brokerId: Long,
        symbol: String,
        companyName: String,
        assetType: String,
        mode: TradeEntryMode,
        quantity: Double,
        price: Double,
        exitPrice: Double = 0.0,
        brokerage: Double = 0.0,
        stt: Double = 0.0,
        stampDuty: Double = 0.0,
        exchangeCharges: Double = 0.0,
        gst: Double = 0.0,
        dpCharges: Double = 0.0,
        notes: String = "",
        sinkingFundAssetId: Long? = null,
        onSuccess: () -> Unit = {},
        entryTimestamp: Long? = null,
        exitTimestamp: Long? = null
    ) {
        val wrappedSuccess: () -> Unit = {
            onTradeRecorded(assetType)
            onSuccess()
        }
        when (mode) {
            TradeEntryMode.BUY_HOLDING, TradeEntryMode.SELL_HOLDING -> {
                val tradeType =
                    if (mode == TradeEntryMode.BUY_HOLDING) TradeType.BUY else TradeType.SELL
                portfolioTradingDelegate.recordTrade(
                    brokerAccountId = brokerId,
                    symbol = symbol,
                    companyName = companyName,
                    assetType = assetType,
                    intentTag = IntentTag.LONG_TERM,
                    tradeType = tradeType,
                    quantity = quantity,
                    price = price,
                    brokerageFee = brokerage,
                    stt = stt,
                    stampDuty = stampDuty,
                    exchangeCharges = exchangeCharges,
                    gst = gst,
                    dpCharges = dpCharges,
                    tradeDate = entryTimestamp ?: System.currentTimeMillis(),
                    notes = notes,
                    sinkingFundAssetId = sinkingFundAssetId,
                    onSuccess = wrappedSuccess
                )
            }

            TradeEntryMode.OPEN_SWING -> portfolioTradingDelegate.recordOpenSwingTrade(
                brokerAccountId = brokerId,
                symbol = symbol,
                companyName = companyName,
                quantity = quantity,
                entryPrice = price,
                brokerageFee = brokerage,
                stt = stt,
                stampDuty = stampDuty,
                exchangeCharges = exchangeCharges,
                gst = gst,
                entryTimestamp = entryTimestamp ?: System.currentTimeMillis(),
                notes = notes,
                onSuccess = wrappedSuccess
            )

            TradeEntryMode.COMPLETED_SWING -> {
                val totalCharges = FinancialMathUtils.roundTo(
                    brokerage + stt + stampDuty + exchangeCharges + gst + dpCharges,
                    2
                )
                val resolvedExitTs = exitTimestamp ?: System.currentTimeMillis()
                val resolvedEntryTs = entryTimestamp ?: (resolvedExitTs - 86_400_000L)
                portfolioTradingDelegate.recordCompletedSwingTrade(
                    brokerAccountId = brokerId,
                    symbol = symbol,
                    companyName = companyName,
                    quantity = quantity,
                    entryPrice = price,
                    exitPrice = exitPrice,
                    entryTimestamp = resolvedEntryTs,
                    exitTimestamp = resolvedExitTs,
                    totalCharges = totalCharges,
                    notes = notes,
                    onSuccess = wrappedSuccess
                )
            }
        }
    }

    suspend fun getTradeById(tradeId: Long): InvestmentTradeEntity? =
        investmentRepository.getTradeById(tradeId)

    fun editTradeFromMode(
        editTradeId: Long,
        brokerId: Long,
        symbol: String,
        companyName: String,
        assetType: String,
        mode: TradeEntryMode,
        quantity: Double,
        price: Double,
        brokerage: Double = 0.0,
        stt: Double = 0.0,
        stampDuty: Double = 0.0,
        exchangeCharges: Double = 0.0,
        gst: Double = 0.0,
        dpCharges: Double = 0.0,
        notes: String = "",
        sinkingFundAssetId: Long? = null,
        onSuccess: () -> Unit = {},
        entryTimestamp: Long? = null,
        exitTimestamp: Long? = null
    ) {
        if (!editTradeGuard.tryAcquire()) return
        coroutineScope.launch {
            try {
                val existing = investmentRepository.getTradeById(editTradeId)
                val (intentTag, tradeType) = when (mode) {
                    TradeEntryMode.BUY_HOLDING -> IntentTag.LONG_TERM to TradeType.BUY
                    TradeEntryMode.SELL_HOLDING -> IntentTag.LONG_TERM to TradeType.SELL
                    TradeEntryMode.OPEN_SWING -> IntentTag.TRADING to TradeType.SWING
                    TradeEntryMode.COMPLETED_SWING ->
                        throw IllegalStateException("Closed swing trades cannot be edited.")
                }
                investmentRepository.editSecurityTrade(
                    oldTradeId = editTradeId,
                    brokerAccountId = brokerId,
                    symbol = symbol,
                    companyName = companyName,
                    assetType = assetType,
                    intentTag = intentTag,
                    tradeType = tradeType,
                    quantity = quantity,
                    price = price,
                    brokerageFee = brokerage,
                    stt = stt,
                    stampDuty = stampDuty,
                    exchangeCharges = exchangeCharges,
                    gst = gst,
                    dpCharges = dpCharges,
                    tradeDate = entryTimestamp ?: existing?.tradeTimestamp
                    ?: System.currentTimeMillis(),
                    notes = notes,
                    sinkingFundAssetId = sinkingFundAssetId
                )
                onMessage("Trade updated for ${symbol.trim().uppercase()}")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to update trade")
            } finally {
                editTradeGuard.release()
            }
        }
    }

    fun voidTrade(tradeId: Long, onSuccess: () -> Unit = {}) {
        if (!voidTradeGuard.tryAcquire()) return
        coroutineScope.launch {
            try {
                investmentRepository.voidSecurityTrade(tradeId, "Voided from Trade Editor")
                onMessage("Trade voided and portfolio updated")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to void trade")
            } finally {
                voidTradeGuard.release()
            }
        }
    }
}
