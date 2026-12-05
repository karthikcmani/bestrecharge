package com.bestrecharge.app.inspection;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

/**
 * AccessibilityInspectionService defines the scoped base AccessibilityService contract
 * strictly bound to authorized, user-initiated telecom inspection sessions (Part 5).
 */
public abstract class AccessibilityInspectionService extends AccessibilityService {

    private static final String TAG = "A11yInspectionSvc";

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        ProviderInspectionManager manager = ProviderInspectionManager.getInstance(getApplicationContext());
        manager.handleAccessibilityEvent(this, event);
    }

    @Override
    public void onInterrupt() {
        Log.w(TAG, "AccessibilityInspectionService interrupted.");
        InspectionOverlayManager.getInstance().hideOverlay();
        ProviderInspectionManager.getInstance(getApplicationContext())
                .stopCurrentInspection("Accessibility service interrupted by system");
    }

    @Override
    public boolean onUnbind(Intent intent) {
        InspectionOverlayManager.getInstance().hideOverlay();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        InspectionOverlayManager.getInstance().hideOverlay();
    }
}
