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
        val rebateMode = when {
            entity.id == "in_new_2024" || entity.id.contains(
                "new",
                ignoreCase = true
            ) -> TaxRebateMode.MARGINAL_RELIEF

            entity.zeroTaxRebateLimit > 0.0 -> TaxRebateMode.FULL_REBATE
            else -> TaxRebateMode.NONE
        }
        val maxRebate = if (entity.id == "in_old_2024" || entity.id.contains(
                "old",
                ignoreCase = true
            )
        ) 12500.0 else 0.0
        val allowItemized =
            !(entity.id == "in_new_2024" || entity.id.contains("new", ignoreCase = true))

        return TaxProfileModel(
            id = entity.id,
            displayName = entity.displayName,
            countryCode = entity.countryCode,
            currencyCode = entity.currencyCode,
            isCustom = entity.isCustom,
            isDefault = entity.isDefault,
            fiscalYearStartMonth = entity.fiscalYearStartMonth,
            standardDeduction = entity.standardDeduction,
            allowItemizedDeductions = allowItemized,
            rebateMode = rebateMode,
            maxRebateAmount = maxRebate,
            allowStclAgainstLtcg = true,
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
