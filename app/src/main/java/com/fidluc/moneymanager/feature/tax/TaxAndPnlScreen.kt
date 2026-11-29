package com.fidluc.moneymanager.feature.tax

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.icons.ChevronLeft
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.feature.tax.components.AdvanceTaxCard
import com.fidluc.moneymanager.feature.tax.components.CapitalGainsCard
import com.fidluc.moneymanager.feature.tax.components.DeductionEditorDialog
import com.fidluc.moneymanager.feature.tax.components.FiscalYearFlowsSection
import com.fidluc.moneymanager.feature.tax.components.RecordAdvanceTaxBottomSheet
import com.fidluc.moneymanager.feature.tax.components.RegimeComparisonCard
import com.fidluc.moneymanager.feature.tax.components.TaxHarvestingCard
import com.fidluc.moneymanager.feature.tax.components.TaxPnlOverviewCard
import com.fidluc.moneymanager.feature.tax.components.TaxPolicyConfigDialog
import com.fidluc.moneymanager.feature.tax.components.UniversalTaxProgressiveCard
import com.fidluc.moneymanager.feature.tax.engine.AdvanceTaxMilestone
import com.fidluc.moneymanager.ui.theme.financialColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaxAndPnlScreen(
    viewModel: TaxAndPnlViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToTemplateEditor: (String?) -> Unit = {}
) {
    val bankAccounts by viewModel.bankAccountsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val taxPolicyConfig by viewModel.taxPolicyConfig.collectAsStateWithLifecycle()
    val activeTaxProfile by viewModel.activeTaxProfile.collectAsStateWithLifecycle()
    val allTaxTemplates by viewModel.allTaxTemplates.collectAsStateWithLifecycle()
    val comparisonProfileId by viewModel.comparisonProfileId.collectAsStateWithLifecycle()
    val fiscalYearLabel by viewModel.fiscalYearLabel.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showDeductionsDialog by remember { mutableStateOf(false) }
    var showTaxPolicyDialog by remember { mutableStateOf(false) }
    var showProfilePickerSheet by remember { mutableStateOf(false) }
    var recordingAdvanceTaxMilestone by remember { mutableStateOf<AdvanceTaxMilestone?>(null) }

    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Tax & Profit/Loss",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    // Fiscal Year Previous / Next Switcher
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        IconButton(onClick = { viewModel.onPreviousFiscalYear() }) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronLeft,
                                contentDescription = "Previous Fiscal Year",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        ) {
                            Text(
                                text = fiscalYearLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        IconButton(onClick = { viewModel.onNextFiscalYear() }) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = "Next Fiscal Year",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        IconButton(onClick = { showTaxPolicyDialog = true }) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Configure Tax Policy & Statutory Limits",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 40.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 0. Active Tax Profile Banner with Switch Action
            item(key = "active_profile_banner", contentType = "profile_banner") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE TAX PROFILE",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                letterSpacing = 1.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${activeTaxProfile.displayName} (${activeTaxProfile.currencyCode})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { showProfilePickerSheet = true },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("Switch Profile", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // 1. Executive P&L Overview Hero Card
            item(key = "pnl_overview", contentType = "hero_card") {
                val pnlState by viewModel.pnlSummaryUiState.collectAsStateWithLifecycle()
                TaxPnlOverviewCard(state = pnlState)
            }

            // 2. Regime Comparison & Savings Advisor Card (for Indian multi-regime profiles) OR Progressive Tax Assessment Card (for Universal/Single profiles)
            if (activeTaxProfile.countryCode.equals(
                    "IN",
                    ignoreCase = true
                ) || activeTaxProfile.id.startsWith("in_") || activeTaxProfile.id.contains("_in_")
            ) {
                item(key = "regime_comparison", contentType = "regime_card") {
                    val regimeState by viewModel.regimeComparisonUiState.collectAsStateWithLifecycle()
                    RegimeComparisonCard(
                        state = regimeState,
                        onSelectRegime = { viewModel.selectRegime(it) },
                        onOpenDeductionsEditor = { showDeductionsDialog = true }
                    )
                }
            } else {
                item(key = "universal_tax_card", contentType = "tax_card") {
                    val currentAssessment by viewModel.universalTaxAssessmentUiState.collectAsStateWithLifecycle()
                    if (currentAssessment != null) {
                        UniversalTaxProgressiveCard(assessment = currentAssessment!!)
                    }
                }
            }

            // 3. Capital Gains & Portfolio P&L Card
            item(key = "capital_gains", contentType = "capital_gains_card") {
                val capitalGainsState by viewModel.capitalGainsUiState.collectAsStateWithLifecycle()
                CapitalGainsCard(state = capitalGainsState)
            }

            // 3b. Tax Harvesting & Sec 112A Intelligence Card
            item(key = "tax_harvesting", contentType = "tax_harvesting_card") {
                val taxHarvestingState by viewModel.taxHarvestingUiState.collectAsStateWithLifecycle()
                TaxHarvestingCard(state = taxHarvestingState)
            }

            // 4. Advance Tax & TDS Statutory Milestones Card
            item(key = "advance_tax", contentType = "advance_tax_card") {
                val advanceTaxState by viewModel.advanceTaxUiState.collectAsStateWithLifecycle()
                AdvanceTaxCard(
                    state = advanceTaxState,
                    onRecordPaymentClick = { recordingAdvanceTaxMilestone = it }
                )
            }

            // 5. Categorical Breakdown (Operating Inflows vs Expenses)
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

    // Modal: Chapter VI-A Deduction Adjustment Dialog
    if (showDeductionsDialog) {
        val regimeState by viewModel.regimeComparisonUiState.collectAsStateWithLifecycle()
        DeductionEditorDialog(
            initialDeductions = regimeState.deductions,
            taxPolicyConfig = taxPolicyConfig,
            onConfirm = { updated ->
                viewModel.updateDeductions(updated)
                showDeductionsDialog = false
            },
            onResetToAuto = {
                viewModel.resetDeductionsToAuto()
                showDeductionsDialog = false
            },
            onDismiss = { showDeductionsDialog = false }
        )
    }

    // Modal: Tax Policy Configuration Dialog
    if (showTaxPolicyDialog) {
        TaxPolicyConfigDialog(
            currentConfig = taxPolicyConfig,
            onConfirm = { updatedConfig ->
                viewModel.updateTaxPolicyConfig(updatedConfig)
                showTaxPolicyDialog = false
            },
            onResetToDefaults = {
                viewModel.resetTaxPolicyConfigToDefaults()
                showTaxPolicyDialog = false
            },
            onDismiss = { showTaxPolicyDialog = false }
        )
    }

    // Modal: Record Advance Tax Payment Bottom Sheet
    recordingAdvanceTaxMilestone?.let { milestone ->
        RecordAdvanceTaxBottomSheet(
            milestone = milestone,
            bankAccounts = bankAccounts,
            onDismiss = { recordingAdvanceTaxMilestone = null },
            onConfirm = { amount, bankAccountId, challanRef ->
                viewModel.recordAdvanceTaxPayment(
                    amount = amount,
                    bankAccountId = bankAccountId,
                    challanRef = challanRef
                )
                recordingAdvanceTaxMilestone = null
            }
        )
    }

    // Modal: Select Tax Profile Bottom Sheet
    if (showProfilePickerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        MoneyManagerModalBottomSheet(
            onDismissRequest = { showProfilePickerSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Select Tax Profile",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tax brackets, capital gains, and schedules adapt dynamically",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showProfilePickerSheet = false
                            onNavigateToTemplateEditor(null)
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New Template",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New", fontSize = 12.sp)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(allTaxTemplates, key = { it.id }) { template ->
                        val isSelected = template.id == activeTaxProfile.id
                        val isComparison = template.id == comparisonProfileId
                        Card(
                            onClick = {
                                viewModel.onSelectTaxProfile(template.id)
                                showProfilePickerSheet = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                }
                            ),
                            border = if (isSelected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            } else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = template.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                        )
                                        if (isComparison) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer.copy(
                                                    alpha = 0.7f
                                                )
                                            ) {
                                                Text(
                                                    text = "Benchmark",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(
                                                        horizontal = 4.dp,
                                                        vertical = 1.dp
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "Country: ${template.countryCode}  |  Currency: ${template.currencyCode}  |  FY: Month ${template.fiscalYearStartMonth}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            showProfilePickerSheet = false
                                            onNavigateToTemplateEditor(template.id)
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit Profile",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}
