package com.fidluc.moneymanager.feature.qalab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.SettingsGroup

@Composable
internal fun QaRegressionFixturesCard(
    isBusy: Boolean,
    onRequestSeed: () -> Unit,
    onRequestCleanup: () -> Unit
) {
    SettingsGroup(title = "PR #12 Regression Fixtures ('QA-REG:')") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Seeds isolated edge cases: Refund-Only month, Bad-Debt under renamed category, Zero-Limit CC, Same-Symbol Equity+Crypto, and 100.008% envelope rules.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRequestSeed,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("Seed QA-REG:", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onRequestCleanup,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("Cleanup Only", fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}
