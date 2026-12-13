package com.fidluc.moneymanager.feature.statements

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.data.database.entity.AccountEntity

/**
 * UI State for the Bank Statement Ingestion & Reconciliation Wizard.
 * Features 3 progressive steps:
 * 1. File & Target Account Selection
 * 2. Header Column Mapping & Date Format
 * 3. Dry-run Reconciliation Preview & Batch Commit
 */
@Immutable
data class StatementImportUiState(
    val importStep: Int = 1,
    val selectedTargetAccountId: Long? = null,
    val selectedFallbackCategoryId: Long? = null,
    val selectedFallbackIncomeCategoryId: Long? = null,
    val columnMapping: StatementColumnMapping = StatementColumnMapping(),
    val sampleRows: List<List<String>> = emptyList(),
    val importPreview: StatementImportPreview? = null,
    val activeAccounts: List<AccountEntity> = emptyList(),
    val expenseCategories: List<AccountEntity> = emptyList(),
    val incomeCategories: List<AccountEntity> = emptyList(),
    val assetAccounts: List<AccountEntity> = emptyList(),
    val liabilityAccounts: List<AccountEntity> = emptyList(),
    val currencySymbol: String = "₹",
    val isLoading: Boolean = false,
    val userMessage: String? = null,
    val lastImportedCount: Int? = null,
    val encryptedFileMessage: String? = null,
    val activeBatchId: Long? = null,
    val selectedFileName: String = "",
    val detectedFileFormat: String = "",
    val pendingSandboxCount: Int = 0,
    val showUncategorizedOnly: Boolean = false,
    val isAllSandboxMode: Boolean = false,
    val isStatementKindOverridden: Boolean = false,
    val useRawDescriptions: Boolean = false,
    val isPasswordPromptVisible: Boolean = false,
    val passwordError: String? = null,
    val errorMessage: String? = null
) {
    val detectedStatementKind: StatementKind get() = columnMapping.statementKind
}
