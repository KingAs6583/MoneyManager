package com.fidluc.moneymanager.feature.tax.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.utils.PermissionManager
import com.fidluc.moneymanager.domain.tax.AdvanceTaxMilestone
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.feature.tax.TaxRegimesViewModel

/**
 * Tab 0 of Tax & P&L: Tax Profile Summary, Universal / Regime Comparison,
 * Capital Gains, Tax Harvesting, and Advance Tax Milestones + Payment History.
 * Collects only its own sliced StateFlows while visible.
 */
@Composable
fun TaxRegimesTabContent(
    modifier: Modifier = Modifier,
    viewModel: TaxRegimesViewModel,
    activeTaxProfile: TaxProfileModel,
    bottomPadding: PaddingValues,
    onOpenDeductionsEditor: () -> Unit,
    onOpenComparisonPicker: () -> Unit = {},
    onRecordAdvanceTaxClick: (AdvanceTaxMilestone) -> Unit,
    onNavigateToTransactionDetail: (Long) -> Unit = {}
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
        item(key = "tax_profile_summary", contentType = "profile_summary") {
            val summaryState by viewModel.taxProfileSummaryUiState.collectAsStateWithLifecycle()
            TaxProfileSummaryCard(
                state = summaryState,
                onToggleAnnualize = { viewModel.toggleAnnualizeYtd() },
                onSelectTaxpayerType = { viewModel.setTaxpayerType(it) }
            )
        }

        item(key = "regime_comparison", contentType = "regime_card") {
            val regimeState by viewModel.regimeComparisonUiState.collectAsStateWithLifecycle()
            RegimeComparisonCard(
                state = regimeState,
                onSelectRegime = { viewModel.selectRegime(it) },
                onOpenDeductionsEditor = onOpenDeductionsEditor,
                onOpenComparisonPicker = onOpenComparisonPicker,
                onResetComparison = { viewModel.setComparisonProfile(null) }
            )
        }

        if (!isIndiaProfile) {
            item(key = "universal_tax_card", contentType = "tax_card") {
                val currentAssessment by viewModel.universalTaxAssessmentUiState.collectAsStateWithLifecycle()
                currentAssessment?.let { assessment ->
                    UniversalTaxProgressiveCard(assessment = assessment)
                }
            }
        }

        item(key = "capital_gains", contentType = "capital_gains_card") {
            val capitalGainsState by viewModel.capitalGainsUiState.collectAsStateWithLifecycle()
            if (capitalGainsState.totalClosedTradesCount > 0 || capitalGainsState.summary.totalCapitalGainsTax != 0.0) {
                CapitalGainsCard(
                    state = capitalGainsState,
                    isIndiaProfile = isIndiaProfile,
                    stcgRatePct = activeTaxProfile.stcgRate * 100.0,
                    ltcgRatePct = activeTaxProfile.ltcgRate * 100.0,
                    equityHoldingMonths = (activeTaxProfile.equityHoldingPeriodDays / 30).coerceAtLeast(
                        1
                    )
                )
            }
        }

        item(key = "tax_harvesting", contentType = "tax_harvesting_card") {
            val taxHarvestingState by viewModel.taxHarvestingUiState.collectAsStateWithLifecycle()
            if (taxHarvestingState.summary.harvestableOpportunities.isNotEmpty() ||
                taxHarvestingState.summary.taxLossOffsetOpportunities.isNotEmpty() ||
                taxHarvestingState.summary.totalHarvestableGains > 0.0 ||
                taxHarvestingState.summary.totalUnrealizedLosses > 0.0
            ) {
                TaxHarvestingCard(
                    state = taxHarvestingState,
                    isIndiaProfile = isIndiaProfile,
                    equityHoldingDays = activeTaxProfile.equityHoldingPeriodDays
                )
            }
        }

        item(key = "advance_tax", contentType = "advance_tax_card") {
            val advanceTaxState by viewModel.advanceTaxUiState.collectAsStateWithLifecycle()
            val remindersEnabled by viewModel.taxRemindersEnabled.collectAsStateWithLifecycle()
            val reminderLeadDays by viewModel.taxReminderLeadDays.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    viewModel.setTaxRemindersEnabled(true)
                }
            }
            AdvanceTaxCard(
                state = advanceTaxState,
                remindersEnabled = remindersEnabled,
                reminderLeadDays = reminderLeadDays,
                onToggleReminders = { enabled ->
                    if (enabled &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !PermissionManager.hasNotificationPermission(context)
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.setTaxRemindersEnabled(enabled)
                    }
                },
                onSelectLeadDays = { days -> viewModel.setTaxReminderLeadDays(days) },
                onRecordPaymentClick = onRecordAdvanceTaxClick,
                onPaymentClick = onNavigateToTransactionDetail
            )
        }
    }
}
