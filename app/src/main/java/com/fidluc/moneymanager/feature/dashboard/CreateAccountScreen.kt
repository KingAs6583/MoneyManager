package com.fidluc.moneymanager.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.database.model.AccountSubType
import com.fidluc.moneymanager.database.model.AccountType
import com.fidluc.moneymanager.ui.theme.financialColors

private data class AccountTypeOption(
    val label: String,
    val type: AccountType,
    val subType: AccountSubType
)

private val ACCOUNT_TYPE_OPTIONS = listOf(
    AccountTypeOption("Bank Checking / Savings Account", AccountType.ASSET, AccountSubType.BANK),
    AccountTypeOption("Cash Wallet", AccountType.ASSET, AccountSubType.CASH),
    AccountTypeOption("Credit Card", AccountType.LIABILITY, AccountSubType.CREDIT_CARD),
    AccountTypeOption("Brokerage / Investment Account", AccountType.ASSET, AccountSubType.BROKERAGE),
    AccountTypeOption("Physical Capital Asset / Vehicle / Equipment", AccountType.ASSET, AccountSubType.PHYSICAL_ASSET),
    AccountTypeOption("Money Lent / Receivable (AR)", AccountType.ASSET, AccountSubType.RECEIVABLE),
    AccountTypeOption("Money Borrowed / Personal Loan (AP)", AccountType.LIABILITY, AccountSubType.PAYABLE)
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
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    var name by remember { mutableStateOf("") }
    var initialBalanceText by remember { mutableStateOf("") }
    var creditLimitText by remember { mutableStateOf("") }
    var billingCycleDayText by remember { mutableStateOf("15") }
    var paymentDueDayText by remember { mutableStateOf("5") }
    var notes by remember { mutableStateOf("") }
    var selectedTypeOption by remember { mutableStateOf(ACCOUNT_TYPE_OPTIONS.first()) }

    var typeMenuExpanded by remember { mutableStateOf(false) }

    // Pre-fill existing account if editing
    LaunchedEffect(accountId, uiState.financialAccountNodes) {
        if (accountId != null && accountId > 0L) {
            val allNodes = uiState.financialAccountNodes
            val found = allNodes.firstOrNull { it.accountId == accountId }
                ?: allNodes.flatMap { it.children }.firstOrNull { it.accountId == accountId }

            if (found != null) {
                name = found.name
                val optionMatch = ACCOUNT_TYPE_OPTIONS.firstOrNull { it.subType == found.subType }
                if (optionMatch != null) {
                    selectedTypeOption = optionMatch
                }
            }
        }
    }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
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
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Account Name") },
                placeholder = { Text("e.g. Kotak Salary Bank") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Account Type Selector Dropdown
            ExposedDropdownMenuBox(
                expanded = typeMenuExpanded,
                onExpandedChange = { typeMenuExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedTypeOption.label,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Account Category / Type") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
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

            // Opening Balance (only on creation)
            if (accountId == null) {
                OutlinedTextField(
                    value = initialBalanceText,
                    onValueChange = { initialBalanceText = it },
                    label = { Text("Initial Opening Balance (₹)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Credit Card Metadata Fields
            if (selectedTypeOption.subType == AccountSubType.CREDIT_CARD) {
                OutlinedTextField(
                    value = creditLimitText,
                    onValueChange = { creditLimitText = it },
                    label = { Text("Credit Card Limit (₹)") },
                    placeholder = { Text("100000.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = billingCycleDayText,
                        onValueChange = { billingCycleDayText = it },
                        label = { Text("Statement Date (Day 1-31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedTextField(
                        value = paymentDueDayText,
                        onValueChange = { paymentDueDayText = it },
                        label = { Text("Due Date (Day 1-31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Notes / Memo
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes / Memo (Optional)") },
                placeholder = { Text("e.g. Account number, branch info") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        val initialBal = initialBalanceText.toDoubleOrNull() ?: 0.0
                        val credLimit = creditLimitText.toDoubleOrNull() ?: 0.0
                        val cycleDay = billingCycleDayText.toIntOrNull() ?: 15
                        val dueDay = paymentDueDayText.toIntOrNull() ?: 5

                        if (accountId != null && accountId > 0L) {
                            viewModel.updateAccount(
                                accountId = accountId,
                                name = name,
                                type = selectedTypeOption.type,
                                subType = selectedTypeOption.subType,
                                creditLimit = credLimit,
                                billingCycleDay = cycleDay,
                                paymentDueDay = dueDay,
                                notes = notes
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
                                notes = notes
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
