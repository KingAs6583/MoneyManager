package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
object MoneyManagerBottomSheetDefaults {
    val SheetShape: Shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

    @Composable
    fun DragHandle(
        modifier: Modifier = Modifier,
        color: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    ) {
        BottomSheetDefaults.DragHandle(
            modifier = modifier,
            color = color
        )
    }
}

/**
 * Remembers a [SheetState] that vetoes user dismissal/collapse while [isLocked] is true.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberLockedModalBottomSheetState(
    isLocked: Boolean,
    skipPartiallyExpanded: Boolean = true
): SheetState {
    val locked by rememberUpdatedState(isLocked)
    return rememberModalBottomSheetState(
        skipPartiallyExpanded = skipPartiallyExpanded,
        confirmValueChange = { target ->
            if (locked) {
                target == SheetValue.Expanded ||
                        (!skipPartiallyExpanded && target == SheetValue.PartiallyExpanded)
            } else {
                true
            }
        }
    )
}

/**
 * Theme-standardized Material 3 ModalBottomSheet for Money Manager.
 * Ensures Deep Petrol surface container, 24dp top corners, and styled subtle drag handle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyManagerModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    shape: Shape = MoneyManagerBottomSheetDefaults.SheetShape,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    dragHandle: @Composable (() -> Unit)? = { MoneyManagerBottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = {
        WindowInsets.navigationBars.union(WindowInsets.ime)
    },
    properties: ModalBottomSheetProperties = ModalBottomSheetDefaults.properties,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        dragHandle = dragHandle,
        contentWindowInsets = contentWindowInsets,
        properties = properties,
        content = content
    )
}
