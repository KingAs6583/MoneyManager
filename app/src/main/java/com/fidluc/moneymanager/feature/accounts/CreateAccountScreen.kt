package com.fidluc.moneymanager.feature.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.ui.theme.financialColors

private data class AccountTypeOption(
    val label: String,
    val type: AccountType,
    val subType: AccountSubType
)

private val ACCOUNT_TYPE_OPTIONS = listOf(
    AccountTypeOption("Bank Account (Savings / Current)", AccountType.ASSET, AccountSubType.BANK),
    AccountTypeOption("Cash in Hand / Physical Wallet", AccountType.ASSET, AccountSubType.CASH),
    AccountTypeOption("Credit Card", AccountType.LIABILITY, AccountSubType.CREDIT_CARD),
    AccountTypeOption(
        "Brokerage & Demat (Stocks / Mutual Funds)",
        AccountType.ASSET,
        AccountSubType.BROKERAGE
    ),
    AccountTypeOption(
        "Physical Asset (Property / Vehicle / Jewelry)",
        AccountType.ASSET,
        AccountSubType.PHYSICAL_ASSET
    ),
    AccountTypeOption("Money Given / Loan to Others", AccountType.ASSET, AccountSubType.RECEIVABLE),
    AccountTypeOption(
        "Money Borrowed / Loan from Others",
        AccountType.LIABILITY,
        AccountSubType.PAYABLE
    )
)

/**
 * Full-screen creation and editing view for financial accounts with complete metadata support.
 * Supports pre-filling existing account details, Credit Card limit & billing dates, and account archiving.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateAccountScreen(
    accountId: Long? = null,
    viewModel: AccountCategoryHubViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCreateAsset: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accountsState by viewModel.accountsUiState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    var nameError by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var initialBalanceText by remember { mutableStateOf("") }
    var creditLimitText by remember { mutableStateOf("") }
    var billingCycleDayText by remember { mutableStateOf("15") }
    var paymentDueDayText by remember { mutableStateOf("5") }
    var notes by remember { mutableStateOf("") }
    var selectedTypeOption by remember { mutableStateOf(ACCOUNT_TYPE_OPTIONS.first()) }
    var includeInNetWorth by remember { mutableStateOf(true) }
    var stealthPercentageText by remember { mutableStateOf("100") }

    var typeMenuExpanded by remember { mutableStateOf(false) }

    // Pre-fill existing account if editing
    LaunchedEffect(accountId, accountsState.allFinancialNodes) {
        if (accountId != null && accountId > 0L) {
            val allNodes = accountsState.allFinancialNodes
            val found = allNodes.firstOrNull { it.accountId == accountId }
                ?: allNodes.flatMap { it.children }.firstOrNull { it.accountId == accountId }

            if (found != null) {
                name = found.name
                val optionMatch = ACCOUNT_TYPE_OPTIONS.firstOrNull { it.subType == found.subType }
                if (optionMatch != null) {
                    selectedTypeOption = optionMatch
                }
                includeInNetWorth = found.includeInNetWorth
                stealthPercentageText =
                    if (found.displayPercentage < 100.0) found.displayPercentage.toInt()
                        .toString() else "100"
            }
        }
    }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            if (msg.contains("exists", ignoreCase = true)) {
                nameError = msg
                viewModel.clearUserMessage()
            } else {
                snackbarHostState.showSnackbar(msg)
                viewModel.clearUserMessage()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (accountId != null) "Edit Account" else "Create New Account",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    if (accountId != null && accountId > 0L) {
                        IconButton(onClick = {
                            viewModel.archiveAccount(accountId)
                            onNavigateBack()
                        }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Archive Account",
                                tint = finColors.expense
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Account Name
            MoneyManagerTextField(
                value = name,
                onValueChange = { name = it; nameError = null },
                label = "Account Name",
                placeholder = "e.g. Kotak Salary Bank",
                singleLine = true,
                isError = nameError != null,
                supportingText = {
                    nameError?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            // Account Type Selector Dropdown
            ExposedDropdownMenuBox(
                expanded = typeMenuExpanded,
                onExpandedChange = { typeMenuExpanded = it }
            ) {
                MoneyManagerTextField(
                    value = selectedTypeOption.label,
                    onValueChange = {},
                    readOnly = true,
                    label = "Account Category / Type",
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                ExposedDropdownMenu(
                    expanded = typeMenuExpanded,
                    onDismissRequest = { typeMenuExpanded = false }
                ) {
                    ACCOUNT_TYPE_OPTIONS.forEach { opt ->
                        DropdownMenuItem(
                            text = { Text(opt.label, fontWeight = FontWeight.Medium) },
                            onClick = {
                                selectedTypeOption = opt
                                typeMenuExpanded = false
                            }
                        )
                    }
                }
            }

            // Contextual Banner: Physical Capital Asset setup
            if (selectedTypeOption.subType == AccountSubType.PHYSICAL_ASSET) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = finColors.walletBlue.copy(alpha = 0.08f)
                    ),
                    border = BorderStroke(1.dp, finColors.walletBlue.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = finColors.walletBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Physical Assets (Vehicles, Real Estate, Bullion)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = finColors.walletBlue
                            )
                        }
                        Text(
                            text = "Physical assets track purchase costs, useful life, and automatic depreciation in your Net Worth & Investments hub. We recommend setting this up in the Asset Hub so it doesn't get left out.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onNavigateToCreateAsset,
                            colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                        ) {
                            Text("Open Asset Setup", fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Opening Balance (only on creation)
            if (accountId == null) {
                MoneyManagerTextField(
                    value = initialBalanceText,
                    onValueChange = { initialBalanceText = it },
                    label = "Initial Opening Balance (₹)",
                    placeholder = "0.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Credit Card Metadata Fields
            if (selectedTypeOption.subType == AccountSubType.CREDIT_CARD) {
                MoneyManagerTextField(
                    value = creditLimitText,
                    onValueChange = { creditLimitText = it },
                    label = "Credit Card Limit (₹)",
                    placeholder = "100000.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MoneyManagerTextField(
                        value = billingCycleDayText,
                        onValueChange = { billingCycleDayText = it },
                        label = "Statement Date (Day 1-31)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )

                    MoneyManagerTextField(
                        value = paymentDueDayText,
                        onValueChange = { paymentDueDayText = it },
                        label = "Due Date (Day 1-31)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Notes / Memo
            MoneyManagerTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes / Memo (Optional)",
                placeholder = "e.g. Account number, branch info",
                modifier = Modifier.fillMaxWidth()
            )

            // Net Worth Inclusion Switch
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
                        "Count this account in Net Worth and asset totals",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = includeInNetWorth,
                    onCheckedChange = { includeInNetWorth = it }
                )
            }

            if (selectedTypeOption.type == AccountType.INCOME) {
                MoneyManagerTextField(
                    value = stealthPercentageText,
                    onValueChange = { stealthPercentageText = it },
                    label = "Stealth Display Percentage (%)",
                    placeholder = "100 (Normal) or 70 (Stealth)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    if (name.isBlank()) {
                        nameError = "Name cannot be blank"
                        return@Button
                    }
                    if (name.isNotBlank()) {
                        val initialBal = initialBalanceText.toDoubleOrNull() ?: 0.0
                        val credLimit = creditLimitText.toDoubleOrNull() ?: 0.0
                        val cycleDay = billingCycleDayText.toIntOrNull() ?: 15
                        val dueDay = paymentDueDayText.toIntOrNull() ?: 5
                        val stealthPct =
                            stealthPercentageText.toDoubleOrNull()?.coerceIn(1.0, 100.0) ?: 100.0

                        if (accountId != null && accountId > 0L) {
                            viewModel.updateAccount(
                                accountId = accountId,
                                name = name,
                                type = selectedTypeOption.type,
                                subType = selectedTypeOption.subType,
                                creditLimit = credLimit,
                                billingCycleDay = cycleDay,
                                paymentDueDay = dueDay,
                                notes = notes,
                                includeInNetWorth = includeInNetWorth,
                                displayPercentage = stealthPct
                            )
                        } else {
                            viewModel.createAccount(
                                name = name,
                                type = selectedTypeOption.type,
                                subType = selectedTypeOption.subType,
                                initialBalance = initialBal,
                                creditLimit = credLimit,
                                billingCycleDay = cycleDay,
                                paymentDueDay = dueDay,
                                notes = notes,
                                includeInNetWorth = includeInNetWorth,
                                displayPercentage = stealthPct
                            )
                        }
                        onNavigateBack()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = if (accountId != null) "Update Account" else "Create Account",
                    fontWeight = FontWeight.Bold
                )
            }

            if (accountId != null && accountId > 0L) {
                OutlinedButton(
                    onClick = {
                        viewModel.archiveAccount(accountId)
                        onNavigateBack()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = finColors.expense),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Archive Account", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}
