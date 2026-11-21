package com.fidluc.moneymanager.feature.investments

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.SinkingFundCalculator
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Dedicated full-screen destination for capitalizing physical property, vehicles, and bullion assets.
 * Eliminates soft-keyboard jitter, flickering, and accidental dismissals inherent to modal bottom sheets.
 * Supports Down Payment + Loan financing splits and Sinking Fund envelope linking.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCapitalizedAssetScreen(
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    bankAccounts: List<AccountEntity> = emptyList(),
    loanAccounts: List<AccountEntity> = emptyList(),
    envelopes: List<EnvelopeEntity> = emptyList(),
    initialName: String = "",
    initialCost: Double? = null,
    initialNotes: String = "",
    initialIncludeInNetWorth: Boolean = true,
    assetId: Long? = null,
    existingAsset: AssetHoldingEntity? = null,
    onUpdate: ((
        name: String,
        category: AssetCategory,
        salvageValue: Double,
        usefulLifeMonths: Int,
        depreciationMethod: DepreciationMethod,
        quantity: Double,
        unit: String,
        purity: String,
        includeInNetWorth: Boolean,
        reserveEnvelopeId: Long?,
        notes: String
    ) -> Unit)? = null,
    onConfirm: (
        name: String,
        category: AssetCategory,
        baseCost: Double,
        frictionalCost: Double,
        amortizationMonths: Int,
        salvageValue: Double,
        quantity: Double,
        quantityUnit: String,
        purityKarats: String,
        includeInNetWorth: Boolean,
        reserveEnvelopeId: Long?,
        isOpeningBalance: Boolean,
        downPaymentAmount: Double,
        downPaymentAccountId: Long?,
        financedAmount: Double,
        loanAccountId: Long?,
        loanCounterpartyName: String,
        depreciationMethod: DepreciationMethod,
        expectedReturnRate: Double,
        opportunityCostRate: Double,
        notes: String
    ) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isEditMode = assetId != null && assetId > 0L

    var name by remember { mutableStateOf(initialName) }
    var selectedCategory by remember { mutableStateOf(AssetCategory.ELECTRONICS) }
    var costText by remember {
        mutableStateOf(
            if (initialCost != null && initialCost > 0.0) {
                if (initialCost % 1.0 == 0.0) initialCost.toLong()
                    .toString() else initialCost.toString()
            } else ""
        )
    }
    var frictionalText by remember { mutableStateOf("") }
    var salvageText by remember { mutableStateOf("") }
    var monthsText by remember { mutableStateOf("36") }
    var selectedDepreciationMethod by remember { mutableStateOf(DepreciationMethod.STRAIGHT_LINE) }
    var expectedReturnRateText by remember { mutableStateOf("12.0") }
    var opportunityCostRateText by remember { mutableStateOf("6.0") }
    var quantityText by remember { mutableStateOf("1.0") }
    var unitText by remember { mutableStateOf("Units") }
    var purityText by remember { mutableStateOf("") }
    var includeInNetWorth by remember { mutableStateOf(initialIncludeInNetWorth) }
    var notes by remember { mutableStateOf(initialNotes) }
    var showQuantityDetails by remember { mutableStateOf(false) }

    // Financing & Sinking Fund states
    var isOpeningBalance by remember {
        mutableStateOf(initialCost != null && initialCost > 0.0)
    }
    var paymentOption by remember { mutableStateOf("CASH") } // "CASH", "LOAN", "SPLIT"
    var selectedBankAccountId by remember { mutableStateOf(bankAccounts.firstOrNull()?.id) }
    var selectedLoanAccountId by remember { mutableStateOf(loanAccounts.firstOrNull()?.id) }
    var newLoanName by remember { mutableStateOf("") }
    var downPaymentText by remember { mutableStateOf("") }
    var financedText by remember { mutableStateOf("") }
    var enableSinkingFund by remember { mutableStateOf(false) }
    var selectedEnvelopeId by remember { mutableStateOf(envelopes.firstOrNull()?.id) }

    LaunchedEffect(existingAsset) {
        existingAsset?.let { asset ->
            name = asset.assetName
            selectedCategory = asset.category
            costText = if (asset.purchaseCost % 1.0 == 0.0) asset.purchaseCost.toLong()
                .toString() else asset.purchaseCost.toString()
            frictionalText = if (asset.frictionalCost > 0.0) asset.frictionalCost.toString() else ""
            salvageText = if (asset.salvageValue > 0.0) asset.salvageValue.toString() else ""
            monthsText = asset.usefulLifeMonths.toString()
            selectedDepreciationMethod = asset.depreciationMethod
            expectedReturnRateText = asset.expectedReturnRate.toString()
            opportunityCostRateText = asset.opportunityCostRate.toString()
            quantityText = asset.quantity.toString()
            unitText = asset.unit
            purityText = asset.purity
            includeInNetWorth = asset.includeInNetWorth
            notes = asset.notes
            if (asset.reserveEnvelopeId != null) {
                enableSinkingFund = true
                selectedEnvelopeId = asset.reserveEnvelopeId
            }
        }
    }

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = if (isEditMode) "Edit Physical Asset" else "Capitalize Physical Asset",
                onDismiss = onNavigateBack
            )
        },
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Asset Category Selector Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Asset Category",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AssetCategory.entries, key = { it.name }) { category ->
                        val isSelected = category == selectedCategory
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedCategory = category
                                if (category == AssetCategory.GOLD) {
                                    unitText = "Grams"
                                    purityText = "24K"
                                    showQuantityDetails = true
                                }
                            },
                            label = { Text(category.name.replace("_", " ")) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (category == AssetCategory.GOLD) finColors.gold.copy(
                                    alpha = 0.2f
                                ) else MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = if (category == AssetCategory.GOLD) finColors.gold else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            MoneyManagerTextField(
                value = name,
                onValueChange = { name = it },
                label = "Asset Name",
                placeholder = "e.g. MacBook, Gold, Property",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            MoneyManagerTextField(
                value = costText,
                onValueChange = { if (!isEditMode) costText = it },
                readOnly = isEditMode,
                label = "Purchase Cost (${formatter.currencySymbol})",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                supportingText = if (isEditMode) {
                    {
                        Text(
                            "Purchase cost is locked to preserve double-entry balance.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else null,
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedCategory == AssetCategory.GOLD) {
                val cost = costText.toDoubleOrNull() ?: 0.0
                val qty = quantityText.toDoubleOrNull() ?: 1.0
                val calculatedRate = if (qty > 0) cost / qty else 0.0
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Bullion & Precious Metals do not depreciate (The Gold Rule).",
                        style = MaterialTheme.typography.bodySmall,
                        color = finColors.gold,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (cost > 0.0 && qty > 0.0) {
                        Text(
                            text = "Initial Valuation: ${formatter.format(calculatedRate)} / $unitText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                MoneyManagerTextField(
                    value = monthsText,
                    onValueChange = { monthsText = it },
                    label = "Amortization Period (Months)",
                    placeholder = "Lifespan in months (e.g. 36)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                MoneyManagerTextField(
                    value = salvageText,
                    onValueChange = { salvageText = it },
                    label = "Salvage / Scrap Value (${formatter.currencySymbol}) (Optional)",
                    placeholder = "e.g. 0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Depreciation & Sinking Fund Hedging Method Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Depreciation & Replacement Method",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            DepreciationMethod.STRAIGHT_LINE to "Straight Line (SLM)",
                            DepreciationMethod.SINKING_FUND to "Sinking Fund (SIP Hedge)",
                            DepreciationMethod.REDUCING_BALANCE to "Reducing Balance",
                            DepreciationMethod.ANNUITY to "Annuity Method (TCO)"
                        ).forEach { (method, label) ->
                            FilterChip(
                                selected = selectedDepreciationMethod == method,
                                onClick = { selectedDepreciationMethod = method },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }

                // Sinking Fund Compounding Calculator Preview
                if (selectedDepreciationMethod == DepreciationMethod.SINKING_FUND) {
                    val cost = costText.toDoubleOrNull() ?: 0.0
                    val salvage = salvageText.toDoubleOrNull() ?: 0.0
                    val months = monthsText.toIntOrNull() ?: 36
                    val returnRate = expectedReturnRateText.toDoubleOrNull() ?: 12.0
                    val slmDeposit = if (months > 0) (cost - salvage) / months else 0.0
                    val sfmDeposit = SinkingFundCalculator.calculateMonthlySinkingDeposit(
                        cost = cost,
                        salvage = salvage,
                        usefulLifeMonths = months,
                        annualReturnPercent = returnRate
                    )
                    val totalInvested = sfmDeposit * months
                    val marketCompoundingGain = (cost - salvage) - totalInvested

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MoneyManagerTextField(
                            value = expectedReturnRateText,
                            onValueChange = { expectedReturnRateText = it },
                            label = "Expected SIP Return Rate (% p.a.)",
                            placeholder = "e.g. 12.0",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = finColors.walletBlue.copy(alpha = 0.10f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Sinking Fund SIP Hedging Engine",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.walletBlue
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Instead of losing ${formatter.format(slmDeposit)}/mo to passive depreciation, invest ${
                                        formatter.format(
                                            sfmDeposit
                                        )
                                    }/mo in an equity/MF SIP.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Market compounding pays the remaining ${
                                        formatter.format(
                                            marketCompoundingGain.coerceAtLeast(0.0)
                                        )
                                    } to accumulate replacement cost!",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = finColors.income
                                )
                            }
                        }
                    }
                }

                // Annuity Method Opportunity Cost Preview
                if (selectedDepreciationMethod == DepreciationMethod.ANNUITY) {
                    val cost = costText.toDoubleOrNull() ?: 0.0
                    val salvage = salvageText.toDoubleOrNull() ?: 0.0
                    val months = monthsText.toIntOrNull() ?: 36
                    val oppRate = opportunityCostRateText.toDoubleOrNull() ?: 6.0
                    val monthlyDep = if (months > 0) (cost - salvage) / months else 0.0
                    val (monthlyOppCost, trueCost) = SinkingFundCalculator.calculateTrueCostOfOwnership(
                        currentBookValue = cost,
                        monthlyDepreciation = monthlyDep,
                        annualOpportunityRate = oppRate
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MoneyManagerTextField(
                            value = opportunityCostRateText,
                            onValueChange = { opportunityCostRateText = it },
                            label = "Capital Opportunity Rate (% p.a.)",
                            placeholder = "e.g. 6.0",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "True Cost of Ownership (Annuity Method)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Monthly Depreciation: ${formatter.format(monthlyDep)} + Opportunity Cost: ${
                                        formatter.format(
                                            monthlyOppCost
                                        )
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "True Economic Cost: ${formatter.format(trueCost)} / month",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.expense
                                )
                            }
                        }
                    }
                }
            }

            // Collapsible Section: Quantity, Unit & Purity (for Gold, Land, Bullion, Stock Items)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showQuantityDetails = !showQuantityDetails }
                    .padding(vertical = 4.dp)
            ) {
                Text(
                    text = if (showQuantityDetails) "- Hide Quantity & Unit Details" else "+ Add Quantity, Unit & Purity",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(visible = showQuantityDetails) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MoneyManagerTextField(
                            value = quantityText,
                            onValueChange = { quantityText = it },
                            label = "Quantity",
                            placeholder = "1.0",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        MoneyManagerTextField(
                            value = unitText,
                            onValueChange = { unitText = it },
                            label = "Unit",
                            placeholder = "Grams / Sq.Ft / Units",
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    MoneyManagerTextField(
                        value = purityText,
                        onValueChange = { purityText = it },
                        label = "Purity / Grade (Optional)",
                        placeholder = "e.g. 24K Gold / 999 Fine",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Financing & Payment Source Section (Creation only)
            if (!isEditMode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Pre-Owned / Opening Balance",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "Already owned before app. Zero cash outflow from accounts.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isOpeningBalance,
                                onCheckedChange = { isOpeningBalance = it }
                            )
                        }

                        if (!isOpeningBalance) {
                            Text(
                                "Payment / Financing Method",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                listOf(
                                    "CASH" to "100% Cash / Bank",
                                    "LOAN" to "100% Loan / Debt",
                                    "SPLIT" to "Down Payment + Loan"
                                ).forEach { (opt, label) ->
                                    FilterChip(
                                        selected = paymentOption == opt,
                                        onClick = { paymentOption = opt },
                                        label = { Text(label, fontSize = 12.sp) }
                                    )
                                }
                            }

                            if (paymentOption == "CASH" || paymentOption == "SPLIT") {
                                Text(
                                    "Bank / Cash Source",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    bankAccounts.forEach { acc ->
                                        FilterChip(
                                            selected = selectedBankAccountId == acc.id,
                                            onClick = { selectedBankAccountId = acc.id },
                                            label = { Text(acc.name, fontSize = 12.sp) }
                                        )
                                    }
                                }
                                if (paymentOption == "SPLIT") {
                                    MoneyManagerTextField(
                                        value = downPaymentText,
                                        onValueChange = { downPaymentText = it },
                                        label = "Down Payment Amount (${formatter.currencySymbol})",
                                        placeholder = "e.g. 50000",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            if (paymentOption == "LOAN" || paymentOption == "SPLIT") {
                                Text(
                                    "Loan / Debt Obligation",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                if (loanAccounts.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        loanAccounts.forEach { acc ->
                                            FilterChip(
                                                selected = selectedLoanAccountId == acc.id,
                                                onClick = { selectedLoanAccountId = acc.id },
                                                label = { Text(acc.name, fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                }
                                MoneyManagerTextField(
                                    value = newLoanName,
                                    onValueChange = { newLoanName = it },
                                    label = if (loanAccounts.isEmpty()) "Lender / Bank Name" else "Or New Lender / Bank Name",
                                    placeholder = "e.g. Auto Loan, SBI",
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (paymentOption == "SPLIT") {
                                    MoneyManagerTextField(
                                        value = financedText,
                                        onValueChange = { financedText = it },
                                        label = "Financed / Loan Principal (${formatter.currencySymbol})",
                                        placeholder = "e.g. 150000",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            MoneyManagerTextField(
                                value = frictionalText,
                                onValueChange = { frictionalText = it },
                                label = "Frictional Costs: GST / Registration / Delivery (${formatter.currencySymbol}) (Optional)",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Sinking Fund Replacement Reserve Section
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Replacement Sinking Fund",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "Auto-reserve cash into an envelope as monthly depreciation occurs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enableSinkingFund,
                            onCheckedChange = { enableSinkingFund = it }
                        )
                    }

                    if (enableSinkingFund) {
                        Text(
                            "Target Replacement Envelope",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            envelopes.forEach { env ->
                                FilterChip(
                                    selected = selectedEnvelopeId == env.id,
                                    onClick = { selectedEnvelopeId = env.id },
                                    label = { Text(env.name, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Include in Net Worth",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Include this asset's book value in Net Worth totals",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = includeInNetWorth,
                    onCheckedChange = { includeInNetWorth = it }
                )
            }

            MoneyManagerTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes & Description (Optional)",
                placeholder = "e.g. Serial number, warranty info, purchase context",
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val salvage = salvageText.toDoubleOrNull() ?: 0.0
                    val months =
                        if (selectedCategory == AssetCategory.GOLD) 0 else (monthsText.toIntOrNull()
                            ?: 36)
                    val qty = quantityText.toDoubleOrNull() ?: 1.0

                    if (isEditMode) {
                        if (name.isNotBlank()) {
                            onUpdate?.invoke(
                                name,
                                selectedCategory,
                                salvage,
                                months,
                                selectedDepreciationMethod,
                                qty,
                                unitText.ifBlank { "Units" },
                                purityText,
                                includeInNetWorth,
                                if (enableSinkingFund) selectedEnvelopeId else null,
                                notes
                            )
                        }
                        return@Button
                    }

                    val cost = costText.toDoubleOrNull() ?: 0.0
                    val frictional = frictionalText.toDoubleOrNull() ?: 0.0
                    val downPayment = when (paymentOption) {
                        "CASH" -> cost + frictional
                        "LOAN" -> 0.0
                        "SPLIT" -> downPaymentText.toDoubleOrNull() ?: (cost + frictional)
                        else -> cost + frictional
                    }
                    val financed = when (paymentOption) {
                        "CASH" -> 0.0
                        "LOAN" -> cost + frictional
                        "SPLIT" -> financedText.toDoubleOrNull() ?: 0.0
                        else -> 0.0
                    }

                    if (name.isNotBlank() && cost > 0.0) {
                        onConfirm(
                            name,
                            selectedCategory,
                            cost,
                            frictional,
                            months,
                            salvage,
                            qty,
                            unitText.ifBlank { "Units" },
                            purityText,
                            includeInNetWorth,
                            if (enableSinkingFund) selectedEnvelopeId else null,
                            isOpeningBalance,
                            downPayment,
                            if (isOpeningBalance || paymentOption == "LOAN") null else selectedBankAccountId,
                            financed,
                            if (isOpeningBalance || paymentOption == "CASH") null else selectedLoanAccountId,
                            newLoanName,
                            selectedDepreciationMethod,
                            expectedReturnRateText.toDoubleOrNull() ?: 12.0,
                            opportunityCostRateText.toDoubleOrNull() ?: 6.0,
                            notes
                        )
                    }
                },
                enabled = name.isNotBlank() && (isEditMode || (costText.toDoubleOrNull()
                    ?: 0.0) > 0.0),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (isEditMode) "Save Changes" else "Capitalize Physical Asset",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
