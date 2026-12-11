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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.data.portability.OpenDocumentWithInitialUriContract
import com.fidluc.moneymanager.core.security.securityManager
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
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

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = OpenDocumentWithInitialUriContract(
            arrayOf("text/*", "text/csv", "application/csv", "*/*")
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
                title = "Import Bank Statement",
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
                        onAccountSelected = { viewModel.setSelectedTargetAccount(it) },
                        onSelectFileClick = {
                            context.securityManager.suppressNextAutoLock()
                            filePickerLauncher.launch(statementsInitialUri)
                        }
                    )

                    2 -> StatementColumnMappingStep(
                        expenseCategories = uiState.expenseCategories,
                        selectedCategoryId = uiState.selectedFallbackCategoryId,
                        columnMapping = uiState.columnMapping,
                        onCategorySelected = { viewModel.setSelectedFallbackCategory(it) },
                        onMappingUpdated = { viewModel.updateColumnMapping(it) },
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
                            var showCommitConfirmDialog by remember { mutableStateOf(false) }
                            StatementPreviewCommitStep(
                                preview = preview,
                                expenseCategories = uiState.expenseCategories,
                                incomeCategories = uiState.incomeCategories,
                                onToggleRowIncluded = { viewModel.toggleRowIncluded(it) },
                                onOverrideRowCategory = { idx, catId, catName ->
                                    viewModel.overrideRowCategory(idx, catId, catName)
                                },
                                onBackClick = { viewModel.setImportStep(2) },
                                onCommitClick = { showCommitConfirmDialog = true }
                            )
                            if (showCommitConfirmDialog) {
                                ConfirmationDialog(
                                    title = "Commit Statement Import",
                                    message = "Import ${preview.newRowsCount} transactions into the ledger? Duplicate rows have already been filtered.",
                                    confirmButtonText = "Import ${preview.newRowsCount}",
                                    onConfirm = {
                                        showCommitConfirmDialog = false
                                        viewModel.commitImportedTransactions()
                                    },
                                    onDismiss = { showCommitConfirmDialog = false }
                                )
                            }
                        }
                    }
                }
            }
        }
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
