package com.fidluc.moneymanager.feature.investments.portfolio

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.HoldingImportMode
import com.fidluc.moneymanager.core.data.portability.ParsedHoldingRow
import com.fidluc.moneymanager.core.data.portability.PortfolioColumnMapping
import com.fidluc.moneymanager.core.data.portability.PortfolioHoldingsCsvParser
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.InlineDisclaimerStrip
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated screen for importing, sanitizing, mapping, and updating/inserting
 * Stock, ETF, Mutual Fund, and Crypto holdings from a broker CSV export.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPortfolioScreen(
    modifier: Modifier = Modifier,
    brokerageAccounts: List<AccountEntity>,
    existingSymbolsByBroker: Map<Long, Set<String>> = emptyMap(),
    isImporting: Boolean = false,
    onCreateBrokerageAccount: (String) -> Unit,
    onImportHoldings: (
        brokerageAccountId: Long,
        rows: List<ParsedHoldingRow>,
        mode: HoldingImportMode,
        intentTag: IntentTag,
        isOpeningBalance: Boolean
    ) -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var selectedFileName by remember { mutableStateOf("") }
    var csvTable by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var parseError by remember { mutableStateOf<String?>(null) }
    var isParsingFile by remember { mutableStateOf(false) }

    var selectedBrokerId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(brokerageAccounts) {
        if (selectedBrokerId == null && brokerageAccounts.size == 1) {
            selectedBrokerId = brokerageAccounts.first().id
        }
    }
    var newBrokerName by remember { mutableStateOf("Main Brokerage") }
    var importMode by remember { mutableStateOf(HoldingImportMode.UPSERT) }
    var selectedIntent by remember { mutableStateOf(IntentTag.LONG_TERM) }
    var defaultAssetType by remember { mutableStateOf("EQUITY") }
    var isOpeningBalance by remember { mutableStateOf(true) }

    var mapping by remember {
        mutableStateOf(PortfolioColumnMapping(symbolCol = 0, quantityCol = 1))
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isParsingFile = true
            parseError = null
            scope.launch {
                try {
                    val (displayName, table) = withContext(Dispatchers.IO) {
                        val cursor = context.contentResolver.query(uri, null, null, null, null)
                        val name = cursor?.use {
                            val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (it.moveToFirst() && idx >= 0) it.getString(idx) else null
                        } ?: uri.lastPathSegment ?: "holdings.csv"

                        val parsedTable = PortfolioHoldingsCsvParser.parseTableSource {
                            context.contentResolver.openInputStream(uri)
                                ?: throw IllegalStateException("Unable to open selected file")
                        }
                        name to parsedTable
                    }

                    if (table.size <= 1) {
                        parseError =
                            "No readable holdings rows found. For PDFs, please use a digital (text-based) PDF, Excel, or CSV."
                        csvTable = emptyList()
                    } else {
                        parseError = null
                        selectedFileName = displayName
                        csvTable = table
                        mapping = PortfolioHoldingsCsvParser.autoDetectMapping(table.first())
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    parseError = e.message ?: "Unable to read CSV file"
                    csvTable = emptyList()
                } finally {
                    isParsingFile = false
                }
            }
        }
    }

    val headers = remember(csvTable) { csvTable.firstOrNull().orEmpty() }
    val parseResult = remember(csvTable, mapping, defaultAssetType) {
        PortfolioHoldingsCsvParser.parseRows(csvTable, mapping, defaultAssetType)
    }
    val existingSymbols = existingSymbolsByBroker[selectedBrokerId] ?: emptySet()

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = "Import Holdings (CSV)",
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
            InlineDisclaimerStrip(
                text = "Manual prices & self-logged holdings only — not investment advice."
            )

            // 1. CSV File Picker Card
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "1. SELECT BROKER CSV FILE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = if (selectedFileName.isNotBlank()) {
                            "Loaded: $selectedFileName (${parseResult.rows.size} valid rows, ${parseResult.skippedCount} skipped)"
                        } else {
                            "Choose a CSV export containing Symbol, Quantity, Buy/Avg Price, and LTP/Current Price."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (parseError != null) finColors.expense else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    parseError?.let { err ->
                        Text(
                            err,
                            style = MaterialTheme.typography.bodySmall,
                            color = finColors.expense
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            filePickerLauncher.launch(
                                arrayOf(
                                    "text/*",
                                    "text/csv",
                                    "application/csv",
                                    "application/vnd.ms-excel",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/pdf",
                                    "*/*"
                                )
                            )
                        },
                        enabled = !isParsingFile,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isParsingFile) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text("Reading Statement File...")
                        } else {
                            Text(if (selectedFileName.isBlank()) "Choose Statement File" else "Change Statement File")
                        }
                    }
                }
            }

            // 2. Broker & Import Mode Card
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "2. BROKER & IMPORT OPTIONS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )

                    if (brokerageAccounts.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            brokerageAccounts.forEach { acc ->
                                FilterChip(
                                    selected = selectedBrokerId == acc.id,
                                    onClick = { selectedBrokerId = acc.id },
                                    label = { Text(acc.name, fontSize = 12.sp) }
                                )
                            }
                        }
                    } else {
                        MoneyManagerTextField(
                            value = newBrokerName,
                            onValueChange = { newBrokerName = it },
                            label = "Broker / Demat Name",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onCreateBrokerageAccount(newBrokerName.ifBlank { "Main Brokerage" }) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create Demat Account")
                        }
                    }

                    Text(
                        text = "Import Action",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HoldingImportMode.entries.forEach { mode ->
                            FilterChip(
                                selected = importMode == mode,
                                onClick = { importMode = mode },
                                label = { Text(mode.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Text(
                        text = importMode.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IntentTag.entries.forEach { intent ->
                            FilterChip(
                                selected = selectedIntent == intent,
                                onClick = { selectedIntent = intent },
                                label = {
                                    Text(
                                        if (intent == IntentTag.LONG_TERM) "Long-Term" else "Trading",
                                        fontSize = 11.sp
                                    )
                                }
                            )
                        }
                        listOf("EQUITY", "ETF", "MUTUAL_FUND").forEach { type ->
                            FilterChip(
                                selected = defaultAssetType == type,
                                onClick = { defaultAssetType = type },
                                label = { Text(type.replace("_", " "), fontSize = 11.sp) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pre-existing (Opening Balance)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "New holdings won't deduct cash from your broker wallet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isOpeningBalance,
                            onCheckedChange = { isOpeningBalance = it }
                        )
                    }
                }
            }

            // 3. Field Mapping Card (shown once CSV headers are loaded)
            if (headers.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "3. FIELD MAPPING",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.8.sp
                        )
                        ColumnMappingSelector(
                            label = "Symbol / Share Name *",
                            headers = headers,
                            selectedIndex = mapping.symbolCol,
                            allowNone = false,
                            onSelect = { idx ->
                                if (idx != null) mapping = mapping.copy(symbolCol = idx)
                            }
                        )
                        ColumnMappingSelector(
                            label = "Quantity *",
                            headers = headers,
                            selectedIndex = mapping.quantityCol,
                            allowNone = false,
                            onSelect = { idx ->
                                if (idx != null) mapping = mapping.copy(quantityCol = idx)
                            }
                        )
                        ColumnMappingSelector(
                            label = "Buy / Avg Price",
                            headers = headers,
                            selectedIndex = mapping.buyPriceCol,
                            allowNone = true,
                            onSelect = { idx -> mapping = mapping.copy(buyPriceCol = idx) }
                        )
                        ColumnMappingSelector(
                            label = "Current Price (LTP)",
                            headers = headers,
                            selectedIndex = mapping.currentPriceCol,
                            allowNone = true,
                            onSelect = { idx -> mapping = mapping.copy(currentPriceCol = idx) }
                        )
                        ColumnMappingSelector(
                            label = "Company Name (Optional)",
                            headers = headers,
                            selectedIndex = mapping.companyNameCol,
                            allowNone = true,
                            noneLabel = "Same as Symbol / Share Name",
                            onSelect = { idx -> mapping = mapping.copy(companyNameCol = idx) }
                        )
                        ColumnMappingSelector(
                            label = "Asset Class (Optional)",
                            headers = headers,
                            selectedIndex = mapping.assetTypeCol,
                            allowNone = true,
                            onSelect = { idx -> mapping = mapping.copy(assetTypeCol = idx) }
                        )
                    }
                }
            }

            // 4. Sanitized Preview Card
            if (parseResult.rows.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "4. PREVIEW (${parseResult.rows.size} ROWS)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.8.sp
                        )
                        parseResult.rows.take(8).forEach { row ->
                            val exists = row.symbol in existingSymbols
                            val actionBadge = when {
                                !exists && importMode == HoldingImportMode.UPDATE_ONLY -> "SKIP"
                                exists && importMode == HoldingImportMode.INSERT_ONLY -> "SKIP"
                                exists -> "UPDATE"
                                else -> "NEW"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val titleText = if (row.companyName != row.symbol) {
                                        "${row.symbol} \u2022 ${row.companyName} (${row.assetType})"
                                    } else {
                                        "${row.symbol} (${row.assetType})"
                                    }
                                    Text(
                                        text = titleText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Qty: ${row.quantity} • Buy: ${formatter.format(row.buyPrice)} • LTP: ${
                                            formatter.format(
                                                row.currentPrice
                                            )
                                        }",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = when (actionBadge) {
                                        "NEW" -> finColors.income.copy(alpha = 0.15f)
                                        "UPDATE" -> finColors.walletBlue.copy(alpha = 0.15f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Text(
                                        text = actionBadge,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when (actionBadge) {
                                            "NEW" -> finColors.income
                                            "UPDATE" -> finColors.walletBlue
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(
                                            horizontal = 6.dp,
                                            vertical = 2.dp
                                        )
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(
                                    alpha = 0.3f
                                )
                            )
                        }
                        if (parseResult.rows.size > 8) {
                            Text(
                                text = "...and ${parseResult.rows.size - 8} more rows",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val brokerId = selectedBrokerId ?: return@Button
                    if (isImporting) return@Button
                    onImportHoldings(
                        brokerId,
                        parseResult.rows,
                        importMode,
                        selectedIntent,
                        isOpeningBalance
                    )
                },
                enabled = !isImporting && selectedBrokerId != null && parseResult.rows.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (isImporting) "Importing..." else "Import ${parseResult.rows.size} Holdings",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnMappingSelector(
    label: String,
    headers: List<String>,
    selectedIndex: Int?,
    allowNone: Boolean,
    noneLabel: String = "Not Mapped",
    onSelect: (Int?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val displayValue = if (selectedIndex == null) {
        noneLabel
    } else {
        headers.getOrNull(selectedIndex) ?: "Column ${selectedIndex + 1}"
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = displayValue,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(
                    type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                    enabled = true
                )
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (allowNone) {
                DropdownMenuItem(
                    text = { Text(noneLabel) },
                    onClick = {
                        onSelect(null)
                        expanded = false
                    }
                )
            }
            headers.forEachIndexed { idx, headerName ->
                DropdownMenuItem(
                    text = { Text(headerName.ifBlank { "Column ${idx + 1}" }) },
                    onClick = {
                        onSelect(idx)
                        expanded = false
                    }
                )
            }
        }
    }
}

