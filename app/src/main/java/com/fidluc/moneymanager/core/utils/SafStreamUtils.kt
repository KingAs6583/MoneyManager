package com.fidluc.moneymanager.core.utils

import android.content.ContentResolver
import android.net.Uri
import java.io.OutputStream

/**
 * Opens a writable SAF stream using truncate mode (`"wt"`), falling back to the
 * provider's default write mode if `"wt"` returns null.
 */
fun ContentResolver.openOutputStreamTruncated(uri: Uri): OutputStream? =
    openOutputStream(uri, "wt") ?: openOutputStream(uri)
