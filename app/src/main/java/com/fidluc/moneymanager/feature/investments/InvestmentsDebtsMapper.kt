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
        totalAssets: Double,
        nowMillis: Long = System.currentTimeMillis()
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

        val now = nowMillis
        val urgentList = mutableListOf<UrgentObligationItem>()
        val nowCal = java.util.Calendar.getInstance().apply { timeInMillis = now }

        for (card in cards) {
            if (card.currentBalance > 0.001 && card.paymentDueDay > 0) {
                val daysUntilDue = DateUtils.daysUntilDayOfMonth(card.paymentDueDay, nowCal)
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

        val paymentCal = java.util.Calendar.getInstance()
        val candidateCal = java.util.Calendar.getInstance()
        for (loan in debtSummaries) {
            if (loan.status == DebtStatus.ACTIVE &&
                loan.debtType == DebtType.FORMAL_LOAN &&
                loan.currentBalance > 0.001
            ) {
                val dueDay = loan.paymentDueDay ?: continue
                if (dueDay in 1..31) {
                    val daysUntilDue = DateUtils.daysUntilDayOfMonth(dueDay, nowCal)
                    if (daysUntilDue in 0..7) {
                        candidateCal.timeInMillis = now
                        val startOfNow = DateUtils.dayRangeBoundsMillis(candidateCal).first
                        candidateCal.timeInMillis = startOfNow
                        candidateCal.add(java.util.Calendar.DAY_OF_YEAR, daysUntilDue)
                        val candidateDueMillis = candidateCal.timeInMillis
                        candidateCal.timeInMillis = loan.startDate
                        val loanStartMillis = DateUtils.dayRangeBoundsMillis(candidateCal).first
                        if (candidateDueMillis < loanStartMillis) continue

                        candidateCal.timeInMillis = candidateDueMillis
                        val candidateYear = candidateCal.get(java.util.Calendar.YEAR)
                        val candidateMonth = candidateCal.get(java.util.Calendar.MONTH)
                        val paidForInstallment = loan.lastPaymentTimestamp?.let { ts ->
                            paymentCal.timeInMillis = ts
                            paymentCal.get(java.util.Calendar.YEAR) == candidateYear &&
                                    paymentCal.get(java.util.Calendar.MONTH) == candidateMonth
                        } ?: false
                        if (paidForInstallment) continue

                        val badge =
                            if (daysUntilDue == 0) "Due Today" else "Due in ${daysUntilDue}d"
                        val knownEmi = loan.emiAmount?.takeIf { it > 0.0 }
                        val subtitle =
                            if (knownEmi != null) "Loan EMI" else "Loan EMI • Amount not set"
                        urgentList.add(
                            UrgentObligationItem(
                                id = "loan_${loan.id}",
                                targetId = loan.accountId,
                                type = UrgentObligationType.FORMAL_LOAN,
                                title = loan.counterpartyName,
                                subtitle = subtitle,
                                amount = knownEmi ?: 0.0,
                                isOverdue = false,
                                badgeText = badge
                            )
                        )
                    }
                }
            }
        }

        addDebtObligations(
            borrowed,
            UrgentObligationType.BORROWED_DEBT,
            "Borrowed (Payable)",
            now,
            urgentList
        )
        addDebtObligations(
            lent,
            UrgentObligationType.LENT_DEBT,
            "Lent (Receivable)",
            now,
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
            borrowedDebts = sortDebtsByUrgency(filteredBorrowed, now).toImmutableList(),
            lentDebts = sortDebtsByUrgency(filteredLent, now).toImmutableList(),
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
        out: MutableList<UrgentObligationItem>
    ) {
        val prefix = if (type == UrgentObligationType.BORROWED_DEBT) "borrowed_" else "lent_"
        for (debt in debts) {
            val due = debt.dueDate ?: continue
            if (debt.currentBalance <= 0.001) continue
            val dueStatus = DateUtils.formatDueDateStatus(due, nowMillis = now)
            if (dueStatus.isOverdue) {
                out.add(
                    UrgentObligationItem(
                        id = "$prefix${debt.id}",
                        targetId = debt.id,
                        type = type,
                        title = debt.counterpartyName,
                        subtitle = subtitle,
                        amount = debt.currentBalance,
                        isOverdue = true,
                        badgeText = dueStatus.label
                    )
                )
            } else if (dueStatus.daysDiff in 0..7) {
                out.add(
                    UrgentObligationItem(
                        id = "$prefix${debt.id}",
                        targetId = debt.id,
                        type = type,
                        title = debt.counterpartyName,
                        subtitle = subtitle,
                        amount = debt.currentBalance,
                        isOverdue = false,
                        badgeText = dueStatus.label
                    )
                )
            }
        }
    }

    private fun sortDebtsByUrgency(
        debts: List<DebtLoanSummaryTuple>,
        now: Long
    ): List<DebtLoanSummaryTuple> {
        if (debts.size <= 1) return debts
        val urgencyById = HashMap<Long, Int>(debts.size * 2)
        for (d in debts) {
            val due = d.dueDate
            val rank =
                if (d.status == DebtStatus.ACTIVE && d.currentBalance > 0.001 && due != null) {
                    val status = DateUtils.formatDueDateStatus(due, nowMillis = now)
                    when {
                        status.isOverdue -> 0
                        status.daysDiff in 0..7 -> 1
                        else -> 2
                    }
                } else {
                    2
                }
            urgencyById[d.id] = rank
        }
        return debts.sortedWith(
            compareBy<DebtLoanSummaryTuple>(
                { d -> urgencyById[d.id] ?: 2 },
                { d -> d.dueDate ?: Long.MAX_VALUE }
            ).thenByDescending { it.currentBalance }
        )
    }
}
