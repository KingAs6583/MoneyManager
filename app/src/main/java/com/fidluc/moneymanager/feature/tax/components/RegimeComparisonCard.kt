package com.fidluc.moneymanager.feature.tax.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.feature.tax.RegimeComparisonUiState
import com.fidluc.moneymanager.feature.tax.engine.TaxAssessmentResult
import com.fidluc.moneymanager.feature.tax.engine.TaxRegime
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun RegimeComparisonCard(
    state: RegimeComparisonUiState,
    onSelectRegime: (TaxRegime) -> Unit,
    onOpenDeductionsEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val comparison = state.comparison ?: return

    val newRes = comparison.newRegime
    val oldRes = comparison.oldRegime
    val recommended = comparison.recommendedRegime
    val savings = comparison.taxSavings

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TAX PROFILE COMPARISON & SAVINGS",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Recommendation Badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = finColors.income.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, finColors.income.copy(alpha = 0.35f))
                ) {
                    val recName = if (comparison.recommendedProfileName.isNotBlank()) {
                        comparison.recommendedProfileName.split(" ").firstOrNull()
                            ?: comparison.recommendedProfileName
                    } else {
                        recommended.displayName.substringBefore(" ")
                    }
                    Text(
                        text = if (savings > 0) "$recName saves ${formatter.format(savings)}" else "Both Equal",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = finColors.income,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Side-by-side Regime Columns
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left: Active Profile Column
                val activeTitle = comparison.activeProfileName.ifBlank { "Active Profile" }
                val activeSubtitle =
                    if (newRes.standardDeduction > 0) "Std Ded ${formatter.formatOverview(newRes.standardDeduction)}" else "Active Profile"
                RegimeSubCard(
                    title = activeTitle,
                    subtitle = activeSubtitle,
                    result = newRes,
                    isSelected = state.selectedRegime == TaxRegime.NEW,
                    isRecommended = recommended == TaxRegime.NEW,
                    onClick = { onSelectRegime(TaxRegime.NEW) },
                    modifier = Modifier.weight(1f)
                )

                // Right: Comparison Profile Column
                val compTitle = comparison.comparisonProfileName.ifBlank { "Comparison Profile" }
                val compSubtitle =
                    if (oldRes.allowableDeductions > 0) "With Deductions" else if (oldRes.standardDeduction > 0) "Std Ded ${
                        formatter.formatOverview(oldRes.standardDeduction)
                    }" else "Benchmark"
                RegimeSubCard(
                    title = compTitle,
                    subtitle = compSubtitle,
                    result = oldRes,
                    isSelected = state.selectedRegime == TaxRegime.OLD,
                    isRecommended = recommended == TaxRegime.OLD,
                    onClick = { onSelectRegime(TaxRegime.OLD) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(10.dp))

            // Active Deductions Summary & Edit Action
            val isIndianProfile =
                newRes.profileId.startsWith("in_") || oldRes.profileId.startsWith("in_")
            val deductionsTitle =
                if (isIndianProfile) "Chapter VI-A Deductions" else "Allowable Deductions & Reliefs"
            val deductionsSub = if (isIndianProfile) {
                "80C, 80D, 24b: ${formatter.format(state.deductions.totalAllowable)}"
            } else {
                "Eligible Relief: ${formatter.format(state.deductions.totalUncapped())}"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = deductionsTitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = deductionsSub,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                OutlinedButton(
                    onClick = onOpenDeductionsEditor,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Adjust Deductions",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Adjust",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun RegimeSubCard(
    title: String,
    subtitle: String,
    result: TaxAssessmentResult,
    isSelected: Boolean,
    isRecommended: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isRecommended -> finColors.income.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    }

    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Selected Regime",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Tax Liability",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatter.format(result.totalTaxLiability),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (result.totalTaxLiability == 0.0) finColors.income else MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Taxable: ${formatter.format(result.netTaxableNormalIncome)}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Std Ded: ${formatter.format(result.standardDeduction)}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
