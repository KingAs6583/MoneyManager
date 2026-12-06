package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
    onNavigateToAssetCreation: ((String) -> Unit)? = null,
    onNavigateToInvestments: (() -> Unit)? = null,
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
            addNewLabel = "+ Add New Account",
            onNavigateToAssetCreation = onNavigateToAssetCreation,
            onNavigateToDebtHub = onNavigateToDebtLoan,
            onNavigateToInvestments = onNavigateToInvestments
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
            addNewLabel = "+ Add New Account",
            onNavigateToAssetCreation = onNavigateToAssetCreation,
            onNavigateToDebtHub = onNavigateToDebtLoan,
            onNavigateToInvestments = onNavigateToInvestments
        )
    }
}
