package com.fidluc.moneymanager.feature.tax

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.InlineDisclaimerStrip
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.domain.tax.TaxBracketModel
import com.fidluc.moneymanager.domain.tax.TaxProfileParser
import com.fidluc.moneymanager.feature.tax.components.TaxBracketRowItem
import com.fidluc.moneymanager.feature.tax.components.TaxJsonEditorTab
import com.fidluc.moneymanager.feature.tax.components.TaxParametersSection
import com.fidluc.moneymanager.feature.tax.components.TaxProfileMetadataSection
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated full-screen route for building and editing universal tax templates.
 * Replaces modal bottom sheet to eliminate viewport clipping, IME collisions, and gesture ambiguity.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaxTemplateEditorScreen(
    templateId: String?,
    taxTemplateRepository: TaxTemplateRepository,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    var initialTemplate by remember { mutableStateOf<TaxTemplateEntity?>(null) }
    var isLoaded by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Multi-Row Builder, 1: JSON Editor
    var displayName by remember { mutableStateOf("") }
    var countryCode by remember { mutableStateOf("GLOBAL") }
    var currencyCode by remember { mutableStateOf("USD") }
    var fyStartMonthText by remember { mutableStateOf("1") }
    var standardDeductionText by remember { mutableStateOf("0.0") }

    // Capital Gains
    var stcgRateText by remember { mutableStateOf("15.0") }
    var ltcgRateText by remember { mutableStateOf("10.0") }
    var ltcgExemptionText by remember { mutableStateOf("0.0") }
    var equityHoldingDaysText by remember { mutableStateOf("365") }
    var otherAssetHoldingDaysText by remember { mutableStateOf("730") }
    var advanceTaxThreshold by remember { mutableDoubleStateOf(0.0) }
    var advanceTaxScheduleJson by remember { mutableStateOf("[]") }

    // Indirect and Withholding
    var indirectTaxName by remember { mutableStateOf("Tax") }
    var indirectTaxRateText by remember { mutableStateOf("0.0") }
    var indirectTaxMode by remember { mutableStateOf("EXCLUSIVE") }
    var withholdingTaxName by remember { mutableStateOf("Withholding") }
    var withholdingTaxRateText by remember { mutableStateOf("0.0") }

    // Cess & Rebate
    var cessRateText by remember { mutableStateOf("0.0") }
    var rebateLimitText by remember { mutableStateOf("0.0") }

    // Country-Adaptive Rules (DB-driven)
    var rebateMode by remember { mutableStateOf("NONE") }
    var maxRebateAmountText by remember { mutableStateOf("0.0") }
    var allowItemizedDeductions by remember { mutableStateOf(true) }
    var allowStclAgainstLtcg by remember { mutableStateOf(true) }
    var otherLtcgRateText by remember { mutableStateOf("12.5") }
    var applyCessToCapitalGains by remember { mutableStateOf(true) }

    // Multi-Row Brackets state (parallel stable IDs keep text fields from resetting on keystrokes)
    val bracketList = remember { mutableStateListOf<TaxBracketModel>() }
    val bracketRowIds = remember { mutableStateListOf<Long>() }
    var nextBracketRowId by remember { mutableLongStateOf(0L) }
    var bracketSyncVersion by remember { mutableIntStateOf(0) }
    var initialFormSnapshot by remember { mutableStateOf<String?>(null) }

    fun resetBracketRows(newRows: List<TaxBracketModel>) {
        bracketList.clear()
        bracketRowIds.clear()
        newRows.forEach { row ->
            bracketList.add(row)
            bracketRowIds.add(nextBracketRowId++)
        }
        bracketSyncVersion++
    }

    // Raw JSON Editor state
    var rawBracketsJson by remember { mutableStateOf("[]") }
    var jsonError by remember { mutableStateOf<String?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var isSaving by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    fun buildFormSnapshot(): String = listOf(
        displayName,
        countryCode,
        currencyCode,
        fyStartMonthText,
        standardDeductionText,
        stcgRateText,
        ltcgRateText,
        ltcgExemptionText,
        equityHoldingDaysText,
        otherAssetHoldingDaysText,
        advanceTaxThreshold.toString(),
        advanceTaxScheduleJson,
        indirectTaxName,
        indirectTaxRateText,
        indirectTaxMode,
        withholdingTaxName,
        withholdingTaxRateText,
        cessRateText,
        rebateLimitText,
        rebateMode,
        maxRebateAmountText,
        allowItemizedDeductions.toString(),
        allowStclAgainstLtcg.toString(),
        otherLtcgRateText,
        applyCessToCapitalGains.toString(),
        rawBracketsJson,
        TaxProfileParser.serializeBrackets(bracketList)
    ).joinToString("|")

    // Load initial template data
    LaunchedEffect(templateId) {
        if (!templateId.isNullOrBlank()) {
            val template = taxTemplateRepository.getTemplateById(templateId)
            initialTemplate = template
            if (template != null) {
                displayName = template.displayName
                countryCode = template.countryCode
                currencyCode = template.currencyCode
                fyStartMonthText = template.fiscalYearStartMonth.toString()
                standardDeductionText =
                    if (template.standardDeduction > 0.0) template.standardDeduction.toString() else "0.0"

                stcgRateText = (template.stcgRate * 100.0).toString()
                ltcgRateText = (template.ltcgRate * 100.0).toString()
                ltcgExemptionText = template.ltcgAnnualExemption.toString()
                equityHoldingDaysText = template.equityHoldingPeriodDays.toString()
                otherAssetHoldingDaysText = template.otherAssetHoldingPeriodDays.toString()
                advanceTaxThreshold = template.advanceTaxThreshold
                advanceTaxScheduleJson = template.advanceTaxScheduleJson

                indirectTaxName = template.indirectTaxName
                indirectTaxRateText = template.defaultIndirectTaxRate.toString()
                indirectTaxMode = template.defaultIndirectTaxMode
                withholdingTaxName = template.withholdingTaxName
                withholdingTaxRateText = template.defaultWithholdingRate.toString()

                cessRateText = template.cessOrSurtaxPct.toString()
                rebateLimitText = template.zeroTaxRebateLimit.toString()

                rebateMode = template.rebateMode
                maxRebateAmountText = template.maxRebateAmount.toString()
                allowItemizedDeductions = template.allowItemizedDeductions
                allowStclAgainstLtcg = template.allowStclAgainstLtcg
                otherLtcgRateText = (template.otherLtcgRate * 100.0).toString()
                applyCessToCapitalGains = template.applyCessToCapitalGains

                val parsed = TaxProfileParser.parseBrackets(template.incomeTaxBracketsJson)
                resetBracketRows(
                    parsed.ifEmpty {
                        listOf(
                            TaxBracketModel(upTo = 50000.0, rate = 0.0),
                            TaxBracketModel(upTo = 1.0E12, rate = 15.0)
                        )
                    }
                )
                rawBracketsJson = template.incomeTaxBracketsJson
            }
        } else {
            displayName = "Custom Tax Profile"
            resetBracketRows(
                listOf(
                    TaxBracketModel(upTo = 50000.0, rate = 0.0),
                    TaxBracketModel(upTo = 1.0E12, rate = 15.0)
                )
            )
            rawBracketsJson = TaxProfileParser.serializeBrackets(bracketList)
        }
        initialFormSnapshot = buildFormSnapshot()
        isLoaded = true
    }

    val isEditMode = initialTemplate != null
    val canDelete = isEditMode && initialTemplate?.isCustom == true

    fun onSave() {
        if (isSaving) return
        val name = displayName.trim()
        if (name.isBlank()) {
            validationError = "Display name cannot be empty."
            return
        }
        val activeBrackets = if (selectedTab == 1) {
            TaxProfileParser.parseBrackets(rawBracketsJson)
        } else {
            bracketList
        }
        if (activeBrackets.isEmpty()) {
            validationError = if (selectedTab == 1) {
                "Income tax brackets JSON is invalid or empty. Please define at least one valid bracket."
            } else {
                "Please add at least one tax bracket slab."
            }
            return
        }
        if (activeBrackets.any { !it.upTo.isFinite() || it.upTo <= 0.0 || !it.rate.isFinite() || it.rate !in 0.0..100.0 }) {
            validationError =
                "All tax brackets must have finite positive upper bounds and rates between 0% and 100%."
            return
        }
        fun parseFiniteNonNeg(raw: String, label: String, max: Double? = null): Double? {
            if (raw.isBlank()) return 0.0
            val v = raw.trim().toDoubleOrNull()
            if (v == null || !v.isFinite() || v < 0.0 || (max != null && v > max)) {
                validationError = if (max != null) {
                    "$label must be a valid number between 0 and $max."
                } else {
                    "$label must be a valid non-negative number."
                }
                return null
            }
            return v
        }

        val fyMonthParsed =
            if (fyStartMonthText.isBlank()) 1 else fyStartMonthText.trim().toIntOrNull()
        if (fyMonthParsed == null || fyMonthParsed !in 1..12) {
            validationError = "Fiscal year start month must be between 1 and 12."
            return
        }
        val stdDed = parseFiniteNonNeg(standardDeductionText, "Standard deduction") ?: return
        val stcgPct = parseFiniteNonNeg(stcgRateText, "STCG rate (%)", 100.0) ?: return
        val ltcgPct = parseFiniteNonNeg(ltcgRateText, "LTCG rate (%)", 100.0) ?: return
        val ltcgExemption = parseFiniteNonNeg(ltcgExemptionText, "LTCG exemption") ?: return
        val holdingDaysParsed =
            if (equityHoldingDaysText.isBlank()) 365 else equityHoldingDaysText.trim().toIntOrNull()
        if (holdingDaysParsed == null || holdingDaysParsed < 1) {
            validationError = "Equity holding period must be at least 1 day."
            return
        }
        val otherHoldingDaysParsed =
            if (otherAssetHoldingDaysText.isBlank()) holdingDaysParsed * 2 else otherAssetHoldingDaysText.trim()
                .toIntOrNull()
        if (otherHoldingDaysParsed == null || otherHoldingDaysParsed < 1) {
            validationError = "Other asset holding period must be at least 1 day."
            return
        }
        val withholdingRate =
            parseFiniteNonNeg(withholdingTaxRateText, "Withholding tax rate (%)", 100.0) ?: return
        val indirectRate =
            parseFiniteNonNeg(indirectTaxRateText, "Indirect tax rate (%)", 100.0) ?: return
        val cessRate = parseFiniteNonNeg(cessRateText, "Cess/surtax rate (%)", 100.0) ?: return
        val rebateLimit = parseFiniteNonNeg(rebateLimitText, "Rebate limit") ?: return
        val maxRebate = parseFiniteNonNeg(maxRebateAmountText, "Max rebate amount") ?: return
        val otherLtcgPct = if (otherLtcgRateText.isBlank()) ltcgPct else {
            parseFiniteNonNeg(otherLtcgRateText, "Other LTCG rate (%)", 100.0) ?: return
        }

        validationError = null
        isSaving = true

        coroutineScope.launch {
            try {
                val cCode = countryCode.trim().ifBlank { "GLOBAL" }
                val curr = currencyCode.trim().ifBlank { "USD" }
                val stcgRate = stcgPct / 100.0
                val ltcgRate = ltcgPct / 100.0

                val finalBracketsJson = if (selectedTab == 1) {
                    rawBracketsJson
                } else {
                    TaxProfileParser.serializeBrackets(bracketList)
                }

                val targetId = if (initialTemplate != null) {
                    initialTemplate!!.id
                } else {
                    "${cCode.lowercase()}_custom_${System.currentTimeMillis()}"
                }

                val entity = TaxTemplateEntity(
                    id = targetId,
                    displayName = name,
                    countryCode = cCode,
                    currencyCode = curr,
                    isCustom = initialTemplate?.isCustom ?: true,
                    isDefault = initialTemplate?.isDefault ?: false,
                    fiscalYearStartMonth = fyMonthParsed,
                    standardDeduction = stdDed,
                    incomeTaxBracketsJson = finalBracketsJson,
                    zeroTaxRebateLimit = rebateLimit,
                    cessOrSurtaxPct = cessRate,
                    equityHoldingPeriodDays = holdingDaysParsed,
                    otherAssetHoldingPeriodDays = otherHoldingDaysParsed,
                    stcgRate = stcgRate,
                    ltcgRate = ltcgRate,
                    ltcgAnnualExemption = ltcgExemption,
                    advanceTaxThreshold = advanceTaxThreshold,
                    advanceTaxScheduleJson = advanceTaxScheduleJson,
                    defaultIndirectTaxRate = indirectRate,
                    defaultIndirectTaxMode = indirectTaxMode,
                    indirectTaxName = indirectTaxName.trim().ifBlank { "Tax" },
                    defaultWithholdingRate = withholdingRate,
                    withholdingTaxName = withholdingTaxName.trim().ifBlank { "Withholding" },
                    rebateMode = rebateMode,
                    maxRebateAmount = maxRebate,
                    allowItemizedDeductions = allowItemizedDeductions,
                    allowStclAgainstLtcg = allowStclAgainstLtcg,
                    otherLtcgRate = otherLtcgPct / 100.0,
                    applyCessToCapitalGains = applyCessToCapitalGains,
                    createdAt = initialTemplate?.createdAt ?: System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )

                taxTemplateRepository.insertOrUpdateTemplate(entity)
                taxTemplateRepository.setActiveTemplateId(entity.id)
                withContext(Dispatchers.Main) {
                    onNavigateBack()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                validationError = e.message ?: "Failed to save tax profile."
            } finally {
                isSaving = false
            }
        }
    }

    val handleDismissRequest: () -> Unit = {
        if (isLoaded && initialFormSnapshot != null && buildFormSnapshot() != initialFormSnapshot) {
            showDiscardDialog = true
        } else {
            onNavigateBack()
        }
    }

    // Intercept back navigation
    BackHandler(onBack = handleDismissRequest)

    AppScreenContainer(
        modifier = modifier.fillMaxSize(),
        topBar = {
            EditorTopBar(
                title = if (isEditMode) "Edit Tax Profile" else "Build Tax Profile",
                onDismiss = handleDismissRequest,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.TAX_PROFILE_RULES,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    if (canDelete) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            enabled = !isSaving
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Profile",
                                tint = finColors.expense
                            )
                        }
                    }
                    IconButton(
                        onClick = { onSave() },
                        enabled = !isSaving
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Save Profile",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true
    ) { innerPadding ->
        if (!isLoaded) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp))
            }
            return@AppScreenContainer
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Secondary Tab Row: Multi-Row Builder vs JSON Editor
            SecondaryTabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = {
                        val parsed = TaxProfileParser.parseBrackets(rawBracketsJson)
                        if (parsed.isNotEmpty()) {
                            bracketList.clear()
                            bracketList.addAll(parsed)
                        }
                        selectedTab = 0
                    },
                    text = { Text("Multi-Row Builder", fontWeight = FontWeight.SemiBold) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        rawBracketsJson = TaxProfileParser.serializeBrackets(bracketList)
                        selectedTab = 1
                    },
                    text = { Text("JSON Editor", fontWeight = FontWeight.SemiBold) }
                )
            }

            InlineDisclaimerStrip(
                text = "Estimates for informational use only — not tax or legal advice.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Section 1: Profile Core Metadata
                TaxProfileMetadataSection(
                    displayName = displayName,
                    onDisplayNameChange = { displayName = it },
                    countryCode = countryCode,
                    onCountryCodeChange = { countryCode = it.uppercase() },
                    currencyCode = currencyCode,
                    onCurrencyCodeChange = { currencyCode = it.uppercase() },
                    fyStartMonthText = fyStartMonthText,
                    onFyStartMonthChange = { fyStartMonthText = it },
                    standardDeductionText = standardDeductionText,
                    onStandardDeductionChange = { standardDeductionText = it }
                )

                if (selectedTab == 0) {
                    // Multi-Row Slabs Builder Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "INCOME TAX SLAB BRACKETS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.sp
                        )
                        OutlinedButton(
                            onClick = {
                                val lastUpTo = bracketList.lastOrNull()?.upTo ?: 0.0
                                val nextUpTo =
                                    if (lastUpTo < 1.0E11) lastUpTo + 500000.0 else 1.0E12
                                bracketList.add(TaxBracketModel(upTo = nextUpTo, rate = 20.0))
                                bracketRowIds.add(nextBracketRowId++)
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Add Slab",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Slab", fontSize = 11.sp)
                        }
                    }

                    // Slabs Rows
                    bracketList.forEachIndexed { index, bracket ->
                        val rowId = bracketRowIds.getOrElse(index) { index.toLong() }
                        TaxBracketRowItem(
                            bracket = bracket,
                            rowKey = rowId to bracketSyncVersion,
                            canDelete = bracketList.size > 1,
                            onUpdate = { updated -> bracketList[index] = updated },
                            onDelete = {
                                if (bracketList.size > 1) {
                                    bracketList.removeAt(index)
                                    if (index < bracketRowIds.size) {
                                        bracketRowIds.removeAt(index)
                                    }
                                }
                            }
                        )
                    }

                    // Section 3: Capital Gains, Deductions & Defaults
                    TaxParametersSection(
                        stcgRateText = stcgRateText,
                        onStcgRateChange = { stcgRateText = it },
                        ltcgRateText = ltcgRateText,
                        onLtcgRateChange = { ltcgRateText = it },
                        ltcgExemptionText = ltcgExemptionText,
                        onLtcgExemptionChange = { ltcgExemptionText = it },
                        equityHoldingDaysText = equityHoldingDaysText,
                        onEquityHoldingDaysChange = { equityHoldingDaysText = it },
                        withholdingTaxName = withholdingTaxName,
                        onWithholdingTaxNameChange = { withholdingTaxName = it },
                        withholdingTaxRateText = withholdingTaxRateText,
                        onWithholdingTaxRateChange = { withholdingTaxRateText = it },
                        indirectTaxName = indirectTaxName,
                        onIndirectTaxNameChange = { indirectTaxName = it },
                        indirectTaxRateText = indirectTaxRateText,
                        onIndirectTaxRateChange = { indirectTaxRateText = it },
                        cessRateText = cessRateText,
                        onCessRateChange = { cessRateText = it },
                        rebateLimitText = rebateLimitText,
                        onRebateLimitChange = { rebateLimitText = it }
                    )

                    // Section 4: Country-Adaptive Tax Rules (DB/JSON-driven)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Adaptive Country Rules",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("NONE", "FULL_REBATE", "MARGINAL_RELIEF").forEach { mode ->
                            androidx.compose.material3.FilterChip(
                                selected = rebateMode == mode,
                                onClick = { rebateMode = mode },
                                label = {
                                    Text(
                                        text = when (mode) {
                                            "FULL_REBATE" -> "Full Rebate"
                                            "MARGINAL_RELIEF" -> "Marginal"
                                            else -> "No Rebate"
                                        },
                                        fontSize = 11.sp
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.material3.OutlinedTextField(
                            value = maxRebateAmountText,
                            onValueChange = { maxRebateAmountText = it },
                            label = { Text("Max Rebate (0=Full)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = otherLtcgRateText,
                            onValueChange = { otherLtcgRateText = it },
                            label = { Text("Other LTCG %") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        androidx.compose.material3.FilterChip(
                            selected = allowItemizedDeductions,
                            onClick = { allowItemizedDeductions = !allowItemizedDeductions },
                            label = { Text("Itemized", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        androidx.compose.material3.FilterChip(
                            selected = allowStclAgainstLtcg,
                            onClick = { allowStclAgainstLtcg = !allowStclAgainstLtcg },
                            label = { Text("STCL→LTCG", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        androidx.compose.material3.FilterChip(
                            selected = applyCessToCapitalGains,
                            onClick = { applyCessToCapitalGains = !applyCessToCapitalGains },
                            label = { Text("Cess on CG", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    // JSON Editor Tab
                    TaxJsonEditorTab(
                        rawBracketsJson = rawBracketsJson,
                        onRawBracketsJsonChange = {
                            rawBracketsJson = it
                            val parsed = TaxProfileParser.parseBrackets(it)
                            jsonError =
                                if (parsed.isEmpty() && it.isNotBlank() && it.trim() != "[]") {
                                    "Invalid JSON format. Expected list of {\"upTo\": number, \"rate\": number}"
                                } else {
                                    null
                                }
                        },
                        jsonError = jsonError,
                        onCopyFullProfileJson = {
                            val currentBrackets = if (selectedTab == 1) {
                                rawBracketsJson
                            } else {
                                TaxProfileParser.serializeBrackets(bracketList)
                            }
                            val snapshot = TaxTemplateEntity(
                                id = initialTemplate?.id ?: "${
                                    countryCode.trim().lowercase()
                                }_custom",
                                displayName = displayName.trim().ifBlank { "Custom Tax Profile" },
                                countryCode = countryCode.trim().ifBlank { "GLOBAL" },
                                currencyCode = currencyCode.trim().ifBlank { "USD" },
                                isCustom = true,
                                isDefault = false,
                                fiscalYearStartMonth = (fyStartMonthText.toIntOrNull()
                                    ?: 1).coerceIn(1, 12),
                                standardDeduction = (standardDeductionText.toDoubleOrNull()
                                    ?: 0.0).coerceAtLeast(0.0),
                                incomeTaxBracketsJson = currentBrackets,
                                zeroTaxRebateLimit = (rebateLimitText.toDoubleOrNull()
                                    ?: 0.0).coerceAtLeast(0.0),
                                cessOrSurtaxPct = (cessRateText.toDoubleOrNull()
                                    ?: 0.0).coerceAtLeast(0.0),
                                equityHoldingPeriodDays = (equityHoldingDaysText.toIntOrNull()
                                    ?: 365).coerceAtLeast(1),
                                otherAssetHoldingPeriodDays = (otherAssetHoldingDaysText.toIntOrNull()
                                    ?: (((equityHoldingDaysText.toIntOrNull()
                                        ?: 365).coerceAtLeast(1)) * 2)).coerceAtLeast(1),
                                stcgRate = ((stcgRateText.toDoubleOrNull()
                                    ?: 15.0) / 100.0).coerceAtLeast(0.0),
                                ltcgRate = ((ltcgRateText.toDoubleOrNull()
                                    ?: 10.0) / 100.0).coerceAtLeast(0.0),
                                ltcgAnnualExemption = (ltcgExemptionText.toDoubleOrNull()
                                    ?: 0.0).coerceAtLeast(0.0),
                                advanceTaxThreshold = advanceTaxThreshold,
                                advanceTaxScheduleJson = advanceTaxScheduleJson,
                                defaultIndirectTaxRate = (indirectTaxRateText.toDoubleOrNull()
                                    ?: 0.0).coerceAtLeast(0.0),
                                defaultIndirectTaxMode = indirectTaxMode,
                                indirectTaxName = indirectTaxName.trim().ifBlank { "Tax" },
                                defaultWithholdingRate = (withholdingTaxRateText.toDoubleOrNull()
                                    ?: 0.0).coerceAtLeast(0.0),
                                withholdingTaxName = withholdingTaxName.trim()
                                    .ifBlank { "Withholding" },
                                rebateMode = rebateMode,
                                maxRebateAmount = (maxRebateAmountText.toDoubleOrNull()
                                    ?: 0.0).let { if (it.isFinite()) it.coerceAtLeast(0.0) else 0.0 },
                                allowItemizedDeductions = allowItemizedDeductions,
                                allowStclAgainstLtcg = allowStclAgainstLtcg,
                                otherLtcgRate = ((otherLtcgRateText.toDoubleOrNull()
                                    ?: (ltcgRateText.toDoubleOrNull()
                                        ?: 10.0)) / 100.0).let {
                                    val fallback = ((ltcgRateText.toDoubleOrNull()
                                        ?: 10.0) / 100.0).coerceAtLeast(0.0)
                                    if (it.isFinite()) it.coerceAtLeast(0.0) else fallback
                                },
                                applyCessToCapitalGains = applyCessToCapitalGains
                            )
                            TaxProfileParser.serializeFullProfileJson(snapshot)
                        },
                        onImportFullProfileJson = { pasted ->
                            val result = TaxProfileParser.parseFullProfileJson(pasted)
                            result.onSuccess { imported ->
                                displayName = imported.displayName
                                countryCode = imported.countryCode
                                currencyCode = imported.currencyCode
                                fyStartMonthText = imported.fiscalYearStartMonth.toString()
                                standardDeductionText = imported.standardDeduction.toString()
                                stcgRateText = (imported.stcgRate * 100.0).toString()
                                ltcgRateText = (imported.ltcgRate * 100.0).toString()
                                otherLtcgRateText = (imported.otherLtcgRate * 100.0).toString()
                                ltcgExemptionText = imported.ltcgAnnualExemption.toString()
                                equityHoldingDaysText = imported.equityHoldingPeriodDays.toString()
                                otherAssetHoldingDaysText =
                                    imported.otherAssetHoldingPeriodDays.toString()
                                advanceTaxThreshold = imported.advanceTaxThreshold
                                advanceTaxScheduleJson = imported.advanceTaxScheduleJson
                                indirectTaxName = imported.indirectTaxName
                                indirectTaxRateText = imported.defaultIndirectTaxRate.toString()
                                indirectTaxMode = imported.defaultIndirectTaxMode
                                withholdingTaxName = imported.withholdingTaxName
                                withholdingTaxRateText = imported.defaultWithholdingRate.toString()
                                cessRateText = imported.cessOrSurtaxPct.toString()
                                rebateLimitText = imported.zeroTaxRebateLimit.toString()
                                rebateMode = imported.rebateMode
                                maxRebateAmountText = imported.maxRebateAmount.toString()
                                allowItemizedDeductions = imported.allowItemizedDeductions
                                allowStclAgainstLtcg = imported.allowStclAgainstLtcg
                                applyCessToCapitalGains = imported.applyCessToCapitalGains
                                rawBracketsJson = imported.incomeTaxBracketsJson
                                val parsed =
                                    TaxProfileParser.parseBrackets(imported.incomeTaxBracketsJson)
                                resetBracketRows(parsed)
                                jsonError = null
                                validationError = null
                            }.onFailure { err ->
                                jsonError = err.message ?: "Invalid full profile JSON"
                            }
                            result.exceptionOrNull()?.message
                        }
                    )
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(modifier = Modifier.height(8.dp))

                // Bottom Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showDiscardDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = { onSave() },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1.5f)
                    ) {
                        Text(
                            if (isEditMode) "Save Changes" else "Create Profile",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showDeleteDialog && initialTemplate != null) {
        ConfirmationDialog(
            title = "Delete Tax Profile",
            message = "Are you sure you want to delete '${initialTemplate!!.displayName}'? This action cannot be undone.",
            confirmButtonText = "Delete",
            isDestructive = true,
            onConfirm = {
                if (isSaving) {
                    showDeleteDialog = false
                    validationError = "Another operation is in progress. Please try again."
                    return@ConfirmationDialog
                }
                isSaving = true
                showDeleteDialog = false
                coroutineScope.launch {
                    try {
                        taxTemplateRepository.deleteCustomTemplate(initialTemplate!!.id)
                        withContext(Dispatchers.Main) {
                            onNavigateBack()
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        validationError = e.message ?: "Failed to delete tax profile."
                    } finally {
                        isSaving = false
                    }
                }
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showDiscardDialog) {
        ConfirmationDialog(
            title = "Discard Changes?",
            message = "Any unsaved edits to this tax profile will be lost.",
            confirmButtonText = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardDialog = false }
        )
    }
}
