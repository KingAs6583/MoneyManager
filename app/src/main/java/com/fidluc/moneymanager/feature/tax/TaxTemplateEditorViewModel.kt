package com.fidluc.moneymanager.feature.tax

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.domain.tax.TaxBracketModel
import com.fidluc.moneymanager.domain.tax.TaxProfileParser
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class TaxBracketRowItemState(
    val rowId: Long,
    val bracket: TaxBracketModel,
    val hasInvalidUpTo: Boolean = false,
    val hasInvalidRate: Boolean = false
)

@Immutable
data class TaxTemplateEditorUiState(
    val isLoaded: Boolean = false,
    val notFoundError: String? = null,
    val initialTemplate: TaxTemplateEntity? = null,
    val selectedTab: Int = 0,
    val displayName: String = "",
    val countryCode: String = "GLOBAL",
    val currencyCode: String = "USD",
    val fyStartMonthText: String = "1",
    val standardDeductionText: String = "0.0",
    val stcgRateText: String = "15.0",
    val ltcgRateText: String = "10.0",
    val ltcgExemptionText: String = "0.0",
    val equityHoldingDaysText: String = "365",
    val otherAssetHoldingDaysText: String = "730",
    val advanceTaxThresholdText: String = "0.0",
    val advanceTaxScheduleJson: String = "[]",
    val indirectTaxName: String = "Tax",
    val indirectTaxRateText: String = "0.0",
    val indirectTaxMode: String = "EXCLUSIVE",
    val withholdingTaxName: String = "Withholding",
    val withholdingTaxRateText: String = "0.0",
    val cessRateText: String = "0.0",
    val rebateLimitText: String = "0.0",
    val rebateMode: String = "NONE",
    val maxRebateAmountText: String = "0.0",
    val allowItemizedDeductions: Boolean = true,
    val allowStclAgainstLtcg: Boolean = true,
    val otherLtcgRateText: String = "12.5",
    val applyCessToCapitalGains: Boolean = true,
    val bracketRows: ImmutableList<TaxBracketRowItemState> = persistentListOf(),
    val bracketSyncVersion: Int = 0,
    val rawBracketsJson: String = "[]",
    val jsonError: String? = null,
    val validationError: String? = null,
    val isSaving: Boolean = false,
    val initialFormSnapshot: String? = null
) {
    val isEditMode: Boolean get() = initialTemplate != null
    val canDelete: Boolean get() = isEditMode && initialTemplate?.isCustom == true
    val isCloningBuiltIn: Boolean get() = isEditMode && initialTemplate?.isCustom == false
}

class TaxTemplateEditorViewModel(
    private val templateId: String?,
    private val taxTemplateRepository: TaxTemplateRepository
) : ViewModel() {

    private var nextRowId = 0L

    private val _uiState = MutableStateFlow(TaxTemplateEditorUiState())
    val uiState: StateFlow<TaxTemplateEditorUiState> = _uiState.asStateFlow()

    private val _navigateBackEvents = Channel<Unit>(Channel.BUFFERED)
    val navigateBackEvents = _navigateBackEvents.receiveAsFlow()

    init {
        loadTemplate()
    }

    private fun loadTemplate() {
        viewModelScope.launch {
            if (!templateId.isNullOrBlank()) {
                val template = taxTemplateRepository.getTemplateById(templateId)
                if (template == null) {
                    _uiState.update {
                        it.copy(
                            isLoaded = true,
                            notFoundError = "Tax profile '$templateId' was not found."
                        )
                    }
                    return@launch
                }
                val parsed = TaxProfileParser.parseBrackets(template.incomeTaxBracketsJson)
                    .ifEmpty { defaultBrackets() }
                val rows = buildRowStates(parsed)
                val loaded = TaxTemplateEditorUiState(
                    isLoaded = true,
                    initialTemplate = template,
                    displayName = template.displayName,
                    countryCode = template.countryCode,
                    currencyCode = template.currencyCode,
                    fyStartMonthText = template.fiscalYearStartMonth.toString(),
                    standardDeductionText =
                        if (template.standardDeduction > 0.0) template.standardDeduction.toString() else "0.0",
                    stcgRateText = (template.stcgRate * 100.0).toString(),
                    ltcgRateText = (template.ltcgRate * 100.0).toString(),
                    ltcgExemptionText = template.ltcgAnnualExemption.toString(),
                    equityHoldingDaysText = template.equityHoldingPeriodDays.toString(),
                    otherAssetHoldingDaysText = template.otherAssetHoldingPeriodDays.toString(),
                    advanceTaxThresholdText = template.advanceTaxThreshold.toString(),
                    advanceTaxScheduleJson = template.advanceTaxScheduleJson,
                    indirectTaxName = template.indirectTaxName,
                    indirectTaxRateText = template.defaultIndirectTaxRate.toString(),
                    indirectTaxMode = template.defaultIndirectTaxMode,
                    withholdingTaxName = template.withholdingTaxName,
                    withholdingTaxRateText = template.defaultWithholdingRate.toString(),
                    cessRateText = template.cessOrSurtaxPct.toString(),
                    rebateLimitText = template.zeroTaxRebateLimit.toString(),
                    rebateMode = template.rebateMode,
                    maxRebateAmountText = template.maxRebateAmount.toString(),
                    allowItemizedDeductions = template.allowItemizedDeductions,
                    allowStclAgainstLtcg = template.allowStclAgainstLtcg,
                    otherLtcgRateText = (template.otherLtcgRate * 100.0).toString(),
                    applyCessToCapitalGains = template.applyCessToCapitalGains,
                    bracketRows = rows,
                    bracketSyncVersion = 1,
                    rawBracketsJson = template.incomeTaxBracketsJson
                )
                _uiState.value = loaded.copy(initialFormSnapshot = buildSnapshot(loaded))
            } else {
                val rows = buildRowStates(defaultBrackets())
                val rawJson = TaxProfileParser.serializeBrackets(rows.map { it.bracket })
                val initial = TaxTemplateEditorUiState(
                    isLoaded = true,
                    displayName = "Custom Tax Profile",
                    bracketRows = rows,
                    bracketSyncVersion = 1,
                    rawBracketsJson = rawJson
                )
                _uiState.value = initial.copy(initialFormSnapshot = buildSnapshot(initial))
            }
        }
    }

    private fun defaultBrackets(): List<TaxBracketModel> = listOf(
        TaxBracketModel(upTo = 50000.0, rate = 0.0),
        TaxBracketModel(upTo = 1.0E12, rate = 15.0)
    )

    private fun buildRowStates(brackets: List<TaxBracketModel>): ImmutableList<TaxBracketRowItemState> =
        brackets.map { TaxBracketRowItemState(rowId = nextRowId++, bracket = it) }.toImmutableList()

    fun updateState(transform: (TaxTemplateEditorUiState) -> TaxTemplateEditorUiState) {
        _uiState.update(transform)
    }

    fun switchTab(tabIndex: Int) {
        _uiState.update { state ->
            if (tabIndex == 0) {
                val parsed = TaxProfileParser.parseBrackets(state.rawBracketsJson)
                // Intentionally reject empty "[]" to match deleteBracketRow's min-1-row invariant (closes S8-R20).
                if (parsed.isNotEmpty()) {
                    state.copy(
                        selectedTab = 0,
                        bracketRows = buildRowStates(parsed),
                        bracketSyncVersion = state.bracketSyncVersion + 1,
                        jsonError = null,
                        validationError = if (state.validationError == UNSYNCED_JSON_WARNING) null else state.validationError
                    )
                } else {
                    state.copy(
                        selectedTab = 0,
                        bracketRows = state.bracketRows.map {
                            it.copy(hasInvalidUpTo = false, hasInvalidRate = false)
                        }.toImmutableList(),
                        bracketSyncVersion = state.bracketSyncVersion + 1,
                        validationError = UNSYNCED_JSON_WARNING
                    )
                }
            } else {
                if (state.jsonError != null) {
                    state.copy(
                        selectedTab = 1,
                        validationError = if (state.validationError == UNSYNCED_JSON_WARNING) null else state.validationError
                    )
                } else {
                    val json =
                        TaxProfileParser.serializeBrackets(state.bracketRows.map { it.bracket })
                    state.copy(selectedTab = 1, rawBracketsJson = json)
                }
            }
        }
    }

    fun discardJsonEdits() {
        _uiState.update { state ->
            val currentBrackets = state.bracketRows.map { it.bracket }
            val initialTemplate = state.initialTemplate
            val restoredJson = if (
                initialTemplate != null &&
                TaxProfileParser.parseBrackets(initialTemplate.incomeTaxBracketsJson)
                    .ifEmpty { defaultBrackets() } == currentBrackets
            ) {
                initialTemplate.incomeTaxBracketsJson
            } else {
                TaxProfileParser.serializeBrackets(currentBrackets)
            }
            state.copy(
                rawBracketsJson = restoredJson,
                jsonError = null,
                validationError = if (state.validationError == UNSYNCED_JSON_WARNING) null else state.validationError
            )
        }
    }

    fun addBracketRow() {
        _uiState.update { state ->
            val lastUpTo = state.bracketRows.lastOrNull()?.bracket?.upTo ?: 0.0
            val nextUpTo = if (lastUpTo < 1.0E11) lastUpTo + 500000.0 else 1.0E12
            val updated = (state.bracketRows + TaxBracketRowItemState(
                rowId = nextRowId++,
                bracket = TaxBracketModel(upTo = nextUpTo, rate = 20.0)
            )).toImmutableList()
            state.copy(bracketRows = updated)
        }
    }

    private fun updateBracketRowById(
        rowId: Long,
        transform: (TaxBracketRowItemState) -> TaxBracketRowItemState
    ) {
        _uiState.update { state ->
            val index = state.bracketRows.indexOfFirst { it.rowId == rowId }
            if (index < 0) return@update state
            val current = state.bracketRows[index]
            val updated = transform(current)
            if (updated == current) return@update state
            val mutable = state.bracketRows.toMutableList()
            mutable[index] = updated
            state.copy(bracketRows = mutable.toImmutableList())
        }
    }

    fun updateBracketRow(rowId: Long, updatedBracket: TaxBracketModel) {
        updateBracketRowById(rowId) { current -> current.copy(bracket = updatedBracket) }
    }

    fun onBracketValidationChanged(
        rowId: Long,
        hasInvalidUpTo: Boolean,
        hasInvalidRate: Boolean
    ) {
        updateBracketRowById(rowId) { current ->
            current.copy(
                hasInvalidUpTo = hasInvalidUpTo,
                hasInvalidRate = hasInvalidRate
            )
        }
    }

    fun deleteBracketRow(rowId: Long) {
        _uiState.update { state ->
            if (state.bracketRows.size <= 1) return@update state
            if (state.bracketRows.none { it.rowId == rowId }) return@update state
            state.copy(bracketRows = state.bracketRows.filterNot { it.rowId == rowId }
                .toImmutableList())
        }
    }

    fun onRawBracketsJsonChange(json: String) {
        val parsed = TaxProfileParser.parseBrackets(json)
        val error = if (json.isBlank() || parsed.isEmpty()) {
            "Invalid JSON format. Expected list of {\"upTo\": number, \"rate\": number}"
        } else {
            null
        }
        _uiState.update {
            it.copy(
                rawBracketsJson = json,
                jsonError = error,
                validationError = if (error == null && it.validationError == UNSYNCED_JSON_WARNING) null else it.validationError
            )
        }
    }

    fun isDirty(): Boolean {
        val state = _uiState.value
        val initial = state.initialFormSnapshot ?: return false
        return state.isLoaded && buildSnapshot(state) != initial
    }

    private fun buildSnapshot(state: TaxTemplateEditorUiState): String = listOf(
        state.displayName,
        state.countryCode,
        state.currencyCode,
        state.fyStartMonthText,
        state.standardDeductionText,
        state.stcgRateText,
        state.ltcgRateText,
        state.ltcgExemptionText,
        state.equityHoldingDaysText,
        state.otherAssetHoldingDaysText,
        state.advanceTaxThresholdText,
        state.advanceTaxScheduleJson,
        state.indirectTaxName,
        state.indirectTaxRateText,
        state.indirectTaxMode,
        state.withholdingTaxName,
        state.withholdingTaxRateText,
        state.cessRateText,
        state.rebateLimitText,
        state.rebateMode,
        state.maxRebateAmountText,
        state.allowItemizedDeductions.toString(),
        state.allowStclAgainstLtcg.toString(),
        state.otherLtcgRateText,
        state.applyCessToCapitalGains.toString(),
        state.rawBracketsJson,
        TaxProfileParser.serializeBrackets(state.bracketRows.map { it.bracket })
    ).joinToString("|")

    private fun parseFiniteNonNeg(raw: String, fallback: Double = 0.0): Double {
        if (raw.isBlank()) return fallback
        return FinancialMathUtils.parseBoundedDecimal(raw, min = 0.0) ?: fallback
    }

    fun buildFullProfileJsonSnapshot(): String {
        val state = _uiState.value
        val currentBrackets = if (state.selectedTab == 1) {
            state.rawBracketsJson
        } else {
            TaxProfileParser.serializeBrackets(state.bracketRows.map { it.bracket })
        }
        val eqDays = (state.equityHoldingDaysText.trim().toIntOrNull() ?: 365).coerceAtLeast(1)
        val otherDays = (state.otherAssetHoldingDaysText.trim().toIntOrNull()
            ?: (eqDays * 2)).coerceAtLeast(1)
        val ltcgPct = parseFiniteNonNeg(state.ltcgRateText, 10.0)
        val otherLtcgPct = if (state.otherLtcgRateText.isBlank()) ltcgPct else {
            parseFiniteNonNeg(state.otherLtcgRateText, ltcgPct)
        }
        val snapshot = TaxTemplateEntity(
            id = state.initialTemplate?.id ?: "${state.countryCode.trim().lowercase()}_custom",
            displayName = state.displayName.trim().ifBlank { "Custom Tax Profile" },
            countryCode = state.countryCode.trim().ifBlank { "GLOBAL" },
            currencyCode = state.currencyCode.trim().ifBlank { "USD" },
            isCustom = true,
            isDefault = false,
            fiscalYearStartMonth = (state.fyStartMonthText.trim().toIntOrNull() ?: 1).coerceIn(
                1,
                12
            ),
            standardDeduction = parseFiniteNonNeg(state.standardDeductionText),
            incomeTaxBracketsJson = currentBrackets,
            zeroTaxRebateLimit = parseFiniteNonNeg(state.rebateLimitText),
            cessOrSurtaxPct = parseFiniteNonNeg(state.cessRateText),
            equityHoldingPeriodDays = eqDays,
            otherAssetHoldingPeriodDays = otherDays,
            stcgRate = parseFiniteNonNeg(state.stcgRateText, 15.0) / 100.0,
            ltcgRate = ltcgPct / 100.0,
            ltcgAnnualExemption = parseFiniteNonNeg(state.ltcgExemptionText),
            advanceTaxThreshold = parseFiniteNonNeg(state.advanceTaxThresholdText),
            advanceTaxScheduleJson = state.advanceTaxScheduleJson,
            defaultIndirectTaxRate = parseFiniteNonNeg(state.indirectTaxRateText),
            defaultIndirectTaxMode = state.indirectTaxMode,
            indirectTaxName = state.indirectTaxName.trim().ifBlank { "Tax" },
            defaultWithholdingRate = parseFiniteNonNeg(state.withholdingTaxRateText),
            withholdingTaxName = state.withholdingTaxName.trim().ifBlank { "Withholding" },
            rebateMode = state.rebateMode,
            maxRebateAmount = parseFiniteNonNeg(state.maxRebateAmountText),
            allowItemizedDeductions = state.allowItemizedDeductions,
            allowStclAgainstLtcg = state.allowStclAgainstLtcg,
            otherLtcgRate = otherLtcgPct / 100.0,
            applyCessToCapitalGains = state.applyCessToCapitalGains
        )
        return TaxProfileParser.serializeFullProfileJson(snapshot)
    }

    fun importFullProfileJson(pasted: String): Result<TaxTemplateEntity> {
        val result = TaxProfileParser.parseFullProfileJson(pasted)
        result.onSuccess { imported ->
            val parsedBrackets = TaxProfileParser.parseBrackets(imported.incomeTaxBracketsJson)
            _uiState.update { state ->
                val newRows = buildRowStates(parsedBrackets)
                state.copy(
                    displayName = imported.displayName,
                    countryCode = imported.countryCode,
                    currencyCode = imported.currencyCode,
                    fyStartMonthText = imported.fiscalYearStartMonth.toString(),
                    standardDeductionText = imported.standardDeduction.toString(),
                    stcgRateText = (imported.stcgRate * 100.0).toString(),
                    ltcgRateText = (imported.ltcgRate * 100.0).toString(),
                    otherLtcgRateText = (imported.otherLtcgRate * 100.0).toString(),
                    ltcgExemptionText = imported.ltcgAnnualExemption.toString(),
                    equityHoldingDaysText = imported.equityHoldingPeriodDays.toString(),
                    otherAssetHoldingDaysText = imported.otherAssetHoldingPeriodDays.toString(),
                    advanceTaxThresholdText = imported.advanceTaxThreshold.toString(),
                    advanceTaxScheduleJson = imported.advanceTaxScheduleJson,
                    indirectTaxName = imported.indirectTaxName,
                    indirectTaxRateText = imported.defaultIndirectTaxRate.toString(),
                    indirectTaxMode = imported.defaultIndirectTaxMode,
                    withholdingTaxName = imported.withholdingTaxName,
                    withholdingTaxRateText = imported.defaultWithholdingRate.toString(),
                    cessRateText = imported.cessOrSurtaxPct.toString(),
                    rebateLimitText = imported.zeroTaxRebateLimit.toString(),
                    rebateMode = imported.rebateMode,
                    maxRebateAmountText = imported.maxRebateAmount.toString(),
                    allowItemizedDeductions = imported.allowItemizedDeductions,
                    allowStclAgainstLtcg = imported.allowStclAgainstLtcg,
                    applyCessToCapitalGains = imported.applyCessToCapitalGains,
                    rawBracketsJson = imported.incomeTaxBracketsJson,
                    bracketRows = newRows,
                    bracketSyncVersion = state.bracketSyncVersion + 1,
                    jsonError = null,
                    validationError = null
                )
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    jsonError = err.message ?: "Invalid profile JSON."
                )
            }
        }
        return result
    }

    fun onSave() {
        val state = _uiState.value
        if (state.isSaving) return
        val name = state.displayName.trim()
        if (name.isBlank()) {
            setValidationError("Display name cannot be empty.")
            return
        }
        if (state.selectedTab != 1 &&
            state.bracketRows.any { it.hasInvalidUpTo || it.hasInvalidRate }
        ) {
            setValidationError("Please fix invalid tax bracket limits or rates before saving.")
            return
        }
        val activeBrackets = if (state.selectedTab == 1) {
            TaxProfileParser.parseBrackets(state.rawBracketsJson)
        } else {
            state.bracketRows.map { it.bracket }
        }
        if (activeBrackets.isEmpty()) {
            setValidationError(
                if (state.selectedTab == 1) {
                    "Income tax brackets JSON is invalid or empty. Please define at least one valid bracket."
                } else {
                    "Please add at least one tax bracket slab."
                }
            )
            return
        }
        if (activeBrackets.any { !it.upTo.isFinite() || it.upTo <= 0.0 || !it.rate.isFinite() || it.rate !in 0.0..100.0 }) {
            setValidationError(
                "All tax brackets must have finite positive upper bounds and rates between 0% and 100%."
            )
            return
        }

        fun validateNonNeg(raw: String, label: String, max: Double? = null): Double? {
            if (raw.isBlank()) return 0.0
            val v = FinancialMathUtils.parseBoundedDecimal(raw, min = 0.0, max = max)
            if (v == null) {
                setValidationError(
                    if (max != null) {
                        "$label must be a valid number between 0 and $max."
                    } else {
                        "$label must be a valid non-negative number."
                    }
                )
                return null
            }
            return v
        }

        val fyMonthParsed =
            if (state.fyStartMonthText.isBlank()) 1 else state.fyStartMonthText.trim().toIntOrNull()
        if (fyMonthParsed == null || fyMonthParsed !in 1..12) {
            setValidationError("Fiscal year start month must be between 1 and 12.")
            return
        }
        val stdDed = validateNonNeg(state.standardDeductionText, "Standard deduction") ?: return
        val stcgPct = validateNonNeg(state.stcgRateText, "STCG rate (%)", 100.0) ?: return
        val ltcgPct = validateNonNeg(state.ltcgRateText, "LTCG rate (%)", 100.0) ?: return
        val ltcgExemption = validateNonNeg(state.ltcgExemptionText, "LTCG exemption") ?: return
        val holdingDaysParsed = if (state.equityHoldingDaysText.isBlank()) 365 else {
            state.equityHoldingDaysText.trim().toIntOrNull()
        }
        if (holdingDaysParsed == null || holdingDaysParsed < 1) {
            setValidationError("Equity holding period must be at least 1 day.")
            return
        }
        val otherHoldingDaysParsed = if (state.otherAssetHoldingDaysText.isBlank()) {
            holdingDaysParsed * 2
        } else {
            state.otherAssetHoldingDaysText.trim().toIntOrNull()
        }
        if (otherHoldingDaysParsed == null || otherHoldingDaysParsed < 1) {
            setValidationError("Other asset holding period must be at least 1 day.")
            return
        }
        val advThreshold = validateNonNeg(state.advanceTaxThresholdText, "Advance tax threshold")
            ?: return
        val withholdingRate =
            validateNonNeg(state.withholdingTaxRateText, "Withholding tax rate (%)", 100.0)
                ?: return
        val indirectRate =
            validateNonNeg(state.indirectTaxRateText, "Indirect tax rate (%)", 100.0) ?: return
        val cessRate = validateNonNeg(state.cessRateText, "Cess/surtax rate (%)", 100.0) ?: return
        val rebateLimit = validateNonNeg(state.rebateLimitText, "Rebate limit") ?: return
        val maxRebate = validateNonNeg(state.maxRebateAmountText, "Max rebate amount") ?: return
        val otherLtcgPct = if (state.otherLtcgRateText.isBlank()) ltcgPct else {
            validateNonNeg(state.otherLtcgRateText, "Other LTCG rate (%)", 100.0) ?: return
        }

        _uiState.update { it.copy(validationError = null, isSaving = true) }

        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val cCode = state.countryCode.trim().ifBlank { "GLOBAL" }
                val curr = state.currencyCode.trim().ifBlank { "USD" }
                val finalBracketsJson = if (state.selectedTab == 1) {
                    state.rawBracketsJson
                } else {
                    TaxProfileParser.serializeBrackets(state.bracketRows.map { it.bracket })
                }

                // Clone built-in (non-custom) templates as custom instead of overwriting them in place
                val existing = state.initialTemplate
                val isNewCustomClone = existing != null && !existing.isCustom
                val targetId = when {
                    existing == null -> "${cCode.lowercase()}_custom_$now"
                    isNewCustomClone -> "${cCode.lowercase()}_custom_$now"
                    else -> existing.id
                }
                val resolvedName = if (isNewCustomClone && name == existing.displayName) {
                    "$name (Custom)"
                } else {
                    name
                }

                val entity = TaxTemplateEntity(
                    id = targetId,
                    displayName = resolvedName,
                    countryCode = cCode,
                    currencyCode = curr,
                    isCustom = true,
                    isDefault = false,
                    fiscalYearStartMonth = fyMonthParsed,
                    standardDeduction = stdDed,
                    incomeTaxBracketsJson = finalBracketsJson,
                    zeroTaxRebateLimit = rebateLimit,
                    cessOrSurtaxPct = cessRate,
                    equityHoldingPeriodDays = holdingDaysParsed,
                    otherAssetHoldingPeriodDays = otherHoldingDaysParsed,
                    stcgRate = stcgPct / 100.0,
                    ltcgRate = ltcgPct / 100.0,
                    ltcgAnnualExemption = ltcgExemption,
                    advanceTaxThreshold = advThreshold,
                    advanceTaxScheduleJson = state.advanceTaxScheduleJson,
                    defaultIndirectTaxRate = indirectRate,
                    defaultIndirectTaxMode = state.indirectTaxMode,
                    indirectTaxName = state.indirectTaxName.trim().ifBlank { "Tax" },
                    defaultWithholdingRate = withholdingRate,
                    withholdingTaxName = state.withholdingTaxName.trim().ifBlank { "Withholding" },
                    rebateMode = state.rebateMode,
                    maxRebateAmount = maxRebate,
                    allowItemizedDeductions = state.allowItemizedDeductions,
                    allowStclAgainstLtcg = state.allowStclAgainstLtcg,
                    otherLtcgRate = otherLtcgPct / 100.0,
                    applyCessToCapitalGains = state.applyCessToCapitalGains,
                    createdAt = if (existing == null || isNewCustomClone) now else existing.createdAt,
                    updatedAt = now
                )

                taxTemplateRepository.insertOrUpdateTemplate(entity)
                // Only auto-activate on create (or new custom clone of a built-in template)
                if (existing == null || isNewCustomClone) {
                    taxTemplateRepository.setActiveTemplateId(entity.id)
                }
                withContext(Dispatchers.Main) {
                    _navigateBackEvents.trySend(Unit)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setValidationError(e.message ?: "Failed to save tax profile.")
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    fun onDelete() {
        val state = _uiState.value
        val existing = state.initialTemplate ?: return
        if (!existing.isCustom) return
        if (state.isSaving) {
            setValidationError("Another operation is in progress. Please try again.")
            return
        }
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                taxTemplateRepository.deleteCustomTemplate(existing.id)
                withContext(Dispatchers.Main) {
                    _navigateBackEvents.trySend(Unit)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setValidationError(e.message ?: "Failed to delete tax profile.")
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    private fun setValidationError(message: String) {
        _uiState.update { it.copy(validationError = message) }
    }

    companion object {
        const val UNSYNCED_JSON_WARNING =
            "JSON changes were not synced: fix the brackets JSON on the JSON tab or discard them."

        fun Factory(
            templateId: String?,
            taxTemplateRepository: TaxTemplateRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TaxTemplateEditorViewModel(
                    templateId = templateId,
                    taxTemplateRepository = taxTemplateRepository
                )
            }
        }
    }
}
