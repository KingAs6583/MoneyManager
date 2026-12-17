package com.fidluc.moneymanager.feature.templates.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Full-height searchable template drawer replacing horizontal scroll rows.
 * Features fast instant search, tab filters, rich card previews, and 1-tap booking.
 * Anchored to a stable viewport height with animated exit handling to eliminate jitter and flickering.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateDrawerBottomSheet(
    templates: List<TransactionBookmarkEntity>,
    accounts: List<AccountEntity>,
    envelopes: List<EnvelopeEntity>,
    initialTabType: String,
    onSelectTemplate: (TransactionBookmarkEntity) -> Unit,
    onManageTemplates: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilterType by remember { mutableStateOf(initialTabType.uppercase()) }

    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }
    val envelopesMap = remember(envelopes) { envelopes.associateBy { it.id } }

    val dismissWithAnimation: (() -> Unit) -> Unit = { onFinished ->
        coroutineScope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            if (!sheetState.isVisible) {
                onFinished()
            }
        }
    }

    val filteredTemplates = remember(templates, searchQuery, selectedFilterType) {
        templates.filter { template ->
            val matchesType = selectedFilterType == "ALL" || template.transactionType.equals(
                selectedFilterType,
                ignoreCase = true
            )
            val matchesSearch = if (searchQuery.isBlank()) {
                true
            } else {
                val q = searchQuery.trim().lowercase()
                val fromName = accountsMap[template.fromAccountId]?.name?.lowercase() ?: ""
                val toName = accountsMap[template.toAccountId]?.name?.lowercase() ?: ""
                val envName = template.envelopeId?.let { envelopesMap[it]?.name?.lowercase() } ?: ""
                template.title.lowercase().contains(q) ||
                        template.notes.lowercase().contains(q) ||
                        fromName.contains(q) ||
                        toName.contains(q) ||
                        envName.contains(q)
            }
            matchesType && matchesSearch
        }
    }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.80f)
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Transaction Blueprints",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap any template for 1-tap prefill",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = {
                        dismissWithAnimation {
                            onDismiss()
                            onManageTemplates()
                        }
                    }
                ) {
                    Text("Manage", fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Search input
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search blueprints or accounts...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Filter Chips Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL", "EXPENSE", "INCOME", "TRANSFER").forEach { type ->
                    val isSelected = selectedFilterType.equals(type, ignoreCase = true)
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilterType = type },
                        label = {
                            val label = when (type) {
                                "ALL" -> "All"
                                "EXPENSE" -> "Expense"
                                "INCOME" -> "Income"
                                else -> "Transfer"
                            }
                            Text(label, fontSize = 12.sp)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Templates List
            if (filteredTemplates.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching blueprints found",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredTemplates, key = { it.id }) { template ->
                        val fromAcc = accountsMap[template.fromAccountId]
                        val toAcc = accountsMap[template.toAccountId]
                        val envelope = template.envelopeId?.let { envelopesMap[it] }

                        val badgeColor = when (template.transactionType.uppercase()) {
                            "INCOME" -> finColors.income
                            "TRANSFER" -> finColors.transfer
                            else -> finColors.expense
                        }

                        Card(
                            onClick = {
                                dismissWithAnimation {
                                    onSelectTemplate(template)
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(badgeColor.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bookmark,
                                        contentDescription = null,
                                        tint = badgeColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = template.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    val subtitle = when (template.transactionType.uppercase()) {
                                        "INCOME" -> "${toAcc?.name ?: "Deposit"} <- ${fromAcc?.name ?: "Source"}"
                                        "TRANSFER" -> "${fromAcc?.name ?: "Source"} -> ${toAcc?.name ?: "Destination"}"
                                        else -> "${toAcc?.name ?: "Category"} via ${fromAcc?.name ?: "Account"}"
                                    }

                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (envelope != null || template.hasTax || template.inheritTaxFromProfile) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (envelope != null) {
                                                Text(
                                                    text = "Env: ${envelope.name}",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            if (template.inheritTaxFromProfile) {
                                                Text(
                                                    text = "Tax: Profile Default",
                                                    fontSize = 10.sp,
                                                    color = badgeColor,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            } else if (template.hasTax) {
                                                Text(
                                                    text = "Tax: ${template.taxRate}%",
                                                    fontSize = 10.sp,
                                                    color = badgeColor,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                if (template.amount > 0.0) {
                                    Text(
                                        text = formatter.format(template.amount),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Text(
                                        text = "Custom",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
