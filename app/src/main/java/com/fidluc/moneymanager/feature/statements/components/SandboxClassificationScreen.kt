package com.fidluc.moneymanager.feature.statements.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.displayName
import com.fidluc.moneymanager.feature.statements.SandboxClassificationTarget

private data class CategoryTreeRow(
    val category: AccountEntity,
    val isChild: Boolean,
    val parentName: String? = null
)

/**
 * Full-screen Hierarchical Category, Transfer Account, Asset Service & Title/Notes Classifier.
 * Allocates ~75%+ of the screen height to the picker list and keeps Title/Notes/Keyword Rule
 * overrides inside a compact collapsible bottom strip so rows are never squeezed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SandboxClassificationScreen(
    target: SandboxClassificationTarget,
    categories: List<AccountEntity>,
    expenseCategories: List<AccountEntity>,
    assetAccounts: List<AccountEntity>,
    liabilityAccounts: List<AccountEntity>,
    capitalAssets: List<AssetHoldingEntity>,
    advancedOptionsEnabled: Boolean,
    onClose: () -> Unit,
    onApply: (
        categoryId: Long?,
        categoryName: String,
        linkedAssetId: Long?,
        applyToAllMatching: Boolean,
        saveRule: Boolean,
        keywordPattern: String,
        customTitle: String?,
        includeRawInNotes: Boolean,
        splitLoanPrincipal: Boolean
    ) -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
    onCapitalizeAsset: ((stagedId: Long, assetName: String, purchaseDate: Long) -> Unit)? = null,
    onCreateCategoryClick: (isExpense: Boolean, onCreated: (Long, String) -> Unit) -> Unit,
    onCreateAccountClick: (prefillName: String, onCreated: (Long, String) -> Unit) -> Unit
) {
    BackHandler(onBack = onClose)

    val initialTab = remember(target.currentLinkedAssetId, advancedOptionsEnabled) {
        if (advancedOptionsEnabled && target.currentLinkedAssetId != null) 2 else 0
    }
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var editableKeyword by remember(target.suggestedKeyword) {
        mutableStateOf(target.suggestedKeyword)
    }
    var customTitleInput by remember(target.currentCustomTitle) {
        mutableStateOf(target.currentCustomTitle)
    }
    var includeRawInNotes by remember(target.currentIncludeRawInNotes) {
        mutableStateOf(target.currentIncludeRawInNotes)
    }
    var splitLoanPrincipal by remember(target.currentSplitLoanPrincipal) {
        mutableStateOf(target.currentSplitLoanPrincipal)
    }
    var applyToAllMatching by remember(target.stagedIds) {
        mutableStateOf(target.stagedIds.size > 1)
    }
    var rememberRule by remember { mutableStateOf(true) }
    var optionsExpanded by remember { mutableStateOf(false) }

    val normalizedQuery = remember(searchQuery) { searchQuery.trim().lowercase() }
    val categoryTreeRows = remember(categories, normalizedQuery) {
        val parents = categories.filter { it.parentId == null }.sortedBy { it.name.lowercase() }
        val childrenByParent = categories.filter { it.parentId != null }.groupBy { it.parentId }
        val result = ArrayList<CategoryTreeRow>(categories.size)
        val matchedIds = HashSet<Long>()

        for (parent in parents) {
            val kids = childrenByParent[parent.id].orEmpty().sortedBy { it.name.lowercase() }
            val parentMatches =
                normalizedQuery.isEmpty() || parent.name.lowercase().contains(normalizedQuery)
            val matchingKids = if (normalizedQuery.isEmpty()) {
                kids
            } else {
                kids.filter { it.name.lowercase().contains(normalizedQuery) }
            }
            if (parentMatches || matchingKids.isNotEmpty()) {
                result.add(CategoryTreeRow(parent, isChild = false))
                matchedIds.add(parent.id)
                val kidsToShow =
                    if (parentMatches && normalizedQuery.isNotEmpty() && matchingKids.isEmpty()) kids else matchingKids
                for (kid in kidsToShow) {
                    result.add(CategoryTreeRow(kid, isChild = true, parentName = parent.name))
                    matchedIds.add(kid.id)
                }
            }
        }
        for (cat in categories) {
            if (cat.id !in matchedIds && (normalizedQuery.isEmpty() || cat.name.lowercase()
                    .contains(normalizedQuery))
            ) {
                result.add(CategoryTreeRow(cat, isChild = false))
            }
        }
        result
    }
    val quickCategories = remember(categories) {
        categories.filter { it.parentId == null || categories.size <= 8 }.take(6)
    }

    val brokerAccounts = remember(assetAccounts, normalizedQuery) {
        assetAccounts.filter {
            it.subType == AccountSubType.BROKERAGE &&
                    (normalizedQuery.isEmpty() || it.name.lowercase().contains(normalizedQuery))
        }
    }
    val friendAccounts = remember(assetAccounts, liabilityAccounts, normalizedQuery) {
        (assetAccounts + liabilityAccounts).filter {
            (it.subType == AccountSubType.RECEIVABLE || it.subType == AccountSubType.PAYABLE) &&
                    (normalizedQuery.isEmpty() || it.name.lowercase().contains(normalizedQuery))
        }
    }
    val loanAndCardAccounts = remember(liabilityAccounts, normalizedQuery) {
        liabilityAccounts.filter {
            (it.subType == AccountSubType.CREDIT_CARD || it.subType == AccountSubType.LOAN) &&
                    (normalizedQuery.isEmpty() || it.name.lowercase().contains(normalizedQuery))
        }
    }
    val bankAndCashAccounts = remember(assetAccounts, normalizedQuery, target.accountName) {
        assetAccounts.filter {
            (it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH) &&
                    (target.accountName.isBlank() || !it.name.equals(
                        target.accountName,
                        ignoreCase = true
                    )) &&
                    (normalizedQuery.isEmpty() || it.name.lowercase().contains(normalizedQuery))
        }
    }
    val otherAssetAccounts = remember(assetAccounts, normalizedQuery) {
        assetAccounts.filter {
            it.subType == AccountSubType.PHYSICAL_ASSET &&
                    (normalizedQuery.isEmpty() || it.name.lowercase().contains(normalizedQuery))
        }
    }

    val tabTitles = remember(advancedOptionsEnabled) {
        if (advancedOptionsEnabled) {
            listOf("Category", "Transfer / P2P", "Asset Service")
        } else {
            listOf("Category", "Transfer / P2P")
        }
    }

    val submitSelection: (Long?, String, Long?, Boolean) -> Unit =
        { catId, catName, assetId, isLoan ->
            onApply(
                catId,
                catName,
                assetId,
                applyToAllMatching,
                rememberRule && selectedTab != 2 && catId != null,
                editableKeyword.trim(),
                customTitleInput.trim().takeIf { it.isNotEmpty() },
                includeRawInNotes,
                isLoan && splitLoanPrincipal
            )
        }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Classify & Map",
                onNavigateBack = onClose,
                actions = {
                    TextButton(onClick = onDiscard) {
                        Text(
                            text = "Ignore",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            // Compact 2-line Transaction Context Strip
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (target.accountName.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = target.accountName,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (target.subtitle.isNotBlank()) {
                            Text(
                                text = target.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        text = target.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val hasExtraContext = !target.paymentRail.isNullOrBlank() ||
                            !target.extractedReference.isNullOrBlank() ||
                            (target.rawDescription.isNotBlank() && target.rawDescription != target.title)
                    if (hasExtraContext) {
                        var showRawContext by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showRawContext = !showRawContext }
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!target.paymentRail.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = target.paymentRail,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(
                                            horizontal = 5.dp,
                                            vertical = 1.dp
                                        )
                                    )
                                }
                            }
                            if (!target.extractedReference.isNullOrBlank()) {
                                Text(
                                    text = "Ref: ${target.extractedReference}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            if (target.rawDescription.isNotBlank() && target.rawDescription != target.title) {
                                Text(
                                    text = if (showRawContext) "Hide Original ▲" else "Original Narration ▼",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = showRawContext && target.rawDescription.isNotBlank()
                        ) {
                            Text(
                                text = target.rawDescription,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            PrimaryTabRow(selectedTabIndex = selectedTab.coerceIn(0, tabTitles.lastIndex)) {
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            if (selectedTab != 2) {
                CompactStatementSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = if (selectedTab == 0) {
                        "Search categories or sub-categories..."
                    } else {
                        "Search Demat, Cash, friend, loan..."
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // Full-Height Virtualized Picker
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        if (quickCategories.isNotEmpty() && normalizedQuery.isEmpty()) {
                            item(key = "quick_cats") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    quickCategories.forEach { cat ->
                                        AssistChip(
                                            onClick = {
                                                submitSelection(
                                                    cat.id,
                                                    cat.name,
                                                    null,
                                                    false
                                                )
                                            },
                                            label = {
                                                Text(
                                                    cat.name,
                                                    fontSize = 12.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "cat_actions") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        onCreateCategoryClick(target.isExpense) { id, name ->
                                            submitSelection(id, name, null, false)
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (target.isExpense) "New Category" else "New Income",
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        submitSelection(
                                            null,
                                            "Uncategorized",
                                            null,
                                            false
                                        )
                                    }
                                ) {
                                    Text("Uncategorized", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }

                        items(categoryTreeRows, key = { "cat_${it.category.id}" }) { treeRow ->
                            val cat = treeRow.category
                            val isSelected =
                                cat.id == target.currentCategoryId && target.currentLinkedAssetId == null
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { submitSelection(cat.id, cat.name, null, false) }
                                    .padding(
                                        start = if (treeRow.isChild) 20.dp else 4.dp,
                                        end = 4.dp,
                                        top = 10.dp,
                                        bottom = 10.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (treeRow.isChild) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = cat.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = when {
                                                isSelected -> FontWeight.Bold
                                                !treeRow.isChild -> FontWeight.SemiBold
                                                else -> FontWeight.Normal
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (treeRow.parentName != null) {
                                                "Under ${treeRow.parentName}"
                                            } else {
                                                cat.subType.displayName()
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                        }
                    }

                    1 -> {
                        item(key = "transfer_create") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        onCreateAccountClick(editableKeyword.ifBlank { target.title }) { id, name ->
                                            submitSelection(id, "Transfer: $name", null, false)
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "New Demat / Friend / Loan",
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                                if (loanAndCardAccounts.any { it.subType == AccountSubType.LOAN }) {
                                    FilterChip(
                                        selected = splitLoanPrincipal,
                                        onClick = { splitLoanPrincipal = !splitLoanPrincipal },
                                        label = {
                                            Text(
                                                "Split EMI",
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        if (bankAndCashAccounts.isNotEmpty()) {
                            item(key = "hdr_banks") { TreeSectionHeader("CASH WALLET & BANK TRANSFERS") }
                            items(bankAndCashAccounts, key = { "bk_${it.id}" }) { acc ->
                                TransferRowItem(
                                    name = acc.name,
                                    subtitle = if (acc.subType == AccountSubType.CASH) {
                                        "Cash Wallet (ATM / Cash Transfer)"
                                    } else {
                                        acc.subType.displayName()
                                    },
                                    isSelected = acc.id == target.currentCategoryId,
                                    onClick = {
                                        submitSelection(
                                            acc.id,
                                            "Transfer: ${acc.name}",
                                            null,
                                            false
                                        )
                                    }
                                )
                            }
                        }
                        if (brokerAccounts.isNotEmpty()) {
                            item(key = "hdr_brokers") { TreeSectionHeader("BROKERS & DEMAT") }
                            items(brokerAccounts, key = { "b_${it.id}" }) { acc ->
                                TransferRowItem(
                                    name = acc.name,
                                    subtitle = acc.subType.displayName(),
                                    isSelected = acc.id == target.currentCategoryId,
                                    onClick = {
                                        submitSelection(
                                            acc.id,
                                            "Transfer: ${acc.name}",
                                            null,
                                            false
                                        )
                                    }
                                )
                            }
                        }
                        if (friendAccounts.isNotEmpty()) {
                            item(key = "hdr_friends") { TreeSectionHeader("FRIENDS & P2P (Dr / Cr)") }
                            items(friendAccounts, key = { "f_${it.id}" }) { acc ->
                                TransferRowItem(
                                    name = acc.name,
                                    subtitle = acc.subType.displayName(),
                                    isSelected = acc.id == target.currentCategoryId,
                                    onClick = {
                                        submitSelection(
                                            acc.id,
                                            "P2P: ${acc.name}",
                                            null,
                                            false
                                        )
                                    }
                                )
                            }
                        }
                        if (loanAndCardAccounts.isNotEmpty()) {
                            item(key = "hdr_loans") { TreeSectionHeader("LOANS & CREDIT CARDS") }
                            items(loanAndCardAccounts, key = { "l_${it.id}" }) { acc ->
                                TransferRowItem(
                                    name = acc.name,
                                    subtitle = acc.subType.displayName(),
                                    isSelected = acc.id == target.currentCategoryId,
                                    onClick = {
                                        submitSelection(
                                            acc.id,
                                            "Transfer: ${acc.name}",
                                            null,
                                            acc.subType == AccountSubType.LOAN
                                        )
                                    }
                                )
                            }
                        }
                        if (otherAssetAccounts.isNotEmpty()) {
                            item(key = "hdr_assets") { TreeSectionHeader("CAPITAL ASSETS") }
                            items(otherAssetAccounts, key = { "oa_${it.id}" }) { acc ->
                                TransferRowItem(
                                    name = acc.name,
                                    subtitle = acc.subType.displayName(),
                                    isSelected = acc.id == target.currentCategoryId,
                                    onClick = {
                                        submitSelection(
                                            acc.id,
                                            "Transfer: ${acc.name}",
                                            null,
                                            false
                                        )
                                    }
                                )
                            }
                        }
                    }

                    2 -> {
                        item(key = "asset_service_body") {
                            SandboxAssetServiceTab(
                                target = target,
                                expenseCategories = expenseCategories,
                                capitalAssets = capitalAssets,
                                onApplyAssetService = { catId, catName, assetId ->
                                    submitSelection(catId, catName, assetId, false)
                                },
                                onCapitalizeAsset = onCapitalizeAsset
                            )
                        }
                    }
                }
            }

            // Slim Collapsible Rule, Title & Notes Strip (hidden on Asset Service / Capitalize tab)
            if (selectedTab != 2) {
                Surface(
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AnimatedVisibility(visible = optionsExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = customTitleInput,
                                    onValueChange = { customTitleInput = it },
                                    label = { Text("Ledger Title Override (Optional)") },
                                    placeholder = { Text("Clean Category / Merchant title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Save raw bank narration",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    Switch(
                                        checked = includeRawInNotes,
                                        onCheckedChange = { includeRawInNotes = it }
                                    )
                                }
                                OutlinedTextField(
                                    value = editableKeyword,
                                    onValueChange = { editableKeyword = it },
                                    label = { Text("Rule Keyword (e.g. broker / grocery)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (editableKeyword.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { applyToAllMatching = !applyToAllMatching },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = applyToAllMatching,
                                            onCheckedChange = { applyToAllMatching = it })
                                        Text(
                                            text = "Apply across all matching Sandbox rows",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(
                                        alpha = 0.15f
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { rememberRule = !rememberRule },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = rememberRule,
                                    onCheckedChange = { rememberRule = it })
                                Text(
                                    text = if (editableKeyword.isNotBlank()) "Rule: \"$editableKeyword\"" else "Remember rule",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = { optionsExpanded = !optionsExpanded }) {
                                Text(
                                    text = if (optionsExpanded) "Hide Options" else "Title & Options",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            if (target.currentCategoryId != null || customTitleInput.isNotBlank()) {
                                Button(
                                    onClick = {
                                        submitSelection(
                                            target.currentCategoryId,
                                            if (target.currentCategoryId != null) {
                                                target.currentCategoryName.ifBlank { target.title }
                                            } else {
                                                "Uncategorized"
                                            },
                                            target.currentLinkedAssetId,
                                            target.currentSplitLoanPrincipal
                                        )
                                    },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                ) {
                                    Text("Save", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TreeSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun TransferRowItem(
    name: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
}
