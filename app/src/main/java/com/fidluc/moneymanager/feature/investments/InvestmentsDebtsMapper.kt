package com.fidluc.moneymanager.feature.investments

import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import kotlinx.collections.immutable.toImmutableList
import java.util.concurrent.TimeUnit
import kotlin.math.abs

internal object InvestmentsMappers {

    fun buildCapitalAssetsTabUiState(
        assets: List<AssetBookValueTuple>,
        assetNodes: List<AccountTreeNode>,
        query: String,
        disposedAssets: List<com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity> = emptyList()
    ): CapitalAssetsTabUiState {
        val hasQuery = query.isNotBlank()
        val filtered = ArrayList<AssetBookValueTuple>(assets.size)
        val gold = ArrayList<AssetBookValueTuple>()
        val realEstate = ArrayList<AssetBookValueTuple>()
        val vehicles = ArrayList<AssetBookValueTuple>()
        val electronics = ArrayList<AssetBookValueTuple>()
        val other = ArrayList<AssetBookValueTuple>()

        var goldVal = 0.0
        var realEstateVal = 0.0
        var vehicleVal = 0.0
        var electronicsVal = 0.0
        var otherVal = 0.0

        for (asset in assets) {
            val matches = !hasQuery ||
                    asset.name.contains(query, ignoreCase = true) ||
                    asset.category.name.contains(query, ignoreCase = true)
            if (!matches) continue
            filtered.add(asset)
            when (asset.category) {
                AssetCategory.GOLD -> {
                    gold.add(asset)
                    goldVal += asset.netBookValue
                }

                AssetCategory.REAL_ESTATE -> {
                    realEstate.add(asset)
                    realEstateVal += asset.netBookValue
                }

                AssetCategory.VEHICLE -> {
                    vehicles.add(asset)
                    vehicleVal += asset.netBookValue
                }

                AssetCategory.ELECTRONICS -> {
                    electronics.add(asset)
                    electronicsVal += asset.netBookValue
                }

                AssetCategory.OTHER -> {
                    other.add(asset)
                    otherVal += asset.netBookValue
                }
            }
        }

        val filteredDisposed = if (query.isBlank()) disposedAssets else {
            disposedAssets.filter {
                it.assetName.contains(query, ignoreCase = true) ||
                        it.category.name.contains(query, ignoreCase = true)
            }
        }
        return CapitalAssetsTabUiState(
            capitalizedAssets = filtered.toImmutableList(),
            goldAssets = gold.toImmutableList(),
            realEstateAssets = realEstate.toImmutableList(),
            vehicleAssets = vehicles.toImmutableList(),
            electronicsAssets = electronics.toImmutableList(),
            otherAssets = other.toImmutableList(),
            totalGoldValue = goldVal,
            totalRealEstateValue = realEstateVal,
            totalVehicleValue = vehicleVal,
            totalElectronicsValue = electronicsVal,
            totalOtherValue = otherVal,
            assetAccounts = assetNodes.toImmutableList(),
            disposedAssets = filteredDisposed.toImmutableList(),
            isLoading = false
        )
    }

    fun buildDebtsTabUiState(
        cards: List<CreditCardUtilizationTuple>,
        liabilities: List<AccountTreeNode>,
        debtSummaries: List<DebtLoanSummaryTuple>,
        query: String,
        totalAssets: Double
    ): DebtsTabUiState {
        val borrowed = ArrayList<DebtLoanSummaryTuple>()
        val lent = ArrayList<DebtLoanSummaryTuple>()
        val settled = ArrayList<DebtLoanSummaryTuple>()
        var totalBorrowed = 0.0
        var totalLent = 0.0

        for (debt in debtSummaries) {
            if (debt.status == DebtStatus.ACTIVE) {
                if (debt.debtType == DebtType.BORROWED_FROM_OTHER) {
                    borrowed.add(debt)
                    totalBorrowed += debt.currentBalance
                } else if (debt.debtType == DebtType.LENT_TO_OTHER) {
                    lent.add(debt)
                    totalLent += debt.currentBalance
                }
            } else if (debt.status == DebtStatus.SETTLED) {
                settled.add(debt)
            }
        }

        val bankLoans = ArrayList<AccountTreeNode>()
        var totalBankLoans = 0.0
        for (liability in liabilities) {
            if (liability.subType != AccountSubType.CREDIT_CARD && liability.subType != AccountSubType.PAYABLE) {
                bankLoans.add(liability)
                totalBankLoans += liability.groupTotalBalance
            }
        }

        val totalCardDebt = cards.sumOf { it.currentBalance.coerceAtLeast(0.0) }
        val totalDebt = totalBorrowed + totalCardDebt + totalBankLoans

        val hasQuery = query.isNotBlank()
        val filteredBorrowed = if (!hasQuery) borrowed else borrowed.filter {
            it.counterpartyName.contains(query, ignoreCase = true) || it.notes.contains(
                query,
                ignoreCase = true
            )
        }
        val filteredLent = if (!hasQuery) lent else lent.filter {
            it.counterpartyName.contains(query, ignoreCase = true) || it.notes.contains(
                query,
                ignoreCase = true
            )
        }
        val filteredSettled = if (!hasQuery) settled else settled.filter {
            it.counterpartyName.contains(query, ignoreCase = true) || it.notes.contains(
                query,
                ignoreCase = true
            )
        }
        val filteredCards = if (!hasQuery) cards else cards.filter {
            it.accountName.contains(query, ignoreCase = true)
        }
        val filteredBankLoans = if (!hasQuery) bankLoans else bankLoans.filter {
            it.name.contains(query, ignoreCase = true)
        }

        val now = System.currentTimeMillis()
        val sevenDaysMillis = TimeUnit.DAYS.toMillis(7)
        val urgentList = mutableListOf<UrgentObligationItem>()

        for (card in cards) {
            if (card.currentBalance > 0.001 && card.paymentDueDay > 0) {
                val daysUntilDue = DateUtils.daysUntilDayOfMonth(card.paymentDueDay)
                if (daysUntilDue in 0..7) {
                    val badge = if (daysUntilDue == 0) "Due Today" else "Due in ${daysUntilDue}d"
                    urgentList.add(
                        UrgentObligationItem(
                            id = "card_${card.accountId}",
                            targetId = card.accountId,
                            type = UrgentObligationType.CREDIT_CARD,
                            title = card.accountName,
                            subtitle = "Credit Card Bill",
                            amount = card.currentBalance,
                            isOverdue = false,
                            badgeText = badge
                        )
                    )
                }
            }
        }

        addDebtObligations(
            borrowed,
            UrgentObligationType.BORROWED_DEBT,
            "Borrowed (Payable)",
            now,
            sevenDaysMillis,
            urgentList
        )
        addDebtObligations(
            lent,
            UrgentObligationType.LENT_DEBT,
            "Lent (Receivable)",
            now,
            sevenDaysMillis,
            urgentList
        )

        val sortedUrgent = urgentList.sortedWith(
            compareByDescending<UrgentObligationItem> { it.isOverdue }
                .thenByDescending { it.amount }
        )

        return DebtsTabUiState(
            totalDebt = totalDebt,
            totalReceivables = totalLent,
            netDebt = totalDebt - totalLent,
            totalAssets = totalAssets,
            creditCards = filteredCards.toImmutableList(),
            borrowedDebts = sortDebtsByUrgency(
                filteredBorrowed,
                now,
                sevenDaysMillis
            ).toImmutableList(),
            lentDebts = sortDebtsByUrgency(filteredLent, now, sevenDaysMillis).toImmutableList(),
            settledDebts = filteredSettled.toImmutableList(),
            liabilityAccounts = filteredBankLoans.toImmutableList(),
            urgentObligations = sortedUrgent.toImmutableList(),
            isLoading = false
        )
    }

    private fun addDebtObligations(
        debts: List<DebtLoanSummaryTuple>,
        type: UrgentObligationType,
        subtitle: String,
        now: Long,
        sevenDaysMillis: Long,
        out: MutableList<UrgentObligationItem>
    ) {
        val prefix = if (type == UrgentObligationType.BORROWED_DEBT) "borrowed_" else "lent_"
        for (debt in debts) {
            val due = debt.dueDate ?: continue
            if (debt.currentBalance <= 0.001) continue
            val diff = due - now
            if (diff < 0) {
                val daysAgo = TimeUnit.MILLISECONDS.toDays(abs(diff)).coerceAtLeast(1)
                out.add(
                    UrgentObligationItem(
                        id = "$prefix${debt.id}",
                        targetId = debt.id,
                        type = type,
                        title = debt.counterpartyName,
                        subtitle = subtitle,
                        amount = debt.currentBalance,
                        isOverdue = true,
                        badgeText = "Overdue by ${daysAgo}d"
                    )
                )
            } else if (diff <= sevenDaysMillis) {
                val daysRemaining = TimeUnit.MILLISECONDS.toDays(diff)
                val badge = if (daysRemaining == 0L) "Due Today" else "Due in ${daysRemaining}d"
                out.add(
                    UrgentObligationItem(
                        id = "$prefix${debt.id}",
                        targetId = debt.id,
                        type = type,
                        title = debt.counterpartyName,
                        subtitle = subtitle,
                        amount = debt.currentBalance,
                        isOverdue = false,
                        badgeText = badge
                    )
                )
            }
        }
    }

    private fun sortDebtsByUrgency(
        debts: List<DebtLoanSummaryTuple>,
        now: Long,
        sevenDaysMillis: Long
    ): List<DebtLoanSummaryTuple> {
        return debts.sortedWith(
            compareBy<DebtLoanSummaryTuple>(
                { d -> if (d.status == DebtStatus.ACTIVE && d.currentBalance > 0.001 && d.dueDate != null && d.dueDate < now) 0 else 1 },
                { d -> if (d.status == DebtStatus.ACTIVE && d.currentBalance > 0.001 && d.dueDate != null && (d.dueDate - now) in 0..sevenDaysMillis) 0 else 1 },
                { d -> d.dueDate ?: Long.MAX_VALUE }
            ).thenByDescending { it.currentBalance }
        )
    }
}
