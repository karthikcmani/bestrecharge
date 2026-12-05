package com.bestrecharge.app.inspection;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.bestrecharge.app.data.local.DataStatuses;
import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;
import com.bestrecharge.app.engine.DealBreakdown;
import com.bestrecharge.app.engine.DealCalculator;
import com.bestrecharge.app.engine.UserPreferences;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

/**
 * Adversarial QA tests enforcing Part 5, Part 6, and Part 11 guarantees:
 * - Zero fabricated CRED/rupee offers from substring false positives ("credited")
 * - Provenance metadata stamping (EXTRACTED_UNVERIFIED / VALIDITY_ACTIVE / confidence)
 * - Validator rejection of zero-benefit and invalid tariff cards
 * - Session manager pause/resume/retry/cancel lifecycle
 * - BigDecimal cashback stacking & expiry filtering
 */
public class AdversarialInspectionAndDataTest {

    private static AccessibilityNodeExtractor.ScreenSnapshot snapshotFromLines(String pkg, String... lines) {
        AccessibilityNodeExtractor.ScreenSnapshot snap = new AccessibilityNodeExtractor.ScreenSnapshot();
        snap.packageName = pkg;
        int y = 100;
        for (String line : lines) {
            AccessibilityNodeExtractor.ExtractedElement el = new AccessibilityNodeExtractor.ExtractedElement();
            el.text = line;
            el.top = y;
            el.bottom = y + 40;
            el.left = 40;
            el.right = 1000;
            snap.elements.add(el);
            y += 60;
        }
        return snap;
    }

    @Test
    public void offerParser_creditedWordDoesNotFabricateCredCashback() {
        AccessibilityNodeExtractor.ScreenSnapshot snap = snapshotFromLines(
                "com.mventus.selfcare.activity",
                "Unlimited 5G Plan ₹349",
                "Validity 28 Days • 1.5GB/day",
                "Benefits will be credited within 24 hours of successful transaction"
        );

        List<OfferEntity> rawOffers = ProviderOfferParser.extractOffers(snap, "VI");
        List<OfferEntity> validated = ProviderDataValidator.validateOffers(rawOffers);
        for (OfferEntity o : validated) {
            assertFalse("Must NEVER fabricate CRED offer from 'credited'",
                    o.provider != null && o.provider.toUpperCase().contains("CRED"));
        }
        assertTrue(validated.isEmpty());
    }

    @Test
    public void offerParser_zeroBenefitTextNeverInventsDefault20Rupees() {
        AccessibilityNodeExtractor.ScreenSnapshot snap = snapshotFromLines(
                "com.mventus.selfcare.activity",
                "Pay using Paytm UPI for seamless checkout",
                "Terms and conditions apply"
        );

        List<OfferEntity> rawOffers = ProviderOfferParser.extractOffers(snap, "VI");
        List<OfferEntity> validated = ProviderDataValidator.validateOffers(rawOffers);
        assertTrue("No ₹ amount mentioned -> must NOT invent ₹20 or ₹25", validated.isEmpty());
    }

    @Test
    public void offerParser_extractsGenuineDiscountAndMinTxnWithUnverifiedProvenance() {
        AccessibilityNodeExtractor.ScreenSnapshot snap = snapshotFromLines(
                "com.mventus.selfcare.activity",
                "Paytm UPI Assured Cashback ₹50",
                "Minimum transaction ₹299",
                "Applicable on Vi Prepaid Recharge"
        );

        List<OfferEntity> rawOffers = ProviderOfferParser.extractOffers(snap, "VI");
        List<OfferEntity> validated = ProviderDataValidator.validateOffers(rawOffers);
        assertFalse(validated.isEmpty());

        OfferEntity paytm = validated.get(0);
        assertEquals("Paytm", paytm.provider);
        assertEquals(50.0, paytm.cashbackAmount, 0.01);
        assertEquals(299.0, paytm.minTransactionAmount, 0.01);
        assertEquals(DataStatuses.EXTRACTED_UNVERIFIED, paytm.verificationStatus);
        assertEquals(DataStatuses.VALIDITY_ACTIVE, paytm.validityStatus);
        assertTrue(paytm.extractionConfidence > 0.0);
    }

    @Test
    public void planParser_requiresValidityAndStampsProvenance() {
        AccessibilityNodeExtractor.ScreenSnapshot snap = snapshotFromLines(
                "com.jio.myjio",
                "Wallet Balance ₹500",
                "₹899 • 90 Days • 2GB/day Unlimited Calls",
                "View Details"
        );

        List<RechargePlanEntity> plans = ProviderDataValidator.validatePlans(
                ProviderOfferParser.extractPlans(snap, "JIO")
        );
        // Wallet balance ₹500 must be ignored because it has no validity days; ₹899 90d must be extracted
        assertEquals(1, plans.size());
        RechargePlanEntity p = plans.get(0);
        assertEquals(899.0, p.price, 0.01);
        assertEquals(90, p.validityDays);
        assertEquals(2.0, p.dailyDataGb, 0.01);
        assertEquals(DataStatuses.EXTRACTED_UNVERIFIED, p.verificationStatus);
        assertEquals(DataStatuses.VALIDITY_ACTIVE, p.validityStatus);
    }

    @Test
    public void validator_marksExpiredOfferAndRejectsInvalidPlan() {
        OfferEntity expired = new OfferEntity(
                "exp_1", "Expired Offer", "Paytm", "UPI",
                "Was ₹50", "FLAT_CASHBACK", 0.0, 50.0, 199.0, 50.0,
                "ALL", "Paytm UPI", "VI", true,
                "2020-01-01", "Vi terms", DataStatuses.EXTRACTED_UNVERIFIED, "NONE", true
        );
        List<OfferEntity> outOffers = ProviderDataValidator.validateOffers(Collections.singletonList(expired));
        assertEquals(1, outOffers.size());
        assertEquals(DataStatuses.EXPIRED, outOffers.get(0).verificationStatus);
        assertEquals(DataStatuses.VALIDITY_EXPIRED, outOffers.get(0).validityStatus);
        assertFalse(outOffers.get(0).isActive);

        RechargePlanEntity invalidPlan = new RechargePlanEntity(
                "bad", "VI", "Vi", "ALL", 2.0, 0, 0.0, 0.0, "", 0, "", "DAILY_DATA",
                "Invalid", "Test", "2026-12-05", true
        );
        assertTrue(ProviderDataValidator.validatePlans(Collections.singletonList(invalidPlan)).isEmpty());
    }

    @Test
    public void sessionManager_pauseResumeRetryAndCancelLifecycle() {
        ProviderSessionManager mgr = ProviderSessionManager.getInstance();
        ProviderInspectionSession s = mgr.createSession("VI", "com.mventus.selfcare.activity");
        assertNotNull(s);
        assertTrue(s.isActive());
        assertFalse(mgr.isTimedOut());
        assertTrue(mgr.canRetry());
        assertEquals(1, mgr.incrementRetry());
        assertEquals(2, mgr.incrementRetry());
        assertEquals(3, mgr.incrementRetry());
        assertFalse(mgr.canRetry());

        mgr.pauseSession("UPI PIN screen detected");
        assertEquals(ProviderInspectionSession.Status.PAUSED_SENSITIVE_SCREEN, s.status);

        mgr.resumeSession("Resumed on offer page");
        assertEquals(ProviderInspectionSession.Status.NAVIGATING, s.status);

        mgr.cancelSession();
        assertEquals(ProviderInspectionSession.Status.CANCELLED_BY_USER, s.status);
    }

    @Test
    public void dealCalculator_emptyOffers_returnsExactMrpPayableWithoutInventedSavings() {
        List<DealBreakdown> deals = DealCalculator.findBestDeals(
                349.0, "VI", Collections.emptyList(), new UserPreferences()
        );
        assertFalse(deals.isEmpty());
        DealBreakdown best = deals.get(0);
        assertEquals(349.0, best.originalMrp, 0.001);
        assertEquals(349.0, best.immediatePayable, 0.001);
        assertEquals(349.0, best.guaranteedEffectiveCost, 0.001);
        assertEquals(349.0, best.potentialEffectiveCost, 0.001);
        assertEquals(0.0, best.totalPotentialSavings, 0.001);
    }
}
