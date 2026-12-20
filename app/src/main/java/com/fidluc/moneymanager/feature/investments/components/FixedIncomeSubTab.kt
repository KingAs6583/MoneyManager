package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import com.fidluc.moneymanager.data.database.model.AggregatedHolding

internal fun LazyListScope.fixedIncomeSubTabItems(
    fixedIncomeHoldings: List<AggregatedHolding>,
    searchQuery: String,
    onNavigateToStockDetail: (String, String?) -> Unit,
    onSelectLiquidate: (AggregatedHolding) -> Unit,
    onSelectUpdatePrice: (AggregatedHolding) -> Unit,
    onRequestRecordTrade: ((assetType: String, symbol: String, companyName: String, price: Double?) -> Unit)?
) {
    if (fixedIncomeHoldings.isEmpty()) {
        item(key = "empty_fixed_income") {
            if (searchQuery.isNotBlank()) {
                PortfolioSearchEmptyMessage(query = searchQuery, noun = "fixed income positions")
            } else {
                PortfolioEmptyStateCard(
                    title = "No Fixed Income Positions",
                    subtitle = "Track Fixed Deposits, Government Bonds, Sovereign Gold Bonds (SGBs), and T-Bills.",
                    buttonText = "+ Add Fixed Income",
                    onAction = { onRequestRecordTrade?.invoke("FIXED_DEPOSIT", "", "", null) }
                )
            }
        }
        return
    }

    items(
        items = fixedIncomeHoldings,
        key = { "fixed_income_${it.assetType}_${it.symbol}" },
        contentType = { "holding_card" }
    ) { holding ->
        AggregatedHoldingCard(
            holding = holding,
            onClick = { onNavigateToStockDetail(holding.symbol, holding.assetType) },
            onLiquidateClick = { onSelectLiquidate(it) },
            onUpdatePriceClick = { onSelectUpdatePrice(it) }
        )
    }
}
