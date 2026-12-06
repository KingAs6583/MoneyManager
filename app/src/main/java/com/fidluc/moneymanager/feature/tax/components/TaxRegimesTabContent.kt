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
import com.fidluc.moneymanager.feature.tax.TaxAndPnlViewModel
import com.fidluc.moneymanager.feature.tax.engine.AdvanceTaxMilestone
import com.fidluc.moneymanager.feature.tax.engine.TaxProfileModel

/**
 * Tab 0 of Tax & P&L: Income tax regime comparison / universal progressive tax,
 * capital gains, tax harvesting, and advance tax milestones.
 * Collects only its own sliced StateFlows while visible.
 */
@Composable
fun TaxRegimesTabContent(
    viewModel: TaxAndPnlViewModel,
    activeTaxProfile: TaxProfileModel,
    bottomPadding: PaddingValues,
    onOpenDeductionsEditor: () -> Unit,
    onRecordAdvanceTaxClick: (AdvanceTaxMilestone) -> Unit,
    modifier: Modifier = Modifier
) {
    val isIndiaProfile = activeTaxProfile.countryCode.equals("IN", ignoreCase = true) ||
            activeTaxProfile.id.startsWith("in_") ||
            activeTaxProfile.id.contains("_in_")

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
        if (isIndiaProfile) {
            item(key = "regime_comparison", contentType = "regime_card") {
                val regimeState by viewModel.regimeComparisonUiState.collectAsStateWithLifecycle()
                RegimeComparisonCard(
                    state = regimeState,
                    onSelectRegime = { viewModel.selectRegime(it) },
                    onOpenDeductionsEditor = onOpenDeductionsEditor
                )
            }
        } else {
            item(key = "universal_tax_card", contentType = "tax_card") {
                val currentAssessment by viewModel.universalTaxAssessmentUiState.collectAsStateWithLifecycle()
                currentAssessment?.let { assessment ->
                    UniversalTaxProgressiveCard(assessment = assessment)
                }
            }
        }

        item(key = "capital_gains", contentType = "capital_gains_card") {
            val capitalGainsState by viewModel.capitalGainsUiState.collectAsStateWithLifecycle()
            CapitalGainsCard(state = capitalGainsState)
        }

        item(key = "tax_harvesting", contentType = "tax_harvesting_card") {
            val taxHarvestingState by viewModel.taxHarvestingUiState.collectAsStateWithLifecycle()
            TaxHarvestingCard(state = taxHarvestingState)
        }

        item(key = "advance_tax", contentType = "advance_tax_card") {
            val advanceTaxState by viewModel.advanceTaxUiState.collectAsStateWithLifecycle()
            AdvanceTaxCard(
                state = advanceTaxState,
                onRecordPaymentClick = onRecordAdvanceTaxClick
            )
        }
    }
}
