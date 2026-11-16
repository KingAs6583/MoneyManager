package com.fidluc.moneymanager.feature.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.feature.accounts.components.AccountsTabContent
import com.fidluc.moneymanager.feature.accounts.components.AddAccountTypeSelectionSheet
import com.fidluc.moneymanager.feature.accounts.components.CategoriesTabContent
import com.fidluc.moneymanager.feature.accounts.components.EnvelopesTabContent
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Dedicated Chart of Accounts, Categories & Envelopes Management Hub screen.
 * Highly decoupled container shell delegating each tab to an isolated, scoped component.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountCategoryHubScreen(
    modifier: Modifier = Modifier,
    viewModel: AccountCategoryHubViewModel,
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
    onNavigateToCreateGoal: () -> Unit = {},
    onNavigateToDebtLoans: () -> Unit = {},
    onNavigateToTransfer: () -> Unit = {},
    onNavigateToEnvelopesHub: () -> Unit = {},
    showBackButton: Boolean = false,
    contentPadding: PaddingValues = PaddingValues()
) {
    val accountsState by viewModel.accountsUiState.collectAsStateWithLifecycle()
    val categoriesState by viewModel.categoriesUiState.collectAsStateWithLifecycle()
    val envelopesState by viewModel.envelopesUiState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()

    var isSearchActive by remember { mutableStateOf(false) }
    var showEnvelopeSpeedDial by remember { mutableStateOf(false) }
    var showAddAccountSheet by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    val tabs = listOf("Accounts", "Categories", "Envelopes")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        showEnvelopeSpeedDial = false
    }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    AppScreenContainer(
            topBar = {
                RootHubTopBar(
                    title = "Accounts & Budgets",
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
                    searchPlaceholder = "Search accounts, categories...",
                    onSearchQueryChange = { viewModel.setSearchQuery(it) },
                    onSearchActiveChange = { active ->
                        isSearchActive = active
                        if (!active) viewModel.setSearchQuery("")
                    },
                    showPrivacyToggle = true,
                    actions = {
                        IconButton(onClick = { isSearchActive = true }) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )
            },
            floatingActionButton = {
                if (!isSearchActive) {
                    if (pagerState.currentPage == 2) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AnimatedVisibility(visible = showEnvelopeSpeedDial) {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = finColors.gold,
                                        shadowElevation = 4.dp,
                                        modifier = Modifier.clickable {
                                            showEnvelopeSpeedDial = false
                                            onNavigateToCreateGoal()
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(
                                                horizontal = 14.dp,
                                                vertical = 8.dp
                                            )
                                        ) {
                                            Text(
                                                text = "+ Goal",
                                                fontWeight = FontWeight.Bold,
                                                color = Color.Black,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = finColors.walletBlue,
                                        shadowElevation = 4.dp,
                                        modifier = Modifier.clickable {
                                            showEnvelopeSpeedDial = false
                                            onNavigateToCreateEnvelope()
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(
                                                horizontal = 14.dp,
                                                vertical = 8.dp
                                            )
                                        ) {
                                            Text(
                                                text = "+ Envelope",
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }

                            FloatingActionButton(
                                onClick = { showEnvelopeSpeedDial = !showEnvelopeSpeedDial },
                                containerColor = finColors.walletBlue,
                                contentColor = Color.White,
                                shape = CircleShape
                            ) {
                                Icon(
                                    imageVector = if (showEnvelopeSpeedDial) Icons.Default.Close else Icons.Default.Add,
                                    contentDescription = "Add Budget Item"
                                )
                            }
                        }
                    } else {
                        FloatingActionButton(
                            onClick = {
                                when (pagerState.currentPage) {
                                    0 -> showAddAccountSheet = true
                                    else -> onNavigateToCreateCategory(null)
                                }
                            },
                            containerColor = finColors.walletBlue,
                            contentColor = Color.White,
                            shape = CircleShape
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = if (pagerState.currentPage == 0) "Add Account or Asset" else "Add Category"
                            )
                        }
                    }
                }
            },
        snackbarHostState = snackbarHostState,
        contentPadding = contentPadding,
            modifier = modifier.fillMaxSize()
    ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                Spacer(modifier = Modifier.height(2.dp))

                // Segmented Tabs Header
                SecondaryTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = Color.Transparent,
                    contentColor = finColors.income,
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
                                    color = if (pagerState.currentPage == index) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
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
                            AccountsTabContent(
                                uiState = accountsState,
                                onNavigateToAccountDetail = onNavigateToAccountDetail,
                                onNavigateToCreateAccount = onNavigateToCreateAccount,
                                onNavigateToTransfer = onNavigateToTransfer,
                                onNavigateToDebtLoans = onNavigateToDebtLoans,
                                onNavigateToEditAccount = onNavigateToEditAccount
                            )
                        }

                        1 -> {
                            CategoriesTabContent(
                                uiState = categoriesState,
                                onNavigateToCreateCategory = onNavigateToCreateCategory,
                                onNavigateToCategoryDetail = onNavigateToCategoryDetail,
                                onNavigateToEditCategory = onNavigateToEditCategory
                            )
                        }

                        2 -> {
                            EnvelopesTabContent(
                                uiState = envelopesState,
                                onTransferFunds = { fromId, toId, amount, note ->
                                    viewModel.transferBetweenEnvelopes(fromId, toId, amount, note)
                                },
                                onFundEnvelope = { envelopeId, amount, note ->
                                    viewModel.fundEnvelope(envelopeId, amount, note)
                                },
                                onNavigateToCreateGoal = onNavigateToCreateGoal,
                                onNavigateToEditEnvelope = onNavigateToEditEnvelope,
                                onNavigateToEnvelopeDetail = onNavigateToEnvelopeDetail,
                                onNavigateToEnvelopeRules = onNavigateToEnvelopeRules,
                                onNavigateToEnvelopesHub = onNavigateToEnvelopesHub,
                                onDeleteGoal = { viewModel.deleteGoal(it) },
                                onToggleGoalCompleted = { viewModel.toggleGoalCompleted(it) }
                            )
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
