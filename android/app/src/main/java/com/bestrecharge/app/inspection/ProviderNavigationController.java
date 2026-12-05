package com.bestrecharge.app.inspection;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * ProviderNavigationController executes safe semantic node actions, bounded scrolling,
 * gesture fallbacks, and clean modal dismissal during active inspections.
 */
public class ProviderNavigationController {

    private static final String TAG = "ProviderNavCtrl";

    public static boolean clickNode(AccessibilityService service, AccessibilityNodeExtractor.ExtractedElement elem) {
        if (service == null || elem == null) return false;
        String label = elem.getEffectiveLabel();
        if (label.isEmpty()) return false;
        try {
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            if (root == null) return false;
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(label);
            if (nodes != null) {
                for (AccessibilityNodeInfo node : nodes) {
                    if (node.isClickable()) {
                        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    }
                    AccessibilityNodeInfo parent = node.getParent();
                    while (parent != null) {
                        if (parent.isClickable()) {
                            return parent.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                        }
                        parent = parent.getParent();
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "clickNode failed: " + e.getMessage());
        }
        return false;
    }

    public static boolean scrollForward(AccessibilityService service) {
        if (service == null) return false;
        try {
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            if (root != null) {
                List<AccessibilityNodeInfo> scrollables = new ArrayList<>();
                collectScrollables(root, scrollables, 0);
                for (AccessibilityNodeInfo node : scrollables) {
                    if (node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                        return true;
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                DisplayMetrics dm = service.getResources().getDisplayMetrics();
                float x = dm.widthPixels / 2f;
                Path path = new Path();
                path.moveTo(x, dm.heightPixels * 0.72f);
                path.lineTo(x, dm.heightPixels * 0.28f);
                GestureDescription.Builder builder = new GestureDescription.Builder();
                builder.addStroke(new GestureDescription.StrokeDescription(path, 50, 350));
                return service.dispatchGesture(builder.build(), null, null);
            }
        } catch (Exception e) {
            Log.w(TAG, "scrollForward failed: " + e.getMessage());
        }
        return false;
    }

    private static void collectScrollables(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> list, int depth) {
        if (node == null || depth > 20) return;
        if (node.isScrollable()) list.add(node);
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) collectScrollables(child, list, depth + 1);
        }
    }
}
