package com.bestrecharge.app.inspection;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityEvent;

import com.bestrecharge.app.utils.ProviderAppLauncher;
import com.bestrecharge.app.utils.TelecomRedirectionHelper;

import java.util.HashMap;
import java.util.Map;

/**
 * ProviderInspectionManager coordinates ProviderSessionManager, ProviderAppLauncher,
 * AccessibilityEventProcessor, and provider adapters for guided inspections.
 */
public class ProviderInspectionManager {

    private static volatile ProviderInspectionManager INSTANCE;
    private final Context context;
    private AccessibilityEventProcessor currentProcessor;
    private ProviderNavigationWorkflow currentWorkflow;

    private final Map<String, ProviderNavigationWorkflow> workflowRegistry = new HashMap<>();

    public static ProviderInspectionManager getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (ProviderInspectionManager.class) {
                if (INSTANCE == null) {
                    INSTANCE = new ProviderInspectionManager(context.getApplicationContext());
                }
            }
        }
        return INSTANCE;
    }

    private ProviderInspectionManager(Context context) {
        this.context = context;
        workflowRegistry.put("VI", new ViInspectionAdapter());
        workflowRegistry.put("JIO", new JioInspectionAdapter());
        workflowRegistry.put("AIRTEL", new AirtelInspectionAdapter());
        workflowRegistry.put("BSNL", new BsnlInspectionAdapter());
    }

    public boolean isAccessibilityServiceEnabled() {
        if (ProviderInspectionService.isServiceRunning()) {
            return true;
        }
        String expectedId = context.getPackageName() + "/" + ProviderInspectionService.class.getName();
        String shortId = context.getPackageName() + "/." + ProviderInspectionService.class.getName()
                .replace(context.getPackageName() + ".", "");

        try {
            android.view.accessibility.AccessibilityManager am =
                    (android.view.accessibility.AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (am != null && am.isEnabled()) {
                java.util.List<android.accessibilityservice.AccessibilityServiceInfo> enabledList =
                        am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
                if (enabledList != null) {
                    for (android.accessibilityservice.AccessibilityServiceInfo info : enabledList) {
                        if (info != null && info.getId() != null) {
                            String id = info.getId();
                            if (id.equalsIgnoreCase(expectedId) || id.equalsIgnoreCase(shortId)) {
                                return true;
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    public Intent getAccessibilitySettingsIntent() {
        return new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
    }

    public boolean isProviderAppInstalled(String providerCode) {
        return ProviderAppLauncher.discoverProviderApp(context, providerCode).isInstalled;
    }

    public ProviderInspectionSession getCurrentSession() {
        return ProviderSessionManager.getInstance().getActiveSession();
    }

    public synchronized ProviderInspectionSession startInspection(String providerCode) {
        String op = providerCode != null ? providerCode.toUpperCase() : "VI";
        ProviderAppLauncher.AppDiscoveryInfo appInfo = ProviderAppLauncher.discoverProviderApp(context, op);

        if (!appInfo.isInstalled || !appInfo.canLaunch) {
            ProviderInspectionSession failedSession = ProviderSessionManager.getInstance().createSession(op, appInfo.packageName);
            InspectionStateManager.getInstance().markFailed(failedSession, appInfo.statusMessage);
            return failedSession;
        }

        if (!isAccessibilityServiceEnabled()) {
            ProviderInspectionSession failedSession = ProviderSessionManager.getInstance().createSession(op, appInfo.packageName);
            InspectionStateManager.getInstance().markFailed(failedSession, "Accessibility service is not enabled.");
            return failedSession;
        }

        ProviderInspectionSession session = ProviderSessionManager.getInstance().createSession(op, appInfo.packageName);
        currentWorkflow = workflowRegistry.get(op);
        if (currentWorkflow != null) {
            currentWorkflow.reset();
            currentProcessor = new AccessibilityEventProcessor(currentWorkflow);
        }

        InspectionStateManager.getInstance().updateStage(
                session,
                ProviderInspectionSession.Status.CONNECTING,
                "Launching " + ProviderAppLauncher.getDisplayName(op) + "...",
                10
        );

        boolean launched = false;
        android.content.Intent deepLink = ProviderAppLauncher.buildVerifiedDeepLinkIntent(op, "", 0, appInfo.packageName);
        if (deepLink != null && !context.getPackageManager()
                .queryIntentActivities(deepLink, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY).isEmpty()) {
            try {
                context.startActivity(deepLink);
                launched = true;
            } catch (Exception ignored) {}
        }
        if (!launched) {
            launched = ProviderAppLauncher.launchAppMain(context, op);
        }
        if (!launched) {
            InspectionStateManager.getInstance().markFailed(session, "Failed launching " + appInfo.packageName);
        }
        return session;
    }

    public synchronized boolean resumeInspection() {
        ProviderInspectionSession session = ProviderSessionManager.getInstance().getActiveSession();
        if (session == null || !session.isActive()) return false;
        ProviderSessionManager.getInstance().resumeSession("Returning to " + session.providerCode + " inspection...");
        return ProviderAppLauncher.launchAppMain(context, session.providerCode);
    }

    public synchronized ProviderInspectionSession startCheckoutAutomation(
            String providerCode,
            String mobileNumber,
            double amount,
            String recommendedPayment,
            String couponCode
    ) {
        String op = providerCode != null ? providerCode.toUpperCase() : "VI";
        String targetPkg = ProviderAppLauncher.getPrimaryPackage(op);

        ProviderInspectionSession session = ProviderSessionManager.getInstance().createSession(op, targetPkg);
        session.isCheckoutMode = true;
        session.targetMobile = mobileNumber;
        session.targetAmount = amount;
        session.recommendedPayment = recommendedPayment;
        session.couponCode = couponCode;

        currentWorkflow = workflowRegistry.get(op);
        if (currentWorkflow != null) {
            currentWorkflow.reset();
            currentProcessor = new AccessibilityEventProcessor(currentWorkflow);
        }

        InspectionStateManager.getInstance().updateStage(
                session,
                ProviderInspectionSession.Status.CONNECTING,
                "Opening " + ProviderAppLauncher.getDisplayName(op) + " checkout for ₹" + (int) amount + "...",
                10
        );

        TelecomRedirectionHelper.redirectToRechargeCheckout(
                context, op, mobileNumber, amount,
                "Recharge ₹" + (int) amount + (recommendedPayment != null ? " via " + recommendedPayment : "")
        );
        return session;
    }

    public synchronized void stopCurrentInspection(String reason) {
        InspectionOverlayManager.getInstance().hideOverlay();
        ProviderSessionManager.getInstance().cancelSession();
        currentProcessor = null;
    }

    public void handleAccessibilityEvent(AccessibilityService service, AccessibilityEvent event) {
        ProviderInspectionSession session = ProviderSessionManager.getInstance().getActiveSession();
        if (session != null && session.isActive() && currentProcessor != null) {
            currentProcessor.processEvent(service, event, session);
        }
    }
}
