package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.icons.AccountBalance
import com.fidluc.moneymanager.core.ui.icons.AccountBalanceWallet
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.feature.accounts.AccountsTabUiState
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun AccountsTabContent(
    uiState: AccountsTabUiState,
    onNavigateToAccountDetail: (accountId: Long) -> Unit,
    onNavigateToTransfer: () -> Unit,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    onNavigateToDebtLoans: () -> Unit = {},
    onNavigateToEditAccount: (accountId: Long) -> Unit = {},
    onNavigateToImportStatement: (accountId: Long) -> Unit = {},
    onNavigateToPayBill: (accountId: Long, amount: Double?) -> Unit = { _, _ -> },
    onArchiveAccount: (accountId: Long) -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var pendingArchiveNode by remember { mutableStateOf<AccountTreeNode?>(null) }

    val cashTotal = remember(uiState.bankAndCashAccounts, formatter.isStealthModeEnabled) {
        sumVisibleBalances(uiState.bankAndCashAccounts, formatter.isStealthModeEnabled)
    }
    val debtTotal = remember(uiState.creditCardAccounts, formatter.isStealthModeEnabled) {
        sumVisibleBalances(uiState.creditCardAccounts, formatter.isStealthModeEnabled)
    }
    val loansTotal = remember(uiState.loanAndDebtAccounts, formatter.isStealthModeEnabled) {
        sumVisibleBalances(uiState.loanAndDebtAccounts, formatter.isStealthModeEnabled)
    }
    val lentTotal = remember(uiState.lentAccounts, formatter.isStealthModeEnabled) {
        sumVisibleBalances(uiState.lentAccounts, formatter.isStealthModeEnabled)
    }
    val invTotal = remember(uiState.investmentAndOtherAccounts, formatter.isStealthModeEnabled) {
        sumVisibleBalances(uiState.investmentAndOtherAccounts, formatter.isStealthModeEnabled)
    }

    val hasAnyAccount = uiState.bankAndCashAccounts.isNotEmpty() ||
            uiState.creditCardAccounts.isNotEmpty() ||
            uiState.loanAndDebtAccounts.isNotEmpty() ||
            uiState.lentAccounts.isNotEmpty() ||
            uiState.investmentAndOtherAccounts.isNotEmpty()

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = screenListContentPadding(hasFab = true),
        modifier = modifier.fillMaxSize()
    ) {
        if (!hasAnyAccount && searchQuery.isNotBlank()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No accounts matching \"$searchQuery\"",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // 1. Cash & Bank Accounts
        if (uiState.bankAndCashAccounts.isNotEmpty()) {
            item(key = "header_bank_cash") {
                SectionHeader(
                    title = "Cash & Banks",
                    badgeText = "${uiState.bankAndCashAccounts.size} • ${
                        formatter.formatOverview(
                            cashTotal
                        )
                    }",
                    badgeColor = finColors.income,
                    actionText = "Transfer",
                    onActionClick = onNavigateToTransfer,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            items(
                items = uiState.bankAndCashAccounts,
                key = { "bank_${it.accountId}" },
                contentType = { "account_card" }
            ) { node ->
                CategorizedAccountCard(
                    node = node,
                    icon = if (node.subType == AccountSubType.CASH) AccountBalanceWallet else Icons.Outlined.AccountBalance,
                    iconTint = finColors.income,
                    onClick = { onNavigateToAccountDetail(node.accountId) },
                    onEditClick = { onNavigateToEditAccount(node.accountId) },
                    onViewLedgerClick = { onNavigateToAccountDetail(node.accountId) },
                    onImportStatementClick = { onNavigateToImportStatement(node.accountId) },
                    onArchiveClick = { pendingArchiveNode = node }
                )
            }
        }

        // 2. Credit Cards
        if (uiState.creditCardAccounts.isNotEmpty()) {
            item(key = "header_credit_cards") {
                SectionHeader(
                    title = "Credit Cards",
                    badgeText = "${uiState.creditCardAccounts.size} • ${
                        formatter.formatOverview(
                            debtTotal
                        )
                    }",
                    badgeColor = finColors.expense,
                    actionText = "Pay Bill",
                    onActionClick = {
                        if (uiState.creditCardAccounts.size == 1) {
                            val card = uiState.creditCardAccounts.first()
                            onNavigateToPayBill(
                                card.accountId,
                                card.directBalance.takeIf { it > 0.0 })
                        } else {
                            onNavigateToTransfer()
                        }
                    },
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            items(
                items = uiState.creditCardAccounts,
                key = { "cc_${it.accountId}" },
                contentType = { "account_card" }
            ) { node ->
                CategorizedAccountCard(
                    node = node,
                    icon = AccountBalanceWallet,
                    iconTint = finColors.expense,
                    creditUtilization = uiState.creditCardLimits[node.accountId],
                    onClick = { onNavigateToAccountDetail(node.accountId) },
                    onEditClick = { onNavigateToEditAccount(node.accountId) },
                    onViewLedgerClick = { onNavigateToAccountDetail(node.accountId) },
                    onImportStatementClick = { onNavigateToImportStatement(node.accountId) },
                    onPayBillClick = {
                        val due = node.directBalance.takeIf { it > 0.0 }
                        onNavigateToPayBill(node.accountId, due)
                    },
                    onArchiveClick = { pendingArchiveNode = node }
                )
            }
        }

        // 3. Formal Loans & Payables
        if (uiState.loanAndDebtAccounts.isNotEmpty()) {
            item(key = "header_loans_payables") {
                SectionHeader(
                    title = "Loans & Payables",
                    badgeText = "${uiState.loanAndDebtAccounts.size} • ${
                        formatter.formatOverview(
                            loansTotal
                        )
                    }",
                    badgeColor = finColors.expense,
                    actionText = "Manage",
                    onActionClick = onNavigateToDebtLoans,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            items(
                items = uiState.loanAndDebtAccounts,
                key = { "loan_${it.accountId}" },
                contentType = { "account_card" }
            ) { node ->
                CategorizedAccountCard(
                    node = node,
                    icon = Icons.Outlined.ReceiptLong,
                    iconTint = finColors.expense,
                    onClick = { onNavigateToAccountDetail(node.accountId) },
                    onEditClick = { onNavigateToEditAccount(node.accountId) },
                    onViewLedgerClick = { onNavigateToAccountDetail(node.accountId) },
                    onArchiveClick = { pendingArchiveNode = node }
                )
            }
        }

        // 4. Money Lent (Receivables / Personal IOUs)
        if (uiState.lentAccounts.isNotEmpty()) {
            item(key = "header_money_lent") {
                SectionHeader(
                    title = "Money Lent (Receivables)",
                    badgeText = "${uiState.lentAccounts.size} • ${formatter.formatOverview(lentTotal)}",
                    badgeColor = finColors.income,
                    actionText = "Manage",
                    onActionClick = onNavigateToDebtLoans,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            items(
                items = uiState.lentAccounts,
                key = { "lent_${it.accountId}" },
                contentType = { "account_card" }
            ) { node ->
                CategorizedAccountCard(
                    node = node,
                    icon = Icons.Outlined.ReceiptLong,
                    iconTint = finColors.income,
                    onClick = { onNavigateToAccountDetail(node.accountId) },
                    onEditClick = { onNavigateToEditAccount(node.accountId) },
                    onViewLedgerClick = { onNavigateToAccountDetail(node.accountId) },
                    onArchiveClick = { pendingArchiveNode = node }
                )
            }
        }

        // 5. Investments & Other Accounts
        if (uiState.investmentAndOtherAccounts.isNotEmpty()) {
            item(key = "header_investments_other") {
                SectionHeader(
                    title = "Investments & Other Accounts",
                    badgeText = "${uiState.investmentAndOtherAccounts.size} • ${
                        formatter.formatOverview(
                            invTotal
                        )
                    }",
                    badgeColor = finColors.walletBlue,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            items(
                items = uiState.investmentAndOtherAccounts,
                key = { "inv_${it.accountId}" },
                contentType = { "account_card" }
            ) { node ->
                CategorizedAccountCard(
                    node = node,
                    icon = AccountBalanceWallet,
                    iconTint = finColors.walletBlue,
                    onClick = { onNavigateToAccountDetail(node.accountId) },
                    onEditClick = { onNavigateToEditAccount(node.accountId) },
                    onViewLedgerClick = { onNavigateToAccountDetail(node.accountId) },
                    onArchiveClick = { pendingArchiveNode = node }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    pendingArchiveNode?.let { node ->
        ConfirmationDialog(
            title = "Archive Account",
            message = "Archive '${node.name}'? Its historical ledger entries will remain intact, and it will be hidden from active lists.",
            confirmButtonText = "Archive",
            isDestructive = true,
            onConfirm = {
                onArchiveAccount(node.accountId)
                pendingArchiveNode = null
            },
            onDismiss = { pendingArchiveNode = null }
        )
    }
}

private fun sumVisibleBalances(
    nodes: List<AccountTreeNode>,
    isStealthModeEnabled: Boolean
): Double {
    var sum = 0.0
    for (node in nodes) {
        sum += if (isStealthModeEnabled && node.displayPercentage < 100.0) {
            node.directBalance * (node.displayPercentage / 100.0)
        } else {
            node.directBalance
        }
    }
    return sum
}
