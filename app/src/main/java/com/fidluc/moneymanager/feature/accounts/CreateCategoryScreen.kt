package com.fidluc.moneymanager.feature.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.accounts.components.CategorySuggestionsRow
import com.fidluc.moneymanager.feature.accounts.components.DefaultLinkedAssetSection
import com.fidluc.moneymanager.feature.accounts.components.ParentMigrationCard
import com.fidluc.moneymanager.feature.accounts.components.StealthScalingCard
import com.fidluc.moneymanager.feature.accounts.components.getCategorySuggestions
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateCategoryScreen(
    viewModel: AccountCategoryHubViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    parentId: Long? = null,
    categoryId: Long? = null
) {
    val categoriesState by viewModel.categoriesUiState.collectAsStateWithLifecycle()
    val activeAssets by viewModel.activePhysicalAssets.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val finColors = MaterialTheme.financialColors

    val isEditMode = categoryId != null && categoryId > 0L

    var nameError by remember { mutableStateOf<String?>(null) }
    var typeError by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var isExpense by remember { mutableStateOf<Boolean?>(if (parentId != null || isEditMode) null else true) }
    var isSubcategoryMode by remember { mutableStateOf(parentId != null) }
    var activeParentId by remember { mutableStateOf(parentId) }

    var stealthPercentageText by remember { mutableStateOf("100") }
    var showAdvancedPrivacy by remember { mutableStateOf(false) }
    var selectedDefaultAssetId by remember { mutableStateOf<Long?>(null) }
    var parentDirectTxCount by remember { mutableIntStateOf(0) }
    var migrateParentTransactions by remember { mutableStateOf(false) }
    var prefilledCategoryId by remember { mutableStateOf<Long?>(null) }
    var initialEditName by remember { mutableStateOf("") }
    var initialEditParentId by remember { mutableStateOf<Long?>(null) }
    var initialEditStealthText by remember { mutableStateOf("100") }
    var initialEditDefaultAssetId by remember { mutableStateOf<Long?>(null) }
    val initialCreateIsExpense =
        remember(parentId, isEditMode) { if (parentId != null || isEditMode) null else true }
    val initialCreateIsSubcategory = remember(parentId) { parentId != null }
    val initialCreateParentId = remember(parentId) { parentId }

    val allCategoryNodes = remember(
        categoriesState.expenseCategoryNodes,
        categoriesState.incomeCategoryNodes
    ) {
        categoriesState.expenseCategoryNodes + categoriesState.incomeCategoryNodes
    }
    val hasExistingChildren = isEditMode && allCategoryNodes.any {
        it.accountId == categoryId && it.children.isNotEmpty()
    }

    val resolvedActiveParent = remember(allCategoryNodes, activeParentId) {
        val pid = activeParentId ?: return@remember null
        allCategoryNodes.firstOrNull { it.accountId == pid }
    }

    LaunchedEffect(isEditMode, activeParentId, resolvedActiveParent) {
        if (!isEditMode && activeParentId != null) {
            if (resolvedActiveParent != null) {
                isExpense = resolvedActiveParent.type == AccountType.EXPENSE
                typeError = null
            } else {
                isExpense = null
            }
        }
    }

    LaunchedEffect(isEditMode, isSubcategoryMode, activeParentId) {
        val pid = activeParentId
        parentDirectTxCount = if (!isEditMode && isSubcategoryMode && pid != null) {
            viewModel.getDirectTransactionCount(pid)
        } else {
            0
        }
        migrateParentTransactions = false
    }

    // Pre-fill existing category once per categoryId so tree/balance updates don't clobber edits.
    LaunchedEffect(categoryId, categoriesState) {
        if (isEditMode && prefilledCategoryId != categoryId) {
            val found = allCategoryNodes.firstOrNull { it.accountId == categoryId }
                ?: allCategoryNodes.flatMap { it.children }
                    .firstOrNull { it.accountId == categoryId }

            if (found != null) {
                name = found.name
                isExpense = found.type == AccountType.EXPENSE
                typeError = null
                stealthPercentageText =
                    if (found.displayPercentage < 100.0) found.displayPercentage.toInt()
                        .toString() else "100"
                activeParentId = found.parentId
                isSubcategoryMode = found.parentId != null
            }
            val accountEntity = viewModel.getAccountById(categoryId)
            if (accountEntity != null) {
                if (found == null) {
                    name = accountEntity.name
                    activeParentId = accountEntity.parentId
                    isSubcategoryMode = accountEntity.parentId != null
                    stealthPercentageText =
                        if (accountEntity.displayPercentage < 100.0) accountEntity.displayPercentage.toInt()
                            .toString() else "100"
                }
                isExpense = accountEntity.type == AccountType.EXPENSE
                typeError = null
                selectedDefaultAssetId = accountEntity.defaultAssetId
                initialEditName = accountEntity.name
                initialEditParentId = accountEntity.parentId
                initialEditStealthText =
                    if (accountEntity.displayPercentage < 100.0) accountEntity.displayPercentage.toInt()
                        .toString() else "100"
                initialEditDefaultAssetId = accountEntity.defaultAssetId
                prefilledCategoryId = categoryId
            } else {
                snackbarHostState.showSnackbar("Category not found.")
                onNavigateBack()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            if (msg.contains("exists", ignoreCase = true)) {
                nameError = msg
            } else {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    // Eligible parents matching the current category type (excluding self if editing)
    val eligibleParents = remember(isExpense, categoriesState, categoryId) {
        val list = when (isExpense) {
            true -> categoriesState.expenseCategoryNodes
            false -> categoriesState.incomeCategoryNodes
            null -> emptyList()
        }
        if (isEditMode) list.filter { it.accountId != categoryId } else list
    }

    val activeParentNode = remember(activeParentId, allCategoryNodes) {
        allCategoryNodes.firstOrNull { it.accountId == activeParentId }
    }

    val suggestions = remember(isExpense, activeParentNode) {
        val selectedType = isExpense
        if (selectedType != null) {
            getCategorySuggestions(isExpense = selectedType, parentName = activeParentNode?.name)
        } else {
            emptyList()
        }
    }

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val handleDismiss: () -> Unit = {
        val isDirty = if (isEditMode) {
            prefilledCategoryId == categoryId && (
                    name != initialEditName ||
                            activeParentId != initialEditParentId ||
                            stealthPercentageText != initialEditStealthText ||
                            selectedDefaultAssetId != initialEditDefaultAssetId
                    )
        } else {
            val expectedType =
                if (initialCreateParentId != null && activeParentId == initialCreateParentId) {
                    resolvedActiveParent?.let { it.type == AccountType.EXPENSE }
                } else {
                    initialCreateIsExpense
                }
            name.isNotBlank() ||
                    isSubcategoryMode != initialCreateIsSubcategory ||
                    activeParentId != initialCreateParentId ||
                    isExpense != expectedType ||
                    stealthPercentageText != "100" ||
                    selectedDefaultAssetId != null
        }
        if (isDirty) showDiscardConfirmDialog = true else onNavigateBack()
    }
    BackHandler { handleDismiss() }

    if (showDiscardConfirmDialog) {
        ConfirmationDialog(
            title = "Discard Category",
            message = "You have unsaved category details. Discard and go back?",
            confirmButtonText = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardConfirmDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardConfirmDialog = false }
        )
    }

    AppScreenContainer(
        topBar = {
            var showOverflowMenu by remember { mutableStateOf(false) }
            var showArchiveConfirmDialog by remember { mutableStateOf(false) }
            EditorTopBar(
                title = when {
                    isEditMode -> "Edit Category"
                    isSubcategoryMode -> "New Subcategory"
                    else -> "New Parent Category"
                },
                onDismiss = handleDismiss,
                actions = {
                    if (isEditMode) {
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More Options",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TopBarOverflowMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                TopBarOverflowMenuItem(
                                    text = "Archive Category",
                                    icon = Icons.Default.Delete,
                                    isDestructive = true,
                                    onClick = {
                                        showOverflowMenu = false
                                        showArchiveConfirmDialog = true
                                    }
                                )
                            }
                            if (showArchiveConfirmDialog) {
                                ConfirmationDialog(
                                    title = "Archive Category",
                                    message = "Archiving hides this category and its subcategories from active selection while keeping past ledger history intact. Continue?",
                                    confirmButtonText = "Archive",
                                    isDestructive = true,
                                    onConfirm = {
                                        showArchiveConfirmDialog = false
                                        viewModel.archiveCategory(categoryId)
                                        onNavigateBack()
                                    },
                                    onDismiss = { showArchiveConfirmDialog = false }
                                )
                            }
                        }
                    }
                }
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
            Spacer(modifier = Modifier.height(4.dp))

            // 1. Category Name Input
            MoneyManagerTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = null
                },
                label = "Category Name *",
                placeholder = if (isSubcategoryMode) "e.g. Groceries, Fuel" else "e.g. Food, Salary",
                singleLine = true,
                isError = nameError != null,
                supportingText = {
                    nameError?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            // 3. Smart Suggestion Chips
            if (suggestions.isNotEmpty()) {
                CategorySuggestionsRow(
                    suggestions = suggestions,
                    currentName = name,
                    onSelectSuggestion = { suggestion ->
                        name = suggestion
                        nameError = null
                    }
                )
            }

            // 4. Category Type: Expense vs Income (Always visible so subcategory parents match)
            Column {
                Text(
                    text = "CATEGORY TYPE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = isExpense == true,
                        enabled = !isEditMode,
                        onClick = {
                            if (isExpense != true) {
                                isExpense = true
                                typeError = null
                                nameError = null
                                activeParentId = null
                            }
                        },
                        label = {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Expense",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.expense.copy(alpha = 0.15f),
                            selectedLabelColor = finColors.expense
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isExpense == false,
                        enabled = !isEditMode,
                        onClick = {
                            if (isExpense != false) {
                                isExpense = false
                                typeError = null
                                nameError = null
                                activeParentId = null
                            }
                        },
                        label = {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Income",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.income.copy(alpha = 0.15f),
                            selectedLabelColor = finColors.income
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (typeError != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = typeError!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (isEditMode) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Category type cannot be changed after creation to preserve double-entry history.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 5. Hierarchy: Top-level vs Subcategory
            Column {
                Text(
                    text = "CATEGORY LEVEL",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isSubcategoryMode,
                        onClick = {
                            isSubcategoryMode = false
                            activeParentId = null
                        },
                        label = {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Top-level Category",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isSubcategoryMode,
                        enabled = !hasExistingChildren,
                        onClick = {
                            isSubcategoryMode = true
                        },
                        label = {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Subcategory",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (hasExistingChildren) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Categories with subcategories cannot become subcategories.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 6. Parent Category Selector (when in Subcategory Mode)
            if (isSubcategoryMode) {
                Column {
                    Text(
                        text = "PARENT CATEGORY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    if (isExpense == null) {
                        Text(
                            text = "Select a category type (Expense or Income) above to choose a parent category.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (eligibleParents.isEmpty()) {
                        Text(
                            text = if (isExpense == true) {
                                "No top-level expense categories available. Please create a top-level category first."
                            } else {
                                "No top-level income categories available. Please create a top-level category first."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = finColors.expense
                        )
                    } else {
                        SearchableBottomSheetSelector(
                            label = "Parent Category",
                            items = eligibleParents,
                            selectedItem = activeParentNode,
                            onSelect = { parent ->
                                activeParentId = parent.accountId
                                isExpense = (parent.type == AccountType.EXPENSE)
                            },
                            itemLabel = { it.name },
                            itemSecondaryLabel = { parent ->
                                if (parent.children.isNotEmpty()) "${parent.children.size} children" else ""
                            },
                            itemKey = { it.accountId },
                            searchPlaceholder = "Search parent category...",
                            placeholder = "Select Parent Category"
                        )
                    }
                }
            }

            // 7. Collapsible Advanced Privacy (Stealth Scaling - Income only)
            if (isExpense == false) {
                StealthScalingCard(
                    expanded = showAdvancedPrivacy,
                    onToggleExpand = { showAdvancedPrivacy = !showAdvancedPrivacy },
                    stealthPercentageText = stealthPercentageText,
                    onStealthPercentageChange = { stealthPercentageText = it }
                )
            }

            if (isExpense == true && (activeAssets.isNotEmpty() || selectedDefaultAssetId != null)) {
                DefaultLinkedAssetSection(
                    activeAssets = activeAssets,
                    selectedDefaultAssetId = selectedDefaultAssetId,
                    onSelectAsset = { selectedDefaultAssetId = it }
                )
            }

            // Optional migration of existing direct transactions on parent category
            if (!isEditMode && isSubcategoryMode && activeParentId != null && parentDirectTxCount > 0) {
                val parentName = allCategoryNodes
                    .firstOrNull { it.accountId == activeParentId }
                    ?.name ?: "Parent Category"
                ParentMigrationCard(
                    parentDirectTxCount = parentDirectTxCount,
                    parentName = parentName,
                    checked = migrateParentTransactions,
                    onCheckedChange = { migrateParentTransactions = it }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 8. Save / Submit Button
            val isEditPrefillReady = !isEditMode || prefilledCategoryId == categoryId
            val isParentTypeReady =
                isEditMode || activeParentId == null || (resolvedActiveParent != null && isExpense == (resolvedActiveParent.type == AccountType.EXPENSE))
            Button(
                enabled = !isSaving && isEditPrefillReady && isParentTypeReady && isExpense != null,
                onClick = {
                    if (isSaving) return@Button
                    if (name.isBlank()) {
                        nameError = "Category name cannot be blank"
                        return@Button
                    }
                    val selectedIsExpense = isExpense ?: return@Button
                    if (!isEditMode && activeParentId != null) {
                        val parent = resolvedActiveParent
                        if (parent == null || selectedIsExpense != (parent.type == AccountType.EXPENSE)) {
                            typeError = "Subcategory type must match its parent category"
                            return@Button
                        }
                    }
                    if (isSubcategoryMode && activeParentId == null) {
                        nameError = "Please select a parent category"
                        return@Button
                    }

                    val stealthPct = if (selectedIsExpense || stealthPercentageText.isBlank()) {
                        100.0
                    } else {
                        val parsed = FinancialMathUtils.parseDecimalInput(stealthPercentageText)
                        if (parsed == null || !parsed.isFinite() || parsed !in 1.0..100.0) {
                            snackbarScope.launch { snackbarHostState.showSnackbar("Display percentage must be between 1 and 100") }
                            return@Button
                        }
                        parsed
                    }
                    if (isEditMode) {
                        viewModel.updateCategory(
                            categoryId = categoryId,
                            name = name,
                            type = if (selectedIsExpense) AccountType.EXPENSE else AccountType.INCOME,
                            parentId = if (isSubcategoryMode) activeParentId else null,
                            displayPercentage = stealthPct,
                            defaultAssetId = if (selectedIsExpense) selectedDefaultAssetId else null,
                            onSuccess = onNavigateBack
                        )
                    } else {
                        viewModel.createCategory(
                            name = name,
                            type = if (selectedIsExpense) AccountType.EXPENSE else AccountType.INCOME,
                            parentId = if (isSubcategoryMode) activeParentId else null,
                            displayPercentage = stealthPct,
                            defaultAssetId = if (selectedIsExpense) selectedDefaultAssetId else null,
                            migrateParentTransactions = isSubcategoryMode && migrateParentTransactions,
                            onSuccess = onNavigateBack
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Text(
                    text = if (isEditMode) "Save Changes" else if (isSubcategoryMode) "Create Subcategory" else "Create Category",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
