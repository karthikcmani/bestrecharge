package com.bestrecharge.app.inspection;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * BaseProviderInspectionWorkflow provides the shared multi-tab, deep-scroll accessibility
 * inspection engine, popup/CAPTCHA/network-error handling, sensitive screen protection,
 * overlay guidance HUD synchronization, and checkout automation used by all telecom adapters.
 */
public abstract class BaseProviderInspectionWorkflow implements ProviderNavigationWorkflow {

    private static final String TAG = "BaseInspectionWorkflow";
    private static final long ACTION_INTERVAL_MS = 600;

    protected final Set<String> visitedTabs = new HashSet<>();
    protected int scrollAttemptsInCurrentTab = 0;
    protected int totalInspectionSteps = 0;
    protected long lastActionTime = 0;

    protected abstract String getDisplayName();
    protected abstract List<String> getPlanTabs();
    protected abstract List<String> getOfferTabs();

    @Override
    public void reset() {
        visitedTabs.clear();
        scrollAttemptsInCurrentTab = 0;
        totalInspectionSteps = 0;
        lastActionTime = 0;
    }

    @Override
    public boolean onScreenChanged(
            AccessibilityService service,
            ProviderInspectionSession session,
            AccessibilityNodeExtractor.ScreenSnapshot snapshot
    ) {
        if (service == null || session == null || snapshot == null) return false;

        long now = System.currentTimeMillis();
        if (now - lastActionTime < ACTION_INTERVAL_MS) {
            return false;
        }
        lastActionTime = now;
        totalInspectionSteps++;

        String opCode = getProviderCode();
        String opName = getDisplayName();

        InspectionOverlayManager.getInstance().showOverlay(service, session.currentStage, opName);

        ProviderScreenClassifier.ScreenType screenType = ProviderScreenClassifier.classify(snapshot);
        Log.d(TAG, opCode + " screen: " + screenType + ", step: " + totalInspectionSteps);

        // 1. Privacy Guard: immediately pause on passwords, OTPs, PINs, or CVVs
        if (screenType == ProviderScreenClassifier.ScreenType.SENSITIVE_AUTH) {
            InspectionStateManager.getInstance().markSensitiveScreenPaused(session, snapshot.sensitiveReason);
            InspectionOverlayManager.getInstance().updateStage(
                    "Paused for privacy (" + snapshot.sensitiveReason + "). Complete manually.",
                    session.getCollectedPlansCount(),
                    session.getCollectedOffersCount()
            );
            return true;
        }

        // 2. Check for CAPTCHA / Login Blockers / Network Errors
        String combinedLower = String.join(" ", snapshot.getAllVisibleTexts()).toLowerCase();
        if (combinedLower.contains("captcha") || combinedLower.contains("verify you are human")) {
            InspectionStateManager.getInstance().markSensitiveScreenPaused(session, "CAPTCHA verification required");
            InspectionOverlayManager.getInstance().updateStage(
                    "Paused: Please solve verification check manually to continue.",
                    session.getCollectedPlansCount(),
                    session.getCollectedOffersCount()
            );
            return true;
        }
        if (combinedLower.contains("no internet") || combinedLower.contains("network error")
                || combinedLower.contains("connection failed")) {
            AccessibilityNodeExtractor.ExtractedElement retryBtn = snapshot.findElementContaining("retry");
            if (retryBtn == null) retryBtn = snapshot.findElementContaining("try again");
            if (retryBtn != null && totalInspectionSteps < 10) {
                clickNodeAt(service, retryBtn);
                return true;
            }
            InspectionStateManager.getInstance().updateStage(session,
                    ProviderInspectionSession.Status.NAVIGATING,
                    opName + " network issue detected — tap Retry in provider app.",
                    session.progressPercent);
            return true;
        }

        // 3. Checkout Automation Mode
        if (session.isCheckoutMode) {
            return handleCheckoutAutomation(service, session, snapshot, combinedLower);
        }

        // 4. Dismiss non-blocking promotional splash popups if blocking navigation
        AccessibilityNodeExtractor.ExtractedElement dismissBtn = findPopupDismissButton(snapshot);
        if (dismissBtn != null && screenType == ProviderScreenClassifier.ScreenType.POPUP_DIALOG) {
            clickNodeAt(service, dismissBtn);
            return true;
        }

        // 5. Extract all visible plans & offers on the current viewport
        List<RechargePlanEntity> plans = ScreenContentParser.extractPlans(snapshot, opCode);
        List<OfferEntity> offers = ScreenContentParser.extractOffers(snapshot, opCode);

        if (!plans.isEmpty() || !offers.isEmpty()) {
            OfferExtractionCoordinator.saveInspectedData(service, session, plans, offers, null);
        }

        InspectionOverlayManager.getInstance().updateStage(
                "Scanning " + opName + ": Page " + (scrollAttemptsInCurrentTab + 1) + "/5. Do not press Back.",
                session.getCollectedPlansCount(),
                session.getCollectedOffersCount()
        );

        // 6. Capture Terms & Conditions modal cleanly via Close/X button (NEVER invoke GLOBAL_ACTION_BACK)
        if (screenType == ProviderScreenClassifier.ScreenType.TERMS_AND_CONDITIONS || isTermsModalShowing(snapshot)) {
            String allText = String.join("\n", snapshot.getAllVisibleTexts());
            OfferExtractionCoordinator.saveInspectedData(service, session, null, null, allText);

            AccessibilityNodeExtractor.ExtractedElement closeBtn = findCloseOrXButton(snapshot);
            if (closeBtn != null) {
                clickNodeAt(service, closeBtn);
                return true;
            }
        }

        // 7. Enter Recharge or Offers section from Home Dashboard
        if (screenType == ProviderScreenClassifier.ScreenType.HOME_DASHBOARD) {
            AccessibilityNodeExtractor.ExtractedElement offersBanner = snapshot.findElementContaining("view all offers");
            if (offersBanner == null) offersBanner = snapshot.findElementContaining("offers");
            if (offersBanner != null && !visitedTabs.contains("home_offers")) {
                visitedTabs.add("home_offers");
                InspectionStateManager.getInstance().updateStage(session,
                        ProviderInspectionSession.Status.NAVIGATING,
                        "Opening " + opName + " offers...", 25);
                clickNodeAt(service, offersBanner);
                return true;
            }

            AccessibilityNodeExtractor.ExtractedElement rechargeBtn = snapshot.findElementContaining("recharge");
            if (rechargeBtn != null && !visitedTabs.contains("home_recharge")) {
                visitedTabs.add("home_recharge");
                InspectionStateManager.getInstance().updateStage(session,
                        ProviderInspectionSession.Status.NAVIGATING,
                        "Opening " + opName + " recharge plans...", 30);
                clickNodeAt(service, rechargeBtn);
                return true;
            }
        }

        // 8. Visit unvisited offers banner if present
        AccessibilityNodeExtractor.ExtractedElement viewAllOffers = snapshot.findElementContaining("view all offers");
        if (viewAllOffers != null && !visitedTabs.contains("view all offers")) {
            visitedTabs.add("view all offers");
            clickNodeAt(service, viewAllOffers);
            return true;
        }

        // 9. Vertical scroll through current tab
        if (scrollAttemptsInCurrentTab < 4) {
            scrollAttemptsInCurrentTab++;
            InspectionStateManager.getInstance().updateStage(session,
                    ProviderInspectionSession.Status.EXTRACTING,
                    "Scrolling " + opName + " list (" + scrollAttemptsInCurrentTab + "/4)...",
                    Math.min(90, 30 + totalInspectionSteps * 3));
            scrollForward(service);
            return true;
        }

        // 10. Switch to next unvisited horizontal category tab
        AccessibilityNodeExtractor.ExtractedElement nextTab = findNextUnvisitedTab(snapshot);
        if (nextTab != null) {
            String tabLabel = nextTab.getEffectiveLabel().toLowerCase();
            visitedTabs.add(tabLabel);
            scrollAttemptsInCurrentTab = 0;

            InspectionStateManager.getInstance().updateStage(session,
                    ProviderInspectionSession.Status.NAVIGATING,
                    "Switching to " + nextTab.getEffectiveLabel() + " tab...",
                    Math.min(90, 40 + totalInspectionSteps * 2));
            clickNodeAt(service, nextTab);
            return true;
        }

        // 11. Graceful completion after exhaustive crawl
        if (totalInspectionSteps >= 14 || (session.getCollectedPlansCount() >= 5 && session.getCollectedOffersCount() >= 3)) {
            finishInspection(service, session);
            return true;
        }

        if (totalInspectionSteps < 20) {
            scrollForward(service);
            return true;
        }

        finishInspection(service, session);
        return true;
    }

    protected boolean handleCheckoutAutomation(
            AccessibilityService service,
            ProviderInspectionSession session,
            AccessibilityNodeExtractor.ScreenSnapshot snapshot,
            String allScreenText
    ) {
        int targetAmt = (int) Math.round(session.targetAmount);

        boolean onCheckoutPage = allScreenText.contains("amount payable") ||
                allScreenText.contains("payable") ||
                allScreenText.contains("select payment") ||
                allScreenText.contains("proceed to pay") ||
                allScreenText.contains("view all offers");

        if (onCheckoutPage) {
            session.checkoutPageReached = true;
            String paymentMethod = session.recommendedPayment != null ? session.recommendedPayment : "UPI";
            InspectionOverlayManager.getInstance().updateStage(
                    "Checkout ready for ₹" + targetAmt + "! Complete via " + paymentMethod + ".",
                    session.getCollectedPlansCount(),
                    session.getCollectedOffersCount()
            );
            return true;
        }

        AccessibilityNodeExtractor.ExtractedElement planElem = snapshot.findElementContaining("₹" + targetAmt);
        if (planElem == null) {
            planElem = snapshot.findElementContaining(String.valueOf(targetAmt));
        }

        if (planElem != null) {
            InspectionOverlayManager.getInstance().updateStage(
                    "Selecting ₹" + targetAmt + " recharge plan...",
                    session.getCollectedPlansCount(),
                    session.getCollectedOffersCount()
            );
            clickNodeAt(service, planElem);
            return true;
        }

        if (totalInspectionSteps < 8) {
            scrollForward(service);
            return true;
        }

        InspectionOverlayManager.getInstance().updateStage(
                "Tap ₹" + targetAmt + " plan manually or use Done to view deal.",
                session.getCollectedPlansCount(),
                session.getCollectedOffersCount()
        );
        return false;
    }

    protected void finishInspection(AccessibilityService service, ProviderInspectionSession session) {
        InspectionStateManager.getInstance().markCompleted(session);
        String summary = "Found " + session.getCollectedPlansCount() + " plans & " +
                session.getCollectedOffersCount() + " verified offers/coupons.";
        InspectionOverlayManager.getInstance().showCelebration(summary, () -> bringBestRechargeToForeground(service));
    }

    protected boolean isTermsModalShowing(AccessibilityNodeExtractor.ScreenSnapshot snapshot) {
        for (AccessibilityNodeExtractor.ExtractedElement e : snapshot.elements) {
            String label = e.getEffectiveLabel().toLowerCase();
            if (label.contains("terms & conditions") || label.contains("terms and conditions")) {
                return true;
            }
        }
        return false;
    }

    protected AccessibilityNodeExtractor.ExtractedElement findCloseOrXButton(AccessibilityNodeExtractor.ScreenSnapshot snapshot) {
        for (AccessibilityNodeExtractor.ExtractedElement e : snapshot.elements) {
            String label = e.getEffectiveLabel().toLowerCase();
            if (label.equals("x") || label.equals("×") || label.equals("close") || label.equals("done")) {
                return e;
            }
        }
        return null;
    }

    protected AccessibilityNodeExtractor.ExtractedElement findPopupDismissButton(AccessibilityNodeExtractor.ScreenSnapshot snapshot) {
        for (AccessibilityNodeExtractor.ExtractedElement e : snapshot.elements) {
            String label = e.getEffectiveLabel().toLowerCase();
            if (label.equals("not now") || label.equals("skip") || label.equals("maybe later") || label.equals("dismiss")) {
                return e;
            }
        }
        return null;
    }

    protected AccessibilityNodeExtractor.ExtractedElement findNextUnvisitedTab(AccessibilityNodeExtractor.ScreenSnapshot snapshot) {
        List<String> allTargets = new ArrayList<>(getPlanTabs());
        allTargets.addAll(getOfferTabs());

        for (AccessibilityNodeExtractor.ExtractedElement e : snapshot.elements) {
            String text = e.getEffectiveLabel().toLowerCase().trim();
            for (String target : allTargets) {
                if (text.contains(target) && !visitedTabs.contains(text) && !visitedTabs.contains(target)) {
                    if (e.top > 0 && e.top < 1200) {
                        return e;
                    }
                }
            }
        }
        return null;
    }

    protected void clickNodeAt(AccessibilityService service, AccessibilityNodeExtractor.ExtractedElement elem) {
        if (service == null || elem == null) return;
        try {
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            if (root == null) return;
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(elem.getEffectiveLabel());
            if (nodes != null) {
                for (AccessibilityNodeInfo node : nodes) {
                    if (node.isClickable()) {
                        node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                        return;
                    }
                    AccessibilityNodeInfo parent = node.getParent();
                    while (parent != null) {
                        if (parent.isClickable()) {
                            parent.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                            return;
                        }
                        parent = parent.getParent();
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Click node failed: " + e.getMessage());
        }
    }

    protected void scrollForward(AccessibilityService service) {
        if (service == null) return;
        try {
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            if (root != null) {
                List<AccessibilityNodeInfo> scrollables = new ArrayList<>();
                collectScrollables(root, scrollables, 0);
                for (AccessibilityNodeInfo node : scrollables) {
                    if (node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                        return;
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
                service.dispatchGesture(builder.build(), null, null);
            }
        } catch (Exception ignored) {}
    }

    private void collectScrollables(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> list, int depth) {
        if (node == null || depth > 20) return;
        if (node.isScrollable()) list.add(node);
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) collectScrollables(child, list, depth + 1);
        }
    }

    protected void bringBestRechargeToForeground(AccessibilityService service) {
        try {
            Intent launchIntent = service.getPackageManager().getLaunchIntentForPackage(service.getPackageName());
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                service.startActivity(launchIntent);
            }
        } catch (Exception ignored) {}
    }
}
