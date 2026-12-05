package com.bestrecharge.app.inspection;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * ProviderNavigationController executes resilient semantic node actions (supporting both
 * getText() and getContentDescription()), Compose/WebView gesture tap fallbacks, input filling,
 * and largest-container vertical scrolling.
 */
public class ProviderNavigationController {

    private static final String TAG = "ProviderNavCtrl";

    public static boolean clickNode(AccessibilityService service, AccessibilityNodeExtractor.ExtractedElement elem) {
        return clickNode(service, null, elem);
    }

    public static boolean clickNode(
            AccessibilityService service,
            String targetPackage,
            AccessibilityNodeExtractor.ExtractedElement elem
    ) {
        if (service == null || elem == null) return false;
        String label = elem.getEffectiveLabel();
        if (label.isEmpty()) return tapElementBounds(service, elem);

        try {
            AccessibilityNodeInfo root = targetPackage != null
                    ? AccessibilityEventProcessor.findTargetRootWindow(service, targetPackage)
                    : service.getRootInActiveWindow();
            if (root != null) {
                try {
                    AccessibilityNodeInfo matched = findBestMatchingNode(root, label, elem.bounds);
                    if (matched != null && performClickableAction(matched)) {
                        return true;
                    }
                } finally {
                    try {
                        root.recycle();
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "clickNode failed: " + e.getMessage());
        }

        // Compose / WebView / custom view fallback via real Accessibility gesture tap
        return tapElementBounds(service, elem);
    }

    public static boolean fillPhoneNumberIfVisible(
            AccessibilityService service,
            String targetPackage,
            String mobileDigits
    ) {
        if (service == null || mobileDigits == null || mobileDigits.length() < 10) return false;
        try {
            AccessibilityNodeInfo root = targetPackage != null
                    ? AccessibilityEventProcessor.findTargetRootWindow(service, targetPackage)
                    : service.getRootInActiveWindow();
            if (root == null) return false;
            try {
                AccessibilityNodeInfo editNode = findPhoneEditableNode(root, 0);
                if (editNode != null) {
                    CharSequence existing = editNode.getText();
                    String existingDigits = existing != null ? existing.toString().replaceAll("[^0-9]", "") : "";
                    if (existingDigits.length() >= 10) {
                        return false; // Already populated
                    }
                    Bundle args = new Bundle();
                    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, mobileDigits);
                    return editNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
                }
            } finally {
                try {
                    root.recycle();
                } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            Log.w(TAG, "fillPhoneNumberIfVisible failed: " + e.getMessage());
        }
        return false;
    }

    public static boolean scrollForward(AccessibilityService service) {
        return scrollForward(service, null);
    }

    public static boolean scrollForward(AccessibilityService service, String targetPackage) {
        if (service == null) return false;
        try {
            AccessibilityNodeInfo root = targetPackage != null
                    ? AccessibilityEventProcessor.findTargetRootWindow(service, targetPackage)
                    : service.getRootInActiveWindow();
            if (root != null) {
                try {
                    List<AccessibilityNodeInfo> scrollables = new ArrayList<>();
                    collectScrollables(root, scrollables, 0);

                    // Pick the tallest scrollable container so we scroll vertical plan/offer lists
                    // rather than horizontal top filter bars.
                    AccessibilityNodeInfo bestScrollable = null;
                    int bestHeight = -1;
                    Rect rect = new Rect();
                    for (AccessibilityNodeInfo node : scrollables) {
                        node.getBoundsInScreen(rect);
                        int h = rect.height();
                        int w = rect.width();
                        if (h > bestHeight && h >= w * 0.45) {
                            bestHeight = h;
                            bestScrollable = node;
                        }
                    }
                    if (bestScrollable != null && bestScrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                        return true;
                    }
                    for (AccessibilityNodeInfo node : scrollables) {
                        if (node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                            return true;
                        }
                    }
                } finally {
                    try {
                        root.recycle();
                    } catch (Exception ignored) {}
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                DisplayMetrics dm = service.getResources().getDisplayMetrics();
                float x = dm.widthPixels / 2f;
                Path path = new Path();
                path.moveTo(x, dm.heightPixels * 0.74f);
                path.lineTo(x, dm.heightPixels * 0.28f);
                GestureDescription.Builder builder = new GestureDescription.Builder();
                builder.addStroke(new GestureDescription.StrokeDescription(path, 40, 360));
                return service.dispatchGesture(builder.build(), null, null);
            }
        } catch (Exception e) {
            Log.w(TAG, "scrollForward failed: " + e.getMessage());
        }
        return false;
    }

    private static boolean tapElementBounds(AccessibilityService service, AccessibilityNodeExtractor.ExtractedElement elem) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || elem.bounds == null || elem.bounds.isEmpty()) {
            return false;
        }
        float cx = elem.bounds.exactCenterX();
        float cy = elem.bounds.exactCenterY();
        if (cx <= 0 || cy <= 0) return false;
        try {
            Path path = new Path();
            path.moveTo(cx, cy);
            GestureDescription.Builder builder = new GestureDescription.Builder();
            builder.addStroke(new GestureDescription.StrokeDescription(path, 20, 60));
            return service.dispatchGesture(builder.build(), null, null);
        } catch (Exception e) {
            Log.w(TAG, "tapElementBounds failed: " + e.getMessage());
            return false;
        }
    }

    private static boolean performClickableAction(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo current = node;
        int hops = 0;
        while (current != null && hops < 6) {
            if (current.isClickable() && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true;
            }
            current = current.getParent();
            hops++;
        }
        return false;
    }

    private static AccessibilityNodeInfo findBestMatchingNode(
            AccessibilityNodeInfo node,
            String targetLabel,
            Rect targetBounds
    ) {
        return findNodeRecursive(node, targetLabel.trim().toLowerCase(), targetBounds, 0);
    }

    private static AccessibilityNodeInfo findNodeRecursive(
            AccessibilityNodeInfo node,
            String lowerLabel,
            Rect targetBounds,
            int depth
    ) {
        if (node == null || depth > 45) return null;

        String txt = node.getText() != null ? node.getText().toString().trim().toLowerCase() : "";
        String cd = node.getContentDescription() != null ? node.getContentDescription().toString().trim().toLowerCase() : "";

        boolean labelMatch = txt.equals(lowerLabel) || cd.equals(lowerLabel)
                || (!lowerLabel.isEmpty() && (txt.contains(lowerLabel) || cd.contains(lowerLabel)));

        if (labelMatch) {
            if (targetBounds == null || targetBounds.isEmpty()) {
                return node;
            }
            Rect b = new Rect();
            node.getBoundsInScreen(b);
            if (Rect.intersects(b, targetBounds)) {
                return node;
            }
        }

        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                AccessibilityNodeInfo found = findNodeRecursive(child, lowerLabel, targetBounds, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static AccessibilityNodeInfo findPhoneEditableNode(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 40) return null;
        if (node.isEditable()) {
            String hint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && node.getHintText() != null
                    ? node.getHintText().toString().toLowerCase() : "";
            String cd = node.getContentDescription() != null ? node.getContentDescription().toString().toLowerCase() : "";
            String res = node.getViewIdResourceName() != null ? node.getViewIdResourceName().toLowerCase() : "";
            if (hint.contains("mobile") || hint.contains("number") || hint.contains("phone")
                    || cd.contains("mobile") || cd.contains("number") || res.contains("mobile") || res.contains("phone")) {
                return node;
            }
        }
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo res = findPhoneEditableNode(node.getChild(i), depth + 1);
            if (res != null) return res;
        }
        return null;
    }

    private static void collectScrollables(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> list, int depth) {
        if (node == null || depth > 35) return;
        if (node.isScrollable()) list.add(node);
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) collectScrollables(child, list, depth + 1);
        }
    }
}
