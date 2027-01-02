package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.core.data.portability.HoldingImportMode
import com.fidluc.moneymanager.core.data.portability.ParsedHoldingRow
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag

/**
 * Shared helper for statutory trading charge leg construction and CSV portfolio holdings ingestion.
 */
internal object SecurityPortfolioImportHelper {

    suspend fun appendStatutoryChargeLegs(
        legs: MutableList<LedgerEntryEntity>,
        accDao: AccountDao,
        roundedFee: Double,
        roundedStt: Double,
        roundedStamp: Double,
        otherCharges: Double
    ) {
        if (roundedFee > 0.0) {
            val feeAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.BROKERAGE_COMMISSIONS,
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = roundedFee,
                    entryType = EntryType.DEBIT,
                    notes = "Brokerage Fee"
                )
            )
        }
        if (roundedStt > 0.0) {
            val sttAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.SECURITIES_TAXES,
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = sttAccId,
                    amount = roundedStt,
                    entryType = EntryType.DEBIT,
                    notes = "STT"
                )
            )
        }
        if (roundedStamp > 0.0) {
            val stampAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.STAMP_DUTY,
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = stampAccId,
                    amount = roundedStamp,
                    entryType = EntryType.DEBIT,
                    notes = "Stamp Duty"
                )
            )
        }
        if (otherCharges > 0.0) {
            val feeAccId = SystemTradingAccounts.getOrCreateAccount(
                accDao,
                SystemTradingAccounts.EXCHANGE_REGULATORY_FEES,
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = otherCharges,
                    entryType = EntryType.DEBIT,
                    notes = "Exchange & Regulatory Fees"
                )
            )
        }
    }

    suspend fun importPortfolioHoldings(
        investmentDao: InvestmentDao,
        brokerageAccountId: Long,
        rows: List<ParsedHoldingRow>,
        mode: HoldingImportMode,
        intentTag: IntentTag,
        isOpeningBalance: Boolean,
        buySecurity: suspend (
            brokerageAccountId: Long,
            symbol: String,
            name: String,
            assetType: String,
            intentTag: IntentTag,
            quantity: Double,
            buyPrice: Double,
            currentPrice: Double,
            isOpeningBalance: Boolean,
            purchaseDate: Long
        ) -> Long
    ): InvestmentTradingEngine.PortfolioImportResult {
        var inserted = 0
        var updated = 0
        var skipped = 0
        val now = System.currentTimeMillis()

        for (row in rows) {
            val sym = row.symbol.trim().uppercase()
            if (sym.isBlank() ||
                !row.quantity.isFinite() || row.quantity <= 0.0 ||
                !row.buyPrice.isFinite() || row.buyPrice < 0.0 ||
                !row.currentPrice.isFinite() || row.currentPrice < 0.0
            ) {
                skipped++
                continue
            }

            val existing =
                investmentDao.getPositionBySymbolAndAccount(sym, brokerageAccountId, intentTag)
            if (existing != null) {
                when (mode) {
                    HoldingImportMode.INSERT_ONLY -> {
                        skipped++
                        continue
                    }

                    HoldingImportMode.UPDATE_ONLY, HoldingImportMode.UPSERT -> {
                        val resolvedPrice =
                            if (row.currentPrice > 0.0) row.currentPrice else existing.currentPrice
                        val newPnl =
                            FinancialMathUtils.roundFiat((resolvedPrice - row.buyPrice) * row.quantity)
                        investmentDao.updatePosition(
                            existing.copy(
                                name = row.companyName.toStandardizedName()
                                    .ifBlank { existing.name },
                                quantity = row.quantity,
                                averageBuyPrice = row.buyPrice,
                                currentPrice = resolvedPrice,
                                unrealizedPnl = newPnl,
                                updatedAt = now
                            )
                        )
                        updated++
                    }
                }
            } else {
                when (mode) {
                    HoldingImportMode.UPDATE_ONLY -> {
                        skipped++
                        continue
                    }

                    HoldingImportMode.INSERT_ONLY, HoldingImportMode.UPSERT -> {
                        buySecurity(
                            brokerageAccountId,
                            sym,
                            row.companyName.ifBlank { sym },
                            row.assetType.ifBlank { "EQUITY" },
                            intentTag,
                            row.quantity,
                            row.buyPrice,
                            row.currentPrice,
                            isOpeningBalance,
                            now
                        )
                        inserted++
                    }
                }
            }
        }

        return InvestmentTradingEngine.PortfolioImportResult(
            insertedCount = inserted,
            updatedCount = updated,
            skippedCount = skipped
        )
    }
}
