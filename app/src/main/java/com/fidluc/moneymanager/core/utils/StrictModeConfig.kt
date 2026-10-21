package com.fidluc.moneymanager.core.utils

import android.os.Build
import android.os.StrictMode
import android.util.Log

object StrictModeConfig {

    // 1. Removed unused 'var isDebug' property.

    fun enableStrictMode(isDebug: Boolean) {
        if (isDebug) {
            Log.d("StrictModeConfig", "Enabling strict mode policies")

            val threadPolicyBuilder = StrictMode.ThreadPolicy.Builder()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()

            // 2. Handle specific OEM issues or specific API levels
            // If you want to enable disk reads but ignore the startup noise from Vivo,
            // you can't easily filter it, so keeping it commented is acceptable.
            // However, it is better to enable it specifically for debugging your own code
            // and tolerate the noise, or use 'detectCustomSlowCalls'.
            // .detectDiskReads()

            // 3. Check for API level before using penaltyFlashScreen
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                // penaltyFlashScreen is deprecated in API 31+
                @Suppress("DEPRECATION")
                threadPolicyBuilder.penaltyFlashScreen()
            }

            StrictMode.setThreadPolicy(threadPolicyBuilder.build())

            val vmPolicyBuilder = StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedSqlLiteObjects()
                .detectActivityLeaks()
                .penaltyLog()

            // 4. Add Cleartext Network detection (API 23+)
            vmPolicyBuilder.detectCleartextNetwork()

            // 5. Add File URI exposure detection (Prevent App crashing on file sharing)
            vmPolicyBuilder.detectFileUriExposure()

            // 6. Detect Leaked Registration Objects (API 16+)
            // Note: This can be noisy on some devices due to Google Play Services
            vmPolicyBuilder.detectLeakedRegistrationObjects()

            StrictMode.setVmPolicy(vmPolicyBuilder.build())
        }
    }
}
