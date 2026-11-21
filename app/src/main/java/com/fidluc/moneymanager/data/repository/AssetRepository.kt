package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.toStandardizedName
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
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SinkingFundBasketSummaryTuple
import com.fidluc.moneymanager.data.database.model.SourceType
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
    private val ledgerDao: LedgerDao? = null,
    private val accountDao: AccountDao? = null,
    private val debtLoanDao: DebtLoanDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeActiveAssets(): Flow<List<AssetHoldingEntity>> =
        assetDao.observeAssetsByStatus(AssetStatus.ACTIVE)

    fun observeAssetBookValues(): Flow<List<AssetBookValueTuple>> =
        assetDao.observeAssetBookValues()

    fun observeAssetWithSchedules(assetId: Long): Flow<AssetWithSchedules?> =
        assetDao.observeAssetWithSchedules(assetId)

    fun observeAssetByReserveEnvelopeId(envelopeId: Long): Flow<AssetHoldingEntity?> =
        assetDao.observeAssetByReserveEnvelopeId(envelopeId)

    fun observeAssetWithSchedulesByReserveEnvelopeId(envelopeId: Long): Flow<AssetWithSchedules?> =
        assetDao.observeAssetWithSchedulesByReserveEnvelopeId(envelopeId)

    fun observeAssetByAccountId(accountId: Long): Flow<AssetHoldingEntity?> =
        assetDao.observeAssetByAccountId(accountId)

    suspend fun getAssetByAccountId(accountId: Long): AssetHoldingEntity? =
        withContext(ioDispatcher) {
            assetDao.getAssetByAccountId(accountId)
        }

    fun observePendingDepreciation(upToTimestamp: Long = System.currentTimeMillis()): Flow<List<DepreciationScheduleEntity>> =
        assetDao.observePendingSchedules(upToTimestamp)

    fun observeSinkingFundBasket(assetId: Long): Flow<SinkingFundBasketSummaryTuple> =
        assetDao.observeSinkingFundBasket(assetId)

    fun observeSinkingFundPositions(assetId: Long): Flow<List<InvestmentPositionEntity>> =
        assetDao.observeSinkingFundPositions(assetId)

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
        val isAmortizing = depreciationMethod == DepreciationMethod.STRAIGHT_LINE ||
                depreciationMethod == DepreciationMethod.SINKING_FUND ||
                depreciationMethod == DepreciationMethod.ANNUITY
        if (usefulLifeMonths > 0 && isAmortizing) {
            val depreciableAmount = (purchaseCost - salvageValue).coerceAtLeast(0.0)
            val monthlyAmount = (depreciableAmount / usefulLifeMonths)
            val schedules = ArrayList<DepreciationScheduleEntity>(usefulLifeMonths)

            var accumulated = 0.0
            val calendar = java.util.Calendar.getInstance().apply { timeInMillis = purchaseDate }

            for (i in 1..usefulLifeMonths) {
                accumulated += monthlyAmount
                calendar.add(java.util.Calendar.MONTH, 1)
                val bookValue = (purchaseCost - accumulated).coerceAtLeast(salvageValue)
                schedules.add(
                    DepreciationScheduleEntity(
                        assetId = assetId,
                        periodIndex = i,
                        periodTimestamp = calendar.timeInMillis,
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
        val stdName = asset.assetName.toStandardizedName()
        assetDao.updateAsset(
            asset.copy(
                assetName = stdName,
                notes = asset.notes.trim()
            )
        )
        val account = accountDao?.getAccountById(asset.accountId)
        if (account != null) {
            accountDao.updateAccount(
                account.copy(
                    name = stdName,
                    notes = asset.notes.trim(),
                    includeInNetWorth = asset.includeInNetWorth
                )
            )
        }
    }

    suspend fun deleteAsset(asset: AssetHoldingEntity) = withContext(ioDispatcher) {
        assetDao.deleteAsset(asset)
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
        loanCounterpartyName: String = ""
    ): Long = withContext(ioDispatcher) {
        val accDao = accountDao
            ?: throw IllegalStateException("AccountDao required for capitalized asset creation")

        val stdAssetName = assetName.toStandardizedName()

        var uniqueAccountName = stdAssetName
        var suffix = 2
        while (accDao.getAccountByName(uniqueAccountName) != null) {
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
            purchaseCost = purchaseCost,
            frictionalCost = frictionalCost,
            salvageValue = salvageValue,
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
                    amount = purchaseCost,
                    entryType = EntryType.DEBIT,
                    notes = "Capitalized Asset Cost"
                )
            )

            // The Gold Rule: Debit Frictional Cost if > 0
            if (frictionalCost > 0.0) {
                val frictionalAccountId =
                    accDao.getAccountByName("Frictional & Acquisition Expenses")?.id
                        ?: accDao.insertAccount(
                            AccountEntity(
                                name = "Frictional & Acquisition Expenses",
                                type = AccountType.EXPENSE,
                                subType = AccountSubType.EXPENSE_CATEGORY
                            )
                        )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = frictionalAccountId,
                        amount = frictionalCost,
                        entryType = EntryType.DEBIT,
                        notes = "Sunk / Acquisition Costs"
                    )
                )
            }

            // Credit Down Payment Account
            if (downPaymentAmount > 0.0 && downPaymentAccountId != null) {
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = downPaymentAccountId,
                        amount = downPaymentAmount,
                        entryType = EntryType.CREDIT,
                        notes = "Down payment"
                    )
                )
            }

            // Credit Financed / Loan Account
            if (financedAmount > 0.0) {
                val targetLoanAccountId: Long = if (loanAccountId != null) {
                    loanAccountId
                } else if (loanCounterpartyName.isNotBlank() && debtLoanDao != null) {
                    val stdCounterparty = loanCounterpartyName.toStandardizedName()
                    val newAccId = accDao.insertAccount(
                        AccountEntity(
                            name = "Loan: $stdCounterparty",
                            type = AccountType.LIABILITY,
                            subType = AccountSubType.LOAN
                        )
                    )
                    debtLoanDao.insertDebtLoan(
                        DebtLoanEntity(
                            accountId = newAccId,
                            counterpartyName = stdCounterparty,
                            debtType = DebtType.FORMAL_LOAN,
                            principalAmount = financedAmount,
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
                        amount = financedAmount,
                        entryType = EntryType.CREDIT,
                        notes = "Financed principal"
                    )
                )
            }

            val totalDebits = purchaseCost + frictionalCost
            val totalCredits = legs.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }

            // If user did not split down payment/loan amounts but provided an account, allocate the full required sum
            if (kotlin.math.abs(totalDebits - totalCredits) > 0.0001 && downPaymentAccountId != null && totalCredits == 0.0) {
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = downPaymentAccountId,
                        amount = totalDebits,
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
        }

        assetId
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
        val asset = assetDao.getAssetById(assetId)
            ?: throw IllegalArgumentException("Asset not found: $assetId")
        val accDao =
            accountDao ?: throw IllegalStateException("AccountDao required for asset disposal")
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required for asset disposal")

        val accumulatedDepreciation = assetDao.getAccumulatedDepreciation(assetId)
        val remainingBookValue = (asset.purchaseCost - accumulatedDepreciation).coerceAtLeast(0.0)

        val netProceeds = if (disposalType == "SCRAPPED" || disposalType == "DONATED") {
            0.0
        } else {
            (grossSalePrice - sellingFees).coerceAtLeast(0.0)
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

        // 2. Debit Destination Account with net proceeds
        if (netProceeds > 0.0 && destinationAccountId != null) {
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

        // 3. Debit Selling Fees if > 0
        if (sellingFees > 0.0) {
            val feeAccId = accDao.getAccountByName("Asset Disposal & Selling Fees")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Asset Disposal & Selling Fees",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = sellingFees,
                    entryType = EntryType.DEBIT,
                    notes = "Disposal Commission & Fees"
                )
            )
        }

        // 4. Calculate Gain or Loss
        val totalDebitsSoFar = legs.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
        val totalCreditsSoFar = legs.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }
        val diff = totalDebitsSoFar - totalCreditsSoFar

        if (diff > 0.0001) {
            // Net Gain -> Credit Income
            val gainAccId = accDao.getAccountByName("Gain on Asset Disposal")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Gain on Asset Disposal",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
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
            val lossAccId = accDao.getAccountByName("Loss on Asset Disposal")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Loss on Asset Disposal",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = lossAccId,
                    amount = kotlin.math.abs(diff),
                    entryType = EntryType.DEBIT,
                    notes = "Realized Loss on Disposal ($disposalType)"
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
        assetDao.updateAsset(
            asset.copy(
                status = newStatus,
                notes = (asset.notes + " " + notes).trim()
            )
        )

        journalId
    }
}
