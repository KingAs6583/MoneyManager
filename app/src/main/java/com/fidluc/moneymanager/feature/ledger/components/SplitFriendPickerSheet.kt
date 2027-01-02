package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

@Immutable
data class PersonalDebtContactOption(
    val name: String,
    val netBalance: Double // +ve: friend owes user (Debtor); -ve: user owes friend (Creditor)
)

/**
 * Bottom sheet for selecting existing Personal Debt contacts (both Debtors & Creditors)
 * or adding a new friend inline when splitting an expense.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitFriendPickerSheet(
    availableContacts: List<PersonalDebtContactOption>,
    selectedNames: Set<String>,
    onToggleContact: (PersonalDebtContactOption) -> Unit,
    onAddNewFriend: (String) -> Unit,
    onDismiss: () -> Unit,
    formatter: FinancialPrivacyFormatter
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var newFriendName by remember { mutableStateOf("") }

    val filteredContacts = remember(availableContacts, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) availableContacts
        else availableContacts.filter { it.name.contains(q, ignoreCase = true) }
    }
    val finColors = MaterialTheme.financialColors

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Select Friends to Split",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search existing persons...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Quick inline Add New Friend row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = newFriendName,
                    onValueChange = { newFriendName = it },
                    placeholder = { Text("New friend name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        val clean = newFriendName.toStandardizedName()
                        if (clean.isNotBlank()) {
                            onAddNewFriend(clean)
                            newFriendName = ""
                        }
                    },
                    enabled = newFriendName.trim().isNotBlank()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            if (filteredContacts.isEmpty()) {
                Text(
                    text = if (availableContacts.isEmpty()) {
                        "No existing personal debt contacts yet. Add a friend above."
                    } else {
                        "No matching friends found."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    items(
                        items = filteredContacts,
                        key = { it.name.lowercase() },
                        contentType = { "contact_row" }
                    ) { contact ->
                        val isChecked =
                            selectedNames.any { it.equals(contact.name, ignoreCase = true) }
                        val balanceLabel = when {
                            contact.netBalance > 0.005 -> "Owes you ${formatter.format(contact.netBalance)}"
                            contact.netBalance < -0.005 -> "You owe ${formatter.format(abs(contact.netBalance))}"
                            else -> "Settled"
                        }
                        val balanceColor = when {
                            contact.netBalance > 0.005 -> finColors.income
                            contact.netBalance < -0.005 -> finColors.expense
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleContact(contact) }
                                .padding(vertical = 8.dp)
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { onToggleContact(contact) }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = balanceLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = balanceColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
