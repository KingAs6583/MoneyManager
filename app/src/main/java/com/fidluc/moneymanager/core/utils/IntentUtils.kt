package com.fidluc.moneymanager.core.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

object IntentUtils {

    /**
     * Copies text to the system clipboard safely.
     */
    fun copyToClipboard(context: Context, label: String, text: String) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = ClipData.newPlainText(label, text)
            clipboard?.setPrimaryClip(clip)
            AppLogger.d("IntentUtils", "Successfully copied to clipboard: $label")
        } catch (e: Exception) {
            AppLogger.e("IntentUtils", "Failed to copy to clipboard", e)
        }
    }

    /**
     * Triggers the system share sheet to share plain text.
     */
    fun shareText(context: Context, text: String, subject: String = "Share") {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(intent, null).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            AppLogger.d("IntentUtils", "Share sheet triggered successfully.")
        } catch (e: Exception) {
            AppLogger.e("IntentUtils", "Failed to trigger share sheet", e)
        }
    }

    /**
     * Opens a web URL in the device's browser.
     */
    fun openUrl(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AppLogger.d("IntentUtils", "Opened URL: $url")
        } catch (e: Exception) {
            AppLogger.e("IntentUtils", "Failed to open URL: $url", e)
        }
    }

    /**
     * Opens an email client to send an email.
     */
    fun sendEmail(context: Context, recipient: String, subject: String = "", body: String = "") {
        try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = "mailto:$recipient".toUri()
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AppLogger.d("IntentUtils", "Email client triggered for: $recipient")
        } catch (e: Exception) {
            AppLogger.e("IntentUtils", "Failed to send email", e)
        }
    }
}
