package com.fidluc.moneymanager.feature.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.icons.AccountBalance
import com.fidluc.moneymanager.core.ui.icons.ArrowDropDown
import com.fidluc.moneymanager.core.ui.icons.ArrowDropUp
import com.fidluc.moneymanager.core.ui.icons.ListAlt
import com.fidluc.moneymanager.core.ui.icons.Timeline
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Dedicated full-screen hub launched from the Ledger Speed Dial for
 * Loans, Debts, Capitalized Assets, and Investment Trades.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDebtAssetHubScreen(
    modifier: Modifier = Modifier,
    activeLoans: List<DebtLoanEntity>,
    onNavigateBack: () -> Unit,
    onPayLoanClick: () -> Unit,
    onLendClick: () -> Unit,
    onBorrowClick: () -> Unit,
    onBuyAssetClick: () -> Unit,
    onRecordTradeClick: () -> Unit
) {
    val finColors = MaterialTheme.financialColors

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            EditorTopBar(
                title = "Loans, Debts & Assets",
                onDismiss = onNavigateBack
            )
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "LOANS & DEBTS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HubActionCard(
                title = "Pay Loan EMI / Prepay",
                subtitle = when (activeLoans.size) {
                    0 -> "Record EMI, prepayment, or create a new bank loan"
                    1 -> "Pay EMI, prepay, or top up ${activeLoans.first().counterpartyName}"
                    else -> "${activeLoans.size} active bank loans - select inside screen"
                },
                icon = Icons.Outlined.AccountBalance,
                accentColor = finColors.walletBlue,
                onClick = onPayLoanClick
            )

            HubActionCard(
                title = "Lend Money",
                subtitle = "Record money given to a friend or contact (Receivable)",
                icon = Icons.Filled.ArrowDropUp,
                accentColor = finColors.income,
                onClick = onLendClick
            )

            HubActionCard(
                title = "Borrow / Take Loan",
                subtitle = "Record money borrowed from a friend or a new bank loan",
                icon = Icons.Filled.ArrowDropDown,
                accentColor = finColors.rose,
                onClick = onBorrowClick
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "ASSETS & INVESTMENTS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HubActionCard(
                title = "Buy Capitalized Asset",
                subtitle = "Track physical assets (watch, laptop, vehicle, gold) with depreciation",
                icon = Icons.AutoMirrored.Filled.ListAlt,
                accentColor = MaterialTheme.colorScheme.tertiary,
                onClick = onBuyAssetClick
            )

            HubActionCard(
                title = "Record Stock / MF Trade",
                subtitle = "Log a buy or sell trade in your brokerage or mutual fund account",
                icon = Icons.Filled.Timeline,
                accentColor = finColors.walletBlue,
                onClick = onRecordTradeClick
            )
        }
    }
}

@Composable
private fun HubActionCard(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accentColor.copy(alpha = 0.12f),
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.padding(9.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
