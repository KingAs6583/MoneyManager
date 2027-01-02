package com.fidluc.moneymanager.feature.qalab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlinx.coroutines.launch

/**
 * Developer & QA Capital & Equity Inspector Screen.
 * Compact snapshot + QA controls header with 2 lazy HorizontalPager tabs.
 */
private val CAPITAL_LAB_TABS = listOf("Equity & Journals", "Assets & QA")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapitalTestLabScreen(
    viewModel: CapitalTestLabViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    onNavigateToAssetHistory: (assetId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var showClearConfirm by remember { mutableStateOf(false) }

    val tabs = CAPITAL_LAB_TABS
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.statusMessage.collect { msg ->
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    if (showClearConfirm) {
        ConfirmationDialog(
            title = "Clear QA Capital Data",
            message = "Removes QA-seeded sample assets and Opening Balance test journals. Real user records remain untouched.",
            confirmButtonText = "Clear QA Data",
            isDestructive = true,
            onConfirm = {
                viewModel.clearQaCapitalData()
                showClearConfirm = false
            },
            onDismiss = { showClearConfirm = false }
        )
    }

    AppScreenContainer(
        isStandalone = true,
        snackbarHostState = snackbarHostState,
        topBar = {
            DrilldownTopBar(
                title = "Capital & Equity Lab",
                subtitle = "Equity Accounts, Assets & Capital Gains",
                onNavigateBack = onNavigateBack
            )
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                "Total Equity",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatter.format(uiState.totalEquityBalance),
                                style = MaterialTheme.financialTypography.medium,
                                fontWeight = FontWeight.Bold,
                                color = finColors.walletBlue
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "Assets Net Book Value",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatter.format(uiState.totalAssetNetBookValue),
                                style = MaterialTheme.financialTypography.medium,
                                fontWeight = FontWeight.Bold,
                                color = finColors.income
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "STCG: ${formatter.format(uiState.stcgAmount)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "LTCG: ${formatter.format(uiState.ltcgAmount)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Tax: ${formatter.format(uiState.estimatedCapitalGainsTax)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.expense
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.seedSampleCapitalData() },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Seed QA", fontSize = 11.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { viewModel.simulateDepreciationRun() },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Run Deprec", fontSize = 11.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showClearConfirm = true },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear QA", fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }

            PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        onClick = {
                            coroutineScope.launch { pagerState.animateScrollToPage(index) }
                        },
                        text = {
                            Text(
                                text = title,
                                fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 0,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> CapitalLabEquityTab(
                        uiState = uiState,
                        onNavigateToTransactionDetail = onNavigateToTransactionDetail
                    )

                    1 -> CapitalLabAssetsAndQaTab(
                        uiState = uiState,
                        onNavigateToAssetHistory = onNavigateToAssetHistory,
                        onCalibrateEnvelope = { viewModel.simulateCalibrateEnvelope(it) },
                        onSimulateCelebration = { viewModel.simulateCelebration(it) }
                    )
                }
            }
        }
    }
}
