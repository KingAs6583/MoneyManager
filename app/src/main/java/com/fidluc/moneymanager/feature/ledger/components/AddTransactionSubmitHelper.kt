package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.material3.SnackbarHostState
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.feature.ledger.AddTransactionViewModel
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

    val finalAmount = FinancialMathUtils.parseDecimalInput(amountText)
    if (finalAmount == null || !finalAmount.isFinite() || finalAmount <= 0.0) {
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
                    taxAccountId = selectedTaxAccountId,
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
            if (isSplitEnabled && splitParticipants.isNotEmpty()) {
                val hasExtraCosts = taxAmount > 0.0 || frictionalCost > 0.0
                val totalBill =
                    FinancialMathUtils.roundFiat(finalAmount + taxAmount + frictionalCost)
                val splitCalc = computeSplitShares(totalBill, splitMode, splitParticipants)
                if (!splitCalc.isValid) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Check split amounts: your share and each friend's share must be > 0 and sum to total")
                    }
                    return
                }
                val (myBaseShare, myTaxShare, myFeeShare) = if (hasExtraCosts) {
                    val ratio = (splitCalc.myShare / totalBill).coerceIn(0.0, 1.0)
                    val allocTax = FinancialMathUtils.roundFiat(taxAmount * ratio)
                    val allocFee = FinancialMathUtils.roundFiat(frictionalCost * ratio)
                    val allocBase =
                        FinancialMathUtils.roundFiat(splitCalc.myShare - allocTax - allocFee)
                    if (allocBase <= 0.0) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Your share must be large enough to cover its allocated tax and fee")
                        }
                        return
                    }
                    Triple(allocBase, allocTax, allocFee)
                } else {
                    Triple(splitCalc.myShare, 0.0, 0.0)
                }
                val grossTaxToStore = if (hasExtraCosts) taxAmount else null
                val grossFrictionToStore = if (hasExtraCosts) frictionalCost else null
                onSetSubmitting(true)
                if (prefillJournalId != null) {
                    viewModel.updateSplitExpense(
                        journalId = prefillJournalId,
                        myShare = myBaseShare,
                        friendShares = splitCalc.friendShares,
                        fromAccountId = selectedAssetAccountId,
                        categoryAccountId = selectedExpenseCategoryId,
                        envelopeId = selectedEnvelopeId,
                        description = resolvedDescription,
                        notes = resolvedNotes,
                        linkedAssetId = selectedLinkedAssetId,
                        taxAmount = myTaxShare,
                        frictionalCost = myFeeShare,
                        taxAccountId = selectedTaxAccountId,
                        timestamp = selectedTimestamp,
                        grossTaxAmount = grossTaxToStore,
                        grossFrictionalCost = grossFrictionToStore
                    )
                } else {
                    viewModel.saveSplitExpense(
                        myShare = myBaseShare,
                        friendShares = splitCalc.friendShares,
                        fromAccountId = selectedAssetAccountId,
                        categoryAccountId = selectedExpenseCategoryId,
                        envelopeId = selectedEnvelopeId,
                        description = resolvedDescription,
                        notes = resolvedNotes,
                        linkedAssetId = selectedLinkedAssetId,
                        taxAmount = myTaxShare,
                        frictionalCost = myFeeShare,
                        taxAccountId = selectedTaxAccountId,
                        timestamp = selectedTimestamp,
                        grossTaxAmount = grossTaxToStore,
                        grossFrictionalCost = grossFrictionToStore
                    )
                }
            } else if (isSplitEnabled && splitParticipants.isEmpty()) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Add at least one friend to split, or turn off Split")
                }
                return
            } else if (prefillJournalId != null) {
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
            } else {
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
    val toAccountId: Long?,
    val pendingInheritedTaxProfile: Boolean = false
)

internal fun resolveAppliedTemplate(
    template: TransactionBookmarkEntity,
    currentAmountText: String,
    currentTaxAmount: Double,
    currentShowAdditionalDetails: Boolean,
    activeTaxProfile: TaxProfileModel?
): AppliedTemplateResult {
    var updatedAmountText = currentAmountText
    if (currentAmountText.isBlank() || currentAmountText == "0" || FinancialMathUtils.parseDecimalInput(
            currentAmountText
        ) == null
    ) {
        if (template.amount > 0.0) {
            updatedAmountText = if (template.amount % 1.0 == 0.0) {
                template.amount.toLong().toString()
            } else {
                com.fidluc.moneymanager.core.utils.formatFixed(template.amount, 2)
            }
        }
    }

    val pendingInheritedTaxProfile = template.inheritTaxFromProfile && activeTaxProfile == null
    val effectiveRate = if (template.inheritTaxFromProfile) {
        if (activeTaxProfile == null) {
            0.0
        } else if (template.transactionType.equals("INCOME", ignoreCase = true)) {
            activeTaxProfile.defaultWithholdingRate
        } else {
            activeTaxProfile.defaultIndirectTaxRate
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
        val baseAmt = FinancialMathUtils.parseDecimalInput(updatedAmountText)?.takeIf { it > 0.0 }
            ?: template.amount
        if (baseAmt.isFinite() && baseAmt > 0.0) {
            val isIncomeTemplate = template.transactionType.equals("INCOME", ignoreCase = true)
            updatedTaxAmount = if (isIncomeTemplate) {
                FinancialMathUtils.roundFiat(baseAmt * (effectiveRate / 100.0))
            } else if (effectiveTaxMode.equals("INCLUSIVE", ignoreCase = true)) {
                FinancialMathUtils.extractInclusiveGst(baseAmt, effectiveRate).gstAmount
            } else {
                FinancialMathUtils.calculateGstAddition(baseAmt, effectiveRate).gstAmount
            }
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
        toAccountId = template.toAccountId,
        pendingInheritedTaxProfile = pendingInheritedTaxProfile
    )
}
