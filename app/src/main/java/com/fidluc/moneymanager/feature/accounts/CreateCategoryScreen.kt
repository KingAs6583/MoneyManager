package com.fidluc.moneymanager.feature.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.data.database.model.AccountType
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

    val allCategoryNodes =
        categoriesState.expenseCategoryNodes + categoriesState.incomeCategoryNodes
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
                prefilledCategoryId = categoryId
            } else {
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
                onDismiss = onNavigateBack,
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
                Column {
                    Text(
                        text = "SUGGESTIONS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val suggestionScrollState = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(suggestionScrollState),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestions.forEach { suggestion ->
                            val isSelected = name.equals(suggestion, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    name = suggestion
                                    nameError = null
                                },
                                label = { Text(suggestion, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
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
                Card(
                    onClick = { showAdvancedPrivacy = !showAdvancedPrivacy },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Advanced Privacy (Stealth Scaling)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    InfoIconButton(
                                        topic = HelpTopic.STEALTH_SCALING,
                                        compact = true
                                    )
                                }
                                Text(
                                    text = "Current scaling: ${stealthPercentageText.ifBlank { "100" }}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (showAdvancedPrivacy) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AnimatedVisibility(visible = showAdvancedPrivacy) {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                Text(
                                    text = "Scales displayed totals in public privacy mode (e.g., 70% obscures true income when viewing balances around others).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 18.sp
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                MoneyManagerTextField(
                                    value = stealthPercentageText,
                                    onValueChange = { stealthPercentageText = it },
                                    label = "Stealth Display Percentage (1-100%)",
                                    placeholder = "100",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            if (isExpense == true && (activeAssets.isNotEmpty() || selectedDefaultAssetId != null)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "DEFAULT LINKED ASSET (OPTIONAL)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = if (selectedDefaultAssetId != null && activeAssets.none { it.id == selectedDefaultAssetId }) {
                            "Previously linked asset is archived. Tap None to clear or select an active asset below."
                        } else {
                            "Auto-links this asset when logging expenses or importing statements under this category (e.g., Petrol -> Car)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedDefaultAssetId == null,
                            onClick = { selectedDefaultAssetId = null },
                            label = { Text("None", fontSize = 12.sp, maxLines = 1) }
                        )
                        activeAssets.forEach { asset ->
                            FilterChip(
                                selected = selectedDefaultAssetId == asset.id,
                                onClick = {
                                    selectedDefaultAssetId =
                                        if (selectedDefaultAssetId == asset.id) null else asset.id
                                },
                                label = {
                                    Text(
                                        text = asset.assetName,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // Optional migration of existing direct transactions on parent category
            if (!isEditMode && isSubcategoryMode && activeParentId != null && parentDirectTxCount > 0) {
                val parentName = allCategoryNodes
                    .firstOrNull { it.accountId == activeParentId }
                    ?.name ?: "Parent Category"
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    ),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { migrateParentTransactions = !migrateParentTransactions }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = migrateParentTransactions,
                            onCheckedChange = { migrateParentTransactions = it }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Move $parentDirectTxCount existing transaction${if (parentDirectTxCount == 1) "" else "s"} from \"$parentName\"",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Reassign direct transactions on \"$parentName\" to this new subcategory.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 8. Save / Submit Button
            val isEditPrefillReady = !isEditMode || prefilledCategoryId == categoryId
            val isParentTypeReady =
                isEditMode || activeParentId == null || (resolvedActiveParent != null && isExpense == (resolvedActiveParent.type == AccountType.EXPENSE))
            Button(
                enabled = isEditPrefillReady && isParentTypeReady && isExpense != null,
                onClick = {
                    if (name.isBlank()) {
                        nameError = "Category name cannot be blank"
                        return@Button
                    }
                    val selectedIsExpense = isExpense
                    if (selectedIsExpense == null) {
                        typeError = "Please wait for the parent category to load or select a type"
                        return@Button
                    }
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
                        val parsed = stealthPercentageText.toDoubleOrNull()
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

private fun getCategorySuggestions(
    isExpense: Boolean,
    parentName: String?
): List<String> {
    if (parentName != null) {
        val lower = parentName.lowercase()
        return when {
            "food" in lower || "dine" in lower || "dining" in lower || "eat" in lower ->
                listOf(
                    "Groceries",
                    "Dining Out",
                    "Coffee & Cafe",
                    "Snacks",
                    "Food Delivery",
                    "Canteen"
                )

            "transport" in lower || "transit" in lower || "travel" in lower || "commute" in lower ->
                listOf(
                    "Fuel & Petrol",
                    "Parking",
                    "Public Transit",
                    "Cab / Taxi",
                    "Vehicle Maintenance",
                    "Tolls"
                )

            "hous" in lower || "util" in lower || "home" in lower || "rent" in lower ->
                listOf(
                    "Electricity",
                    "Water",
                    "Internet / Wi-Fi",
                    "House Rent",
                    "Maintenance",
                    "Gas Cylinder"
                )

            "health" in lower || "medic" in lower || "care" in lower ->
                listOf(
                    "Pharmacy & Medicine",
                    "Doctor Consultation",
                    "Dental",
                    "Gym & Fitness",
                    "Health Insurance"
                )

            "shop" in lower || "cloth" in lower ->
                listOf(
                    "Clothing & Apparel",
                    "Electronics",
                    "Home Decor",
                    "Personal Care",
                    "Footwear"
                )

            "entertain" in lower || "leisure" in lower ->
                listOf(
                    "Streaming Services",
                    "Movies & Concerts",
                    "Gaming",
                    "Hobbies",
                    "Books & Magazines"
                )

            else ->
                listOf(
                    "General Supplies",
                    "Daily Essentials",
                    "Maintenance",
                    "Subscriptions",
                    "Miscellaneous"
                )
        }
    } else if (isExpense) {
        return listOf(
            "Food & Dining",
            "Transportation",
            "Housing & Utilities",
            "Healthcare",
            "Shopping",
            "Entertainment",
            "Education",
            "Travel"
        )
    } else {
        return listOf(
            "Salary",
            "Freelance & Gig",
            "Bonus & Commission",
            "Dividends & Interest",
            "Rental Income",
            "Gifts & Grants",
            "Cashback & Refunds"
        )
    }
}
