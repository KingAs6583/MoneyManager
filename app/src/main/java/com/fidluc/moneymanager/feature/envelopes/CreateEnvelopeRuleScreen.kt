package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.ui.theme.financialColors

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
    val existingRule by viewModel.existingRule.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    var selectedCategory by remember { mutableStateOf<AccountEntity?>(null) }
    var selectedTargetEnvelope by remember { mutableStateOf<EnvelopeEntity?>(null) }
    var selectedSpilloverEnvelope by remember { mutableStateOf<EnvelopeEntity?>(null) }
    var selectedRuleType by remember { mutableStateOf(RuleType.PERCENTAGE) }
    var valueText by remember { mutableStateOf("") }
    var priorityText by remember { mutableStateOf("1") }

    var categoryExpanded by remember { mutableStateOf(false) }
    var targetEnvelopeExpanded by remember { mutableStateOf(false) }
    var ruleTypeExpanded by remember { mutableStateOf(false) }
    var spilloverExpanded by remember { mutableStateOf(false) }

    val isEditMode = existingRule != null

    // Pre-populate when category or existingRule loads
    LaunchedEffect(incomeCategories, envelopes, existingRule, viewModel.initialCategoryId) {
        if (existingRule != null) {
            val rule = existingRule!!
            selectedCategory = incomeCategories.find { it.id == rule.incomeCategoryId }
            selectedTargetEnvelope = envelopes.find { it.id == rule.envelopeId }
            selectedSpilloverEnvelope =
                rule.spilloverEnvelopeId?.let { spId -> envelopes.find { it.id == spId } }
            selectedRuleType = rule.ruleType
            valueText = rule.allocationValue.toString()
            priorityText = rule.priority.toString()
        } else if (selectedCategory == null && viewModel.initialCategoryId != null) {
            selectedCategory = incomeCategories.find { it.id == viewModel.initialCategoryId }
        } else if (selectedCategory == null && incomeCategories.isNotEmpty()) {
            selectedCategory = incomeCategories.first()
        }

        if (selectedTargetEnvelope == null && envelopes.isNotEmpty() && existingRule == null) {
            selectedTargetEnvelope = envelopes.first()
        }
    }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEditMode) "Edit Allocation Rule" else "Create Allocation Rule",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Income Category Dropdown
            ExposedDropdownMenuBox(
                expanded = categoryExpanded,
                onExpandedChange = { categoryExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                MoneyManagerTextField(
                    value = selectedCategory?.name ?: "Select Income Category",
                    onValueChange = {},
                    readOnly = true,
                    label = "Triggering Income Category",
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                    modifier = Modifier
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false }
                ) {
                    incomeCategories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat.name, fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                selectedCategory = cat
                                categoryExpanded = false
                            }
                        )
                    }
                }
            }

            // Target Virtual Envelope Dropdown
            ExposedDropdownMenuBox(
                expanded = targetEnvelopeExpanded,
                onExpandedChange = { targetEnvelopeExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                MoneyManagerTextField(
                    value = selectedTargetEnvelope?.name ?: "Select Target Envelope",
                    onValueChange = {},
                    readOnly = true,
                    label = "Target Virtual Envelope",
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = targetEnvelopeExpanded) },
                    modifier = Modifier
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = targetEnvelopeExpanded,
                    onDismissRequest = { targetEnvelopeExpanded = false }
                ) {
                    envelopes.forEach { env ->
                        DropdownMenuItem(
                            text = { Text(env.name, fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                selectedTargetEnvelope = env
                                targetEnvelopeExpanded = false
                            }
                        )
                    }
                }
            }

            // Rule Type Dropdown
            ExposedDropdownMenuBox(
                expanded = ruleTypeExpanded,
                onExpandedChange = { ruleTypeExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                MoneyManagerTextField(
                    value = when (selectedRuleType) {
                        RuleType.FIXED_AMOUNT -> "Fixed Amount (₹)"
                        RuleType.PERCENTAGE -> "Percentage Split (%)"
                    },
                    onValueChange = {},
                    readOnly = true,
                    label = "Allocation Mode",
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = ruleTypeExpanded) },
                    modifier = Modifier
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = ruleTypeExpanded,
                    onDismissRequest = { ruleTypeExpanded = false }
                ) {
                    RuleType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = when (type) {
                                            RuleType.FIXED_AMOUNT -> "Fixed Amount (₹)"
                                            RuleType.PERCENTAGE -> "Percentage Split (%)"
                                        },
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = when (type) {
                                            RuleType.FIXED_AMOUNT -> "Deducts a specific currency amount first before percentage splits"
                                            RuleType.PERCENTAGE -> "Allocates a percentage of the remaining income"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                selectedRuleType = type
                                ruleTypeExpanded = false
                            }
                        )
                    }
                }
            }

            // Allocation Value Input
            MoneyManagerTextField(
                value = valueText,
                onValueChange = { valueText = it },
                label = if (selectedRuleType == RuleType.FIXED_AMOUNT) "Fixed Deduction Amount (₹)" else "Allocation Percentage (%)",
                placeholder = if (selectedRuleType == RuleType.FIXED_AMOUNT) "e.g. 5000" else "e.g. 30",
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
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Optional Spillover Envelope Dropdown
            ExposedDropdownMenuBox(
                expanded = spilloverExpanded,
                onExpandedChange = { spilloverExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                MoneyManagerTextField(
                    value = selectedSpilloverEnvelope?.name ?: "None (Optional)",
                    onValueChange = {},
                    readOnly = true,
                    label = "Cap Spillover Overflow Envelope (Optional)",
                    supportingText = {
                        Text(
                            text = "If target envelope hits its cap limit, surplus cash automatically flows here",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = spilloverExpanded) },
                    modifier = Modifier
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = spilloverExpanded,
                    onDismissRequest = { spilloverExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("None", fontWeight = FontWeight.SemiBold) },
                        onClick = {
                            selectedSpilloverEnvelope = null
                            spilloverExpanded = false
                        }
                    )
                    envelopes.filter { it.id != selectedTargetEnvelope?.id }.forEach { env ->
                        DropdownMenuItem(
                            text = { Text(env.name, fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                selectedSpilloverEnvelope = env
                                spilloverExpanded = false
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val cat = selectedCategory
                    val targetEnv = selectedTargetEnvelope
                    val value = valueText.toDoubleOrNull() ?: 0.0
                    val priority = priorityText.toIntOrNull() ?: 1

                    if (cat != null && targetEnv != null && value > 0.0) {
                        viewModel.saveRule(
                            incomeCategoryId = cat.id,
                            envelopeId = targetEnv.id,
                            ruleType = selectedRuleType,
                            allocationValue = value,
                            priority = priority,
                            spilloverEnvelopeId = selectedSpilloverEnvelope?.id,
                            onSuccess = onNavigateBack
                        )
                    }
                },
                enabled = selectedCategory != null &&
                        selectedTargetEnvelope != null &&
                        (valueText.toDoubleOrNull() ?: 0.0) > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = if (isEditMode) "Save Rule Changes" else "Create Rule",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
