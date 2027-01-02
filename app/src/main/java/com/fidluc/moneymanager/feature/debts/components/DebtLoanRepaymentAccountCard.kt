package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.debts.DebtLoanBankAccountsUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.concurrent.TimeUnit

/**
 * Modular sub-component for Debt/Loan settlement bank account selection, repayment schedule dates, and notes.
 */
@Composable
fun DebtLoanRepaymentAccountCard(
    modifier: Modifier = Modifier,
    isEditMode: Boolean,
    isOpeningBalance: Boolean,
    debtType: DebtType,
    bankAccountsState: DebtLoanBankAccountsUiState,
    selectedBankId: Long,
    onBankSelect: (Long) -> Unit,
    bankError: String?,
    startTimestamp: Long,
    onOpenStartDatePicker: () -> Unit,
    dueTimestamp: Long?,
    onOpenDueDatePicker: () -> Unit,
    onDueDateChange: (Long?) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    showDateFields: Boolean = true,
    isDirectToSeller: Boolean = false,
    onDirectToSellerChange: (Boolean) -> Unit = {},
    onContinueToAssetScreen: () -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    val isLent = debtType == DebtType.LENT_TO_OTHER

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Settlement Account Selector (Bank/Cash)
        if (!isEditMode && isOpeningBalance) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Historical loans are recorded via Opening Balances Equity. No bank or cash account is used for this transaction.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else if (!isEditMode) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    if (debtType == DebtType.FORMAL_LOAN) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            ) {
                                Text(
                                    text = "BUYING AN ASSET (DIRECT TO SELLER)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = "Turn on if the lender pays the seller directly for a car, home, or equipment.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isDirectToSeller,
                                onCheckedChange = onDirectToSellerChange
                            )
                        }
                    }

                    if (debtType == DebtType.FORMAL_LOAN && isDirectToSeller) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = finColors.walletBlue.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Asset-purchase loans are created on the Asset screen so the asset, loan, and purchase entry stay in sync without fake bank transactions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                androidx.compose.material3.Button(
                                    onClick = onContinueToAssetScreen,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Continue to Asset Screen",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = if (isLent) "PAID FROM (SOURCE ACCOUNT)" else "DEPOSITED TO (DESTINATION ACCOUNT)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (bankAccountsState.bankAccounts.isEmpty()) {
                            Text(
                                text = "No liquid bank or cash accounts found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                bankAccountsState.bankAccounts.forEach { acc ->
                                    val isSelected = selectedBankId == acc.id
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onBankSelect(acc.id) },
                                        label = {
                                            Text(
                                                text = acc.name,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = finColors.walletBlue,
                                            selectedLabelColor = finColors.onWalletBlue
                                        )
                                    )
                                }
                            }
                        }

                        if (bankError != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = bankError,
                                style = MaterialTheme.typography.bodySmall,
                                color = finColors.coral
                            )
                        }
                    }
                }
            }
        }

        // Schedule & Due Dates
        if (showDateFields) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = if (debtType == DebtType.FORMAL_LOAN) "LOAN DATES" else "SCHEDULE & DUE DATES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Loan Date (Disbursement / Start)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpenStartDatePicker() }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = if (debtType == DebtType.FORMAL_LOAN) "Start Date" else "Loan Date",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = DateUtils.formatDate(
                                            startTimestamp,
                                            LocalDateFormat.current
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Due Date (Editable for Personal IOUs; auto-calculated from tenure for Formal Loans)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (debtType != DebtType.FORMAL_LOAN) {
                                        Modifier.clickable { onOpenDueDatePicker() }
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = if (debtType == DebtType.FORMAL_LOAN) "Calculated Maturity" else "Due Date",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarMonth,
                                        contentDescription = null,
                                        tint = if (dueTimestamp != null) finColors.rose else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = dueTimestamp?.let {
                                            DateUtils.formatDate(it, LocalDateFormat.current)
                                        } ?: "Set tenure",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    if (debtType != DebtType.FORMAL_LOAN) {
                        Spacer(modifier = Modifier.height(10.dp))

                        // Quick Due Date Shortcuts
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                7 to "+7 Days",
                                15 to "+15 Days",
                                30 to "+30 Days",
                                60 to "+60 Days",
                                90 to "+90 Days"
                            ).forEach { (days, label) ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable {
                                        onDueDateChange(startTimestamp + TimeUnit.DAYS.toMillis(days.toLong()))
                                    }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(
                                            horizontal = 8.dp,
                                            vertical = 4.dp
                                        )
                                    )
                                }
                            }

                            if (dueTimestamp != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = finColors.coral.copy(alpha = 0.15f),
                                    modifier = Modifier.clickable { onDueDateChange(null) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(
                                            horizontal = 8.dp,
                                            vertical = 4.dp
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Clear",
                                            tint = finColors.coral,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Clear",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = finColors.coral
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Notes Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    RoundedCornerShape(16.dp)
                )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                MoneyManagerTextField(
                    value = notes,
                    onValueChange = onNotesChange,
                    label = "Notes / Reason (optional)",
                    placeholder = "e.g., Travel loan, Emergency help, Split bill",
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
