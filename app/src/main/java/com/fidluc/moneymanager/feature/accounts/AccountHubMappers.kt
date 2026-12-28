package com.fidluc.moneymanager.feature.accounts

import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import com.fidluc.moneymanager.data.database.model.isInternalSecurityAccount
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import java.util.Calendar

enum class CategoryPeriodFilter(val label: String) {
    THIS_MONTH("This Month"),
    ALL_TIME("All Time")
}

internal object AccountHubMappers {

    fun currentMonthRangeMillis(): Pair<Long, Long> {
        val startCal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = (startCal.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
            add(Calendar.MILLISECOND, -1)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    fun buildAccountsTabUiState(
        assets: List<AccountTreeNode>,
        liabilities: List<AccountTreeNode>,
        accountBalances: List<AccountBalanceTuple>,
        creditUtilizations: List<CreditCardUtilizationTuple>,
        netWorth: Double,
        totalLiquidCash: Double,
        query: String
    ): AccountsTabUiState {
        var totalAssets = 0.0
        var totalLiabilities = 0.0
        for (b in accountBalances) {
            if (b.accountType == AccountType.ASSET && b.includeInNetWorth) {
                totalAssets += b.currentBalance
            } else if (b.accountType == AccountType.LIABILITY && b.includeInNetWorth) {
                totalLiabilities += b.currentBalance
            }
        }

        val creditLimitMap = HashMap<Long, CreditCardUtilizationTuple>(creditUtilizations.size)
        for (u in creditUtilizations) {
            creditLimitMap[u.accountId] = u
        }

        val hasQuery = query.isNotBlank()
        val filteredBankAndCash = mutableListOf<AccountTreeNode>()
        val filteredCreditCards = mutableListOf<AccountTreeNode>()
        val filteredLent = mutableListOf<AccountTreeNode>()
        val filteredLoans = mutableListOf<AccountTreeNode>()
        val filteredInvestments = mutableListOf<AccountTreeNode>()

        var totalCash = 0.0
        var totalDebt = 0.0
        var totalLent = 0.0
        var totalLoans = 0.0
        var totalInvestments = 0.0

        val matchesNode: (AccountTreeNode) -> Boolean = { node ->
            !hasQuery ||
                    node.name.contains(query, ignoreCase = true) ||
                    node.subType.name.replace("_", " ").contains(query, ignoreCase = true) ||
                    node.children.any { it.name.contains(query, ignoreCase = true) }
        }

        val classifyAccount: (AccountTreeNode) -> Unit = { node ->
            when {
                isInternalSecurityAccount(node.subType, node.name) -> Unit
                node.subType == AccountSubType.BANK || node.subType == AccountSubType.CASH -> {
                    if (matchesNode(node)) {
                        filteredBankAndCash.add(node)
                        totalCash += node.directBalance
                    }
                }

                node.subType == AccountSubType.CREDIT_CARD -> {
                    if (matchesNode(node)) {
                        filteredCreditCards.add(node)
                        totalDebt += node.directBalance
                    }
                }

                node.subType == AccountSubType.RECEIVABLE -> {
                    if (matchesNode(node)) {
                        filteredLent.add(node)
                        totalLent += node.directBalance
                    }
                }

                node.type == AccountType.LIABILITY ||
                        node.subType == AccountSubType.PAYABLE ||
                        node.subType == AccountSubType.LOAN -> {
                    if (matchesNode(node)) {
                        filteredLoans.add(node)
                        totalLoans += node.directBalance
                    }
                }

                else -> {
                    if (matchesNode(node)) {
                        filteredInvestments.add(node)
                        totalInvestments += node.directBalance
                    }
                }
            }
        }

        for (acc in assets) classifyAccount(acc)
        for (acc in liabilities) classifyAccount(acc)

        return AccountsTabUiState(
            netWorth = netWorth,
            totalAssets = totalAssets,
            totalLiabilities = totalLiabilities,
            totalLiquidCash = totalLiquidCash,
            totalCash = totalCash,
            totalDebt = totalDebt,
            totalLoans = totalLoans,
            totalLent = totalLent,
            totalInvestments = totalInvestments,
            bankAndCashAccounts = filteredBankAndCash,
            creditCardAccounts = filteredCreditCards,
            loanAndDebtAccounts = filteredLoans,
            lentAccounts = filteredLent,
            investmentAndOtherAccounts = filteredInvestments,
            creditCardLimits = creditLimitMap,
            allFinancialNodes = assets + liabilities,
            isLoading = false
        )
    }

    fun overlayCategoryPeriodTotals(
        nodes: List<AccountTreeNode>,
        periodTuples: List<CategorySpendingTuple>?
    ): List<AccountTreeNode> {
        if (periodTuples == null) return nodes
        val amountMap = HashMap<Long, Double>(periodTuples.size)
        for (tuple in periodTuples) {
            amountMap[tuple.categoryId] = tuple.totalAmount
        }
        return nodes.map { applyPeriodRecursive(it, amountMap) }
    }

    private fun applyPeriodRecursive(
        node: AccountTreeNode,
        amountMap: Map<Long, Double>
    ): AccountTreeNode {
        val updatedChildren = if (node.children.isEmpty()) {
            emptyList()
        } else {
            node.children.map { applyPeriodRecursive(it, amountMap) }
        }
        val direct = amountMap[node.accountId] ?: 0.0
        var groupTotal = direct
        for (child in updatedChildren) {
            groupTotal += child.groupTotalBalance
        }
        return node.copy(
            directBalance = direct,
            groupTotalBalance = groupTotal,
            children = updatedChildren
        )
    }

    fun filterCategoryNodes(
        nodes: List<AccountTreeNode>,
        query: String
    ): List<AccountTreeNode> {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) return nodes
        return nodes.mapNotNull { node ->
            val parentMatches = node.name.contains(trimmedQuery, ignoreCase = true)
            if (parentMatches) {
                node
            } else {
                val matchingChildren =
                    node.children.filter { it.name.contains(trimmedQuery, ignoreCase = true) }
                if (matchingChildren.isNotEmpty()) {
                    node.copy(children = matchingChildren)
                } else {
                    null
                }
            }
        }
    }
}
