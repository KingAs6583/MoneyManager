package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.database.dao.AssetDao
import com.fidluc.moneymanager.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.database.model.AssetCategory
import com.fidluc.moneymanager.database.model.AssetStatus
import com.fidluc.moneymanager.database.model.AssetWithSchedules
import com.fidluc.moneymanager.database.model.DepreciationMethod
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Repository for capitalized physical assets, "The Gold Rule" frictional sunk cost tracking,
 * and scheduled amortization reviews.
 */
class AssetRepository(
    private val assetDao: AssetDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeActiveAssets(): Flow<List<AssetHoldingEntity>> =
        assetDao.observeAssetsByStatus(AssetStatus.ACTIVE)

    fun observeAssetBookValues(): Flow<List<AssetBookValueTuple>> =
        assetDao.observeAssetBookValues()

    fun observeAssetWithSchedules(assetId: Long): Flow<AssetWithSchedules?> =
        assetDao.observeAssetWithSchedules(assetId)

    fun observePendingDepreciation(upToTimestamp: Long = System.currentTimeMillis()): Flow<List<DepreciationScheduleEntity>> =
        assetDao.observePendingSchedules(upToTimestamp)

    suspend fun getAssetById(id: Long): AssetHoldingEntity? = withContext(ioDispatcher) {
        assetDao.getAssetById(id)
    }

    /**
     * Register a capitalized physical asset with pre-calculated straight-line depreciation schedules.
     */
    suspend fun registerAssetWithSchedules(
        accountId: Long,
        assetName: String,
        category: AssetCategory,
        purchaseDate: Long,
        purchaseCost: Double,
        frictionalCost: Double = 0.0,
        salvageValue: Double = 0.0,
        usefulLifeMonths: Int,
        depreciationMethod: DepreciationMethod = DepreciationMethod.STRAIGHT_LINE,
        quantity: Double = 1.0,
        unit: String = "UNITS",
        purity: String = "",
        reserveEnvelopeId: Long? = null,
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        val assetId = assetDao.insertAsset(
            AssetHoldingEntity(
                accountId = accountId,
                assetName = assetName.trim(),
                category = category,
                purchaseDate = purchaseDate,
                purchaseCost = purchaseCost,
                frictionalCost = frictionalCost,
                salvageValue = salvageValue,
                usefulLifeMonths = usefulLifeMonths,
                depreciationMethod = depreciationMethod,
                quantity = quantity,
                unit = unit,
                unitPrice = if (quantity > 0.0) purchaseCost / quantity else purchaseCost,
                purity = purity,
                reserveEnvelopeId = reserveEnvelopeId,
                notes = notes
            )
        )

        // Pre-compute monthly amortization schedules if useful life > 0
        if (usefulLifeMonths > 0 && depreciationMethod == DepreciationMethod.STRAIGHT_LINE) {
            val depreciableAmount = (purchaseCost - salvageValue).coerceAtLeast(0.0)
            val monthlyAmount = (depreciableAmount / usefulLifeMonths)
            val schedules = ArrayList<DepreciationScheduleEntity>(usefulLifeMonths)

            var accumulated = 0.0
            val oneMonthMs = 30L * 24 * 60 * 60 * 1000

            for (i in 1..usefulLifeMonths) {
                accumulated += monthlyAmount
                val bookValue = (purchaseCost - accumulated).coerceAtLeast(salvageValue)
                schedules.add(
                    DepreciationScheduleEntity(
                        assetId = assetId,
                        periodIndex = i,
                        periodTimestamp = purchaseDate + (i * oneMonthMs),
                        depreciationAmount = monthlyAmount,
                        accumulatedDepreciation = accumulated,
                        bookValue = bookValue
                    )
                )
            }
            assetDao.insertSchedules(schedules)
        }

        assetId
    }

    suspend fun markScheduleExecuted(scheduleId: Long, journalId: Long) = withContext(ioDispatcher) {
        assetDao.markScheduleExecuted(scheduleId, journalId)
    }

    suspend fun updateAsset(asset: AssetHoldingEntity) = withContext(ioDispatcher) {
        assetDao.updateAsset(asset)
    }

    suspend fun deleteAsset(asset: AssetHoldingEntity) = withContext(ioDispatcher) {
        assetDao.deleteAsset(asset)
    }
}
