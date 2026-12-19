package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Universal, lightweight screen framing container.
 * Eliminates nested SubcomposeLayout / nested Scaffold performance overhead on low-end devices.
 *
 * @param isStandalone True for isolated drilldown screens needing a dedicated Scaffold (when root bottomBar is hidden).
 *                     False (default) for top-level screens sharing the root scaffold and bottom navigation.
 */
@Composable
fun AppScreenContainer(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    isStandalone: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(),
    containerColor: Color = MaterialTheme.colorScheme.background,
    content: @Composable (PaddingValues) -> Unit
) {
    if (isStandalone) {
        Scaffold(
            topBar = topBar,
            bottomBar = bottomBar,
            floatingActionButton = floatingActionButton,
            snackbarHost = { snackbarHostState?.let { ThemedSnackbarHost(it) } },
            containerColor = containerColor,
            modifier = modifier.fillMaxSize()
        ) { innerPadding ->
            content(innerPadding)
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(containerColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = contentPadding.calculateBottomPadding())
            ) {
                topBar()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    content(contentPadding)
                }
                bottomBar()
            }

            // Floating Action Button anchored cleanly at bottom-end above bottom-nav
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 16.dp,
                        bottom = contentPadding.calculateBottomPadding() + 16.dp
                    )
            ) {
                floatingActionButton()
            }

            // SnackbarHost anchored at bottom-center above bottom-nav
            if (snackbarHostState != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            bottom = contentPadding.calculateBottomPadding() + 16.dp
                        )
                ) {
                    ThemedSnackbarHost(snackbarHostState)
                }
            }
        }
    }
}

@Composable
private fun ThemedSnackbarHost(hostState: SnackbarHostState) {
    SnackbarHost(hostState = hostState) { data ->
        Snackbar(
            snackbarData = data,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            actionColor = MaterialTheme.colorScheme.primary,
            dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(12.dp)
        )
    }
}
