package com.fidluc.moneymanager.feature.investments.trading

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

/**
 * Full-screen destination for exiting an open swing position (full or partial quantity),
 * preserving actual recorded entry charges and computing exact round-trip in-pocket P&L.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloseSwingTradeScreen(
    tradeId: Long,
    viewModel: InvestmentsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val trade by viewModel.observeTradeById(tradeId)
        .collectAsStateWithLifecycle(initialValue = null)
    val auxState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()

    val allCashAccounts = remember(auxState.brokerageAccounts, auxState.bankAccounts) {
        auxState.brokerageAccounts + auxState.bankAccounts
    }

    var exitPriceText by remember { mutableStateOf("") }
    var exitQtyText by remember(trade?.id) {
        mutableStateOf(
            trade?.let { FinancialMathUtils.formatEditableRate(it.quantity, 8) } ?: ""
        )
    }
    var destinationAccountId by remember(trade?.id) {
        mutableLongStateOf(trade?.accountId ?: 0L)
    }
    var exitTimestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var isDeliverySwing by remember { mutableStateOf(true) }
    var showChargesBreakdown by remember { mutableStateOf(false) }

    var brokerageText by remember { mutableStateOf("0.00") }
    var sttText by remember { mutableStateOf("0.00") }
    var exchangeText by remember { mutableStateOf("0.00") }
    var gstText by remember { mutableStateOf("0.00") }
    var dpChargesText by remember { mutableStateOf("0.00") }

    val exitPrice = remember(exitPriceText) {
        FinancialMathUtils.parseDecimalInput(exitPriceText) ?: 0.0
    }
    val exitQty = remember(exitQtyText) {
        FinancialMathUtils.parseDecimalInput(exitQtyText) ?: 0.0
    }

    LaunchedEffect(exitPrice, exitQty, isDeliverySwing) {
        if (exitPrice > 0.0 && exitQty > 0.0) {
            val intent = if (isDeliverySwing) IntentTag.LONG_TERM else IntentTag.TRADING
            val exitLeg = TradingChargesCalculator.calculateLegCharges(
                quantity = exitQty,
                price = exitPrice,
                tradeType = TradeType.SELL,
                intentTag = intent
            )
            brokerageText = formatFixed(exitLeg.brokerageFee, 2)
            sttText = formatFixed(exitLeg.stt, 2)
            exchangeText = formatFixed(exitLeg.exchangeTurnoverFee + exitLeg.sebiFee, 2)
            gstText = formatFixed(exitLeg.gst, 2)
            dpChargesText = formatFixed(exitLeg.dpCharges, 2)
        }
    }

    val parsedExitCharges = remember(brokerageText, sttText, exchangeText, gstText, dpChargesText) {
        val brok = parseOptionalFee(brokerageText)
        val stt = parseOptionalFee(sttText)
        val exch = parseOptionalFee(exchangeText)
        val gst = parseOptionalFee(gstText)
        val dp = parseOptionalFee(dpChargesText)
        val allFinite =
            brok.isFinite() && stt.isFinite() && exch.isFinite() && gst.isFinite() && dp.isFinite()
        val total =
            if (allFinite) FinancialMathUtils.roundTo(brok + stt + exch + gst + dp, 2) else 0.0
        doubleArrayOf(brok, stt, exch, gst, dp, total)
    }
    val exitBrokerage = parsedExitCharges[0]
    val exitStt = parsedExitCharges[1]
    val exitExchange = parsedExitCharges[2]
    val exitGst = parsedExitCharges[3]
    val exitDp = parsedExitCharges[4]
    val exitChargesTotal = parsedExitCharges[5]

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val initialQtyText = remember(trade?.id) {
        trade?.let { FinancialMathUtils.formatEditableRate(it.quantity, 8) } ?: ""
    }
    val initialDestAccountId = remember(trade?.id) { trade?.accountId ?: 0L }
    val initialExitTimestamp = remember(trade?.id) { exitTimestamp }
    val isFormDirty = exitPriceText.isNotBlank() ||
            exitQtyText != initialQtyText ||
            destinationAccountId != initialDestAccountId ||
            DateUtils.localMillisToUtcPickerMillis(exitTimestamp) != DateUtils.localMillisToUtcPickerMillis(
        initialExitTimestamp
    ) ||
            !isDeliverySwing ||
            brokerageText != "0.00" ||
            sttText != "0.00" ||
            exchangeText != "0.00" ||
            gstText != "0.00" ||
            dpChargesText != "0.00"
    val handleDismiss: () -> Unit = {
        if (isFormDirty) showDiscardConfirmDialog = true else onNavigateBack()
    }
    BackHandler { handleDismiss() }

    if (showDiscardConfirmDialog) {
        ConfirmationDialog(
            title = "Discard Exit Details",
            message = "You have unsaved exit details. Discard and go back?",
            confirmButtonText = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardConfirmDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardConfirmDialog = false }
        )
    }

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = "Close Swing Trade",
                onDismiss = handleDismiss
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        val currentTrade = trade
        if (currentTrade == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            val isAlreadyClosed = currentTrade.tradeStatus == TradeStatus.CLOSED
            val brokerName = allCashAccounts.find { it.id == currentTrade.accountId }?.name
                ?: "Demat #${currentTrade.accountId}"
            val exitChargesValid = exitBrokerage.isFinite() && exitBrokerage >= 0.0 &&
                    exitStt.isFinite() && exitStt >= 0.0 &&
                    exitExchange.isFinite() && exitExchange >= 0.0 &&
                    exitGst.isFinite() && exitGst >= 0.0 &&
                    exitDp.isFinite() && exitDp >= 0.0
            val qtyValid =
                exitQty.isFinite() && exitQty > 0.0 && exitQty <= currentTrade.quantity + 0.0001
            val ratio = if (currentTrade.quantity > 0.0) (exitQty / currentTrade.quantity).coerceIn(
                0.0,
                1.0
            ) else 1.0
            val entryChargesPortion =
                FinancialMathUtils.roundTo(currentTrade.totalCharges * ratio, 2)
            val costBasis = FinancialMathUtils.roundTo(exitQty * currentTrade.entryPrice, 2)
            val grossProceeds = FinancialMathUtils.roundTo(exitQty * exitPrice, 2)
            val grossPnl = FinancialMathUtils.roundTo(grossProceeds - costBasis, 2)
            val totalRoundTripCharges =
                FinancialMathUtils.roundTo(entryChargesPortion + exitChargesTotal, 2)
            val netPnl = FinancialMathUtils.roundTo(grossPnl - totalRoundTripCharges, 2)
            val totalOutlay = costBasis + entryChargesPortion
            val returnPct = if (totalOutlay > 0.0) (netPnl / totalOutlay) * 100.0 else 0.0

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Open Position Summary Card
                FinanceCard(contentPadding = 14.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentTrade.symbol,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val dateFormatPattern = LocalDateFormat.current
                                Text(
                                    text = "$brokerName • Entered ${
                                        DateUtils.formatDate(
                                            currentTrade.tradeTimestamp,
                                            dateFormatPattern
                                        )
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = finColors.goldContainer
                            ) {
                                Text(
                                    text = if (isAlreadyClosed) "CLOSED" else "OPEN SWING",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.onGoldContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = 0.4f
                            )
                        )
                        SummaryMetricRow("Open Quantity", formatQty(currentTrade.quantity))
                        SummaryMetricRow(
                            "Entry Price",
                            formatter.formatExact(currentTrade.entryPrice)
                        )
                        SummaryMetricRow(
                            "Entry Charges Paid",
                            formatter.formatExact(currentTrade.totalCharges),
                            finColors.expense
                        )
                    }
                }

                // 2. Exit Quantity + Quick Split Chips
                val currencyVisualTransformation = rememberCurrencyVisualTransformation()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MoneyManagerTextField(
                        value = exitQtyText,
                        onValueChange = {
                            exitQtyText =
                                NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 8)
                        },
                        label = "Quantity to Exit (Max ${formatQty(currentTrade.quantity)})",
                        placeholder = formatQty(currentTrade.quantity),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = currencyVisualTransformation,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            0.25 to "25%",
                            0.5 to "50%",
                            1.0 to "100% (Full)"
                        ).forEach { (frac, label) ->
                            val targetQty =
                                FinancialMathUtils.roundTo(currentTrade.quantity * frac, 8)
                            FilterChip(
                                selected = abs(exitQty - targetQty) < 1e-8,
                                onClick = { exitQtyText = formatQty(targetQty) },
                                label = { Text(label, fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                    }
                }

                // 3. Exit Price
                MoneyManagerTextField(
                    value = exitPriceText,
                    onValueChange = {
                        exitPriceText =
                            NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 4)
                    },
                    label = "Exit Price per Share (${formatter.currencySymbol})",
                    placeholder = "e.g. ${formatFixed(currentTrade.entryPrice, 2)}",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 4. Exit Date & Credit Destination
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Exit Date",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val formattedExitDate =
                            DateUtils.formatDate(exitTimestamp, LocalDateFormat.current)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription = "Exit Date: $formattedExitDate"
                                }
                                .clickable { showDatePicker = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.DateRange,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    formattedExitDate,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val selectedDest = allCashAccounts.find { it.id == destinationAccountId }
                    SearchableBottomSheetSelector(
                        label = "Credit Proceeds To",
                        items = allCashAccounts,
                        selectedItem = selectedDest,
                        onSelect = { destinationAccountId = it.id },
                        itemLabel = { it.name },
                        itemKey = { it.id },
                        searchPlaceholder = "Search account...",
                        placeholder = brokerName,
                        modifier = Modifier.weight(1.2f)
                    )
                }

                // 5. Exit Charges Preset & Editable Breakdown
                FinanceCard(contentPadding = 14.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showChargesBreakdown = !showChargesBreakdown },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Exit Statutory Charges",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isDeliverySwing) "Delivery (Overnight Swing + DP)" else "Intraday (Same-Day Exit)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = formatter.formatNegative(exitChargesTotal),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.expense,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = if (showChargesBreakdown) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = isDeliverySwing,
                                onClick = { isDeliverySwing = true },
                                label = { Text("Delivery Swing", fontSize = 11.sp, maxLines = 1) }
                            )
                            FilterChip(
                                selected = !isDeliverySwing,
                                onClick = { isDeliverySwing = false },
                                label = { Text("Intraday", fontSize = 11.sp, maxLines = 1) }
                            )
                        }

                        AnimatedVisibility(visible = showChargesBreakdown) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MoneyManagerTextField(
                                        value = brokerageText,
                                        onValueChange = {
                                            brokerageText =
                                                NumericInputGrouping.sanitizeDecimalInput(
                                                    it,
                                                    maxDecimals = 2
                                                )
                                        },
                                        label = "Brokerage",
                                        placeholder = "0.00",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        visualTransformation = currencyVisualTransformation,
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MoneyManagerTextField(
                                        value = sttText,
                                        onValueChange = {
                                            sttText = NumericInputGrouping.sanitizeDecimalInput(
                                                it,
                                                maxDecimals = 2
                                            )
                                        },
                                        label = "STT",
                                        placeholder = "0.00",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        visualTransformation = currencyVisualTransformation,
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MoneyManagerTextField(
                                        value = exchangeText,
                                        onValueChange = {
                                            exchangeText =
                                                NumericInputGrouping.sanitizeDecimalInput(
                                                    it,
                                                    maxDecimals = 2
                                                )
                                        },
                                        label = "Exch + SEBI",
                                        placeholder = "0.00",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        visualTransformation = currencyVisualTransformation,
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MoneyManagerTextField(
                                        value = gstText,
                                        onValueChange = {
                                            gstText = NumericInputGrouping.sanitizeDecimalInput(
                                                it,
                                                maxDecimals = 2
                                            )
                                        },
                                        label = "GST",
                                        placeholder = "0.00",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        visualTransformation = currencyVisualTransformation,
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MoneyManagerTextField(
                                        value = dpChargesText,
                                        onValueChange = {
                                            dpChargesText =
                                                NumericInputGrouping.sanitizeDecimalInput(
                                                    it,
                                                    maxDecimals = 2
                                                )
                                        },
                                        label = "DP",
                                        placeholder = "0.00",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        visualTransformation = currencyVisualTransformation,
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Real In-Pocket Round-Trip P&L Preview
                if (exitPrice > 0.0 && qtyValid) {
                    val isProfit = netPnl >= 0.0
                    val pnlColor = if (isProfit) finColors.income else finColors.expense
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = pnlColor.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, pnlColor.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SummaryMetricRow(
                                "Gross P&L",
                                (if (grossPnl >= 0) "+" else "") + formatter.formatExact(grossPnl)
                            )
                            SummaryMetricRow(
                                "Entry + Exit Charges",
                                formatter.formatNegative(totalRoundTripCharges),
                                finColors.expense
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(
                                    alpha = 0.4f
                                )
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "In-Pocket Net P&L",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${if (isProfit) "+" else ""}${
                                        formatter.formatExact(
                                            netPnl
                                        )
                                    } (${if (returnPct >= 0.0) "+" else ""}${
                                        formatFixed(
                                            returnPct,
                                            2
                                        )
                                    }%)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = pnlColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                var showExitConfirmDialog by remember { mutableStateOf(false) }
                val commitExit: () -> Unit = {
                    viewModel.closeSwingTrade(
                        tradeId = currentTrade.id,
                        exitPrice = exitPrice,
                        exitBrokerage = exitBrokerage,
                        exitStt = exitStt,
                        destinationAccountId = destinationAccountId.takeIf { it > 0L },
                        exitTimestamp = exitTimestamp,
                        exitQuantity = exitQty,
                        exitExchangeCharges = exitExchange,
                        exitGst = exitGst,
                        exitDpCharges = exitDp,
                        onSuccess = onNavigateBack
                    )
                }
                if (!exitChargesValid) {
                    Text(
                        text = "Please enter valid non-negative numbers in the exit charges breakdown.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Button(
                    onClick = {
                        val isFullExit = abs(exitQty - currentTrade.quantity) < 0.0001
                        if (netPnl < 0.0 || isFullExit) {
                            showExitConfirmDialog = true
                        } else {
                            commitExit()
                        }
                    },
                    enabled = !isAlreadyClosed && exitPrice.isFinite() && exitPrice > 0.0 && qtyValid && exitChargesValid,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = if (isAlreadyClosed) "Already Closed" else "Confirm Exit Trade",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                if (showExitConfirmDialog) {
                    val isFullExit = abs(exitQty - currentTrade.quantity) < 0.0001
                    ConfirmationDialog(
                        title = if (isFullExit) "Confirm Full Swing Exit" else "Confirm Loss Exit",
                        message = "Exit ${formatQty(exitQty)} shares of ${currentTrade.symbol} with net P&L ${if (netPnl >= 0) "+" else ""}${
                            formatter.formatExact(
                                netPnl
                            )
                        }?",
                        confirmButtonText = "Exit Trade",
                        isDestructive = netPnl < 0.0,
                        onConfirm = {
                            showExitConfirmDialog = false
                            commitExit()
                        },
                        onDismiss = { showExitConfirmDialog = false }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.localMillisToUtcPickerMillis(exitTimestamp)
        )
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePicker = false },
            onConfirm = {
                datePickerState.selectedDateMillis?.let {
                    exitTimestamp = DateUtils.utcPickerMillisToLocalStartOfDay(it)
                }
                showDatePicker = false
            }
        )
    }
}

@Composable
private fun SummaryMetricRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun formatQty(qty: Double): String =
    FinancialMathUtils.formatEditableRate(qty, 8)
