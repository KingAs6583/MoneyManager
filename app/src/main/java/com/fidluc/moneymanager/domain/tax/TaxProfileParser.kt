package com.fidluc.moneymanager.domain.tax

import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import kotlinx.serialization.json.Json

/**
 * Safe JSON parser converting database JSON strings into domain tax structures with zero crash fallbacks.
 */
object TaxProfileParser {

    private val jsonSerializer = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun parseBrackets(json: String?): List<TaxBracketModel> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            jsonSerializer.decodeFromString<List<TaxBracketModel>>(json)
        }.getOrDefault(emptyList()).sortedBy { it.upTo }
    }

    fun parseAdvanceSchedule(json: String?): List<AdvanceTaxMilestoneModel> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            jsonSerializer.decodeFromString<List<AdvanceTaxMilestoneModel>>(json)
        }.getOrDefault(emptyList()).sortedBy { it.pct }
    }

    fun parseRebateMode(raw: String?): TaxRebateMode {
        if (raw.isNullOrBlank()) return TaxRebateMode.NONE
        return runCatching {
            TaxRebateMode.valueOf(raw.trim().uppercase())
        }.getOrDefault(TaxRebateMode.NONE)
    }

    fun toDomain(entity: TaxTemplateEntity): TaxProfileModel {
        return TaxProfileModel(
            id = entity.id,
            displayName = entity.displayName,
            countryCode = entity.countryCode,
            currencyCode = entity.currencyCode,
            isCustom = entity.isCustom,
            isDefault = entity.isDefault,
            fiscalYearStartMonth = entity.fiscalYearStartMonth.coerceIn(1, 12),
            standardDeduction = entity.standardDeduction,
            allowItemizedDeductions = entity.allowItemizedDeductions,
            rebateMode = parseRebateMode(entity.rebateMode),
            maxRebateAmount = entity.maxRebateAmount.coerceAtLeast(0.0),
            allowStclAgainstLtcg = entity.allowStclAgainstLtcg,
            brackets = parseBrackets(entity.incomeTaxBracketsJson),
            zeroTaxRebateLimit = entity.zeroTaxRebateLimit,
            cessOrSurtaxPct = entity.cessOrSurtaxPct,
            equityHoldingPeriodDays = entity.equityHoldingPeriodDays.coerceAtLeast(1),
            otherAssetHoldingPeriodDays = entity.otherAssetHoldingPeriodDays.coerceAtLeast(1),
            stcgRate = entity.stcgRate,
            ltcgRate = entity.ltcgRate,
            ltcgAnnualExemption = entity.ltcgAnnualExemption,
            advanceTaxThreshold = entity.advanceTaxThreshold,
            advanceTaxSchedule = parseAdvanceSchedule(entity.advanceTaxScheduleJson),
            defaultIndirectTaxRate = entity.defaultIndirectTaxRate,
            defaultIndirectTaxMode = entity.defaultIndirectTaxMode,
            indirectTaxName = entity.indirectTaxName,
            defaultWithholdingRate = entity.defaultWithholdingRate,
            withholdingTaxName = entity.withholdingTaxName,
            otherLtcgRate = entity.otherLtcgRate.coerceAtLeast(0.0),
            applyCessToCapitalGains = entity.applyCessToCapitalGains
        )
    }

    fun serializeBrackets(brackets: List<TaxBracketModel>): String {
        return runCatching {
            jsonSerializer.encodeToString(brackets)
        }.getOrDefault("[]")
    }

    fun serializeAdvanceSchedule(schedule: List<AdvanceTaxMilestoneModel>): String {
        return runCatching {
            jsonSerializer.encodeToString(schedule)
        }.getOrDefault("[]")
    }

    fun serializeFullProfileJson(entity: TaxTemplateEntity): String {
        val dto = TaxProfileJsonDto(
            id = entity.id,
            displayName = entity.displayName,
            countryCode = entity.countryCode,
            currencyCode = entity.currencyCode,
            fiscalYearStartMonth = entity.fiscalYearStartMonth.coerceIn(1, 12),
            standardDeduction = entity.standardDeduction,
            allowItemizedDeductions = entity.allowItemizedDeductions,
            rebateMode = parseRebateMode(entity.rebateMode).name,
            maxRebateAmount = entity.maxRebateAmount,
            allowStclAgainstLtcg = entity.allowStclAgainstLtcg,
            brackets = parseBrackets(entity.incomeTaxBracketsJson),
            zeroTaxRebateLimit = entity.zeroTaxRebateLimit,
            cessOrSurtaxPct = entity.cessOrSurtaxPct,
            applyCessToCapitalGains = entity.applyCessToCapitalGains,
            equityHoldingPeriodDays = entity.equityHoldingPeriodDays,
            otherAssetHoldingPeriodDays = entity.otherAssetHoldingPeriodDays,
            stcgRate = entity.stcgRate,
            ltcgRate = entity.ltcgRate,
            otherLtcgRate = entity.otherLtcgRate,
            ltcgAnnualExemption = entity.ltcgAnnualExemption,
            advanceTaxThreshold = entity.advanceTaxThreshold,
            advanceTaxSchedule = parseAdvanceSchedule(entity.advanceTaxScheduleJson),
            defaultIndirectTaxRate = entity.defaultIndirectTaxRate,
            defaultIndirectTaxMode = entity.defaultIndirectTaxMode,
            indirectTaxName = entity.indirectTaxName,
            defaultWithholdingRate = entity.defaultWithholdingRate,
            withholdingTaxName = entity.withholdingTaxName
        )
        return jsonSerializer.encodeToString(dto)
    }

    fun parseFullProfileJson(json: String): Result<TaxTemplateEntity> = runCatching {
        require(json.isNotBlank()) { "Tax profile JSON cannot be empty." }
        val dto = jsonSerializer.decodeFromString<TaxProfileJsonDto>(json)
        require(dto.id.isNotBlank()) { "Tax profile 'id' is required." }
        require(dto.displayName.isNotBlank()) { "Tax profile 'displayName' is required." }
        require(dto.countryCode.isNotBlank()) { "Tax profile 'countryCode' is required." }
        require(dto.currencyCode.isNotBlank()) { "Tax profile 'currencyCode' is required." }
        require(dto.fiscalYearStartMonth in 1..12) { "fiscalYearStartMonth must be between 1 and 12." }
        require(dto.equityHoldingPeriodDays >= 1) { "equityHoldingPeriodDays must be >= 1." }
        require(dto.otherAssetHoldingPeriodDays >= 1) { "otherAssetHoldingPeriodDays must be >= 1." }
        require(
            dto.standardDeduction.isFinite() && dto.standardDeduction >= 0.0 &&
                    dto.maxRebateAmount.isFinite() && dto.maxRebateAmount >= 0.0 &&
                    dto.zeroTaxRebateLimit.isFinite() && dto.zeroTaxRebateLimit >= 0.0 &&
                    dto.cessOrSurtaxPct.isFinite() && dto.cessOrSurtaxPct in 0.0..100.0 &&
                    dto.stcgRate.isFinite() && dto.stcgRate in 0.0..1.0 &&
                    dto.ltcgRate.isFinite() && dto.ltcgRate in 0.0..1.0 &&
                    dto.otherLtcgRate.isFinite() && dto.otherLtcgRate in 0.0..1.0 &&
                    dto.ltcgAnnualExemption.isFinite() && dto.ltcgAnnualExemption >= 0.0 &&
                    dto.advanceTaxThreshold.isFinite() && dto.advanceTaxThreshold >= 0.0 &&
                    dto.defaultIndirectTaxRate.isFinite() && dto.defaultIndirectTaxRate in 0.0..100.0 &&
                    dto.defaultWithholdingRate.isFinite() && dto.defaultWithholdingRate in 0.0..100.0
        ) { "Numeric rates must be in valid range (0..1 for CG rates, 0..100 for percentages) and thresholds must be finite and non-negative." }
        dto.brackets.forEach { bracket ->
            require(
                bracket.upTo.isFinite() && bracket.upTo >= 0.0 &&
                        bracket.rate.isFinite() && bracket.rate in 0.0..100.0
            ) {
                "Tax brackets must have finite non-negative upTo and rate between 0 and 100."
            }
        }
        dto.advanceTaxSchedule.forEach { milestone ->
            require(milestone.month in 1..12) {
                "Advance tax milestone '${milestone.quarter}' month (${milestone.month}) must be between 1 and 12."
            }
            require(milestone.day in 1..31) {
                "Advance tax milestone '${milestone.quarter}' day (${milestone.day}) must be between 1 and 31."
            }
            require(milestone.pct.isFinite() && milestone.pct in 0.0..100.0) {
                "Advance tax milestone '${milestone.quarter}' percentage (${milestone.pct}) must be between 0 and 100."
            }
        }
        val mode = when (dto.defaultIndirectTaxMode.trim().uppercase()) {
            "INCLUSIVE" -> "INCLUSIVE"
            "EXCLUSIVE" -> "EXCLUSIVE"
            else -> throw IllegalArgumentException(
                "Invalid defaultIndirectTaxMode '${dto.defaultIndirectTaxMode}'. Expected 'INCLUSIVE' or 'EXCLUSIVE'."
            )
        }
        val rebateMode = runCatching {
            TaxRebateMode.valueOf(dto.rebateMode.trim().uppercase())
        }.getOrElse {
            throw IllegalArgumentException(
                "Invalid rebateMode '${dto.rebateMode}'. Expected one of: ${
                    TaxRebateMode.entries.joinToString(", ") { it.name }
                }."
            )
        }
        val now = System.currentTimeMillis()
        TaxTemplateEntity(
            id = dto.id.trim(),
            displayName = dto.displayName.trim(),
            countryCode = dto.countryCode.trim().uppercase(),
            currencyCode = dto.currencyCode.trim().uppercase(),
            isCustom = true,
            isDefault = false,
            fiscalYearStartMonth = dto.fiscalYearStartMonth,
            standardDeduction = dto.standardDeduction,
            incomeTaxBracketsJson = serializeBrackets(dto.brackets.sortedBy { it.upTo }),
            zeroTaxRebateLimit = dto.zeroTaxRebateLimit,
            cessOrSurtaxPct = dto.cessOrSurtaxPct,
            equityHoldingPeriodDays = dto.equityHoldingPeriodDays,
            otherAssetHoldingPeriodDays = dto.otherAssetHoldingPeriodDays,
            stcgRate = dto.stcgRate,
            ltcgRate = dto.ltcgRate,
            ltcgAnnualExemption = dto.ltcgAnnualExemption,
            advanceTaxThreshold = dto.advanceTaxThreshold,
            advanceTaxScheduleJson = serializeAdvanceSchedule(dto.advanceTaxSchedule.sortedBy { it.pct }),
            defaultIndirectTaxRate = dto.defaultIndirectTaxRate,
            defaultIndirectTaxMode = mode,
            indirectTaxName = dto.indirectTaxName.trim().ifBlank { "Tax" },
            defaultWithholdingRate = dto.defaultWithholdingRate,
            withholdingTaxName = dto.withholdingTaxName.trim().ifBlank { "Withholding" },
            rebateMode = rebateMode.name,
            maxRebateAmount = dto.maxRebateAmount,
            allowItemizedDeductions = dto.allowItemizedDeductions,
            allowStclAgainstLtcg = dto.allowStclAgainstLtcg,
            otherLtcgRate = dto.otherLtcgRate,
            applyCessToCapitalGains = dto.applyCessToCapitalGains,
            createdAt = now,
            updatedAt = now
        )
    }

}
