package com.fidluc.moneymanager.feature.envelopes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.RuleType

/**
 * Dedicated Full-Screen Form to create or edit an Envelope Allocation Rule for an Income Category.
 * Zero popup alerts, zero emojis, 100% full-screen navigation with clear Back Arrow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEnvelopeRuleScreen(
    viewModel: CreateEnvelopeRuleViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val incomeCategories by viewModel.incomeCategories.collectAsStateWithLifecycle()
    val envelopes by viewModel.envelopes.collectAsStateWithLifecycle()
    val allRules by viewModel.allRules.collectAsStateWithLifecycle()
    val existingRule by viewModel.existingRule.collectAsStateWithLifecycle()
    val ruleNotFound by viewModel.ruleNotFound.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current

    var selectedCategory by remember { mutableStateOf<AccountEntity?>(null) }
    var selectedTargetEnvelope by remember { mutableStateOf<EnvelopeEntity?>(null) }
    var selectedSpilloverEnvelope by remember { mutableStateOf<EnvelopeEntity?>(null) }
    var preservedArchivedSpilloverId by remember(existingRule?.id) { mutableStateOf<Long?>(null) }
    var resolvedPrefillTargetId by remember(existingRule?.id) { mutableStateOf<Long?>(null) }
    var resolvedPrefillCategoryId by remember(existingRule?.id) { mutableStateOf<Long?>(null) }
    var didPrefillScalars by remember(existingRule?.id) { mutableStateOf(false) }
    var didPrefillExisting by remember(existingRule?.id) { mutableStateOf(false) }
    var selectedRuleType by remember { mutableStateOf(RuleType.PERCENTAGE) }
    var valueText by remember { mutableStateOf("") }
    var priorityText by remember { mutableStateOf("1") }

    val isEditMode = existingRule != null

    // Pre-populate once per rule so upstream Room emissions never overwrite in-progress edits
    LaunchedEffect(
        incomeCategories,
        envelopes,
        existingRule,
        viewModel.initialCategoryId,
        viewModel.initialEnvelopeId
    ) {
        if (existingRule != null) {
            if (!didPrefillExisting) {
                val rule = existingRule!!
                if (!didPrefillScalars) {
                    selectedRuleType = rule.ruleType
                    valueText = rule.allocationValue.toString()
                    priorityText = rule.priority.toString()
                    didPrefillScalars = true
                }
                if (selectedCategory == null) {
                    selectedCategory = incomeCategories.find { it.id == rule.incomeCategoryId }
                }
                if (selectedTargetEnvelope == null) {
                    selectedTargetEnvelope = envelopes.find { it.id == rule.envelopeId }
                }
                if (selectedSpilloverEnvelope == null) {
                    val activeSpillover =
                        rule.spilloverEnvelopeId?.let { spId -> envelopes.find { it.id == spId } }
                    selectedSpilloverEnvelope = activeSpillover
                    preservedArchivedSpilloverId =
                        if (rule.spilloverEnvelopeId != null && activeSpillover == null) {
                            rule.spilloverEnvelopeId
                        } else {
                            null
                        }
                }
                if (incomeCategories.isNotEmpty() && envelopes.isNotEmpty()) {
                    resolvedPrefillCategoryId = rule.incomeCategoryId.takeIf { id ->
                        incomeCategories.any { it.id == id }
                    }
                    resolvedPrefillTargetId = rule.envelopeId.takeIf { id ->
                        envelopes.any { it.id == id }
                    }
                    didPrefillExisting = true
                }
            }
        } else {
            if (selectedTargetEnvelope == null && viewModel.initialEnvelopeId != null) {
                selectedTargetEnvelope = envelopes.find { it.id == viewModel.initialEnvelopeId }
            }
            if (selectedCategory == null && viewModel.initialCategoryId != null) {
                selectedCategory = incomeCategories.find { it.id == viewModel.initialCategoryId }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(ruleNotFound) {
        if (ruleNotFound) {
            snackbarHostState.showSnackbar("Allocation rule not found. It may have been removed.")
            onNavigateBack()
        }
    }

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val isFormDirty = if (isEditMode) {
        val orig = existingRule
        orig != null && (
                (didPrefillScalars && (
                        selectedRuleType != orig.ruleType ||
                                valueText != orig.allocationValue.toString() ||
                                priorityText != orig.priority.toString()
                        )) ||
                        (didPrefillExisting && (
                                selectedCategory?.id != resolvedPrefillCategoryId ||
                                        selectedTargetEnvelope?.id != resolvedPrefillTargetId ||
                                        (selectedSpilloverEnvelope?.id
                                            ?: preservedArchivedSpilloverId) != orig.spilloverEnvelopeId
                                ))
                )
    } else {
        valueText.isNotBlank() ||
                selectedRuleType != RuleType.PERCENTAGE ||
                priorityText != "1" ||
                (selectedCategory != null && selectedCategory?.id != viewModel.initialCategoryId) ||
                (selectedTargetEnvelope != null && selectedTargetEnvelope?.id != viewModel.initialEnvelopeId) ||
                selectedSpilloverEnvelope != null
    }
    val handleDismiss: () -> Unit = {
        if (isFormDirty) showDiscardConfirmDialog = true else onNavigateBack()
    }
    BackHandler { handleDismiss() }

    if (showDiscardConfirmDialog) {
        ConfirmationDialog(
            title = "Discard Allocation Rule",
            message = "You have unsaved allocation rule details. Discard and go back?",
            confirmButtonText = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardConfirmDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardConfirmDialog = false }
        )
    }

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = if (isEditMode) "Edit Allocation Rule" else "Create Allocation Rule",
                onDismiss = handleDismiss,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.ENVELOPE_ALLOCATION_RULES,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Income Category Selector
            SearchableBottomSheetSelector(
                label = "Triggering Income Category",
                items = incomeCategories,
                selectedItem = selectedCategory,
                onSelect = { selectedCategory = it },
                itemLabel = { it.name },
                itemKey = { it.id },
                searchPlaceholder = "Search income category...",
                placeholder = "Select Income Category"
            )

            // Target Virtual Envelope Selector
            val existingMatch = remember(
                isEditMode,
                allRules,
                selectedCategory?.id,
                selectedTargetEnvelope?.id
            ) {
                if (isEditMode) null else allRules.firstOrNull {
                    it.isActive &&
                            it.incomeCategoryId == selectedCategory?.id &&
                            it.envelopeId == selectedTargetEnvelope?.id
                }
            }
            SearchableBottomSheetSelector(
                label = "Target Virtual Envelope",
                items = envelopes,
                selectedItem = selectedTargetEnvelope,
                onSelect = { selectedTargetEnvelope = it },
                itemLabel = { it.name },
                itemKey = { it.id },
                searchPlaceholder = "Search envelope...",
                placeholder = "Select Target Envelope"
            )
            if (existingMatch != null) {
                Text(
                    text = "An active rule already exists for this category and envelope; saving will update it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Allocation Mode Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Allocation Mode",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedRuleType == RuleType.PERCENTAGE,
                        onClick = { selectedRuleType = RuleType.PERCENTAGE },
                        label = { Text("Percentage Split (%)") }
                    )
                    FilterChip(
                        selected = selectedRuleType == RuleType.FIXED_AMOUNT,
                        onClick = { selectedRuleType = RuleType.FIXED_AMOUNT },
                        label = { Text("Fixed Amount (${formatter.currencySymbol})") }
                    )
                }
                Text(
                    text = if (selectedRuleType == RuleType.FIXED_AMOUNT) {
                        "Deducts a specific currency amount first before percentage splits"
                    } else {
                        "Allocates a percentage of the remaining income"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Allocation Value Input
            val excludeRuleId = remember(
                existingRule?.id,
                allRules,
                selectedCategory?.id,
                selectedTargetEnvelope?.id
            ) {
                existingRule?.id ?: allRules.firstOrNull {
                    it.isActive &&
                            it.incomeCategoryId == selectedCategory?.id &&
                            it.envelopeId == selectedTargetEnvelope?.id
                }?.id ?: 0L
            }
            val existingActivePctSum = remember(
                allRules,
                selectedCategory?.id,
                selectedTargetEnvelope?.id,
                excludeRuleId
            ) {
                val catId = selectedCategory?.id ?: return@remember 0.0
                allRules
                    .filter {
                        it.isActive &&
                                it.ruleType == RuleType.PERCENTAGE &&
                                it.incomeCategoryId == catId &&
                                it.id != excludeRuleId
                    }
                    .sumOf { it.allocationValue }
            }
            val remainingPct = (100.0 - existingActivePctSum).coerceAtLeast(0.0)
            val parsedValue =
                remember(valueText) { FinancialMathUtils.parseDecimalInput(valueText) }
            val parsedPriority = remember(priorityText) {
                val trimmed = priorityText.trim()
                if (trimmed.isEmpty()) 1 else trimmed.toIntOrNull()
            }
            val isPriorityInvalid = parsedPriority == null || parsedPriority < 1
            val ruleWillBeActive = existingRule?.isActive ?: true
            val isPctOverLimit = selectedRuleType == RuleType.PERCENTAGE &&
                    ruleWillBeActive &&
                    selectedCategory != null &&
                    parsedValue != null &&
                    parsedValue.isFinite() &&
                    (existingActivePctSum + parsedValue > 100.0 + 1e-6)
            val formattedRemaining = formatFixed(remainingPct, 2)
                .trimEnd('0').trimEnd('.')

            MoneyManagerTextField(
                value = valueText,
                onValueChange = { valueText = it },
                label = if (selectedRuleType == RuleType.FIXED_AMOUNT) "Fixed Deduction Amount (${formatter.currencySymbol})" else "Allocation Percentage (%)",
                placeholder = if (selectedRuleType == RuleType.FIXED_AMOUNT) "e.g. 5000" else "e.g. 30",
                isError = isPctOverLimit,
                supportingText = if (selectedRuleType == RuleType.PERCENTAGE && selectedCategory != null) {
                    {
                        Text(
                            text = if (isPctOverLimit) {
                                "Exceeds 100% total. Remaining available: $formattedRemaining%"
                            } else {
                                "Remaining available: $formattedRemaining%"
                            },
                            color = if (isPctOverLimit) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Execution Priority Input
            MoneyManagerTextField(
                value = priorityText,
                onValueChange = { priorityText = it },
                label = "Rule Priority (1 = Highest / Evaluated First)",
                placeholder = "e.g. 1",
                isError = isPriorityInvalid,
                supportingText = if (isPriorityInvalid) {
                    {
                        Text(
                            text = "Priority must be a whole number of 1 or higher.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Optional Spillover Envelope Selector
            val spilloverCandidates = remember(envelopes, selectedTargetEnvelope) {
                envelopes.filter { it.id != selectedTargetEnvelope?.id }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SearchableBottomSheetSelector(
                    label = "Cap Spillover Overflow Envelope (Optional)",
                    items = spilloverCandidates,
                    selectedItem = selectedSpilloverEnvelope,
                    onSelect = {
                        selectedSpilloverEnvelope = it
                        preservedArchivedSpilloverId = null
                    },
                    itemLabel = { it.name },
                    itemKey = { it.id },
                    searchPlaceholder = "Search spillover envelope...",
                    placeholder = if (preservedArchivedSpilloverId != null) "Archived envelope preserved" else "None (Optional)",
                    onClearSelection = {
                        selectedSpilloverEnvelope = null
                        preservedArchivedSpilloverId = null
                    }
                )
                if (preservedArchivedSpilloverId != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Archived spillover envelope preserved: choose a replacement or clear it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                selectedSpilloverEnvelope = null
                                preservedArchivedSpilloverId = null
                            }
                        ) {
                            Text("Clear")
                        }
                    }
                }
                Text(
                    text = "If target envelope hits its cap limit, surplus cash automatically flows here",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val cat = selectedCategory
                    val targetEnv = selectedTargetEnvelope
                    val value = parsedValue ?: 0.0
                    val priority = parsedPriority
                    if (priority == null || priority < 1) {
                        return@Button
                    }

                    if (cat != null && targetEnv != null && value.isFinite() && value > 0.0) {
                        viewModel.saveRule(
                            incomeCategoryId = cat.id,
                            envelopeId = targetEnv.id,
                            ruleType = selectedRuleType,
                            allocationValue = value,
                            priority = priority,
                            spilloverEnvelopeId = selectedSpilloverEnvelope?.id
                                ?: preservedArchivedSpilloverId,
                            onSuccess = onNavigateBack
                        )
                    }
                },
                enabled = !isSaving &&
                        selectedCategory != null &&
                        selectedTargetEnvelope != null &&
                        !isPctOverLimit &&
                        !isPriorityInvalid &&
                        (parsedValue?.let { it.isFinite() && it > 0.0 } == true),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isEditMode) "Save Rule Changes" else "Create Rule",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
