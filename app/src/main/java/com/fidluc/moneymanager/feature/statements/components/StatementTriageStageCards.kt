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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.repository.SystemCategoryProvisioner
import com.fidluc.moneymanager.domain.statements.IncomeTriageKind
import com.fidluc.moneymanager.feature.statements.IncomeStageConfirmInput
import com.fidluc.moneymanager.feature.statements.TriageStageSummary
import com.fidluc.moneymanager.feature.statements.UtilityStageConfirmInput
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.collections.immutable.toImmutableList

private val UTILITY_SUBCATEGORY_PRESETS = listOf(
    "Electricity",
    "Water",
    "Mobile & DTH Recharge",
    "Internet & Broadband",
    "Gas"
)

@Composable
internal fun IncomeTriageCard(
    summary: TriageStageSummary,
    incomeCategories: List<AccountEntity> = emptyList(),
    onConfirm: (
        selections: List<IncomeStageConfirmInput>,
        unselectedRows: List<ParsedStatementRow>,
        saveRule: Boolean
    ) -> Unit,
    onSkipStage: () -> Unit,
    onCreateCategoryClick: (parentNameHint: String?, onCreated: (Long, String) -> Unit) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val privacy = LocalFinancialPrivacyFormatter.current
    val allRows = remember(summary.incomeGroups) { summary.incomeGroups.flatMap { it.rows } }
    val checkedMap = remember(allRows) {
        mutableStateMapOf<Long, Boolean>().apply {
            allRows.forEach { put(it.stagedId, true) }
        }
    }
    var salaryEmployerLabel by remember { mutableStateOf("") }
    val selectedCategoryMap = remember { mutableStateMapOf<IncomeTriageKind, AccountEntity?>() }
    val createdCategoryMap = remember { mutableStateMapOf<IncomeTriageKind, Pair<Long, String>>() }
    var saveRule by remember { mutableStateOf(true) }
    val totalAmount by remember(allRows) {
        derivedStateOf {
            allRows.filter { checkedMap[it.stagedId] != false }.sumOf { it.creditAmount }
        }
    }
    val selectedTotal by remember(allRows) {
        derivedStateOf { allRows.count { checkedMap[it.stagedId] != false } }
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
                        text = "Stage C · Structured Income",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Salary, Dividends, Cashback & Bank/FD Interest",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "+${privacy.formatExact(totalAmount)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = finColors.income
                )
            }

            summary.incomeGroups.forEach { group ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val chosenCat = selectedCategoryMap[group.kind]
                        val createdCat = createdCategoryMap[group.kind]
                        val parentHint = if (group.kind == IncomeTriageKind.SALARY) {
                            SystemCategoryProvisioner.PARENT_SALARY_WAGES
                        } else {
                            SystemCategoryProvisioner.PARENT_PASSIVE_INCOME
                        }
                        val defaultTargetName = when (group.kind) {
                            IncomeTriageKind.SALARY -> salaryEmployerLabel.trim()
                                .ifBlank { "Salary & Wages" }

                            IncomeTriageKind.DIVIDEND -> "Dividend Income"
                            IncomeTriageKind.INTEREST -> "Interest Income"
                            IncomeTriageKind.CASHBACK -> "Rewards & Cashback"
                        }
                        val resolvedHeaderName =
                            chosenCat?.name ?: createdCat?.second ?: defaultTargetName
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${if (group.kind == IncomeTriageKind.SALARY) "Salary" else parentHint} → $resolvedHeaderName",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = finColors.income,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = {
                                    group.rows.forEach {
                                        checkedMap[it.stagedId] = true
                                    }
                                }) {
                                    Text(
                                        "All",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                TextButton(onClick = {
                                    group.rows.forEach {
                                        checkedMap[it.stagedId] = false
                                    }
                                }) {
                                    Text(
                                        "None",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (incomeCategories.isNotEmpty()) {
                            SearchableBottomSheetSelector(
                                label = "Category",
                                items = incomeCategories,
                                selectedItem = chosenCat,
                                onSelect = {
                                    selectedCategoryMap[group.kind] = it
                                    createdCategoryMap.remove(group.kind)
                                    if (group.kind == IncomeTriageKind.SALARY) {
                                        salaryEmployerLabel = ""
                                    }
                                },
                                onClearSelection = {
                                    selectedCategoryMap.remove(group.kind)
                                },
                                itemLabel = { it.name },
                                itemSecondaryLabel = { "Income Category" },
                                itemKey = { it.id },
                                searchPlaceholder = "Search income category...",
                                placeholder = createdCat?.second ?: "Auto: $defaultTargetName"
                            )
                        }
                        if (group.kind == IncomeTriageKind.SALARY && chosenCat == null) {
                            OutlinedTextField(
                                value = salaryEmployerLabel,
                                onValueChange = {
                                    salaryEmployerLabel = it
                                    createdCategoryMap.remove(IncomeTriageKind.SALARY)
                                },
                                label = { Text("Employer sub-category") },
                                placeholder = { Text("Leave blank for Salary & Wages") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        TextButton(
                            onClick = {
                                onCreateCategoryClick(parentHint) { id, name ->
                                    createdCategoryMap[group.kind] = id to name
                                    selectedCategoryMap.remove(group.kind)
                                    if (group.kind == IncomeTriageKind.SALARY) {
                                        salaryEmployerLabel = name
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (group.kind == IncomeTriageKind.SALARY) "Create salary sub-category"
                                else "Create under $parentHint"
                            )
                        }
                        TriageRowChecklist(
                            rows = group.rows,
                            checkedMap = checkedMap,
                            isDebit = false
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { saveRule = !saveRule },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = saveRule, onCheckedChange = { saveRule = it })
                Text(
                    "Remember rules for future salary / dividend / interest",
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
                        val selections = summary.incomeGroups.mapNotNull { group ->
                            val chosen = group.rows.filter { checkedMap[it.stagedId] != false }
                            if (chosen.isEmpty()) return@mapNotNull null
                            val chosenCat = selectedCategoryMap[group.kind]
                            val createdCat = createdCategoryMap[group.kind]
                            val subName = when {
                                chosenCat != null -> chosenCat.name
                                createdCat != null -> createdCat.second
                                group.kind == IncomeTriageKind.SALARY -> salaryEmployerLabel.trim()
                                    .ifBlank { SystemCategoryProvisioner.PARENT_SALARY_WAGES }
                                else -> group.targetCategoryName
                            }
                            val catId = when {
                                chosenCat != null -> chosenCat.id
                                createdCat != null -> createdCat.first
                                group.kind == IncomeTriageKind.SALARY && salaryEmployerLabel.isNotBlank() -> null
                                else -> group.existingCategoryId
                            }
                            IncomeStageConfirmInput(
                                kind = group.kind,
                                rows = chosen.toImmutableList(),
                                subCategoryName = subName,
                                existingCategoryId = catId
                            )
                        }
                        val unselected = allRows.filter { checkedMap[it.stagedId] == false }
                        onConfirm(selections, unselected, saveRule)
                    },
                    enabled = selectedTotal > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Confirm ($selectedTotal)", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun UtilitiesTriageCard(
    summary: TriageStageSummary,
    expenseCategories: List<AccountEntity>,
    onConfirm: (
        selections: List<UtilityStageConfirmInput>,
        unselectedRows: List<ParsedStatementRow>,
        saveRule: Boolean
    ) -> Unit,
    onSkipStage: () -> Unit,
    onCreateCategoryClick: (parentNameHint: String?, onCreated: (Long, String) -> Unit) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val privacy = LocalFinancialPrivacyFormatter.current
    val allRows = remember(summary.utilityGroups) { summary.utilityGroups.flatMap { it.rows } }
    val checkedMap = remember(allRows) {
        mutableStateMapOf<Long, Boolean>().apply {
            allRows.forEach { put(it.stagedId, true) }
        }
    }
    val selectedSubNames = remember(summary.utilityGroups) {
        mutableStateMapOf<String, String>().apply {
            summary.utilityGroups.forEach { put(it.subCategoryName, it.targetCategoryName) }
        }
    }
    var saveRule by remember { mutableStateOf(true) }
    val totalAmount by remember(allRows) {
        derivedStateOf {
            allRows.filter { checkedMap[it.stagedId] != false }.sumOf { it.debitAmount }
        }
    }
    val selectedTotal by remember(allRows) {
        derivedStateOf { allRows.count { checkedMap[it.stagedId] != false } }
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
                        text = "Stage D · Utilities & Bills",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Nested cleanly under '${SystemCategoryProvisioner.PARENT_HOUSING_UTILITIES}'",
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

            summary.utilityGroups.forEach { group ->
                val chosenSub = selectedSubNames[group.subCategoryName] ?: group.subCategoryName
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${SystemCategoryProvisioner.PARENT_HOUSING_UTILITIES} → $chosenSub (${group.rows.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        group.rows.forEach { checkedMap[it.stagedId] = true }
                                    }
                                ) {
                                    Text(
                                        text = "All",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        group.rows.forEach { checkedMap[it.stagedId] = false }
                                    }
                                ) {
                                    Text(
                                        text = "None",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            UTILITY_SUBCATEGORY_PRESETS.forEach { preset ->
                                FilterChip(
                                    selected = chosenSub.equals(preset, ignoreCase = true),
                                    onClick = { selectedSubNames[group.subCategoryName] = preset },
                                    label = { Text(preset, fontSize = 11.sp, maxLines = 1) }
                                )
                            }
                            FilterChip(
                                selected = false,
                                onClick = {
                                    onCreateCategoryClick(SystemCategoryProvisioner.PARENT_HOUSING_UTILITIES) { _, name ->
                                        selectedSubNames[group.subCategoryName] = name
                                    }
                                },
                                label = { Text("+ Custom", fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                        TriageRowChecklist(
                            rows = group.rows,
                            checkedMap = checkedMap,
                            isDebit = true
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { saveRule = !saveRule },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = saveRule, onCheckedChange = { saveRule = it })
                Text(
                    "Remember rules for future utility bills",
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
                        val selections = summary.utilityGroups.mapNotNull { group ->
                            val chosen = group.rows.filter { checkedMap[it.stagedId] != false }
                            if (chosen.isEmpty()) return@mapNotNull null
                            val finalSub =
                                selectedSubNames[group.subCategoryName] ?: group.subCategoryName
                            val existingId = expenseCategories.firstOrNull {
                                it.name.equals(finalSub, ignoreCase = true)
                            }?.id
                            UtilityStageConfirmInput(
                                rows = chosen.toImmutableList(),
                                subCategoryName = finalSub,
                                existingCategoryId = existingId
                            )
                        }
                        val unselected = allRows.filter { checkedMap[it.stagedId] == false }
                        onConfirm(selections, unselected, saveRule)
                    },
                    enabled = selectedTotal > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Confirm Bills ($selectedTotal)",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun TriageRowChecklist(
    rows: List<ParsedStatementRow>,
    checkedMap: MutableMap<Long, Boolean>,
    isDebit: Boolean
) {
    val finColors = MaterialTheme.financialColors
    val privacy = LocalFinancialPrivacyFormatter.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        rows.forEach { row ->
            val checked = checkedMap[row.stagedId] != false
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { checkedMap[row.stagedId] = !checked }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { checkedMap[row.stagedId] = it }
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                ) {
                    Text(
                        text = row.description,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = row.formattedDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val amt = if (isDebit) row.debitAmount else row.creditAmount
                Text(
                    text = "${if (isDebit) "-" else "+"}${privacy.formatExact(amt)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDebit) finColors.rose else finColors.income,
                    maxLines = 1
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        }
    }
}
