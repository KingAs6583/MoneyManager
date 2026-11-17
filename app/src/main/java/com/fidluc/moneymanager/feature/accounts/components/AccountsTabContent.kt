package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.icons.AccountBalance
import com.fidluc.moneymanager.core.ui.icons.AccountBalanceWallet
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.feature.accounts.AccountsTabUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Composable
fun AccountsTabContent(
    uiState: AccountsTabUiState,
    onNavigateToAccountDetail: (accountId: Long) -> Unit,
    onNavigateToCreateAccount: () -> Unit,
    onNavigateToTransfer: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToDebtLoans: () -> Unit = {},
    onNavigateToEditAccount: (accountId: Long) -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = screenListContentPadding(hasFab = true),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Cash & Bank Accounts
        if (uiState.bankAndCashAccounts.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Cash & Banks",
                    badgeText = "${uiState.bankAndCashAccounts.size} • ${
                        formatter.formatOverview(
                            uiState.totalCash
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
                    onViewLedgerClick = { onNavigateToAccountDetail(node.accountId) }
                )
            }
        }

        // 2. Credit Cards
        if (uiState.creditCardAccounts.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Credit Cards",
                    badgeText = "${uiState.creditCardAccounts.size} • ${
                        formatter.formatOverview(
                            uiState.totalDebt
                        )
                    }",
                    badgeColor = finColors.expense,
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
                    onClick = { onNavigateToAccountDetail(node.accountId) },
                    onEditClick = { onNavigateToEditAccount(node.accountId) },
                    onViewLedgerClick = { onNavigateToAccountDetail(node.accountId) }
                )
            }
        }

        // 3. Lending & Borrowing (Loans & Debts)
        val allDebts = uiState.loanAndDebtAccounts + uiState.lentAccounts
        if (allDebts.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Lending & Borrowing",
                    badgeText = "${allDebts.size} • ${formatter.formatOverview(uiState.totalLoans)}",
                    badgeColor = finColors.expense,
                    actionText = "Manage",
                    onActionClick = onNavigateToDebtLoans,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            items(
                items = allDebts,
                key = { "loan_${it.accountId}" },
                contentType = { "account_card" }
            ) { node ->
                val isReceivable = node.subType == AccountSubType.RECEIVABLE
                CategorizedAccountCard(
                    node = node,
                    icon = Icons.Outlined.ReceiptLong,
                    iconTint = if (isReceivable) finColors.income else finColors.expense,
                    onClick = { onNavigateToAccountDetail(node.accountId) },
                    onEditClick = { onNavigateToEditAccount(node.accountId) },
                    onViewLedgerClick = { onNavigateToAccountDetail(node.accountId) }
                )
            }
        }

        // 4. Investments & Other Accounts
        if (uiState.investmentAndOtherAccounts.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Investments & Other Accounts",
                    badgeText = "${uiState.investmentAndOtherAccounts.size} • ${
                        formatter.formatOverview(
                            uiState.totalInvestments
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
                    onViewLedgerClick = { onNavigateToAccountDetail(node.accountId) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun CategorizedAccountCard(
    node: AccountTreeNode,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    onEditClick: (() -> Unit)? = null,
    onViewLedgerClick: (() -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var menuExpanded by remember { mutableStateOf(false) }

    FinanceCard(
        onClick = onClick,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = iconTint.copy(alpha = 0.12f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (formatter.wrapListItemText) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = node.subType.name.replace("_", " "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!node.includeInNetWorth) {
                            Text(
                                text = "• Excluded NW",
                                style = MaterialTheme.typography.labelSmall,
                                color = finColors.expense,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (node.displayPercentage < 100.0 && formatter.isStealthModeEnabled) {
                            Text(
                                text = "• Stealth ${node.displayPercentage.toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = finColors.walletBlue,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val isStealthActive =
                    formatter.isStealthModeEnabled && node.displayPercentage < 100.0
                val effectiveDirectBalance = if (isStealthActive) {
                    node.directBalance * (node.displayPercentage / 100.0)
                } else {
                    node.directBalance
                }
                val stealthPrefix = if (isStealthActive) "~" else ""

                Text(
                    text = stealthPrefix + formatter.formatOverview(effectiveDirectBalance),
                    style = MaterialTheme.financialTypography.medium,
                    maxLines = 1,
                    softWrap = false,
                    color = if (node.type == AccountType.LIABILITY) finColors.expense else (if (effectiveDirectBalance >= 0) finColors.income else finColors.expense)
                )

                if (onEditClick != null || onViewLedgerClick != null) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "Account Options",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (menuExpanded) {
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                if (onEditClick != null) {
                                    DropdownMenuItem(
                                        text = { Text("Edit") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onEditClick()
                                        }
                                    )
                                }
                                if (onViewLedgerClick != null) {
                                    DropdownMenuItem(
                                        text = { Text("View") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Outlined.ReceiptLong,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onViewLedgerClick()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
