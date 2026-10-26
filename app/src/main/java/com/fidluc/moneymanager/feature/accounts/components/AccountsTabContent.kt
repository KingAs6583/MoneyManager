package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.icons.AccountBalance
import com.fidluc.moneymanager.core.ui.icons.AccountBalanceWallet
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.accounts.AccountsTabUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Composable
fun AccountsTabContent(
    uiState: AccountsTabUiState,
    onNavigateToAccountDetail: (accountId: Long) -> Unit,
    onNavigateToCreateAccount: () -> Unit,
    onNavigateToDebtLoans: () -> Unit,
    onNavigateToTransfer: () -> Unit,
    onNavigateToEditAccount: (accountId: Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // Executive Hero Summary Card
        item {
            FinanceCard(
                contentPadding = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TOTAL NET WORTH",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = finColors.walletBlue.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "Liquid: ${formatter.format(uiState.totalLiquidCash)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = finColors.walletBlue,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = formatter.format(uiState.netWorth),
                        style = MaterialTheme.financialTypography.large,
                        fontWeight = FontWeight.Bold,
                        color = if (uiState.netWorth >= 0) finColors.income else finColors.expense
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = finColors.income.copy(alpha = 0.1f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    "Assets",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatter.format(uiState.totalAssets),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.income
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = finColors.expense.copy(alpha = 0.1f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    "Liabilities",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatter.format(uiState.totalLiabilities),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.expense
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Quick Actions Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onNavigateToTransfer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Transfer", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = onNavigateToCreateAccount,
                            colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Account", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 1. Cash & Bank Accounts
        if (uiState.bankAndCashAccounts.isNotEmpty()) {
            item {
                val totalCash = uiState.bankAndCashAccounts.sumOf { it.directBalance }
                SectionHeader(
                    title = "Cash & Banks",
                    badgeText = "${uiState.bankAndCashAccounts.size} • ${formatter.format(totalCash)}",
                    badgeColor = finColors.income,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            items(uiState.bankAndCashAccounts, key = { "bank_${it.accountId}" }) { node ->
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
                val totalDebt = uiState.creditCardAccounts.sumOf { it.directBalance }
                SectionHeader(
                    title = "Credit Cards",
                    badgeText = "${uiState.creditCardAccounts.size} • ${formatter.format(totalDebt)}",
                    badgeColor = finColors.expense,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            items(uiState.creditCardAccounts, key = { "cc_${it.accountId}" }) { node ->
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

        // 3. Loans & Borrowings
        if (uiState.loanAndDebtAccounts.isNotEmpty()) {
            item {
                val totalLoans = uiState.loanAndDebtAccounts.sumOf { it.directBalance }
                SectionHeader(
                    title = "Loans & Debt",
                    badgeText = "${uiState.loanAndDebtAccounts.size} • ${formatter.format(totalLoans)}",
                    badgeColor = finColors.expense,
                    actionText = "Debt Hub",
                    onActionClick = onNavigateToDebtLoans,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            items(uiState.loanAndDebtAccounts, key = { "loan_${it.accountId}" }) { node ->
                CategorizedAccountCard(
                    node = node,
                    icon = Icons.Outlined.ReceiptLong,
                    iconTint = finColors.expense,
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
                    badgeText = "${uiState.investmentAndOtherAccounts.size}",
                    badgeColor = finColors.walletBlue,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            items(uiState.investmentAndOtherAccounts, key = { "inv_${it.accountId}" }) { node ->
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

                Column {
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = node.subType.name.replace("_", " "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        if (node.displayPercentage < 100.0) {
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
                Text(
                    text = formatter.format(node.directBalance),
                    style = MaterialTheme.financialTypography.medium,
                    color = if (node.type == AccountType.LIABILITY) finColors.expense else (if (node.directBalance >= 0) finColors.income else finColors.expense)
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
