package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Modular contextual FAB and SpeedDial for the Investments screen.
 * - Overview tab (0): No FAB
 * - Assets tab (1): + Asset (Gold)
 * - Debts tab (2): + Debt / Loan (Coral)
 * - Securities tab (3): SpeedDial (+ Trade / + Position & Fixed Income)
 */
@Composable
fun InvestmentsSpeedDialFab(
    modifier: Modifier = Modifier,
    currentPage: Int,
    isSpeedDialExpanded: Boolean,
    onToggleSpeedDial: () -> Unit,
    onDismissSpeedDial: () -> Unit,
    onAddAsset: () -> Unit,
    onAddDebtLoan: (initialType: String) -> Unit,
    onRecordTrade: () -> Unit,
    onAddPosition: () -> Unit
) {
    val finColors = MaterialTheme.financialColors

    when (currentPage) {
        0 -> {
            // Overview: clean, distraction-free
        }

        1 -> {
            FloatingActionButton(
                onClick = onAddAsset,
                containerColor = finColors.gold,
                contentColor = Color.White,
                modifier = modifier
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Asset")
            }
        }

        2 -> {
            Column(
                modifier = modifier,
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(visible = isSpeedDialExpanded) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = finColors.income,
                            shadowElevation = 3.dp,
                            modifier = Modifier.clickable {
                                onDismissSpeedDial()
                                onAddDebtLoan("LENT_TO_OTHER")
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "+ I Lent Money",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = finColors.rose,
                            shadowElevation = 3.dp,
                            modifier = Modifier.clickable {
                                onDismissSpeedDial()
                                onAddDebtLoan("BORROWED_FROM_OTHER")
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "+ I Borrowed Money",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = finColors.walletBlue,
                            shadowElevation = 3.dp,
                            modifier = Modifier.clickable {
                                onDismissSpeedDial()
                                onAddDebtLoan("FORMAL_LOAN")
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "+ Bank Loan",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                FloatingActionButton(
                    onClick = onToggleSpeedDial,
                    containerColor = finColors.rose,
                    contentColor = Color.White,
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = if (isSpeedDialExpanded) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = if (isSpeedDialExpanded) "Close Options" else "Add Debt / Loan"
                    )
                }
            }
        }

        3 -> {
            Column(
                modifier = modifier,
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(visible = isSpeedDialExpanded) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primary,
                            shadowElevation = 3.dp,
                            modifier = Modifier.clickable {
                                onDismissSpeedDial()
                                onRecordTrade()
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "+ Buy / Sell Trade",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = finColors.walletBlue,
                            shadowElevation = 3.dp,
                            modifier = Modifier.clickable {
                                onDismissSpeedDial()
                                onAddPosition()
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "+ Add Holding / FD",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                FloatingActionButton(
                    onClick = onToggleSpeedDial,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = if (isSpeedDialExpanded) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = if (isSpeedDialExpanded) "Close Options" else "Add Security / Trade"
                    )
                }
            }
        }
    }
}

