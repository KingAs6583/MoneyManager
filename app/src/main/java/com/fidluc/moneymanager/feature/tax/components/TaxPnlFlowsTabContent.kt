package com.fidluc.moneymanager.feature.tax.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.feature.tax.TaxPnlFlowsViewModel

/**
 * Tab 1 of Tax & P&L: Executive Fiscal Year P&L summary and operating cash-flow breakdown.
 * Collects its sliced StateFlows lazily only when the user opens this tab.
 */
@Composable
fun TaxPnlFlowsTabContent(
    viewModel: TaxPnlFlowsViewModel,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomPadding.calculateBottomPadding() + 40.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "pnl_overview", contentType = "hero_card") {
            val pnlState by viewModel.pnlSummaryUiState.collectAsStateWithLifecycle()
            TaxPnlOverviewCard(state = pnlState)
        }

        item(key = "categorical_flows", contentType = "flows") {
            val breakdownState by viewModel.categoryBreakdownUiState.collectAsStateWithLifecycle()
            val pnlState by viewModel.pnlSummaryUiState.collectAsStateWithLifecycle()
            FiscalYearFlowsSection(
                breakdownState = breakdownState,
                pnlState = pnlState
            )
        }
    }
}
