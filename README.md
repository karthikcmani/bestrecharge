# BestRecharge

**Intelligent Mobile Recharge, Cashback & Offer Optimization Platform**

*Recharge smarter. Save more.*

---

## 1. Executive Summary

**BestRecharge** is a free, open-source, F-Droid compliant native Android application (plus optional Python FastAPI backend) built for Indian prepaid & postpaid telecom users (**Vodafone Idea / Vi**, **Reliance Jio**, **Bharti Airtel**, and **BSNL**).

Unlike payment wallets or generic recharge portals, BestRecharge is an independent decision-intelligence engine. It discovers available recharge plans, operator-exclusive discounts, coupons, UPI cashbacks, and bank/RuPay card offers, checks user eligibility & expiry, prevents incompatible offer stacking, calculates deterministic `BigDecimal` INR values, and explains which plan + payment method minimizes effective cost or maximizes validity/data.

---

## 2. Core Features

- **Genuine SIM & MNP Intelligence**: Multi-slot hardware SIM inspection (`SubscriptionManager`, Android 13+ MSISDN retrieval where exposed by carrier, MCC-MNC fallback) with strict non-fabrication and MNP-aware operator/circle confirmation (`ChangeNumberDialog`).
- **Guided Provider App Inspection (`AccessibilityService`)**: User-initiated, scoped inspection of official provider apps (**Vi**, **MyJio**, **Airtel Thanks**, **BSNL Selfcare**) via `BaseProviderInspectionWorkflow` supporting multi-tab crawling, vertical scrolling, Terms & Conditions capture, floating guidance HUD (`InspectionOverlayManager`), sensitive-screen auto-pause (OTP/PIN/Password/CAPTCHA), and checkout navigation assistance.
- **Offline Assisted Screenshot & Text Import**: View offer screenshots and paste or type raw terms for instant offline regex parsing (`ScreenshotOcrManager`) without any proprietary ML vision SDKs.
- **Deterministic Financial Calculation (`CurrencyMath`, `DealCalculator`)**: `BigDecimal` paise-accurate arithmetic, calendar-safe ISO expiry verification (`YYYY-MM-DD`), strict mutual-exclusion of competing payment offers, and clear separation between **Guaranteed Effective Cost** and **Potential Effective Cost**.
- **Strict Multi-Filter Recommendation Engine**: Filter by `Validity Only`, `Daily Data`, `Under ₹100/₹200/₹300/₹500`, `1+/1.5+/2+/3 GB/day`, `28+/56+/84+/365 Days`, `Unlimited Calls`, and `OTT Included`. When no plan satisfies all criteria, displays *"No plans match your selected preferences."*
- **Offer Explorer & Real Savings Tracker**: Full search, category/guarantee/eligibility filtering, Room-persisted user preferences (`Paytm`, `BHIM`, `PhonePe`, `Google Pay`, `Amazon Pay`, `RuPay Card`), and verified accounting separating pending cashback claims from received cashback.
- **Light & Dark Themes**: Native Material Design 3 `DayNight` theming (`res/values/colors.xml` & `res/values-night/colors.xml`).
- **100% F-Droid Compliant**: Zero Google Play Services, zero Firebase, zero analytics SDKs, zero proprietary OCR blobs.

---

## 3. Repository Structure

```text
bestrecharge/
├── android/                             # Native Android Java 17 Application (com.bestrecharge.app)
│   ├── app/src/main/java/com/bestrecharge/app/
│   │   ├── data/local/                  # Room Database (v2), DAOs, Entities
│   │   ├── data/repository/             # SimRepository, RechargeRepository, SavingsRepository, UserPreferenceRepository
│   │   ├── engine/                      # CurrencyMath (BigDecimal), DealCalculator, PlanFilterEngine, RecommendationEngine
│   │   ├── inspection/                  # Scoped AccessibilityService, BaseProviderInspectionWorkflow, Vi/Jio/Airtel/BSNL Adapters, Overlay HUD
│   │   ├── ocr/                         # F-Droid Offline Assisted Offer Parser
│   │   ├── telephony/                   # MNP-safe Dual-SIM Hardware Detector
│   │   ├── ui/                          # MVVM Fragments/Activities (Home, Compare, Offers, Savings, Profile, BestDeal, ProviderIntelligence)
│   │   └── utils/                       # DoT Series Helper & Telecom Redirection Helper
│   └── app/src/test/java/               # 39 JUnit Automated Tests
├── backend/                             # Optional Python FastAPI Reference Service
├── docs/                                # Complete Technical, Audit, Testing & F-Droid Documentation
├── CHANGELOG.md
├── LICENSE                              # Apache 2.0 License
└── README.md
```

---

## 4. Building & Running Automated Tests (Android)

```bash
cd android
./gradlew testDebugUnitTest      # Runs all 39 JVM unit/integration tests
./gradlew assembleDebug          # Builds debug APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease        # Builds release APK -> app/build/outputs/apk/release/app-release.apk
```

Requires Java 17–21 and Android SDK platform 35 (`compileSdk 35`, `minSdk 26`, `targetSdk 35`).
