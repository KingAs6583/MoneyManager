package com.fidluc.moneymanager.feature.onboarding

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.core.utils.safeNavigationBarsPadding
import com.fidluc.moneymanager.core.utils.safeStatusBarPadding
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

data class OnboardingStep(
    val title: String,
    val subtitle: String,
    val description: String,
    val badge: String,
    val formulaHighlight: String,
    val icon: ImageVector,
    val accentColor: Color
)

@Composable
fun OnboardingScreen(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToDriveRestore: () -> Unit = {},
    onRestoreLocalBackup: (treeUri: Uri, backupUri: Uri, password: String?) -> Unit = { _, _, _ -> },
    onCompleteSetup: ((
        currencySymbol: String,
        bankAccountName: String,
        bankBalance: Double,
        cashBalance: Double,
        enableBiometrics: Boolean
    ) -> Unit)? = null
) {
    val finColors = MaterialTheme.financialColors
    var currentStage by remember { mutableIntStateOf(0) } // 0 = Showcase Pager, 1 = Quick Setup

    val steps = listOf(
        OnboardingStep(
            title = "Double-Entry Bookkeeping",
            subtitle = "Balanced Financial Ledger",
            description = "Every transaction records perfectly balanced debit and credit entries behind the scenes, ensuring your accounts never drift while keeping daily input frictionless and simple.",
            badge = "Ledger Engine",
            formulaHighlight = "Assets = Liabilities + Equity + (Income - Expense)",
            icon = Icons.Default.Lock,
            accentColor = finColors.income
        ),
        OnboardingStep(
            title = "Virtual Envelope Buckets",
            subtitle = "Dynamic Cash Split Overlay",
            description = "Divide your liquid money into virtual spending and savings envelopes without opening multiple physical bank accounts or cluttering your ledger.",
            badge = "Budget Overlay",
            formulaHighlight = "Sum Envelopes + Unallocated Pool = Total Liquid Cash",
            icon = Icons.AutoMirrored.Filled.List,
            accentColor = finColors.transfer
        ),
        OnboardingStep(
            title = "The Gold Rule & Assets",
            subtitle = "Capitalization & Sunk Cost Splits",
            description = "Durable purchases (gadgets, gold, vehicles) are capitalized as Assets reflecting real liquidation value, while frictional taxes and charges post immediately to Expenses.",
            badge = "Asset Capitalization",
            formulaHighlight = "Debit Asset (Base Value) + Debit Expense (Taxes/Fees) = Credit Liquid Account",
            icon = Icons.Default.Star,
            accentColor = finColors.gold
        ),
        OnboardingStep(
            title = "Private Vault & Cloud Backup",
            subtitle = "Local-First Ledger - Google Drive Sync",
            description = "Your financial data stays securely on your device with biometric lock. Connect your personal Google Drive to safely back up encrypted snapshots for seamless multi-device recovery without tracking.",
            badge = "Private Cloud Backup",
            formulaHighlight = "Local-First Storage - Hardware Biometrics - Google Drive Sync",
            icon = Icons.Default.Check,
            accentColor = MaterialTheme.colorScheme.primary
        )
    )

    val pagerState = rememberPagerState(pageCount = { steps.size })
    val scope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeStatusBarPadding()
    ) {
        if (currentStage == 0) {
            // Stage 0: Interactive Feature Carousel
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar with Universal Skip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Money Manager",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    TextButton(onClick = onFinish) {
                        Text(
                            text = "Skip",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Pager Body
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { pageIndex ->
                    OnboardingPageContent(step = steps[pageIndex])
                }

                // Bottom Navigation & Actions
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .safeNavigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Dot Indicators
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(steps.size) { index ->
                            val isSelected = pagerState.currentPage == index
                            val width = if (isSelected) 24.dp else 8.dp
                            val color =
                                if (isSelected) steps[pagerState.currentPage].accentColor else MaterialTheme.colorScheme.outline
                            Box(
                                modifier = Modifier
                                    .height(8.dp)
                                    .width(width)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                        }
                    }

                    // Action Button
                    val isLastPage = pagerState.currentPage == steps.size - 1
                    val activeStep = steps[pagerState.currentPage]

                    Button(
                        onClick = {
                            if (isLastPage) {
                                currentStage = 1 // Advance to Quick Setup
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = activeStep.accentColor,
                            contentColor = if (activeStep.accentColor == finColors.gold) Color.Black else Color.White
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isLastPage) "Quick Setup" else "Continue",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = if (isLastPage) Icons.Default.PlayArrow else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // Stage 1: Quick Setup Screen
            QuickSetupContent(
                onBack = { currentStage = 0 },
                onSkip = onFinish,
                onNavigateToDriveRestore = onNavigateToDriveRestore,
                onRestoreLocalBackup = onRestoreLocalBackup,
                onComplete = { symbol, bankName, bankBal, cashBal, biometrics ->
                    if (onCompleteSetup != null) {
                        onCompleteSetup(symbol, bankName, bankBal, cashBal, biometrics)
                    } else {
                        onFinish()
                    }
                }
            )
        }
    }
}

@Composable
private fun QuickSetupContent(
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onNavigateToDriveRestore: () -> Unit,
    onRestoreLocalBackup: (treeUri: Uri, backupUri: Uri, password: String?) -> Unit,
    onComplete: (currencySymbol: String, bankAccountName: String, bankBalance: Double, cashBalance: Double, enableBiometrics: Boolean) -> Unit
) {
    val detectedSymbol = remember { LocaleCurrencyHelper.getDefaultCurrencySymbol() }
    val commonCurrencies = remember(detectedSymbol) {
        val baseList = listOf("₹", "$", "€", "£", "¥", "C$", "A$", "CHF", "¤")
        val result = LinkedHashSet<String>()
        if (detectedSymbol.isNotBlank()) {
            result.add(detectedSymbol)
        }
        result.addAll(baseList)
        result.toList()
    }

    var selectedCurrency by remember {
        mutableStateOf(if (detectedSymbol.isNotBlank()) detectedSymbol else "₹")
    }
    var bankNameText by remember { mutableStateOf("") }
    var bankBalanceText by remember { mutableStateOf("") }
    var cashBalanceText by remember { mutableStateOf("") }
    var enableBiometrics by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeNavigationBarsPadding()
            .imePadding()
    ) {
        // Top Bar with Back and Universal Skip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            TextButton(onClick = onSkip) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Quick Setup",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = "Personalize your vault. All opening balances are strictly optional and can be adjusted anytime in Settings or Accounts.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )

            OnboardingRestoreCard(
                onNavigateToDriveRestore = onNavigateToDriveRestore,
                onRestoreLocalBackup = onRestoreLocalBackup
            )

            // Currency Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Base Currency Symbol",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(commonCurrencies, key = { it }) { symbol ->
                        val isSelected = symbol == selectedCurrency
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCurrency = symbol },
                            label = {
                                Text(
                                    symbol,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            // Primary Bank Account
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Primary Bank Account (Optional)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = bankNameText,
                    onValueChange = { bankNameText = it },
                    label = { Text("Bank Name") },
                    placeholder = { Text("e.g., Checking Account, Chase, HDFC") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = bankBalanceText,
                    onValueChange = { bankBalanceText = it },
                    label = { Text("Opening Bank Balance") },
                    placeholder = { Text("0.00") },
                    prefix = { Text(selectedCurrency + " ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Physical Cash in Hand (Optional)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cash in Hand (Optional)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = cashBalanceText,
                    onValueChange = { cashBalanceText = it },
                    label = { Text("Physical Cash Amount") },
                    placeholder = { Text("0.00") },
                    prefix = { Text(selectedCurrency + " ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Biometric Switch
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = 0.5f
                    )
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Biometric App Lock",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Enforce fingerprint / face unlock",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enableBiometrics,
                        onCheckedChange = { enableBiometrics = it }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        // Get Started Action Button
        Button(
            onClick = {
                val bankBal = bankBalanceText.toDoubleOrNull() ?: 0.0
                val cashBal = cashBalanceText.toDoubleOrNull() ?: 0.0
                val finalBankName = bankNameText.trim()
                onComplete(
                    selectedCurrency.ifBlank { "$" },
                    finalBankName,
                    bankBal,
                    cashBal,
                    enableBiometrics
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .height(52.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Get Started",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun OnboardingPageContent(
    step: OnboardingStep
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Hero Icon with Ambient Glow
        Box(
            modifier = Modifier
                .size(100.dp)
                .clip(CircleShape)
                .background(step.accentColor.copy(alpha = 0.12f))
                .border(1.5.dp, step.accentColor.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = step.icon,
                contentDescription = null,
                tint = step.accentColor,
                modifier = Modifier.size(48.dp)
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Badge
        Text(
            text = step.badge.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = step.accentColor,
            letterSpacing = 1.sp,
            modifier = Modifier
                .background(step.accentColor.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Title & Subtitle
        Text(
            text = step.title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Text(
            text = step.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = step.accentColor,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Description
        Text(
            text = step.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Formula / Technical Standard Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = CardDefaults.outlinedCardBorder().copy(
                brush = SolidColor(MaterialTheme.colorScheme.outline)
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "ENGINE RULE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = step.formulaHighlight,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = step.accentColor,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
