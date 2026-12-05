package com.bestrecharge.app.inspection;

import android.content.Intent;
import android.util.Log;

/**
 * ProviderInspectionService is the concrete Manifest-bound AccessibilityService
 * extending AccessibilityInspectionService so user Accessibility permissions remain intact.
 */
public class ProviderInspectionService extends AccessibilityInspectionService {

    private static final String TAG = "ProviderInspectionSvc";
    private static volatile ProviderInspectionService runningInstance;

    public static boolean isServiceRunning() {
        return runningInstance != null;
    }

    public static ProviderInspectionService getInstance() {
        return runningInstance;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        runningInstance = this;
        Log.i(TAG, "ProviderInspectionService connected.");
    }

    @Override
    public boolean onUnbind(Intent intent) {
        runningInstance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        runningInstance = null;
        super.onDestroy();
    }
}
