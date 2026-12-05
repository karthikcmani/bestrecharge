# BestRecharge — F-Droid Release & Audit Documentation

**Application ID:** `com.bestrecharge.app`
**Version:** `1.1.0` (`versionCode: 2`)
**License:** Apache License 2.0 (`LICENSE`)
**Target SDK / Min SDK:** `35` / `26`

---

## 1. Open-Source Dependency & Proprietary Binary Audit

- **Google Play Services:** **None** (0 Play Services artifacts in `android/app/build.gradle`)
- **Firebase / Crashlytics / Ads / Trackers:** **None**
- **Proprietary ML Kit / Vision SDKs:** **Removed**
- **All Gradle Libraries (Apache 2.0):**
  - `androidx.appcompat:appcompat:1.7.0`
  - `com.google.android.material:material:1.12.0`
  - `androidx.constraintlayout:constraintlayout:2.2.0`
  - `androidx.recyclerview:recyclerview:1.3.2`
  - `androidx.cardview:cardview:1.0.0`
  - `androidx.lifecycle:lifecycle-viewmodel:2.8.7` & `lifecycle-livedata:2.8.7`
  - `androidx.navigation:navigation-fragment:2.8.4` & `navigation-ui:2.8.4`
  - `androidx.room:room-runtime:2.6.1` & `room-compiler:2.6.1`
  - `com.squareup.retrofit2:retrofit:2.11.0` & `converter-gson:2.11.0`
  - `com.squareup.okhttp3:logging-interceptor:4.12.0`
  - `androidx.work:work-runtime:2.9.1`

---

## 2. Manifest Permission Audit (`AndroidManifest.xml`)

| Permission | Justification |
|---|---|
| `READ_PHONE_STATE`, `READ_PHONE_NUMBERS` | Optional runtime permission requested on "Detect SIM" to read device SIM carrier/slot/number without fabricating missing values. |
| `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` (<= SDK 32) | User-selected screenshot preview in `ScreenshotImportActivity`. |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Launching web fallback checkout URLs and optional local/self-hosted API sync; core app runs offline. |
| `BIND_ACCESSIBILITY_SERVICE` | Scoped strictly to supported telecom operator apps during user-initiated offer inspection (`ProviderInspectionService`). |

---

## 3. Signing & Build Reproducibility Notes

- **Debug vs Release APK:**
  - `android/app/build/outputs/apk/release/app-release.apk` builds cleanly via `./gradlew assembleRelease` with `lintVitalRelease` passing.
  - Because production Play/GitHub release keystore secrets are not stored in this public repository, `release` uses Android's local debug signing fallback in `build.gradle` solely so generated local APKs are immediately installable on physical test hardware via ADB; F-Droid build servers re-sign cleanly using F-Droid's reproducible signing pipeline, and maintainers building a direct distribution binary outside F-Droid should configure an external `RELEASE_STORE_FILE` outside version control.
- **F-Droid Status:** Prepared & audited (`docs/FDROID_COMPATIBILITY.md` + `docs/FDROID_RELEASE.md`). Ready for F-Droid metadata recipe submission; not yet submitted to or merged in `fdroiddata`.
