package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.icons.Whatshot
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Compact, interactive Daily Streak Pill with vector flame icon and active status indicator.
 * Strictly adheres to zero-emoji policy.
 */
@Composable
fun StreakFlamePill(
    streakCount: Int,
    isTodayActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors
    val flameColor =
        if (isTodayActive || streakCount > 0) finColors.gold else MaterialTheme.colorScheme.onSurfaceVariant
    val streakDescription =
        "$streakCount day streak, ${if (isTodayActive) "logged today" else "pending today"}"

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = streakDescription
            }
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (isTodayActive) finColors.gold.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(
                alpha = 0.5f
            ),
            border = BorderStroke(
                1.dp,
                if (isTodayActive) finColors.gold.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant.copy(
                    alpha = 0.35f
                )
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Whatshot,
                    contentDescription = null,
                    tint = flameColor,
                    modifier = Modifier.size(16.dp)
                )

                Spacer(modifier = Modifier.width(4.dp))

                Text(
                    text = "${streakCount}d",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = if (isTodayActive) finColors.gold else MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.width(5.dp))

                // Active/Pending status dot
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isTodayActive) finColors.income else finColors.gold)
                )
            }
        }
    }
}
