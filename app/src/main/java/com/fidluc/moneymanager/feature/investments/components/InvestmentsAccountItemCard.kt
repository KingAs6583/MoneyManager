package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun InvestmentsAccountItemCard(
    account: AccountTreeNode,
    isLiability: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                AccountAvatar(name = account.name, size = 40.dp)
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = formatter.titleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = account.subType.name.replace("_", " "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = formatter.subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = formatter.formatOverview(account.directBalance),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                color = if (isLiability) {
                    finColors.expense
                } else {
                    if (account.directBalance >= 0.0) finColors.income else finColors.expense
                }
            )
        }
    }
}
