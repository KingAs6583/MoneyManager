package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.debts.CounterpartyOption
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Modular sub-component for Debt/Loan type selection and counterparty contact resolution.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtLoanTypeSelectionCard(
    debtType: DebtType,
    onDebtTypeChange: (DebtType) -> Unit,
    isEditMode: Boolean,
    isOpeningBalance: Boolean,
    onOpeningBalanceChange: (Boolean) -> Unit,
    counterpartyName: String,
    onCounterpartyNameChange: (String) -> Unit,
    nameError: String?,
    availableContacts: List<CounterpartyOption>,
    selectedContactAccountId: Long?,
    onContactAccountSelect: (Long?, String) -> Unit,
    isNewContactMode: Boolean,
    onNewContactModeChange: (Boolean) -> Unit,
    formatter: FinancialPrivacyFormatter,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors
    val isLent = debtType == DebtType.LENT_TO_OTHER
    var showContactPickerSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Direction Selector: Lent vs Borrowed vs Bank Loan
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
                    text = "TRANSACTION TYPE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (!isEditMode) {
                                onDebtTypeChange(DebtType.LENT_TO_OTHER)
                            }
                        },
                        enabled = !isEditMode,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (debtType == DebtType.LENT_TO_OTHER) finColors.income else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (debtType == DebtType.LENT_TO_OTHER) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(
                            text = "I Lent",
                            fontSize = 12.sp,
                            fontWeight = if (debtType == DebtType.LENT_TO_OTHER) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            if (!isEditMode) {
                                onDebtTypeChange(DebtType.BORROWED_FROM_OTHER)
                            }
                        },
                        enabled = !isEditMode,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (debtType == DebtType.BORROWED_FROM_OTHER) finColors.rose else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (debtType == DebtType.BORROWED_FROM_OTHER) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(
                            text = "I Borrowed",
                            fontSize = 12.sp,
                            fontWeight = if (debtType == DebtType.BORROWED_FROM_OTHER) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            if (!isEditMode) {
                                onDebtTypeChange(DebtType.FORMAL_LOAN)
                            }
                        },
                        enabled = !isEditMode,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (debtType == DebtType.FORMAL_LOAN) finColors.walletBlue else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (debtType == DebtType.FORMAL_LOAN) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(
                            text = "Bank Loan",
                            fontSize = 12.sp,
                            fontWeight = if (debtType == DebtType.FORMAL_LOAN) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when (debtType) {
                        DebtType.LENT_TO_OTHER -> "Creates a Contact account under Receivables (Asset) and transfers money from your bank to them without distorting Net Worth."
                        DebtType.FORMAL_LOAN -> "Creates a Bank Loan account under Liabilities and tracks EMI repayment and amortized interest."
                        else -> "Creates a Contact account under Payables (Liability) and deposits money into your bank to be tracked for repayment."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1b. Origination Mode (New Cash Flow vs Pre-existing Opening Balance)
        if (!isEditMode) {
            val newChipLabel = when (debtType) {
                DebtType.LENT_TO_OTHER -> "New Lending (Cash Out)"
                DebtType.BORROWED_FROM_OTHER -> "New Borrowing (Cash In)"
                else -> "New Disbursal (Cash In)"
            }
            val modeDescription = if (!isOpeningBalance) {
                when (debtType) {
                    DebtType.LENT_TO_OTHER -> "Deducts lent principal from your selected bank/cash account."
                    DebtType.BORROWED_FROM_OTHER -> "Deposits borrowed amount into your selected bank/cash account."
                    else -> "Disburses loan principal directly into your bank account as cash inflow."
                }
            } else {
                when (debtType) {
                    DebtType.LENT_TO_OTHER -> "Records an existing receivable via Opening Balances Equity without deducting from your bank/cash."
                    DebtType.BORROWED_FROM_OTHER -> "Records an existing payable via Opening Balances Equity without depositing into your bank/cash."
                    else -> "Establishes loan liability balance against Opening Balances Equity without depositing money into your bank accounts."
                }
            }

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
                        text = if (debtType == DebtType.FORMAL_LOAN) "LOAN ORIGINATION MODE" else "ORIGINATION MODE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isOpeningBalance,
                            onClick = { onOpeningBalanceChange(false) },
                            label = {
                                Text(
                                    text = newChipLabel,
                                    fontSize = 11.sp,
                                    fontWeight = if (!isOpeningBalance) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.walletBlue,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = isOpeningBalance,
                            onClick = { onOpeningBalanceChange(true) },
                            label = {
                                Text(
                                    text = "Pre-existing (Opening)",
                                    fontSize = 11.sp,
                                    fontWeight = if (isOpeningBalance) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.walletBlue,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = modeDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. Counterparty Selection vs Creation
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
                val entityLabel = when (debtType) {
                    DebtType.LENT_TO_OTHER -> "Friend / Debtor"
                    DebtType.FORMAL_LOAN -> "Bank / Institution"
                    else -> "Friend / Creditor"
                }

                if (!isEditMode && availableContacts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isNewContactMode,
                            onClick = {
                                onNewContactModeChange(false)
                                if (selectedContactAccountId == null && availableContacts.isNotEmpty()) {
                                    val first = availableContacts.first()
                                    onContactAccountSelect(first.accountId, first.name)
                                }
                            },
                            label = {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Existing (${availableContacts.size})",
                                        fontSize = 11.sp,
                                        fontWeight = if (!isNewContactMode) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.walletBlue,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = isNewContactMode,
                            onClick = {
                                onNewContactModeChange(true)
                                onContactAccountSelect(null, "")
                            },
                            label = {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "+ Add New",
                                        fontSize = 11.sp,
                                        fontWeight = if (isNewContactMode) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.walletBlue,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (!isEditMode && !isNewContactMode && availableContacts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SELECT CONTACT ACCOUNT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )
                        OutlinedButton(
                            onClick = { showContactPickerSheet = true },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Browse All (${availableContacts.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val quickContacts = remember(availableContacts, selectedContactAccountId) {
                        val selected =
                            availableContacts.firstOrNull { it.accountId == selectedContactAccountId }
                        val top = availableContacts.take(5)
                        if (selected != null && top.none { it.accountId == selected.accountId }) {
                            listOf(selected) + top.take(4)
                        } else {
                            top
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickContacts.forEach { contact ->
                            val isSelected = selectedContactAccountId == contact.accountId
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    onContactAccountSelect(contact.accountId, contact.name)
                                },
                                label = {
                                    Text(
                                        text = "${contact.name} (${formatter.format(contact.currentBalance)})",
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (isLent) finColors.income else finColors.rose,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    if (showContactPickerSheet) {
                        var sheetSearchQuery by remember { mutableStateOf("") }
                        val filteredContacts = remember(availableContacts, sheetSearchQuery) {
                            if (sheetSearchQuery.isBlank()) {
                                availableContacts
                            } else {
                                availableContacts.filter {
                                    it.name.contains(sheetSearchQuery.trim(), ignoreCase = true)
                                }
                            }
                        }
                        ModalBottomSheet(onDismissRequest = { showContactPickerSheet = false }) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .imePadding()
                                    .padding(horizontal = 20.dp)
                                    .padding(bottom = 20.dp)
                            ) {
                                Text(
                                    text = "Select $entityLabel",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                MoneyManagerTextField(
                                    value = sheetSearchQuery,
                                    onValueChange = { sheetSearchQuery = it },
                                    label = "",
                                    placeholder = "Search ${entityLabel.lowercase()}...",
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = "Search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    trailingIcon = {
                                        if (sheetSearchQuery.isNotBlank()) {
                                            IconButton(onClick = { sheetSearchQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Default.Clear,
                                                    contentDescription = "Clear"
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                if (filteredContacts.isEmpty()) {
                                    Text(
                                        text = "No matching contacts found.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 16.dp)
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 360.dp)
                                    ) {
                                        items(
                                            items = filteredContacts,
                                            key = { it.accountId }
                                        ) { contact ->
                                            val isSelected =
                                                selectedContactAccountId == contact.accountId
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        onContactAccountSelect(
                                                            contact.accountId,
                                                            contact.name
                                                        )
                                                        showContactPickerSheet = false
                                                    }
                                                    .padding(vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    AccountAvatar(name = contact.name, size = 34.dp)
                                                    Column {
                                                        Text(
                                                            text = contact.name,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "Balance: ${
                                                                formatter.format(
                                                                    contact.currentBalance
                                                                )
                                                            }",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = if (isLent) finColors.income else finColors.rose
                                                    )
                                                }
                                            }
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(
                                                    alpha = 0.35f
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    MoneyManagerTextField(
                        value = counterpartyName,
                        onValueChange = onCounterpartyNameChange,
                        readOnly = isEditMode,
                        label = "$entityLabel Name",
                        placeholder = if (debtType == DebtType.FORMAL_LOAN) "e.g., HDFC Bank, Chase Auto" else "e.g., Rahul Sharma, Landlord, Colleague",
                        isError = nameError != null,
                        supportingText = nameError?.let {
                            {
                                Text(
                                    it,
                                    color = finColors.coral
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Duplicate detection alert if in new contact mode
                    if (!isEditMode && isNewContactMode && counterpartyName.trim().isNotEmpty()) {
                        val matchingExisting = availableContacts.firstOrNull {
                            it.name.equals(counterpartyName.trim(), ignoreCase = true)
                        }
                        if (matchingExisting != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Card(
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = finColors.coral.copy(alpha = 0.12f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onNewContactModeChange(false)
                                        onContactAccountSelect(
                                            matchingExisting.accountId,
                                            matchingExisting.name
                                        )
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = finColors.coral,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "A contact named '${matchingExisting.name}' already exists. Tap here to select them and avoid duplicate accounts.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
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
