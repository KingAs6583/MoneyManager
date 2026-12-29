package com.fidluc.moneymanager.feature.investments

import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.AssetWithSchedules
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val isUpdateAssetInFlight = AtomicBoolean(false)
    private val isMarketRateInFlight = AtomicBoolean(false)
    private val disposalInFlight = AtomicBoolean(false)
    private val depreciationInFlight = AtomicBoolean(false)

    private val _isSubmittingAsset = MutableStateFlow(false)
    val isSubmittingAsset: StateFlow<Boolean> = _isSubmittingAsset.asStateFlow()

    private val _isDisposingAsset = MutableStateFlow(false)
    val isDisposingAsset: StateFlow<Boolean> = _isDisposingAsset.asStateFlow()

    private val _isPostingDepreciation = MutableStateFlow(false)
    val isPostingDepreciation: StateFlow<Boolean> = _isPostingDepreciation.asStateFlow()

    private val _isUpdatingMarketRate = MutableStateFlow(false)
    val isUpdatingMarketRate: StateFlow<Boolean> = _isUpdatingMarketRate.asStateFlow()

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
        loanInterestRate: Double = 0.0,
        loanInterestType: InterestCalculationType = InterestCalculationType.REDUCING,
        loanTenureMonths: Int? = null,
        loanPaymentDueDay: Int? = null,
        loanEmiAmount: Double? = null,
        depreciationMethod: DepreciationMethod = DepreciationMethod.STRAIGHT_LINE,
        expectedReturnRate: Double = 0.0,
        opportunityCostRate: Double = 0.0,
        notes: String = "",
        purchaseDate: Long = System.currentTimeMillis(),
        onSuccess: () -> Unit = {}
    ) {
        if (!isRegisterInFlight.compareAndSet(false, true)) return
        _isSubmittingAsset.value = true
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
                    loanCounterpartyName = loanCounterpartyName,
                    loanInterestRate = loanInterestRate,
                    loanInterestType = loanInterestType,
                    loanTenureMonths = loanTenureMonths,
                    loanPaymentDueDay = loanPaymentDueDay,
                    loanEmiAmount = loanEmiAmount
                )
                onMessage(
                    if (category == AssetCategory.GOLD) {
                        "Bullion asset \"$name\" registered."
                    } else {
                        "Asset \"$name\" capitalized successfully."
                    }
                )
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to register asset")
            } finally {
                isRegisterInFlight.set(false)
                _isSubmittingAsset.value = false
            }
        }
    }

    suspend fun getAssetById(assetId: Long): AssetHoldingEntity? =
        assetRepository.getAssetById(assetId)

    suspend fun getAssetByAccountId(accountId: Long): AssetHoldingEntity? =
        assetRepository.getAssetByAccountId(accountId)

    suspend fun canEditPurchaseCost(assetId: Long): Boolean =
        assetRepository.canEditPurchaseCost(assetId)

    suspend fun canEditPurchaseDate(assetId: Long): Boolean =
        assetRepository.canEditPurchaseDate(assetId)

    suspend fun getLinkedLoanIdForAsset(assetId: Long): Long? =
        assetRepository.getLinkedLoanIdForAsset(assetId)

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
        purchaseDate: Long? = null,
        expectedReturnRate: Double? = null,
        opportunityCostRate: Double? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!isUpdateAssetInFlight.compareAndSet(false, true)) return
        _isSubmittingAsset.value = true
        coroutineScope.launch {
            try {
                if (purchaseCost != null && (!purchaseCost.isFinite() || purchaseCost <= 0.0)) {
                    onMessage("Purchase cost must be a finite positive number.")
                    return@launch
                }
                if (!salvageValue.isFinite() || salvageValue < 0.0) {
                    onMessage("Salvage value must be a finite non-negative number.")
                    return@launch
                }
                if (usefulLifeMonths < 0) {
                    onMessage("Useful life cannot be negative.")
                    return@launch
                }
                if (!quantity.isFinite() || quantity <= 0.0) {
                    onMessage("Quantity must be a finite positive number.")
                    return@launch
                }
                if (expectedReturnRate != null && (!expectedReturnRate.isFinite() || expectedReturnRate < 0.0)) {
                    onMessage("Expected return rate must be a finite non-negative number.")
                    return@launch
                }
                if (opportunityCostRate != null && (!opportunityCostRate.isFinite() || opportunityCostRate < 0.0)) {
                    onMessage("Opportunity cost rate must be a finite non-negative number.")
                    return@launch
                }
                val existing = assetRepository.getAssetById(assetId) ?: return@launch
                val resolvedCost = purchaseCost ?: existing.purchaseCost
                if (salvageValue > resolvedCost) {
                    onMessage("Salvage value cannot exceed purchase cost.")
                    return@launch
                }
                val updated = existing.copy(
                    assetName = name.trim(),
                    category = category,
                    purchaseCost = resolvedCost,
                    salvageValue = salvageValue,
                    usefulLifeMonths = usefulLifeMonths,
                    depreciationMethod = depreciationMethod,
                    quantity = quantity,
                    unit = unit,
                    purity = purity,
                    includeInNetWorth = includeInNetWorth,
                    reserveEnvelopeId = reserveEnvelopeId,
                    notes = notes.trim(),
                    purchaseDate = purchaseDate ?: existing.purchaseDate,
                    expectedReturnRate = expectedReturnRate ?: existing.expectedReturnRate,
                    opportunityCostRate = opportunityCostRate ?: existing.opportunityCostRate
                )
                assetRepository.updateAsset(updated)
                onMessage("Asset \"$name\" updated successfully.")
                onSuccess?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to update asset")
            } finally {
                isUpdateAssetInFlight.set(false)
                _isSubmittingAsset.value = false
            }
        }
    }

    fun updateAssetMarketRate(
        assetId: Long,
        newRate: Double,
        onSuccess: () -> Unit = {}
    ) {
        if (!newRate.isFinite() || newRate <= 0.0) {
            onMessage("Market rate must be greater than zero.")
            return
        }
        if (!isMarketRateInFlight.compareAndSet(false, true)) return
        _isUpdatingMarketRate.value = true
        coroutineScope.launch {
            try {
                assetRepository.updateMarketRate(assetId, newRate)
                onMessage("Market rate updated.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to update market rate")
            } finally {
                isMarketRateInFlight.set(false)
                _isUpdatingMarketRate.value = false
            }
        }
    }

    fun disposeAsset(
        assetId: Long,
        disposalType: String = "SOLD",
        grossSalePrice: Double = 0.0,
        sellingFees: Double = 0.0,
        destinationAccountId: Long? = null,
        notes: String = "",
        onSuccess: () -> Unit = {}
    ) {
        if (!disposalInFlight.compareAndSet(false, true)) return
        _isDisposingAsset.value = true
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
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to record disposal")
            } finally {
                disposalInFlight.set(false)
                _isDisposingAsset.value = false
            }
        }
    }

    fun approveDepreciation(schedule: DepreciationScheduleEntity) {
        if (!depreciationInFlight.compareAndSet(false, true)) return
        _isPostingDepreciation.value = true
        coroutineScope.launch {
            try {
                val expenseAccountId = resolveDepreciationExpenseAccountId()
                val result = postDepreciationSchedule(schedule, expenseAccountId)
                if (result == null) {
                    onMessage("Depreciation period was already posted.")
                } else {
                    val baseMsg = "Depreciation posted for ${result.first}."
                    onMessage(
                        if (result.second != null) "$baseMsg Warning: ${result.second}" else baseMsg
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to post depreciation")
            } finally {
                depreciationInFlight.set(false)
                _isPostingDepreciation.value = false
            }
        }
    }

    fun approveAllPendingDepreciation(schedules: List<DepreciationScheduleEntity>) {
        if (!depreciationInFlight.compareAndSet(false, true)) return
        _isPostingDepreciation.value = true
        coroutineScope.launch {
            try {
                var count = 0
                var reserveWarnings = 0
                val expenseAccountId = resolveDepreciationExpenseAccountId()
                schedules.sortedBy { it.periodIndex }.forEach { schedule ->
                    val result = postDepreciationSchedule(schedule, expenseAccountId)
                    if (result != null) {
                        count++
                        if (result.second != null) reserveWarnings++
                    }
                }
                val suffix = if (reserveWarnings > 0) {
                    " ($reserveWarnings sinking-fund reserve transfer(s) failed to allocate.)"
                } else {
                    ""
                }
                onMessage("Successfully posted $count pending depreciation period(s).$suffix")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to post all depreciation periods")
            } finally {
                depreciationInFlight.set(false)
                _isPostingDepreciation.value = false
            }
        }
    }

    private suspend fun resolveDepreciationExpenseAccountId(): Long {
        val existingExpense = accountRepository.getAccountByNameAndTypeIncludingArchived(
            name = "Depreciation Expense",
            type = AccountType.EXPENSE
        )
        if (existingExpense != null) {
            if (!existingExpense.isActive) {
                accountRepository.restoreAccount(existingExpense)
            }
            return existingExpense.id
        }
        return accountRepository.createAccount(
            name = "Depreciation Expense",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
    }

    /**
     * Posts non-cash depreciation atomically, then attempts the optional sinking-fund envelope
     * reserve allocation separately so insufficient pool liquidity warns instead of rolling back.
     * Returns null if the schedule was already executed concurrently.
     */
    private suspend fun postDepreciationSchedule(
        schedule: DepreciationScheduleEntity,
        expenseAccountId: Long
    ): Pair<String, String?>? {
        val asset = assetRepository.getAssetById(schedule.assetId)
            ?: throw IllegalArgumentException("Asset not found")
        if (asset.status != AssetStatus.ACTIVE) {
            throw IllegalStateException("Cannot post depreciation for disposed asset '${asset.assetName}'.")
        }

        val description = "Monthly Depreciation: ${asset.assetName} (Month ${schedule.periodIndex})"
        var posted = false

        assetRepository.executeAtomically {
            val freshSchedule = assetRepository.getScheduleById(schedule.id)
            if (freshSchedule == null || freshSchedule.isExecuted) {
                return@executeAtomically
            }
            val journalId = transactionRepository.recordExpense(
                amount = freshSchedule.depreciationAmount,
                fromAccountId = asset.accountId,
                categoryAccountId = expenseAccountId,
                description = description,
                linkedAssetId = asset.id,
                timestamp = freshSchedule.periodTimestamp,
                sourceType = SourceType.DEPRECIATION
            )

            assetRepository.markScheduleExecuted(freshSchedule.id, journalId)
            posted = true
        }
        if (!posted) return null

        var reserveWarning: String? = null
        if (asset.reserveEnvelopeId != null && envelopeRepository != null) {
            try {
                envelopeRepository.allocateFunds(
                    envelopeId = asset.reserveEnvelopeId,
                    amount = schedule.depreciationAmount,
                    notes = "Depreciation Sinking Fund: ${asset.assetName}",
                    enforcePoolLimit = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reserveWarning =
                    "Sinking-fund reserve transfer failed (${e.message ?: "unexpected error"})."
            }
        }
        return asset.assetName to reserveWarning
    }

    fun observeAssetMaintenanceHistory(assetId: Long): Flow<List<JournalWithLegs>> =
        transactionRepository.observeTransactionsForAsset(assetId)

    fun observeAssetWithSchedules(assetId: Long): Flow<AssetWithSchedules?> =
        assetRepository.observeAssetWithSchedules(assetId)

    fun observeAssetBookValueById(assetId: Long) =
        assetRepository.observeAssetBookValueById(assetId)

    fun observeSinkingFundBasket(assetId: Long) =
        assetRepository.observeSinkingFundBasket(assetId)
}
