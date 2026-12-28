package com.fidluc.moneymanager.feature.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.data.portability.StatementNarrationExtractor
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.FeatureInfoBottomSheet
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.feature.ledger.components.EditImportedRuleSheet
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlin.math.abs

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
        val isExpTx = expenseLeg != null || incomeLeg == null
        val initialCatId = expenseLeg?.accountId ?: incomeLeg?.accountId
        ?: transaction.legs.firstOrNull { it.entryType == EntryType.DEBIT }?.accountId
        val seedText = transaction.journal.bankNarration?.takeIf { it.isNotBlank() }
            ?: transaction.journal.description
        val initialPattern = remember(seedText) {
            StatementNarrationExtractor.extractMerchantPattern(seedText)
        }
        val retainedBankLegAccountId = remember(transaction, expenseLeg, incomeLeg, isExpTx) {
            val categoryLeg = expenseLeg ?: incomeLeg ?: transaction.legs.firstOrNull {
                if (isExpTx) it.entryType == EntryType.DEBIT else it.entryType == EntryType.CREDIT
            }
            transaction.legs.firstOrNull { it != categoryLeg }?.accountId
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
            onDismiss = { showEditRuleSheet = false },
            onSave = { newTitle, newCategoryId, saveRule, rulePattern ->
                if (newCategoryId != retainedBankLegAccountId) {
                    val accepted = viewModel.updateImportedTransactionAndRule(
                        newTitle = newTitle,
                        newCategoryId = newCategoryId,
                        isExpense = isExpTx,
                        saveRule = saveRule,
                        rulePattern = rulePattern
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
                                if (!transaction.journal.isVoided) {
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
                val displayAmount =
                    com.fidluc.moneymanager.core.ui.components.JournalDisplayResolver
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

            val dateString = DateUtils.formatDate(
                transaction.journal.timestamp,
                "EEEE, dd MMMM yyyy • hh:mm a"
            )

            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Transaction Context Header (Type Badge, Title, Date, Amount)
                Column(modifier = Modifier.padding(top = 4.dp)) {
                    // Type Badge
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = amountColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = when {
                                isIncome -> "INCOME"
                                isExpense -> "EXPENSE"
                                else -> "TRANSFER"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = amountColor,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val legNote =
                        transaction.legs.map { it.notes }.firstOrNull { it.isNotBlank() }?.trim()
                            ?: ""
                    val journalDesc = transaction.journal.description.trim()
                    val isGenericDesc = journalDesc.isBlank() ||
                            journalDesc.equals("Expense", ignoreCase = true) ||
                            journalDesc.equals("Income", ignoreCase = true) ||
                            journalDesc.equals("Transfer", ignoreCase = true) ||
                            journalDesc.equals("Self Transfer", ignoreCase = true)

                    val incomeLeg =
                        transaction.legs.find { uiState.accountMap[it.accountId]?.type == AccountType.INCOME }
                    val expenseLeg =
                        transaction.legs.find { uiState.accountMap[it.accountId]?.type == AccountType.EXPENSE }
                    val categoryName = when {
                        incomeLeg != null -> uiState.accountMap[incomeLeg.accountId]?.name
                        expenseLeg != null -> uiState.accountMap[expenseLeg.accountId]?.name
                        else -> null
                    }

                    val detailTitle = when {
                        !isGenericDesc -> journalDesc
                        legNote.isNotBlank() -> legNote
                        categoryName != null -> categoryName
                        isIncome -> "Income Transaction"
                        isExpense -> "Expense Transaction"
                        else -> "Self Transfer"
                    }

                    // Description / Payee
                    Text(
                        text = detailTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Date & Time
                    Text(
                        text = dateString,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Amount
                    Text(
                        text = "$amountPrefix${formatter.format(totalDebit)}",
                        style = MaterialTheme.financialTypography.hero,
                        color = if (transaction.journal.isVoided) MaterialTheme.colorScheme.onSurfaceVariant else amountColor
                    )

                    if (transaction.journal.isVoided) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "VOIDED / REVERSED",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.expense,
                            modifier = Modifier
                                .background(
                                    finColors.expense.copy(alpha = 0.15f),
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // 2. Double-Entry Ledger Legs
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(14.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "LEDGER LEGS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )

                        transaction.legs.forEachIndexed { index, leg ->
                            val acc = uiState.accountMap[leg.accountId]
                            val accName = acc?.name ?: "Account"
                            val (legPrefix, legColor) = when (acc?.type) {
                                AccountType.INCOME -> if (leg.entryType == EntryType.CREDIT) "+" to finColors.income else "-" to finColors.expense
                                AccountType.EXPENSE -> if (leg.entryType == EntryType.DEBIT) "-" to finColors.expense else "+" to finColors.income
                                AccountType.LIABILITY -> if (leg.entryType == EntryType.DEBIT) "+" to finColors.income else "-" to finColors.expense
                                AccountType.ASSET, AccountType.EQUITY, null -> if (leg.entryType == EntryType.DEBIT) "+" to finColors.income else "-" to finColors.expense
                            }
                            val legRole =
                                if (leg.entryType == EntryType.DEBIT) "Debit (Dr)" else "Credit (Cr)"

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = accName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (acc != null) {
                                        Text(
                                            text = "${
                                                acc.subType.name.replace(
                                                    "_",
                                                    " "
                                                )
                                            } • $legRole",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "$legPrefix${formatter.format(leg.amount)}",
                                    style = MaterialTheme.financialTypography.medium,
                                    color = legColor
                                )
                            }
                            if (index < transaction.legs.size - 1) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                )
                            }
                        }
                    }
                }

                // 3. Virtual Envelope Impact (if any)
                if (uiState.envelopeTransactions.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                RoundedCornerShape(14.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "VIRTUAL ENVELOPE ALLOCATION",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.sp
                            )

                            uiState.envelopeTransactions.forEachIndexed { index, envTx ->
                                val envName =
                                    uiState.envelopeMap[envTx.envelopeId]?.name ?: "Envelope"
                                val isPositive = envTx.amount >= 0
                                val envPrefix = if (isPositive) "+" else "-"
                                val envColor =
                                    if (isPositive) finColors.income else finColors.expense

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = envName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$envPrefix${formatter.format(abs(envTx.amount))}",
                                        style = MaterialTheme.financialTypography.medium,
                                        color = envColor
                                    )
                                }
                                if (index < uiState.envelopeTransactions.size - 1) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Details & Sunk Costs Card
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(14.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "DETAILS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )

                        if (transaction.journal.referenceNo.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Reference #",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    transaction.journal.referenceNo,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Source",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val sourceLabel = when (transaction.journal.sourceType) {
                                SourceType.STATEMENT_IMPORT -> {
                                    val fmt = uiState.importBatch?.sourceName?.trim().orEmpty()
                                    if (fmt.isNotEmpty() && !fmt.equals(
                                            "STATEMENT_SANDBOX",
                                            ignoreCase = true
                                        )
                                    ) {
                                        val prettyFmt = when (fmt.uppercase()) {
                                            "EXCEL" -> "Excel"
                                            "PDF" -> "PDF"
                                            "CSV" -> "CSV"
                                            else -> fmt
                                        }
                                        "Statement Import · $prettyFmt"
                                    } else {
                                        "Statement Import"
                                    }
                                }

                                SourceType.RECURRING_RULE -> "Recurring Rule"
                                SourceType.DEPRECIATION -> "Depreciation"
                                SourceType.MANUAL -> "Manual"
                            }
                            Text(
                                sourceLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        uiState.importBatch?.fileName?.takeIf { it.isNotBlank() }?.let { fileName ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "Statement File",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    fileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        transaction.journal.paymentRail?.takeIf { it.isNotBlank() }?.let { rail ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Payment Rail",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    rail,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (transaction.journal.taxAmount > 0.0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Tax / GST",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    formatter.format(transaction.journal.taxAmount),
                                    style = MaterialTheme.financialTypography.small,
                                    color = finColors.coral
                                )
                            }
                        }

                        if (transaction.journal.frictionalCost > 0.0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Frictional Fees",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    formatter.format(transaction.journal.frictionalCost),
                                    style = MaterialTheme.financialTypography.small,
                                    color = finColors.coral
                                )
                            }
                        }

                        val notes =
                            transaction.legs.map { it.notes }.firstOrNull { it.isNotBlank() }
                        if (!notes.isNullOrBlank() && !notes.equals(
                                transaction.journal.description.trim(),
                                ignoreCase = true
                            )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    "Notes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                SelectionContainer {
                                    Text(
                                        notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        val bankNarration = transaction.journal.bankNarration?.trim()
                        if (!bankNarration.isNullOrBlank()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    "Original Bank Narration",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    SelectionContainer {
                                        Text(
                                            bankNarration,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (uiState.linkedSplits.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Linked P2P Splits",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            uiState.linkedSplits.forEach { split ->
                                if (split.isNavigable) {
                                    Surface(
                                        onClick = { onNavigateToTransaction(split.journalId) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = split.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = formatter.format(split.amount),
                                                style = MaterialTheme.financialTypography.small,
                                                fontWeight = FontWeight.SemiBold,
                                                color = finColors.walletBlue
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = split.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = formatter.format(split.amount),
                                                style = MaterialTheme.financialTypography.small,
                                                fontWeight = FontWeight.SemiBold,
                                                color = finColors.walletBlue
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                Spacer(modifier = Modifier.height(4.dp))

                // 5. Actions (Guard-Checked)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (transaction.journal.sourceType == SourceType.STATEMENT_IMPORT &&
                        !transaction.journal.isVoided &&
                        transaction.legs.size == 2 &&
                        transaction.journal.linkedAssetId == null
                    ) {
                        OutlinedButton(
                            onClick = { showEditRuleSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Edit & Save Rule",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (!transaction.journal.isVoided) {
                        OutlinedButton(
                            onClick = { showVoidConfirmDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Void / Reverse Transaction",
                                fontWeight = FontWeight.Bold,
                                color = finColors.gold
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = {},
                            enabled = false,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Transaction Already Voided",
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { showDeleteConfirmDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = finColors.rose,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Delete Transaction",
                            fontWeight = FontWeight.Bold,
                            color = finColors.rose
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

internal sealed interface TransactionEditTarget {
    data class Asset(val assetId: Long) : TransactionEditTarget
    data class DebtOrLoan(val accountId: Long, val isOpeningBalance: Boolean) :
        TransactionEditTarget

    data class Account(val accountId: Long) : TransactionEditTarget
    data class SecurityTrade(val brokerAccountId: Long?) : TransactionEditTarget
    data object MultiLegJournal : TransactionEditTarget
    data object StandardTransaction : TransactionEditTarget
}

private val TDS_ACCOUNT_NAMES = setOf(
    "tax withholding / receivable",
    "tds receivable",
    "tax deducted at source (tds)"
)

internal fun isTdsWithholdingAccount(account: AccountEntity?): Boolean {
    if (account == null) return false
    return account.subType == AccountSubType.RECEIVABLE &&
            (account.id == 9L || account.name.trim().lowercase() in TDS_ACCOUNT_NAMES)
}

internal fun isLoanOriginationDescription(description: String): Boolean {
    val normalized = description.trim()
    return normalized.startsWith("Loan disbursed from ", ignoreCase = true) ||
            normalized.startsWith("Loan Disbursal", ignoreCase = true) ||
            normalized.startsWith("Opening Balance:", ignoreCase = true)
}

internal fun resolveTransactionEditTarget(
    transaction: JournalWithLegs,
    accountMap: Map<Long, AccountEntity>
): TransactionEditTarget {
    val hasIncomeLeg = transaction.legs.any { accountMap[it.accountId]?.type == AccountType.INCOME }
    val hasExpenseLeg =
        transaction.legs.any { accountMap[it.accountId]?.type == AccountType.EXPENSE }
    val hasEquityLeg = transaction.legs.any { accountMap[it.accountId]?.type == AccountType.EQUITY }

    // Only treat genuine opening-balance entries as account-edit targets; never misroute
    // income/expense transactions (such as TDS-bearing income entries).
    val isOpeningBalance = hasEquityLeg &&
            !hasIncomeLeg &&
            !hasExpenseLeg &&
            (transaction.legs.size == 2 ||
                    transaction.journal.description.startsWith(
                        "Opening Balance:",
                        ignoreCase = true
                    ))

    val assetId = transaction.journal.linkedAssetId
    val isPhysicalAssetTx = assetId != null && transaction.legs.any {
        accountMap[it.accountId]?.subType == AccountSubType.PHYSICAL_ASSET
    }

    // Formal loans (including EMI + interest expense legs) should always route to the loan screen.
    // Receivables/payables only route to debt/loan screens when they are not TDS withholding legs
    // and not part of an income/expense transaction.
    val formalLoanAccountId = transaction.legs.firstOrNull {
        accountMap[it.accountId]?.subType == AccountSubType.LOAN
    }?.accountId
    val personalDebtAccountId = if (!hasExpenseLeg && !hasIncomeLeg) {
        transaction.legs.firstOrNull { leg ->
            val acc = accountMap[leg.accountId]
            acc != null &&
                    !isTdsWithholdingAccount(acc) &&
                    (acc.subType == AccountSubType.RECEIVABLE || acc.subType == AccountSubType.PAYABLE)
        }?.accountId
    } else {
        null
    }
    val debtOrLoanAccountId = formalLoanAccountId ?: personalDebtAccountId

    val openingNonEquityAccountId = if (isOpeningBalance) {
        transaction.legs.firstOrNull {
            accountMap[it.accountId]?.type != AccountType.EQUITY
        }?.accountId
    } else {
        null
    }
    val isSecurityTx = transaction.legs.any {
        accountMap[it.accountId]?.isInternalSecurityAccount() == true
    }
    val brokerAccountId = if (isSecurityTx) {
        transaction.legs.firstOrNull { leg ->
            val acc = accountMap[leg.accountId]
            acc != null && !acc.isInternalSecurityAccount() && acc.type == AccountType.ASSET
        }?.accountId
    } else {
        null
    }

    val hasTdsLeg = transaction.legs.any { isTdsWithholdingAccount(accountMap[it.accountId]) }
    val isExplicitMultiLeg =
        transaction.journal.referenceNo == TransactionRepository.MULTI_LEG_JOURNAL_REF
    val isBalanceSheetMultiLeg =
        transaction.legs.size >= 3 && !hasTdsLeg && !hasIncomeLeg && !hasExpenseLeg

    return when {
        isExplicitMultiLeg -> TransactionEditTarget.MultiLegJournal
        isPhysicalAssetTx -> TransactionEditTarget.Asset(assetId)
        debtOrLoanAccountId != null -> TransactionEditTarget.DebtOrLoan(
            accountId = debtOrLoanAccountId,
            isOpeningBalance = isOpeningBalance
        )

        openingNonEquityAccountId != null -> TransactionEditTarget.Account(openingNonEquityAccountId)
        isSecurityTx -> TransactionEditTarget.SecurityTrade(brokerAccountId)
        isBalanceSheetMultiLeg -> TransactionEditTarget.MultiLegJournal
        else -> TransactionEditTarget.StandardTransaction
    }
}


