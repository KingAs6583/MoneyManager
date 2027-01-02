package com.fidluc.moneymanager.testutil

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CancellationException
import org.robolectric.shadows.ShadowContentResolver

/**
 * Shared Robolectric test [ContentProvider] that throws [CancellationException] whenever a stream
 * is opened, for verifying coroutine cancellation safety and single-flight guard release.
 */
class CancellingContentProvider(
    private val message: String = "Simulated cancellation"
) : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        throw CancellationException(message)

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor =
        throw CancellationException(message)

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        fun register(
            context: Context,
            authority: String,
            message: String = "Simulated cancellation",
            path: String = "item"
        ): Uri {
            val provider = CancellingContentProvider(message).apply {
                attachInfo(context, ProviderInfo().apply { this.authority = authority })
            }
            ShadowContentResolver.registerProviderInternal(authority, provider)
            return Uri.parse("content://$authority/$path")
        }
    }
}
