package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DetailKeyValueRow
import com.fidluc.moneymanager.core.ui.components.DetailSectionCard
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FixedIncomeCalculator
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

/**
 * Dedicated detail view for Fixed Deposits, Bonds, and SGBs.
 * Displays principal, accrued interest, earning mode (Cumulative vs Periodic Payout),
 * compounding frequency, maturity timeline, and direct liquidation entry point.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FixedIncomeDetailScreen(
    position: InvestmentPositionEntity,
    payoutBankName: String?,
    onNavigateBack: () -> Unit,
    onLiquidateClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onEditClick: (() -> Unit)? = null,
    snackbarHostState: SnackbarHostState? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val dateFormatPattern = LocalDateFormat.current

    val isBond = position.assetType.equals("BOND", ignoreCase = true)
    val isNonCumulativeFd = !isBond && !position.isCumulative
    val principal = remember(position) { position.quantity * position.averageBuyPrice }
    val snapshotNow = remember(position) { System.currentTimeMillis() }
    val accruedInterest = remember(position, snapshotNow) {
        if (isBond || !position.isCumulative) {
            val basePrincipal = if (position.faceValue > 0.0) {
                position.faceValue * position.quantity
            } else {
                principal
            }
            FixedIncomeCalculator.calculateSimpleAccruedInterest(
                principal = basePrincipal,
                annualRatePercent = position.interestRate,
                startDate = position.startDate,
                currentDate = snapshotNow
            )
        } else {
            val compoundingPerYear =
                FixedIncomeCalculator.parseCompoundingPerYear(position.compoundingFrequency)
            FixedIncomeCalculator.calculateAccruedInterest(
                principal = principal,
                annualRatePercent = position.interestRate,
                startDate = position.startDate,
                currentDate = snapshotNow,
                compoundingPerYear = compoundingPerYear
            )
        }
    }
    val currentValue = remember(position, principal, accruedInterest, isBond, isNonCumulativeFd) {
        when {
            isBond && position.currentPrice > 0.0 && position.quantity > 0.0 ->
                position.quantity * position.currentPrice

            isBond || isNonCumulativeFd -> principal
            else -> principal + accruedInterest
        }
    }
    val daysToMaturity = remember(position.maturityDate, snapshotNow) {
        position.maturityDate?.let {
            FixedIncomeCalculator.calculateDaysToMaturity(snapshotNow, it)
        }
    }
    val earningModeLabel = when {
        isBond -> "Periodic Coupon"
        position.isCumulative -> "Cumulative (Compounded)"
        else -> "Periodic Payout"
    }
    val typeLabel = when (position.assetType.uppercase(Locale.US)) {
        "BOND" -> "Bond"
        "SGB" -> "Sovereign Gold Bond"
        else -> "Fixed Deposit"
    }

    AppScreenContainer(
        snackbarHostState = snackbarHostState,
        topBar = {
            DrilldownTopBar(
                title = position.name.ifBlank { position.symbol },
                subtitle = "$typeLabel • ${position.symbol}",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    if (onEditClick != null) {
                        TextButton(onClick = onEditClick) {
                            Text("Edit", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = { onLiquidateClick(position.id) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Liquidate / Settle", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = when {
                            isBond -> "Current Value"
                            isNonCumulativeFd -> "Principal Value"
                            else -> "Principal + Accrued Interest"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatter.formatExact(currentValue),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = finColors.income.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (isBond || isNonCumulativeFd) {
                                    "Est. Periodic Interest: ${formatter.formatExact(accruedInterest)}"
                                } else {
                                    "${formatter.formatSigned(accruedInterest)} accrued"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.income,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (daysToMaturity != null) {
                            val maturityMillis = position.maturityDate
                            val isMatured =
                                maturityMillis != null && maturityMillis <= snapshotNow
                            val matBadge = when {
                                isMatured -> "Matured"
                                daysToMaturity > 0L -> "${daysToMaturity}d to maturity"
                                else -> "Less than 1 day"
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = matBadge,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            DetailSectionCard(
                title = "Instrument Details",
                verticalSpacing = 10
            ) {
                DetailInfoRow("Principal Deposited", formatter.formatExact(principal))
                if (isBond && position.faceValue > 0.0) {
                    DetailInfoRow(
                        "Face Value (per unit)",
                        formatter.formatExact(position.faceValue)
                    )
                    DetailInfoRow(
                        "Units Held",
                        formatter.formatQuantity(position.quantity)
                    )
                }
                DetailInfoRow(
                    if (isBond) "Coupon Rate" else "Annual Interest Rate",
                    if (position.interestRate > 0.0) "${position.interestRate}% p.a." else "Not set"
                )
                DetailInfoRow("Earning Mode", earningModeLabel)
                if (!isBond && position.compoundingFrequency.isNotBlank()) {
                    DetailInfoRow(
                        "Compounding",
                        position.compoundingFrequency.replace("_", " ").lowercase(Locale.US)
                            .replaceFirstChar { it.titlecase(Locale.US) }
                    )
                }
                if (!position.isCumulative && !payoutBankName.isNullOrBlank()) {
                    DetailInfoRow("Interest Payout Bank", payoutBankName)
                }
                DetailInfoRow(
                    "Start Date",
                    DateUtils.formatDate(position.startDate, dateFormatPattern)
                )
                DetailInfoRow(
                    "Maturity Date",
                    position.maturityDate?.let { DateUtils.formatDate(it, dateFormatPattern) }
                        ?: "Not set"
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (position.isCumulative && !isBond) {
                    "Cumulative deposits compound accrued interest into the maturity value. Select Liquidate / Settle to record maturity proceeds or an early break with penalty."
                } else {
                    "Periodic payout deposits and bonds credit coupon/interest payouts separately while principal remains intact until maturity or early redemption."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    DetailKeyValueRow(
        label = label,
        value = value,
        labelStyle = MaterialTheme.typography.bodySmall,
        valueStyle = MaterialTheme.typography.bodySmall,
        valueFontWeight = FontWeight.SemiBold
    )
}
