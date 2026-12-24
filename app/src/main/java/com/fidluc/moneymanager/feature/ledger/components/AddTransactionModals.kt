package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.accounts.components.InlineAccountCreationSheet
import com.fidluc.moneymanager.feature.accounts.components.InlineCategoryCreationSheet
import com.fidluc.moneymanager.feature.ledger.IncomeAllocationPostSaveSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddTransactionModals(
    showDatePickerDialog: Boolean,
    selectedTimestamp: Long,
    onDateSelected: (Long) -> Unit,
    onDismissDatePicker: () -> Unit,
    pendingProtectedEnvelopeId: Long?,
    envelopes: List<EnvelopeEntity>,
    onConfirmProtectedEnvelope: (Long) -> Unit,
    onDismissProtectedEnvelope: () -> Unit,
    showInlineAccountSheet: Boolean,
    inlinePrefillName: String = "",
    onDismissInlineAccount: () -> Unit,
    onCreateInlineAccount: (name: String, type: AccountType, subType: AccountSubType, initialBalance: Double) -> Unit,
    showInlineCategorySheet: Boolean,
    inlineCategoryType: AccountType,
    incomeCategories: List<AccountEntity>,
    expenseCategories: List<AccountEntity>,
    onDismissInlineCategory: () -> Unit,
    onCreateInlineCategory: (name: String, type: AccountType, parentId: Long?) -> Unit,
    postAllocationSummary: IncomeAllocationPostSaveSummary?,
    onDismissPostAllocation: () -> Unit
) {
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedTimestamp)
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = onDismissDatePicker,
            onConfirm = { selectedMillis ->
                selectedMillis?.let(onDateSelected)
                onDismissDatePicker()
            }
        )
    }

    pendingProtectedEnvelopeId?.let { envId ->
        val envName = envelopes.find { it.id == envId }?.name ?: "this envelope"
        ConfirmationDialog(
            title = "Protected Reserve Envelope",
            message = "\"$envName\" is marked as a protected reserve for fixed obligations or emergencies. Are you sure you want to debit this envelope for this expense?",
            confirmButtonText = "Use Envelope",
            onConfirm = { onConfirmProtectedEnvelope(envId) },
            onDismiss = onDismissProtectedEnvelope
        )
    }

    if (showInlineAccountSheet) {
        InlineAccountCreationSheet(
            initialName = inlinePrefillName,
            allowSpecializedTypes = false,
            onDismiss = onDismissInlineAccount,
            onAccountCreated = onCreateInlineAccount
        )
    }

    if (showInlineCategorySheet) {
        InlineCategoryCreationSheet(
            initialName = inlinePrefillName,
            categoryType = inlineCategoryType,
            availableParentCategories = if (inlineCategoryType == AccountType.INCOME) incomeCategories else expenseCategories,
            onDismiss = onDismissInlineCategory,
            onCategoryCreated = onCreateInlineCategory
        )
    }

    postAllocationSummary?.let { summary ->
        val allocResult = summary.allocationResult
        if (allocResult != null && allocResult.allocations.isNotEmpty()) {
            PostIncomeAllocationPrompt(
                categoryName = summary.categoryName,
                totalIncome = summary.totalAmount,
                allocationResult = allocResult,
                onDismiss = onDismissPostAllocation,
                onAdjustAllocations = onDismissPostAllocation
            )
        }
    }
}
