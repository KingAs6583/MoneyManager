package com.fidluc.moneymanager.feature.qalab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem

private val TIME_JUMP_PRESETS = listOf(1, 7, 31)

@Composable
internal fun QaTimeTravelCard(
    isBusy: Boolean,
    runCatchUpAfterJump: Boolean,
    onToggleRunCatchUp: (Boolean) -> Unit,
    onSimulateTimeJump: (Int) -> Unit,
    onOpenDatePicker: () -> Unit,
    onRunCatchUp: () -> Unit
) {
    SettingsGroup(title = "Time-Travel (Recurring, Depreciation, Envelopes & Goals)") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = "Run Catch-Up After Jump",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (runCatchUpAfterJump) {
                            "Executes recurring & rollovers immediately"
                        } else {
                            "Shifts due dates only (inspect pending in Wealth)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = runCatchUpAfterJump, onCheckedChange = onToggleRunCatchUp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TIME_JUMP_PRESETS.forEach { days ->
                    OutlinedButton(
                        onClick = { onSimulateTimeJump(days) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("+${days}d", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }

            SettingsNavigationItem(
                title = "Pick Custom Target Date",
                subtitle = "Jump to any future date to test due recurring & depreciation",
                icon = Icons.Default.DateRange,
                onClick = { if (!isBusy) onOpenDatePicker() }
            )

            SettingsNavigationItem(
                title = "Run Startup Catch-Up Engine",
                subtitle = "Execute catch-up check for current timestamp",
                icon = Icons.Default.PlayArrow,
                onClick = onRunCatchUp
            )
        }
    }
}
