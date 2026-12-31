package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.feature.investments.CapitalAssetsTabUiState
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun InvestmentsAssetsTab(
    state: CapitalAssetsTabUiState,
    onNavigateToAddMaintenance: (assetId: Long) -> Unit,
    onViewMaintenanceHistory: (AssetBookValueTuple) -> Unit,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    onLiquidateAsset: (AssetBookValueTuple) -> Unit = {},
    onEditAsset: (AssetBookValueTuple) -> Unit = {},
    onViewAssetHistoryById: (Long) -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = screenListContentPadding(hasFab = true),
        modifier = modifier.fillMaxSize()
    ) {
        if (state.capitalizedAssets.isEmpty() && state.disposedAssets.isEmpty()) {
            item(key = "assets_empty_state", contentType = "assets_empty_state") {
                if (searchQuery.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No assets matching \"$searchQuery\"",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    AssetsEmptyStateCard(goldColor = finColors.gold)
                }
            }
        } else {
            assetLayerSection(
                title = "Gold & Bullion",
                keyPrefix = "gold",
                items = state.goldAssets,
                sectionTotal = state.totalGoldValue,
                badgeColor = finColors.gold,
                formatter = formatter,
                onNavigateToAddMaintenance = onNavigateToAddMaintenance,
                onViewMaintenanceHistory = onViewMaintenanceHistory,
                onLiquidateAsset = onLiquidateAsset,
                onEditAsset = onEditAsset
            )
            assetLayerSection(
                title = "Real Estate & Property",
                keyPrefix = "property",
                items = state.realEstateAssets,
                sectionTotal = state.totalRealEstateValue,
                badgeColor = finColors.income,
                formatter = formatter,
                onNavigateToAddMaintenance = onNavigateToAddMaintenance,
                onViewMaintenanceHistory = onViewMaintenanceHistory,
                onLiquidateAsset = onLiquidateAsset,
                onEditAsset = onEditAsset
            )
            assetLayerSection(
                title = "Vehicles",
                keyPrefix = "vehicle",
                items = state.vehicleAssets,
                sectionTotal = state.totalVehicleValue,
                badgeColor = finColors.walletBlue,
                formatter = formatter,
                onNavigateToAddMaintenance = onNavigateToAddMaintenance,
                onViewMaintenanceHistory = onViewMaintenanceHistory,
                onLiquidateAsset = onLiquidateAsset,
                onEditAsset = onEditAsset
            )
            assetLayerSection(
                title = "Electronics & Hardware",
                keyPrefix = "electronics",
                items = state.electronicsAssets,
                sectionTotal = state.totalElectronicsValue,
                badgeColor = finColors.walletBlue,
                formatter = formatter,
                onNavigateToAddMaintenance = onNavigateToAddMaintenance,
                onViewMaintenanceHistory = onViewMaintenanceHistory,
                onLiquidateAsset = onLiquidateAsset,
                onEditAsset = onEditAsset
            )
            assetLayerSection(
                title = "Other Assets",
                keyPrefix = "other",
                items = state.otherAssets,
                sectionTotal = state.totalOtherValue,
                badgeColor = finColors.gold,
                formatter = formatter,
                onNavigateToAddMaintenance = onNavigateToAddMaintenance,
                onViewMaintenanceHistory = onViewMaintenanceHistory,
                onLiquidateAsset = onLiquidateAsset,
                onEditAsset = onEditAsset
            )
        }

        if (state.disposedAssets.isNotEmpty()) {
            item(key = "disposed_assets_header", contentType = "section_header") {
                Text(
                    text = "SOLD & DISPOSED ASSETS (${state.disposedAssets.size})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                )
            }
            items(
                items = state.disposedAssets,
                key = { "disposed_${it.id}" },
                contentType = { "disposed_asset_card" }
            ) { disposed ->
                val statusLabel = when (disposed.status) {
                    AssetStatus.DEPRECIATED -> {
                        val isExplicitDisposal =
                            disposed.notes.contains("scrap", ignoreCase = true) ||
                                    disposed.notes.contains("donat", ignoreCase = true) ||
                                    disposed.notes.contains("dispos", ignoreCase = true)
                        val elapsedMonths =
                            ((System.currentTimeMillis() - disposed.purchaseDate) / (30.4375 * 86_400_000.0))
                        if (!isExplicitDisposal &&
                            disposed.usefulLifeMonths > 0 &&
                            elapsedMonths >= disposed.usefulLifeMonths
                        ) {
                            "Fully Depreciated"
                        } else {
                            "Scrapped / Donated"
                        }
                    }
                    else -> disposed.status.name
                }
                Surface(
                    onClick = { onViewAssetHistoryById(disposed.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = disposed.assetName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = formatter.titleMaxLines,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${
                                    disposed.category.name.replace('_', ' ')
                                } • $statusLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = formatter.subtitleMaxLines,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatter.formatOverview(disposed.purchaseCost),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Original Cost",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

private fun LazyListScope.assetLayerSection(
    title: String,
    keyPrefix: String,
    items: List<AssetBookValueTuple>,
    sectionTotal: Double,
    badgeColor: Color,
    formatter: FinancialPrivacyFormatter,
    onNavigateToAddMaintenance: (Long) -> Unit,
    onViewMaintenanceHistory: (AssetBookValueTuple) -> Unit,
    onLiquidateAsset: (AssetBookValueTuple) -> Unit,
    onEditAsset: (AssetBookValueTuple) -> Unit
) {
    if (items.isEmpty()) return

    item(key = "${keyPrefix}_header", contentType = "section_header") {
        SectionHeader(
            title = title,
            badgeText = "${items.size} • ${formatter.formatOverview(sectionTotal)}",
            badgeColor = badgeColor,
            modifier = Modifier.padding(vertical = 4.dp)
        )
    }

    items(
        items = items,
        key = { "${keyPrefix}_${it.assetId}" },
        contentType = { "capitalized_asset_card" }
    ) { asset ->
        CapitalizedAssetCard(
            asset = asset,
            onLogMaintenanceClick = { onNavigateToAddMaintenance(asset.assetId) },
            onViewMaintenanceHistoryClick = { onViewMaintenanceHistory(asset) },
            onLiquidateClick = { onLiquidateAsset(asset) },
            onEditClick = { onEditAsset(asset) }
        )
    }
}

@Composable
private fun AssetsEmptyStateCard(goldColor: Color) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(20.dp)
                .fillMaxWidth()
        ) {
            Surface(
                shape = CircleShape,
                color = goldColor.copy(alpha = 0.12f),
                modifier = Modifier.size(52.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = null,
                        tint = goldColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "No Physical Assets Tracked",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Capitalize vehicles, gold bullion, and property with automatic depreciation or market valuation. Tap + below to add.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
