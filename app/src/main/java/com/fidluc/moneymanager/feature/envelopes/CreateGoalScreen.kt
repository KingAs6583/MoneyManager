package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SelectionSheet
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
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
    envelopes: List<EnvelopeEntity> = emptyList(),
    onConfirmGoal: ((goal: GoalEntity) -> Unit)? = null,
    onConfirm: ((name: String, targetAmount: Double) -> Unit)? = null,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var name by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }
    var savedText by remember { mutableStateOf("") }
    var targetDate by remember { mutableStateOf<Long?>(null) }
    var selectedEnvelope by remember { mutableStateOf<EnvelopeEntity?>(null) }
    var notes by remember { mutableStateOf("") }

    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showEnvelopeSheet by remember { mutableStateOf(false) }

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = "Create Financial Goal",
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
                        Text(
                            text = targetDate?.let { DateUtils.formatDate(it, "dd MMM yyyy") }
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
                    if (target <= 0.0) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Target savings amount must be greater than zero")
                        }
                        return@Button
                    }

                    val initialSaved = savedText.toDoubleOrNull() ?: 0.0
                    val goal = GoalEntity(
                        name = trimmedName,
                        targetAmount = target,
                        savedAmount = initialSaved,
                        targetDate = targetDate,
                        envelopeId = selectedEnvelope?.id,
                        notes = notes.trim()
                    )

                    if (onConfirmGoal != null) {
                        onConfirmGoal(goal)
                    } else if (onConfirm != null) {
                        onConfirm(trimmedName, target)
                    }
                    onNavigateBack()
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue),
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
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    targetDate = datePickerState.selectedDateMillis
                    showDatePickerDialog = false
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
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
            onDismiss = { showEnvelopeSheet = false }
        )
    }
}
