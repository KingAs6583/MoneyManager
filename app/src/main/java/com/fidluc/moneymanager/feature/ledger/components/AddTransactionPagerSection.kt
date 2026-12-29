package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.icons.RateReview
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType

@Composable
internal fun AddTransactionPagerSection(
    pagerState: PagerState,
    themeTabColor: Color,
    depositAccounts: List<AccountEntity>,
    paymentAccounts: List<AccountEntity>,
    transferAccounts: List<AccountEntity>,
    incomeCategoryDisplayItems: List<CategoryDisplayItem>,
    expenseCategoryDisplayItems: List<CategoryDisplayItem>,
    envelopes: List<EnvelopeEntity>,
    activeAssets: List<AssetHoldingEntity>,
    selectedAssetAccountId: Long?,
    onSelectAssetAccount: (Long) -> Unit,
    selectedToAssetAccountId: Long?,
    onSelectToAssetAccount: (Long) -> Unit,
    selectedIncomeCategoryId: Long?,
    onSelectIncomeCategory: (Long) -> Unit,
    selectedExpenseCategoryId: Long?,
    onSelectExpenseCategory: (Long) -> Unit,
    selectedEnvelopeId: Long?,
    onSelectEnvelope: (Long?) -> Unit,
    onProtectedEnvelopeClick: (Long) -> Unit,
    selectedLinkedAssetId: Long?,
    onSelectLinkedAsset: (Long?) -> Unit,
    amountText: String,
    taxAmount: Double,
    frictionalCost: Double,
    onChargesChanged: (Double, Double) -> Unit,
    showAdditionalDetails: Boolean,
    onToggleAdditionalDetails: () -> Unit,
    descriptionText: String,
    onDescriptionChange: (String) -> Unit,
    notesText: String,
    onNotesChange: (String) -> Unit,
    onOpenInlineAccountSheet: (targetField: String) -> Unit,
    onOpenInlineCategorySheet: (AccountType) -> Unit,
    formatter: FinancialPrivacyFormatter,
    showSplitSection: Boolean = false,
    isSplitEnabled: Boolean = false,
    onToggleSplit: (Boolean) -> Unit = {},
    splitMode: SplitMode = SplitMode.EQUAL,
    onSplitModeChange: (SplitMode) -> Unit = {},
    splitParticipants: List<SplitParticipantUi> = emptyList(),
    onParticipantExactShareChange: (String, String) -> Unit = { _, _ -> },
    onRemoveSplitParticipant: (String) -> Unit = {},
    onOpenSplitFriendPicker: () -> Unit = {},
    incomeAllocationPreview: com.fidluc.moneymanager.feature.ledger.IncomeAllocationPreview? = null,
    userScrollEnabled: Boolean = true
) {
    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = "Account & Category",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = themeTabColor,
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(12.dp))

    HorizontalPager(
        state = pagerState,
        userScrollEnabled = userScrollEnabled,
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) { page ->
        Column(modifier = Modifier.fillMaxWidth()) {
            when (page) {
                0 -> {
                    TransactionBottomSheetSelector(
                        label = "Deposit Account",
                        items = depositAccounts,
                        selectedItem = depositAccounts.find { it.id == selectedAssetAccountId },
                        onSelect = { onSelectAssetAccount(it.id) },
                        itemLabel = { it.name },
                        itemKey = { it.id },
                        itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                        searchPlaceholder = "Search account...",
                        onAddNewClick = { onOpenInlineAccountSheet("ASSET") },
                        addNewLabel = "Add New Account"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    TransactionBottomSheetSelector(
                        label = "Income Category",
                        items = incomeCategoryDisplayItems,
                        selectedItem = incomeCategoryDisplayItems.find { it.account.id == selectedIncomeCategoryId },
                        onSelect = { onSelectIncomeCategory(it.account.id) },
                        itemLabel = { it.displayName },
                        itemKey = { "${it.account.id}_${it.isHeader}" },
                        isItemSelectable = { !it.isHeader },
                        isSectionHeader = { it.isHeader },
                        searchPlaceholder = "Search category...",
                        onAddNewClick = { onOpenInlineCategorySheet(AccountType.INCOME) },
                        addNewLabel = "Add New Category"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    if (incomeAllocationPreview != null && incomeAllocationPreview.result.allocations.isNotEmpty()) {
                        com.fidluc.moneymanager.core.ui.components.FinanceCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = 12.dp
                        ) {
                            Column(
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                                    4.dp
                                )
                            ) {
                                androidx.compose.foundation.layout.Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Auto-Allocation Preview",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = themeTabColor
                                    )
                                    if (incomeAllocationPreview.isInheritedFromParent) {
                                        Text(
                                            text = incomeAllocationPreview.parentCategoryName?.let { "Inherited ($it)" }
                                                ?: "Inherited rule",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                incomeAllocationPreview.result.allocations.forEach { alloc ->
                                    androidx.compose.foundation.layout.Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = alloc.envelopeName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = formatter.formatExact(alloc.allocatedAmount),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (alloc.spilloverEnvelopeName != null && alloc.spilloverAmount > 0.0) {
                                        androidx.compose.foundation.layout.Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "  ↳ Spillover: ${alloc.spilloverEnvelopeName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = formatter.formatExact(alloc.spilloverAmount),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (incomeAllocationPreview.result.unallocatedPoolCash > 0.0) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    )
                                    androidx.compose.foundation.layout.Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Free Cash (Unallocated)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = formatter.formatExact(incomeAllocationPreview.result.unallocatedPoolCash),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    TransactionAdditionalDetailsCard(
                        isIncomeMode = true,
                        isExpanded = showAdditionalDetails,
                        onToggleExpand = onToggleAdditionalDetails,
                        amountText = amountText,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        onChargesChanged = onChargesChanged,
                        envelopes = envelopes,
                        selectedEnvelopeId = selectedEnvelopeId,
                        onEnvelopeSelected = onSelectEnvelope,
                        activeAssets = activeAssets,
                        selectedLinkedAssetId = selectedLinkedAssetId,
                        onAssetSelected = onSelectLinkedAsset,
                        formatter = formatter
                    )
                }

                1 -> {
                    TransactionBottomSheetSelector(
                        label = "Payment Account",
                        items = paymentAccounts,
                        selectedItem = paymentAccounts.find { it.id == selectedAssetAccountId },
                        onSelect = { onSelectAssetAccount(it.id) },
                        itemLabel = { it.name },
                        itemKey = { it.id },
                        itemSecondaryLabel = {
                            if (it.type == AccountType.LIABILITY && it.subType == AccountSubType.CREDIT_CARD) {
                                "Credit Card"
                            } else {
                                it.subType.name.replace("_", " ")
                            }
                        },
                        searchPlaceholder = "Search account...",
                        onAddNewClick = { onOpenInlineAccountSheet("ASSET") },
                        addNewLabel = "Add New Account"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    TransactionBottomSheetSelector(
                        label = "Expense Category",
                        items = expenseCategoryDisplayItems,
                        selectedItem = expenseCategoryDisplayItems.find { it.account.id == selectedExpenseCategoryId },
                        onSelect = { onSelectExpenseCategory(it.account.id) },
                        itemLabel = { it.displayName },
                        itemKey = { "${it.account.id}_${it.isHeader}" },
                        isItemSelectable = { !it.isHeader },
                        isSectionHeader = { it.isHeader },
                        searchPlaceholder = "Search category...",
                        onAddNewClick = { onOpenInlineCategorySheet(AccountType.EXPENSE) },
                        addNewLabel = "Add New Category"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    TransactionAdditionalDetailsCard(
                        isIncomeMode = false,
                        isExpanded = showAdditionalDetails,
                        onToggleExpand = onToggleAdditionalDetails,
                        amountText = amountText,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        onChargesChanged = onChargesChanged,
                        envelopes = envelopes,
                        selectedEnvelopeId = selectedEnvelopeId,
                        onEnvelopeSelected = { envId ->
                            val targetEnv = envelopes.find { it.id == envId }
                            if (targetEnv != null && targetEnv.isProtected) {
                                onProtectedEnvelopeClick(envId)
                            } else {
                                onSelectEnvelope(envId)
                            }
                        },
                        activeAssets = activeAssets,
                        selectedLinkedAssetId = selectedLinkedAssetId,
                        onAssetSelected = onSelectLinkedAsset,
                        formatter = formatter
                    )

                    if (showSplitSection) {
                        Spacer(modifier = Modifier.height(12.dp))
                        SplitExpenseCard(
                            isSplitEnabled = isSplitEnabled,
                            onToggleSplit = onToggleSplit,
                            splitMode = splitMode,
                            onSplitModeChange = onSplitModeChange,
                            totalBillAmount = FinancialMathUtils.roundFiat(
                                (FinancialMathUtils.parseDecimalInput(amountText)
                                    ?: 0.0) + taxAmount + frictionalCost
                            ),
                            participants = splitParticipants,
                            onParticipantExactShareChange = onParticipantExactShareChange,
                            onRemoveParticipant = onRemoveSplitParticipant,
                            onOpenFriendPicker = onOpenSplitFriendPicker,
                            formatter = formatter
                        )
                    }
                }

                2 -> {
                    TransferAccountSelectorCard(
                        transferAccounts = transferAccounts,
                        selectedFromAccountId = selectedAssetAccountId,
                        onFromAccountSelected = {
                            onSelectAssetAccount(it)
                            if (selectedToAssetAccountId == it) {
                                transferAccounts.firstOrNull { acc -> acc.id != it }?.id?.let(
                                    onSelectToAssetAccount
                                )
                            }
                        },
                        selectedToAccountId = selectedToAssetAccountId,
                        onToAccountSelected = {
                            onSelectToAssetAccount(it)
                            if (selectedAssetAccountId == it) {
                                transferAccounts.firstOrNull { acc -> acc.id != it }?.id?.let(
                                    onSelectAssetAccount
                                )
                            }
                        },
                        onAddNewAccountClick = { targetField -> onOpenInlineAccountSheet(targetField) }
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(20.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    Spacer(modifier = Modifier.height(20.dp))

    Text(
        text = "Additional Information",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = themeTabColor,
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(12.dp))

    MoneyManagerTextField(
        value = descriptionText,
        onValueChange = onDescriptionChange,
        label = "Title / Payee",
        placeholder = "e.g. Coffee, Salary, Rent",
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(12.dp))

    MoneyManagerTextField(
        value = notesText,
        onValueChange = onNotesChange,
        label = "Notes (Optional)",
        placeholder = "e.g. Invoice #1024, UPI",
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.RateReview,
                contentDescription = null
            )
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}
