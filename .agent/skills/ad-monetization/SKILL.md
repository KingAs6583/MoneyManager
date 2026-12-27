---
name: ad-monetization
description: Provides expert guidance, policy compliance rules, and implementation patterns for integrating Google AdMob ads in Android applications. Use this skill when setting up AdMob, managing Ad Unit IDs (automatic test vs production switching), implementing UMP GDPR/CCPA user consent flows, handling banner/interstitial/rewarded ad lifecycles, and avoiding Google Play policy violations.
---

# AdMonetization & AdMob Best Practices

This skill defines the mandatory implementation, safety, and policy compliance standards for
monetization using Google AdMob in Android applications.

---

## 1. Ad Unit ID Safety & Environment Switching

- **Never Hardcode Production IDs in Debug Builds:** Always use an environment switcher that
  automatically serves Google's official sample test IDs during development (`BuildConfig.DEBUG`)
  and switches to live production IDs in release builds.
- **Accidental Clicks Warning:** Clicking your own live ads during testing will result in an
  immediate and permanent AdMob account ban. Always verify using test IDs.

---

## 2. GDPR & CCPA Compliance (UMP Consent SDK)

- **Mandatory Consent Flow:** For users in the EEA, UK, and California, you must request consent for
  personalized ads using the Google User Messaging Platform (UMP) SDK before initializing the Mobile
  Ads SDK or loading ads.
- **Consent Check:** Initialize `MobileAds` only after the consent form status is resolved.

---

## 3. Composable Banner & Interstitial Lifecycle Management

- **Banner AdView:** Wrap AdView inside an AndroidView Composable, ensuring proper lifecycle pausing
  and destruction to prevent memory leaks.
- **Interstitial Preloading:** Preload interstitial ads in the background (`loadAd()`) so they
  display instantly when triggered without causing UI freezing.

---
