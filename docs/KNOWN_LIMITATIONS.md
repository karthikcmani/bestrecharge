# BestRecharge — Known Limitations & Scope Boundaries

1. **Bitmap Pixel OCR in Pure F-Droid Build**:
   - Proprietary ML Kit Text Recognition was removed to maintain 100% open-source F-Droid compatibility without bundling large native Tesseract binaries (~15–30 MB).
   - When importing an image via `ScreenshotImportActivity`, the app verifies bitmap dimensions and invites the user to paste copied text (`Paste Text`) or type key promotional lines directly below the image for real-time offline regex decoding. It never fabricates unseen text from bitmap pixels.
2. **Guided Accessibility Inspection External Dependencies**:
   - Automated inspection requires explicit user activation of **BestRecharge** in Android Accessibility Settings and an installed target provider app (`com.mventus.selfcare.activity`, `com.jio.myjio`, `com.myairtelapp`, or `in.co.bsnl`).
   - On the Nothing Phone (3a) test hardware, **Vi App** and **MyJio** are installed, while **Airtel Thanks** and **BSNL** are not installed; Airtel and BSNL adapter workflows were verified via snapshot/unit tests rather than live provider UI runs on this handset.
   - If a telecom app marks screens `FLAG_SECURE` or changes deep widget hierarchy/obfuscates webviews, automated accessibility traversal may extract partial text or pause on login/OTP/CAPTCHA screens, requiring user completion or manual text import.
3. **Android Carrier MSISDN Exposure & Lockscreen State**:
   - Android carriers do not always populate MSISDN on the SIM card. When OS APIs return empty or all-zero strings (`0000000000`), BestRecharge explicitly reports `"Mobile number unavailable from SIM information."` (`NOT AVAILABLE` source badge) and prompts manual entry.
   - During ADB hardware testing (`0025035AB000551`), the physical device keyguard/NotificationShade was active, so release APK install, telephony hardware detection (`Vi India`, MCC/MNC `40419`), deep-link intent resolution (`cmd package query-activities`), clean-install empty DB verification, cold start, and Logcat crash verification ran cleanly on hardware, while visual UI screen inspection ran on headless `Pixel_8` AVD (`uiautomator dump`).
4. **Checkout Redirection Deep Links**:
   - Third-party operator apps do not expose stable public deep-link APIs for every plan ID; where an app opens on its main recharge flow instead of jumping directly to the payment gateway, BestRecharge offers a **Direct Web Checkout** browser URL with the mobile number and amount query parameters pre-supplied, alongside clipboard promo instructions and Accessibility checkout assistance.
