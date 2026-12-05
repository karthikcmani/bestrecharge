# BestRecharge — Implementation Plan & Module Status

| Module | Scope | Status | Verification |
|---|---|---|---|
| **Module A** | SIM & Mobile Number Intelligence (Dual-SIM, MNP-safe carrier/MCC-MNC precedence, no fabricated numbers, manual confirm/prepaid-postpaid) | **Implemented** | Unit tested + verified `dumpsys isub` (`Vi India`, MCC `40419`) on Nothing Phone (3a) |
| **Module B** | Provider App Discovery (`Vi`, `MyJio`, `Airtel Thanks`, `BSNL`, launch/Play Store guidance, status distinction) | **Implemented** | Package discovery verified via ADB on Nothing Phone (3a) |
| **Module C** | Guided Provider Inspection (`ProviderInspectionService`, `BaseProviderInspectionWorkflow`, 4 provider adapters, Overlay HUD, Terms/OTP/PIN guards, checkout automation, honest offline OCR text/clipboard fallback) | **Implemented (Adapters verified via snapshot/unit tests; UI traversal depends on target app accessibility trees)** | Unit tested with snapshot fixtures; Android service manifest & binding verified |
| **Module D** | Real Recharge Plan Intelligence (`< ₹100/200/300/500`, `1/1.5/2/3 GB/d`, `28/56/84/365d`, `Validity Only`, `Daily Data`, `OTT`, `Unlimited Calls`, Compare search + sort, strict empty state) | **Implemented** | 17 regression & filter tests passing (`RecommendationEngineRegressionTest`) |
| **Module E** | Payment Offer Intelligence (Paytm, BHIM, PhonePe, Amazon Pay, RuPay/Bank cards, Operator discounts, Coupons, Reward separation) | **Implemented** | Unit tested (`ScreenContentParser`, `DealCalculatorTest`) |
| **Module F** | Offer Compatibility Engine (`BigDecimal` via `CurrencyMath`, expiry via `LocalDate`, non-stackable enforcement, 7 distinct deal rankings) | **Implemented** | Unit tested (`DealCalculatorTest`) |
| **Module G** | Persistent User Preferences (`UserPreferenceRepository` <-> Room DB, payment apps, Paytm 60d inactive, RuPay card) | **Implemented** | Wired to Profile, HomeViewModel, OffersFragment & BestDealActivity |
| **Module H** | Offer Explorer (search, category/guarantee/eligibility filters, active filter, sort, terms bottom sheet) | **Implemented** | Compiled, live-wired to `UserPreferences` |
| **Module I** | Savings Tracker (instant discount vs pending vs received cashback confirmation dialog, empty state) | **Implemented** | Compiled, `BigDecimal` summary aggregation |
| **Module J** | Material 3 Light & Dark Theme UI (`values` + `values-night`) | **Implemented** | Cold start & resource verification on Nothing Phone (3a) |
| **F-Droid Release** | Dependency & permission audit, ProGuard rules, release APK build, documentation | **Implemented** | `assembleRelease` & `lintVitalRelease` clean |
