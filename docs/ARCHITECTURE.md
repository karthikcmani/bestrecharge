# BestRecharge — Architecture Overview

BestRecharge follows a local-first, offline-resilient **MVVM Clean Modular Architecture** written in **Java 17** for Android SDK 26–35 with zero proprietary Google Play Services dependencies.

---

## 1. Layer Breakdown

```text
+-----------------------------------------------------------------------+
|                       UI LAYER (MVVM / ViewBinding)                   |
|  MainActivity (Home, Compare, Offers, Savings, Profile Fragments)     |
|  BestDealActivity | ProviderIntelligenceActivity | ScreenshotImport   |
+-----------------------------------+-----------------------------------+
                                    | LiveData / ViewModels
+-----------------------------------v-----------------------------------+
|                     DOMAIN & INTELLIGENCE ENGINE                      |
|  RecommendationEngine | PlanFilterEngine | DealCalculator | CurrencyMath|
+-----------------------------------+-----------------------------------+
                                    |
+-----------------------------------v-----------------------------------+
|                   SYSTEM & DEVICE INTEGRATION LAYER                   |
|  • SimDetectorManager (SubscriptionManager + MNP-safe carrier/MCCMNC) |
|  • ProviderInspectionService (Scoped AccessibilityService + Overlay)   |
|    └─ Vi / Jio / Airtel / BSNL Adapters (BaseProviderInspectionWorkflow)
|  • ScreenContentParser (Spatial card clustering + regex extraction)   |
|  • ScreenshotOcrManager (Offline rule/clipboard/text parser)          |
|  • TelecomRedirectionHelper (App Links + direct web checkout)         |
+-----------------------------------+-----------------------------------+
                                    | Repositories
+-----------------------------------v-----------------------------------+
|                     DATA PERSISTENCE LAYER (Room v2)                  |
|  AppDatabase ("bestrecharge_local.db")                                |
|  DAOs: SimProfileDao | RechargePlanDao | OfferDao | Savings | Prefs   |
+-----------------------------------------------------------------------+
```

---

## 2. Key Architectural Guarantees

1. **Offline-First Source of Truth**: Every plan, offer rule, SIM profile, user preference, and savings record lives in SQLite via AndroidX Room (`AppDatabase`). Core optimization and comparison work with zero internet access.
2. **Deterministic Currency Precision**: Financial arithmetic runs through `CurrencyMath` backed by `BigDecimal` (`RoundingMode.HALF_UP`), separating guaranteed discounts/cashback from conditional scratch-cards and non-fiat reward points.
3. **Scoped Privacy-Preserving Inspection**: `ProviderInspectionService` filters events by `session.targetPackage`, ignores soft keyboards/SystemUI flicker, pauses automatically on password/OTP/UPI-PIN/CVV/CAPTCHA fields, and closes when cancelled or exited.
4. **Strict Filter Semantics**: `PlanFilterEngine` evaluates hard constraints across operator, budget ceiling, minimum validity, daily data allowance, calling, and OTT benefits; zero matches are explicitly reported in the UI rather than masked by unrelated fallback plans.

For relational table columns see [`DATABASE_SCHEMA.md`](DATABASE_SCHEMA.md) and for accessibility mechanics see [`ACCESSIBILITY_SERVICE.md`](ACCESSIBILITY_SERVICE.md).
