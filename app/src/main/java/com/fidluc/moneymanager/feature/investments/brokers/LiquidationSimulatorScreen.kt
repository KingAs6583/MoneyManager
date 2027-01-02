package com.fidluc.moneymanager.feature.investments.brokers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.InlineDisclaimerStrip
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.domain.investment.GainTerm
import com.fidluc.moneymanager.domain.investment.HoldingSimulationRow
import com.fidluc.moneymanager.domain.investment.LiquidationSimulationResult
import com.fidluc.moneymanager.domain.investment.LiquidationSimulator
import com.fidluc.moneymanager.domain.investment.SimulatorAssumptions
import com.fidluc.moneymanager.ui.theme.financialColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidationSimulatorScreen(
    modifier: Modifier = Modifier,
    viewModel: BrokerDetailViewModel,
    onNavigateBack: () -> Unit
) {
    val summaryState by viewModel.summaryUiState.collectAsStateWithLifecycle()
    val holdings by viewModel.holdingsUiState.collectAsStateWithLifecycle()
    val trades by viewModel.tradesUiState.collectAsStateWithLifecycle()

    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var assumptions by remember { mutableStateOf(SimulatorAssumptions()) }
    var dpInput by remember { mutableStateOf(SimulatorAssumptions.DEFAULT_DP_CHARGE_PER_SCRIP.toString()) }
    var stcgInput by remember { mutableStateOf(SimulatorAssumptions.DEFAULT_STCG_TAX_RATE_PCT.toString()) }
    var ltcgInput by remember { mutableStateOf(SimulatorAssumptions.DEFAULT_LTCG_TAX_RATE_PCT.toString()) }
    var ltcgExemptionInput by remember {
        mutableStateOf(
            SimulatorAssumptions.DEFAULT_LTCG_EXEMPTION_AMOUNT.toLong().toString()
        )
    }
    var dpError by remember { mutableStateOf(false) }
    var stcgError by remember { mutableStateOf(false) }
    var ltcgError by remember { mutableStateOf(false) }
    var ltcgExemptionError by remember { mutableStateOf(false) }
    var excludedSymbols by remember { mutableStateOf<Set<String>>(emptySet()) }
    var termOverrides by remember { mutableStateOf<Map<String, GainTerm>>(emptyMap()) }
    var assumptionsExpanded by remember { mutableStateOf(false) }

    val result = remember(holdings, trades, assumptions, excludedSymbols, termOverrides) {
        LiquidationSimulator.simulate(
            holdings = holdings,
            trades = trades,
            assumptions = assumptions,
            excludedSymbols = excludedSymbols,
            termOverrides = termOverrides
        )
    }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = "Exit Simulator",
                subtitle = summaryState.account?.name ?: "Brokerage Account",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true
            )
        },
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        if (summaryState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@AppScreenContainer
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = screenListContentPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hero_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ESTIMATED IN-HAND CASH",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = formatter.format(result.netInHandValue),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income
                        )
                        Text(
                            text = "Gross ${formatter.format(result.grossMarketValue)} · -${
                                formatter.format(
                                    result.totalSellCharges + result.totalTax
                                )
                            } est. exit",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        InlineDisclaimerStrip(
                            text = "Simulation only — does not record trades or alter ledger balances. Wallet cash excluded."
                        )
                    }
                }
            }

            item(key = "breakdown_card") {
                DeductionBreakdownCard(result = result)
            }

            item(key = "assumptions_card") {
                AssumptionsCard(
                    expanded = assumptionsExpanded,
                    onToggleExpanded = { assumptionsExpanded = !assumptionsExpanded },
                    assumptions = assumptions,
                    dpInput = dpInput,
                    stcgInput = stcgInput,
                    ltcgInput = ltcgInput,
                    ltcgExemptionInput = ltcgExemptionInput,
                    dpError = dpError,
                    stcgError = stcgError,
                    ltcgError = ltcgError,
                    ltcgExemptionError = ltcgExemptionError,
                    onDpChange = { raw ->
                        dpInput = raw
                        val parsed = FinancialMathUtils.parseDecimalInput(raw)
                        if (parsed != null && parsed.isFinite() && parsed >= 0.0) {
                            dpError = false
                            assumptions = assumptions.copy(dpChargePerScrip = parsed)
                        } else {
                            dpError = true
                        }
                    },
                    onStcgChange = { raw ->
                        stcgInput = raw
                        val parsed = FinancialMathUtils.parseDecimalInput(raw)
                        if (parsed != null && parsed.isFinite() && parsed >= 0.0) {
                            stcgError = false
                            assumptions = assumptions.copy(stcgTaxRatePct = parsed)
                        } else {
                            stcgError = true
                        }
                    },
                    onLtcgChange = { raw ->
                        ltcgInput = raw
                        val parsed = FinancialMathUtils.parseDecimalInput(raw)
                        if (parsed != null && parsed.isFinite() && parsed >= 0.0) {
                            ltcgError = false
                            assumptions = assumptions.copy(ltcgTaxRatePct = parsed)
                        } else {
                            ltcgError = true
                        }
                    },
                    onLtcgExemptionChange = { raw ->
                        ltcgExemptionInput = raw
                        val parsed = FinancialMathUtils.parseDecimalInput(raw)
                        if (parsed != null && parsed.isFinite() && parsed >= 0.0) {
                            ltcgExemptionError = false
                            assumptions = assumptions.copy(ltcgExemptionAmount = parsed)
                        } else {
                            ltcgExemptionError = true
                        }
                    },
                    onToggleExemption = { enabled ->
                        assumptions = assumptions.copy(applyLtcgExemption = enabled)
                    },
                    onResetDefaults = {
                        assumptions = SimulatorAssumptions()
                        dpInput = SimulatorAssumptions.DEFAULT_DP_CHARGE_PER_SCRIP.toString()
                        stcgInput = SimulatorAssumptions.DEFAULT_STCG_TAX_RATE_PCT.toString()
                        ltcgInput = SimulatorAssumptions.DEFAULT_LTCG_TAX_RATE_PCT.toString()
                        ltcgExemptionInput =
                            SimulatorAssumptions.DEFAULT_LTCG_EXEMPTION_AMOUNT.toLong().toString()
                        dpError = false
                        stcgError = false
                        ltcgError = false
                        ltcgExemptionError = false
                    }
                )
            }

            item(key = "holdings_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "HOLDINGS (${result.includedCount}/${result.rows.size} INCLUDED)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "Tap STCG/LTCG to override",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (result.rows.isEmpty()) {
                item(key = "empty_holdings") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Text(
                            text = "No active stock, ETF, or mutual fund holdings in this broker account to simulate.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(
                    items = result.rows,
                    key = { LiquidationSimulator.holdingKey(it.symbol, it.assetType) },
                    contentType = { "liquidation_row" }
                ) { row ->
                    val symbolKey = LiquidationSimulator.holdingKey(row.symbol, row.assetType)
                    HoldingSimulationItem(
                        row = row,
                        onToggleIncluded = { included ->
                            excludedSymbols = if (included) {
                                excludedSymbols - symbolKey
                            } else {
                                excludedSymbols + symbolKey
                            }
                        },
                        onToggleGainTerm = {
                            val next =
                                if (row.gainTerm == GainTerm.STCG) GainTerm.LTCG else GainTerm.STCG
                            termOverrides = termOverrides + (symbolKey to next)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DeductionBreakdownCard(
    result: LiquidationSimulationResult
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Deduction Breakdown",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            BreakdownRow(
                label = "Gross Holdings Value",
                value = formatter.format(result.grossMarketValue),
                valueColor = MaterialTheme.colorScheme.onSurface
            )
            BreakdownRow(
                label = "Est. Sell Charges & DP",
                value = "-${formatter.format(result.totalSellCharges)}",
                valueColor = finColors.expense,
                subLabel = "Brokerage ${formatter.format(result.totalBrokerage)} · STT ${
                    formatter.format(
                        result.totalStt
                    )
                } · Exch/SEBI ${formatter.format(result.totalExchangeAndSebi)} · GST ${
                    formatter.format(
                        result.totalGst
                    )
                } · DP ${formatter.format(result.totalDpCharges)}"
            )
            BreakdownRow(
                label = "Est. Capital Gains Tax",
                value = "-${formatter.format(result.totalTax)}",
                valueColor = finColors.expense,
                subLabel = "STCG ${formatter.format(result.stcgTax)} (on ${formatter.format(result.totalStcgGain)}) · LTCG ${
                    formatter.format(
                        result.ltcgTax
                    )
                } (on ${formatter.format(result.ltcgTaxableGain)})"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            BreakdownRow(
                label = "Actual In-Hand Cash",
                value = formatter.format(result.netInHandValue),
                valueColor = finColors.income,
                isBold = true
            )
        }
    }
}

@Composable
private fun BreakdownRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    subLabel: String? = null,
    isBold: Boolean = false
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = if (isBold) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = value,
                style = if (isBold) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium,
                color = valueColor
            )
        }
        if (subLabel != null) {
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun AssumptionsCard(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    assumptions: SimulatorAssumptions,
    dpInput: String,
    stcgInput: String,
    ltcgInput: String,
    ltcgExemptionInput: String,
    dpError: Boolean,
    stcgError: Boolean,
    ltcgError: Boolean,
    ltcgExemptionError: Boolean,
    onDpChange: (String) -> Unit,
    onStcgChange: (String) -> Unit,
    onLtcgChange: (String) -> Unit,
    onLtcgExemptionChange: (String) -> Unit,
    onToggleExemption: (Boolean) -> Unit,
    onResetDefaults: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Assumptions",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "DP ₹${assumptions.dpChargePerScrip}/scrip · STCG ${assumptions.stcgTaxRatePct}% · LTCG ${assumptions.ltcgTaxRatePct}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse assumptions" else "Expand assumptions",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = dpInput,
                            onValueChange = onDpChange,
                            label = { Text("DP / scrip") },
                            singleLine = true,
                            isError = dpError,
                            supportingText = if (dpError) {
                                { Text("Invalid") }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = stcgInput,
                            onValueChange = onStcgChange,
                            label = { Text("STCG %") },
                            singleLine = true,
                            isError = stcgError,
                            supportingText = if (stcgError) {
                                { Text("Invalid") }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = ltcgInput,
                            onValueChange = onLtcgChange,
                            label = { Text("LTCG %") },
                            singleLine = true,
                            isError = ltcgError,
                            supportingText = if (ltcgError) {
                                { Text("Invalid") }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Apply LTCG Exemption",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = assumptions.applyLtcgExemption,
                            onCheckedChange = onToggleExemption
                        )
                    }
                    if (assumptions.applyLtcgExemption) {
                        OutlinedTextField(
                            value = ltcgExemptionInput,
                            onValueChange = onLtcgExemptionChange,
                            label = { Text("LTCG Exemption Amount") },
                            singleLine = true,
                            isError = ltcgExemptionError,
                            supportingText = if (ltcgExemptionError) {
                                { Text("Invalid") }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onResetDefaults) {
                            Text("Reset defaults")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldingSimulationItem(
    row: HoldingSimulationRow,
    onToggleIncluded: (Boolean) -> Unit,
    onToggleGainTerm: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val totalDeduction = row.sellCharges.totalCharges + row.estimatedTax

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (row.isIncluded) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            }
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = row.isIncluded,
                onCheckedChange = onToggleIncluded
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = row.symbol,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        onClick = onToggleGainTerm,
                        shape = RoundedCornerShape(6.dp),
                        color = if (row.gainTerm == GainTerm.LTCG) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = row.gainTerm.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                val currentLocale = LocalLocale.current.platformLocale
                Text(
                    text = "${
                        String.format(
                            currentLocale,
                            "%.2f",
                            row.quantity
                        )
                    } qty · Gain ${formatter.format(row.grossGain)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Text(
                    text = formatter.format(row.netInHand),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (row.isIncluded) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "-${formatter.format(totalDeduction)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (row.isIncluded) finColors.expense else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
