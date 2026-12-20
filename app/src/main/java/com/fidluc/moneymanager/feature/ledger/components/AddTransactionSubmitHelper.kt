package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.material3.SnackbarHostState
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.feature.ledger.AddTransactionViewModel
import com.fidluc.moneymanager.feature.tax.engine.TaxProfileModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal fun submitAddTransaction(
    isSubmitting: Boolean,
    onSetSubmitting: (Boolean) -> Unit,
    amountText: String,
    descriptionText: String,
    notesText: String,
    selectedTabTypeIndex: Int,
    selectedAssetAccountId: Long?,
    selectedToAssetAccountId: Long?,
    selectedIncomeCategoryId: Long?,
    selectedExpenseCategoryId: Long?,
    selectedEnvelopeId: Long?,
    selectedLinkedAssetId: Long?,
    selectedTaxAccountId: Long?,
    taxAmount: Double,
    frictionalCost: Double,
    selectedTimestamp: Long,
    prefillJournalId: Long?,
    viewModel: AddTransactionViewModel,
    coroutineScope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    isSplitEnabled: Boolean = false,
    splitMode: SplitMode = SplitMode.EQUAL,
    splitParticipants: List<SplitParticipantUi> = emptyList()
) {
    if (isSubmitting) return

    val finalAmount = amountText.toDoubleOrNull()
    if (finalAmount == null || finalAmount <= 0.0) {
        coroutineScope.launch {
            snackbarHostState.showSnackbar("Please enter a valid amount greater than 0")
        }
        return
    }

    val resolvedDescription = descriptionText.trim().ifBlank {
        when (selectedTabTypeIndex) {
            0 -> "Income"
            1 -> "Expense"
            else -> "Transfer"
        }
    }
    val resolvedNotes = notesText.trim()

    when (selectedTabTypeIndex) {
        0 -> {
            if (selectedAssetAccountId == null) {
                coroutineScope.launch { snackbarHostState.showSnackbar("Please select a deposit account") }
                return
            }
            if (selectedIncomeCategoryId == null) {
                coroutineScope.launch { snackbarHostState.showSnackbar("Please select an income category") }
                return
            }
            onSetSubmitting(true)
            if (prefillJournalId != null) {
                viewModel.updateIncome(
                    journalId = prefillJournalId,
                    amount = finalAmount,
                    toAccountId = selectedAssetAccountId,
                    categoryAccountId = selectedIncomeCategoryId,
                    description = resolvedDescription,
                    notes = resolvedNotes,
                    taxAmount = taxAmount,
                    frictionalCost = frictionalCost,
                    timestamp = selectedTimestamp
                )
            } else {
                viewModel.saveIncome(
                    amount = finalAmount,
                    toAccountId = selectedAssetAccountId,
                    categoryAccountId = selectedIncomeCategoryId,
                    description = resolvedDescription,
                    notes = resolvedNotes,
                    taxAmount = taxAmount,
                    frictionalCost = frictionalCost,
                    taxAccountId = selectedTaxAccountId,
                    timestamp = selectedTimestamp
                )
            }
        }

        1 -> {
            if (selectedAssetAccountId == null) {
                coroutineScope.launch { snackbarHostState.showSnackbar("Please select a payment account") }
                return
            }
            if (selectedExpenseCategoryId == null) {
                coroutineScope.launch { snackbarHostState.showSnackbar("Please select an expense category") }
                return
            }
            if (prefillJournalId != null) {
                onSetSubmitting(true)
                viewModel.updateExpense(
                    journalId = prefillJournalId,
                    amount = finalAmount,
                    fromAccountId = selectedAssetAccountId,
                    categoryAccountId = selectedExpenseCategoryId,
                    envelopeId = selectedEnvelopeId,
                    description = resolvedDescription,
                    notes = resolvedNotes,
                    linkedAssetId = selectedLinkedAssetId,
                    taxAmount = taxAmount,
                    frictionalCost = frictionalCost,
                    taxAccountId = selectedTaxAccountId,
                    timestamp = selectedTimestamp
                )
            } else if (isSplitEnabled && splitParticipants.isNotEmpty()) {
                val splitCalc = computeSplitShares(finalAmount, splitMode, splitParticipants)
                if (!splitCalc.isValid) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Check split amounts: your share and each friend's share must be > 0 and sum to total")
                    }
                    return
                }
                val extras = taxAmount + frictionalCost
                val adjustedMyShare: Double
                val adjustedFriendShares: List<Pair<String, Double>>
                val adjustedTax: Double
                val adjustedFriction: Double
                if (extras > 0.0 && finalAmount > 0.0) {
                    val totalBill = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                        finalAmount + extras
                    )
                    val ratio = totalBill / finalAmount
                    adjustedFriendShares = splitCalc.friendShares.map { (name, share) ->
                        name to com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                            share * ratio
                        )
                    }
                    val friendsSum = adjustedFriendShares.sumOf { it.second }
                    adjustedMyShare =
                        com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(
                            (totalBill - friendsSum).coerceAtLeast(0.01)
                        )
                    adjustedTax = 0.0
                    adjustedFriction = 0.0
                } else {
                    adjustedMyShare = splitCalc.myShare
                    adjustedFriendShares = splitCalc.friendShares
                    adjustedTax = taxAmount
                    adjustedFriction = frictionalCost
                }
                onSetSubmitting(true)
                viewModel.saveSplitExpense(
                    myShare = adjustedMyShare,
                    friendShares = adjustedFriendShares,
                    fromAccountId = selectedAssetAccountId,
                    categoryAccountId = selectedExpenseCategoryId,
                    envelopeId = selectedEnvelopeId,
                    description = resolvedDescription,
                    notes = resolvedNotes,
                    linkedAssetId = selectedLinkedAssetId,
                    taxAmount = adjustedTax,
                    frictionalCost = adjustedFriction,
                    taxAccountId = selectedTaxAccountId,
                    timestamp = selectedTimestamp
                )
            } else {
                if (isSplitEnabled && splitParticipants.isEmpty()) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Add at least one friend to split, or turn off Split")
                    }
                    return
                }
                onSetSubmitting(true)
                viewModel.saveExpense(
                    amount = finalAmount,
                    fromAccountId = selectedAssetAccountId,
                    categoryAccountId = selectedExpenseCategoryId,
                    envelopeId = selectedEnvelopeId,
                    description = resolvedDescription,
                    notes = resolvedNotes,
                    linkedAssetId = selectedLinkedAssetId,
                    taxAmount = taxAmount,
                    frictionalCost = frictionalCost,
                    taxAccountId = selectedTaxAccountId,
                    timestamp = selectedTimestamp
                )
            }
        }

        2 -> {
            if (selectedAssetAccountId == null) {
                coroutineScope.launch { snackbarHostState.showSnackbar("Please select a source account") }
                return
            }
            if (selectedToAssetAccountId == null) {
                coroutineScope.launch { snackbarHostState.showSnackbar("Please select a destination account") }
                return
            }
            if (selectedAssetAccountId == selectedToAssetAccountId) {
                coroutineScope.launch { snackbarHostState.showSnackbar("Source and destination accounts must be different") }
                return
            }
            onSetSubmitting(true)
            if (prefillJournalId != null) {
                viewModel.updateTransfer(
                    journalId = prefillJournalId,
                    amount = finalAmount,
                    fromAccountId = selectedAssetAccountId,
                    toAccountId = selectedToAssetAccountId,
                    description = resolvedDescription,
                    notes = resolvedNotes,
                    timestamp = selectedTimestamp
                )
            } else {
                viewModel.saveTransfer(
                    amount = finalAmount,
                    fromAccountId = selectedAssetAccountId,
                    toAccountId = selectedToAssetAccountId,
                    description = resolvedDescription,
                    notes = resolvedNotes,
                    timestamp = selectedTimestamp
                )
            }
        }
    }
}

internal data class AppliedTemplateResult(
    val amountText: String,
    val descriptionText: String,
    val notesText: String,
    val selectedEnvelopeId: Long?,
    val selectedTaxAccountId: Long?,
    val taxAmount: Double,
    val showAdditionalDetails: Boolean,
    val tabIndex: Int,
    val fromAccountId: Long?,
    val toAccountId: Long?
)

internal fun resolveAppliedTemplate(
    template: TransactionBookmarkEntity,
    currentAmountText: String,
    currentTaxAmount: Double,
    currentShowAdditionalDetails: Boolean,
    activeTaxProfile: TaxProfileModel?
): AppliedTemplateResult {
    var updatedAmountText = currentAmountText
    if (currentAmountText.isBlank() || currentAmountText == "0" || currentAmountText.toDoubleOrNull() == null) {
        if (template.amount > 0.0) {
            updatedAmountText = if (template.amount % 1.0 == 0.0) {
                template.amount.toLong().toString()
            } else {
                com.fidluc.moneymanager.core.utils.formatFixed(template.amount, 2)
            }
        }
    }

    val effectiveRate = if (template.inheritTaxFromProfile) {
        if (template.transactionType.equals("INCOME", ignoreCase = true)) {
            activeTaxProfile?.defaultWithholdingRate ?: 10.0
        } else {
            activeTaxProfile?.defaultIndirectTaxRate ?: 18.0
        }
    } else {
        template.taxRate
    }
    val effectiveTaxMode = if (template.inheritTaxFromProfile) {
        activeTaxProfile?.defaultIndirectTaxMode ?: template.taxMode
    } else {
        template.taxMode
    }

    var updatedTaxAmount = currentTaxAmount
    var updatedShowAdditionalDetails = currentShowAdditionalDetails
    if ((template.hasTax || template.inheritTaxFromProfile) && effectiveRate > 0.0) {
        val baseAmt = updatedAmountText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: template.amount
        if (baseAmt > 0.0) {
            val breakdown = if (effectiveTaxMode.equals("INCLUSIVE", ignoreCase = true)) {
                FinancialMathUtils.extractInclusiveGst(baseAmt, effectiveRate)
            } else {
                FinancialMathUtils.calculateGstAddition(baseAmt, effectiveRate)
            }
            updatedTaxAmount = breakdown.gstAmount
            updatedShowAdditionalDetails = true
        }
    }

    val tabIndex = when (template.transactionType.uppercase()) {
        "INCOME" -> 0
        "EXPENSE" -> 1
        else -> 2
    }

    return AppliedTemplateResult(
        amountText = updatedAmountText,
        descriptionText = template.title,
        notesText = template.notes,
        selectedEnvelopeId = template.envelopeId,
        selectedTaxAccountId = if (template.hasTax || template.inheritTaxFromProfile) template.taxAccountId else null,
        taxAmount = updatedTaxAmount,
        showAdditionalDetails = updatedShowAdditionalDetails,
        tabIndex = tabIndex,
        fromAccountId = template.fromAccountId,
        toAccountId = template.toAccountId
    )
}
