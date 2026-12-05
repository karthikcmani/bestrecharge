package com.bestrecharge.app.inspection;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.util.Log;

import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * BaseProviderInspectionWorkflow coordinates exhaustive multi-tab, deep-scroll inspection,
 * splash/popup/CAPTCHA/network-error handling, auto-resume across sensitive auth screens,
 * and checkout assistance across all supported provider adapters.
 */
public abstract class BaseProviderInspectionWorkflow implements ProviderNavigationWorkflow {

    private static final String TAG = "BaseInspectionWorkflow";
    private static final long ACTION_INTERVAL_MS = 650;
    private static final int MAX_SCROLLS_PER_TAB = 8;
    private static final int MAX_TOTAL_STEPS = 55;
    private static final int MAX_LOADING_WAITS = 10;

    protected final Set<String> visitedTabs = new HashSet<>();
    protected int scrollAttemptsInCurrentTab = 0;
    protected int totalInspectionSteps = 0;
    protected int loadingWaitSteps = 0;
    protected int unchangedScrollStreak = 0;
    protected String lastScreenSignature = "";
    protected long lastActionTime = 0;

    protected abstract String getDisplayName();
    protected abstract List<String> getPlanTabs();
    protected abstract List<String> getOfferTabs();

    @Override
    public void reset() {
        visitedTabs.clear();
        scrollAttemptsInCurrentTab = 0;
        totalInspectionSteps = 0;
        loadingWaitSteps = 0;
        unchangedScrollStreak = 0;
        lastScreenSignature = "";
        lastActionTime = 0;
    }

    @Override
    public boolean onScreenChanged(
            AccessibilityService service,
            ProviderInspectionSession session,
            AccessibilityNodeExtractor.ScreenSnapshot snapshot
    ) {
        if (service == null || session == null || snapshot == null) return false;

        if (ProviderSessionManager.getInstance().isTimedOut()) {
            ProviderSessionManager.getInstance().failSession("Inspection timed out while waiting for provider UI.");
            InspectionOverlayManager.getInstance().hideOverlay();
            return true;
        }

        long now = System.currentTimeMillis();
        if (now - lastActionTime < ACTION_INTERVAL_MS) {
            return false;
        }
        lastActionTime = now;
        ProviderSessionManager.getInstance().recordActivity();

        String opCode = getProviderCode();
        String opName = getDisplayName();
        String targetPkg = getTargetPackage();

        InspectionOverlayManager.getInstance().showOverlay(service, session.currentStage, opName);

        ProviderScreenClassifier.ScreenType screenType = ProviderScreenClassifier.classify(snapshot);
        String combinedLower = String.join(" ", snapshot.getAllVisibleTexts()).toLowerCase();

        // 1. Privacy Guard: immediately pause on passwords, OTPs, PINs, or CVVs
        if (screenType == ProviderScreenClassifier.ScreenType.SENSITIVE_AUTH) {
            ProviderSessionManager.getInstance().pauseSession(snapshot.sensitiveReason);
            InspectionOverlayManager.getInstance().updateStage(
                    "Paused for privacy (" + snapshot.sensitiveReason + "). Complete manually.",
                    session.getCollectedPlansCount(),
                    session.getCollectedOffersCount()
            );
            return true;
        }

        // 2. Check for CAPTCHA / Network Errors
        if (combinedLower.contains("captcha") || combinedLower.contains("verify you are human")) {
            ProviderSessionManager.getInstance().pauseSession("CAPTCHA verification required");
            InspectionOverlayManager.getInstance().updateStage(
                    "Paused: Solve verification check manually to continue.",
                    session.getCollectedPlansCount(),
                    session.getCollectedOffersCount()
            );
            return true;
        }

        // Auto-resume cleanly once user finishes OTP/login/CAPTCHA and enters normal provider screens
        if (session.status == ProviderInspectionSession.Status.PAUSED_SENSITIVE_SCREEN) {
            ProviderSessionManager.getInstance().resumeSession("Resuming " + opName + " inspection...");
        }

        if (combinedLower.contains("no internet") || combinedLower.contains("network error")
                || combinedLower.contains("connection failed")) {
            AccessibilityNodeExtractor.ExtractedElement retryBtn = snapshot.findElementContaining("retry");
            if (retryBtn == null) retryBtn = snapshot.findElementContaining("try again");
            if (retryBtn != null && ProviderSessionManager.getInstance().canRetry()) {
                ProviderSessionManager.getInstance().incrementRetry();
                ProviderNavigationController.clickNode(service, targetPkg, retryBtn);
                return true;
            }
            InspectionStateManager.getInstance().updateStage(session,
                    ProviderInspectionSession.Status.NAVIGATING,
                    opName + " network issue — retry inside provider app.",
                    session.progressPercent);
            return true;
        }

        // 3. Checkout Automation Mode
        if (session.isCheckoutMode) {
            return handleCheckoutAutomation(service, session, snapshot, combinedLower);
        }

        // 4. Wait patiently during splash / initial loading without burning scroll budget
        if (screenType == ProviderScreenClassifier.ScreenType.LOADING_SPLASH && loadingWaitSteps < MAX_LOADING_WAITS) {
            loadingWaitSteps++;
            InspectionStateManager.getInstance().updateStage(session,
                    ProviderInspectionSession.Status.CONNECTING,
                    "Waiting for " + opName + " screen to finish loading...",
                    Math.min(20, 10 + loadingWaitSteps));
            InspectionOverlayManager.getInstance().updateStage(
                    "Loading " + opName + "... Do not press Back.",
                    session.getCollectedPlansCount(),
                    session.getCollectedOffersCount()
            );
            return false;
        }

        totalInspectionSteps++;

        // 5. Dismiss blocking splash popups / update nags
        AccessibilityNodeExtractor.ExtractedElement dismissBtn = findPopupDismissButton(snapshot);
        if (dismissBtn != null && (screenType == ProviderScreenClassifier.ScreenType.POPUP_DIALOG
                || screenType == ProviderScreenClassifier.ScreenType.UNKNOWN)) {
            ProviderNavigationController.clickNode(service, targetPkg, dismissBtn);
            return true;
        }

        // 6. Extract & Validate Plans/Offers cleanly (zero fabrication)
        int beforePlans = session.getCollectedPlansCount();
        int beforeOffers = session.getCollectedOffersCount();

        List<RechargePlanEntity> plans = ProviderOfferParser.extractPlans(snapshot, opCode);
        List<OfferEntity> offers = ProviderOfferParser.extractOffers(snapshot, opCode);

        if (!plans.isEmpty() || !offers.isEmpty()) {
            ProviderInspectionRepository.saveValidatedInspectionData(service, session, plans, offers, null);
        }

        int afterPlans = session.getCollectedPlansCount();
        int afterOffers = session.getCollectedOffersCount();
        boolean foundNewData = (afterPlans > beforePlans) || (afterOffers > beforeOffers);

        String sig = computeScreenSignature(snapshot);
        if (!foundNewData && sig.equals(lastScreenSignature)) {
            unchangedScrollStreak++;
        } else {
            unchangedScrollStreak = 0;
        }
        lastScreenSignature = sig;

        InspectionOverlayManager.getInstance().updateStage(
                "Scanning " + opName + " (Tab page " + (scrollAttemptsInCurrentTab + 1) + ") • Do not press Back",
                afterPlans,
                afterOffers
        );

        // 7. Terms modal extraction + safe Close/X button dismissal (never trigger GLOBAL_ACTION_BACK)
        if (screenType == ProviderScreenClassifier.ScreenType.TERMS_AND_CONDITIONS || isTermsModalShowing(snapshot)) {
            String allText = String.join("\n", snapshot.getAllVisibleTexts());
            ProviderInspectionRepository.saveValidatedInspectionData(service, session, null, null, allText);

            AccessibilityNodeExtractor.ExtractedElement closeBtn = findCloseOrXButton(snapshot);
            if (closeBtn != null) {
                ProviderNavigationController.clickNode(service, targetPkg, closeBtn);
                return true;
            }
        }

        // 8. Navigate from Home Dashboard (or unrecognized dashboard) into Recharge Plans or Offers
        if (screenType == ProviderScreenClassifier.ScreenType.HOME_DASHBOARD
                || (screenType == ProviderScreenClassifier.ScreenType.UNKNOWN && afterPlans == 0)) {
            AccessibilityNodeExtractor.ExtractedElement rechargeBtn = findBestNavigationMatch(
                    snapshot, "recharge now", "mobile recharge", "prepaid", "view plans", "recharge");
            if (rechargeBtn != null && !visitedTabs.contains("home_recharge")) {
                visitedTabs.add("home_recharge");
                scrollAttemptsInCurrentTab = 0;
                unchangedScrollStreak = 0;
                InspectionStateManager.getInstance().updateStage(session,
                        ProviderInspectionSession.Status.NAVIGATING,
                        "Opening " + opName + " recharge plans...", 25);
                ProviderNavigationController.clickNode(service, targetPkg, rechargeBtn);
                return true;
            }

            AccessibilityNodeExtractor.ExtractedElement offersBanner = findBestNavigationMatch(
                    snapshot, "view all offers", "payment offers", "offers & coupons", "offers");
            if (offersBanner != null && !visitedTabs.contains("home_offers")) {
                visitedTabs.add("home_offers");
                scrollAttemptsInCurrentTab = 0;
                unchangedScrollStreak = 0;
                InspectionStateManager.getInstance().updateStage(session,
                        ProviderInspectionSession.Status.NAVIGATING,
                        "Opening " + opName + " offers...", 30);
                ProviderNavigationController.clickNode(service, targetPkg, offersBanner);
                return true;
            }
        }

        // 9. Visit "View All Offers" / "Apply Coupon" links when spotted on plan or checkout screens
        AccessibilityNodeExtractor.ExtractedElement offersLink = findBestNavigationMatch(
                snapshot, "view all offers", "payment offers", "all offers", "apply coupon", "offers & coupons");
        if (offersLink != null && !visitedTabs.contains("offers_link_" + offersLink.getEffectiveLabel().toLowerCase())) {
            visitedTabs.add("offers_link_" + offersLink.getEffectiveLabel().toLowerCase());
            scrollAttemptsInCurrentTab = 0;
            unchangedScrollStreak = 0;
            InspectionStateManager.getInstance().updateStage(session,
                    ProviderInspectionSession.Status.NAVIGATING,
                    "Inspecting " + offersLink.getEffectiveLabel() + "...",
                    Math.min(92, 35 + totalInspectionSteps));
            ProviderNavigationController.clickNode(service, targetPkg, offersLink);
            return true;
        }

        // 10. Deep vertical scroll until bottom reached (3 unchanged screens) or MAX_SCROLLS_PER_TAB
        if (scrollAttemptsInCurrentTab < MAX_SCROLLS_PER_TAB && unchangedScrollStreak < 3) {
            scrollAttemptsInCurrentTab++;
            InspectionStateManager.getInstance().updateStage(session,
                    ProviderInspectionSession.Status.EXTRACTING,
                    "Scanning " + opName + " list (" + scrollAttemptsInCurrentTab + "/" + MAX_SCROLLS_PER_TAB + ")...",
                    Math.min(92, 25 + totalInspectionSteps));
            ProviderNavigationController.scrollForward(service, targetPkg);
            return true;
        }

        // 11. Switch to next unvisited Plan Tab or Offer Tab
        AccessibilityNodeExtractor.ExtractedElement nextTab = findNextUnvisitedTab(snapshot);
        if (nextTab != null) {
            String tabLabel = nextTab.getEffectiveLabel().toLowerCase();
            visitedTabs.add(tabLabel);
            scrollAttemptsInCurrentTab = 0;
            unchangedScrollStreak = 0;

            InspectionStateManager.getInstance().updateStage(session,
                    ProviderInspectionSession.Status.NAVIGATING,
                    "Checking " + nextTab.getEffectiveLabel() + " tab...",
                    Math.min(95, 35 + totalInspectionSteps));
            ProviderNavigationController.clickNode(service, targetPkg, nextTab);
            return true;
        }

        // 12. Graceful completion once all reachable tabs/scrolls finish or ceiling reached
        if (totalInspectionSteps >= MAX_TOTAL_STEPS
                || (unchangedScrollStreak >= 3 && nextTab == null && totalInspectionSteps >= 8)) {
            finishInspection(service, session);
            return true;
        }

        if (totalInspectionSteps < MAX_TOTAL_STEPS) {
            ProviderNavigationController.scrollForward(service, targetPkg);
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
        String targetPkg = getTargetPackage();
        int targetAmt = (int) Math.round(session.targetAmount);

        if (session.targetMobile != null && !session.targetMobile.isEmpty()) {
            ProviderNavigationController.fillPhoneNumberIfVisible(service, targetPkg, session.targetMobile);
        }

        boolean onCheckoutPage = allScreenText.contains("amount payable") ||
                allScreenText.contains("select payment") ||
                allScreenText.contains("payment options") ||
                allScreenText.contains("proceed to pay") ||
                allScreenText.contains("pay using");

        if (onCheckoutPage) {
            session.checkoutPageReached = true;
            String paymentMethod = session.recommendedPayment != null ? session.recommendedPayment : "UPI";

            if (session.couponCode != null && !session.couponCode.isEmpty()
                    && !visitedTabs.contains("checkout_coupon")) {
                AccessibilityNodeExtractor.ExtractedElement applyCpn = snapshot.findElementContaining("apply coupon");
                if (applyCpn == null) applyCpn = snapshot.findElementContaining("have a promo");
                if (applyCpn != null) {
                    visitedTabs.add("checkout_coupon");
                    ProviderNavigationController.clickNode(service, targetPkg, applyCpn);
                    return true;
                }
            }

            if (session.recommendedPayment != null && !visitedTabs.contains("checkout_pay_method")) {
                AccessibilityNodeExtractor.ExtractedElement payElem =
                        snapshot.findElementContaining(session.recommendedPayment);
                if (payElem != null) {
                    visitedTabs.add("checkout_pay_method");
                    InspectionOverlayManager.getInstance().updateStage(
                            "Selecting " + paymentMethod + " for ₹" + targetAmt + "...",
                            session.getCollectedPlansCount(), session.getCollectedOffersCount()
                    );
                    ProviderNavigationController.clickNode(service, targetPkg, payElem);
                    return true;
                }
            }

            InspectionOverlayManager.getInstance().updateStage(
                    "Checkout ready for ₹" + targetAmt + "! Complete payment via " + paymentMethod + ".",
                    session.getCollectedPlansCount(), session.getCollectedOffersCount()
            );
            return true;
        }

        AccessibilityNodeExtractor.ExtractedElement planElem = snapshot.findElementContaining("₹" + targetAmt);
        if (planElem == null) planElem = snapshot.findElementContaining("₹ " + targetAmt);
        if (planElem == null) planElem = snapshot.findElementContaining(String.valueOf(targetAmt));

        if (planElem != null && !visitedTabs.contains("checkout_plan_" + targetAmt)) {
            visitedTabs.add("checkout_plan_" + targetAmt);
            InspectionOverlayManager.getInstance().updateStage(
                    "Opening ₹" + targetAmt + " plan checkout...",
                    session.getCollectedPlansCount(), session.getCollectedOffersCount()
            );
            ProviderNavigationController.clickNode(service, targetPkg, planElem);
            return true;
        }

        AccessibilityNodeExtractor.ExtractedElement proceedBtn = findBestNavigationMatch(
                snapshot, "proceed to pay", "buy pack", "buy now", "recharge now", "proceed", "continue");
        if (proceedBtn != null && !visitedTabs.contains("checkout_proceed_" + totalInspectionSteps)) {
            visitedTabs.add("checkout_proceed_" + totalInspectionSteps);
            ProviderNavigationController.clickNode(service, targetPkg, proceedBtn);
            return true;
        }

        if (totalInspectionSteps < 12) {
            ProviderNavigationController.scrollForward(service, targetPkg);
            return true;
        }

        InspectionOverlayManager.getInstance().updateStage(
                "Select ₹" + targetAmt + " and tap " +
                        (session.recommendedPayment != null ? session.recommendedPayment : "UPI") + " to pay.",
                session.getCollectedPlansCount(), session.getCollectedOffersCount()
        );
        return false;
    }

    protected void finishInspection(AccessibilityService service, ProviderInspectionSession session) {
        ProviderSessionManager.getInstance().completeSession();
        String summary = "Extracted " + session.getCollectedPlansCount() + " plans & " +
                session.getCollectedOffersCount() + " offers.";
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
            if (label.equals("x") || label.equals("×") || label.equals("close") || label.equals("done")
                    || label.equals("got it") || label.equals("ok")) {
                return e;
            }
        }
        return null;
    }

    protected AccessibilityNodeExtractor.ExtractedElement findPopupDismissButton(AccessibilityNodeExtractor.ScreenSnapshot snapshot) {
        for (AccessibilityNodeExtractor.ExtractedElement e : snapshot.elements) {
            String label = e.getEffectiveLabel().toLowerCase();
            if (label.equals("not now") || label.equals("skip") || label.equals("maybe later")
                    || label.equals("dismiss") || label.equals("no thanks")) {
                return e;
            }
        }
        return null;
    }

    protected AccessibilityNodeExtractor.ExtractedElement findBestNavigationMatch(
            AccessibilityNodeExtractor.ScreenSnapshot snapshot,
            String... phrases
    ) {
        for (String phrase : phrases) {
            for (AccessibilityNodeExtractor.ExtractedElement e : snapshot.elements) {
                String label = e.getEffectiveLabel().toLowerCase().trim();
                if (label.equals(phrase) || (label.length() <= 35 && label.contains(phrase))) {
                    return e;
                }
            }
        }
        return null;
    }

    protected AccessibilityNodeExtractor.ExtractedElement findNextUnvisitedTab(AccessibilityNodeExtractor.ScreenSnapshot snapshot) {
        List<String> allTargets = new ArrayList<>(getPlanTabs());
        allTargets.addAll(getOfferTabs());
        for (AccessibilityNodeExtractor.ExtractedElement e : snapshot.elements) {
            String text = e.getEffectiveLabel().toLowerCase().trim();
            if (text.isEmpty() || text.length() > 30) continue;
            for (String target : allTargets) {
                if ((text.equals(target) || text.contains(target))
                        && !visitedTabs.contains(text) && !visitedTabs.contains(target)) {
                    if (e.top >= 0 && e.top < 1600) {
                        return e;
                    }
                }
            }
        }
        return null;
    }

    private String computeScreenSignature(AccessibilityNodeExtractor.ScreenSnapshot snapshot) {
        List<String> texts = snapshot.getAllVisibleTexts();
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(texts.size(), 25);
        for (int i = 0; i < limit; i++) {
            sb.append(texts.get(i)).append('|');
        }
        return sb.toString();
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
