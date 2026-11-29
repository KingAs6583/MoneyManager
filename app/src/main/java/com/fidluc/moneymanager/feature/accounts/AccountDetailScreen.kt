package com.fidluc.moneymanager.feature.accounts

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.CashFlowSummaryStrip
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.FinancialListItem
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.PeriodSummaryHeader
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.icons.ArrowDropDown
import com.fidluc.moneymanager.core.ui.icons.ArrowDropUp
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailScreen(
    viewModel: AccountDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToEditAccount: (accountId: Long) -> Unit = {},
    onNavigateToCreateAsset: (name: String, cost: Double?, notes: String, includeInNetWorth: Boolean) -> Unit = { _, _, _, _ -> },
    onNavigateToAssetHistory: (assetId: Long) -> Unit = {},
    onNavigateToImportStatement: (accountId: Long) -> Unit = {}
) {
    val headerState by viewModel.headerUiState.collectAsStateWithLifecycle()
    val linkedAsset by viewModel.linkedAsset.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var showEnvelopeTransferSheet by remember { mutableStateOf(false) }
    var showAccountTransferSheet by remember { mutableStateOf(false) }
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var isHeaderExpanded by rememberSaveable { mutableStateOf(true) }

    val tabs = listOf("Transactions", "Category Slices")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    AppScreenContainer(
        topBar = {
            val context = LocalContext.current
            DrilldownTopBar(
                title = headerState.account?.name ?: "Account Details",
                subtitle = headerState.account?.type?.name?.replace("_", " "),
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    if (headerState.isPersonAccount) {
                        IconButton(onClick = {
                            val shareText =
                                viewModel.buildShareableStatementText(formatter.currencySymbol)
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, shareText)
                                type = "text/plain"
                            }
                            val shareIntent = Intent.createChooser(sendIntent, "Share Statement")
                            context.startActivity(shareIntent)
                        }) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share Statement",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    headerState.account?.let { account ->
                        var showOverflowMenu by remember { mutableStateOf(false) }

                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More Options",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TopBarOverflowMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                TopBarOverflowMenuItem(
                                    text = "Edit Account",
                                    icon = Icons.Default.Edit,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToEditAccount(account.id)
                                    }
                                )
                                TopBarOverflowMenuItem(
                                    text = "Transfer to Account",
                                    icon = Icons.Default.DateRange,
                                    onClick = {
                                        showOverflowMenu = false
                                        showAccountTransferSheet = true
                                    }
                                )
                                if (account.type == AccountType.ASSET && account.subType != AccountSubType.PHYSICAL_ASSET) {
                                    TopBarOverflowMenuItem(
                                        text = "Capitalize as Asset",
                                        icon = Icons.Default.Add,
                                        onClick = {
                                            showOverflowMenu = false
                                            onNavigateToCreateAsset(
                                                account.name,
                                                headerState.balance,
                                                account.notes,
                                                account.includeInNetWorth
                                            )
                                        }
                                    )
                                }
                                if (account.subType == AccountSubType.BANK || account.subType == AccountSubType.CREDIT_CARD || account.subType == AccountSubType.CASH) {
                                    TopBarOverflowMenuItem(
                                        text = "Import Statement",
                                        icon = Icons.Filled.FileUpload,
                                        onClick = {
                                            showOverflowMenu = false
                                            onNavigateToImportStatement(account.id)
                                        }
                                    )
                                }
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
        if (headerState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Ultra-Compact Balance Header Card
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (headerState.isPersonAccount) {
                            // Person Account (Lending & Borrowing) Header
                            val positionLabel = when {
                                headerState.balance > 0.0 -> "OWES YOU"
                                headerState.balance < 0.0 -> "YOU OWE"
                                else -> "SETTLED IN FULL"
                            }
                            val positionColor = when {
                                headerState.balance > 0.0 -> finColors.income
                                headerState.balance < 0.0 -> finColors.expense
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = positionLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = positionColor,
                                    letterSpacing = 1.sp
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatter.format(abs(headerState.balance)),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = positionColor
                                    )
                                    IconButton(
                                        onClick = { isHeaderExpanded = !isHeaderExpanded },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isHeaderExpanded) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                                            contentDescription = if (isHeaderExpanded) "Collapse Header" else "Expand Header",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(visible = isHeaderExpanded) {
                                Column {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = { showAccountTransferSheet = true },
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text(
                                                text = "Record Payment",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (headerState.isCreditCard) {
                            // Credit Card Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "OUTSTANDING BALANCE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 1.sp
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatter.format(headerState.balance),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (headerState.balance > 0.0) finColors.expense else finColors.income
                                    )
                                    IconButton(
                                        onClick = { isHeaderExpanded = !isHeaderExpanded },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isHeaderExpanded) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                                            contentDescription = if (isHeaderExpanded) "Collapse Header" else "Expand Header",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = isHeaderExpanded) {
                                Column {
                                    if (headerState.creditLimit > 0.0) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = {
                                                (headerState.creditUtilizationPercent / 100.0).toFloat()
                                                    .coerceIn(0f, 1f)
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(3.dp)),
                                            color = if (headerState.creditUtilizationPercent > 70.0) finColors.expense else if (headerState.creditUtilizationPercent > 30.0) finColors.gold else finColors.income,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Limit: ${formatter.format(headerState.creditLimit)} (${
                                                    String.format(
                                                        Locale.US,
                                                        "%.1f%%",
                                                        headerState.creditUtilizationPercent
                                                    )
                                                })",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "Available: ${formatter.format(headerState.availableCredit)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }

                                    if (headerState.paymentDueDay > 0 || headerState.billingCycleDay > 0) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            if (headerState.billingCycleDay > 0) {
                                                Text(
                                                    text = "Cycle Day: ${headerState.billingCycleDay}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (headerState.paymentDueDay > 0) {
                                                Text(
                                                    text = "Payment Due: Day ${headerState.paymentDueDay}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = finColors.expense
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = { showAccountTransferSheet = true },
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text(
                                                text = "Pay Card Bill",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = finColors.expense
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (headerState.isLoanAccount) {
                            // Formal Loan Account Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "REMAINING LOAN PRINCIPAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 1.sp
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatter.format(abs(headerState.balance)),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (headerState.balance > 0.0) finColors.expense else finColors.income
                                    )
                                    IconButton(
                                        onClick = { isHeaderExpanded = !isHeaderExpanded },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isHeaderExpanded) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                                            contentDescription = if (isHeaderExpanded) "Collapse Header" else "Expand Header",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = isHeaderExpanded) {
                                Column {
                                    Spacer(modifier = Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = { showAccountTransferSheet = true },
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text(
                                                text = "Record Payment",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = finColors.expense
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // Standard Liquid Account Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "CURRENT BALANCE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 1.sp
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatter.format(headerState.balance),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (headerState.balance >= 0.0) finColors.income else finColors.expense
                                    )
                                    IconButton(
                                        onClick = { isHeaderExpanded = !isHeaderExpanded },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isHeaderExpanded) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                                            contentDescription = if (isHeaderExpanded) "Collapse Header" else "Expand Header",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = isHeaderExpanded) {
                                Column {
                                    Spacer(modifier = Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = { showEnvelopeTransferSheet = true },
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text(
                                                text = "To Envelope",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = finColors.walletBlue
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        TextButton(
                                            onClick = { showAccountTransferSheet = true },
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text(
                                                text = "Transfer",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                PeriodSummaryHeader(
                    dateLabel = headerState.selectedDateLabel,
                    onPreviousClick = { viewModel.onPreviousPeriod() },
                    onNextClick = { viewModel.onNextPeriod() },
                    onDateClick = {
                        if (headerState.viewMode != AccountDetailViewMode.ALL_TIME) {
                            showDatePickerDialog = true
                        }
                    },
                    actionsSlot = {
                        if (headerState.isPersonAccount) {
                            FilterChip(
                                selected = headerState.viewMode == AccountDetailViewMode.MONTH,
                                onClick = { viewModel.setViewMode(AccountDetailViewMode.MONTH) },
                                label = {
                                    Text(
                                        "Month",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                modifier = Modifier.heightIn(min = 32.dp)
                            )
                            FilterChip(
                                selected = headerState.viewMode == AccountDetailViewMode.ALL_TIME,
                                onClick = { viewModel.setViewMode(AccountDetailViewMode.ALL_TIME) },
                                label = {
                                    Text(
                                        "All Time",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                modifier = Modifier.heightIn(min = 32.dp)
                            )
                        } else {
                            FilterChip(
                                selected = headerState.viewMode == AccountDetailViewMode.DAY,
                                onClick = { viewModel.setViewMode(AccountDetailViewMode.DAY) },
                                label = {
                                    Text(
                                        "Day",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                modifier = Modifier.heightIn(min = 32.dp)
                            )
                            FilterChip(
                                selected = headerState.viewMode == AccountDetailViewMode.MONTH,
                                onClick = { viewModel.setViewMode(AccountDetailViewMode.MONTH) },
                                label = {
                                    Text(
                                        "Month",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                modifier = Modifier.heightIn(min = 32.dp)
                            )
                        }
                    },
                    summarySlot = {
                        CashFlowSummaryStrip(
                            inflow = headerState.periodInflow,
                            outflow = headerState.periodOutflow,
                            showNet = false,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                        )
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (headerState.isPersonAccount) {
                    val txState by viewModel.transactionsTabUiState.collectAsStateWithLifecycle()
                    AccountTransactionsTab(
                        transactions = txState.transactions,
                        viewingAccountId = headerState.account?.id ?: 0L,
                        accountEntity = headerState.account,
                        accountMap = txState.accountMap,
                        runningBalances = txState.runningBalances,
                        onNavigateToTransactionDetail = onNavigateToTransactionDetail,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Sub-Tabs Header: Transactions vs Category Slices
                    SecondaryTabRow(
                        selectedTabIndex = pagerState.currentPage,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        tabs.forEachIndexed { index, title ->
                            Tab(
                                selected = pagerState.currentPage == index,
                                onClick = {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(
                                            index
                                        )
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 4.dp),
                                text = { Text(title, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }

                    // Sub-Tabs Content
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (page) {
                            0 -> {
                                val txState by viewModel.transactionsTabUiState.collectAsStateWithLifecycle()
                                AccountTransactionsTab(
                                    transactions = txState.transactions,
                                    viewingAccountId = headerState.account?.id ?: 0L,
                                    accountEntity = headerState.account,
                                    accountMap = txState.accountMap,
                                    runningBalances = txState.runningBalances,
                                    onNavigateToTransactionDetail = onNavigateToTransactionDetail
                                )
                            }

                            1 -> {
                                val slicesState by viewModel.categorySlicesTabUiState.collectAsStateWithLifecycle()
                                AccountCategorySlicesTab(
                                    slices = slicesState.categorySlices
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal: Date Picker Dialog
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = headerState.selectedDateMillis
        )
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePickerDialog = false },
            onConfirm = { selectedMillis ->
                selectedMillis?.let { viewModel.onSelectDate(it) }
                showDatePickerDialog = false
            }
        )
    }

    // Modal: Move to Envelope
    if (showEnvelopeTransferSheet) {
        val pickersState by viewModel.auxiliaryPickersUiState.collectAsStateWithLifecycle()
        MoveToEnvelopeSheet(
            envelopes = pickersState.activeEnvelopes,
            categories = pickersState.expenseCategories,
            onDismiss = { showEnvelopeTransferSheet = false },
            onConfirm = { envelopeId, categoryId, amount, notes ->
                viewModel.transferToEnvelope(envelopeId, categoryId, amount, notes)
                showEnvelopeTransferSheet = false
            }
        )
    }

    // Modal: Transfer to Another Account
    if (showAccountTransferSheet) {
        val pickersState by viewModel.auxiliaryPickersUiState.collectAsStateWithLifecycle()
        TransferToAccountSheet(
            otherAccounts = pickersState.otherAccounts,
            onDismiss = { showAccountTransferSheet = false },
            onConfirm = { targetId, amount, notes ->
                viewModel.transferToAccount(targetId, amount, notes)
                showAccountTransferSheet = false
            }
        )
    }
}

@Composable
private fun AccountTransactionsTab(
    transactions: List<JournalWithLegs>,
    viewingAccountId: Long,
    accountEntity: AccountEntity?,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    modifier: Modifier = Modifier,
    accountMap: Map<Long, AccountEntity> = emptyMap(),
    runningBalances: Map<Long, Double> = emptyMap()
) {
    if (transactions.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No transactions linked to this account on this date.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        val effectiveMap = remember(accountMap, accountEntity) {
            if (accountMap.isNotEmpty()) accountMap
            else if (accountEntity != null) mapOf(accountEntity.id to accountEntity)
            else emptyMap()
        }
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = screenListContentPadding(hasFab = false),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                items = transactions,
                key = { "acc_tx_${it.journal.id}" },
                contentType = { "transaction" }
            ) { item ->
                StandardTransactionCard(
                    transaction = item,
                    accountMap = effectiveMap,
                    viewingAccountId = viewingAccountId,
                    allowExpand = true,
                    runningBalance = runningBalances[item.journal.id],
                    onCardClick = { onNavigateToTransactionDetail(item.journal.id) },
                    onDetailClick = { onNavigateToTransactionDetail(item.journal.id) }
                )
            }
        }
    }
}

@Composable
private fun AccountCategorySlicesTab(
    slices: List<AccountCategorySlice>
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    if (slices.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No category breakdowns available for this account on this date.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = screenListContentPadding(hasFab = false),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SectionHeader(
                    title = "Category Breakdown Slices",
                    badgeText = "${slices.size}"
                )
            }

            items(slices, key = { "slice_${it.categoryId}" }) { slice ->
                FinancialListItem(
                    title = slice.categoryName,
                    subtitle = "",
                    amountText = formatter.format(slice.totalAmount),
                    amountColor = if (slice.isExpense) finColors.expense else finColors.income,
                    expandedContentSlot = {
                        Column {
                            LinearProgressIndicator(
                                progress = {
                                    (slice.percentageOfTotal / 100.0).toFloat().coerceIn(0f, 1f)
                                },
                                color = if (slice.isExpense) finColors.expense else finColors.income,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "%.1f%% of total account activity".format(slice.percentageOfTotal),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoveToEnvelopeSheet(
    envelopes: List<EnvelopeEntity>,
    categories: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (envelopeId: Long, categoryId: Long, amount: Double, notes: String) -> Unit
) {
    var selectedEnvelopeId by remember { mutableLongStateOf(envelopes.firstOrNull()?.id ?: 0L) }
    var selectedCategoryId by remember { mutableLongStateOf(categories.firstOrNull()?.id ?: 0L) }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var envelopeExpanded by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Move Money to Envelope",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Select Target Envelope
            ExposedDropdownMenuBox(
                expanded = envelopeExpanded,
                onExpandedChange = { envelopeExpanded = it }
            ) {
                val selectedEnv = envelopes.firstOrNull { it.id == selectedEnvelopeId }
                OutlinedTextField(
                    value = selectedEnv?.name ?: "Select Envelope",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Target Envelope") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = envelopeExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                ExposedDropdownMenu(
                    expanded = envelopeExpanded,
                    onDismissRequest = { envelopeExpanded = false }
                ) {
                    envelopes.forEach { env ->
                        DropdownMenuItem(
                            text = { Text(env.name) },
                            onClick = {
                                selectedEnvelopeId = env.id
                                envelopeExpanded = false
                            }
                        )
                    }
                }
            }

            // Select Funding Category
            ExposedDropdownMenuBox(
                expanded = categoryExpanded,
                onExpandedChange = { categoryExpanded = it }
            ) {
                val selectedCat = categories.firstOrNull { it.id == selectedCategoryId }
                OutlinedTextField(
                    value = selectedCat?.name ?: "Select Category",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Expense/Funding Category") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                ExposedDropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false }
                ) {
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat.name) },
                            onClick = {
                                selectedCategoryId = cat.id
                                categoryExpanded = false
                            }
                        )
                    }
                }
            }

            // Amount
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            // Notes
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Notes / Memo (Optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            val amountVal = amountText.toDoubleOrNull() ?: 0.0
            val canConfirm = selectedEnvelopeId > 0L && selectedCategoryId > 0L && amountVal > 0.0

            Button(
                onClick = { onConfirm(selectedEnvelopeId, selectedCategoryId, amountVal, notesText) },
                enabled = canConfirm,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Confirm Transfer", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransferToAccountSheet(
    otherAccounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (targetId: Long, amount: Double, notes: String) -> Unit
) {
    var selectedTargetId by remember { mutableLongStateOf(otherAccounts.firstOrNull()?.id ?: 0L) }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var accountExpanded by remember { mutableStateOf(false) }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Transfer to Another Account",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Destination Account
            ExposedDropdownMenuBox(
                expanded = accountExpanded,
                onExpandedChange = { accountExpanded = it }
            ) {
                val selectedAcc = otherAccounts.firstOrNull { it.id == selectedTargetId }
                OutlinedTextField(
                    value = selectedAcc?.name ?: "Select Destination Account",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Destination Account") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                ExposedDropdownMenu(
                    expanded = accountExpanded,
                    onDismissRequest = { accountExpanded = false }
                ) {
                    otherAccounts.forEach { acc ->
                        DropdownMenuItem(
                            text = { Text("${acc.name} (${acc.currency})") },
                            onClick = {
                                selectedTargetId = acc.id
                                accountExpanded = false
                            }
                        )
                    }
                }
            }

            // Amount
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Transfer Amount") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            // Notes
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Transfer Memo (Optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            val amountVal = amountText.toDoubleOrNull() ?: 0.0
            val canConfirm = selectedTargetId > 0L && amountVal > 0.0

            Button(
                onClick = { onConfirm(selectedTargetId, amountVal, notesText) },
                enabled = canConfirm,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Execute Transfer", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
