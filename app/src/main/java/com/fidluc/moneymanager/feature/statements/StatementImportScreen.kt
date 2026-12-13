package com.fidluc.moneymanager.feature.statements

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.data.portability.OpenDocumentWithInitialUriContract
import com.fidluc.moneymanager.core.security.securityManager
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerAlertDialog
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.feature.accounts.components.InlineAccountCreationSheet
import com.fidluc.moneymanager.feature.statements.components.StatementColumnMappingStep
import com.fidluc.moneymanager.feature.statements.components.StatementPreviewCommitStep
import com.fidluc.moneymanager.feature.statements.components.StatementTargetFileStep
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Dedicated 3-step Bank Statement Ingestion & Reconciliation Screen.
 * Anti-God Object: composes focused step subcomponents.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementImportScreen(
    modifier: Modifier = Modifier,
    viewModel: StatementImportViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val statementsInitialUri by viewModel.statementsFolderInitialUri.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var inlineAccountPrefill by remember {
        mutableStateOf<Pair<String, ((Long, String) -> Unit)>?>(
            null
        )
    }
    var inlineCategoryPrompt by remember {
        mutableStateOf<Pair<Boolean, ((Long, String) -> Unit)>?>(
            null
        )
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = OpenDocumentWithInitialUriContract(
            arrayOf(
                "text/*",
                "text/csv",
                "application/csv",
                "application/vnd.ms-excel",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/pdf",
                "*/*"
            )
        )
    ) { uri ->
        if (uri != null) {
            selectedFileUri = uri
            viewModel.onStatementFileSelected(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Import Statement",
                onNavigateBack = onNavigateBack,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.STATEMENT_IMPORT_GUIDE,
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
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Step Progress Indicator
            StepProgressHeader(currentStep = uiState.importStep)

            uiState.errorMessage?.let { errorText ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Error",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.dismissError() }) {
                            Text(
                                text = "Dismiss",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                when (uiState.importStep) {
                    1 -> StatementTargetFileStep(
                        activeAccounts = uiState.activeAccounts,
                        selectedAccountId = uiState.selectedTargetAccountId,
                        pendingSandboxCount = uiState.pendingSandboxCount,
                        statementKind = uiState.detectedStatementKind,
                        onStatementKindSelected = { viewModel.onStatementKindSelected(it) },
                        onAccountSelected = { viewModel.setSelectedTargetAccount(it) },
                        onSelectFileClick = {
                            context.securityManager.suppressNextAutoLock()
                            filePickerLauncher.launch(statementsInitialUri)
                        },
                        onOpenSandbox = { viewModel.openPersistentSandbox() }
                    )

                    2 -> StatementColumnMappingStep(
                        columnMapping = uiState.columnMapping,
                        sampleRows = uiState.sampleRows,
                        fileName = uiState.selectedFileName,
                        detectedFormat = uiState.detectedFileFormat,
                        onMappingUpdated = { viewModel.updateColumnMapping(it) },
                        onSheetSelected = { viewModel.selectSheet(it) },
                        onStatementKindSelected = { viewModel.onStatementKindSelected(it) },
                        onToggleFlipSigns = { viewModel.onToggleFlipSigns(it) },
                        onBackClick = { viewModel.setImportStep(1) },
                        onDryRunClick = {
                            selectedFileUri?.let { uri ->
                                viewModel.generateImportPreview(uri)
                            }
                        }
                    )

                    3 -> {
                        val preview = uiState.importPreview
                        if (preview != null) {
                            var showCommitAllDialog by remember { mutableStateOf(false) }
                            var showResetDialog by remember { mutableStateOf(false) }
                            StatementPreviewCommitStep(
                                preview = preview,
                                expenseCategories = uiState.expenseCategories,
                                incomeCategories = uiState.incomeCategories,
                                assetAccounts = uiState.assetAccounts,
                                liabilityAccounts = uiState.liabilityAccounts,
                                fileName = uiState.selectedFileName,
                                showUncategorizedOnly = uiState.showUncategorizedOnly,
                                useRawDescriptions = uiState.useRawDescriptions,
                                onToggleUncategorizedOnly = { viewModel.toggleUncategorizedFilter() },
                                onToggleUseRawDescriptions = { viewModel.toggleUseRawDescriptions() },
                                onToggleRowIncluded = { viewModel.toggleRowIncluded(it) },
                                onOverrideRowCategory = { idx, catId, catName ->
                                    viewModel.overrideRowCategory(idx, catId, catName)
                                },
                                onOverrideGroupCategory = { pattern, catId, catName, isExp ->
                                    viewModel.overrideGroupCategory(pattern, catId, catName, isExp)
                                },
                                onRemoveDuplicates = { viewModel.removeAllDuplicatesFromSandbox() },
                                onResetSandboxClick = { showResetDialog = true },
                                onCreateCategoryClick = { isExpense, onCreated ->
                                    inlineCategoryPrompt = isExpense to onCreated
                                },
                                onCreateAccountClick = { prefillName, onCreated ->
                                    inlineAccountPrefill = prefillName to onCreated
                                },
                                onBackClick = { viewModel.setImportStep(2) },
                                onCommitCategorizedClick = { viewModel.commitCategorizedOnly() },
                                onCommitAllClick = { showCommitAllDialog = true }
                            )
                            if (showCommitAllDialog) {
                                ConfirmationDialog(
                                    title = "Move All to Ledger",
                                    message = "Move ${preview.newRowsCount} selected transactions into the ledger? Any remaining unrecognized items will be marked Uncategorized.",
                                    confirmButtonText = "Move All (${preview.newRowsCount})",
                                    onConfirm = {
                                        showCommitAllDialog = false
                                        viewModel.commitAllSelected()
                                    },
                                    onDismiss = { showCommitAllDialog = false }
                                )
                            }
                            if (showResetDialog) {
                                ConfirmationDialog(
                                    title = "Reset Sandbox",
                                    message = "Clear all pending staged transactions from the Sandbox? Already-committed ledger transactions will not be affected.",
                                    confirmButtonText = "Reset Sandbox",
                                    onConfirm = {
                                        showResetDialog = false
                                        viewModel.resetSandbox()
                                    },
                                    onDismiss = { showResetDialog = false }
                                )
                            }
                        }
                    }
                }
            }
            if (uiState.encryptedFileMessage != null) {
                ConfirmationDialog(
                    title = "Password-Protected File",
                    message = uiState.encryptedFileMessage
                        ?: "This file is encrypted. Please unlock it or export an unencrypted PDF, Excel, or CSV file.",
                    confirmButtonText = "Pick Another File",
                    onConfirm = {
                        viewModel.dismissEncryptedFilePrompt()
                        context.securityManager.suppressNextAutoLock()
                        filePickerLauncher.launch(statementsInitialUri)
                    },
                    onDismiss = { viewModel.dismissEncryptedFilePrompt() }
                )
            }
        }
    }

    inlineAccountPrefill?.let { (prefillName, onCreated) ->
        InlineAccountCreationSheet(
            initialName = prefillName,
            onDismiss = { inlineAccountPrefill = null },
            onAccountCreated = { name, type, subType, _ ->
                inlineAccountPrefill = null
                viewModel.createAccountInline(name, type, subType, onCreated)
            }
        )
    }

    inlineCategoryPrompt?.let { (isExpense, onCreated) ->
        var catName by remember { mutableStateOf("") }
        MoneyManagerAlertDialog(
            onDismissRequest = { inlineCategoryPrompt = null },
            title = { Text(if (isExpense) "New Expense Category" else "New Income Category") },
            text = {
                OutlinedTextField(
                    value = catName,
                    onValueChange = { catName = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = catName.trim()
                        if (trimmed.isNotEmpty()) {
                            inlineCategoryPrompt = null
                            viewModel.createCategoryInline(trimmed, isExpense, onCreated)
                        }
                    },
                    enabled = catName.isNotBlank()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { inlineCategoryPrompt = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (uiState.isPasswordPromptVisible) {
        var passwordInput by remember { mutableStateOf("") }
        MoneyManagerAlertDialog(
            onDismissRequest = { viewModel.dismissPasswordPrompt() },
            title = { Text("Unlock Protected PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter the password for ${uiState.selectedFileName.ifBlank { "this PDF" }}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("PDF Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = uiState.passwordError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    uiState.passwordError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (passwordInput.isNotEmpty()) {
                            viewModel.submitPdfPassword(passwordInput)
                        }
                    },
                    enabled = passwordInput.isNotEmpty()
                ) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPasswordPrompt() }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StepProgressHeader(currentStep: Int) {
    val finColors = MaterialTheme.financialColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(
            "1. Target & File",
            "2. Column Mapping",
            "3. Review & Import"
        ).forEachIndexed { index, label ->
            val stepNumber = index + 1
            val isCurrent = currentStep == stepNumber
            val isDone = currentStep > stepNumber

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isDone -> finColors.income
                                isCurrent -> finColors.walletBlue
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isDone) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = "$stepNumber",
                            color = if (isCurrent) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp
                )
            }
        }
    }
}
