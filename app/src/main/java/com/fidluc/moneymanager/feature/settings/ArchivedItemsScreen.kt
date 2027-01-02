package com.fidluc.moneymanager.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.EmptyStateView
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.ui.theme.financialColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivedItemsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToAccountDetail: (Long) -> Unit = {},
    onNavigateToCategoryDetail: (Long) -> Unit = {},
    onNavigateToEnvelopeDetail: (Long) -> Unit = {}
) {
    val archivedState by viewModel.archivedItemsState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0: Accounts, 1: Categories, 2: Envelopes
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var pendingDeleteEnvelopeId by rememberSaveable {
        mutableStateOf<Long?>(null)
    }
    val pendingDeleteEnvelope = remember(pendingDeleteEnvelopeId, archivedState.archivedEnvelopes) {
        pendingDeleteEnvelopeId?.let { id ->
            archivedState.archivedEnvelopes.firstOrNull { it.id == id }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val archivedAccountsOnly = remember(archivedState.archivedAccounts) {
        archivedState.archivedAccounts.filter {
            it.type != AccountType.INCOME && it.type != AccountType.EXPENSE
        }
    }
    val archivedCategoriesOnly = remember(archivedState.archivedAccounts) {
        archivedState.archivedAccounts.filter {
            it.type == AccountType.INCOME || it.type == AccountType.EXPENSE
        }
    }

    val q = searchQuery.trim().lowercase()
    val filteredAccounts = remember(archivedAccountsOnly, q) {
        if (q.isEmpty()) archivedAccountsOnly
        else archivedAccountsOnly.filter {
            it.name.lowercase().contains(q) || it.subType.name.lowercase().contains(q)
        }
    }
    val filteredCategories = remember(archivedCategoriesOnly, q) {
        if (q.isEmpty()) archivedCategoriesOnly
        else archivedCategoriesOnly.filter {
            it.name.lowercase().contains(q) || it.type.name.lowercase().contains(q)
        }
    }
    val filteredEnvelopes = remember(archivedState.archivedEnvelopes, q) {
        if (q.isEmpty()) archivedState.archivedEnvelopes
        else archivedState.archivedEnvelopes.filter {
            it.name.lowercase().contains(q) || it.envelopeType.name.lowercase().contains(q)
        }
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Archived Items",
                subtitle = "Tap an item to inspect or restore it",
                onNavigateBack = onNavigateBack
            )
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search archived items...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "tab_accounts") {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = {
                            Text(
                                text = "Accounts (${archivedAccountsOnly.size})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
                item(key = "tab_categories") {
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = {
                            Text(
                                text = "Categories (${archivedCategoriesOnly.size})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
                item(key = "tab_envelopes") {
                    FilterChip(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        label = {
                            Text(
                                text = "Envelopes (${archivedState.archivedEnvelopes.size})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val isTabEmpty = when (selectedTab) {
                0 -> filteredAccounts.isEmpty()
                1 -> filteredCategories.isEmpty()
                else -> filteredEnvelopes.isEmpty()
            }

            if (isTabEmpty) {
                val emptyTitle = when (selectedTab) {
                    0 -> "No Archived Accounts"
                    1 -> "No Archived Categories"
                    else -> "No Archived Envelopes"
                }
                EmptyStateView(
                    title = emptyTitle,
                    subtitle = if (q.isNotEmpty()) "Try a different search keyword." else "Archived items will appear here so you can restore them anytime.",
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    contentPadding = screenListContentPadding(
                        top = 8.dp,
                        extraBottom = innerPadding.calculateBottomPadding() + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    when (selectedTab) {
                        0 -> items(
                            items = filteredAccounts,
                            key = { "arch_acc_${it.id}" },
                            contentType = { "archived_account" }
                        ) { account ->
                            ArchivedEntryCard(
                                title = account.name,
                                subtitle = "${account.type.name} • ${
                                    account.subType.name.replace(
                                        "_",
                                        " "
                                    )
                                } • ${account.currency}",
                                onClick = { onNavigateToAccountDetail(account.id) },
                                onRestore = { viewModel.restoreAccount(account) }
                            )
                        }

                        1 -> items(
                            items = filteredCategories,
                            key = { "arch_cat_${it.id}" },
                            contentType = { "archived_category" }
                        ) { category ->
                            val typeLabel =
                                if (category.type == AccountType.INCOME) "Income Category" else "Expense Category"
                            ArchivedEntryCard(
                                title = category.name,
                                subtitle = typeLabel,
                                subtitleColor = if (category.type == AccountType.INCOME) finColors.income else finColors.expense,
                                onClick = { onNavigateToCategoryDetail(category.id) },
                                onRestore = { viewModel.restoreAccount(category) }
                            )
                        }

                        else -> items(
                            items = filteredEnvelopes,
                            key = { "arch_env_${it.id}" },
                            contentType = { "archived_envelope" }
                        ) { envelope ->
                            ArchivedEntryCard(
                                title = envelope.name,
                                subtitle = envelope.envelopeType.name.replace("_", " "),
                                onClick = { onNavigateToEnvelopeDetail(envelope.id) },
                                onRestore = { viewModel.restoreEnvelope(envelope) },
                                onDelete = { pendingDeleteEnvelopeId = envelope.id }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDeleteEnvelope?.let { envelope ->
        ConfirmationDialog(
            title = "Delete Envelope Permanently?",
            message = "Deleting \"${envelope.name}\" permanently removes this archived envelope, its rules, and its virtual movement history. Physical bank and ledger transactions remain untouched.",
            confirmButtonText = "Delete",
            isDestructive = true,
            onConfirm = {
                viewModel.deleteArchivedEnvelope(envelope)
                pendingDeleteEnvelopeId = null
            },
            onDismiss = { pendingDeleteEnvelopeId = null }
        )
    }
}

@Composable
private fun ArchivedEntryCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onRestore: () -> Unit,
    onDelete: (() -> Unit)? = null,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    FinanceCard(
        onClick = onClick,
        contentPadding = 14.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = formatter.titleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = subtitleColor,
                    maxLines = formatter.subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete permanently",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                OutlinedButton(
                    onClick = onRestore,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "Restore",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
