package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.data.database.entity.AccountEntity

/**
 * Step 1: Target financial account selection and file picker trigger.
 */
@Composable
fun StatementTargetFileStep(
    activeAccounts: List<AccountEntity>,
    selectedAccountId: Long?,
    onAccountSelected: (Long) -> Unit,
    onSelectFileClick: () -> Unit,
    modifier: Modifier = Modifier,
    pendingSandboxCount: Int = 0,
    statementKind: StatementKind = StatementKind.BANK,
    onStatementKindSelected: (StatementKind) -> Unit = {},
    onOpenSandbox: () -> Unit = {},
    onCreateAccountClick: () -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (pendingSandboxCount > 0) {
                androidx.compose.material3.OutlinedButton(
                    onClick = onOpenSandbox,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Review Sandbox ($pendingSandboxCount pending)",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                StatementKind.entries.forEach { kind ->
                    androidx.compose.material3.FilterChip(
                        selected = statementKind == kind,
                        onClick = { onStatementKindSelected(kind) },
                        label = { Text(kind.label, maxLines = 1, softWrap = false) }
                    )
                }
            }

            Text(
                text = "Target Account for Ingestion",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Select the bank, cash, or card account that corresponds to the statement file.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (activeAccounts.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No eligible bank, cash, or card account found.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = onCreateAccountClick) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Create Account")
                        }
                    }
                }
            } else {
                val selectedAccount = activeAccounts.firstOrNull { it.id == selectedAccountId }
                SearchableBottomSheetSelector(
                    label = "",
                    items = activeAccounts,
                    selectedItem = selectedAccount,
                    onSelect = { onAccountSelected(it.id) },
                    itemLabel = { it.name },
                    itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                    itemKey = { it.id },
                    searchPlaceholder = "Search account...",
                    placeholder = "Select Target Account"
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onSelectFileClick,
                enabled = activeAccounts.isNotEmpty() && selectedAccountId != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    Icons.Filled.FileUpload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Select CSV / Excel / PDF",
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "All parsing happens locally on-device — files never leave your phone.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
