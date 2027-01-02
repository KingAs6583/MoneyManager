package com.fidluc.moneymanager.feature.tax

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.InlineDisclaimerStrip
import com.fidluc.moneymanager.core.ui.components.LastExportedFileBanner
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.ChevronLeft
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.util.openExportedFile
import com.fidluc.moneymanager.core.ui.util.shareExportedFile
import com.fidluc.moneymanager.domain.tax.AdvanceTaxMilestone
import com.fidluc.moneymanager.feature.tax.components.DeductionEditorDialog
import com.fidluc.moneymanager.feature.tax.components.RecordAdvanceTaxBottomSheet
import com.fidluc.moneymanager.feature.tax.components.TaxPnlFlowsTabContent
import com.fidluc.moneymanager.feature.tax.components.TaxPolicyConfigDialog
import com.fidluc.moneymanager.feature.tax.components.TaxRegimesTabContent
import kotlinx.coroutines.launch

private enum class ProfilePickerMode {
    ACTIVE,
    COMPARISON
}

private val TAX_PNL_TABS = listOf("Tax & Regimes", "P&L & Flows")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaxAndPnlScreen(
    regimesViewModel: TaxRegimesViewModel,
    pnlFlowsViewModel: TaxPnlFlowsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToTransactionDetail: (Long) -> Unit = {},
    onNavigateToTemplateEditor: (String?) -> Unit = {}
) {
    val bankAccounts by regimesViewModel.bankAccountsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val taxPolicyConfig by regimesViewModel.taxPolicyConfig.collectAsStateWithLifecycle()
    val activeTaxProfile by regimesViewModel.activeTaxProfile.collectAsStateWithLifecycle()
    val allTaxTemplates by regimesViewModel.allTaxTemplates.collectAsStateWithLifecycle()
    val comparisonProfileId by regimesViewModel.comparisonProfileId.collectAsStateWithLifecycle()
    val fiscalYearLabel by regimesViewModel.fiscalYearLabel.collectAsStateWithLifecycle()
    val profileSummaryState by regimesViewModel.taxProfileSummaryUiState.collectAsStateWithLifecycle()
    val lastExportedFile by regimesViewModel.lastExportedFile.collectAsStateWithLifecycle()
    val isExporting by regimesViewModel.isExportingFlow.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showDeductionsDialog by remember { mutableStateOf(false) }
    var showTaxPolicyDialog by remember { mutableStateOf(false) }
    var showExportOptionsSheet by remember { mutableStateOf(false) }
    var pendingExportTaxpayerType by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(profileSummaryState.taxpayerType)
    }
    var profilePickerMode by remember { mutableStateOf<ProfilePickerMode?>(null) }
    var recordingAdvanceTaxMilestone by remember { mutableStateOf<AdvanceTaxMilestone?>(null) }

    val tabs = TAX_PNL_TABS
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val exportXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            regimesViewModel.exportFiscalYearXlsx(
                uri = uri,
                exportTaxpayerType = pendingExportTaxpayerType
            )
        }
    }

    LaunchedEffect(Unit) {
        regimesViewModel.userMessage.collect { msg ->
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
                    IconButton(
                        enabled = !isExporting,
                        onClick = {
                            pendingExportTaxpayerType = profileSummaryState.taxpayerType
                            showExportOptionsSheet = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Export Fiscal Year Excel",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    InfoIconButton(
                        topic = HelpTopic.TAX_AND_CAPITAL_GAINS,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            )
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            // In-Screen Compact Fiscal Year Stepper & Active Profile Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            regimesViewModel.onPreviousFiscalYear()
                            pnlFlowsViewModel.onPreviousFiscalYear()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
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
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            regimesViewModel.onNextFiscalYear()
                            pnlFlowsViewModel.onNextFiscalYear()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Next Fiscal Year",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(start = 8.dp)
                        .clickable { profilePickerMode = ProfilePickerMode.ACTIVE }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(
                            start = 10.dp,
                            end = 6.dp,
                            top = 5.dp,
                            bottom = 5.dp
                        )
                    ) {
                        Text(
                            text = "Profile: ${activeTaxProfile.displayName} (${activeTaxProfile.currencyCode})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Change Tax Profile",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            InlineDisclaimerStrip(
                text = "Estimates for informational use only — not tax or legal advice.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            LastExportedFileBanner(
                exportedFile = lastExportedFile,
                onOpen = { file ->
                    if (!openExportedFile(context, file.uri, file.mimeType)) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("No app found to open Excel (.xlsx) files.")
                        }
                    }
                },
                onShare = { file ->
                    shareExportedFile(context, file.uri, file.mimeType, "Share ${file.fileName}")
                },
                onDismiss = regimesViewModel::clearLastExportedFile,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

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
                                maxLines = 1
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
                    0 -> TaxRegimesTabContent(
                        viewModel = regimesViewModel,
                        activeTaxProfile = activeTaxProfile,
                        bottomPadding = innerPadding,
                        onOpenDeductionsEditor = { showDeductionsDialog = true },
                        onOpenComparisonPicker = {
                            profilePickerMode = ProfilePickerMode.COMPARISON
                        },
                        onRecordAdvanceTaxClick = { recordingAdvanceTaxMilestone = it },
                        onNavigateToTransactionDetail = onNavigateToTransactionDetail
                    )

                    1 -> TaxPnlFlowsTabContent(
                        viewModel = pnlFlowsViewModel,
                        bottomPadding = innerPadding
                    )
                }
            }
        }
    }

    if (showExportOptionsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        MoneyManagerModalBottomSheet(
            onDismissRequest = { showExportOptionsSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Export Tax & Annual P&L (.xlsx)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Choose how the Tax_and_Annual_PnL sheet treats expenses for $fiscalYearLabel:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = pendingExportTaxpayerType == TaxpayerType.SALARIED,
                        onClick = { pendingExportTaxpayerType = TaxpayerType.SALARIED },
                        label = { Text("Personal (Income-Only)") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = pendingExportTaxpayerType == TaxpayerType.BUSINESS,
                        onClick = { pendingExportTaxpayerType = TaxpayerType.BUSINESS },
                        label = { Text("Business (Income − Exp)") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = if (pendingExportTaxpayerType == TaxpayerType.SALARIED) {
                        "Personal mode taxes Gross Income minus allowable tax deductions. Living expenses are shown separately and not deducted from taxable income."
                    } else {
                        "Business mode deducts operating expenses from Gross Income to compute Net Operating Profit (PBT) before tax."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showExportOptionsSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            showExportOptionsSheet = false
                            val safeFy = fiscalYearLabel.ifBlank { "FY" }.replace(" ", "_")
                            exportXlsxLauncher.launch("MoneyManager_Tax_${safeFy}.xlsx")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Export (.xlsx)")
                    }
                }
            }
        }
    }

    // Modal: Chapter VI-A Deduction Adjustment Dialog
    if (showDeductionsDialog) {
        val regimeState by regimesViewModel.regimeComparisonUiState.collectAsStateWithLifecycle()
        DeductionEditorDialog(
            initialDeductions = regimeState.deductions,
            taxPolicyConfig = taxPolicyConfig,
            onConfirm = { updated ->
                regimesViewModel.updateDeductions(updated)
                showDeductionsDialog = false
            },
            onResetToAuto = {
                regimesViewModel.resetDeductionsToAuto()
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
                regimesViewModel.updateTaxPolicyConfig(updatedConfig)
                showTaxPolicyDialog = false
            },
            onResetToDefaults = {
                regimesViewModel.resetTaxPolicyConfigToDefaults()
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
                if (regimesViewModel.recordAdvanceTaxPayment(
                        amount = amount,
                        bankAccountId = bankAccountId,
                        challanRef = challanRef
                    )
                ) {
                    recordingAdvanceTaxMilestone = null
                }
            }
        )
    }

    // Modal: Select Tax Profile or Comparison Profile Bottom Sheet
    profilePickerMode?.let { mode ->
        val isComparisonPicker = mode == ProfilePickerMode.COMPARISON
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        MoneyManagerModalBottomSheet(
            onDismissRequest = { profilePickerMode = null },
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
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Text(
                            text = if (isComparisonPicker) "Compare Against Profile" else "Select Tax Profile",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isComparisonPicker) {
                                "Pick a benchmark profile or reset to your own profile"
                            } else {
                                "Tax brackets, capital gains, and schedules adapt dynamically"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isComparisonPicker) {
                            if (comparisonProfileId != null) {
                                TextButton(
                                    onClick = {
                                        regimesViewModel.setComparisonProfile(null)
                                        profilePickerMode = null
                                    }
                                ) {
                                    Text("Reset", fontSize = 12.sp)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    profilePickerMode = null
                                    showTaxPolicyDialog = true
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Policy & Limits",
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Policy", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    profilePickerMode = null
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
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = allTaxTemplates,
                        key = { it.id },
                        contentType = { "tax_template_row" }
                    ) { template ->
                        val isSelected = if (isComparisonPicker) {
                            template.id == (comparisonProfileId ?: activeTaxProfile.id)
                        } else {
                            template.id == activeTaxProfile.id
                        }
                        val isComparison = template.id == comparisonProfileId
                        Card(
                            onClick = {
                                if (isComparisonPicker) {
                                    regimesViewModel.setComparisonProfile(
                                        if (template.id == activeTaxProfile.id) null else template.id
                                    )
                                } else {
                                    regimesViewModel.onSelectTaxProfile(template.id)
                                }
                                profilePickerMode = null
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
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = template.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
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
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(
                                                        horizontal = 5.dp,
                                                        vertical = 2.dp
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${template.countryCode} • ${template.currencyCode} • FY Month ${template.fiscalYearStartMonth}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!isComparisonPicker) {
                                        IconButton(
                                            onClick = {
                                                profilePickerMode = null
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
