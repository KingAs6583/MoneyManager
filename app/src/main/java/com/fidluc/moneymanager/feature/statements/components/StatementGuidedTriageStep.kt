package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.repository.SystemCategoryProvisioner
import com.fidluc.moneymanager.feature.statements.IncomeStageConfirmInput
import com.fidluc.moneymanager.feature.statements.TriageStage
import com.fidluc.moneymanager.feature.statements.TriageStageSummary
import com.fidluc.moneymanager.feature.statements.UtilityStageConfirmInput
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Step 3: Non-blocking Guided Triage Wizard resolving structured Bank Charges, EMIs,
 * Income (Salary/Dividends/Interest), and Utility Bills before entering the Final Sandbox.
 */
@Composable
fun StatementGuidedTriageStep(
    summary: TriageStageSummary,
    activeStage: TriageStage,
    targetAccountName: String,
    expenseCategories: List<AccountEntity>,
    incomeCategories: List<AccountEntity>,
    formalLoanSummaries: List<DebtLoanSummaryTuple>,
    loanAccounts: List<AccountEntity>,
    onSelectStage: (TriageStage) -> Unit,
    onConfirmCharges: (
        selectedRows: List<ParsedStatementRow>,
        unselectedRows: List<ParsedStatementRow>,
        customCategoryId: Long?,
        customCategoryName: String,
        saveRule: Boolean
    ) -> Unit,
    onConfirmEmis: (
        selectedRows: List<ParsedStatementRow>,
        unselectedRows: List<ParsedStatementRow>,
        loanAccountId: Long,
        loanAccountName: String,
        splitLoanPrincipal: Boolean,
        saveRule: Boolean
    ) -> Unit,
    onConfirmIncome: (
        selections: List<IncomeStageConfirmInput>,
        unselectedRows: List<ParsedStatementRow>,
        saveRule: Boolean
    ) -> Unit,
    onConfirmUtilities: (
        selections: List<UtilityStageConfirmInput>,
        unselectedRows: List<ParsedStatementRow>,
        saveRule: Boolean
    ) -> Unit,
    onSkipStageToSandbox: (TriageStage) -> Unit,
    onSkipAllToSandbox: () -> Unit,
    onBackToMapping: () -> Unit,
    onCreateCategoryClick: (isExpense: Boolean, parentNameHint: String?, onCreated: (Long, String) -> Unit) -> Unit,
    onCreateLoanAccountClick: (prefillName: String, onCreated: (Long, String) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Guided Triage",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Sort structured bank items in seconds, or skip straight to Sandbox.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onSkipAllToSandbox) {
                Text("Skip to Sandbox →", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }

        if (summary.availableStages.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                summary.availableStages.forEach { stage ->
                    val count = when (stage) {
                        TriageStage.CHARGES -> summary.chargeRows.size
                        TriageStage.EMIS -> summary.emiRows.size
                        TriageStage.INCOME -> summary.incomeGroups.sumOf { it.rows.size }
                        TriageStage.UTILITIES -> summary.utilityGroups.sumOf { it.rows.size }
                    }
                    FilterChip(
                        selected = activeStage == stage,
                        onClick = { onSelectStage(stage) },
                        label = {
                            Text(
                                text = "${stage.label} ($count)",
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }

        when {
            summary.availableStages.isEmpty() -> {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "All Guided Stages Cleared",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Proceed to the Final Sandbox to review remaining P2P transfers, general expenses, and duplicates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onSkipAllToSandbox,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Final Sandbox")
                        }
                    }
                }
            }

            activeStage == TriageStage.CHARGES -> BankChargesTriageCard(
                rows = summary.chargeRows,
                targetAccountName = targetAccountName,
                suggestedCategoryId = summary.suggestedChargeCategoryId,
                suggestedCategoryName = summary.suggestedChargeCategoryName,
                expenseCategories = expenseCategories,
                onConfirm = onConfirmCharges,
                onSkipStage = { onSkipStageToSandbox(TriageStage.CHARGES) }
            )

            activeStage == TriageStage.EMIS -> EmiLoansTriageCard(
                rows = summary.emiRows,
                suggestedLoan = summary.suggestedLoanSummary,
                formalLoanSummaries = formalLoanSummaries,
                loanAccounts = loanAccounts,
                onConfirm = onConfirmEmis,
                onSkipStage = { onSkipStageToSandbox(TriageStage.EMIS) },
                onCreateLoanAccountClick = onCreateLoanAccountClick
            )

            activeStage == TriageStage.INCOME -> IncomeTriageCard(
                summary = summary,
                incomeCategories = incomeCategories,
                onConfirm = onConfirmIncome,
                onSkipStage = { onSkipStageToSandbox(TriageStage.INCOME) },
                onCreateCategoryClick = { parentHint, onCreated ->
                    onCreateCategoryClick(false, parentHint, onCreated)
                }
            )

            activeStage == TriageStage.UTILITIES -> UtilitiesTriageCard(
                summary = summary,
                expenseCategories = expenseCategories,
                onConfirm = onConfirmUtilities,
                onSkipStage = { onSkipStageToSandbox(TriageStage.UTILITIES) },
                onCreateCategoryClick = { parentHint, onCreated ->
                    onCreateCategoryClick(true, parentHint, onCreated)
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onBackToMapping) {
                Text("Back", maxLines = 1)
            }
        }
    }
}

@Composable
private fun BankChargesTriageCard(
    rows: List<ParsedStatementRow>,
    targetAccountName: String,
    suggestedCategoryId: Long?,
    suggestedCategoryName: String,
    expenseCategories: List<AccountEntity>,
    onConfirm: (
        selectedRows: List<ParsedStatementRow>,
        unselectedRows: List<ParsedStatementRow>,
        customCategoryId: Long?,
        customCategoryName: String,
        saveRule: Boolean
    ) -> Unit,
    onSkipStage: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val privacy = LocalFinancialPrivacyFormatter.current
    val checkedMap = remember(rows) {
        mutableStateMapOf<Long, Boolean>().apply {
            rows.forEach { put(it.stagedId, true) }
        }
    }
    var customSelectedCategory by remember(suggestedCategoryId) {
        mutableStateOf(
            suggestedCategoryId?.let { id -> expenseCategories.firstOrNull { it.id == id } }
        )
    }
    var saveRule by remember { mutableStateOf(true) }

    val selectedRows by remember(rows) {
        derivedStateOf { rows.filter { checkedMap[it.stagedId] != false } }
    }
    val unselectedRows by remember(rows) {
        derivedStateOf { rows.filter { checkedMap[it.stagedId] == false } }
    }
    val totalAmount by remember(rows) {
        derivedStateOf { selectedRows.sumOf { it.debitAmount } }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Stage A · Bank & Card Charges",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "SMS fees, AMC, card fees, debit interest & surcharges",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "-${privacy.formatExact(totalAmount)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = finColors.rose
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Target Category",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val selectedCategory = customSelectedCategory
                    Text(
                        text = if (selectedCategory != null) {
                            selectedCategory.name
                        } else {
                            "${SystemCategoryProvisioner.PARENT_BANK_CARD_CHARGES} → $suggestedCategoryName (Auto-created under ${targetAccountName})"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    SearchableBottomSheetSelector(
                        label = "Category",
                        items = expenseCategories,
                        selectedItem = customSelectedCategory,
                        onSelect = { customSelectedCategory = it },
                        itemLabel = { it.name },
                        itemSecondaryLabel = { "Expense Category" },
                        itemKey = { it.id },
                        searchPlaceholder = "Search expense category...",
                        placeholder = "Auto: $suggestedCategoryName"
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rows (${rows.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { rows.forEach { checkedMap[it.stagedId] = true } }) {
                        Text(
                            "All",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(onClick = { rows.forEach { checkedMap[it.stagedId] = false } }) {
                        Text(
                            "None",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            TriageRowChecklist(rows = rows, checkedMap = checkedMap, isDebit = true)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { saveRule = !saveRule },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = saveRule, onCheckedChange = { saveRule = it })
                Text(
                    text = "Remember matching patterns for future imports",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onSkipStage) {
                    Text("Send to Sandbox", maxLines = 1)
                }
                Button(
                    onClick = {
                        onConfirm(
                            selectedRows,
                            unselectedRows,
                            customSelectedCategory?.id,
                            customSelectedCategory?.name ?: suggestedCategoryName,
                            saveRule
                        )
                    },
                    enabled = selectedRows.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Confirm (${selectedRows.size})",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private data class ActiveLoanOption(
    val accountId: Long,
    val name: String,
    val interestRate: Double,
    val currentBalance: Double
)

@Composable
private fun EmiLoansTriageCard(
    rows: List<ParsedStatementRow>,
    suggestedLoan: DebtLoanSummaryTuple?,
    formalLoanSummaries: List<DebtLoanSummaryTuple>,
    loanAccounts: List<AccountEntity>,
    onConfirm: (
        selectedRows: List<ParsedStatementRow>,
        unselectedRows: List<ParsedStatementRow>,
        loanAccountId: Long,
        loanAccountName: String,
        splitLoanPrincipal: Boolean,
        saveRule: Boolean
    ) -> Unit,
    onSkipStage: () -> Unit,
    onCreateLoanAccountClick: (prefillName: String, onCreated: (Long, String) -> Unit) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val privacy = LocalFinancialPrivacyFormatter.current
    val activeLoans = remember(formalLoanSummaries, loanAccounts) {
        val summaryIds = formalLoanSummaries
            .filter { it.debtType == DebtType.FORMAL_LOAN && it.status == DebtStatus.ACTIVE }
            .map { it.accountId }
            .toSet()
        val extraLoanAccs =
            loanAccounts.filter { it.subType == AccountSubType.LOAN && it.id !in summaryIds }
        val base =
            formalLoanSummaries.filter { it.debtType == DebtType.FORMAL_LOAN && it.status == DebtStatus.ACTIVE }
        base.map {
            ActiveLoanOption(
                accountId = it.accountId,
                name = it.counterpartyName,
                interestRate = it.interestRate,
                currentBalance = it.currentBalance
            )
        } + extraLoanAccs.map {
            ActiveLoanOption(
                accountId = it.id,
                name = it.name,
                interestRate = 0.0,
                currentBalance = 0.0
            )
        }
    }

    var selectedLoanAccountId by remember(suggestedLoan, activeLoans) {
        mutableStateOf(suggestedLoan?.accountId ?: activeLoans.firstOrNull()?.accountId)
    }
    var splitLoanPrincipal by remember(suggestedLoan) {
        mutableStateOf((suggestedLoan?.interestRate ?: 0.0) > 0.0)
    }
    var saveRule by remember { mutableStateOf(true) }

    val checkedMap = remember(rows) {
        mutableStateMapOf<Long, Boolean>().apply {
            rows.forEach { put(it.stagedId, true) }
        }
    }
    val selectedRows by remember(rows) {
        derivedStateOf { rows.filter { checkedMap[it.stagedId] != false } }
    }
    val unselectedRows by remember(rows) {
        derivedStateOf { rows.filter { checkedMap[it.stagedId] == false } }
    }
    val totalAmount by remember(rows) {
        derivedStateOf { selectedRows.sumOf { it.debitAmount } }
    }
    val chosenLoanInfo = activeLoans.firstOrNull { it.accountId == selectedLoanAccountId }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Stage B · EMIs & Loans",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Matched against your active Loan accounts & EMI amounts",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "-${privacy.formatExact(totalAmount)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = finColors.rose
                )
            }

            if (activeLoans.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No Loan Liability account exists yet.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(
                            onClick = {
                                val hint = rows.firstOrNull()?.description?.take(20) ?: "Bank Loan"
                                onCreateLoanAccountClick(hint) { newId, _ ->
                                    selectedLoanAccountId = newId
                                }
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Create Loan Account")
                        }
                    }
                }
            } else {
                val loanItems = remember(loanAccounts, activeLoans) {
                    activeLoans.map { option ->
                        val acc = loanAccounts.firstOrNull { it.id == option.accountId }
                        acc ?: AccountEntity(
                            id = option.accountId,
                            name = option.name,
                            type = AccountType.LIABILITY,
                            subType = AccountSubType.LOAN
                        )
                    }
                }
                val selectedItem = loanItems.firstOrNull { it.id == selectedLoanAccountId }
                SearchableBottomSheetSelector(
                    label = "Target Loan Liability",
                    items = loanItems,
                    selectedItem = selectedItem,
                    onSelect = { acc ->
                        selectedLoanAccountId = acc.id
                        val matchedMeta = activeLoans.firstOrNull { it.accountId == acc.id }
                        splitLoanPrincipal = (matchedMeta?.interestRate ?: 0.0) > 0.0
                    },
                    itemLabel = { it.name },
                    itemSecondaryLabel = { acc ->
                        val bal =
                            activeLoans.firstOrNull { it.accountId == acc.id }?.currentBalance
                                ?: 0.0
                        if (bal > 0.0) "Outstanding: ${privacy.formatExact(bal)}" else "Loan Liability"
                    },
                    itemKey = { it.id },
                    searchPlaceholder = "Search loan account...",
                    placeholder = "Select Loan Account"
                )

                val interestRate = chosenLoanInfo?.interestRate ?: 0.0
                if (interestRate > 0.0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-split Principal & Interest (${interestRate}%)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Splits monthly interest into 'Loan Interest & Finance Charges' using amortization.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = splitLoanPrincipal,
                            onCheckedChange = { splitLoanPrincipal = it }
                        )
                    }
                } else if (chosenLoanInfo != null) {
                    Text(
                        text = "0% interest configured — EMI will post as 100% principal. Update the loan terms if it carries interest.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rows (${rows.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { rows.forEach { checkedMap[it.stagedId] = true } }) {
                        Text(
                            "All",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(onClick = { rows.forEach { checkedMap[it.stagedId] = false } }) {
                        Text(
                            "None",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            TriageRowChecklist(rows = rows, checkedMap = checkedMap, isDebit = true)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { saveRule = !saveRule },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = saveRule, onCheckedChange = { saveRule = it })
                Text(
                    "Remember loan rule for future EMIs",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onSkipStage) {
                    Text("Send to Sandbox", maxLines = 1)
                }
                Button(
                    onClick = {
                        val id = selectedLoanAccountId ?: return@Button
                        val name = chosenLoanInfo?.name ?: "Loan"
                        onConfirm(
                            selectedRows,
                            unselectedRows,
                            id,
                            name,
                            splitLoanPrincipal,
                            saveRule
                        )
                    },
                    enabled = selectedRows.isNotEmpty() && selectedLoanAccountId != null,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Link Loan (${selectedRows.size})",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
