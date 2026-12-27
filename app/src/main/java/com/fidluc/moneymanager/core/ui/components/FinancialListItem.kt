package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalUiPreferences
import com.fidluc.moneymanager.ui.theme.financialColors

private val FinancialCardShape = RoundedCornerShape(16.dp)

@Composable
fun FinancialListItem(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    amountText: String,
    amountColor: Color,
    supportingAmountText: String? = null,
    isVoided: Boolean = false,
    isSelected: Boolean = false,
    leadingIconSlot: (@Composable () -> Unit)? = null,
    expandedContentSlot: (@Composable () -> Unit)? = null,
    titleMaxLines: Int = 1,
    subtitleMaxLines: Int = 1,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val uiPreferences = LocalUiPreferences.current
    val shouldWrap = uiPreferences.wrapListItemText || formatter.wrapListItemText
    val effectiveTitleMaxLines = if (titleMaxLines == 1 && shouldWrap) 3 else titleMaxLines
    val effectiveSubtitleMaxLines = if (subtitleMaxLines == 1 && shouldWrap) 2 else subtitleMaxLines
    var isExpanded by remember { mutableStateOf(false) }

    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val borderColor = remember(isSelected, isVoided, colorScheme.primary, colorScheme.outline) {
        when {
            isSelected -> colorScheme.primary
            isVoided -> colorScheme.outline.copy(alpha = 0.4f)
            else -> colorScheme.outline.copy(alpha = 0.7f)
        }
    }
    val containerColor = remember(isSelected, colorScheme.primaryContainer, colorScheme.surface) {
        if (isSelected) {
            colorScheme.primaryContainer.copy(alpha = 0.22f)
        } else {
            colorScheme.surface
        }
    }
    val fontScale = LocalDensity.current.fontScale
    val itemHorizontalGap = if (fontScale > 1.2f) 10.dp else 12.dp
    val amountTextStyle = remember(typography.bodyLarge) {
        typography.bodyLarge.copy(
            fontFeatureSettings = "tnum",
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp
        )
    }
    val supportingAmountTextStyle = remember(typography.labelSmall) {
        typography.labelSmall.copy(
            fontFeatureSettings = "tnum"
        )
    }

    val cardModifier = modifier
        .fillMaxWidth()
        .clip(FinancialCardShape)
        .border(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = borderColor,
            shape = FinancialCardShape
        )
        .then(
            when {
                onLongClick != null -> Modifier.combinedClickable(
                    onClick = {
                        if (onClick != null) {
                            onClick()
                        } else if (expandedContentSlot != null) {
                            isExpanded = !isExpanded
                        }
                    },
                    onLongClick = onLongClick
                )

                onClick != null || expandedContentSlot != null -> Modifier.clickable {
                    if (onClick != null) {
                        onClick()
                    } else if (expandedContentSlot != null) {
                        isExpanded = !isExpanded
                    }
                }

                else -> Modifier
            }
        )

    Card(
        shape = FinancialCardShape,
        colors = CardDefaults.cardColors(
            containerColor = containerColor
        ),
        modifier = cardModifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingIconSlot != null) {
                    leadingIconSlot()
                    Spacer(modifier = Modifier.width(itemHorizontalGap))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = effectiveTitleMaxLines,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isVoided) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isVoided) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.financialColors.expenseContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = "VOIDED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.financialColors.onExpenseContainer,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = effectiveSubtitleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(itemHorizontalGap))

                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.widthIn(max = 152.dp)
                ) {
                    Text(
                        text = amountText,
                        color = amountColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = amountTextStyle
                    )
                    if (supportingAmountText != null) {
                        Text(
                            text = supportingAmountText,
                            style = supportingAmountTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (expandedContentSlot != null && isExpanded) {
                Column {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    expandedContentSlot()
                }
            }
        }
    }
}
