package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.domain.debt.LoanAmortizationEngine

private val INTEREST_TYPE_OPTIONS = listOf(
    InterestCalculationType.REDUCING.name to "Reducing",
    InterestCalculationType.FLAT.name to "Flat"
)

@Composable
internal fun CapitalizedAssetLoanTermsCard(
    showOptionalLoanTerms: Boolean,
    onToggleShowOptionalLoanTerms: () -> Unit,
    paymentOption: String,
    costText: String,
    frictionalText: String,
    financedText: String,
    loanInterestRateText: String,
    onLoanInterestRateChange: (String) -> Unit,
    loanTenureMonthsText: String,
    onLoanTenureMonthsChange: (String) -> Unit,
    loanInterestTypeName: String,
    onLoanInterestTypeChange: (String) -> Unit,
    loanPaymentDueDayText: String,
    onLoanPaymentDueDayChange: (String) -> Unit,
    loanEmiAmountText: String,
    onLoanEmiAmountChange: (String) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleShowOptionalLoanTerms)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Optional loan details (for EMI schedule)",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Interest rate, tenure, due day, and EMI",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (showOptionalLoanTerms) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (showOptionalLoanTerms) "Collapse loan details" else "Expand loan details"
                )
            }

            if (showOptionalLoanTerms) {
                val principalPreview =
                    remember(paymentOption, costText, frictionalText, financedText) {
                        when (paymentOption) {
                            "LOAN" -> (FinancialMathUtils.parseDecimalInput(costText) ?: 0.0) +
                                    (FinancialMathUtils.parseDecimalInput(frictionalText) ?: 0.0)

                            "SPLIT" -> FinancialMathUtils.parseDecimalInput(financedText) ?: 0.0
                            else -> 0.0
                        }
                    }
                if (principalPreview > 0.0) {
                    Text(
                        text = "Financed Principal: ${formatter.format(principalPreview)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MoneyManagerTextField(
                        value = loanInterestRateText,
                        onValueChange = {
                            onLoanInterestRateChange(
                                NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                            )
                        },
                        label = "Interest Rate (%)",
                        placeholder = "e.g. 9.5",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    MoneyManagerTextField(
                        value = loanTenureMonthsText,
                        onValueChange = { onLoanTenureMonthsChange(it.filter(Char::isDigit)) },
                        label = "Tenure (Months)",
                        placeholder = "e.g. 60",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    INTEREST_TYPE_OPTIONS.forEach { (typeName, label) ->
                        FilterChip(
                            selected = loanInterestTypeName == typeName,
                            onClick = { onLoanInterestTypeChange(typeName) },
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MoneyManagerTextField(
                        value = loanPaymentDueDayText,
                        onValueChange = { onLoanPaymentDueDayChange(it.filter(Char::isDigit)) },
                        label = "EMI Due Day (1-31)",
                        placeholder = "e.g. 5",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    MoneyManagerTextField(
                        value = loanEmiAmountText,
                        onValueChange = {
                            onLoanEmiAmountChange(
                                NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                            )
                        },
                        label = "EMI Amount (Opt.)",
                        placeholder = "Auto / custom",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal
                        ),
                        visualTransformation = rememberCurrencyVisualTransformation(),
                        modifier = Modifier.weight(1f)
                    )
                }

                val emiEstimate = remember(
                    principalPreview,
                    loanInterestRateText,
                    loanTenureMonthsText,
                    loanInterestTypeName
                ) {
                    val rateVal = FinancialMathUtils.parseDecimalInput(loanInterestRateText) ?: 0.0
                    val tenureVal = loanTenureMonthsText.trim().toIntOrNull() ?: 0
                    if (principalPreview > 0.0 && tenureVal > 0 && rateVal >= 0.0 && rateVal.isFinite()) {
                        val interestType =
                            if (loanInterestTypeName == InterestCalculationType.FLAT.name) {
                                InterestCalculationType.FLAT
                            } else {
                                InterestCalculationType.REDUCING
                            }
                        val est = LoanAmortizationEngine.calculateMonthlyEmi(
                            principal = principalPreview,
                            annualInterestRatePercent = rateVal,
                            tenureMonths = tenureVal,
                            interestType = interestType
                        )
                        est to tenureVal
                    } else {
                        null
                    }
                }
                if (emiEstimate != null) {
                    val (estEmi, tenureVal) = emiEstimate
                    Text(
                        text = "Est. Monthly EMI: ${formatter.format(estEmi)} ($tenureVal mo)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
