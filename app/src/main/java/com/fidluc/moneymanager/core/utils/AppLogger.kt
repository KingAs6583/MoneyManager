package com.fidluc.moneymanager.core.utils

import android.util.Log
import com.fidluc.moneymanager.BuildConfig

object AppLogger {
    // App-wide logging toggle; permanently disabled in release builds
    var enableLogging: Boolean = BuildConfig.DEBUG
        set(value) {
            field = if (BuildConfig.DEBUG) value else false
        }

    fun d(tag: String, message: String) {
        if (BuildConfig.DEBUG && enableLogging) {
            Log.d(tag, message)
        }
    }

    fun i(tag: String, message: String) {
        if (BuildConfig.DEBUG && enableLogging) {
            Log.i(tag, message)
        }
    }

    fun w(tag: String, message: String) {
        if (BuildConfig.DEBUG && enableLogging) {
            Log.w(tag, message)
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (BuildConfig.DEBUG && enableLogging) {
            if (throwable != null) {
                Log.e(tag, message, throwable)
            } else {
                Log.e(tag, message)
            }
        }
    }
}
