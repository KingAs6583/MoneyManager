package com.fidluc.moneymanager.core.utils

import android.util.Log
import com.fidluc.moneymanager.BuildConfig


object AppLogger {
    // App-wide logging toggle defaulting to BuildConfig.DEBUG
    var enableLogging: Boolean = BuildConfig.DEBUG

    fun d(tag: String, message: String) {
        if (enableLogging) {
            Log.d(tag, message)
        }
    }

    fun i(tag: String, message: String) {
        if (enableLogging) {
            Log.i(tag, message)
        }
    }

    fun w(tag: String, message: String) {
        if (enableLogging) {
            Log.w(tag, message)
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (enableLogging) {
            if (throwable != null) {
                Log.e(tag, message, throwable)
            } else {
                Log.e(tag, message)
            }
        }
    }
}
