package com.fidluc.moneymanager.feature.statements

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.dao.SandboxCategoryBreakdownTuple
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.domain.statements.IncomeTriageKind

@Immutable
data class IncomeStageConfirmInput(
    val kind: IncomeTriageKind,
    val rows: List<ParsedStatementRow>,
    val subCategoryName: String,
    val existingCategoryId: Long?
)

@Immutable
data class UtilityStageConfirmInput(
    val rows: List<ParsedStatementRow>,
    val subCategoryName: String,
    val existingCategoryId: Long?
)

enum class SandboxSubScreen {
    WIZARD,
    RULES_MANAGER,
    CLASSIFY_ITEM
}

enum class SandboxTab(val label: String) {
    READY_PREVIEW("Ready Preview"),
    UNCATEGORIZED("Uncategorized")
}

@Immutable
data class SandboxClassificationTarget(
    val title: String,
    val subtitle: String,
    val stagedIds: List<Long>,
    val isExpense: Boolean,
    val suggestedKeyword: String,
    val accountName: String = "",
    val currentCategoryId: Long? = null,
    val currentCategoryName: String = "",
    val currentLinkedAssetId: Long? = null,
    val currentCustomTitle: String = "",
    val currentIncludeRawInNotes: Boolean = true,
    val currentSplitLoanPrincipal: Boolean = false,
    val amount: Double = 0.0,
    val timestamp: Long = System.currentTimeMillis()
)

@Immutable
data class SandboxDescriptionGroup(
    val patternKey: String,
    val displayTitle: String,
    val rowCount: Int,
    val dupCount: Int = 0,
    val totalDebit: Double,
    val totalCredit: Double,
    val isMajorityExpense: Boolean,
    val stagedIds: List<Long>,
    val rows: List<StagedSandboxRowTuple>
)

enum class SandboxRowFilter(val label: String) {
    ALL("All"),
    UNCATEGORIZED("Uncategorized"),
    INFLOW("Inflow"),
    OUTFLOW("Outflow"),
    DUPLICATES("Dups"),
    CLASSIFIED("Ready")
}

/**
 * UI State for the Bank Statement Ingestion & Reconciliation Wizard.
 * Features 4 progressive steps:
 * 1. File & Target Account Selection (auto Bank/Credit Card detection)
 * 2. Header Column Mapping & Date Format
 * 3. Guided Triage (Charges, EMIs & Loans, Salary/Dividend/Interest Income, Utilities & Bills)
 * 4. Final Sandbox Review & Atomic Batch Commit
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
    val capitalAssets: List<AssetHoldingEntity> = emptyList(),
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
    val searchQuery: String = "",
    val activeFilter: SandboxRowFilter = SandboxRowFilter.ALL,
    val advancedOptionsEnabled: Boolean = false,
    val isMultiSelectMode: Boolean = false,
    val selectedStagedIds: Set<Long> = emptySet(),
    val statementClosingBalanceInput: String = "",
    val targetAccountBalance: Double = 0.0,
    val isAllSandboxMode: Boolean = false,
    val isStatementKindOverridden: Boolean = false,
    val useRawDescriptions: Boolean = false,
    val isPasswordPromptVisible: Boolean = false,
    val passwordError: String? = null,
    val errorMessage: String? = null,
    val activeTriageStage: TriageStage = TriageStage.CHARGES,
    val triageSummary: TriageStageSummary = TriageStageSummary(),
    val formalLoanSummaries: List<DebtLoanSummaryTuple> = emptyList(),
    val merchantRules: List<MerchantRuleEntity> = emptyList(),
    val activeSubScreen: SandboxSubScreen = SandboxSubScreen.WIZARD,
    val activeSandboxTab: SandboxTab = SandboxTab.UNCATEGORIZED,
    val sandboxAccountFilterId: Long? = null,
    val sandboxAccountSummaries: List<SandboxAccountSummaryTuple> = emptyList(),
    val pagedSandboxRows: List<StagedSandboxRowTuple> = emptyList(),
    val sandboxPageLimit: Int = 60,
    val hasMoreSandboxRows: Boolean = false,
    val ledgerTitleMode: StatementSandboxRepository.LedgerTitleMode = StatementSandboxRepository.LedgerTitleMode.CLEAN_CATEGORY_MERCHANT,
    val includeRawInNotesForClassified: Boolean = true,
    val includeRawInNotesForUncategorized: Boolean = true,
    val classificationTarget: SandboxClassificationTarget? = null,
    val readyCategoryBreakdown: List<SandboxCategoryBreakdownTuple> = emptyList(),
    val readyCategoryFilterId: Long? = null,
    val groupByCleanDescription: Boolean = false,
    val uncategorizedGroups: List<SandboxDescriptionGroup> = emptyList()
) {
    val detectedStatementKind: StatementKind get() = columnMapping.statementKind
}
