package com.fidluc.moneymanager.feature.statements

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.data.repository.SystemCategoryProvisioner
import com.fidluc.moneymanager.domain.statements.IncomeTriageKind
import com.fidluc.moneymanager.domain.statements.StatementTriageClassifier
import java.util.Locale

enum class TriageStage(val label: String) {
    CHARGES("Charges"),
    EMIS("EMIs"),
    INCOME("Income"),
    UTILITIES("Utilities")
}

@Immutable
data class IncomeTriageGroup(
    val kind: IncomeTriageKind,
    val rows: List<ParsedStatementRow>,
    val existingCategoryId: Long?,
    val targetCategoryName: String
)

@Immutable
data class UtilityTriageGroup(
    val subCategoryName: String,
    val rows: List<ParsedStatementRow>,
    val existingCategoryId: Long?,
    val targetCategoryName: String
)

@Immutable
data class TriageStageSummary(
    val chargeRows: List<ParsedStatementRow> = emptyList(),
    val suggestedChargeCategoryId: Long? = null,
    val suggestedChargeCategoryName: String = "Bank Charges",
    val emiRows: List<ParsedStatementRow> = emptyList(),
    val suggestedLoanSummary: DebtLoanSummaryTuple? = null,
    val incomeGroups: List<IncomeTriageGroup> = emptyList(),
    val utilityGroups: List<UtilityTriageGroup> = emptyList(),
    val availableStages: List<TriageStage> = emptyList(),
    val totalPendingCount: Int = 0
)

/**
 * Stateless helper handling Guided Triage bucket grouping and confirmations for [StatementImportViewModel].
 */
internal class StatementTriageDelegate(
    private val sandboxRepository: StatementSandboxRepository
) {

    fun buildSummary(
        validRows: List<ParsedStatementRow>,
        targetAccountName: String,
        expenseCategories: List<AccountEntity>,
        incomeCategories: List<AccountEntity>,
        formalLoanSummaries: List<DebtLoanSummaryTuple>,
        isCreditCardStatement: Boolean = false
    ): TriageStageSummary {
        if (validRows.isEmpty()) return TriageStageSummary()

        val chargeRows = ArrayList<ParsedStatementRow>()
        val emiRows = ArrayList<ParsedStatementRow>()
        val incomeByKind = LinkedHashMap<IncomeTriageKind, ArrayList<ParsedStatementRow>>()
        val utilityBySub = LinkedHashMap<String, ArrayList<ParsedStatementRow>>()

        for (row in validRows) {
            when (row.triageBucket) {
                StagedTriageBucket.BANK_CHARGES -> chargeRows.add(row)
                StagedTriageBucket.EMI_LOAN -> emiRows.add(row)
                StagedTriageBucket.INCOME -> {
                    val sub = StatementTriageClassifier.classifyRow(
                        description = row.description,
                        debitAmount = row.debitAmount,
                        creditAmount = row.creditAmount,
                        isCreditCard = isCreditCardStatement
                    ).incomeKind ?: IncomeTriageKind.CASHBACK
                    incomeByKind.getOrPut(sub) { ArrayList() }.add(row)
                }

                StagedTriageBucket.UTILITIES -> {
                    val sub = StatementTriageClassifier.detectUtilitySubCategory(
                        row.description.lowercase(Locale.ROOT)
                    ) ?: "Utilities"
                    utilityBySub.getOrPut(sub) { ArrayList() }.add(row)
                }

                StagedTriageBucket.SANDBOX_GENERAL -> Unit
            }
        }

        val cleanBankName = targetAccountName.trim().ifBlank { "Bank" }
        val expectedChargeChild = if (cleanBankName.endsWith("Charges", ignoreCase = true)) {
            cleanBankName
        } else {
            "$cleanBankName Charges"
        }
        val existingChargeCat = expenseCategories.firstOrNull {
            it.name.equals(expectedChargeChild, ignoreCase = true)
        }

        val activeFormalLoans = formalLoanSummaries.filter {
            it.debtType == DebtType.FORMAL_LOAN && it.status == DebtStatus.ACTIVE
        }
        val preMatchedLoanId = emiRows.firstNotNullOfOrNull { it.suggestedCategoryId }
        val suggestedLoan = activeFormalLoans.firstOrNull { it.accountId == preMatchedLoanId }
            ?: activeFormalLoans.firstOrNull()

        val incomeGroups = incomeByKind.map { (kind, rows) ->
            val targetName = kind.defaultCategoryName
            val existing =
                incomeCategories.firstOrNull { it.name.equals(targetName, ignoreCase = true) }
            IncomeTriageGroup(
                kind = kind,
                rows = rows,
                existingCategoryId = existing?.id,
                targetCategoryName = existing?.name ?: targetName
            )
        }

        val utilityGroups = utilityBySub.map { (subName, rows) ->
            val existing =
                expenseCategories.firstOrNull { it.name.equals(subName, ignoreCase = true) }
            UtilityTriageGroup(
                subCategoryName = subName,
                rows = rows,
                existingCategoryId = existing?.id,
                targetCategoryName = existing?.name ?: subName
            )
        }

        val available = buildList {
            if (chargeRows.isNotEmpty()) add(TriageStage.CHARGES)
            if (emiRows.isNotEmpty()) add(TriageStage.EMIS)
            if (incomeGroups.isNotEmpty()) add(TriageStage.INCOME)
            if (utilityGroups.isNotEmpty()) add(TriageStage.UTILITIES)
        }

        val totalCount = chargeRows.size + emiRows.size +
                incomeGroups.sumOf { it.rows.size } + utilityGroups.sumOf { it.rows.size }

        return TriageStageSummary(
            chargeRows = chargeRows,
            suggestedChargeCategoryId = existingChargeCat?.id,
            suggestedChargeCategoryName = existingChargeCat?.name ?: expectedChargeChild,
            emiRows = emiRows,
            suggestedLoanSummary = suggestedLoan,
            incomeGroups = incomeGroups,
            utilityGroups = utilityGroups,
            availableStages = available,
            totalPendingCount = totalCount
        )
    }

    suspend fun confirmCharges(
        rows: List<ParsedStatementRow>,
        targetAccountName: String,
        customCategoryId: Long?,
        customCategoryName: String,
        saveRule: Boolean
    ): Pair<Long, String> {
        val ids = rows.map { it.stagedId }.filter { it > 0L }
        val patterns = rows.map { StatementCategoryMatcher.extractMerchantPattern(it.description) }
        return sandboxRepository.confirmBankChargesStage(
            stagedIds = ids,
            targetAccountName = targetAccountName,
            customCategoryId = customCategoryId,
            customCategoryName = customCategoryName,
            saveRule = saveRule,
            keywordPatterns = patterns
        )
    }

    suspend fun confirmEmis(
        rows: List<ParsedStatementRow>,
        loanAccountId: Long,
        loanAccountName: String,
        splitLoanPrincipal: Boolean,
        saveRule: Boolean
    ) {
        val ids = rows.map { it.stagedId }.filter { it > 0L }
        val patterns = rows.map { StatementCategoryMatcher.extractMerchantPattern(it.description) }
        sandboxRepository.confirmEmiStage(
            stagedIds = ids,
            loanAccountId = loanAccountId,
            loanAccountName = loanAccountName,
            splitLoanPrincipal = splitLoanPrincipal,
            saveRule = saveRule,
            keywordPatterns = patterns
        )
    }

    suspend fun confirmIncomeGroups(
        selections: List<IncomeStageConfirmInput>,
        saveRule: Boolean
    ): Int {
        val repoInputs = selections.map { sel ->
            val parentName = if (sel.kind == IncomeTriageKind.SALARY) {
                SystemCategoryProvisioner.PARENT_SALARY_WAGES
            } else {
                SystemCategoryProvisioner.PARENT_PASSIVE_INCOME
            }
            StatementSandboxRepository.CategoryProvisionSelection(
                stagedIds = sel.rows.map { it.stagedId }.filter { it > 0L },
                parentName = parentName,
                subCategoryName = sel.subCategoryName,
                existingCategoryId = sel.existingCategoryId,
                existingCategoryName = sel.subCategoryName,
                isExpense = false,
                keywordPatterns = sel.rows.map {
                    StatementCategoryMatcher.extractMerchantPattern(it.description)
                }
            )
        }
        return sandboxRepository.confirmProvisionedGroups(repoInputs, saveRule)
    }

    suspend fun confirmUtilityGroups(
        selections: List<UtilityStageConfirmInput>,
        saveRule: Boolean
    ): Int {
        val repoInputs = selections.map { sel ->
            StatementSandboxRepository.CategoryProvisionSelection(
                stagedIds = sel.rows.map { it.stagedId }.filter { it > 0L },
                parentName = SystemCategoryProvisioner.PARENT_HOUSING_UTILITIES,
                subCategoryName = sel.subCategoryName,
                existingCategoryId = sel.existingCategoryId,
                existingCategoryName = sel.subCategoryName,
                isExpense = true,
                keywordPatterns = sel.rows.map {
                    StatementCategoryMatcher.extractMerchantPattern(it.description)
                }
            )
        }
        return sandboxRepository.confirmProvisionedGroups(repoInputs, saveRule)
    }
}
