# Changelog

All notable changes to **BestRecharge** are documented in this file.

## [1.1.0] - 2026-12-05 (Version Code 2)

### Added
- **`libphonenumber` Country-Aware Validation (`PhoneNumberValidator`) & Hardware Telephony Telemetry**: Integrated `com.googlecode.libphonenumber:libphonenumber:8.13.50` (Apache 2.0) and expanded `SimProfileEntity` (`AppDatabase` v3) to capture genuine Android telephony metadata (`subscriptionId`, `carrierName`, `mccMnc`, `countryIso`, `simState`, `networkOperatorName/Code`, `subscriptionType`) with `TelephonyCallback` (API 31+) & `OnSubscriptionsChangedListener` listeners and explicit source badges (`AUTO-DETECTED`, `USER-ENTERED`, `USER VERIFIED`, `NOT AVAILABLE`).
- **Genuine App Discovery & Verified Redirection (`ProviderAppLauncher`, `UpiRedirectionManager`)**: Added `PackageManager` installation/enabled checks (`versionName`, launchability), verified carrier scheme deep links (`myvi://myvi.in/prepaid/recharge`, `jio://com.jio.myjio/dl/recharge`), Play Store fallback (`openAppStore`), UPI app discovery via `upi://pay` (`Google Pay`, `PhonePe`, `Paytm`, `BHIM`, `Amazon Pay`, `CRED`, `MobiKwik`), safe `Intent.createChooser()` routing without fabricated VPAs, and Profile `Clear All Stored Data` DB reset.
- **Rebuilt Guided Inspection Architecture & Zero-Fabrication Provenance (`DataStatuses`)**: Added `AccessibilityInspectionService`, `ProviderSessionManager` (timeouts, retries, sensitive-screen pause/resume), `ProviderNavigationController`, `ProviderOfferExtractor`, `ProviderOfferParser`, `ProviderDataValidator`, `ProviderInspectionRepository`, provenance stamping (`EXTRACTED BUT UNVERIFIED`, `USER PROVIDED`, `VERIFIED`, `EXPIRED`, `NOT AVAILABLE`), and manual **Add Plan** flow in Compare.
- **Decimal-Safe Currency Math (`CurrencyMath`)**: Refactored `DealCalculator`, `DealBreakdown`, and `SavingsFragment` summary accounting to use `BigDecimal` (`RoundingMode.HALF_UP`) and calendar-safe `java.time.LocalDate` ISO-8601 expiry validation.
- **Complete Multi-Filter Catalog & Strict Empty State**: Added `Under ₹100`, `Daily Data`, `3 GB/day`, `28+ Days`, `56+ Days` filter chips across Home & Compare, sorting (`Price`, `Validity`, `Daily Data`, `Cost/Day`), and strict *"No plans match your selected preferences."* / honest empty-catalog handling.
- **Persistent User Preferences (`UserPreferenceRepository`)**: Persisted Paytm (installed + 60-day inactive), BHIM, PhonePe, Google Pay, Amazon Pay, and RuPay Credit Card UPI flags in Room DB, driving real-time recalculation across Home, Offers Explorer, and `BestDealActivity`.
- **Full Dark Theme Support**: Added `res/values-night/colors.xml`, `res/values-night/themes.xml`, and semantic hero card colors (`hero_card_bg`, `hero_card_text`) across all layouts.

### Fixed
- **Zero Fake Production Seed Data**: Purged all hardcoded recharge plans, offers, cashback rules, `"vi_349_hero"` fallbacks, and fake default phone numbers (`9847837607` / `98101 23456`) from `BestRechargeApp`, `OnboardingActivity`, `BestDealActivity`, and `TelecomRedirectionHelper`; clean install starts strictly unconfigured.
- **"Credited" / "Credit Card" Substring False-Positive Offer Fabrication**: Fixed word-boundary regex (`\bcred(?:\s+pay|\s+upi)?\b(?!ited|it\b)`) in `ProviderOfferParser` and `UpiRedirectionManager` and removed invented ₹20 fallback values when card text lacks an explicit benefit amount.
- **Wallet Balance Cross-Card Parser Bleed**: Stopped `ProviderOfferParser.extractPlans` from misparsing wallet/available balance amounts or bleeding into subsequent plan cards.
- **SIM Number Non-Fabrication & MNP Safety**: Removed hardcoded fake mobile number seeding on startup, updated `SimDetectorManager` so hardware SIM carriers/MCC-MNC take strict precedence over prefix guesses, and rejected invalid zero-digit carrier strings (`0000000000`).
- **Active Offer Expiry Bug & Honest OCR Fallback**: Replaced legacy hardcoded dates with rolling `CurrencyMath.defaultActiveExpiryDate()` and kept `ScreenshotOcrManager` strictly honest via clipboard/manual raw-terms decoding.
- **Accessibility Inspection Pipeline Reliability (`AccessibilityEventProcessor`, `ProviderNavigationController`, `BaseProviderInspectionWorkflow`, `ProviderInspectionRepository`)**: Enabled `flagIncludeNotImportantViews` + BSNL alt package scoping, resolved live target windows via `AccessibilityService.getWindows()` so overlays never shadow carrier trees, added gesture tap & largest-container scroll fallbacks for Jetpack Compose/WebView UIs, added splash/loading patience & auto-resume after OTP/PIN pauses, synchronized repository session counts before DB writes, and checked live bound services via `AccessibilityManager`.
- **Split-Token Offer/Plan Parsing (`ProviderOfferParser`)**: Merged horizontally split currency nodes (`"₹"` + `"349"`) via row coalescing, extracted all offers & coupons per card, and widened genuine discount/percentage-cap/cashback patterns without losing zero-fabrication strictness.
- **Release Build Configuration**: Configured `release` build variant (`versionCode 2`, `versionName 1.1.0`) cleanly for F-Droid and direct APK installation (`6,630,938` bytes).

## [1.0.0] - 2026-11-06
- Initial native Android release with Room v2, offline F-Droid refactoring, initial Guided Inspection AccessibilityService, DoT prefix helper, and core 5-tab UI.
