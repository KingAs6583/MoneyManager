package com.fidluc.moneymanager.feature.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.icons.PrivacyEye
import com.fidluc.moneymanager.core.ui.icons.PrivacyEyeOff
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.feature.accounts.components.AccountsTabContent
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
    viewModel: AccountCategoryHubViewModel,
    onNavigateBack: () -> Unit = {},
    onNavigateToFilteredLedger: (accountId: Long) -> Unit,
    onNavigateToAccountDetail: (accountId: Long) -> Unit = onNavigateToFilteredLedger,
    onNavigateToCategoryDetail: (categoryId: Long) -> Unit = onNavigateToFilteredLedger,
    onNavigateToCreateAccount: () -> Unit = {},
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
    showBackButton: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier
) {
    val accountsState by viewModel.accountsUiState.collectAsStateWithLifecycle()
    val categoriesState by viewModel.categoriesUiState.collectAsStateWithLifecycle()
    val envelopesState by viewModel.envelopesUiState.collectAsStateWithLifecycle()
    val privacyMode by viewModel.privacyMode.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    val tabs = listOf("Accounts", "Categories", "Envelopes")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    var isSearchExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    val privacyFormatter = FinancialPrivacyFormatter(mode = privacyMode)

    CompositionLocalProvider(LocalFinancialPrivacyFormatter provides privacyFormatter) {
        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = "Accounts & Budgets",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        },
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
                        actions = {
                            IconButton(onClick = {
                                isSearchExpanded = !isSearchExpanded
                                if (!isSearchExpanded) viewModel.setSearchQuery("")
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search",
                                    tint = if (isSearchExpanded) finColors.income else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = { viewModel.toggleMaskUnmask() }) {
                                Icon(
                                    imageVector = if (privacyMode == PrivacyScalerMode.MASKED) Icons.Filled.PrivacyEyeOff else Icons.Filled.PrivacyEye,
                                    contentDescription = "Toggle Privacy Masking",
                                    tint = if (privacyMode == PrivacyScalerMode.MASKED) finColors.walletBlue else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )

                    AnimatedVisibility(visible = isSearchExpanded) {
                        MoneyManagerTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.setSearchQuery(it) },
                            label = "",
                            placeholder = "Filter accounts, categories, envelopes...",
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = "Clear search"
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = {
                        when (pagerState.currentPage) {
                            0 -> onNavigateToCreateAccount()
                            1 -> onNavigateToCreateCategory(null)
                            else -> onNavigateToCreateEnvelope()
                        }
                    },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = {
                        Text(
                            text = when (pagerState.currentPage) {
                                0 -> "Account"
                                1 -> "Category"
                                else -> "Envelope"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    },
                    containerColor = finColors.walletBlue,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(bottom = contentPadding.calculateBottomPadding())
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            modifier = modifier.fillMaxSize()
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = contentPadding.calculateBottomPadding()
                    )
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
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> {
                            AccountsTabContent(
                                uiState = accountsState,
                                onNavigateToAccountDetail = onNavigateToAccountDetail,
                                onNavigateToCreateAccount = onNavigateToCreateAccount,
                                onNavigateToDebtLoans = onNavigateToDebtLoans,
                                onNavigateToTransfer = onNavigateToTransfer,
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
                                onNavigateToEnvelopeRules = onNavigateToEnvelopeRules
                            )
                        }
                    }
                }
            }
        }
    }
}
