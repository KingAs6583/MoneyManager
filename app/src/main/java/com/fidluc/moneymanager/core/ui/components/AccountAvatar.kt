package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.ui.theme.PetrolLightOnSurface
import kotlin.math.absoluteValue

/**
 * Account/Category Avatar badge inspired by TimeSheet's ProjectAvatar.
 * Dynamically computes a harmonious background color from the account name.
 */
@Composable
fun AccountAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    customColor: Color? = null
) {
    val firstChar = name.trim().firstOrNull()?.uppercaseChar() ?: '?'
    val backgroundColor = remember(name, customColor) {
        customColor ?: run {
            val hue = (name.hashCode().absoluteValue % 360).toFloat()
            Color.hsv(hue, 0.55f, 0.75f)
        }
    }
    val initialColor = remember(backgroundColor) {
        val bgLum = backgroundColor.luminance()
        val darkLum = PetrolLightOnSurface.luminance()
        val whiteLum = 1.0f
        val contrastWithDark = (maxOf(bgLum, darkLum) + 0.05f) / (minOf(bgLum, darkLum) + 0.05f)
        val contrastWithWhite = (maxOf(bgLum, whiteLum) + 0.05f) / (minOf(bgLum, whiteLum) + 0.05f)
        if (contrastWithDark >= contrastWithWhite) PetrolLightOnSurface else Color.White
    }

    Box(
        modifier = modifier
            .size(size)
            .background(color = backgroundColor, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = firstChar.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = initialColor
        )
    }
}
