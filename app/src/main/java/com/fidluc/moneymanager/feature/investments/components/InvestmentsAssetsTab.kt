package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.feature.investments.CapitalAssetsTabUiState
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun InvestmentsAssetsTab(
    state: CapitalAssetsTabUiState,
    onNavigateToAddMaintenance: (assetId: Long) -> Unit,
    onViewMaintenanceHistory: (AssetBookValueTuple) -> Unit,
    onNavigateToAccountDetail: (accountId: Long) -> Unit,
    onLiquidateAsset: (AssetBookValueTuple) -> Unit = {},
    onNavigateToAddAsset: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Text(
                text = "CAPITALIZED PHYSICAL ASSETS (The Gold Rule)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (state.capitalizedAssets.isEmpty()) {
            item {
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
                            color = finColors.gold.copy(alpha = 0.12f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = null,
                                    tint = finColors.gold,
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
                            text = "Capitalize vehicles, gold bullion, and property with automatic depreciation schedule calculations.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onNavigateToAddAsset,
                            colors = ButtonDefaults.buttonColors(containerColor = finColors.gold),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "+ Add Physical Asset",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        } else {
            items(state.capitalizedAssets, key = { "asset_${it.assetId}" }) { asset ->
                CapitalizedAssetCard(
                    asset = asset,
                    onLogMaintenanceClick = { onNavigateToAddMaintenance(asset.assetId) },
                    onViewMaintenanceHistoryClick = { onViewMaintenanceHistory(asset) },
                    onLiquidateClick = { onLiquidateAsset(asset) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "LIQUID BANK & CASH ACCOUNTS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (state.assetAccounts.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = 0.35f
                        )
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No liquid bank or cash accounts found. Accounts added in the Accounts Hub will automatically reflect here.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(state.assetAccounts, key = { "acc_${it.accountId}" }) { account ->
                InvestmentsAccountItemCard(
                    account = account,
                    isLiability = false,
                    onClick = { onNavigateToAccountDetail(account.accountId) }
                )
            }
        }
    }
}
