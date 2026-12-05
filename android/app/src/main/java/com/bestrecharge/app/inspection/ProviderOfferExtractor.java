package com.bestrecharge.app.inspection;

import android.view.accessibility.AccessibilityNodeInfo;

/**
 * ProviderOfferExtractor reads accessible AccessibilityNodeInfo hierarchies into
 * structured ScreenSnapshot objects with sensitive-field detection.
 */
public class ProviderOfferExtractor {

    public static AccessibilityNodeExtractor.ScreenSnapshot captureSnapshot(AccessibilityNodeInfo root) {
        if (root == null) return new AccessibilityNodeExtractor.ScreenSnapshot();
        return AccessibilityNodeExtractor.extractSnapshot(root);
    }
}
