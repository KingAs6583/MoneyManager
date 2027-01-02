package com.fidluc.moneymanager.feature.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.data.portability.StatementNarrationExtractor
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.FeatureInfoBottomSheet
import com.fidluc.moneymanager.core.ui.components.JournalDisplayResolver
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.feature.ledger.components.EditImportedRuleSheet
import com.fidluc.moneymanager.feature.ledger.components.TransactionDetailActionsSection
import com.fidluc.moneymanager.feature.ledger.components.TransactionDetailHeaderSection
import com.fidluc.moneymanager.feature.ledger.components.TransactionEnvelopeImpactCard
import com.fidluc.moneymanager.feature.ledger.components.TransactionLedgerLegsCard
import com.fidluc.moneymanager.feature.ledger.components.TransactionLinkedSplitsCard
import com.fidluc.moneymanager.feature.ledger.components.TransactionMetadataCard
import com.fidluc.moneymanager.ui.theme.financialColors

internal fun canOpenStatementImportInJournalEditor(
    transaction: com.fidluc.moneymanager.data.database.model.JournalWithLegs,
    editTarget: TransactionEditTarget,
    hasEnvelopeLinks: Boolean = false
): Boolean {
    if (transaction.journal.isVoided || transaction.journal.reversalOfId != null) return false
    if (hasEnvelopeLinks || transaction.legs.any { it.envelopeId != null }) return false
    return transaction.journal.sourceType == SourceType.STATEMENT_IMPORT &&
            transaction.journal.linkedAssetId == null &&
            editTarget !is TransactionEditTarget.MultiLegJournal &&
            editTarget !is TransactionEditTarget.Asset &&
            editTarget !is TransactionEditTarget.DebtOrLoan &&
            editTarget !is TransactionEditTarget.SecurityTrade
}

/**
 * Full-screen dedicated transaction detail view displaying complete double-entry legs,
 * envelope impacts, tax/frictional charges, and confirmation-guarded actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailScreen(
    viewModel: TransactionDetailViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSaveAsTemplate: (Long) -> Unit = {},
    onEditClick: (Long) -> Unit = {},
    onNavigateToEditAccount: (Long) -> Unit = {},
    onNavigateToEditAsset: (Long) -> Unit = {},
    onNavigateToEditLoanByAccount: (Long, Boolean, Long) -> Unit = { _, _, _ -> },
    onNavigateToEditSecurityTrade: (journalId: Long, brokerId: Long?) -> Unit = { _, _ -> },
    onNavigateToEditMultiLegJournal: (Long) -> Unit = {},
    onNavigateToTransaction: (Long) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val envelopeState by viewModel.envelopeState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showTopOverflowMenu by remember { mutableStateOf(false) }
    var showVoidConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.actionSuccessEvent.collect {
            onNavigateBack()
        }
    }

    if (showVoidConfirmDialog) {
        ConfirmationDialog(
            title = "Void Transaction",
            message = "Posts a balanced reversal entry and keeps this transaction in your audit history. Use Delete instead only to permanently remove a mistake.",
            onConfirm = {
                showVoidConfirmDialog = false
                viewModel.voidTransaction()
            },
            onDismiss = { showVoidConfirmDialog = false }
        )
    }

    if (showDeleteConfirmDialog) {
        ConfirmationDialog(
            title = "Delete Transaction",
            message = "Permanently removes this transaction from your ledger. This cannot be undone; use Void instead to keep an audit trail.",
            onConfirm = {
                showDeleteConfirmDialog = false
                viewModel.deleteTransaction()
            },
            onDismiss = { showDeleteConfirmDialog = false }
        )
    }

    val transaction = uiState.transaction
    var showHelpSheet by remember { mutableStateOf(false) }
    var showEditRuleSheet by remember { mutableStateOf(false) }

    if (showHelpSheet) {
        FeatureInfoBottomSheet(
            topic = HelpTopic.DOUBLE_ENTRY_LEGS,
            onDismissRequest = { showHelpSheet = false }
        )
    }

    if (showEditRuleSheet && transaction != null) {
        val expenseLeg =
            transaction.legs.firstOrNull { uiState.accountMap[it.accountId]?.type == AccountType.EXPENSE }
        val incomeLeg =
            transaction.legs.firstOrNull { uiState.accountMap[it.accountId]?.type == AccountType.INCOME }
        val isTransferTx = expenseLeg == null && incomeLeg == null
        val debitLeg = transaction.legs.firstOrNull { it.entryType == EntryType.DEBIT }
        val creditLeg = transaction.legs.firstOrNull { it.entryType == EntryType.CREDIT }
        val isExpTx = expenseLeg != null || incomeLeg == null
        val initialCatId = expenseLeg?.accountId ?: incomeLeg?.accountId
        ?: debitLeg?.accountId
        val seedText = transaction.journal.bankNarration?.takeIf { it.isNotBlank() }
            ?: transaction.journal.description
        val initialPattern = remember(seedText) {
            StatementNarrationExtractor.extractMerchantPattern(seedText)
        }
        val debitLegPair = debitLeg?.let { leg ->
            leg.accountId to (uiState.accountMap[leg.accountId]?.name ?: "Debit Account")
        }
        val creditLegPair = creditLeg?.let { leg ->
            leg.accountId to (uiState.accountMap[leg.accountId]?.name ?: "Credit Account")
        }
        val retainedBankLegAccountId =
            remember(transaction, expenseLeg, incomeLeg, isExpTx, isTransferTx) {
                if (isTransferTx) {
                    null
                } else {
                    val categoryLeg = expenseLeg ?: incomeLeg ?: transaction.legs.firstOrNull {
                        if (isExpTx) it.entryType == EntryType.DEBIT else it.entryType == EntryType.CREDIT
                    }
                    transaction.legs.firstOrNull { it != categoryLeg }?.accountId
                }
        }
        val filteredTransferAccounts =
            remember(uiState.transferAccounts, retainedBankLegAccountId) {
                if (retainedBankLegAccountId == null) uiState.transferAccounts
                else uiState.transferAccounts.filterNot { it.id == retainedBankLegAccountId }
            }
        EditImportedRuleSheet(
            initialTitle = transaction.journal.description,
            initialCategoryId = initialCatId,
            initialRulePattern = initialPattern,
            isExpense = isExpTx,
            isTransfer = isTransferTx,
            categories = if (isExpTx) uiState.expenseCategories else uiState.incomeCategories,
            transferAccounts = filteredTransferAccounts,
            expenseCategories = uiState.expenseCategories,
            incomeCategories = uiState.incomeCategories,
            debitLegAccount = debitLegPair,
            creditLegAccount = creditLegPair,
            onDismiss = { showEditRuleSheet = false },
            onSave = { newTitle, newCategoryId, saveRule, rulePattern, replacedAccountId ->
                if (newCategoryId != retainedBankLegAccountId) {
                    val isRuleExpense = if (isTransferTx && replacedAccountId != null) {
                        when {
                            uiState.expenseCategories.any { it.id == newCategoryId } -> true
                            uiState.incomeCategories.any { it.id == newCategoryId } -> false
                            else -> transaction.legs.firstOrNull { it.accountId == replacedAccountId }?.entryType == EntryType.DEBIT
                        }
                    } else {
                        isExpTx
                    }
                    val accepted = viewModel.updateImportedTransactionAndRule(
                        newTitle = newTitle,
                        newCategoryId = newCategoryId,
                        isExpense = isRuleExpense,
                        saveRule = saveRule,
                        rulePattern = rulePattern,
                        replacedAccountId = replacedAccountId ?: initialCatId
                    )
                    if (accepted) {
                        showEditRuleSheet = false
                    }
                }
            }
        )
    }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = "Transaction Details",
                subtitle = transaction?.journal?.description?.takeIf { it.isNotBlank() },
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    if (transaction != null) {
                        Box {
                            IconButton(onClick = { showTopOverflowMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More Options",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TopBarOverflowMenu(
                                expanded = showTopOverflowMenu,
                                onDismissRequest = { showTopOverflowMenu = false }
                            ) {
                                if (!transaction.journal.isVoided && transaction.journal.reversalOfId == null) {
                                    val editTarget = resolveTransactionEditTarget(
                                        transaction = transaction,
                                        accountMap = uiState.accountMap
                                    )
                                    val isSimpleImported =
                                        transaction.journal.sourceType == SourceType.STATEMENT_IMPORT &&
                                                transaction.legs.size == 2
                                    TopBarOverflowMenuItem(
                                        text = if (isSimpleImported) {
                                            "Full Editor (Date/Amount/Splits)"
                                        } else {
                                            "Edit Transaction"
                                        },
                                        icon = Icons.Default.Edit,
                                        onClick = {
                                            showTopOverflowMenu = false
                                            when (editTarget) {
                                                is TransactionEditTarget.Asset -> onNavigateToEditAsset(
                                                    editTarget.assetId
                                                )

                                                is TransactionEditTarget.DebtOrLoan -> onNavigateToEditLoanByAccount(
                                                    editTarget.accountId,
                                                    editTarget.isOpeningBalance,
                                                    transaction.journal.id
                                                )

                                                is TransactionEditTarget.Account -> onNavigateToEditAccount(
                                                    editTarget.accountId
                                                )

                                                is TransactionEditTarget.SecurityTrade -> onNavigateToEditSecurityTrade(
                                                    transaction.journal.id,
                                                    editTarget.brokerAccountId
                                                )

                                                is TransactionEditTarget.MultiLegJournal -> onNavigateToEditMultiLegJournal(
                                                    transaction.journal.id
                                                )

                                                is TransactionEditTarget.StandardTransaction -> onEditClick(
                                                    transaction.journal.id
                                                )
                                            }
                                        }
                                    )
                                    val canOpenInJournalEditor =
                                        canOpenStatementImportInJournalEditor(
                                            transaction = transaction,
                                            editTarget = editTarget,
                                            hasEnvelopeLinks = envelopeState.envelopeTransactions.isNotEmpty()
                                        )
                                    if (canOpenInJournalEditor) {
                                        TopBarOverflowMenuItem(
                                            text = "Open in Journal Editor",
                                            icon = Icons.Default.Edit,
                                            onClick = {
                                                showTopOverflowMenu = false
                                                onNavigateToEditMultiLegJournal(transaction.journal.id)
                                            }
                                        )
                                    }
                                }
                                TopBarOverflowMenuItem(
                                    text = "Save as Template",
                                    icon = Icons.Default.Bookmark,
                                    onClick = {
                                        showTopOverflowMenu = false
                                        onSaveAsTemplate(transaction.journal.id)
                                    }
                                )
                                TopBarOverflowMenuItem(
                                    text = "Help & Guide",
                                    icon = Icons.Outlined.Info,
                                    onClick = {
                                        showTopOverflowMenu = false
                                        showHelpSheet = true
                                    }
                                )
                                TopBarOverflowMenuItem(
                                    text = "Delete Transaction",
                                    icon = Icons.Default.Delete,
                                    isDestructive = true,
                                    onClick = {
                                        showTopOverflowMenu = false
                                        showDeleteConfirmDialog = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        if (transaction == null) {
            Box(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (uiState.isLoading) "Loading details..." else "Transaction not found.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val (totalDebit, isIncome, isExpense) = remember(transaction, uiState.accountMap) {
                val displayAmount = JournalDisplayResolver
                    .resolveDisplayAmount(legs = transaction.legs, viewingAccountId = null)
                var inc = false
                var exp = false
                for (leg in transaction.legs) {
                    val type = uiState.accountMap[leg.accountId]?.type
                    if (type == AccountType.INCOME) inc = true
                    if (type == AccountType.EXPENSE) exp = true
                }
                Triple(displayAmount, inc, exp)
            }
            val (amountPrefix, amountColor) = when {
                isIncome -> "+" to finColors.income
                isExpense -> "-" to finColors.expense
                else -> "" to finColors.walletBlue
            }

            val dateFormat = LocalDateFormat.current
            val dateString = remember(transaction.journal.timestamp, dateFormat) {
                DateUtils.formatDateWithTime(
                    timestampMillis = transaction.journal.timestamp,
                    datePattern = dateFormat,
                    timePattern = "hh:mm a"
                )
            }

            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TransactionDetailHeaderSection(
                    transaction = transaction,
                    accountMap = uiState.accountMap,
                    totalDebit = totalDebit,
                    isIncome = isIncome,
                    isExpense = isExpense,
                    amountPrefix = amountPrefix,
                    amountColor = amountColor,
                    dateString = dateString,
                    formatter = formatter
                )

                TransactionLedgerLegsCard(
                    transaction = transaction,
                    accountMap = uiState.accountMap,
                    formatter = formatter
                )

                if (envelopeState.envelopeTransactions.isNotEmpty()) {
                    TransactionEnvelopeImpactCard(
                        envelopeTransactions = envelopeState.envelopeTransactions,
                        envelopeMap = envelopeState.envelopeMap,
                        formatter = formatter
                    )
                }

                TransactionMetadataCard(
                    transaction = transaction,
                    importBatch = uiState.importBatch,
                    formatter = formatter
                )

                if (uiState.linkedSplits.isNotEmpty()) {
                    TransactionLinkedSplitsCard(
                        linkedSplits = uiState.linkedSplits,
                        formatter = formatter,
                        onNavigateToTransaction = onNavigateToTransaction
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                Spacer(modifier = Modifier.height(4.dp))

                TransactionDetailActionsSection(
                    transaction = transaction,
                    onEditRuleClick = { showEditRuleSheet = true },
                    onVoidClick = { showVoidConfirmDialog = true },
                    onDeleteClick = { showDeleteConfirmDialog = true }
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
