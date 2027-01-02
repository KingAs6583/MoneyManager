package com.fidluc.moneymanager.feature.statements

import android.net.Uri
import com.fidluc.moneymanager.core.data.portability.EncryptedStatementFileException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Delegate handling statement file inspection, Excel sheet switching, PDF password
 * re-submission, and dry-run staging orchestration for [StatementImportViewModel].
 */
internal class StatementImportSessionDelegate(
    private val scope: CoroutineScope,
    private val parsingDelegate: StatementParserGateway,
    private val wizardState: MutableStateFlow<WizardState>,
    private val subScreenState: MutableStateFlow<SandboxSubScreenState>,
    private val isLoading: MutableStateFlow<Boolean>,
    private val rawDescriptionMap: ConcurrentHashMap<String, Pair<String, String?>>,
    private val wizardStateProvider: () -> StatementWizardUiState,
    private val auxStateProvider: () -> StatementTriageAuxUiState
) {

    fun onStatementFileSelected(uri: Uri, password: String? = null) {
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        wizardState.update { it.copy(errorMessage = null) }
        scope.launch(Dispatchers.IO) {
            var displayName = "statement"
            try {
                displayName = parsingDelegate.resolveDisplayName(uri)
                val auxSnapshot = auxStateProvider()
                val wizardSnapshot = wizardStateProvider()
                val wizard = wizardState.value
                val result = parsingDelegate.inspectFile(
                    uri = uri,
                    password = password,
                    activeAccounts = auxSnapshot.activeAccounts,
                    selectedTargetAccountId = wizard.selectedTargetAccountId
                        ?: wizardSnapshot.selectedTargetAccountId,
                    isStatementKindOverridden = wizard.isStatementKindOverridden,
                    currentKind = wizard.columnMapping.statementKind
                )
                when (result) {
                    StatementInspectResult.EmptyTable -> {
                        wizardState.update {
                            it.copy(
                                errorMessage = "No readable table rows found. For PDFs, please use a digital (text-based) PDF, Excel, or CSV."
                            )
                        }
                    }

                    is StatementInspectResult.Success -> {
                        wizardState.update {
                            it.copy(
                                selectedFileUri = uri,
                                selectedFileName = result.displayName,
                                detectedFileFormat = result.formatLabel,
                                sampleRows = result.sampleRows,
                                columnMapping = result.effectiveMapping,
                                selectedTargetAccountId = result.autoTargetAccountId,
                                importStep = 2,
                                encryptedFileMessage = null,
                                pdfPassword = password,
                                isPasswordPromptVisible = false,
                                passwordError = null
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: EncryptedStatementFileException) {
                if (displayName.endsWith(".pdf", ignoreCase = true)) {
                    wizardState.update {
                        it.copy(
                            selectedFileUri = uri,
                            selectedFileName = displayName,
                            isPasswordPromptVisible = true,
                            passwordError = if (password != null) "Incorrect password. Please try again." else null
                        )
                    }
                } else {
                    wizardState.update { it.copy(encryptedFileMessage = e.message) }
                }
            } catch (e: Exception) {
                wizardState.update {
                    it.copy(
                        errorMessage = "Failed to inspect statement: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun selectSheet(sheetIndex: Int) {
        val uri = wizardState.value.selectedFileUri ?: return
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        wizardState.update { it.copy(errorMessage = null) }
        scope.launch(Dispatchers.IO) {
            try {
                val (mapping, sampleRows) = parsingDelegate.detectSheet(uri, sheetIndex)
                wizardState.update {
                    val mergedMapping = mapping.copy(
                        statementKind = if (it.isStatementKindOverridden) {
                            it.columnMapping.statementKind
                        } else {
                            mapping.statementKind
                        },
                        flipSigns = it.columnMapping.flipSigns
                    )
                    it.copy(
                        sampleRows = sampleRows,
                        columnMapping = mergedMapping
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                wizardState.update {
                    it.copy(
                        errorMessage = "Failed to switch sheet: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun generateImportPreview(uri: Uri) {
        if (!isLoading.compareAndSet(expect = false, update = true)) return
        wizardState.update { it.copy(errorMessage = null) }
        scope.launch(Dispatchers.IO) {
            try {
                val result = parsingDelegate.parseAndStage(
                    uri = uri,
                    wizard = wizardStateProvider(),
                    aux = auxStateProvider(),
                    pdfPassword = wizardState.value.pdfPassword,
                    rawDescriptionMap = rawDescriptionMap
                )
                when (result) {
                    StatementStageResult.EmptyRows -> {
                        wizardState.update {
                            it.copy(
                                errorMessage = "No transaction rows matched your mapping. Check Header Row or Column selection."
                            )
                        }
                    }

                    is StatementStageResult.Success -> {
                        wizardState.update { state ->
                            state.copy(
                                activeBatchId = result.batchId,
                                importPreview = result.preview,
                                sandboxAccountFilterId = wizardStateProvider().selectedTargetAccountId,
                                preferredSandboxTab = null,
                                sandboxPageLimit = 60,
                                activeTriageStage = TriageStage.CHARGES,
                                importStep = if (result.hasTriageItems) 3 else 4,
                                pdfPassword = null
                            )
                        }
                        subScreenState.update {
                            it.copy(
                                activeSubScreen = SandboxSubScreen.WIZARD,
                                classificationTarget = null,
                                editingRule = null,
                                ruleEditorSessionId = it.ruleEditorSessionId + 1L
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: EncryptedStatementFileException) {
                if (wizardState.value.selectedFileName.endsWith(".pdf", ignoreCase = true)) {
                    wizardState.update {
                        it.copy(
                            isPasswordPromptVisible = true,
                            passwordError = if (it.pdfPassword != null) "Incorrect password. Please try again." else null
                        )
                    }
                } else {
                    wizardState.update { it.copy(encryptedFileMessage = e.message) }
                }
            } catch (e: Exception) {
                wizardState.update {
                    it.copy(errorMessage = "Parsing failed: ${e.localizedMessage ?: "Check format"}")
                }
            } finally {
                isLoading.value = false
            }
        }
    }
}
