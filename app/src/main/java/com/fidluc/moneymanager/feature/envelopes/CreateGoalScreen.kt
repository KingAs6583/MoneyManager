package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SelectionSheet
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Dedicated full-screen creation view for financial savings goals.
 * Supports target dates, optional virtual envelope linking, and live validation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGoalScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialGoal: GoalEntity? = null,
    envelopes: List<EnvelopeEntity> = emptyList(),
    onConfirmGoal: (suspend (goal: GoalEntity) -> Unit)? = null,
    onConfirm: ((name: String, targetAmount: Double) -> Unit)? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val isEditMode = initialGoal != null
    var name by remember(initialGoal) { mutableStateOf(initialGoal?.name ?: "") }
    var targetText by remember(initialGoal) {
        mutableStateOf(
            if (initialGoal != null && initialGoal.targetAmount > 0.0) {
                if (initialGoal.targetAmount % 1.0 == 0.0) initialGoal.targetAmount.toLong()
                    .toString()
                else initialGoal.targetAmount.toString()
            } else ""
        )
    }
    var savedText by remember(initialGoal) {
        mutableStateOf(
            if (initialGoal != null && initialGoal.savedAmount > 0.0) {
                if (initialGoal.savedAmount % 1.0 == 0.0) initialGoal.savedAmount.toLong()
                    .toString()
                else initialGoal.savedAmount.toString()
            } else ""
        )
    }
    var targetDate by remember(initialGoal) { mutableStateOf(initialGoal?.targetDate) }
    var selectedEnvelope by remember(initialGoal) {
        mutableStateOf(envelopes.firstOrNull { it.id == initialGoal?.envelopeId })
    }
    var notes by remember(initialGoal) { mutableStateOf(initialGoal?.notes ?: "") }

    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showEnvelopeSheet by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = if (isEditMode) "Edit Financial Goal" else "Create Financial Goal",
                onDismiss = onNavigateBack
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

            MoneyManagerTextField(
                value = name,
                onValueChange = { name = it },
                label = "Goal Name",
                placeholder = "e.g. Emergency Fund, Laptop, Vacation",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            MoneyManagerTextField(
                value = targetText,
                onValueChange = { targetText = it },
                label = "Target Savings Amount (${formatter.currencySymbol})",
                placeholder = "e.g. 50000",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            MoneyManagerTextField(
                value = savedText,
                onValueChange = { savedText = it },
                label = "Initial Saved Amount (${formatter.currencySymbol}) (Optional)",
                placeholder = "0.00",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Target Completion Date Field
            Card(
                onClick = { showDatePickerDialog = true },
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Target Completion Date",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val dateFormatPattern = LocalDateFormat.current
                        Text(
                            text = targetDate?.let { DateUtils.formatDate(it, dateFormatPattern) }
                                ?: "No deadline set (Optional)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (targetDate != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = 0.7f
                            )
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = "Select Date",
                        tint = finColors.walletBlue
                    )
                }
            }

            // Optional Linked Virtual Envelope
            if (envelopes.isNotEmpty()) {
                Card(
                    onClick = { showEnvelopeSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Link Budget Envelope (Optional)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = selectedEnvelope?.name ?: "None (Track manually)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (selectedEnvelope != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                    alpha = 0.7f
                                )
                            )
                        }
                        if (selectedEnvelope != null) {
                            TextButton(onClick = { selectedEnvelope = null }) {
                                Text("Clear", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            MoneyManagerTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes / Memo (Optional)",
                placeholder = "e.g. 6 months emergency expenses",
                singleLine = false,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val trimmedName = name.trim()
                    if (trimmedName.isBlank()) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Goal name cannot be blank")
                        }
                        return@Button
                    }
                    val target = targetText.toDoubleOrNull() ?: 0.0
                    if (!target.isFinite() || target <= 0.0) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Target savings amount must be greater than zero")
                        }
                        return@Button
                    }

                    val trimmedSaved = savedText.trim()
                    val initialSaved = if (trimmedSaved.isEmpty()) {
                        0.0
                    } else {
                        val parsed = trimmedSaved.toDoubleOrNull()
                        if (parsed == null || !parsed.isFinite() || parsed < 0.0) {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Initial saved amount must be a valid non-negative number")
                            }
                            return@Button
                        }
                        parsed
                    }
                    val goal =
                        (initialGoal ?: GoalEntity(name = trimmedName, targetAmount = target)).copy(
                            name = trimmedName,
                            targetAmount = target,
                            savedAmount = initialSaved,
                            targetDate = targetDate,
                            envelopeId = selectedEnvelope?.id,
                            notes = notes.trim()
                        )

                    if (isSubmitting) return@Button
                    if (onConfirmGoal != null) {
                        isSubmitting = true
                        coroutineScope.launch {
                            try {
                                onConfirmGoal(goal)
                                onNavigateBack()
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar(
                                    e.message ?: "Failed to save goal"
                                )
                            } finally {
                                isSubmitting = false
                            }
                        }
                    } else if (onConfirm != null) {
                        isSubmitting = true
                        onConfirm(trimmedName, target)
                        onNavigateBack()
                    } else {
                        onNavigateBack()
                    }
                },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Save Goal", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = targetDate ?: System.currentTimeMillis()
        )
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePickerDialog = false },
            onConfirm = { selectedMillis ->
                targetDate = selectedMillis
                showDatePickerDialog = false
            }
        )
    }

    if (showEnvelopeSheet) {
        SelectionSheet(
            title = "Select Budget Envelope",
            items = envelopes,
            onItemSelected = { env ->
                selectedEnvelope = env
                showEnvelopeSheet = false
            },
            itemLabel = { it.name },
            itemKey = { it.id },
            onDismiss = { showEnvelopeSheet = false }
        )
    }
}
