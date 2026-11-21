package com.fidluc.moneymanager.feature.tax.engine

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

    fun toDomain(entity: TaxTemplateEntity): TaxProfileModel {
        return TaxProfileModel(
            id = entity.id,
            displayName = entity.displayName,
            countryCode = entity.countryCode,
            currencyCode = entity.currencyCode,
            isCustom = entity.isCustom,
            isDefault = entity.isDefault,
            fiscalYearStartMonth = entity.fiscalYearStartMonth,
            standardDeduction = entity.standardDeduction,
            brackets = parseBrackets(entity.incomeTaxBracketsJson),
            zeroTaxRebateLimit = entity.zeroTaxRebateLimit,
            cessOrSurtaxPct = entity.cessOrSurtaxPct,
            equityHoldingPeriodDays = entity.equityHoldingPeriodDays,
            otherAssetHoldingPeriodDays = entity.otherAssetHoldingPeriodDays,
            stcgRate = entity.stcgRate,
            ltcgRate = entity.ltcgRate,
            ltcgAnnualExemption = entity.ltcgAnnualExemption,
            advanceTaxThreshold = entity.advanceTaxThreshold,
            advanceTaxSchedule = parseAdvanceSchedule(entity.advanceTaxScheduleJson),
            defaultIndirectTaxRate = entity.defaultIndirectTaxRate,
            defaultIndirectTaxMode = entity.defaultIndirectTaxMode,
            indirectTaxName = entity.indirectTaxName,
            defaultWithholdingRate = entity.defaultWithholdingRate,
            withholdingTaxName = entity.withholdingTaxName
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
}
