package com.fidluc.moneymanager.feature.investments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FixedIncomeCalculator
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Calendar
import java.util.Locale

/**
 * Dedicated full-screen destination for adding stock, ETF, mutual fund, crypto,
 * and Fixed Income (Fixed Deposits, Recurring Deposits, Government Bonds, SGBs) positions.
 * Eliminates soft-keyboard jitter and provides live maturity / coupon previews.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSecurityPositionScreen(
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    brokerageAccounts: List<AccountEntity> = emptyList(),
    brokerBalances: Map<Long, Double> = emptyMap(),
    bankAccounts: List<AccountEntity> = emptyList(),
    onCreateBrokerageAccount: (String) -> Unit = {},
    viewModel: InvestmentsViewModel? = null,
    onConfirm: (
        symbol: String,
        name: String,
        assetType: String,
        intent: IntentTag,
        quantity: Double,
        averageBuyPrice: Double,
        currentPrice: Double,
        brokerageAccountId: Long?,
        brokerageFee: Double,
        taxes: Double,
        isOpeningBalance: Boolean,
        interestRate: Double,
        maturityDate: Long?,
        startDate: Long,
        compoundingFrequency: String,
        isCumulative: Boolean,
        faceValue: Double,
        payoutBankAccountId: Long?
    ) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    var symbol by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var selectedIntent by remember { mutableStateOf(IntentTag.LONG_TERM) }
    var selectedAssetType by remember { mutableStateOf("EQUITY") }
    var quantityText by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var buyPriceText by remember { mutableStateOf("") }
    var currentPriceText by remember { mutableStateOf("") }

    // Fixed Income states
    var interestRateText by remember { mutableStateOf("") }
    var tenureMonthsText by remember { mutableStateOf("12") }
    var compoundingFrequency by remember { mutableStateOf("QUARTERLY") }
    var isCumulative by remember { mutableStateOf(true) }
    var faceValueText by remember { mutableStateOf("1000") }
    var selectedPayoutBankAccountId by remember { mutableStateOf(bankAccounts.firstOrNull()?.id) }

    // Brokerage wallet & fee states
    var startTimestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var isOpeningBalance by remember { mutableStateOf(false) }
    var selectedBrokerAccountId by remember { mutableStateOf(brokerageAccounts.firstOrNull()?.id) }
    var customBrokerName by remember { mutableStateOf("Demat Brokerage Vault") }
    var brokerageFeeText by remember { mutableStateOf("") }
    var taxesText by remember { mutableStateOf("") }

    val isFixedDeposit = selectedAssetType == "FIXED_DEPOSIT"
    val isBond = selectedAssetType == "BOND"
    val isFixedIncome = isFixedDeposit || isBond

    LaunchedEffect(brokerageAccounts) {
        if (selectedBrokerAccountId == null && brokerageAccounts.isNotEmpty()) {
            selectedBrokerAccountId = brokerageAccounts.first().id
        }
    }

    LaunchedEffect(bankAccounts) {
        if (selectedPayoutBankAccountId == null && bankAccounts.isNotEmpty()) {
            selectedPayoutBankAccountId = bankAccounts.first().id
        }
    }

    val assetTypes =
        remember { listOf("EQUITY", "MUTUAL_FUND", "FIXED_DEPOSIT", "BOND", "ETF", "CRYPTO") }
    val compoundingOptions = remember { listOf("MONTHLY", "QUARTERLY", "SEMI_ANNUAL", "ANNUAL") }

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = if (isFixedDeposit) "Add Term Deposit (FD)" else if (isBond) "Add Bond / SGB" else "Add Security Position",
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
            // Dual-Intent Selector: LONG_TERM vs TRADING
            if (!isFixedIncome) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Investment Intent",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IntentTag.entries.forEach { intent ->
                            val isSelected = intent == selectedIntent
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedIntent = intent },
                                label = { Text(if (intent == IntentTag.LONG_TERM) "Long-Term" else "Trading") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (intent == IntentTag.LONG_TERM) MaterialTheme.colorScheme.primaryContainer else finColors.gold.copy(
                                        alpha = 0.2f
                                    ),
                                    selectedLabelColor = if (intent == IntentTag.LONG_TERM) MaterialTheme.colorScheme.onPrimaryContainer else finColors.gold
                                )
                            )
                        }
                    }
                    Text(
                        text = if (selectedIntent == IntentTag.LONG_TERM) {
                            "Portfolio holding tracked by average buy cost."
                        } else {
                            "Active trading position. Use Record Trade for individual swing entries & exits."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Security Asset Class Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Asset Class",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(assetTypes, key = { it }) { type ->
                        val isSelected = type == selectedAssetType
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedAssetType = type },
                            label = { Text(type.replace("_", " ")) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            // Instrument Identifier & Name
            MoneyManagerTextField(
                value = symbol,
                onValueChange = { symbol = it.uppercase() },
                label = if (isFixedDeposit) "Deposit Identifier / Symbol" else if (isBond) "Bond Symbol / Ticker" else "Symbol / Ticker",
                placeholder = if (isFixedDeposit) "e.g. SBI-1YR-FD, HDFC-TAX-SAVER" else if (isBond) "e.g. SGBNOV30, GS2033" else "e.g. AAPL, BTC, RELIANCE",
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth()
            )

            MoneyManagerTextField(
                value = name,
                onValueChange = { name = it },
                label = if (isFixedDeposit) "Bank / Institution Name" else if (isBond) "Bond Description" else "Company / Fund Name",
                placeholder = if (isFixedDeposit) "e.g. State Bank of India" else if (isBond) "e.g. Sovereign Gold Bond 2030 Series I" else "e.g. Apple, Reliance",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedCard(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isFixedIncome) "Start / Issue Date" else "Purchase Date",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = DateUtils.formatDisplayDate(startTimestamp),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.DateRange,
                        contentDescription = "Select Date",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (isFixedDeposit) {
                // FIXED DEPOSIT SPECIFIC FIELDS
                MoneyManagerTextField(
                    value = buyPriceText,
                    onValueChange = { buyPriceText = it },
                    label = "Principal Amount (${formatter.currencySymbol})",
                    placeholder = "e.g. 100000",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyManagerTextField(
                        value = interestRateText,
                        onValueChange = { interestRateText = it },
                        label = "Interest Rate (% p.a.)",
                        placeholder = "e.g. 7.1",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    MoneyManagerTextField(
                        value = tenureMonthsText,
                        onValueChange = { tenureMonthsText = it },
                        label = "Tenure (Months)",
                        placeholder = "e.g. 12",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Compounding Frequency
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
                                onClick = { compoundingFrequency = opt },
                                label = { Text(opt.replace("_", " "), fontSize = 11.sp) }
                            )
                        }
                    }
                }

                // Earnings Mode: Cumulative (Compounding to maturity) vs Regular Payout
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
                            onClick = { isCumulative = true },
                            label = {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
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
                            onClick = { isCumulative = false },
                            label = {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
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
                                    onClick = { selectedPayoutBankAccountId = acc.id },
                                    label = { Text(acc.name, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }

                // Live Maturity Preview Card
                val principal = buyPriceText.toDoubleOrNull() ?: 0.0
                val rate = interestRateText.toDoubleOrNull() ?: 0.0
                val tenure = tenureMonthsText.toIntOrNull() ?: 12
                val compoundingPerYear = when (compoundingFrequency) {
                    "MONTHLY" -> 12
                    "QUARTERLY" -> 4
                    "SEMI_ANNUAL" -> 2
                    "ANNUAL" -> 1
                    else -> 4
                }
                val maturityAmt = FixedIncomeCalculator.calculateFDMaturityAmount(
                    principal,
                    rate,
                    tenure,
                    compoundingPerYear
                )
                val interestEarned = (maturityAmt - principal).coerceAtLeast(0.0)

                if (principal > 0.0 && rate > 0.0) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = finColors.gold.copy(alpha = 0.12f)
                        ),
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
                                Text(
                                    "Principal Deposited:",
                                    style = MaterialTheme.typography.bodySmall
                                )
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
                                Text(
                                    "Total Estimated Interest:",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "+${formatter.format(interestEarned)}",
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
            } else if (isBond) {
                // BOND SPECIFIC FIELDS
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyManagerTextField(
                        value = faceValueText,
                        onValueChange = { faceValueText = it },
                        label = "Face Value (${formatter.currencySymbol})",
                        placeholder = "e.g. 1000",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    MoneyManagerTextField(
                        value = interestRateText,
                        onValueChange = { interestRateText = it },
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
                        onValueChange = { quantityText = it },
                        label = "Quantity / Units",
                        placeholder = "e.g. 10",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    MoneyManagerTextField(
                        value = buyPriceText,
                        onValueChange = { buyPriceText = it },
                        label = "Purchase Price (${formatter.currencySymbol})",
                        placeholder = "e.g. 1000",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                MoneyManagerTextField(
                    value = tenureMonthsText,
                    onValueChange = { tenureMonthsText = it },
                    label = "Remaining Tenure (Months)",
                    placeholder = "e.g. 96",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Live Coupon Preview Card
                val faceVal = faceValueText.toDoubleOrNull() ?: 1000.0
                val bondQty = quantityText.toDoubleOrNull() ?: 1.0
                val couponRate = interestRateText.toDoubleOrNull() ?: 0.0
                val totalFaceValue = faceVal * bondQty
                val semiAnnualCoupon =
                    FixedIncomeCalculator.calculateBondCoupon(totalFaceValue, couponRate, 2)

                if (totalFaceValue > 0.0 && couponRate > 0.0) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = finColors.walletBlue.copy(alpha = 0.10f)
                        ),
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
                                Text(
                                    "Total Face Value:",
                                    style = MaterialTheme.typography.bodySmall
                                )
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
            } else {
                // STANDARD EQUITY / MF / ETF / CRYPTO FIELDS
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyManagerTextField(
                        value = quantityText,
                        onValueChange = { newQty ->
                            quantityText = newQty
                            val q = newQty.toDoubleOrNull() ?: 0.0
                            val p = buyPriceText.toDoubleOrNull() ?: 0.0
                            if (p > 0.0 && q > 0.0) {
                                amountText = String.format(Locale.US, "%.2f", q * p)
                            }
                        },
                        label = "Quantity",
                        placeholder = "e.g. 50",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    MoneyManagerTextField(
                        value = amountText,
                        onValueChange = { newAmt ->
                            amountText = newAmt
                            val amt = newAmt.toDoubleOrNull() ?: 0.0
                            val p = buyPriceText.toDoubleOrNull() ?: 0.0
                            if (p > 0.0 && amt > 0.0) {
                                val calculatedQty = amt / p
                                quantityText =
                                    if (calculatedQty % 1.0 == 0.0) calculatedQty.toLong()
                                        .toString()
                                    else String.format(Locale.US, "%.4f", calculatedQty)
                                        .trimEnd('0').trimEnd('.')
                            }
                        },
                        label = "Total Invested (${formatter.currencySymbol})",
                        placeholder = "e.g. 25000",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyManagerTextField(
                        value = buyPriceText,
                        onValueChange = { newBuyP ->
                            buyPriceText = newBuyP
                            val p = newBuyP.toDoubleOrNull() ?: 0.0
                            val q = quantityText.toDoubleOrNull() ?: 0.0
                            if (p > 0.0 && q > 0.0) {
                                amountText = String.format(Locale.US, "%.2f", q * p)
                            }
                        },
                        label = "Buy Price (${formatter.currencySymbol})",
                        placeholder = "e.g. 500.00",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    MoneyManagerTextField(
                        value = currentPriceText,
                        onValueChange = { currentPriceText = it },
                        label = "Current Price (${formatter.currencySymbol})",
                        placeholder = "Optional (defaults to buy price)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Funding / Pre-Existing Position Section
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
                                "Pre-Existing Position / Opening Balance",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "Already held prior to tracking. Zero cash deduction.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isOpeningBalance,
                            onCheckedChange = { isOpeningBalance = it }
                        )
                    }

                    Text(
                        text = when {
                            isOpeningBalance -> "Link to Demat / Vault Account (Zero cash deducted)"
                            isFixedIncome -> "Deduct Principal From Brokerage / Vault"
                            else -> "Deduct Funds From Brokerage Wallet"
                        },
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (brokerageAccounts.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            brokerageAccounts.forEach { acc ->
                                val bal = brokerBalances[acc.id] ?: 0.0
                                FilterChip(
                                    selected = selectedBrokerAccountId == acc.id,
                                    onClick = { selectedBrokerAccountId = acc.id },
                                    label = {
                                        Text(
                                            "${acc.name} (${formatter.format(bal)})",
                                            fontSize = 12.sp
                                        )
                                    }
                                )
                            }
                        }
                    } else {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = finColors.gold.copy(alpha = 0.12f)
                            ),
                            border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = finColors.gold
                                    )
                                    Text(
                                        text = "No Demat Account Found",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "To organize holdings under a broker or demat account:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "Zerodha",
                                        "Groww",
                                        "Demat Vault"
                                    ).forEach { brokerPreset ->
                                        OutlinedButton(
                                            onClick = {
                                                if (viewModel != null) {
                                                    viewModel.createDefaultBrokerageAccount(
                                                        brokerPreset
                                                    )
                                                } else {
                                                    onCreateBrokerageAccount(brokerPreset)
                                                }
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(brokerPreset, fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                }
                                MoneyManagerTextField(
                                    value = customBrokerName,
                                    onValueChange = { customBrokerName = it },
                                    label = "Custom Broker Name",
                                    placeholder = "e.g. Zerodha, Groww, Binance",
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        val accountName =
                                            customBrokerName.ifBlank { "Zerodha Demat" }
                                        if (viewModel != null) {
                                            viewModel.createDefaultBrokerageAccount(accountName)
                                        } else {
                                            onCreateBrokerageAccount(accountName)
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "+ Create Demat Account",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }

                    if (!isOpeningBalance) {
                        if (!isFixedIncome) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MoneyManagerTextField(
                                    value = brokerageFeeText,
                                    onValueChange = { brokerageFeeText = it },
                                    label = "Brokerage Fee (${formatter.currencySymbol})",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                MoneyManagerTextField(
                                    value = taxesText,
                                    onValueChange = { taxesText = it },
                                    label = "STT & Taxes (${formatter.currencySymbol})",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        val qty =
                            if (isFixedDeposit) 1.0 else (quantityText.toDoubleOrNull() ?: 0.0)
                        val buyP = buyPriceText.toDoubleOrNull() ?: 0.0
                        val fees = brokerageFeeText.toDoubleOrNull() ?: 0.0
                        val taxes = taxesText.toDoubleOrNull() ?: 0.0
                        val totalRequired = (qty * buyP) + fees + taxes
                        if (totalRequired > 0.0) {
                            Text(
                                text = "Total Outflow from Vault: ${formatter.format(totalRequired)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = finColors.walletBlue
                            )
                            val selectedBal =
                                selectedBrokerAccountId?.let { brokerBalances[it] } ?: 0.0
                            if (selectedBrokerAccountId != null && selectedBal + 0.001 < totalRequired) {
                                Text(
                                    text = "Warning: Wallet balance (${formatter.format(selectedBal)}) is lower than ${
                                        formatter.format(
                                            totalRequired
                                        )
                                    }. Transfer funds from Bank first or enable Pre-existing (Opening Balance) so this wallet doesn't go negative.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = finColors.gold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val isFormValid = if (isFixedDeposit) {
                symbol.isNotBlank() && (buyPriceText.toDoubleOrNull() ?: 0.0) > 0.0
            } else {
                symbol.isNotBlank() &&
                        (quantityText.toDoubleOrNull() ?: 0.0) > 0.0 &&
                        (buyPriceText.toDoubleOrNull() ?: 0.0) > 0.0
            }

            Button(
                onClick = {
                    val rate = interestRateText.toDoubleOrNull() ?: 0.0
                    val tenureMonths = tenureMonthsText.toIntOrNull() ?: 12
                    val maturityDate = Calendar.getInstance().apply {
                        timeInMillis = startTimestamp
                        add(Calendar.MONTH, tenureMonths)
                    }.timeInMillis
                    val fees =
                        if (isOpeningBalance) 0.0 else (brokerageFeeText.toDoubleOrNull() ?: 0.0)
                    val taxes = if (isOpeningBalance) 0.0 else (taxesText.toDoubleOrNull() ?: 0.0)

                    if (isFixedDeposit) {
                        val principal = buyPriceText.toDoubleOrNull() ?: 0.0
                        if (symbol.isNotBlank() && principal > 0.0) {
                            onConfirm(
                                symbol,
                                name.ifBlank { symbol },
                                selectedAssetType,
                                IntentTag.LONG_TERM,
                                1.0,
                                principal,
                                principal,
                                selectedBrokerAccountId,
                                0.0,
                                0.0,
                                isOpeningBalance,
                                rate,
                                maturityDate,
                                startTimestamp,
                                compoundingFrequency,
                                isCumulative,
                                principal,
                                selectedPayoutBankAccountId
                            )
                        }
                    } else if (isBond) {
                        val faceVal = faceValueText.toDoubleOrNull() ?: 1000.0
                        val bondQty = quantityText.toDoubleOrNull() ?: 1.0
                        val buyP = buyPriceText.toDoubleOrNull() ?: faceVal
                        val currP =
                            currentPriceText.toDoubleOrNull().takeIf { it != null && it > 0.0 }
                                ?: buyP
                        if (symbol.isNotBlank() && bondQty > 0.0 && buyP > 0.0) {
                            onConfirm(
                                symbol,
                                name.ifBlank { symbol },
                                selectedAssetType,
                                IntentTag.LONG_TERM,
                                bondQty,
                                buyP,
                                currP,
                                selectedBrokerAccountId,
                                fees,
                                taxes,
                                isOpeningBalance,
                                rate,
                                maturityDate,
                                startTimestamp,
                                compoundingFrequency,
                                isCumulative,
                                faceVal,
                                selectedPayoutBankAccountId
                            )
                        }
                    } else {
                        val qty = quantityText.toDoubleOrNull() ?: 0.0
                        val buyP = buyPriceText.toDoubleOrNull() ?: 0.0
                        val currP =
                            currentPriceText.toDoubleOrNull().takeIf { it != null && it > 0.0 }
                                ?: buyP
                        if (symbol.isNotBlank() && qty > 0.0 && buyP > 0.0) {
                            onConfirm(
                                symbol,
                                name.ifBlank { symbol },
                                selectedAssetType,
                                selectedIntent,
                                qty,
                                buyP,
                                currP,
                                selectedBrokerAccountId,
                                fees,
                                taxes,
                                isOpeningBalance,
                                0.0,
                                null,
                                startTimestamp,
                                "QUARTERLY",
                                true,
                                0.0,
                                null
                            )
                        }
                    }
                },
                enabled = isFormValid,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (isFixedDeposit) "Add Term Deposit" else if (isBond) "Add Bond" else "Add Security Position",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = startTimestamp)
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePicker = false },
            onConfirm = {
                datePickerState.selectedDateMillis?.let { startTimestamp = it }
                showDatePicker = false
            }
        )
    }
}
