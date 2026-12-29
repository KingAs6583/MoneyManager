package com.fidluc.moneymanager.feature.onboarding

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.security.BiometricStatus
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.icons.Envelope
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.core.utils.safeNavigationBarsPadding
import com.fidluc.moneymanager.core.utils.safeStatusBarPadding
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

data class OnboardingStep(
    val title: String,
    val subtitle: String,
    val description: String,
    val badge: String,
    val takeaway: String,
    val icon: ImageVector,
    val accentColor: Color
)

/**
 * Parses an optional opening balance entered during onboarding.
 * Blank input returns 0.0; commas, underscores, and whitespace are stripped.
 * Returns null for negative, non-finite (NaN/Infinity), or unparseable values.
 */
internal fun parseOptionalOpeningBalance(raw: String): Double? {
    val cleaned = raw.replace("_", "").trim()
    if (cleaned.isEmpty()) return 0.0
    val value = FinancialMathUtils.parseDecimalInput(cleaned) ?: return null
    if (value < 0.0) return null
    return if (value == 0.0) 0.0 else value
}

@Composable
fun OnboardingScreen(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    isSubmitting: Boolean = false,
    isRestoring: Boolean = false,
    biometricStatus: BiometricStatus = BiometricStatus.AVAILABLE,
    onNavigateToDriveRestore: () -> Unit = {},
    onRestoreLocalBackup: (treeUri: Uri, backupUri: Uri, password: String?) -> Unit = { _, _, _ -> },
    restoreErrorMessage: String? = null,
    onDismissRestoreError: () -> Unit = {},
    onCompleteSetup: ((
        currencySymbol: String,
        bankAccountName: String,
        bankBalance: Double,
        cashBalance: Double,
        enableBiometrics: Boolean
    ) -> Unit)? = null
) {
    val finColors = MaterialTheme.financialColors
    val primaryColor = MaterialTheme.colorScheme.primary
    var currentStage by rememberSaveable { mutableIntStateOf(0) } // 0 = Showcase Pager, 1 = Quick Setup

    BackHandler(enabled = currentStage == 1 && !isSubmitting && !isRestoring) {
        currentStage = 0
    }

    val steps = remember(finColors, primaryColor) {
        listOf(
            OnboardingStep(
                title = "Track Every Spend & Income",
                subtitle = "Simple Daily Money Flow",
                description = "Log daily expenses, salary, and account transfers in seconds-and see exactly where your money goes with clear monthly charts.",
                badge = "Daily Tracking",
                takeaway = "Tip: Moving money between your own bank and cash is a Transfer-not an expense.",
                icon = Icons.Outlined.ReceiptLong,
                accentColor = finColors.income
            ),
            OnboardingStep(
                title = "Plan with Virtual Envelopes",
                subtitle = "Smart Budget Buckets",
                description = "Set aside money for Rent, Groceries, or Savings right inside your existing bank balance-no extra bank accounts needed.",
                badge = "Budgeting",
                takeaway = "Tip: Split salary automatically with 50/30/20 rules: 50% Bills, 30% Wants & 20% Emergency Fund.",
                icon = Icons.Filled.Envelope,
                accentColor = finColors.transfer
            ),
            OnboardingStep(
                title = "Offline-First & Private",
                subtitle = "Your Data Stays Yours",
                description = "All records stay on your device with optional fingerprint lock and encrypted backups you control-zero ads, zero tracking.",
                badge = "Privacy First",
                takeaway = "Optional: Back up your encrypted data locally or to your own cloud drive.",
                icon = Icons.Default.Lock,
                accentColor = primaryColor
            )
        )
    }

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
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    TextButton(
                        onClick = onFinish,
                        enabled = !isSubmitting,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Skip",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Pager Body
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("onboarding_pager")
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
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = activeStep.accentColor,
                            contentColor = if (activeStep.accentColor == primaryColor) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                Color.White
                            }
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isLastPage) "Quick Setup" else "Continue",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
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
                isSubmitting = isSubmitting,
                isRestoring = isRestoring,
                biometricStatus = biometricStatus,
                onBack = { currentStage = 0 },
                onSkip = onFinish,
                onNavigateToDriveRestore = onNavigateToDriveRestore,
                onRestoreLocalBackup = onRestoreLocalBackup,
                restoreErrorMessage = restoreErrorMessage,
                onDismissRestoreError = onDismissRestoreError,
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
    isSubmitting: Boolean,
    isRestoring: Boolean,
    biometricStatus: BiometricStatus,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onNavigateToDriveRestore: () -> Unit,
    onRestoreLocalBackup: (treeUri: Uri, backupUri: Uri, password: String?) -> Unit,
    restoreErrorMessage: String?,
    onDismissRestoreError: () -> Unit,
    onComplete: (currencySymbol: String, bankAccountName: String, bankBalance: Double, cashBalance: Double, enableBiometrics: Boolean) -> Unit
) {
    val isBusy = isSubmitting || isRestoring
    val isBiometricAvailable = biometricStatus == BiometricStatus.AVAILABLE
    val detectedSymbol = remember { LocaleCurrencyHelper.getDefaultCurrencySymbol() }
    val commonCurrencies = remember(detectedSymbol) {
        val baseList = listOf("₹", "$", "€", "£", "¥", "C$", "A$", "CHF")
        val result = LinkedHashSet<String>()
        if (detectedSymbol.isNotBlank()) {
            result.add(detectedSymbol)
        }
        result.addAll(baseList)
        result.toList()
    }

    var selectedCurrency by rememberSaveable {
        mutableStateOf(detectedSymbol.ifBlank { "₹" })
    }
    var bankNameText by rememberSaveable { mutableStateOf("") }
    var bankBalanceText by rememberSaveable { mutableStateOf("") }
    var bankBalanceError by rememberSaveable { mutableStateOf<String?>(null) }
    var cashBalanceText by rememberSaveable { mutableStateOf("") }
    var cashBalanceError by rememberSaveable { mutableStateOf<String?>(null) }
    var enableBiometrics by rememberSaveable { mutableStateOf(false) }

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
            IconButton(onClick = onBack, enabled = !isBusy) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            TextButton(
                onClick = onSkip,
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                text = "Set up your currency and starting balances (all optional-you can edit anytime).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )

            OnboardingRestoreCard(
                onNavigateToDriveRestore = onNavigateToDriveRestore,
                onRestoreLocalBackup = onRestoreLocalBackup,
                isRestoring = isRestoring || isSubmitting,
                restoreErrorMessage = restoreErrorMessage,
                onDismissRestoreError = onDismissRestoreError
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
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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

            val currencyVisualTransformation = rememberCurrencyVisualTransformation()
            val updateOpeningBalanceInput: (String) -> String = { input ->
                val isSanitizable = input.all {
                    it in '0'..'9' || it == '.' || it == ',' || it == '_' || it.isWhitespace()
                }
                if (isSanitizable) NumericInputGrouping.sanitizeDecimalInput(input, maxDecimals = 2)
                else input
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
                    placeholder = { Text("e.g., Salary Account, Savings Bank") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = bankBalanceText,
                    onValueChange = {
                        bankBalanceText = updateOpeningBalanceInput(it)
                        bankBalanceError = null
                    },
                    label = { Text("Opening Bank Balance") },
                    placeholder = { Text("0.00") },
                    prefix = { Text("$selectedCurrency ") },
                    isError = bankBalanceError != null,
                    supportingText = bankBalanceError?.let { err -> { Text(err) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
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
                    onValueChange = {
                        cashBalanceText = updateOpeningBalanceInput(it)
                        cashBalanceError = null
                    },
                    label = { Text("Physical Cash Amount") },
                    placeholder = { Text("0.00") },
                    prefix = { Text("$selectedCurrency ") },
                    isError = cashBalanceError != null,
                    supportingText = cashBalanceError?.let { err -> { Text(err) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                            text = when (biometricStatus) {
                                BiometricStatus.AVAILABLE -> "Enforce fingerprint / face unlock"
                                BiometricStatus.NONE_ENROLLED ->
                                    "No fingerprint, face, or device PIN set up yet. Enable later in Settings."

                                BiometricStatus.NO_HARDWARE,
                                BiometricStatus.UNSUPPORTED ->
                                    "Biometric lock isn't available on this device."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isBiometricAvailable && enableBiometrics,
                        onCheckedChange = { enableBiometrics = it },
                        enabled = isBiometricAvailable && !isBusy,
                        modifier = Modifier.testTag("onboarding_biometric_switch")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        // Get Started Action Button
        Button(
            onClick = {
                val bankBal = parseOptionalOpeningBalance(bankBalanceText)
                val cashBal = parseOptionalOpeningBalance(cashBalanceText)
                bankBalanceError =
                    if (bankBal == null) "Enter a valid amount (0 or higher)" else null
                cashBalanceError =
                    if (cashBal == null) "Enter a valid amount (0 or higher)" else null
                if (bankBal == null || cashBal == null) return@Button
                val finalBankName = bankNameText.trim()
                onComplete(
                    selectedCurrency.ifBlank { detectedSymbol.ifBlank { "$" } },
                    finalBankName,
                    bankBal,
                    cashBal,
                    isBiometricAvailable && enableBiometrics
                )
            },
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .heightIn(min = 52.dp),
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
                if (isSubmitting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = "Get Started",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
}

@Composable
private fun OnboardingPageContent(
    step: OnboardingStep
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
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

        // Plain-English Takeaway Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = step.accentColor.copy(alpha = 0.08f)
            ),
            border = CardDefaults.outlinedCardBorder().copy(
                brush = SolidColor(step.accentColor.copy(alpha = 0.25f))
            )
        ) {
            Text(
                text = step.takeaway,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            )
        }
    }
}

