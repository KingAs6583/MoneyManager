package com.fidluc.moneymanager.feature.settings.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.feature.settings.FyCloseProgressUiState
import java.util.Calendar

data class CompletedFiscalYearOption(
    val label: String,
    val startMillis: Long,
    val endMillis: Long
)

fun buildCompletedFiscalYears(startMonth: FiscalYearStartMonth): List<CompletedFiscalYearOption> {
    val now = Calendar.getInstance()
    val startCalMonth = when (startMonth) {
        FiscalYearStartMonth.APRIL -> Calendar.APRIL
        FiscalYearStartMonth.JANUARY -> Calendar.JANUARY
        FiscalYearStartMonth.JULY -> Calendar.JULY
        FiscalYearStartMonth.OCTOBER -> Calendar.OCTOBER
    }
    val currentFyStartYear = if (now.get(Calendar.MONTH) >= startCalMonth) {
        now.get(Calendar.YEAR)
    } else {
        now.get(Calendar.YEAR) - 1
    }

    return (1..3).map { offset ->
        val fyStartYear = currentFyStartYear - offset
        val startCal = Calendar.getInstance().apply {
            set(fyStartYear, startCalMonth, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = (startCal.clone() as Calendar).apply {
            add(Calendar.YEAR, 1)
            add(Calendar.MILLISECOND, -1)
        }
        val label = if (startCalMonth == Calendar.JANUARY) {
            "$fyStartYear"
        } else {
            val endYrShort = (fyStartYear + 1) % 100
            "$fyStartYear-${endYrShort.toString().padStart(2, '0')}"
        }
        CompletedFiscalYearOption(
            label = label,
            startMillis = startCal.timeInMillis,
            endMillis = endCal.timeInMillis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResetTransactionsKeepAccountsSheet(
    onConfirmReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Reset Transactions (Keep Accounts)?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                text = "All transactions, ledger entries, holdings, and debts will be wiped and balances reset to 0. Your Cash, Bank, Card, Brokerage accounts, Categories, Envelopes, Templates, and Recurring Rules will stay intact.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Text(
                    text = "Safety Guarantee: A local 5-day rollback backup is saved automatically before any data is wiped. If backup fails, reset aborts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) { Text("Cancel") }
                Button(
                    onClick = onConfirmReset,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.weight(1f)
                ) { Text("Backup & Reset") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloseFiscalYearSheet(
    fiscalYearStartMonth: FiscalYearStartMonth,
    onLaunchExport: (option: CompletedFiscalYearOption, password: String?, pruneAfterExport: Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val options = remember(fiscalYearStartMonth) { buildCompletedFiscalYears(fiscalYearStartMonth) }
    var selectedIdx by remember { mutableIntStateOf(0) }
    var pruneAfterExport by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }

    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Close & Archive Past Fiscal Year",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Saves FY closing snapshots, exports a marked Read-Only Audit Archive (.db/.enc), and optionally prunes old unlinked entries while carrying forward closing balances. A 5-day rollback backup is saved automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            options.forEachIndexed { idx, opt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedIdx = idx }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selectedIdx == idx, onClick = { selectedIdx = idx })
                    Text(
                        text = "FY ${opt.label}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selectedIdx == idx) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Prune old FY transactions",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Posts Opening Balances for new FY; preserves active asset/trade entries",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = pruneAfterExport, onCheckedChange = { pruneAfterExport = it })
            }

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Archive Password (Optional AES-256)") },
                placeholder = { Text("Leave blank for unencrypted .db") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onLaunchExport(
                            options[selectedIdx],
                            password.takeIf { it.isNotBlank() },
                            pruneAfterExport
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export & Close")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FyOperationProgressSheet(
    state: FyCloseProgressUiState,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target -> target == androidx.compose.material3.SheetValue.Expanded }
    )
    MoneyManagerModalBottomSheet(
        onDismissRequest = {},
        sheetState = sheetState,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Processing Database Operation...",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = state.stepLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LinearProgressIndicator(
                progress = { state.progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
