package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.feature.templates.components.TemplateDrawerBottomSheet

@Composable
internal fun AddTransactionBlueprintBar(
    bookmarks: List<TransactionBookmarkEntity>,
    currentTabType: String,
    paymentAccounts: List<AccountEntity>,
    depositAccounts: List<AccountEntity>,
    expenseCategories: List<AccountEntity>,
    incomeCategories: List<AccountEntity>,
    envelopes: List<EnvelopeEntity>,
    onApplyTemplate: (TransactionBookmarkEntity) -> Unit,
    onNavigateToSavedTemplates: () -> Unit
) {
    if (bookmarks.isEmpty()) return

    val matchingTemplates = remember(bookmarks, currentTabType) {
        bookmarks.filter { it.transactionType.equals(currentTabType, ignoreCase = true) }
    }
    var showTemplateDrawer by rememberSaveable { mutableStateOf(false) }

    val allActiveAccounts =
        remember(paymentAccounts, depositAccounts, expenseCategories, incomeCategories) {
            (paymentAccounts + depositAccounts + expenseCategories + incomeCategories).distinctBy { it.id }
        }

    Spacer(modifier = Modifier.height(10.dp))
    if (matchingTemplates.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                matchingTemplates.take(2).forEach { template ->
                    FilterChip(
                        selected = false,
                        onClick = { onApplyTemplate(template) },
                        label = {
                            Text(
                                template.title,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            }

            OutlinedButton(
                onClick = { showTemplateDrawer = true },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "Blueprints (${matchingTemplates.size})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "No $currentTabType blueprints saved",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = { showTemplateDrawer = true },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "Browse All (${bookmarks.size})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    if (showTemplateDrawer) {
        TemplateDrawerBottomSheet(
            templates = bookmarks,
            accounts = allActiveAccounts,
            envelopes = envelopes,
            initialTabType = currentTabType,
            onSelectTemplate = onApplyTemplate,
            onManageTemplates = onNavigateToSavedTemplates,
            onDismiss = { showTemplateDrawer = false }
        )
    }
}
