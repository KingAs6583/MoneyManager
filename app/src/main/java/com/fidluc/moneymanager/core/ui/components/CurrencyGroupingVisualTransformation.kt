package com.fidluc.moneymanager.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem

/**
 * Live grouping [VisualTransformation] backed by [NumericInputGrouping]'s stack-scoped
 * `StringBuilder` engine. Keeps underlying Compose state completely unformatted while
 * displaying Indian (`1,00,000.50`) or International (`100,000.50`) grouping separators.
 */
@Immutable
class CurrencyGroupingVisualTransformation(
    private val scaleSystem: NumberScaleSystem = NumberScaleSystem.INTERNATIONAL,
    private val groupingSep: Char = ',',
    private val decimalSep: Char = '.'
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty() || raw.indexOf(groupingSep) >= 0) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val negOffset = if (raw[0] == '-') 1 else 0
        val dotIndex = raw.indexOf(decimalSep, negOffset)
        val intEnd = if (dotIndex >= 0) dotIndex else raw.length
        val intLen = intEnd - negOffset
        if (intLen <= 3) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val formatted = NumericInputGrouping.formatGroupedNumberString(
            raw = raw,
            scaleSystem = scaleSystem,
            groupingSep = groupingSep,
            decimalSep = decimalSep
        )
        val origLen = raw.length
        val transLen = formatted.length
        val totalSeps = transLen - origLen

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, origLen)
                if (clamped <= negOffset + 1) return clamped
                if (clamped >= intEnd) return clamped + totalSeps
                val digitsBefore = clamped - negOffset
                var sepsBefore = 0
                for (d in 1 until digitsBefore) {
                    if (NumericInputGrouping.hasSeparatorBeforeDigit(d, intLen, scaleSystem)) {
                        sepsBefore++
                    }
                }
                return clamped + sepsBefore
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, transLen)
                if (clamped <= negOffset) return clamped
                var sepsSeen = 0
                var origPos = negOffset
                var transPos = negOffset
                while (transPos < clamped && origPos < origLen) {
                    if (formatted[transPos] == groupingSep) {
                        sepsSeen++
                        transPos++
                    } else {
                        origPos++
                        transPos++
                    }
                }
                return (clamped - sepsSeen).coerceIn(0, origLen)
            }
        }

        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}

@Composable
fun rememberCurrencyVisualTransformation(
    scaleSystem: NumberScaleSystem = LocalFinancialPrivacyFormatter.current.numberScaleSystem
): VisualTransformation = remember(scaleSystem) {
    CurrencyGroupingVisualTransformation(scaleSystem = scaleSystem)
}
