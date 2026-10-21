package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.database.dao.InvestmentDao
import com.fidluc.moneymanager.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.database.model.IntentTag
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Repository for investment positions with dual-intent isolation (LONG_TERM vs TRADING)
 * and corporate actions (stock splits, dividends, bonus shares).
 */
class InvestmentRepository(
    private val investmentDao: InvestmentDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeAllPositions(): Flow<List<InvestmentPositionEntity>> =
        investmentDao.observeAllPositions()

    fun observePositionsByIntent(intentTag: IntentTag): Flow<List<InvestmentPositionEntity>> =
        investmentDao.observePositionsByIntent(intentTag)

    fun observeTotalPortfolioValue(): Flow<Double> =
        investmentDao.observeTotalPortfolioValue()

    fun observeTotalUnrealizedPnl(): Flow<Double> =
        investmentDao.observeTotalUnrealizedPnl()

    fun observeCorporateActions(positionId: Long): Flow<List<CorporateActionEntity>> =
        investmentDao.observeCorporateActions(positionId)

    suspend fun addPosition(
        accountId: Long,
        symbol: String,
        name: String,
        assetType: String = "EQUITY",
        intentTag: IntentTag = IntentTag.LONG_TERM,
        quantity: Double,
        averageBuyPrice: Double,
        currentPrice: Double,
        currency: String = "INR",
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        val unrealizedPnl = (currentPrice - averageBuyPrice) * quantity
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = accountId,
                symbol = symbol.trim().uppercase(),
                name = name.trim(),
                assetType = assetType,
                intentTag = intentTag,
                quantity = quantity,
                averageBuyPrice = averageBuyPrice,
                currentPrice = currentPrice,
                unrealizedPnl = unrealizedPnl,
                currency = currency,
                notes = notes
            )
        )
    }

    suspend fun updatePrice(positionId: Long, newPrice: Double) = withContext(ioDispatcher) {
        val pos = investmentDao.getPositionById(positionId) ?: return@withContext
        val updatedPnl = (newPrice - pos.averageBuyPrice) * pos.quantity
        investmentDao.updatePosition(pos.copy(currentPrice = newPrice, unrealizedPnl = updatedPnl, updatedAt = System.currentTimeMillis()))
    }

    suspend fun recordCorporateAction(action: CorporateActionEntity): Long = withContext(ioDispatcher) {
        investmentDao.insertCorporateAction(action)
    }
}
