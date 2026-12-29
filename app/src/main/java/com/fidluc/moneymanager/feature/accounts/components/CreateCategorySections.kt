package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity

@Composable
internal fun CategorySuggestionsRow(
    suggestions: List<String>,
    currentName: String,
    onSelectSuggestion: (String) -> Unit
) {
    Column {
        Text(
            text = "SUGGESTIONS",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.8.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        val suggestionScrollState = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(suggestionScrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { suggestion ->
                val isSelected = currentName.equals(suggestion, ignoreCase = true)
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectSuggestion(suggestion) },
                    label = {
                        Text(
                            text = suggestion,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }
    }
}

@Composable
internal fun StealthScalingCard(
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    stealthPercentageText: String,
    onStealthPercentageChange: (String) -> Unit
) {
    Card(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Advanced Privacy (Stealth Scaling)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        InfoIconButton(
                            topic = HelpTopic.STEALTH_SCALING,
                            compact = true
                        )
                    }
                    Text(
                        text = "Current scaling: ${stealthPercentageText.ifBlank { "100" }}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Text(
                        text = "Scales displayed totals when Stealth Mode is ON (e.g., 70% obscures true income around others without changing real ledger balances).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MoneyManagerTextField(
                        value = stealthPercentageText,
                        onValueChange = onStealthPercentageChange,
                        label = "Stealth Display Percentage (1-100%)",
                        placeholder = "100",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
internal fun DefaultLinkedAssetSection(
    activeAssets: List<AssetHoldingEntity>,
    selectedDefaultAssetId: Long?,
    onSelectAsset: (Long?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "DEFAULT LINKED ASSET (OPTIONAL)",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.8.sp
        )
        Text(
            text = if (selectedDefaultAssetId != null && activeAssets.none { it.id == selectedDefaultAssetId }) {
                "Previously linked asset is archived. Tap None to clear or select an active asset below."
            } else {
                "Auto-links this asset when logging expenses or importing statements under this category (e.g., Petrol -> Car)."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedDefaultAssetId == null,
                onClick = { onSelectAsset(null) },
                label = { Text("None", fontSize = 12.sp, maxLines = 1) }
            )
            activeAssets.forEach { asset ->
                FilterChip(
                    selected = selectedDefaultAssetId == asset.id,
                    onClick = {
                        onSelectAsset(if (selectedDefaultAssetId == asset.id) null else asset.id)
                    },
                    label = {
                        Text(
                            text = asset.assetName,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
    }
}

@Composable
internal fun ParentMigrationCard(
    parentDirectTxCount: Int,
    parentName: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Move $parentDirectTxCount existing transaction${if (parentDirectTxCount == 1) "" else "s"} from \"$parentName\"",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Reassign direct transactions on \"$parentName\" to this new subcategory.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

internal fun getCategorySuggestions(
    isExpense: Boolean,
    parentName: String?
): List<String> {
    if (parentName != null) {
        val lower = parentName.lowercase()
        return when {
            "food" in lower || "dine" in lower || "dining" in lower || "eat" in lower ->
                listOf(
                    "Groceries",
                    "Dining Out",
                    "Coffee & Cafe",
                    "Snacks",
                    "Food Delivery",
                    "Canteen"
                )

            "transport" in lower || "transit" in lower || "travel" in lower || "commute" in lower ->
                listOf(
                    "Fuel & Petrol",
                    "Parking",
                    "Public Transit",
                    "Cab / Taxi",
                    "Vehicle Maintenance",
                    "Tolls"
                )

            "hous" in lower || "util" in lower || "home" in lower || "rent" in lower ->
                listOf(
                    "Electricity",
                    "Water",
                    "Internet / Wi-Fi",
                    "House Rent",
                    "Maintenance",
                    "Gas Cylinder"
                )

            "health" in lower || "medic" in lower || "care" in lower ->
                listOf(
                    "Pharmacy & Medicine",
                    "Doctor Consultation",
                    "Dental",
                    "Gym & Fitness",
                    "Health Insurance"
                )

            "shop" in lower || "cloth" in lower ->
                listOf(
                    "Clothing & Apparel",
                    "Electronics",
                    "Home Decor",
                    "Personal Care",
                    "Footwear"
                )

            "entertain" in lower || "leisure" in lower ->
                listOf(
                    "Streaming Services",
                    "Movies & Concerts",
                    "Gaming",
                    "Hobbies",
                    "Books & Magazines"
                )

            else ->
                listOf(
                    "General Supplies",
                    "Daily Essentials",
                    "Maintenance",
                    "Subscriptions",
                    "Miscellaneous"
                )
        }
    } else if (isExpense) {
        return listOf(
            "Food & Dining",
            "Transportation",
            "Housing & Utilities",
            "Healthcare",
            "Shopping",
            "Entertainment",
            "Education",
            "Travel"
        )
    } else {
        return listOf(
            "Salary",
            "Freelance & Gig",
            "Bonus & Commission",
            "Dividends & Interest",
            "Rental Income",
            "Gifts & Grants",
            "Cashback & Refunds"
        )
    }
}
