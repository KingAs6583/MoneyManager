package com.fidluc.moneymanager.core.ui.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.security.securityManager

/**
 * Metadata for the most recently exported file in the current screen session,
 * powering the persistent [com.fidluc.moneymanager.core.ui.components.LastExportedFileBanner].
 */
@Immutable
data class LastExportedFile(
    val fileName: String,
    val uri: Uri,
    val mimeType: String,
    val canOpenDirectly: Boolean
)

/**
 * Resolves a human-readable filename from a SAF [Uri], falling back to [fallback]
 * if the provider does not expose [OpenableColumns.DISPLAY_NAME].
 */
fun resolveExportDisplayName(context: Context, uri: Uri, fallback: String): String {
    return try {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
            } else {
                null
            }
        } ?: fallback
    } catch (_: Exception) {
        fallback
    }
}

/**
 * Launches Android's chooser for [intent] with `FLAG_ACTIVITY_NEW_TASK` when called
 * from a non-[Activity] context, returning `false` if no handler is available or launching fails.
 * When [suppressAutoLock] is `true`, auto-lock suppression is enabled before launch and
 * cleared immediately on failure.
 */
fun startChooserSafely(
    context: Context,
    intent: Intent,
    title: String,
    suppressAutoLock: Boolean = false
): Boolean {
    if (suppressAutoLock) {
        context.securityManager.suppressNextAutoLock()
    }
    return try {
        val chooser = Intent.createChooser(intent, title).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
        true
    } catch (_: ActivityNotFoundException) {
        if (suppressAutoLock) {
            context.securityManager.clearAutoLockSuppression()
        }
        false
    } catch (_: Exception) {
        if (suppressAutoLock) {
            context.securityManager.clearAutoLockSuppression()
        }
        false
    }
}

/**
 * Launches Android's chooser with [Intent.ACTION_VIEW] for viewable exported files
 * (e.g. `.xlsx` or `.csv`). Returns `false` if no compatible viewer app is installed.
 */
fun openExportedFile(context: Context, uri: Uri, mimeType: String): Boolean {
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return startChooserSafely(context, viewIntent, "Open exported file")
}

/**
 * Launches Android's share sheet with [Intent.ACTION_SEND] for plain-text content
 * (e.g. shareable account/debt statements). Returns `false` if no app can handle the intent.
 */
fun sharePlainText(
    context: Context,
    text: String,
    title: String = "Share Statement"
): Boolean {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TEXT, text)
        type = "text/plain"
    }
    return startChooserSafely(context, sendIntent, title)
}

/**
 * Launches Android's share sheet with [Intent.ACTION_SEND] for any exported file
 * (`.xlsx`, `.csv`, `.db`, `.enc`).
 */
fun shareExportedFile(
    context: Context,
    uri: Uri,
    mimeType: String,
    title: String = "Share exported file"
): Boolean {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return startChooserSafely(context, sendIntent, title)
}

/**
 * Suppresses app auto-lock before launching an external activity/picker via [block],
 * clearing the suppression immediately on [ActivityNotFoundException] or any other [Exception]
 * before rethrowing non-handler exceptions.
 */
inline fun launchWithAutoLockSuppression(
    context: Context,
    onNotFound: () -> Unit = {},
    block: () -> Unit
): Boolean {
    context.securityManager.suppressNextAutoLock()
    return try {
        block()
        true
    } catch (_: ActivityNotFoundException) {
        context.securityManager.clearAutoLockSuppression()
        onNotFound()
        false
    } catch (e: Exception) {
        context.securityManager.clearAutoLockSuppression()
        throw e
    }
}