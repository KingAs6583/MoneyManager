---
name: privacy-biometric-security
description: Enforces bank-grade biometric security, background-resume lock lifecycle via ProcessLifecycleOwner, 10x/100x public privacy value scaling via CompositionLocal, FLAG_SECURE recents protection, and strict zero-telemetry offline boundaries for Money Manager.
---

# Privacy, Biometric Security & Value Masking Standards

This skill defines the mandatory security architecture, biometric authentication flows, and
privacy-shielding rendering standards for Money Manager.

---

## 1. Zero Telemetry & Offline Boundary Enforcement

- **No Network Permissions:** `AndroidManifest.xml` must never declare
  `android.permission.INTERNET`.
- **Zero Third-Party SDKs:** Never include third-party crash reporting, analytics (Firebase, Sentry,
  Mixpanel), or ad trackers.
- **Local Error Handling:** Exceptions and database issues are logged locally via `AppLogger` inside
  `BuildConfig.DEBUG` only. Production builds must never log personally identifiable or financial
  details.

---

## 2. Bank-Grade Biometric App Lock (`BiometricPrompt`)

- **Credential Support:** Support both strong biometrics (fingerprint/face) and device credentials
  (PIN/pattern/password) using AndroidX
  `BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL`.
- **Lifecycle Coordination (`ProcessLifecycleOwner`):**
    - Monitor app transitions between foreground and background.
    - Record `lastBackgroundTimestamp` when app enters `ON_STOP`.
    - When app resumes on `ON_START`, if `currentTime - lastBackgroundTimestamp > lockTimeoutMillis`
      (or if timeout is set to "Immediately"), set `isAppLocked = true` in the root state.

---

## 3. Root-Level Lock Screen Overlay Pattern

Do **not** navigate away from the current route to a lock screen; instead, render a full-screen
**Root Lock Overlay** directly inside `App.kt` over the existing `NavHost`:

```kotlin
@Composable
fun App(rootViewModel: AppViewModel = viewModel()) {
    val isLocked by rootViewModel.isLockedState.collectAsStateWithLifecycle()
    
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(...) { innerPadding ->
            AppNavHost(navController = navController, modifier = Modifier.padding(innerPadding))
        }

        // Full-screen biometric barrier overlay
        if (isLocked) {
            BiometricLockOverlayScreen(
                onUnlockRequested = { activity -> rootViewModel.promptBiometricUnlock(activity) }
            )
        }
    }
}
```

---

## 4. 10x / 100x Value Scaler & Public Masking (`LocalFinancialPrivacyFormatter`)

When viewing financial data in public spaces, users can toggle the privacy scaler mode to obfuscate
exact numbers:

- **`NORMAL`:** Displays true amounts (e.g., `₹1,24,500.00`).
- **`SCALE_10X`:** Divides numbers by 10 (e.g., `₹12,450.00`).
- **`SCALE_100X`:** Divides numbers by 100 (e.g., `₹1,245.00`).
- **`MASKED`:** Conceals values entirely with bullets (e.g., `₹ ••••••`).

### CompositionLocal Architecture

Provide a `FinancialPrivacyFormatter` at the root theme/container level:

```kotlin
val LocalFinancialPrivacyFormatter = staticCompositionLocalOf<FinancialPrivacyFormatter> {
    FinancialPrivacyFormatter(mode = PrivacyScalerMode.NORMAL)
}

// In any UI Composable displaying currency:
@Composable
fun AmountDisplay(amount: Double, currencySymbol: String = "₹") {
    val formatter = LocalFinancialPrivacyFormatter.current
    Text(text = formatter.format(amount, currencySymbol))
}
```

---

## 5. Recents Screen Masking (`FLAG_SECURE`)

- In `MainActivity.kt`, when biometric lock is enabled or user preferences specify recents masking,
  dynamically apply `WindowManager.LayoutParams.FLAG_SECURE` on `onPause()` to prevent Android's
  task switcher (recents screen) from taking a screenshot of sensitive account balances.
