package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Statutory and custom tax configuration profile for multi-jurisdiction taxation.
 * Encapsulates income brackets, capital gains, advance tax milestones, indirect taxes, and withholding.
 */
@Entity(
    tableName = "tax_templates",
    indices = [
        Index(value = ["country_code"], name = "index_tax_template_country"),
        Index(value = ["currency_code"], name = "index_tax_template_currency")
    ]
)
data class TaxTemplateEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "display_name")
    val displayName: String,

    @ColumnInfo(name = "country_code")
    val countryCode: String,

    @ColumnInfo(name = "currency_code")
    val currencyCode: String,

    @ColumnInfo(name = "is_custom", defaultValue = "0")
    val isCustom: Boolean = false,

    @ColumnInfo(name = "is_default", defaultValue = "0")
    val isDefault: Boolean = false,

    @ColumnInfo(name = "fiscal_year_start_month", defaultValue = "4")
    val fiscalYearStartMonth: Int = 4,

    @ColumnInfo(name = "standard_deduction", defaultValue = "0.0")
    val standardDeduction: Double = 0.0,

    @ColumnInfo(name = "income_tax_brackets_json")
    val incomeTaxBracketsJson: String,

    @ColumnInfo(name = "zero_tax_rebate_limit", defaultValue = "0.0")
    val zeroTaxRebateLimit: Double = 0.0,

    @ColumnInfo(name = "cess_or_surtax_pct", defaultValue = "0.0")
    val cessOrSurtaxPct: Double = 0.0,

    @ColumnInfo(name = "equity_holding_period_days", defaultValue = "365")
    val equityHoldingPeriodDays: Int = 365,

    @ColumnInfo(name = "other_asset_holding_period_days", defaultValue = "730")
    val otherAssetHoldingPeriodDays: Int = 730,

    @ColumnInfo(name = "stcg_rate", defaultValue = "0.20")
    val stcgRate: Double = 0.20,

    @ColumnInfo(name = "ltcg_rate", defaultValue = "0.125")
    val ltcgRate: Double = 0.125,

    @ColumnInfo(name = "ltcg_annual_exemption", defaultValue = "0.0")
    val ltcgAnnualExemption: Double = 0.0,

    @ColumnInfo(name = "advance_tax_threshold", defaultValue = "0.0")
    val advanceTaxThreshold: Double = 0.0,

    @ColumnInfo(name = "advance_tax_schedule_json")
    val advanceTaxScheduleJson: String,

    @ColumnInfo(name = "default_indirect_tax_rate", defaultValue = "0.0")
    val defaultIndirectTaxRate: Double = 0.0,

    @ColumnInfo(name = "default_indirect_tax_mode", defaultValue = "EXCLUSIVE")
    val defaultIndirectTaxMode: String = "EXCLUSIVE",

    @ColumnInfo(name = "indirect_tax_name", defaultValue = "GST")
    val indirectTaxName: String = "GST",

    @ColumnInfo(name = "default_withholding_rate", defaultValue = "0.0")
    val defaultWithholdingRate: Double = 0.0,

    @ColumnInfo(name = "withholding_tax_name", defaultValue = "TDS")
    val withholdingTaxName: String = "TDS",

    @ColumnInfo(name = "rebate_mode", defaultValue = "NONE")
    val rebateMode: String = "NONE",

    @ColumnInfo(name = "max_rebate_amount", defaultValue = "0.0")
    val maxRebateAmount: Double = 0.0,

    @ColumnInfo(name = "allow_itemized_deductions", defaultValue = "1")
    val allowItemizedDeductions: Boolean = true,

    @ColumnInfo(name = "allow_stcl_against_ltcg", defaultValue = "1")
    val allowStclAgainstLtcg: Boolean = true,

    @ColumnInfo(name = "other_ltcg_rate", defaultValue = "0.125")
    val otherLtcgRate: Double = 0.125,

    @ColumnInfo(name = "apply_cess_to_capital_gains", defaultValue = "1")
    val applyCessToCapitalGains: Boolean = true,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
