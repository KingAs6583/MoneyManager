package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.TransactionRunner
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.AssetDao
import com.fidluc.moneymanager.data.database.dao.DebtLoanDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.AssetWithSchedules
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.database.model.SinkingFundBasketSummaryTuple
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * Repository for capitalized physical assets, "The Gold Rule" frictional sunk cost tracking,
 * and scheduled amortization reviews.
 */
class AssetRepository(
    private val assetDao: AssetDao,
    private val ledgerDao: LedgerDao? = null,
    private val accountDao: AccountDao? = null,
    private val debtLoanDao: DebtLoanDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val transactionRunner: TransactionRunner? = null
) {

    private suspend fun <T> runInTransaction(block: suspend () -> T): T =
        transactionRunner?.run(block) ?: block()

    suspend fun <T> executeAtomically(block: suspend () -> T): T =
        runInTransaction(block)

    fun observeActiveAssets(): Flow<List<AssetHoldingEntity>> =
        assetDao.observeAssetsByStatus(AssetStatus.ACTIVE).distinctUntilChanged()

    fun observeActiveUnarchivedAssets(): Flow<List<AssetHoldingEntity>> =
        assetDao.observeActiveUnarchivedAssets().distinctUntilChanged()

    fun observeAssetBookValues(): Flow<List<AssetBookValueTuple>> =
        assetDao.observeAssetBookValues().distinctUntilChanged()

    fun observeDisposedAssets(): Flow<List<AssetHoldingEntity>> =
        assetDao.observeDisposedAssets().distinctUntilChanged()

    fun observeAssetWithSchedules(assetId: Long): Flow<AssetWithSchedules?> =
        assetDao.observeAssetWithSchedules(assetId).distinctUntilChanged()

    fun observeAssetByReserveEnvelopeId(envelopeId: Long): Flow<AssetHoldingEntity?> =
        assetDao.observeAssetByReserveEnvelopeId(envelopeId).distinctUntilChanged()

    fun observeAssetWithSchedulesByReserveEnvelopeId(envelopeId: Long): Flow<AssetWithSchedules?> =
        assetDao.observeAssetWithSchedulesByReserveEnvelopeId(envelopeId).distinctUntilChanged()

    fun observeAssetByAccountId(accountId: Long): Flow<AssetHoldingEntity?> =
        assetDao.observeAssetByAccountId(accountId).distinctUntilChanged()

    suspend fun getAssetByAccountId(accountId: Long): AssetHoldingEntity? =
        withContext(ioDispatcher) {
            assetDao.getAssetByAccountId(accountId)
        }

    fun observePendingDepreciation(upToTimestamp: Long = System.currentTimeMillis()): Flow<List<DepreciationScheduleEntity>> =
        assetDao.observePendingSchedules(upToTimestamp).distinctUntilChanged()

    fun observeSinkingFundBasket(assetId: Long): Flow<SinkingFundBasketSummaryTuple> =
        assetDao.observeSinkingFundBasket(assetId).distinctUntilChanged()

    fun observeSinkingFundPositions(assetId: Long): Flow<List<InvestmentPositionEntity>> =
        assetDao.observeSinkingFundPositions(assetId).distinctUntilChanged()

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
        expectedReturnRate: Double = 0.0,
        opportunityCostRate: Double = 0.0,
        includeInNetWorth: Boolean = true,
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        runInTransaction {
            val unitRate = if (quantity > 0.0) purchaseCost / quantity else purchaseCost
            val assetId = assetDao.insertAsset(
                AssetHoldingEntity(
                    accountId = accountId,
                    assetName = assetName.toStandardizedName(),
                    category = category,
                    purchaseDate = purchaseDate,
                    purchaseCost = purchaseCost,
                    frictionalCost = frictionalCost,
                    salvageValue = salvageValue,
                    usefulLifeMonths = usefulLifeMonths,
                    depreciationMethod = depreciationMethod,
                    quantity = quantity,
                    unit = unit,
                    unitPrice = unitRate,
                    currentMarketRate = unitRate,
                    purity = purity,
                    reserveEnvelopeId = reserveEnvelopeId,
                    expectedReturnRate = expectedReturnRate,
                    opportunityCostRate = opportunityCostRate,
                    includeInNetWorth = includeInNetWorth,
                    notes = notes
                )
            )

            // Pre-compute monthly amortization schedules if useful life > 0
            val schedules = buildDepreciationSchedules(
                assetId = assetId,
                purchaseDate = purchaseDate,
                purchaseCost = purchaseCost,
                salvageValue = salvageValue,
                usefulLifeMonths = usefulLifeMonths,
                depreciationMethod = depreciationMethod
            )
            if (schedules.isNotEmpty()) {
                assetDao.insertSchedules(schedules)
            }

            assetId
        }
    }

    suspend fun getScheduleById(scheduleId: Long): DepreciationScheduleEntity? =
        withContext(ioDispatcher) {
            assetDao.getScheduleById(scheduleId)
        }

    suspend fun markScheduleExecuted(scheduleId: Long, journalId: Long) =
        withContext(ioDispatcher) {
            assetDao.markScheduleExecuted(scheduleId, journalId)
        }

    private fun buildDepreciationSchedules(
        assetId: Long,
        purchaseDate: Long,
        purchaseCost: Double,
        salvageValue: Double,
        usefulLifeMonths: Int,
        depreciationMethod: DepreciationMethod
    ): List<DepreciationScheduleEntity> {
        val isStraightOrEqual = depreciationMethod == DepreciationMethod.STRAIGHT_LINE ||
                depreciationMethod == DepreciationMethod.SINKING_FUND ||
                depreciationMethod == DepreciationMethod.ANNUITY
        val isReducingBalance = depreciationMethod == DepreciationMethod.REDUCING_BALANCE
        if (usefulLifeMonths <= 0 || (!isStraightOrEqual && !isReducingBalance)) return emptyList()

        val schedules = ArrayList<DepreciationScheduleEntity>(usefulLifeMonths)
        val calendar = java.util.Calendar.getInstance().apply { timeInMillis = purchaseDate }

        if (isReducingBalance) {
            if (purchaseCost <= 0.0 || purchaseCost <= salvageValue) return emptyList()
            val clampedSalvage = salvageValue.coerceAtLeast(0.0)
            // Exact WDV monthly rate from salvage value, falling back to 20% p.a. when salvage == 0.
            val monthlyRate = if (clampedSalvage > 0.0) {
                1.0 - Math.pow(clampedSalvage / purchaseCost, 1.0 / usefulLifeMonths.toDouble())
            } else {
                1.0 - Math.pow(0.80, 1.0 / 12.0)
            }
            var remainingBook = purchaseCost
            var accumulated = 0.0

            for (i in 1..usefulLifeMonths) {
                val periodAmount = if (i == usefulLifeMonths) {
                    com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                        (remainingBook - clampedSalvage).coerceAtLeast(0.0)
                    )
                } else {
                    val raw = remainingBook * monthlyRate
                    val maxAllowed = (remainingBook - clampedSalvage).coerceAtLeast(0.0)
                    com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                        raw.coerceAtMost(maxAllowed)
                    )
                }
                accumulated =
                    com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(accumulated + periodAmount)
                remainingBook = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                    (purchaseCost - accumulated).coerceAtLeast(clampedSalvage)
                )
                calendar.add(java.util.Calendar.MONTH, 1)
                if (periodAmount > 0.0) {
                    schedules.add(
                        DepreciationScheduleEntity(
                            assetId = assetId,
                            periodIndex = i,
                            periodTimestamp = calendar.timeInMillis,
                            depreciationAmount = periodAmount,
                            accumulatedDepreciation = accumulated,
                            bookValue = remainingBook
                        )
                    )
                }
            }
            return schedules
        }

        val depreciableAmount = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
            (purchaseCost - salvageValue).coerceAtLeast(0.0)
        )
        val baseMonthly =
            com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(depreciableAmount / usefulLifeMonths)

        var accumulated = 0.0

        for (i in 1..usefulLifeMonths) {
            val periodAmount = if (i == usefulLifeMonths) {
                com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                    (depreciableAmount - accumulated).coerceAtLeast(0.0)
                )
            } else {
                baseMonthly
            }
            accumulated =
                com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(accumulated + periodAmount)
            calendar.add(java.util.Calendar.MONTH, 1)
            val bookValue = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                (purchaseCost - accumulated).coerceAtLeast(salvageValue)
            )
            schedules.add(
                DepreciationScheduleEntity(
                    assetId = assetId,
                    periodIndex = i,
                    periodTimestamp = calendar.timeInMillis,
                    depreciationAmount = periodAmount,
                    accumulatedDepreciation = accumulated,
                    bookValue = bookValue
                )
            )
        }
        return schedules
    }

    /**
     * Returns true when [assetId] is ACTIVE, has no executed depreciation schedules, and its
     * capitalization journal (if any) has a single funding credit leg that can be adjusted safely.
     */
    suspend fun canEditPurchaseCost(assetId: Long): Boolean = withContext(ioDispatcher) {
        val asset = assetDao.getAssetById(assetId) ?: return@withContext false
        if (asset.status != AssetStatus.ACTIVE) return@withContext false
        if (assetDao.getExecutedScheduleCount(assetId) > 0) return@withContext false
        val capJournal = ledgerDao?.getCapitalizationJournalForAccount(asset.accountId, assetId)
            ?: return@withContext true
        val creditLegs = capJournal.legs.filter { it.entryType == EntryType.CREDIT }
        val hasAssetDebit = capJournal.legs.any {
            it.accountId == asset.accountId && it.entryType == EntryType.DEBIT
        }
        creditLegs.size == 1 && hasAssetDebit
    }

    suspend fun canEditPurchaseDate(assetId: Long): Boolean = withContext(ioDispatcher) {
        val asset = assetDao.getAssetById(assetId) ?: return@withContext false
        asset.status == AssetStatus.ACTIVE && assetDao.getExecutedScheduleCount(assetId) == 0
    }

    suspend fun getLinkedLoanIdForAsset(assetId: Long): Long? = withContext(ioDispatcher) {
        val dDao = debtLoanDao ?: return@withContext null
        val asset = assetDao.getAssetById(assetId) ?: return@withContext null
        val capJournal = ledgerDao?.getCapitalizationJournalForAccount(asset.accountId, assetId)
        val creditLegs = capJournal?.legs?.filter { it.entryType == EntryType.CREDIT }
            ?: return@withContext null
        for (leg in creditLegs) {
            val debt = dDao.getDebtLoanByAccountId(leg.accountId)
            if (debt != null) return@withContext debt.id
        }
        null
    }

    suspend fun updateAsset(asset: AssetHoldingEntity) = withContext(ioDispatcher) {
        runInTransaction {
            val existing = assetDao.getAssetById(asset.id)
            val stdName = asset.assetName.toStandardizedName()
            val roundedNewCost =
                com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(asset.purchaseCost)
            val costChanged = existing != null &&
                    kotlin.math.abs(roundedNewCost - existing.purchaseCost) > 0.001
            val purchaseDateChanged = existing != null &&
                    existing.purchaseDate != asset.purchaseDate

            if (costChanged) {
                require(canEditPurchaseCost(asset.id)) {
                    "Purchase cost is locked because depreciation, disposal, or split financing entries exist."
                }
                require(roundedNewCost > 0.0) { "Purchase cost must be positive" }
            }
            if (purchaseDateChanged) {
                require(canEditPurchaseDate(asset.id)) {
                    "Purchase date is locked because depreciation entries or disposal exist."
                }
            }

            if ((costChanged || purchaseDateChanged) && ledgerDao != null) {
                val capJournal =
                    ledgerDao.getCapitalizationJournalForAccount(existing.accountId, existing.id)
                if (capJournal != null) {
                    val existingCreditLegs = capJournal.legs.filter {
                        it.entryType == EntryType.CREDIT
                    }
                    val updatedLegs = if (costChanged) {
                        val otherDebits = capJournal.legs
                            .filter { it.entryType == EntryType.DEBIT && it.accountId != existing.accountId }
                            .sumOf { it.amount }
                        val newCreditTotal =
                            com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                                roundedNewCost + otherDebits
                            )
                        capJournal.legs.map { leg ->
                            when {
                                leg.entryType == EntryType.DEBIT && leg.accountId == existing.accountId ->
                                    leg.copy(amount = roundedNewCost)

                                leg.entryType == EntryType.CREDIT ->
                                    leg.copy(amount = newCreditTotal)

                                else -> leg
                            }
                        }
                    } else {
                        capJournal.legs
                    }
                    val updatedJournal = capJournal.journal.copy(
                        description = if (costChanged) "Acquisition & Capitalization: $stdName" else capJournal.journal.description,
                        timestamp = if (purchaseDateChanged) asset.purchaseDate else capJournal.journal.timestamp
                    )
                    ledgerDao.updateBalancedTransaction(
                        journalId = capJournal.journal.id,
                        journal = updatedJournal,
                        legs = updatedLegs
                    )
                    if (costChanged && existingCreditLegs.isNotEmpty() && debtLoanDao != null) {
                        val otherDebits = capJournal.legs
                            .filter { it.entryType == EntryType.DEBIT && it.accountId != existing.accountId }
                            .sumOf { it.amount }
                        val newCreditTotal =
                            com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                                roundedNewCost + otherDebits
                            )
                        for (oldLeg in existingCreditLegs) {
                            val delta =
                                com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                                    newCreditTotal - oldLeg.amount
                                )
                            if (kotlin.math.abs(delta) > 0.0001) {
                                val debt = debtLoanDao.getDebtLoanByAccountId(oldLeg.accountId)
                                if (debt != null) {
                                    val newPrincipal =
                                        com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                                            (debt.principalAmount + delta).coerceAtLeast(0.0)
                                        )
                                    val newStatus = if (debt.status == DebtStatus.DEFAULTED) {
                                        DebtStatus.DEFAULTED
                                    } else {
                                        val bal =
                                            com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                                                debtLoanDao.getOutstandingBalance(oldLeg.accountId)
                                            )
                                        if (kotlin.math.abs(bal) <= 0.005) DebtStatus.SETTLED else DebtStatus.ACTIVE
                                    }
                                    debtLoanDao.updateDebtLoan(
                                        debt.copy(
                                            principalAmount = newPrincipal,
                                            status = newStatus,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                        }
                    }
                    if (purchaseDateChanged && debtLoanDao != null) {
                        for (oldLeg in existingCreditLegs) {
                            val linkedDebt = debtLoanDao.getDebtLoanByAccountId(oldLeg.accountId)
                            if (linkedDebt != null &&
                                linkedDebt.assetId == asset.id &&
                                linkedDebt.startDate == existing.purchaseDate
                            ) {
                                debtLoanDao.updateDebtLoan(
                                    linkedDebt.copy(
                                        startDate = asset.purchaseDate,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    }
                }
            }

            val unitRate =
                if (asset.quantity > 0.0) roundedNewCost / asset.quantity else roundedNewCost
            val shouldSyncMarketRate = existing != null &&
                    kotlin.math.abs(existing.currentMarketRate - existing.unitPrice) < 0.001
            val finalAsset = asset.copy(
                assetName = stdName,
                purchaseCost = roundedNewCost,
                unitPrice = if (costChanged) unitRate else asset.unitPrice,
                currentMarketRate = if (costChanged && shouldSyncMarketRate) unitRate else asset.currentMarketRate,
                notes = asset.notes.trim(),
                updatedAt = System.currentTimeMillis()
            )
            assetDao.updateAsset(finalAsset)

            val canRegenSchedules = assetDao.getExecutedScheduleCount(asset.id) == 0

            if (costChanged ||
                ((purchaseDateChanged || (existing != null && (
                        existing.salvageValue != finalAsset.salvageValue ||
                                existing.usefulLifeMonths != finalAsset.usefulLifeMonths ||
                                existing.depreciationMethod != finalAsset.depreciationMethod
                        ))) && canRegenSchedules)
            ) {
                assetDao.deletePendingSchedulesByAssetId(asset.id)
                val newSchedules = buildDepreciationSchedules(
                    assetId = finalAsset.id,
                    purchaseDate = finalAsset.purchaseDate,
                    purchaseCost = finalAsset.purchaseCost,
                    salvageValue = finalAsset.salvageValue,
                    usefulLifeMonths = finalAsset.usefulLifeMonths,
                    depreciationMethod = finalAsset.depreciationMethod
                )
                if (newSchedules.isNotEmpty()) {
                    assetDao.insertSchedules(newSchedules)
                }
            }

            val account = accountDao?.getAccountById(asset.accountId)
            if (account != null) {
                val nameChanged =
                    existing != null && !existing.assetName.equals(stdName, ignoreCase = true)
                val targetAccountName = if (nameChanged) {
                    val existingNames = accountDao.getAllAccounts()
                        .filter { it.id != account.id }
                        .map { it.name.lowercase() }
                        .toSet()
                    var uniqueName = stdName
                    var suffix = 2
                    while (uniqueName.lowercase() in existingNames) {
                        uniqueName = "$stdName ($suffix)"
                        suffix++
                    }
                    uniqueName
                } else {
                    account.name
                }
                accountDao.updateAccount(
                    account.copy(
                        name = targetAccountName,
                        notes = asset.notes.trim(),
                        includeInNetWorth = asset.includeInNetWorth,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun deleteAsset(asset: AssetHoldingEntity) = withContext(ioDispatcher) {
        runInTransaction {
            assetDao.deleteAsset(asset)
            val linkedAcc = accountDao?.getAccountById(asset.accountId)
            if (linkedAcc != null) {
                accountDao.updateAccount(
                    linkedAcc.copy(
                        isActive = false,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    /**
     * Capitalize a physical asset with optional financing split (Down payment + Loan)
     * and The Gold Rule frictional expense tracking.
     */
    suspend fun capitalizeAssetWithFinancing(
        assetName: String,
        category: AssetCategory,
        purchaseDate: Long = System.currentTimeMillis(),
        purchaseCost: Double,
        frictionalCost: Double = 0.0,
        salvageValue: Double = 0.0,
        usefulLifeMonths: Int,
        depreciationMethod: DepreciationMethod = DepreciationMethod.STRAIGHT_LINE,
        quantity: Double = 1.0,
        unit: String = "UNITS",
        purity: String = "",
        reserveEnvelopeId: Long? = null,
        expectedReturnRate: Double = 0.0,
        opportunityCostRate: Double = 0.0,
        includeInNetWorth: Boolean = true,
        notes: String = "",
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
        loanEmiAmount: Double? = null
    ): Long = withContext(ioDispatcher) {
        runInTransaction {
            require(purchaseCost.isFinite() && purchaseCost >= 0.0) {
                "Purchase cost must be finite and non-negative: $purchaseCost"
            }
            require(frictionalCost.isFinite() && frictionalCost >= 0.0) {
                "Frictional cost must be finite and non-negative: $frictionalCost"
            }
            require(salvageValue.isFinite() && salvageValue >= 0.0) {
                "Salvage value must be finite and non-negative: $salvageValue"
            }
            require(downPaymentAmount.isFinite() && downPaymentAmount >= 0.0) {
                "Down payment must be finite and non-negative: $downPaymentAmount"
            }
            require(financedAmount.isFinite() && financedAmount >= 0.0) {
                "Financed amount must be finite and non-negative: $financedAmount"
            }
            val roundedPurchaseCost = FinancialMathUtils.roundFiat(purchaseCost)
            val roundedFrictionalCost = FinancialMathUtils.roundFiat(frictionalCost)
            val roundedSalvageValue = FinancialMathUtils.roundFiat(salvageValue)
            val roundedDownPayment = FinancialMathUtils.roundFiat(downPaymentAmount)
            val roundedFinanced = FinancialMathUtils.roundFiat(financedAmount)
            val accDao = accountDao
                ?: throw IllegalStateException("AccountDao required for capitalized asset creation")

            val stdAssetName = assetName.toStandardizedName()

            val existingAssetNames = accDao.getAllAccounts()
                .map { it.name.lowercase() }
                .toSet()
            var uniqueAccountName = stdAssetName
            var suffix = 2
            while (uniqueAccountName.lowercase() in existingAssetNames) {
                uniqueAccountName = "$stdAssetName ($suffix)"
                suffix++
            }

            // 1. Create the Asset Account
            val assetAccountId = accDao.insertAccount(
                AccountEntity(
                    name = uniqueAccountName,
                    type = AccountType.ASSET,
                    subType = AccountSubType.PHYSICAL_ASSET,
                    includeInNetWorth = includeInNetWorth
                )
            )

            // 2. Register the Asset Holding with Schedules
            val assetId = registerAssetWithSchedules(
                accountId = assetAccountId,
                assetName = stdAssetName,
                category = category,
                purchaseDate = purchaseDate,
                purchaseCost = roundedPurchaseCost,
                frictionalCost = roundedFrictionalCost,
                salvageValue = roundedSalvageValue,
                usefulLifeMonths = usefulLifeMonths,
                depreciationMethod = depreciationMethod,
                quantity = quantity,
                unit = unit,
                purity = purity,
                reserveEnvelopeId = reserveEnvelopeId,
                expectedReturnRate = expectedReturnRate,
                opportunityCostRate = opportunityCostRate,
                includeInNetWorth = includeInNetWorth,
                notes = notes
            )

            // 3. Post Double-Entry Journal Entry if not opening balance
            if (!isOpeningBalance && ledgerDao != null) {
                val legs = mutableListOf<LedgerEntryEntity>()

                // Debit Asset with base cost
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = assetAccountId,
                        amount = roundedPurchaseCost,
                        entryType = EntryType.DEBIT,
                        notes = "Capitalized Asset Cost"
                    )
                )

                // The Gold Rule: Debit Frictional Cost if > 0
                if (roundedFrictionalCost > 0.0) {
                    val frictionalAccountId = SystemCategoryProvisioner.ensureSystemCategory(
                        accountDao = accDao,
                        parentName = SystemCategoryProvisioner.PARENT_ASSET_CAPITAL_EXPENSE,
                        childName = "Frictional & Acquisition Expenses",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                    legs.add(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = frictionalAccountId,
                            amount = roundedFrictionalCost,
                            entryType = EntryType.DEBIT,
                            notes = "Sunk / Acquisition Costs"
                        )
                    )
                }

                // Credit Down Payment Account
                if (roundedDownPayment > 0.0 && downPaymentAccountId != null) {
                    legs.add(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = downPaymentAccountId,
                            amount = roundedDownPayment,
                            entryType = EntryType.CREDIT,
                            notes = "Down payment"
                        )
                    )
                }

                // Credit Financed / Loan Account
                if (roundedFinanced > 0.0) {
                    require(loanInterestRate.isFinite() && loanInterestRate >= 0.0) {
                        "Loan interest rate must be a finite non-negative number."
                    }
                    require(loanEmiAmount == null || (loanEmiAmount.isFinite() && loanEmiAmount >= 0.0)) {
                        "Loan EMI amount must be a finite non-negative number."
                    }
                    var financedExistingLoan = false
                    val targetLoanAccountId: Long = loanAccountId
                        ?.also { existingLoanAccId ->
                            val dDao = debtLoanDao
                                ?: throw IllegalStateException(
                                    "DebtLoanDao is required to finance an existing loan account."
                                )
                            val existingLoan = dDao.getDebtLoanByAccountId(existingLoanAccId)
                                ?: throw IllegalArgumentException(
                                    "Selected loan account does not have an associated debt record."
                                )
                            dDao.updateDebtLoan(
                                existingLoan.copy(
                                    assetId = existingLoan.assetId ?: assetId,
                                    principalAmount = FinancialMathUtils.roundFiat(
                                        existingLoan.principalAmount + roundedFinanced
                                    ),
                                    status = DebtStatus.ACTIVE,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                            financedExistingLoan = true
                        }
                        ?: if (loanCounterpartyName.isNotBlank() && debtLoanDao != null) {
                            val stdCounterparty = loanCounterpartyName.toStandardizedName()
                            val baseLoanName = if (stdAssetName.isNotBlank()) {
                                "Loan: $stdCounterparty - $stdAssetName"
                            } else {
                                "Loan: $stdCounterparty"
                            }
                            var loanAccountName = baseLoanName
                            var loanSuffix = 2
                            val existingAccountNames = accDao.getAllAccounts()
                                .map { it.name.lowercase() }
                                .toSet()
                            while (loanAccountName.lowercase() in existingAccountNames) {
                                loanAccountName = "$baseLoanName ($loanSuffix)"
                                loanSuffix++
                            }
                            val newAccId = accDao.insertAccount(
                                AccountEntity(
                                    name = loanAccountName,
                                    type = AccountType.LIABILITY,
                                    subType = AccountSubType.LOAN
                                )
                            )
                            debtLoanDao.insertDebtLoan(
                                DebtLoanEntity(
                                    accountId = newAccId,
                                    assetId = assetId,
                                    counterpartyName = stdCounterparty,
                                    debtType = DebtType.FORMAL_LOAN,
                                    principalAmount = roundedFinanced,
                                    interestRate = loanInterestRate.coerceAtLeast(0.0),
                                    interestType = loanInterestType,
                                    tenureMonths = loanTenureMonths?.takeIf { it > 0 },
                                    paymentDueDay = loanPaymentDueDay?.takeIf { it in 1..31 },
                                    emiAmount = loanEmiAmount?.takeIf { it > 0.0 }
                                        ?.let(FinancialMathUtils::roundFiat),
                                    startDate = purchaseDate,
                                    notes = "Financing for $stdAssetName"
                                )
                            )
                            newAccId
                        } else {
                            downPaymentAccountId
                                ?: throw IllegalArgumentException("Funding source required for financed amount")
                        }

                    legs.add(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = targetLoanAccountId,
                            amount = roundedFinanced,
                            entryType = EntryType.CREDIT,
                            postingTag = if (financedExistingLoan) {
                                com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.ASSET_FINANCED_LOAN_PRINCIPAL
                            } else {
                                null
                            },
                            notes = "Financed principal"
                        )
                    )
                }

                val totalDebits =
                    FinancialMathUtils.roundFiat(roundedPurchaseCost + roundedFrictionalCost)
                val totalCredits =
                    legs.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }

                // If user did not cover full purchase cost via down payment + loan splits, allocate remainder from funding account
                val remainingToFund = FinancialMathUtils.roundFiat(totalDebits - totalCredits)
                if (remainingToFund > 0.0001 && downPaymentAccountId != null) {
                    legs.add(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = downPaymentAccountId,
                            amount = remainingToFund,
                            entryType = EntryType.CREDIT,
                            notes = "Asset Purchase Funding"
                        )
                    )
                }

                val journal = JournalEntryEntity(
                    timestamp = purchaseDate,
                    description = "Acquisition & Capitalization: $stdAssetName",
                    sourceType = SourceType.MANUAL,
                    linkedAssetId = assetId
                )

                ledgerDao.insertBalancedTransaction(journal, legs)
            } else if (isOpeningBalance && ledgerDao != null && roundedPurchaseCost > 0.0) {
                val allAccounts = accDao.getAllAccounts()
                val equityAccount = allAccounts.firstOrNull {
                    it.type == AccountType.EQUITY && it.name.contains(
                        "Opening Balances Equity",
                        ignoreCase = true
                    )
                } ?: allAccounts.firstOrNull { it.type == AccountType.EQUITY }
                val equityAccountId = equityAccount?.id ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Opening Balances Equity",
                        type = AccountType.EQUITY,
                        subType = AccountSubType.CAPITAL
                    )
                )
                val journal = JournalEntryEntity(
                    timestamp = purchaseDate,
                    description = "Opening Balance: $stdAssetName",
                    sourceType = SourceType.MANUAL,
                    linkedAssetId = assetId
                )
                val legs = listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = assetAccountId,
                        amount = roundedPurchaseCost,
                        entryType = EntryType.DEBIT,
                        notes = "Opening balance capitalized asset"
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = equityAccountId,
                        amount = roundedPurchaseCost,
                        entryType = EntryType.CREDIT,
                        notes = "Opening balance equity credit"
                    )
                )
                ledgerDao.insertBalancedTransaction(journal, legs)
            }

            assetId
        }
    }

    /**
     * Dispose / Liquidate / Scrap a physical asset with double-entry precision.
     * Clears net book value from the asset account, deposits net proceeds,
     * and recognizes realized gain or loss.
     */
    suspend fun disposeAsset(
        assetId: Long,
        disposalType: String = "SOLD",
        saleDate: Long = System.currentTimeMillis(),
        grossSalePrice: Double = 0.0,
        sellingFees: Double = 0.0,
        destinationAccountId: Long? = null,
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        runInTransaction {
            require(grossSalePrice.isFinite() && grossSalePrice >= 0.0) {
                "Gross sale price must be finite and non-negative: $grossSalePrice"
            }
            require(sellingFees.isFinite() && sellingFees >= 0.0) {
                "Selling fees must be finite and non-negative: $sellingFees"
            }
            val roundedGrossSale = FinancialMathUtils.roundFiat(grossSalePrice)
            val roundedSellingFees = FinancialMathUtils.roundFiat(sellingFees)
            val asset = assetDao.getAssetById(assetId)
                ?: throw IllegalArgumentException("Asset not found: $assetId")
            require(asset.status == AssetStatus.ACTIVE) {
                "Asset is already disposed (${asset.status})."
            }
            val accDao =
                accountDao ?: throw IllegalStateException("AccountDao required for asset disposal")
            val lDao =
                ledgerDao ?: throw IllegalStateException("LedgerDao required for asset disposal")

            val accumulatedDepreciation = assetDao.getAccumulatedDepreciation(assetId)
            val remainingBookValue = FinancialMathUtils.roundFiat(
                (asset.purchaseCost - accumulatedDepreciation).coerceAtLeast(0.0)
            )
            val isNoProceedsDisposal = disposalType == "SCRAPPED" || disposalType == "DONATED"
            if (isNoProceedsDisposal && roundedSellingFees > 0.0 && destinationAccountId == null) {
                throw IllegalArgumentException(
                    "Funding account is required when disposal fees are positive."
                )
            }
            val effectiveSellingFees = roundedSellingFees
            val signedNetProceeds = if (isNoProceedsDisposal) {
                FinancialMathUtils.roundFiat(-effectiveSellingFees)
            } else {
                FinancialMathUtils.roundFiat(roundedGrossSale - effectiveSellingFees)
            }

            val legs = mutableListOf<LedgerEntryEntity>()

            // 1. Credit Asset Account to relieve remaining book value
            if (remainingBookValue > 0.0) {
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = asset.accountId,
                        amount = remainingBookValue,
                        entryType = EntryType.CREDIT,
                        notes = "Relieve Book Value ($disposalType)"
                    )
                )
            }

            // 2. Debit Destination Account with positive proceeds, or Credit funding account when fees exceed proceeds
            if (signedNetProceeds > 0.0) {
                val destAccountId = requireNotNull(destinationAccountId) {
                    "Destination account is required when net proceeds are positive."
                }
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = destAccountId,
                        amount = signedNetProceeds,
                        entryType = EntryType.DEBIT,
                        notes = "Net Sale Proceeds"
                    )
                )
            } else if (signedNetProceeds < 0.0) {
                val fundingAccountId = requireNotNull(destinationAccountId) {
                    "Funding account is required when selling fees exceed gross sale proceeds."
                }
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = fundingAccountId,
                        amount = kotlin.math.abs(signedNetProceeds),
                        entryType = EntryType.CREDIT,
                        notes = "Net Disposal Outflow (Fees Exceed Proceeds)"
                    )
                )
            }

            // 3. Debit Selling Fees if > 0
            if (effectiveSellingFees > 0.0) {
                val feeAccId = SystemCategoryProvisioner.ensureSystemCategory(
                    accountDao = accDao,
                    parentName = SystemCategoryProvisioner.PARENT_ASSET_CAPITAL_EXPENSE,
                    childName = "Asset Disposal & Selling Fees",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeAccId,
                        amount = effectiveSellingFees,
                        entryType = EntryType.DEBIT,
                        notes = "Disposal Commission & Fees"
                    )
                )
            }

            // 4. Calculate Gain or Loss
            val totalDebitsSoFar =
                legs.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
            val totalCreditsSoFar =
                legs.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }
            val diff = FinancialMathUtils.roundFiat(totalDebitsSoFar - totalCreditsSoFar)

            if (diff > 0.0001) {
                // Net Gain -> Credit Income
                val gainAccId = SystemCategoryProvisioner.ensureSystemCategory(
                    accountDao = accDao,
                    parentName = SystemCategoryProvisioner.PARENT_ASSET_CAPITAL_INCOME,
                    childName = "Gain on Asset Disposal",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = gainAccId,
                        amount = diff,
                        entryType = EntryType.CREDIT,
                        notes = "Realized Gain on Disposal"
                    )
                )
            } else if (diff < -0.0001) {
                // Net Loss -> Debit Expense
                val lossAccId = SystemCategoryProvisioner.ensureSystemCategory(
                    accountDao = accDao,
                    parentName = SystemCategoryProvisioner.PARENT_ASSET_CAPITAL_EXPENSE,
                    childName = "Loss on Asset Disposal",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = lossAccId,
                        amount = kotlin.math.abs(diff),
                        entryType = EntryType.DEBIT,
                        notes = "Non-operating Capital Loss on Disposal ($disposalType) - book-value adjustment"
                    )
                )
            }

            val journal = JournalEntryEntity(
                timestamp = saleDate,
                description = "Disposal ($disposalType): ${asset.assetName}",
                sourceType = SourceType.MANUAL,
                linkedAssetId = asset.id
            )

            val journalId = if (legs.isNotEmpty()) {
                lDao.insertBalancedTransaction(journal, legs)
            } else 0L

            // Update Asset Status
            val newStatus = if (disposalType == "SCRAPPED" || disposalType == "DONATED") {
                AssetStatus.DEPRECIATED
            } else {
                AssetStatus.SOLD
            }
            assetDao.deletePendingSchedulesByAssetId(assetId)
            assetDao.updateAsset(
                asset.copy(
                    status = newStatus,
                    notes = (asset.notes + " " + notes).trim(),
                    updatedAt = System.currentTimeMillis()
                )
            )

            journalId
        }
    }
}
