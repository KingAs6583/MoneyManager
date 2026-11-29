package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Modular sub-component for Account Transfer selection (From Account, To Account, and Debt/Loan shortcut).
 */
@Composable
fun TransferAccountSelectorCard(
    transferAccounts: List<AccountEntity>,
    selectedFromAccountId: Long?,
    onFromAccountSelected: (Long) -> Unit,
    selectedToAccountId: Long?,
    onToAccountSelected: (Long) -> Unit,
    onAddNewAccountClick: (field: String) -> Unit,
    onNavigateToDebtLoan: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TransactionBottomSheetSelector(
            label = "From Account",
            items = transferAccounts,
            selectedItem = transferAccounts.find { it.id == selectedFromAccountId },
            onSelect = { onFromAccountSelected(it.id) },
            itemLabel = { it.name },
            itemKey = { it.id },
            itemSecondaryLabel = {
                when (it.subType) {
                    AccountSubType.RECEIVABLE -> "Money Lent (Receivable)"
                    AccountSubType.PAYABLE -> "Money Borrowed (Payable)"
                    AccountSubType.LOAN -> "Loan / Debt"
                    AccountSubType.CREDIT_CARD -> "Credit Card"
                    AccountSubType.BANK -> "Bank Account"
                    AccountSubType.CASH -> "Cash"
                    else -> it.subType.name.replace("_", " ")
                }
            },
            searchPlaceholder = "Search account...",
            onAddNewClick = { onAddNewAccountClick("ASSET") },
            addNewLabel = "+ Add New Account"
        )

        TransactionBottomSheetSelector(
            label = "To Account",
            items = transferAccounts,
            selectedItem = transferAccounts.find { it.id == selectedToAccountId },
            onSelect = { onToAccountSelected(it.id) },
            itemLabel = { it.name },
            itemKey = { it.id },
            itemSecondaryLabel = {
                when (it.subType) {
                    AccountSubType.RECEIVABLE -> "Money Lent (Receivable)"
                    AccountSubType.PAYABLE -> "Money Borrowed (Payable)"
                    AccountSubType.LOAN -> "Loan / Debt"
                    AccountSubType.CREDIT_CARD -> "Credit Card"
                    AccountSubType.BANK -> "Bank Account"
                    AccountSubType.CASH -> "Cash"
                    else -> it.subType.name.replace("_", " ")
                }
            },
            searchPlaceholder = "Search account...",
            onAddNewClick = { onAddNewAccountClick("TRANSFER_TO") },
            addNewLabel = "+ Add New Account"
        )

        if (onNavigateToDebtLoan != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Surface(
                onClick = onNavigateToDebtLoan,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = finColors.walletBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lending or Borrowing Money?",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Track loans, due dates, and repayments in Lending & Debts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
