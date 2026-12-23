package com.fidluc.moneymanager.feature.tax.engine

import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.domain.tax.CapitalGainsSummary
import com.fidluc.moneymanager.domain.tax.TaxHarvestingEngine
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class TaxHarvestingEngineTest {

    @Test
    fun computeHarvestingOpportunities_whenRemainingLtcgExemption_identifiesHarvestingPositions() {
        val now = System.currentTimeMillis()
        val twoYearsAgo = now - TimeUnit.DAYS.toMillis(730)

        val positions = listOf(
            InvestmentPositionEntity(
                id = 1,
                accountId = 10,
                symbol = "INFY",
                name = "Infosys Ltd",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 100.0,
                averageBuyPrice = 1200.0,
                currentPrice = 1700.0,
                unrealizedPnl = 50000.0,
                startDate = twoYearsAgo
            ),
            InvestmentPositionEntity(
                id = 2,
                accountId = 10,
                symbol = "TCS",
                name = "Tata Consultancy Services",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 50.0,
                averageBuyPrice = 3000.0,
                currentPrice = 3800.0,
                unrealizedPnl = 40000.0,
                startDate = twoYearsAgo
            )
        )

        // Realized LTCG so far = 25,000 (exemptLtcg consumed = 25,000) -> Remaining exemption out of 1,25,000 is 1,00,000
        val realizedSummary = CapitalGainsSummary(
            equityLtcg = 25000.0,
            equityStcg = 0.0,
            exemptLtcg = 25000.0
        )

        val summary = TaxHarvestingEngine.computeHarvestingOpportunities(
            positions = positions,
            realizedCgSummary = realizedSummary,
            currentTimestamp = now
        )

        assertEquals(100000.0, summary.remainingLtcgExemption, 0.001)
        assertEquals(2, summary.harvestableOpportunities.size)
        // Total harvestable gains = 50,000 (INFY) + 40,000 (TCS) = 90,000
        assertEquals(90000.0, summary.totalHarvestableGains, 0.001)
    }

    @Test
    fun computeHarvestingOpportunities_taxLossHarvesting_identifiesUnrealizedLosses() {
        val now = System.currentTimeMillis()
        val oneYearAgo = now - TimeUnit.DAYS.toMillis(400)

        val positions = listOf(
            InvestmentPositionEntity(
                id = 1,
                accountId = 10,
                symbol = "PAYTM",
                name = "One97 Communications",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 50.0,
                averageBuyPrice = 900.0,
                currentPrice = 600.0,
                unrealizedPnl = -15000.0,
                startDate = oneYearAgo
            )
        )

        val summary = TaxHarvestingEngine.computeHarvestingOpportunities(
            positions = positions,
            realizedCgSummary = CapitalGainsSummary(),
            currentTimestamp = now
        )

        assertEquals(1, summary.taxLossOffsetOpportunities.size)
        assertEquals(15000.0, summary.totalUnrealizedLosses, 0.001)
    }

    @Test
    fun computeHarvestingOpportunities_emptyOrZeroPositions_returnsSafeZeroSummary() {
        val summary = TaxHarvestingEngine.computeHarvestingOpportunities(
            positions = emptyList(),
            realizedCgSummary = CapitalGainsSummary()
        )

        assertEquals(0, summary.harvestableOpportunities.size)
        assertEquals(0, summary.taxLossOffsetOpportunities.size)
        assertEquals(0.0, summary.totalHarvestableGains, 0.001)
        assertEquals(0.0, summary.totalUnrealizedLosses, 0.001)
    }
}
