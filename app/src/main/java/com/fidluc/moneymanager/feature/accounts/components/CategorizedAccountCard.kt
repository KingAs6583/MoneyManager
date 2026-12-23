package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.icons.Archive
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategorizedAccountCard(
    node: AccountTreeNode,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    creditUtilization: CreditCardUtilizationTuple? = null,
    onEditClick: (() -> Unit)? = null,
    onViewLedgerClick: (() -> Unit)? = null,
    onImportStatementClick: (() -> Unit)? = null,
    onPayBillClick: (() -> Unit)? = null,
    onArchiveClick: (() -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var menuExpanded by remember { mutableStateOf(false) }

    val isStealthActive = remember(formatter.isStealthModeEnabled, node.displayPercentage) {
        formatter.isStealthModeEnabled && node.displayPercentage < 100.0
    }
    val effectiveDirectBalance =
        remember(isStealthActive, node.directBalance, node.displayPercentage) {
            if (isStealthActive) node.directBalance * (node.displayPercentage / 100.0) else node.directBalance
        }
    val stealthPrefix = if (isStealthActive) "~" else ""
    val supportsStatementImport =
        node.subType == AccountSubType.BANK || node.subType == AccountSubType.CREDIT_CARD

    FinanceCard(
        onClick = onClick,
        contentPadding = 14.dp,
        modifier = modifier
    ) {
        Column {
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
                        Text(
                            text = node.subType.name.replace("_", " "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stealthPrefix + formatter.formatOverview(effectiveDirectBalance),
                        style = MaterialTheme.financialTypography.medium,
                        maxLines = 1,
                        softWrap = false,
                        color = if (node.type == AccountType.LIABILITY) {
                            finColors.expense
                        } else if (effectiveDirectBalance >= 0) {
                            finColors.income
                        } else {
                            finColors.expense
                        }
                    )

                    if (onEditClick != null || onViewLedgerClick != null || onImportStatementClick != null || onArchiveClick != null) {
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
                                            text = { Text("View Ledger") },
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
                                    if (onPayBillClick != null) {
                                        DropdownMenuItem(
                                            text = { Text("Pay Bill") },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Outlined.ReceiptLong,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                onPayBillClick()
                                            }
                                        )
                                    }
                                    if (supportsStatementImport && onImportStatementClick != null) {
                                        DropdownMenuItem(
                                            text = { Text("Import Statement") },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Filled.FileUpload,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                onImportStatementClick()
                                            }
                                        )
                                    }
                                    if (onArchiveClick != null) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "Archive",
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Filled.Archive,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                onArchiveClick()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!node.includeInNetWorth || isStealthActive) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f, fill = false),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!node.includeInNetWorth) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = finColors.expense.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "Excluded from Net Worth",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = finColors.expense,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (isStealthActive) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = finColors.walletBlue.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "Stealth ${node.displayPercentage.toInt()}%",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = finColors.walletBlue,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (!node.includeInNetWorth) {
                        Text(
                            text = "Tracking only",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            if (creditUtilization != null && creditUtilization.creditLimit > 0.0) {
                val pct = creditUtilization.utilizationPercentage
                val isHigh = pct >= 80.0
                val barColor = if (isHigh) finColors.expense else finColors.walletBlue
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Limit ${formatter.formatOverview(creditUtilization.creditLimit)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = "${pct.toInt()}% used",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isHigh) finColors.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (pct / 100.0).toFloat().coerceIn(0f, 1f) },
                    color = barColor,
                    trackColor = barColor.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }
    }
}
