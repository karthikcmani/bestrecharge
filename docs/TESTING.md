# BestRecharge — Testing Strategy & Results

**Last Executed:** 2026-12-05
**Build Target:** `app-release.apk` (`versionCode 2`, `versionName 1.1.0`)

---

## 1. Automated Unit & Component Test Suite (`./gradlew testDebugUnitTest`)

Total: **39 Tests | 39 Passed | 0 Failed | 0 Skipped**

| Test Suite | Tests | Scope Verified | Result |
|---|---:|---|---|
| `DealCalculatorTest` | 7 | Vi+Paytm stacking (`349 - 15 - 125 = 209`), min-txn rejection (`< ₹179`), scratch-card separation, ranking order, uninstalled payment app exclusion, non-stackable RuPay isolation, `CurrencyMath` `BigDecimal` division & expiry (`2026-11-30` expired vs active) | **PASS** |
| `RecommendationEngineRegressionTest` | 17 | `Validity Only` ranking, `1 GB/d`, strict `2 GB/d` exclusion, max validity, hard budget caps (`< ₹100`, `< ₹200`, `< ₹300`, `< ₹500`), preference switching recalculation, conflicting offer mutual exclusion, conditional cashback separation, expired offer rejection, unknown eligibility exclusion, zero-validity divide-by-zero safety, DoT series allocation, multi-filter combinations, zero-match `topDeal == null`, full 4-operator filter verification (`3 GB/d`, `56+ days`, `OTT`, `Unlimited Calls`) | **PASS** |
| `ProviderInspectionEngineTest` | 13 | Home/Plans/Offers/Terms/Sensitive auth classification, plan & offer extraction, coupon code `VIRECH20` extraction, spatial Y-band multi-card separation, `OfferEntity` equality/deduplication, SIM detection states, all 4 provider adapters (`Vi`, `Jio`, `Airtel`, `BSNL`), MNP-safe carrier/MCC-MNC mapping (`Vi India`, `40419`), invalid zero-digit rejection | **PASS** |
| `ScreenshotOcrManagerTest` | 2 | Paytm UPI inactive-60d terms parsing (`₹125 cashback`, `₹179 min txn`), BHIM conditional cashback parsing (`UPTO_CASHBACK`, `₹99 min txn`) | **PASS** |

---

## 2. Physical Device Testing — Nothing Phone (3a) (`model:A001T`)

| Check | Outcome | Evidence |
|---|---|---|
| Device Model / OS | Verified | `A001T`, Android 16 (SDK 36), `1080x2392` |
| Installed Telecom & UPI Apps | Verified | `com.mventus.selfcare.activity` (Vi), `com.jio.myjio` (MyJio), `net.one97.paytm` (Paytm), `in.org.npci.upiapp` (BHIM), `com.google.android.apps.nbu.paisa.user` (GPay) |
| Release APK Install (`adb install -r`) | **Success** | `app-release.apk` (6,331,553 bytes) installed cleanly |
| Cold Launch (`MainActivity`) | **Success** | `Status: ok`, `LaunchState: COLD`, `TotalTime: 669ms`, PID running with zero `AndroidRuntime` fatal exceptions in Logcat |
| Telephony Hardware Metadata (`dumpsys isub`) | **Verified** | Slot 0 (`SIM 1`) active: carrier `Vi India`, MCC `404`, MNC `19` |
| Activity Export Security Check | **Verified** | Internal activities (`BestDealActivity`, `ProviderIntelligenceActivity`, `ScreenshotImportActivity`) properly enforce `exported="false"` |
