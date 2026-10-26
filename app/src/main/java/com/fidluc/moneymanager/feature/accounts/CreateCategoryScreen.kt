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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.ui.theme.financialColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateCategoryScreen(
    parentId: Long? = null,
    categoryId: Long? = null,
    viewModel: AccountCategoryHubViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val categoriesState by viewModel.categoriesUiState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    var nameError by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var isExpense by remember { mutableStateOf(true) }
    var isSubcategoryMode by remember { mutableStateOf(parentId != null) }
    var activeParentId by remember { mutableStateOf(parentId) }
    var parentDropdownExpanded by remember { mutableStateOf(false) }

    var stealthPercentageText by remember { mutableStateOf("100") }
    var showAdvancedPrivacy by remember { mutableStateOf(false) }

    val isEditMode = categoryId != null && categoryId > 0L

    val allCategoryNodes =
        categoriesState.expenseCategoryNodes + categoriesState.incomeCategoryNodes

    // Pre-fill existing category if editing
    LaunchedEffect(categoryId, categoriesState) {
        if (isEditMode) {
            val found = allCategoryNodes.firstOrNull { it.accountId == categoryId }
                ?: allCategoryNodes.flatMap { it.children }
                    .firstOrNull { it.accountId == categoryId }

            if (found != null) {
                name = found.name
                isExpense = found.type == AccountType.EXPENSE
                stealthPercentageText =
                    if (found.displayPercentage < 100.0) found.displayPercentage.toInt()
                        .toString() else "100"
                activeParentId = found.parentId
                isSubcategoryMode = found.parentId != null
            }
        }
    }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            if (msg.contains("exists", ignoreCase = true)) {
                nameError = msg
                viewModel.clearUserMessage()
            } else {
                snackbarHostState.showSnackbar(msg)
                viewModel.clearUserMessage()
            }
        }
    }

    // Eligible parents matching the current category type (excluding self if editing)
    val eligibleParents = remember(isExpense, categoriesState, categoryId) {
        val list =
            if (isExpense) categoriesState.expenseCategoryNodes else categoriesState.incomeCategoryNodes
        if (isEditMode) list.filter { it.accountId != categoryId } else list
    }

    val activeParentNode = remember(activeParentId, allCategoryNodes) {
        allCategoryNodes.firstOrNull { it.accountId == activeParentId }
    }

    val suggestions = remember(isExpense, activeParentNode) {
        getCategorySuggestions(isExpense = isExpense, parentName = activeParentNode?.name)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when {
                            isEditMode -> "Edit Category"
                            isSubcategoryMode -> "New Subcategory"
                            else -> "New Parent Category"
                        },
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    if (isEditMode) {
                        IconButton(onClick = {
                            viewModel.archiveCategory(categoryId)
                            onNavigateBack()
                        }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Archive Category",
                                tint = finColors.expense
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // 1. Live Preview Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AccountAvatar(
                        name = name.ifBlank { "Category" },
                        size = 48.dp
                    )
                    Column {
                        Text(
                            text = name.ifBlank { "Category Name" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                activeParentNode != null -> "Subcategory under ${activeParentNode.name}"
                                isExpense -> "Top-level Expense Category"
                                else -> "Top-level Income Stream"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isExpense) finColors.expense else finColors.income
                        )
                    }
                }
            }

            // 2. Category Name Input
            MoneyManagerTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = null
                },
                label = "Category Name *",
                placeholder = if (isSubcategoryMode) "e.g. Groceries, Fuel, Internet" else "e.g. Food, Transportation, Salary",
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
                                selectedContainerColor = finColors.walletBlue.copy(alpha = 0.15f),
                                selectedLabelColor = finColors.walletBlue
                            )
                        )
                    }
                }
            }

            // 4. Hierarchy: Top-level vs Subcategory
            Column {
                Text(
                    text = "CATEGORY LEVEL",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isSubcategoryMode,
                        onClick = {
                            isSubcategoryMode = false
                            activeParentId = null
                        },
                        label = { Text("Top-level Category") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.walletBlue.copy(alpha = 0.15f),
                            selectedLabelColor = finColors.walletBlue
                        )
                    )
                    FilterChip(
                        selected = isSubcategoryMode,
                        onClick = {
                            isSubcategoryMode = true
                            if (activeParentId == null && eligibleParents.isNotEmpty()) {
                                activeParentId = eligibleParents.first().accountId
                            }
                        },
                        label = { Text("Subcategory") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.walletBlue.copy(alpha = 0.15f),
                            selectedLabelColor = finColors.walletBlue
                        )
                    )
                }
            }

            // 5. Parent Category Selector (when in Subcategory Mode)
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

                    if (eligibleParents.isEmpty()) {
                        Text(
                            text = "No top-level categories available. Please create a top-level category first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = finColors.expense
                        )
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = parentDropdownExpanded,
                            onExpandedChange = { parentDropdownExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = activeParentNode?.name ?: "Select Parent Category",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Parent Category") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = parentDropdownExpanded) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(
                                        type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                                        enabled = true
                                    )
                            )
                            ExposedDropdownMenu(
                                expanded = parentDropdownExpanded,
                                onDismissRequest = { parentDropdownExpanded = false }
                            ) {
                                eligibleParents.forEach { parent ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(parent.name, fontWeight = FontWeight.SemiBold)
                                                if (parent.children.isNotEmpty()) {
                                                    Text(
                                                        text = "${parent.children.size} children",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            activeParentId = parent.accountId
                                            isExpense = (parent.type == AccountType.EXPENSE)
                                            parentDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. Category Type: Expense vs Income (Only editable if Top-level)
            if (!isSubcategoryMode) {
                Column {
                    Text(
                        text = "CATEGORY TYPE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isExpense,
                            onClick = {
                                isExpense = true
                                activeParentId = null
                            },
                            label = { Text("Expense Category") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.expense.copy(alpha = 0.15f),
                                selectedLabelColor = finColors.expense
                            )
                        )
                        FilterChip(
                            selected = !isExpense,
                            onClick = {
                                isExpense = false
                                activeParentId = null
                            },
                            label = { Text("Income Category") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.income.copy(alpha = 0.15f),
                                selectedLabelColor = finColors.income
                            )
                        )
                    }
                }
            }

            // 7. Collapsible Advanced Privacy (Stealth Scaling)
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
                        Column {
                            Text(
                                text = "Advanced Privacy (Stealth Scaling)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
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

            Spacer(modifier = Modifier.height(12.dp))

            // 8. Save / Submit Button
            Button(
                onClick = {
                    if (name.isBlank()) {
                        nameError = "Category name cannot be blank"
                        return@Button
                    }
                    if (isSubcategoryMode && activeParentId == null) {
                        nameError = "Please select a parent category"
                        return@Button
                    }

                    val stealthPct =
                        stealthPercentageText.toDoubleOrNull()?.coerceIn(1.0, 100.0) ?: 100.0
                    if (isEditMode) {
                        viewModel.updateCategory(
                            categoryId = categoryId,
                            name = name,
                            type = if (isExpense) AccountType.EXPENSE else AccountType.INCOME,
                            parentId = if (isSubcategoryMode) activeParentId else null,
                            displayPercentage = stealthPct
                        )
                    } else {
                        viewModel.createCategory(
                            name = name,
                            type = if (isExpense) AccountType.EXPENSE else AccountType.INCOME,
                            parentId = if (isSubcategoryMode) activeParentId else null,
                            displayPercentage = stealthPct
                        )
                    }
                    onNavigateBack()
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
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
