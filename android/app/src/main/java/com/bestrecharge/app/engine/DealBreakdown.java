package com.bestrecharge.app.engine;

import com.bestrecharge.app.data.local.entities.RechargePlanEntity;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

public class DealBreakdown implements Serializable {
    public RechargePlanEntity rechargePlan;
    public double originalMrp;
    public double operatorDiscount;
    public double immediatePayable;
    public String recommendedPaymentProvider;
    public double appliedPaymentDiscount;
    public double guaranteedCashback;
    public double potentialCashback;
    public String rewardPointsTitle;
    public double rewardPointsValue;
    public double guaranteedEffectiveCost;
    public double potentialEffectiveCost;
    public double totalGuaranteedSavings;
    public double totalPotentialSavings;
    public String userEligibilityStatus;
    public String confidenceLevel;
    public List<String> stackedOffers;
    public String explanation;
    public String actionIntentUri;
    public String actionLabel;
    public String whyRecommended;
    public String appliedCouponCode;
    public int validityDays = 28;

    public double originalCostPerDay;
    public double payableCostPerDay;
    public double guaranteedCostPerDay;
    public double effectiveCostPerDay;

    public DealBreakdown(double originalMrp, double operatorDiscount, double immediatePayable,
                         String recommendedPaymentProvider, double appliedPaymentDiscount,
                         double guaranteedCashback, double potentialCashback,
                         String rewardPointsTitle, double rewardPointsValue,
                         double guaranteedEffectiveCost, double potentialEffectiveCost,
                         double totalGuaranteedSavings, double totalPotentialSavings,
                         String userEligibilityStatus, String confidenceLevel,
                         List<String> stackedOffers, String explanation,
                         String actionIntentUri, String actionLabel) {
        this.originalMrp = CurrencyMath.round2(originalMrp);
        this.operatorDiscount = CurrencyMath.round2(operatorDiscount);
        this.immediatePayable = CurrencyMath.round2(immediatePayable);
        this.recommendedPaymentProvider = recommendedPaymentProvider;
        this.appliedPaymentDiscount = CurrencyMath.round2(appliedPaymentDiscount);
        this.guaranteedCashback = CurrencyMath.round2(guaranteedCashback);
        this.potentialCashback = CurrencyMath.round2(potentialCashback);
        this.rewardPointsTitle = rewardPointsTitle;
        this.rewardPointsValue = CurrencyMath.round2(rewardPointsValue);
        this.guaranteedEffectiveCost = CurrencyMath.round2(guaranteedEffectiveCost);
        this.potentialEffectiveCost = CurrencyMath.round2(potentialEffectiveCost);
        this.totalGuaranteedSavings = CurrencyMath.round2(totalGuaranteedSavings);
        this.totalPotentialSavings = CurrencyMath.round2(totalPotentialSavings);
        this.userEligibilityStatus = userEligibilityStatus;
        this.confidenceLevel = confidenceLevel;
        this.stackedOffers = stackedOffers;
        this.explanation = explanation;
        this.actionIntentUri = actionIntentUri;
        this.actionLabel = actionLabel;
        this.validityDays = 28;
        recalculateDailyCosts();
    }

    public void recalculateDailyCosts() {
        int v = validityDays > 0 ? validityDays : 1;
        this.originalCostPerDay = CurrencyMath.divPerDay(originalMrp, v);
        this.payableCostPerDay = CurrencyMath.divPerDay(immediatePayable, v);
        this.guaranteedCostPerDay = CurrencyMath.divPerDay(guaranteedEffectiveCost, v);
        this.effectiveCostPerDay = CurrencyMath.divPerDay(potentialEffectiveCost, v);
    }

    public double getDailyMrpCost() {
        return originalCostPerDay;
    }

    public double getDailyPayableCost() {
        return payableCostPerDay;
    }

    public double getDailyGuaranteedCost() {
        return guaranteedCostPerDay;
    }

    public double getDailyEffectiveCost() {
        return effectiveCostPerDay;
    }

    public double getDailySavings() {
        BigDecimal mrp = CurrencyMath.of(originalCostPerDay);
        BigDecimal eff = CurrencyMath.of(effectiveCostPerDay);
        return CurrencyMath.maxZero(CurrencyMath.sub(mrp, eff)).doubleValue();
    }

    /**
     * Clear, transparent multi-tier daily financial metric separating MRP rate,
     * Immediate Payable rate, and Effective rate.
     */
    public String getDailyCostComparisonString() {
        return String.format(Locale.US,
                "Original: ₹%.2f/d • Payable: ₹%.2f/d • Effective: ₹%.2f/d (Save ₹%.2f/d)",
                originalCostPerDay, payableCostPerDay, effectiveCostPerDay, getDailySavings());
    }
}
