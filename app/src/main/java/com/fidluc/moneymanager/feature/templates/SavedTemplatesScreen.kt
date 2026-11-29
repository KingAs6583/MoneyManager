package com.fidluc.moneymanager.feature.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.icons.ArrowDropDown
import com.fidluc.moneymanager.core.ui.icons.ArrowDropUp
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.NumberScaleSystem
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Saved Templates management screen.
 * Displays all recurring templates with manual reordering, tap-to-edit,
 * and a 1-tap booking flow backed by a double-entry confirmation bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedTemplatesScreen(
    viewModel: SavedTemplatesViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCreateTemplate: () -> Unit,
    onNavigateToEditTemplate: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val templatesUiState by viewModel.templatesUiState.collectAsStateWithLifecycle()
    val accountsMap by viewModel.accountMapState.collectAsStateWithLifecycle()
    val envelopesMap by viewModel.envelopeMapState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearUserMessage()
        }
    }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var pendingDeleteTemplateId by remember { mutableStateOf<Long?>(null) }

    AppScreenContainer(
        modifier = modifier.fillMaxSize(),
        topBar = {
            DrilldownTopBar(
                title = "Saved Templates",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More Options",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TopBarOverflowMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            TopBarOverflowMenuItem(
                                text = "New Template",
                                icon = Icons.Default.Add,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToCreateTemplate()
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToCreateTemplate,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = CircleShape
            ) {
                Icon(Icons.Default.Add, contentDescription = "New Template")
            }
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true
    ) { innerPadding ->
        if (templatesUiState.templates.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        text = "No saved templates",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Create templates for rapid 1-tap booking",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = onNavigateToCreateTemplate) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Template")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = screenListContentPadding(hasFab = true),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = templatesUiState.templates,
                    key = { _, item -> item.id }
                ) { index, template ->
                    TemplateItemCard(
                        template = template,
                        index = index,
                        totalCount = templatesUiState.templates.size,
                        fromAccountName = accountsMap[template.fromAccountId]
                            ?: "Account #${template.fromAccountId}",
                        toAccountName = accountsMap[template.toAccountId]
                            ?: "Account #${template.toAccountId}",
                        envelopeName = template.envelopeId?.let { envelopesMap[it] },
                        onMoveUp = { viewModel.onMoveUp(index) },
                        onMoveDown = { viewModel.onMoveDown(index) },
                        onBookClicked = { viewModel.onBookTemplateClicked(template) },
                        onEditClicked = { onNavigateToEditTemplate(template.id) },
                        onDeleteClicked = { pendingDeleteTemplateId = template.id },
                        formattedAmount = if (template.amount > 0.0) formatter.formatOverview(
                            template.amount
                        ) else "Variable"
                    )
                }
            }
        }

        pendingDeleteTemplateId?.let { templateId ->
            ConfirmationDialog(
                title = "Delete Template",
                message = "Remove this saved transaction template? Existing ledger transactions booked from it will remain intact.",
                confirmButtonText = "Delete",
                isDestructive = true,
                onConfirm = {
                    viewModel.onDeleteTemplate(templateId)
                    pendingDeleteTemplateId = null
                },
                onDismiss = { pendingDeleteTemplateId = null }
            )
        }

        // 1-Tap Booking Double-Entry Confirmation Bottom Sheet
        templatesUiState.pendingBookingTemplate?.let { template ->
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val fromAccount =
                accountsMap[template.fromAccountId] ?: "Account #${template.fromAccountId}"
            val toAccount = accountsMap[template.toAccountId] ?: "Account #${template.toAccountId}"

            MoneyManagerModalBottomSheet(
                onDismissRequest = { viewModel.onDismissBookingSheet() },
                sheetState = sheetState
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Confirm Booking",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = template.title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    // Double-entry legs preview
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Ledger Posting Legs:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Debit:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                toAccount,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Credit:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                fromAccount,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (template.hasTax) {
                            val taxAccount =
                                template.taxAccountId?.let { accountsMap[it] } ?: "Tax Account"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Tax Split (${template.taxRate}%):",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    taxAccount,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Editable amount
                    OutlinedTextField(
                        value = templatesUiState.bookingAmountInput,
                        onValueChange = { viewModel.onUpdateBookingAmount(it) },
                        label = { Text("Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Quick denomination addition chips
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val quickIncrements =
                            if (formatter.numberScaleSystem == NumberScaleSystem.INDIAN) {
                                listOf(100, 500, 1000, 2000)
                            } else {
                                listOf(5, 10, 20, 50)
                            }
                        quickIncrements.forEach { increment ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val current =
                                        templatesUiState.bookingAmountInput.toDoubleOrNull() ?: 0.0
                                    val newAmt = current + increment
                                    viewModel.onUpdateBookingAmount(
                                        if (newAmt % 1.0 == 0.0) newAmt.toLong()
                                            .toString() else newAmt.toString()
                                    )
                                },
                                label = {
                                    Text(
                                        "+${formatter.currencySymbol}$increment",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            )
                        }
                    }

                    if (template.hasTax) {
                        val bookingAmt =
                            templatesUiState.bookingAmountInput.toDoubleOrNull() ?: template.amount
                        val isIncome = template.transactionType.equals("INCOME", ignoreCase = true)
                        val previewText = if (isIncome) {
                            val taxRate = template.taxRate.coerceAtLeast(0.0)
                            val taxAmount =
                                FinancialMathUtils.roundFiat(bookingAmt * (taxRate / 100.0))
                            val netDeposit = FinancialMathUtils.roundFiat(bookingAmt - taxAmount)
                            "Withholding Split: Net Deposit ${formatter.formatOverview(netDeposit)} + Tax Deducted ${
                                formatter.formatOverview(
                                    taxAmount
                                )
                            } = Gross Income ${formatter.formatOverview(bookingAmt)}"
                        } else {
                            val isInc = template.taxMode.equals("INCLUSIVE", ignoreCase = true)
                            val breakdown = if (isInc) {
                                FinancialMathUtils.extractInclusiveGst(bookingAmt, template.taxRate)
                            } else {
                                FinancialMathUtils.calculateGstAddition(
                                    bookingAmt,
                                    template.taxRate
                                )
                            }
                            "Tax Split: Net ${formatter.formatOverview(breakdown.baseAmount)} + Tax ${
                                formatter.formatOverview(
                                    breakdown.gstAmount
                                )
                            } = Total ${formatter.formatOverview(breakdown.totalAmount)}"
                        }

                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Confirm Action Button
                    Button(
                        onClick = { viewModel.onConfirmBooking() },
                        enabled = !templatesUiState.isBooking,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        if (templatesUiState.isBooking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Confirm Booking", fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun TemplateItemCard(
    template: TransactionBookmarkEntity,
    index: Int,
    totalCount: Int,
    fromAccountName: String,
    toAccountName: String,
    envelopeName: String?,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onBookClicked: () -> Unit,
    onEditClicked: () -> Unit,
    onDeleteClicked: () -> Unit,
    formattedAmount: String
) {
    val finColors = MaterialTheme.financialColors
    val badgeColor = when (template.transactionType.uppercase()) {
        "INCOME" -> finColors.income
        "TRANSFER" -> finColors.transfer
        else -> finColors.expense
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEditClicked),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(badgeColor.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = template.transactionType.uppercase(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                    }
                    if (template.hasTax) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${template.taxRate}% Tax",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = template.title,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = formattedAmount,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (template.amount > 0.0) badgeColor else MaterialTheme.colorScheme.outline
                )
            }

            // Route representation: From -> To
            Text(
                text = "$fromAccountName → $toAccountName${if (envelopeName != null) " • $envelopeName" else ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Bottom action row: Reorder controls + Book Now + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Reorder arrows
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = index > 0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDropUp,
                            contentDescription = "Move Up",
                            tint = if (index > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = index < totalCount - 1,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Move Down",
                            tint = if (index < totalCount - 1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onBookClicked,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = badgeColor.copy(alpha = 0.15f),
                            contentColor = badgeColor
                        )
                    ) {
                        Text("Book Now", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    IconButton(
                        onClick = onDeleteClicked,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}
