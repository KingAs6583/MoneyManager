package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.data.database.dao.TaxTemplateDao
import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.domain.tax.TaxProfileParser
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * Repository orchestrating statutory and custom tax profile management,
 * automated currency-to-profile resolution, and persistence.
 */
class TaxTemplateRepository(
    private val taxTemplateDao: TaxTemplateDao,
    private val appSettingsDataStore: AppSettingsDataStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeAllTemplates(): Flow<List<TaxTemplateEntity>> =
        taxTemplateDao.observeAllTemplates().distinctUntilChanged()

    suspend fun getTemplateById(id: String): TaxTemplateEntity? = withContext(ioDispatcher) {
        taxTemplateDao.getTemplateById(id)
    }

    /**
     * Reactively emits the active tax profile model.
     * Automatically resolves default regional profiles based on currency if no explicit profile is set.
     */
    val activeProfileFlow: Flow<TaxProfileModel> = combine(
        appSettingsDataStore.activeTaxTemplateIdFlow,
        appSettingsDataStore.currencySymbolFlow,
        taxTemplateDao.observeAllTemplates()
    ) { activeId, currencySymbol, templates ->
        val resolvedCurrency = LocaleCurrencyHelper.getCurrencyCodeForSymbol(currencySymbol)
        val resolved = if (!activeId.isNullOrBlank()) {
            templates.find { it.id == activeId }
        } else {
            null
        } ?: run {
            templates.firstOrNull {
                it.currencyCode.equals(
                    resolvedCurrency,
                    ignoreCase = true
                ) && it.isDefault
            }
                ?: templates.firstOrNull {
                    it.currencyCode.equals(
                        resolvedCurrency,
                        ignoreCase = true
                    )
                }
                ?: templates.firstOrNull { it.isDefault }
                ?: templates.firstOrNull()
        }

        if (resolved != null) {
            TaxProfileParser.toDomain(resolved)
        } else {
            // Fallback default
            TaxProfileModel(
                id = "fallback",
                displayName = "Standard Baseline",
                countryCode = "GLOBAL",
                currencyCode = resolvedCurrency,
                isCustom = false,
                isDefault = true,
                fiscalYearStartMonth = 1,
                standardDeduction = 0.0,
                brackets = emptyList(),
                zeroTaxRebateLimit = 0.0,
                cessOrSurtaxPct = 0.0,
                equityHoldingPeriodDays = 365,
                otherAssetHoldingPeriodDays = 730,
                stcgRate = 0.15,
                ltcgRate = 0.10,
                ltcgAnnualExemption = 0.0,
                advanceTaxThreshold = 0.0,
                advanceTaxSchedule = emptyList(),
                defaultIndirectTaxRate = 0.0,
                defaultIndirectTaxMode = "EXCLUSIVE",
                indirectTaxName = "Tax",
                defaultWithholdingRate = 0.0,
                withholdingTaxName = "Tax Withholding",
                otherLtcgRate = 0.10,
                applyCessToCapitalGains = false
            )
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    suspend fun setActiveTemplateId(id: String?) = withContext(ioDispatcher) {
        appSettingsDataStore.setActiveTaxTemplateId(id)
    }

    suspend fun insertOrUpdateTemplate(template: TaxTemplateEntity) = withContext(ioDispatcher) {
        taxTemplateDao.insertOrUpdateTemplate(template.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteCustomTemplate(id: String) = withContext(ioDispatcher) {
        taxTemplateDao.deleteCustomTemplate(id)
        val currentActiveId = appSettingsDataStore.activeTaxTemplateIdFlow.first()
        if (currentActiveId == id) {
            appSettingsDataStore.setActiveTaxTemplateId(null)
        }
    }
}
