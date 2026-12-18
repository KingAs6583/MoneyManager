package com.fidluc.moneymanager.core.ui.help

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.FeatureInfoBottomSheet

/**
 * Reusable contextual info icon button that opens [FeatureInfoBottomSheet] for a [HelpTopic].
 * Use [compact] = true for inline placement next to card headers or form labels,
 * and [compact] = false (default) for TopAppBar actions.
 */
@Composable
fun InfoIconButton(
    topic: HelpTopic,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    contentDescription: String = "Explain ${topic.title}"
) {
    var showSheet by remember { mutableStateOf(false) }

    if (showSheet) {
        FeatureInfoBottomSheet(
            topic = topic,
            onDismissRequest = { showSheet = false }
        )
    }

    if (compact) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, radius = 14.dp),
                    role = Role.Button,
                    onClick = { showSheet = true }
                )
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
        }
    } else {
        IconButton(
            onClick = { showSheet = true },
            modifier = modifier
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = contentDescription,
                tint = tint
            )
        }
    }
}
