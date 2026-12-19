package com.fidluc.moneymanager.feature.investments

import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetWithSchedules
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Domain delegate handling capitalized asset registration, updates, disposal,
 * and scheduled depreciation approval workflows for [InvestmentsViewModel].
 */
internal class InvestmentsAssetDelegate(
    private val assetRepository: AssetRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository?,
    private val coroutineScope: CoroutineScope,
    private val onMessage: (String) -> Unit
) {
    private val isRegisterInFlight = AtomicBoolean(false)

    fun registerCapitalizedAsset(
        name: String,
        category: AssetCategory,
        baseCost: Double,
        frictionalCost: Double,
        usefulLifeMonths: Int,
        salvageValue: Double,
        quantity: Double = 1.0,
        unit: String = "UNITS",
        purity: String = "",
        includeInNetWorth: Boolean = true,
        reserveEnvelopeId: Long? = null,
        isOpeningBalance: Boolean = false,
        downPaymentAmount: Double = 0.0,
        downPaymentAccountId: Long? = null,
        financedAmount: Double = 0.0,
        loanAccountId: Long? = null,
        loanCounterpartyName: String = "",
        depreciationMethod: DepreciationMethod = DepreciationMethod.STRAIGHT_LINE,
        expectedReturnRate: Double = 0.0,
        opportunityCostRate: Double = 0.0,
        notes: String = "",
        purchaseDate: Long = System.currentTimeMillis(),
        onSuccess: () -> Unit = {}
    ) {
        if (!isRegisterInFlight.compareAndSet(false, true)) return
        coroutineScope.launch {
            try {
                val isNonDepreciating =
                    category == AssetCategory.GOLD || category == AssetCategory.REAL_ESTATE
                val method =
                    if (isNonDepreciating) DepreciationMethod.NONE else depreciationMethod
                val effectiveLife = if (isNonDepreciating) 0 else usefulLifeMonths

                assetRepository.capitalizeAssetWithFinancing(
                    assetName = name.trim(),
                    category = category,
                    purchaseDate = purchaseDate,
                    purchaseCost = baseCost,
                    frictionalCost = frictionalCost,
                    salvageValue = salvageValue,
                    usefulLifeMonths = effectiveLife,
                    depreciationMethod = method,
                    quantity = quantity,
                    unit = unit,
                    purity = purity,
                    reserveEnvelopeId = reserveEnvelopeId,
                    expectedReturnRate = expectedReturnRate,
                    opportunityCostRate = opportunityCostRate,
                    includeInNetWorth = includeInNetWorth,
                    notes = notes,
                    isOpeningBalance = isOpeningBalance,
                    downPaymentAmount = downPaymentAmount,
                    downPaymentAccountId = downPaymentAccountId,
                    financedAmount = financedAmount,
                    loanAccountId = loanAccountId,
                    loanCounterpartyName = loanCounterpartyName
                )
                onMessage(
                    if (category == AssetCategory.GOLD) {
                        "Bullion asset \"$name\" registered."
                    } else {
                        "Asset \"$name\" capitalized successfully."
                    }
                )
                onSuccess()
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to register asset")
            } finally {
                isRegisterInFlight.set(false)
            }
        }
    }

    suspend fun getAssetById(assetId: Long): AssetHoldingEntity? =
        assetRepository.getAssetById(assetId)

    suspend fun getAssetByAccountId(accountId: Long): AssetHoldingEntity? =
        assetRepository.getAssetByAccountId(accountId)

    suspend fun canEditPurchaseCost(assetId: Long): Boolean =
        assetRepository.canEditPurchaseCost(assetId)

    fun updateCapitalizedAsset(
        assetId: Long,
        name: String,
        category: AssetCategory,
        purchaseCost: Double? = null,
        salvageValue: Double,
        usefulLifeMonths: Int,
        depreciationMethod: DepreciationMethod,
        quantity: Double,
        unit: String,
        purity: String,
        includeInNetWorth: Boolean,
        reserveEnvelopeId: Long?,
        notes: String,
        onSuccess: (() -> Unit)? = null
    ) {
        coroutineScope.launch {
            try {
                val existing = assetRepository.getAssetById(assetId) ?: return@launch
                val updated = existing.copy(
                    assetName = name.trim(),
                    category = category,
                    purchaseCost = purchaseCost ?: existing.purchaseCost,
                    salvageValue = salvageValue,
                    usefulLifeMonths = usefulLifeMonths,
                    depreciationMethod = depreciationMethod,
                    quantity = quantity,
                    unit = unit,
                    purity = purity,
                    includeInNetWorth = includeInNetWorth,
                    reserveEnvelopeId = reserveEnvelopeId,
                    notes = notes.trim()
                )
                assetRepository.updateAsset(updated)
                onMessage("Asset \"$name\" updated successfully.")
                onSuccess?.invoke()
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to update asset")
            }
        }
    }

    fun updateAssetMarketRate(assetId: Long, newRate: Double) {
        if (newRate <= 0.0) {
            onMessage("Market rate must be greater than zero.")
            return
        }
        coroutineScope.launch {
            try {
                val existing = assetRepository.getAssetById(assetId) ?: return@launch
                assetRepository.updateAsset(existing.copy(currentMarketRate = newRate))
                onMessage("Market rate updated.")
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to update market rate")
            }
        }
    }

    fun disposeAsset(
        assetId: Long,
        disposalType: String = "SOLD",
        grossSalePrice: Double = 0.0,
        sellingFees: Double = 0.0,
        destinationAccountId: Long? = null,
        notes: String = ""
    ) {
        coroutineScope.launch {
            try {
                assetRepository.disposeAsset(
                    assetId = assetId,
                    disposalType = disposalType,
                    grossSalePrice = grossSalePrice,
                    sellingFees = sellingFees,
                    destinationAccountId = destinationAccountId,
                    notes = notes
                )
                onMessage("Asset disposal recorded ($disposalType).")
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to record disposal")
            }
        }
    }

    fun approveDepreciation(schedule: DepreciationScheduleEntity) {
        coroutineScope.launch {
            try {
                val expenseAccountId = resolveDepreciationExpenseAccountId()
                val assetName = postDepreciationSchedule(schedule, expenseAccountId)
                onMessage("Depreciation posted for $assetName.")
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to post depreciation")
            }
        }
    }

    fun approveAllPendingDepreciation(schedules: List<DepreciationScheduleEntity>) {
        coroutineScope.launch {
            try {
                var count = 0
                val expenseAccountId = resolveDepreciationExpenseAccountId()
                schedules.sortedBy { it.periodIndex }.forEach { schedule ->
                    postDepreciationSchedule(schedule, expenseAccountId)
                    count++
                }
                onMessage("Successfully posted all $count pending depreciation periods.")
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to post all depreciation periods")
            }
        }
    }

    private suspend fun resolveDepreciationExpenseAccountId(): Long {
        val existingExpense = accountRepository.getAccountByName("Depreciation Expense")
        return existingExpense?.id ?: accountRepository.createAccount(
            name = "Depreciation Expense",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
    }

    private suspend fun postDepreciationSchedule(
        schedule: DepreciationScheduleEntity,
        expenseAccountId: Long
    ): String {
        val asset = assetRepository.getAssetById(schedule.assetId)
            ?: throw IllegalArgumentException("Asset not found")

        val journal = JournalEntryEntity(
            timestamp = schedule.periodTimestamp,
            description = "Monthly Depreciation: ${asset.assetName} (Month ${schedule.periodIndex})",
            sourceType = SourceType.DEPRECIATION
        )

        val journalId = transactionRepository.recordExpense(
            amount = schedule.depreciationAmount,
            fromAccountId = asset.accountId,
            categoryAccountId = expenseAccountId,
            description = journal.description,
            timestamp = schedule.periodTimestamp
        )

        assetRepository.markScheduleExecuted(schedule.id, journalId)

        if (asset.reserveEnvelopeId != null && envelopeRepository != null) {
            envelopeRepository.allocateFunds(
                envelopeId = asset.reserveEnvelopeId,
                amount = schedule.depreciationAmount,
                notes = "Depreciation Sinking Fund: ${asset.assetName}"
            )
        }
        return asset.assetName
    }

    fun observeAssetMaintenanceHistory(assetId: Long): Flow<List<JournalWithLegs>> =
        transactionRepository.observeTransactionsForAsset(assetId)

    fun observeAssetWithSchedules(assetId: Long): Flow<AssetWithSchedules?> =
        assetRepository.observeAssetWithSchedules(assetId)

    fun observeSinkingFundBasket(assetId: Long) =
        assetRepository.observeSinkingFundBasket(assetId)

    fun observeSinkingFundPositions(assetId: Long) =
        assetRepository.observeSinkingFundPositions(assetId)
}
