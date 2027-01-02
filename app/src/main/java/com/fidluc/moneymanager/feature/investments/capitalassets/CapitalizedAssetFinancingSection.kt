package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

private val PAYMENT_OPTIONS = listOf(
    "CASH" to "100% Cash / Bank",
    "LOAN" to "100% Loan / Debt",
    "SPLIT" to "Down Payment + Loan"
)

private data class SplitFinancingSummary(
    val total: Double,
    val discrepancy: Double
)

@Composable
internal fun CapitalizedAssetFinancingSection(
    costText: String,
    frictionalText: String,
    onFrictionalChange: (String) -> Unit,
    isOpeningBalance: Boolean,
    onOpeningBalanceChange: (Boolean) -> Unit,
    paymentOption: String,
    onPaymentOptionChange: (String) -> Unit,
    bankAccounts: List<AccountEntity>,
    selectedBankAccountId: Long?,
    onBankAccountSelect: (Long) -> Unit,
    loanAccounts: List<AccountEntity>,
    selectedLoanAccountId: Long?,
    onLoanAccountSelect: (Long) -> Unit,
    newLoanName: String,
    onNewLoanNameChange: (String) -> Unit,
    downPaymentText: String,
    onDownPaymentChange: (String) -> Unit,
    financedText: String,
    onFinancedChange: (String) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current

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
                Switch(checked = isOpeningBalance, onCheckedChange = onOpeningBalanceChange)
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
                    PAYMENT_OPTIONS.forEach { (opt, label) ->
                        FilterChip(
                            selected = paymentOption == opt,
                            onClick = {
                                onPaymentOptionChange(opt)
                                if (opt == "SPLIT") {
                                    val tot =
                                        (FinancialMathUtils.parseDecimalInput(costText) ?: 0.0) +
                                                (FinancialMathUtils.parseDecimalInput(frictionalText)
                                                    ?: 0.0)
                                    if (tot > 0.0 && downPaymentText.isBlank() && financedText.isBlank()) {
                                        val defaultDp = tot * 0.20
                                        onDownPaymentChange(
                                            FinancialMathUtils.formatEditableAmount(defaultDp)
                                        )
                                        onFinancedChange(
                                            FinancialMathUtils.formatEditableAmount(tot - defaultDp)
                                        )
                                    }
                                }
                            },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                if (paymentOption == "CASH" || paymentOption == "SPLIT") {
                    Text("Bank / Cash Source", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        bankAccounts.forEach { acc ->
                            FilterChip(
                                selected = selectedBankAccountId == acc.id,
                                onClick = { onBankAccountSelect(acc.id) },
                                label = {
                                    Text(
                                        text = acc.name,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                    if (paymentOption == "SPLIT") {
                        MoneyManagerTextField(
                            value = downPaymentText,
                            onValueChange = { newVal ->
                                val clean = NumericInputGrouping.sanitizeDecimalInput(
                                    newVal,
                                    maxDecimals = 2
                                )
                                onDownPaymentChange(clean)
                                val dp = FinancialMathUtils.parseDecimalInput(clean)
                                val tot = (FinancialMathUtils.parseDecimalInput(costText) ?: 0.0) +
                                        (FinancialMathUtils.parseDecimalInput(frictionalText)
                                            ?: 0.0)
                                if (dp != null && tot >= dp) {
                                    onFinancedChange(FinancialMathUtils.formatEditableAmount(tot - dp))
                                }
                            },
                            label = "Down Payment Amount (${formatter.currencySymbol})",
                            placeholder = "e.g. 50,000",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = rememberCurrencyVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (paymentOption == "LOAN" || paymentOption == "SPLIT") {
                    Text("Loan / Debt Obligation", style = MaterialTheme.typography.labelSmall)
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
                                    onClick = { onLoanAccountSelect(acc.id) },
                                    label = {
                                        Text(
                                            text = acc.name,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                        if (selectedLoanAccountId != null && newLoanName.isBlank()) {
                            Text(
                                text = "Heads up: if this loan was already disbursed into your bank account, funding this asset with Loan / Debt will double-count the loan liability. Use 100% Cash / Bank if the money is already in your bank.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    MoneyManagerTextField(
                        value = newLoanName,
                        onValueChange = onNewLoanNameChange,
                        label = if (loanAccounts.isEmpty()) "Lender / Bank Name" else "Or New Lender / Bank Name",
                        placeholder = "e.g. Auto Loan, National Bank",
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (paymentOption == "SPLIT") {
                        MoneyManagerTextField(
                            value = financedText,
                            onValueChange = { newVal ->
                                val clean = NumericInputGrouping.sanitizeDecimalInput(
                                    newVal,
                                    maxDecimals = 2
                                )
                                onFinancedChange(clean)
                                val fin = FinancialMathUtils.parseDecimalInput(clean)
                                val tot = (FinancialMathUtils.parseDecimalInput(costText) ?: 0.0) +
                                        (FinancialMathUtils.parseDecimalInput(frictionalText)
                                            ?: 0.0)
                                if (fin != null && tot >= fin) {
                                    onDownPaymentChange(FinancialMathUtils.formatEditableAmount(tot - fin))
                                }
                            },
                            label = "Financed / Loan Principal (${formatter.currencySymbol})",
                            placeholder = "e.g. 1,50,000",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = rememberCurrencyVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        val (tot, discrepancy) = remember(
                            costText,
                            frictionalText,
                            downPaymentText,
                            financedText
                        ) {
                            val total = (FinancialMathUtils.parseDecimalInput(costText) ?: 0.0) +
                                    (FinancialMathUtils.parseDecimalInput(frictionalText) ?: 0.0)
                            val curSum =
                                (FinancialMathUtils.parseDecimalInput(downPaymentText) ?: 0.0) +
                                        (FinancialMathUtils.parseDecimalInput(financedText) ?: 0.0)
                            SplitFinancingSummary(total, total - curSum)
                        }
                        if (abs(discrepancy) > 0.01) {
                            Text(
                                text = "Financing Discrepancy: ${formatter.format(abs(discrepancy))} ${if (discrepancy > 0) "shortfall" else "excess"}. Total must equal ${
                                    formatter.format(
                                        tot
                                    )
                                }.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.financialColors.expense
                            )
                        }
                    }
                }

                MoneyManagerTextField(
                    value = frictionalText,
                    onValueChange = {
                        onFrictionalChange(
                            NumericInputGrouping.sanitizeDecimalInput(
                                it,
                                maxDecimals = 2
                            )
                        )
                    },
                    label = "Frictional Costs: GST / Registration / Delivery (${formatter.currencySymbol}) (Optional)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = rememberCurrencyVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

