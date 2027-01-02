package com.fidluc.moneymanager.feature.tax

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.InlineDisclaimerStrip
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.feature.tax.components.TaxBracketRowItem
import com.fidluc.moneymanager.feature.tax.components.TaxJsonEditorTab
import com.fidluc.moneymanager.feature.tax.components.TaxParametersSection
import com.fidluc.moneymanager.feature.tax.components.TaxProfileMetadataSection
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

private val REBATE_MODES = listOf("NONE", "FULL_REBATE", "MARGINAL_RELIEF")

/**
 * Dedicated full-screen route for building and editing universal tax templates.
 * State is hoisted into [TaxTemplateEditorViewModel] so unsaved edits survive rotation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaxTemplateEditorScreen(
    viewModel: TaxTemplateEditorViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.navigateBackEvents.collect {
            onNavigateBack()
        }
    }

    val handleDismissRequest: () -> Unit = {
        if (viewModel.isDirty()) {
            showDiscardDialog = true
        } else {
            onNavigateBack()
        }
    }

    BackHandler(enabled = true) {
        if (!state.isSaving) {
            handleDismissRequest()
        }
    }

    AppScreenContainer(
        modifier = modifier,
        topBar = {
            EditorTopBar(
                title = when {
                    !state.isEditMode -> "Create Tax Profile"
                    state.isCloningBuiltIn -> "Clone Tax Profile"
                    else -> "Edit Tax Profile"
                },
                onDismiss = handleDismissRequest,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.TAX_PROFILE_RULES,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    if (state.canDelete) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            enabled = !state.isSaving
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Profile",
                                tint = finColors.expense
                            )
                        }
                    }
                    if (state.notFoundError == null) {
                        IconButton(
                            onClick = viewModel::onSave,
                            enabled = !state.isSaving && state.isLoaded
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Save Profile",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true
    ) { innerPadding ->
        if (!state.isLoaded) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp))
            }
            return@AppScreenContainer
        }

        val notFound = state.notFoundError
        if (notFound != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = notFound,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = onNavigateBack) {
                    Text("Go Back")
                }
            }
            return@AppScreenContainer
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SecondaryTabRow(
                selectedTabIndex = state.selectedTab,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = state.selectedTab == 0,
                    onClick = { viewModel.switchTab(0) },
                    text = { Text("Multi-Row Builder", fontWeight = FontWeight.SemiBold) }
                )
                Tab(
                    selected = state.selectedTab == 1,
                    onClick = { viewModel.switchTab(1) },
                    text = { Text("JSON Editor", fontWeight = FontWeight.SemiBold) }
                )
            }

            InlineDisclaimerStrip(
                text = "Estimates for informational use only — not tax or legal advice.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )

            if (state.isCloningBuiltIn) {
                InlineDisclaimerStrip(
                    text = "Built-in profiles are read-only. Saving will create a custom copy.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TaxProfileMetadataSection(
                    displayName = state.displayName,
                    onDisplayNameChange = { value ->
                        viewModel.updateState { it.copy(displayName = value) }
                    },
                    countryCode = state.countryCode,
                    onCountryCodeChange = { value ->
                        viewModel.updateState { it.copy(countryCode = value.uppercase()) }
                    },
                    currencyCode = state.currencyCode,
                    onCurrencyCodeChange = { value ->
                        viewModel.updateState { it.copy(currencyCode = value.uppercase()) }
                    },
                    fyStartMonthText = state.fyStartMonthText,
                    onFyStartMonthChange = { value ->
                        viewModel.updateState { it.copy(fyStartMonthText = value) }
                    },
                    standardDeductionText = state.standardDeductionText,
                    onStandardDeductionChange = { value ->
                        viewModel.updateState { it.copy(standardDeductionText = value) }
                    }
                )

                if (state.selectedTab == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "INCOME TAX SLAB BRACKETS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.sp
                        )
                        OutlinedButton(
                            onClick = viewModel::addBracketRow,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Add Slab",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Slab", fontSize = 11.sp)
                        }
                    }

                    state.bracketRows.forEach { rowState ->
                        key(rowState.rowId) {
                            TaxBracketRowItem(
                                bracket = rowState.bracket,
                                rowKey = rowState.rowId to state.bracketSyncVersion,
                                canDelete = state.bracketRows.size > 1,
                                onUpdate = { updated ->
                                    viewModel.updateBracketRow(
                                        rowState.rowId,
                                        updated
                                    )
                                },
                                onValidationChange = { invalidUpTo, invalidRate ->
                                    viewModel.onBracketValidationChanged(
                                        rowState.rowId,
                                        invalidUpTo,
                                        invalidRate
                                    )
                                },
                                onDelete = { viewModel.deleteBracketRow(rowState.rowId) }
                            )
                        }
                    }

                    TaxParametersSection(
                        stcgRateText = state.stcgRateText,
                        onStcgRateChange = { value ->
                            viewModel.updateState { it.copy(stcgRateText = value) }
                        },
                        ltcgRateText = state.ltcgRateText,
                        onLtcgRateChange = { value ->
                            viewModel.updateState { it.copy(ltcgRateText = value) }
                        },
                        ltcgExemptionText = state.ltcgExemptionText,
                        onLtcgExemptionChange = { value ->
                            viewModel.updateState { it.copy(ltcgExemptionText = value) }
                        },
                        equityHoldingDaysText = state.equityHoldingDaysText,
                        onEquityHoldingDaysChange = { value ->
                            viewModel.updateState { it.copy(equityHoldingDaysText = value) }
                        },
                        withholdingTaxName = state.withholdingTaxName,
                        onWithholdingTaxNameChange = { value ->
                            viewModel.updateState { it.copy(withholdingTaxName = value) }
                        },
                        withholdingTaxRateText = state.withholdingTaxRateText,
                        onWithholdingTaxRateChange = { value ->
                            viewModel.updateState { it.copy(withholdingTaxRateText = value) }
                        },
                        indirectTaxName = state.indirectTaxName,
                        onIndirectTaxNameChange = { value ->
                            viewModel.updateState { it.copy(indirectTaxName = value) }
                        },
                        indirectTaxRateText = state.indirectTaxRateText,
                        onIndirectTaxRateChange = { value ->
                            viewModel.updateState { it.copy(indirectTaxRateText = value) }
                        },
                        cessRateText = state.cessRateText,
                        onCessRateChange = { value ->
                            viewModel.updateState { it.copy(cessRateText = value) }
                        },
                        rebateLimitText = state.rebateLimitText,
                        onRebateLimitChange = { value ->
                            viewModel.updateState { it.copy(rebateLimitText = value) }
                        }
                    )

                    // Section 4: Country-Adaptive Tax Rules (DB/JSON-driven)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Adaptive Country Rules",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = state.otherAssetHoldingDaysText,
                            onValueChange = { value ->
                                viewModel.updateState { it.copy(otherAssetHoldingDaysText = value) }
                            },
                            label = { Text("Other Holding Days") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = state.advanceTaxThresholdText,
                            onValueChange = { value ->
                                viewModel.updateState { it.copy(advanceTaxThresholdText = value) }
                            },
                            label = { Text("Adv. Tax Threshold") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        REBATE_MODES.forEach { mode ->
                            FilterChip(
                                selected = state.rebateMode == mode,
                                onClick = {
                                    viewModel.updateState { it.copy(rebateMode = mode) }
                                },
                                label = {
                                    Text(
                                        text = when (mode) {
                                            "FULL_REBATE" -> "Full Rebate"
                                            "MARGINAL_RELIEF" -> "Marginal"
                                            else -> "No Rebate"
                                        },
                                        fontSize = 11.sp
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = state.maxRebateAmountText,
                            onValueChange = { value ->
                                viewModel.updateState { it.copy(maxRebateAmountText = value) }
                            },
                            label = { Text("Max Rebate (0=Full)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = state.otherLtcgRateText,
                            onValueChange = { value ->
                                viewModel.updateState { it.copy(otherLtcgRateText = value) }
                            },
                            label = { Text("Other LTCG %") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = state.allowItemizedDeductions,
                            onClick = {
                                viewModel.updateState {
                                    it.copy(allowItemizedDeductions = !it.allowItemizedDeductions)
                                }
                            },
                            label = { Text("Itemized", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = state.allowStclAgainstLtcg,
                            onClick = {
                                viewModel.updateState {
                                    it.copy(allowStclAgainstLtcg = !it.allowStclAgainstLtcg)
                                }
                            },
                            label = { Text("STCL→LTCG", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = state.applyCessToCapitalGains,
                            onClick = {
                                viewModel.updateState {
                                    it.copy(applyCessToCapitalGains = !it.applyCessToCapitalGains)
                                }
                            },
                            label = { Text("Cess on CG", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    TaxJsonEditorTab(
                        rawBracketsJson = state.rawBracketsJson,
                        onRawBracketsJsonChange = viewModel::onRawBracketsJsonChange,
                        jsonError = state.jsonError,
                        onCopyFullProfileJson = viewModel::buildFullProfileJsonSnapshot,
                        onImportFullProfileJson = { pasted ->
                            val result = viewModel.importFullProfileJson(pasted)
                            result.fold(
                                onSuccess = { imported ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Imported '${imported.displayName}'")
                                    }
                                    null
                                },
                                onFailure = { err ->
                                    err.message ?: "Failed to parse profile JSON"
                                }
                            )
                        }
                    )
                }

                val errMsg = state.validationError
                if (errMsg != null || state.jsonError != null) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (errMsg != null) {
                            Text(
                                text = errMsg,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (state.jsonError != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = viewModel::discardJsonEdits,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(
                                        text = "Discard JSON edits",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = handleDismissRequest,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = viewModel::onSave,
                        enabled = !state.isSaving,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.weight(1.5f)
                    ) {
                        Text(
                            text = when {
                                !state.isEditMode -> "Create Profile"
                                state.isCloningBuiltIn -> "Save Custom Copy"
                                else -> "Save Changes"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    val existingTemplate = state.initialTemplate
    if (showDeleteDialog && existingTemplate != null) {
        ConfirmationDialog(
            title = "Delete Tax Profile",
            message = "Are you sure you want to delete '${existingTemplate.displayName}'? This action cannot be undone.",
            confirmButtonText = "Delete",
            isDestructive = true,
            onConfirm = {
                showDeleteDialog = false
                viewModel.onDelete()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showDiscardDialog) {
        ConfirmationDialog(
            title = "Discard Changes?",
            message = "Any unsaved edits to this tax profile will be lost.",
            confirmButtonText = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardDialog = false }
        )
    }
}
