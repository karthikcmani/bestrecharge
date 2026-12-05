package com.bestrecharge.app.inspection;

import java.util.List;

/**
 * ProviderScreenClassifier identifies the semantic role of the active telecom screen
 * based on extracted text patterns, resource IDs, and actionable elements.
 */
public class ProviderScreenClassifier {

    public enum ScreenType {
        LOADING_SPLASH,
        HOME_DASHBOARD,
        RECHARGE_PLANS,
        OFFERS_SECTION,
        TERMS_AND_CONDITIONS,
        SENSITIVE_AUTH,
        POPUP_DIALOG,
        UNKNOWN
    }

    public static ScreenType classify(AccessibilityNodeExtractor.ScreenSnapshot snapshot) {
        if (snapshot == null) return ScreenType.UNKNOWN;

        if (snapshot.isSensitiveAuthScreen) {
            return ScreenType.SENSITIVE_AUTH;
        }

        List<String> texts = snapshot.getAllVisibleTexts();
        StringBuilder sb = new StringBuilder();
        for (String t : texts) {
            sb.append(t.toLowerCase()).append(" ");
        }
        String content = sb.toString();

        boolean hasPriceSignal = content.contains("₹") || content.contains("rs.") || content.contains("rs ");
        boolean hasPlanSignal = content.contains("gb/day") || content.contains("gb / day")
                || content.contains("days") || content.contains("validity");

        // 0. Loading / Splash screen detection (do not waste scroll budgets)
        if (texts.isEmpty()
                || ((content.contains("loading") || content.contains("please wait") || content.contains("fetching"))
                && !hasPriceSignal && !hasPlanSignal)) {
            return ScreenType.LOADING_SPLASH;
        }

        // 1. Check Terms & Conditions modal
        if (content.contains("terms & conditions") || content.contains("terms and conditions") ||
                (content.contains("offer valid") && content.contains("cashback")) ||
                content.contains("min transaction value")) {
            return ScreenType.TERMS_AND_CONDITIONS;
        }

        // 2. Popup overlay / permission / promo dialog
        if ((content.contains("not now") || content.contains("maybe later") || content.contains("skip"))
                && texts.size() <= 14 && !hasPlanSignal) {
            return ScreenType.POPUP_DIALOG;
        }

        // 3. Check Offers Section
        if (content.contains("view all offers") || content.contains("available offers") ||
                content.contains("payment offers") || content.contains("apply coupon") ||
                content.contains("partner offers") || content.contains("offer zone") ||
                (content.contains("cashback") && (content.contains("paytm") || content.contains("bhim")
                        || content.contains("phonepe") || content.contains("gpay") || content.contains("google pay")))) {
            return ScreenType.OFFERS_SECTION;
        }

        // 4. Check Recharge Plans List
        if (content.contains("hero unlimited") || content.contains("daily data") ||
                content.contains("validity:") || content.contains("truly unlimited") ||
                content.contains("recommended packs") || content.contains("popular plans") ||
                content.contains("annual plans") ||
                (hasPriceSignal && hasPlanSignal)) {
            return ScreenType.RECHARGE_PLANS;
        }

        // 5. Check Home / Dashboard (broader Vi / MyJio / Airtel / BSNL home triggers)
        if (content.contains("active pack") || content.contains("data left") ||
                content.contains("recharge for") || content.contains("my account") ||
                content.contains("switch account") || content.contains("pay bills") ||
                content.contains("recharge now") || content.contains("prepaid") ||
                content.contains("mobile recharge") || content.contains("view plans")) {
            return ScreenType.HOME_DASHBOARD;
        }

        return ScreenType.UNKNOWN;
    }
}
