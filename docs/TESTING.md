# BestRecharge — Testing Strategy & Results

**Last Executed:** 2026-12-05
**Build Target:** `app-release.apk` (`versionCode 2`, `versionName 1.1.0`)

---

## 1. Automated Unit & Component Test Suite (`./gradlew testDebugUnitTest`)

Total: **63 Tests | 63 Passed | 0 Failed | 0 Skipped**

| Test Suite | Tests | Scope Verified | Result |
|---|---:|---|---|
| `DealCalculatorTest` | 7 | Vi+Paytm stacking (`349 - 15 - 125 = 209`), min-txn rejection (`< ₹179`), scratch-card separation, ranking order, uninstalled payment app exclusion, non-stackable RuPay isolation, `CurrencyMath` `BigDecimal` division & expiry (`2026-11-30` expired vs active) | **PASS** |
| `RecommendationEngineRegressionTest` | 17 | `Validity Only` ranking, `1 GB/d`, strict `2 GB/d` exclusion, max validity, hard budget caps (`< ₹100`, `< ₹200`, `< ₹300`, `< ₹500`), preference switching recalculation, conflicting offer mutual exclusion, conditional cashback separation, expired offer rejection, unknown eligibility exclusion, zero-validity divide-by-zero safety, DoT series allocation, multi-filter combinations, zero-match `topDeal == null`, full 4-operator filter verification using isolated test fixtures | **PASS** |
| `ProviderInspectionEngineTest` | 13 | Home/Plans/Offers/Terms/Sensitive auth classification, plan & offer extraction, coupon code `VIRECH20` extraction, spatial Y-band multi-card separation, `OfferEntity` equality/deduplication, SIM detection states, all 4 provider adapters (`Vi`, `Jio`, `Airtel`, `BSNL`), MNP-safe carrier/MCC-MNC mapping (`Vi India`, `40419`), invalid zero-digit rejection | **PASS** |
| `AdversarialInspectionAndDataTest` | 10 | Non-fabrication when `"credited"` appears in card text (never emits CRED ₹20), zero-benefit card rejection, valid Paytm cashback/min-txn parsing with `EXTRACTED BUT UNVERIFIED` status, wallet-balance skip without bleed, split `"₹"` + `"349"` currency node coalescing, multi-offer + percentage-cap parsing, splash/home classification, expired offer/invalid plan validation, `ProviderSessionManager` pause/resume/retry/cancel lifecycle, zero-offer MRP math | **PASS** |
| `SimAndPhoneNumberTest` | 7 | `PhoneNumberValidator` (`libphonenumber`) India (`+91`) & international (`US +1`, `GB +44`, `AE +971`) parsing, fake zero/malformed rejection, MNP hardware precedence (`Vi India`, `40419`, `JIO 405854`), SIM state mappings, unavailable number `NOT AVAILABLE` source check, `PERMISSION_DENIED` callback safety | **PASS** |
| `ProviderAndUpiRedirectionTest` | 7 | Mocked `PackageManager` discovery for installed/missing/disabled provider apps (`Vi`, `MyJio`, `Airtel`), official carrier web URL routing, UPI package mapping (`Google Pay`, `PhonePe`, `Paytm`, `BHIM`, `Amazon Pay`, `CRED`, `MobiKwik`) rejecting `"HDFC Credit Card"`, `upi://` VPA validation rejecting `merchant@example`, missing/empty UPI handler checks | **PASS** |
| `ScreenshotOcrManagerTest` | 2 | Paytm UPI inactive-60d terms parsing (`₹125 cashback`, `₹179 min txn`), BHIM conditional cashback parsing (`UPTO_CASHBACK`, `₹99 min txn`) | **PASS** |

---

## 2. Physical Device Testing — Nothing Phone (3a) (`model:A001T`, serial `0025035AB000551`)

| Check | Outcome | Evidence |
|---|---|---|
| Device Model / OS | Verified | `A001T`, Android 16 (SDK 36), `1080x2392` |
| Installed Telecom & UPI Apps | Verified | `com.mventus.selfcare.activity` (Vi v10.35.0), `com.jio.myjio` (MyJio v8.0.49), `net.one97.paytm` (Paytm), `in.org.npci.upiapp` (BHIM), `com.google.android.apps.nbu.paisa.user` (Google Pay); Airtel & BSNL not installed |
| Deep Link Intent Resolution (`cmd package query-activities`) | Verified | `myvi://myvi.in/prepaid/recharge` resolves to Vi; `jio://com.jio.myjio/dl/recharge` resolves to MyJio; `upi://pay` resolves to Google Pay, BHIM, and Paytm |
| Clean Install Room DB (`run-as` Debug Build Inspection) | Verified | `sim_profiles=1` (`carrierName='Vi India'`, `mccMnc='40419'`, `simSlot='SIM 1'`, `sourceIndicator='AUTO-DETECTED'`); `recharge_plans=0`, `offers=0`, `savings_records=0` (zero fake seed data) |
| Release APK Install (`adb install -r -d`) | **Success** | `app-release.apk` (`6,630,938` bytes, `versionCode=2`, `versionName=1.1.0`) installed cleanly |
| Cold Launch (`MainActivity` Release Build) | **Success** | `Status: ok`, `LaunchState: COLD`, `TotalTime: 1256ms`; Logcat shows `SimDetectorManager: Detected SIM 1 [subId=2, carrier=Vi India, simOp=VI (40419), net=Vi India (40419), state=READY, numberPresent=true, source=AUTO-DETECTED]` and zero `AndroidRuntime` fatal exceptions |
| Activity Export Security Check | **Verified** | Internal activities (`BestDealActivity`, `ProviderIntelligenceActivity`, `ScreenshotImportActivity`) properly enforce `exported="false"` (ADB direct shell start returns `SecurityException`) |

---

## 3. Emulator End-to-End Verification (`Pixel_8` AVD, Headless)

- Executed automated UI verification across all core user journeys:
  1. Empty-catalog Home state (`Mobile number unavailable from SIM information.`, `T-Mobile • 310260`, `NOT AVAILABLE` source badge, `"No inspected or added plans available yet."`).
  2. `ChangeNumberDialog` manual entry (`+91 9847012345`, Vi India, `Kerala`, `USER VERIFIED`).
  3. `ProviderIntelligenceActivity` onboarding & Android 13+ Restricted Settings tip.
  4. Compare tab manual **Add Plan** (`₹99` 15d Validity Only + `₹349` 28d 1.5GB/day Unlimited).
  5. `BestDealActivity` deal calculation, `USER PROVIDED • User Manual Entry` badge, and **Open Payment / UPI App** button.
  6. Home Best Overall recommendation (`₹99` at `₹6.60/d`) dynamically switching to `₹349` under the `Daily Data` filter, followed by Profile **Clear All Stored Data** resetting the UI back to empty state with zero `AndroidRuntime:E` crashes. Emulator shut down cleanly afterward.
