package com.fidluc.moneymanager.feature.accounts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.FilterList
import com.fidluc.moneymanager.core.ui.icons.Handshake
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.icons.SwapHoriz
import com.fidluc.moneymanager.feature.accounts.components.AccountsTabContent
import com.fidluc.moneymanager.feature.accounts.components.AddAccountTypeSelectionSheet
import com.fidluc.moneymanager.feature.accounts.components.CategoriesTabContent
import com.fidluc.moneymanager.feature.accounts.components.EnvelopesTabContent
import com.fidluc.moneymanager.feature.envelopes.EnvelopesHubViewModel
import kotlinx.coroutines.launch

/**
 * Dedicated Chart of Accounts, Categories & Envelopes Management Hub screen.
 * Highly decoupled container shell delegating each tab to an isolated, scoped component.
 *
 * FAB Pattern (Rule-Based Hybrid):
 * - Accounts tab (4+ categorized options): opens [AddAccountTypeSelectionSheet].
 * - Categories tab (1 action): direct FAB to CreateCategoryRoute.
 * - Envelopes tab (1 action): direct FAB to CreateEnvelopeRoute (envelopes replace goals).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountCategoryHubScreen(
    modifier: Modifier = Modifier,
    viewModel: AccountCategoryHubViewModel,
    envelopesViewModel: EnvelopesHubViewModel,
    onNavigateBack: () -> Unit = {},
    onNavigateToFilteredLedger: (accountId: Long) -> Unit,
    onNavigateToAccountDetail: (accountId: Long) -> Unit = onNavigateToFilteredLedger,
    onNavigateToCategoryDetail: (categoryId: Long) -> Unit = onNavigateToFilteredLedger,
    onNavigateToCreateAccount: () -> Unit = {},
    onNavigateToCreateAsset: () -> Unit = {},
    onNavigateToCreateDebtLoan: () -> Unit = {},
    onNavigateToCreateCategory: (parentId: Long?) -> Unit = {},
    onNavigateToCreateEnvelope: () -> Unit = {},
    onNavigateToEditAccount: (accountId: Long) -> Unit = {},
    onNavigateToEditCategory: (categoryId: Long) -> Unit = {},
    onNavigateToEditEnvelope: (envelopeId: Long) -> Unit = {},
    onNavigateToEnvelopeDetail: (envelopeId: Long) -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {},
    onNavigateToDebtLoans: () -> Unit = {},
    onNavigateToTransfer: () -> Unit = {},
    onNavigateToPayBill: (accountId: Long, amount: Double?) -> Unit = { _, _ -> },
    onNavigateToArchivedItems: () -> Unit = {},
    onNavigateToImportStatement: (accountId: Long) -> Unit = {},
    showBackButton: Boolean = false,
    contentPadding: PaddingValues = PaddingValues()
) {
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    var isSearchActive by remember { mutableStateOf(false) }
    var showAddAccountSheet by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    val tabs = remember { listOf("Accounts", "Categories", "Envelopes") }
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        viewModel.setActiveTab(pagerState.currentPage)
        if (isSearchActive || searchQuery.isNotEmpty()) {
            isSearchActive = false
            viewModel.setSearchQuery("")
            envelopesViewModel.setSearchQuery("")
        }
    }

    LaunchedEffect(searchQuery, pagerState.currentPage) {
        if (pagerState.currentPage == 2) {
            envelopesViewModel.setSearchQuery(searchQuery)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(envelopesViewModel) {
        envelopesViewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    AppScreenContainer(
        topBar = {
            var showOverflowMenu by remember { mutableStateOf(false) }

            RootHubTopBar(
                title = "Accounts",
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                },
                isSearchActive = isSearchActive,
                searchQuery = searchQuery,
                searchPlaceholder = when (pagerState.currentPage) {
                    0 -> "Search accounts..."
                    1 -> "Search categories..."
                    2 -> "Search envelopes..."
                    else -> "Search accounts, categories..."
                },
                onSearchQueryChange = { viewModel.setSearchQuery(it) },
                onSearchActiveChange = { active ->
                    isSearchActive = active
                    if (!active) viewModel.setSearchQuery("")
                },
                showPrivacyToggle = true,
                actions = {
                    InfoIconButton(
                        topic = when (pagerState.currentPage) {
                            0 -> HelpTopic.ACCOUNTS_HUB
                            1 -> HelpTopic.CATEGORIES_HUB
                            else -> HelpTopic.VIRTUAL_ENVELOPES
                        },
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = { isSearchActive = true }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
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
                                text = "Envelope Rules",
                                icon = Icons.Outlined.FilterList,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToEnvelopeRules()
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Transfer Funds",
                                icon = Icons.Filled.SwapHoriz,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToTransfer()
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Personal Lending",
                                icon = Icons.Outlined.Handshake,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToDebtLoans()
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Archived Items",
                                icon = Icons.Outlined.ReceiptLong,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToArchivedItems()
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isSearchActive) {
                FloatingActionButton(
                    onClick = {
                        when (pagerState.currentPage) {
                            0 -> showAddAccountSheet = true
                            1 -> onNavigateToCreateCategory(null)
                            else -> onNavigateToCreateEnvelope()
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = when (pagerState.currentPage) {
                            0 -> "Add Account or Asset"
                            1 -> "Add Category"
                            else -> "Add Envelope"
                        }
                    )
                }
            }
        },
        snackbarHostState = snackbarHostState,
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                Spacer(modifier = Modifier.height(2.dp))

                // Segmented Tabs Header
                SecondaryScrollableTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    edgePadding = 12.dp,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.primary,
                    divider = {},
                    modifier = Modifier.fillMaxWidth()
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = pagerState.currentPage == index,
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 4.dp),
                            text = {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (pagerState.currentPage == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 0,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> {
                            val accountsState by viewModel.accountsUiState.collectAsStateWithLifecycle()
                            AccountsTabContent(
                                uiState = accountsState,
                                searchQuery = searchQuery,
                                onNavigateToAccountDetail = onNavigateToAccountDetail,
                                onNavigateToTransfer = onNavigateToTransfer,
                                onNavigateToDebtLoans = onNavigateToDebtLoans,
                                onNavigateToEditAccount = onNavigateToEditAccount,
                                onNavigateToImportStatement = onNavigateToImportStatement,
                                onNavigateToPayBill = onNavigateToPayBill,
                                onArchiveAccount = { viewModel.archiveAccount(it) }
                            )
                        }

                        1 -> {
                            val categoriesState by viewModel.categoriesUiState.collectAsStateWithLifecycle()
                            CategoriesTabContent(
                                uiState = categoriesState,
                                searchQuery = searchQuery,
                                onPeriodFilterChange = { viewModel.setCategoryPeriodFilter(it) },
                                onNavigateToCreateCategory = onNavigateToCreateCategory,
                                onNavigateToCategoryDetail = onNavigateToCategoryDetail,
                                onNavigateToEditCategory = onNavigateToEditCategory,
                                onArchiveCategory = { viewModel.archiveCategory(it) }
                            )
                        }

                        2 -> {
                            val envelopesState by envelopesViewModel.envelopesUiState.collectAsStateWithLifecycle()
                            EnvelopesTabContent(
                                uiState = envelopesState,
                                searchQuery = searchQuery,
                                onTransferFunds = { fromId, toId, amount, note ->
                                    envelopesViewModel.transferBetweenEnvelopes(
                                        fromId,
                                        toId,
                                        amount,
                                        note
                                    )
                                },
                                onFundEnvelope = { envelopeId, amount, note ->
                                    envelopesViewModel.fundEnvelope(envelopeId, amount, note)
                                },
                                onNavigateToEditEnvelope = onNavigateToEditEnvelope,
                                onNavigateToEnvelopeDetail = onNavigateToEnvelopeDetail,
                                onNavigateToEnvelopeRules = onNavigateToEnvelopeRules,
                                onShowMessage = { msg ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddAccountSheet) {
        AddAccountTypeSelectionSheet(
            onDismissRequest = { showAddAccountSheet = false },
            onSelectCreateAccount = onNavigateToCreateAccount,
            onSelectCreateAsset = onNavigateToCreateAsset,
            onSelectCreateDebtLoan = onNavigateToCreateDebtLoan
        )
    }
}
