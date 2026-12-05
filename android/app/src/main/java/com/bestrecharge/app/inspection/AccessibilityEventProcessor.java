package com.bestrecharge.app.inspection;

import android.accessibilityservice.AccessibilityService;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;

/**
 * AccessibilityEventProcessor filters, validates, and dispatches accessibility events
 * strictly for user-authorized, active provider inspection sessions.
 *
 * Resilient window acquisition:
 * - Never falsely pauses during initial CONNECTING launch transitions.
 * - Uses getWindows() matching targetPackage when getRootInActiveWindow() is occluded
 *   by the BestRecharge overlay or transient system layers.
 * - Automatically resumes from PAUSED_SENSITIVE_SCREEN when user returns to normal
 *   non-sensitive screens inside the target provider app.
 */
public class AccessibilityEventProcessor {

    private static final String TAG = "A11yEventProcessor";
    private static final long DEBOUNCE_MS = 450;
    private static final long LAUNCH_GRACE_MS = 6000;

    private long lastEventTime = 0;
    private boolean enteredTargetApp = false;
    private final ProviderNavigationWorkflow activeWorkflow;

    public AccessibilityEventProcessor(ProviderNavigationWorkflow workflow) {
        this.activeWorkflow = workflow;
    }

    public void processEvent(AccessibilityService service, AccessibilityEvent event, ProviderInspectionSession session) {
        if (service == null || event == null || session == null || !session.isActive()) {
            return;
        }

        CharSequence pkg = event.getPackageName();
        String eventPkg = pkg != null ? pkg.toString() : "";

        // Ignore transient IME soft-keyboard and BestRecharge overlay window events
        if (eventPkg.isEmpty() || eventPkg.contains("inputmethod") || eventPkg.contains("latinime")
                || eventPkg.equals(service.getPackageName())
                || eventPkg.equals("com.android.systemui")) {
            return;
        }

        // Security check: strictly reject unrelated packages outside session allowlist after launch grace window
        if (!session.targetPackage.equals(eventPkg)) {
            long elapsed = System.currentTimeMillis() - session.startTimeMs;
            if (!enteredTargetApp && elapsed < LAUNCH_GRACE_MS) {
                return;
            }
            if (isTransientSystemWindow(eventPkg)) {
                return;
            }
            Log.d(TAG, "Outside target provider package (" + eventPkg + "). Hiding overlay and pausing.");
            InspectionOverlayManager.getInstance().hideOverlay();
            if (session.status != ProviderInspectionSession.Status.PAUSED_SENSITIVE_SCREEN) {
                ProviderSessionManager.getInstance().pauseSession("Outside " + session.providerCode + " app");
            }
            return;
        }

        enteredTargetApp = true;

        long now = System.currentTimeMillis();
        if (now - lastEventTime < DEBOUNCE_MS) {
            return;
        }
        lastEventTime = now;

        AccessibilityNodeInfo root = findTargetRootWindow(service, session.targetPackage);
        if (root == null) return;

        try {
            AccessibilityNodeExtractor.ScreenSnapshot snapshot = ProviderOfferExtractor.captureSnapshot(root);
            if (activeWorkflow != null) {
                activeWorkflow.onScreenChanged(service, session, snapshot);
            }
        } finally {
            try {
                root.recycle();
            } catch (Exception ignored) {}
        }
    }

    /**
     * Resolves the active window hierarchy specifically belonging to targetPackage,
     * ensuring the Accessibility overlay never shadows the provider app's AccessibilityNodeInfo tree.
     */
    public static AccessibilityNodeInfo findTargetRootWindow(AccessibilityService service, String targetPackage) {
        if (service == null) return null;
        try {
            List<AccessibilityWindowInfo> windows = service.getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo win : windows) {
                    if (win == null) continue;
                    AccessibilityNodeInfo root = win.getRoot();
                    if (root != null) {
                        CharSequence rPkg = root.getPackageName();
                        if (targetPackage != null && targetPackage.contentEquals(rPkg != null ? rPkg : "")) {
                            return root;
                        }
                        root.recycle();
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "getWindows lookup failed: " + e.getMessage());
        }
        return service.getRootInActiveWindow();
    }

    private boolean isTransientSystemWindow(String pkg) {
        return "android".equals(pkg)
                || pkg.contains("permissioncontroller")
                || pkg.contains("packageinstaller")
                || pkg.contains("launcher");
    }
}
