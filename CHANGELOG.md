# Changelog

All notable changes to **BestRecharge** are documented in this file.

## [1.1.0] - 2026-12-05 (Version Code 2)

### Added
- **Decimal-Safe Currency Math (`CurrencyMath`)**: Refactored `DealCalculator`, `DealBreakdown`, and `SavingsFragment` summary accounting to use `BigDecimal` (`RoundingMode.HALF_UP`) and calendar-safe `java.time.LocalDate` ISO-8601 expiry validation.
- **Complete Multi-Filter Catalog & Strict Empty State**: Added `Under ₹100`, `Daily Data`, `3 GB/day`, `28+ Days`, `56+ Days` filter chips across Home & Compare, sorting (`Price`, `Validity`, `Daily Data`, `Cost/Day`), and strict *"No plans match your selected preferences."* handling without unrelated fallback plans.
- **Persistent User Preferences (`UserPreferenceRepository`)**: Persisted Paytm (installed + 60-day inactive), BHIM, PhonePe, Google Pay, Amazon Pay, and RuPay Credit Card UPI flags in Room DB, driving real-time recalculation across Home, Offers Explorer, and `BestDealActivity`.
- **Unified Provider Inspection Engine (`BaseProviderInspectionWorkflow`)**: Upgraded all four telecom adapters (`Vi`, `Jio`, `Airtel`, `BSNL`) with multi-tab navigation, bounded scrolling + gesture swipes, popup dismissal, CAPTCHA/OTP/PIN safety pauses, Terms modal close-button handling, and checkout navigation assistance.
- **Full Dark Theme Support**: Added `res/values-night/colors.xml`, `res/values-night/themes.xml`, and semantic hero card colors (`hero_card_bg`, `hero_card_text`) across all layouts.
- **Offer Explorer & Savings Upgrades**: Added live search, category/guarantee/eligibility filters, sorting, and interactive confirmed-cashback entry dialogs.
- **Complete Documentation Suite**: Added `ENVIRONMENT_AUDIT.md`, `PROJECT_AUDIT.md`, `ARCHITECTURE.md`, `IMPLEMENTATION_PLAN.md`, `OFFER_CALCULATION.md`, `TESTING.md`, `FDROID_RELEASE.md`, `KNOWN_LIMITATIONS.md`, and `CHANGELOG.md`.

### Fixed
- **Active Offer Expiry Bug**: Replaced legacy `"2026-11-30"` offer expiration timestamps in baseline seed data, `ScreenContentParser`, and `ScreenshotOcrManager` with dynamic rolling `CurrencyMath.defaultActiveExpiryDate()`.
- **SIM Number Non-Fabrication & MNP Safety**: Removed hardcoded fake mobile number seeding on startup, updated `SimDetectorManager` so hardware SIM carriers/MCC-MNC take strict precedence over prefix guesses, and rejected invalid zero-digit carrier strings (`0000000000`).
- **Honest OCR Fallback**: Replaced hardcoded sample text return inside `ScreenshotOcrManager.processScreenshot()` with honest dimension verification, clipboard paste parsing, and live raw-terms parsing; removed stale proprietary ML Kit strings.
- **Overlay Lifecycle Cleanup**: Ensured `InspectionOverlayManager.hideOverlay()` runs on cancel, error, package exit, interrupt, and unbind events.
- **Release Build Configuration**: Configured `release` build variant (`versionCode 2`, `versionName 1.1.0`) cleanly for F-Droid and direct APK installation.

## [1.0.0] - 2026-11-06
- Initial native Android release with Room v2, offline F-Droid refactoring, initial Guided Inspection AccessibilityService, DoT prefix helper, and core 5-tab UI.
