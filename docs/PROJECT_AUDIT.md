**Updated Architecture Status:** Room `version 3`, Java 17, Android Jetpack MVVM, Material 3 XML Views, `libphonenumber 8.13.50`.
All critical functional defects identified in commit `8d12349` and subsequent pre-recovery builds have been resolved and verified (including zero fake seed data, `Credited`/`Credit Card` regex false-positive removal, verified Vi/Jio/UPI deep-link `<queries>`, clean empty-catalog UI & manual **Add Plan**, and Profile `Clear All Stored Data`). See `docs/IMPLEMENTATION_PLAN.md` and `docs/TESTING.md` for verified evidence.

---

# BestRecharge — Project Audit

**Historical Audited Commit:** `8d12349`
**Primary Package:** `com.bestrecharge.app`
**Language / Architecture:** Java 17, Android Jetpack MVVM, Room (`version 2` -> upgraded to `version 3`), Material 3 XML Views

---

## 1. Module-by-Module Status & Identified Defects

### Module A — SIM & Mobile Number Intelligence (`SimDetectorManager`, `BestRechargeApp`, `ChangeNumberDialog`)
- **Existing Strengths:** Multi-slot `SubscriptionManager` discovery, API 33+ `getPhoneNumber(subId)`, slot/MCC/MNC extraction, manual edit dialog (`ChangeNumberDialog`).
- **Defects Identified:**
  1. **Fabricated Default Number:** `BestRechargeApp.java` seeds a hardcoded fake number (`9847837607`) on first launch. Violates strict non-fabrication rules.
  2. **MNP Violation in Hardware Detection:** `SimDetectorManager.java` overwrites a hardware-detected `"VI"` operator using `TelecomNumberSeriesHelper` prefix lookup, breaking Mobile Number Portability (MNP) accuracy.
  3. **Slot Correlation Bug:** `SimDetectorManager` fetches `getPrimarySimProfile()` inside the multi-SIM loop rather than matching by `subscriptionId` or slot ID.
  4. **Profile Dual-SIM Display Bug:** `ProfileFragment.java` leaves hardcoded XML text on SIM 2 if only 1 SIM exists, and offers no switch/edit controls.

### Module B — Provider App Discovery (`TelecomRedirectionHelper`, `ProviderInspectionManager`)
- **Existing Strengths:** Manifest `<queries>` for Vi, Jio, Airtel, BSNL, Paytm, PhonePe, Google Pay, BHIM, Amazon Pay; installation checks & Play Store fallback.
- **Defects Identified:** Needs clearer separation between `"Installed"` vs `"Accessible / Inspected"` status and verified launch-failure error reporting.

### Module C — Guided Provider Inspection & OCR (`inspection/*`, `ocr/*`)
- **Existing Strengths:** Scoped `ProviderInspectionService`, `AccessibilityNodeExtractor` with password/OTP/UPI-PIN detection, `InspectionOverlayManager`, spatial card clustering in `ScreenContentParser`, multi-tab/scroll in `ViInspectionAdapter` & `JioInspectionAdapter`.
- **Defects Identified:**
  1. **Airtel & BSNL Adapters Incomplete:** `AirtelInspectionAdapter` and `BsnlInspectionAdapter` perform single-frame reads without multi-tab crawling, deep scrolling, overlay HUD updates, or checkout assistance.
  2. **Lifecycle Cleanup & SystemUI Flicker:** `AccessibilityEventProcessor` treats Android soft keyboards / SystemUI popups identically to sensitive auth screens and does not hide `InspectionOverlayManager` on cancel/failure/exit.
  3. **Hardcoded Offer Expiry in Parser:** `ScreenContentParser` hardcodes `expiryDate = "2026-11-30"`, causing parsed offers to be immediately treated as expired after Nov 30, 2026.
  4. **Dishonest Bitmap OCR & Stale ML Kit Labels:** `ScreenshotOcrManager.processScreenshot(bitmap)` ignores the bitmap and returns hardcoded `"Vi Recharge Offer Paytm Rs 125"` text. `ScreenshotImportActivity` and `fragment_profile.xml` still mention `"ML Kit"`.

### Module D, E, F, G — Plans, Offers, Compatibility Engine & User Preferences (`engine/*`, `BestRechargeApp`, `HomeViewModel`)
- **Existing Strengths:** Separated `DealCalculator`, `PlanFilterEngine`, `RecommendationEngine`, multi-select preference chips on Home.
- **Defects Identified:**
  1. **Expired Seeded Offers Bug:** `BestRechargeApp` seeds offers with `expiryDate = "2026-11-30"`, which fails `DealCalculator.isOfferExpired()` as of `2026-12-05`, dropping all promotional discounts/cashback to zero!
  2. **Floating-Point Money Math:** `DealCalculator` and `DealBreakdown` use raw `double` subtraction/division rather than decimal-safe `BigDecimal`.
  3. **Silent Filter Fallback:** `RecommendationEngine` silently falls back to an unrelated lowest-price plan when zero plans match, violating the requirement to display `"No plans match your selected preferences."`
  4. **Incomplete Filter Coverage:** `PlanFilterEngine` and Home UI lack `Price < ₹100`, `3 GB/day`, `Daily Data` vs strict `Validity Only`, `28+ Days`, and `56+ Days` filters.
  5. **Ignored Payment App Preferences:** `HomeViewModel` and `BestDealActivity` instantiate fresh `new UserPreferences()` instead of reading persisted `UserPreferenceEntity` toggles (`cb_paytm`, `sw_paytm_inactive`, `cb_bhim`, `cb_phonepe`, `cb_gpay`, RuPay card) from Room, and `DealCalculator` ignores `installedPaymentApps`.
  6. **Limited Calculation Breakdowns:** `RecommendationResult` lacks `bestEligibleDeal` and `bestCostPerDayDeal`; `DealCalculator` treats `COUPON_CODE` offers as un-evaluated categories instead of operator/coupon discounts.

### Module H, I, J — UI Screens & Theme Support (`ui/*`, `res/*`)
- **Defects Identified:**
  1. `CompareFragment` lacks search, validity/data/budget filters, sorting, and empty-match state; `BestDealActivity` has static alternative cards that only show Toasts.
  2. `OffersFragment` lacks search bar, provider/coupon/bank filters, guaranteed-vs-conditional filter, and sorting.
  3. `ProfileFragment` checkboxes/switches are not wired to persistence, lacks Accessibility status banner, default recharge prefs, and DB reset options.
  4. `BestRechargeApp` unconditionally re-inserts sample `SavingsRecordEntity` items on every startup, overwriting deleted/edited history; `SavingsFragment` does not prompt for actual received cashback amount.
  5. **Missing Dark Theme Colors:** `Theme.Material3.DayNight.NoActionBar` lacks `res/values-night/colors.xml`, breaking dark-mode contrast.

### Distribution & Documentation
- `README.md` still references removed ML Kit vision libraries.
- `android/app/build.gradle` `release` buildType lacks local signing fallback or ProGuard verification, and F-Droid release docs (`CHANGELOG.md`, `docs/FDROID_RELEASE.md`, `docs/KNOWN_LIMITATIONS.md`, `docs/TESTING.md`, `docs/IMPLEMENTATION_PLAN.md`) need completion/alignment.
