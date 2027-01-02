package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.fidluc.moneymanager.core.utils.FixedIncomeCalculator
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.ui.theme.financialColors

private data class FdMaturityPreview(
    val principal: Double,
    val rate: Double,
    val maturityAmount: Double,
    val interestEarned: Double
)

private data class BondCouponPreview(
    val totalFaceValue: Double,
    val couponRate: Double,
    val semiAnnualCoupon: Double
)

@Composable
internal fun FixedDepositFieldsSection(
    buyPriceText: String,
    onBuyPriceChange: (String) -> Unit,
    interestRateText: String,
    onInterestRateChange: (String) -> Unit,
    tenureMonthsText: String,
    onTenureMonthsChange: (String) -> Unit,
    compoundingFrequency: String,
    onCompoundingFrequencyChange: (String) -> Unit,
    compoundingOptions: List<String>,
    isCumulative: Boolean,
    onIsCumulativeChange: (Boolean) -> Unit,
    bankAccounts: List<AccountEntity>,
    selectedPayoutBankAccountId: Long?,
    onSelectPayoutBankAccount: (Long) -> Unit,
    isEditMode: Boolean = false
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val currencyVisualTransformation = rememberCurrencyVisualTransformation()

    MoneyManagerTextField(
        value = buyPriceText,
        onValueChange = {
            if (!isEditMode) {
                onBuyPriceChange(NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2))
            }
        },
        readOnly = isEditMode,
        label = "Principal Amount (${formatter.currencySymbol})",
        placeholder = "e.g. 100,000",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        visualTransformation = currencyVisualTransformation,
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MoneyManagerTextField(
            value = interestRateText,
            onValueChange = onInterestRateChange,
            label = "Interest Rate (% p.a.)",
            placeholder = "e.g. 7.1",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        MoneyManagerTextField(
            value = tenureMonthsText,
            onValueChange = onTenureMonthsChange,
            label = "Tenure (Months)",
            placeholder = "e.g. 12",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Compounding Frequency",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            compoundingOptions.forEach { opt ->
                FilterChip(
                    selected = compoundingFrequency == opt,
                    onClick = { onCompoundingFrequencyChange(opt) },
                    label = { Text(opt.replace("_", " "), fontSize = 11.sp) }
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Earnings Mode",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = isCumulative,
                onClick = { onIsCumulativeChange(true) },
                label = {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Cumulative",
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = !isCumulative,
                onClick = { onIsCumulativeChange(false) },
                label = {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Periodic Payout",
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (!isCumulative && bankAccounts.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Interest Payout Bank Account",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                bankAccounts.forEach { acc ->
                    FilterChip(
                        selected = selectedPayoutBankAccountId == acc.id,
                        onClick = { onSelectPayoutBankAccount(acc.id) },
                        label = { Text(acc.name, fontSize = 12.sp) }
                    )
                }
            }
        }
    }

    val (principal, rate, maturityAmt, interestEarned) = remember(
        buyPriceText,
        interestRateText,
        tenureMonthsText,
        compoundingFrequency
    ) {
        val p = FinancialMathUtils.parseDecimalInput(buyPriceText) ?: 0.0
        val r = FinancialMathUtils.parseDecimalInput(interestRateText) ?: 0.0
        val tenure = tenureMonthsText.toIntOrNull() ?: 12
        val compoundingPerYear = when (compoundingFrequency) {
            "MONTHLY" -> 12
            "QUARTERLY" -> 4
            "SEMI_ANNUAL" -> 2
            "ANNUAL" -> 1
            else -> 4
        }
        val m = FixedIncomeCalculator.calculateFDMaturityAmount(p, r, tenure, compoundingPerYear)
        FdMaturityPreview(p, r, m, (m - p).coerceAtLeast(0.0))
    }

    if (principal > 0.0 && rate > 0.0) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = finColors.gold.copy(alpha = 0.12f)),
            border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Maturity Calculation Preview",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Principal Deposited:", style = MaterialTheme.typography.bodySmall)
                    Text(
                        formatter.format(principal),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Total Estimated Interest:", style = MaterialTheme.typography.bodySmall)
                    Text(
                        formatter.formatSigned(interestEarned),
                        fontWeight = FontWeight.Bold,
                        color = finColors.income,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Maturity Value:",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        formatter.format(maturityAmt),
                        fontWeight = FontWeight.Bold,
                        color = finColors.gold,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
internal fun BondFieldsSection(
    faceValueText: String,
    onFaceValueChange: (String) -> Unit,
    interestRateText: String,
    onInterestRateChange: (String) -> Unit,
    quantityText: String,
    onQuantityChange: (String) -> Unit,
    buyPriceText: String,
    onBuyPriceChange: (String) -> Unit,
    tenureMonthsText: String,
    onTenureMonthsChange: (String) -> Unit,
    isEditMode: Boolean = false
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val currencyVisualTransformation = rememberCurrencyVisualTransformation()

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MoneyManagerTextField(
            value = faceValueText,
            onValueChange = {
                onFaceValueChange(NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2))
            },
            label = "Face Value (${formatter.currencySymbol})",
            placeholder = "e.g. 1,000",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = currencyVisualTransformation,
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        MoneyManagerTextField(
            value = interestRateText,
            onValueChange = onInterestRateChange,
            label = "Coupon (% p.a.)",
            placeholder = "e.g. 2.5",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MoneyManagerTextField(
            value = quantityText,
            onValueChange = {
                if (!isEditMode) {
                    onQuantityChange(NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 4))
                }
            },
            readOnly = isEditMode,
            label = "Quantity / Units",
            placeholder = "e.g. 10",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = currencyVisualTransformation,
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        MoneyManagerTextField(
            value = buyPriceText,
            onValueChange = {
                if (!isEditMode) {
                    onBuyPriceChange(NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 4))
                }
            },
            readOnly = isEditMode,
            label = "Purchase Price (${formatter.currencySymbol})",
            placeholder = "e.g. 1,000",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = currencyVisualTransformation,
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }

    MoneyManagerTextField(
        value = tenureMonthsText,
        onValueChange = onTenureMonthsChange,
        label = "Remaining Tenure (Months)",
        placeholder = "e.g. 96",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    val (totalFaceValue, couponRate, semiAnnualCoupon) = remember(
        faceValueText,
        quantityText,
        interestRateText
    ) {
        val faceVal = FinancialMathUtils.parseDecimalInput(faceValueText) ?: 1000.0
        val bondQty = FinancialMathUtils.parseDecimalInput(quantityText) ?: 1.0
        val rate = FinancialMathUtils.parseDecimalInput(interestRateText) ?: 0.0
        val totalFace = faceVal * bondQty
        val coupon = FixedIncomeCalculator.calculateBondCoupon(totalFace, rate, 2)
        BondCouponPreview(totalFace, rate, coupon)
    }

    if (totalFaceValue > 0.0 && couponRate > 0.0) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = finColors.walletBlue.copy(alpha = 0.10f)),
            border = BorderStroke(1.dp, finColors.walletBlue.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Semi-Annual Coupon Preview",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Total Face Value:", style = MaterialTheme.typography.bodySmall)
                    Text(
                        formatter.format(totalFaceValue),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Semi-Annual Payout (every 6 mos):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        formatter.format(semiAnnualCoupon),
                        fontWeight = FontWeight.Bold,
                        color = finColors.income,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
