# BestRecharge — Environment Audit

**Generated:** 2026-12-05
**Repository:** https://github.com/karthikcmani/bestrecharge
**Local Workspace:** `d:\BestRecharge`

---

## 1. Host & Build Toolchain

| Component | Observed Value | Status |
|---|---|---|
| Operating System | Windows (PowerShell host) | Verified |
| Java JDK | OpenJDK `21.0.13+9-LTS` (Temurin) | Verified |
| Android Gradle Plugin | `8.7.2` | Verified |
| Gradle Wrapper | `8.11.1` | Verified |
| Android SDK Path | `C:\Users\Asus\AppData\Local\Android\Sdk` | Verified |
| Installed SDK Platforms | `android-34`, `android-35`, `android-36`, `android-37.0` | Verified (`compileSdk 35`, `targetSdk 35`, `minSdk 26`) |
| Installed Build Tools | `34.0.0`, `35.0.0`, `35.0.1`, `36.0.0`, `37.0.0` | Verified |
| Android Debug Bridge (ADB) | `C:\Users\Asus\AppData\Local\Android\Sdk\platform-tools\adb.exe` | Verified |
| Local AVDs Available | `Pixel_8`, `flutter_emulator` | Verified |
| Disk Space (`D:` / `C:`) | ~4.84 GB free (`D:`) / ~21.8 GB free (`C:`) | Sufficient |
| Git Branch / Remote | `main` tracking `origin/main` (commit `8d12349`) | Clean working tree |

---

## 2. Physical Device & ADB Status

| Property | Observed State | Notes |
|---|---|---|
| Attached USB Device | `0025035AB000551` (Nothing Phone (3a), `model:A001T`) | Android 16 (SDK 36), `1080x2392` |
| ADB Authorization State | **`device` (Authorized)** | Authorized via USB debugging; release APK install (`6,624,158` bytes), `dumpsys`, `cmd package query-activities`, Logcat, and debug `run-as` Room DB inspection verified directly on handset |

> **Verification Notes:** All 60 unit/adversarial tests (`testDebugUnitTest`), `lintVitalRelease`, and `assembleRelease` pass locally. Hardware keyguard was active during automated ADB runs, so UI screen hierarchy verification additionally ran on `Pixel_8` AVD cleanly (`uiautomator dump`).

---

## 3. F-Droid & Dependency Compliance Check (`android/app/build.gradle`)

- **Proprietary Dependencies:** None (`play-services-*`, `firebase-*`, ML Kit removed).
- **Open-Source Dependencies:**
  - `com.googlecode.libphonenumber:libphonenumber:8.13.50` (Apache 2.0)
  - `androidx.appcompat:appcompat:1.7.0` (Apache 2.0)
  - `com.google.android.material:material:1.12.0` (Apache 2.0)
  - `androidx.constraintlayout:constraintlayout:2.2.0` (Apache 2.0)
  - `androidx.recyclerview:recyclerview:1.3.2` (Apache 2.0)
  - `androidx.cardview:cardview:1.0.0` (Apache 2.0)
  - `androidx.lifecycle:lifecycle-viewmodel:2.8.7` & `lifecycle-livedata:2.8.7` (Apache 2.0)
  - `androidx.navigation:navigation-fragment:2.8.4` & `navigation-ui:2.8.4` (Apache 2.0)
  - `androidx.room:room-runtime:2.6.1` & `room-compiler:2.6.1` (Apache 2.0)
  - `com.squareup.retrofit2:retrofit:2.11.0` & `converter-gson:2.11.0` (Apache 2.0)
  - `com.squareup.okhttp3:logging-interceptor:4.12.0` (Apache 2.0)
  - `androidx.work:work-runtime:2.9.1` (Apache 2.0)
- **Local Secrets Check:** `android/local.properties` contains only `sdk.dir` and is git-ignored.
