package com.bestrecharge.app.engine;

import com.bestrecharge.app.data.local.entities.OfferEntity;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * DealCalculator evaluates promotional stacking rules using decimal-safe BigDecimal currency
 * arithmetic. Mutually exclusive payment offers are never combined.
 */
public class DealCalculator {

    public static boolean isOfferExpired(String expiryDate) {
        return CurrencyMath.isDateExpired(expiryDate);
    }

    public static boolean evaluateUserEligibility(String userEligibility, String provider, UserPreferences prefs) {
        if (prefs != null && provider != null && !prefs.supportsProvider(provider)) {
            return false;
        }
        if (userEligibility == null || userEligibility.equalsIgnoreCase("ALL")) {
            return true;
        }
        if (prefs == null) {
            return false;
        }
        String pUpper = provider != null ? provider.toUpperCase() : "";
        if (pUpper.contains("PAYTM")) {
            if ("NEW_USER".equalsIgnoreCase(userEligibility) || "INACTIVE_60_DAYS".equalsIgnoreCase(userEligibility)) {
                return prefs.isPaytmNewOrInactive60d;
            }
        }
        if (pUpper.contains("BHIM")) {
            if ("NEW_USER".equalsIgnoreCase(userEligibility)) {
                return prefs.isBhimNewUser;
            }
        }
        if (pUpper.contains("PHONEPE")) {
            if ("NEW_USER".equalsIgnoreCase(userEligibility)) {
                return prefs.isPhonePeNewUser;
            }
        }
        if (pUpper.contains("RUPAY") || pUpper.contains("HDFC") || pUpper.contains("ICICI")
                || pUpper.contains("SBI") || pUpper.contains("AXIS")) {
            return prefs.hasRupayCreditCard;
        }
        return true;
    }

    public static DealBreakdown evaluateDeal(double planPrice, OfferEntity opOffer, OfferEntity payOffer,
                                             OfferEntity rewardOffer, UserPreferences prefs) {
        BigDecimal originalMrp = CurrencyMath.maxZero(CurrencyMath.of(planPrice));
        BigDecimal opDiscount = BigDecimal.ZERO;
        List<String> stacked = new ArrayList<>();
        String couponCode = null;

        // 1. Evaluate Operator / Coupon Offer
        if (opOffer != null) {
            if (!opOffer.isActive || isOfferExpired(opOffer.expiryDate)) {
                return null;
            }
            if (originalMrp.compareTo(CurrencyMath.of(opOffer.minTransactionAmount)) < 0) {
                return null;
            }
            opDiscount = CurrencyMath.maxZero(CurrencyMath.of(opOffer.discountAmount));
            stacked.add(opOffer.title);
            if ("COUPON_CODE".equalsIgnoreCase(opOffer.category) && opOffer.paymentMethodRequired != null) {
                couponCode = opOffer.paymentMethodRequired;
            }
        }

        BigDecimal immediatePayable = CurrencyMath.maxZero(CurrencyMath.sub(originalMrp, opDiscount));

        // 2. Evaluate Payment Offer (UPI, Wallet, Bank Card)
        BigDecimal payDiscount = BigDecimal.ZERO;
        BigDecimal guaranteedCashback = BigDecimal.ZERO;
        BigDecimal potentialCashback = BigDecimal.ZERO;
        String providerName = "Standard UPI / Card";
        String eligibilityStatus = "ALL";

        if (payOffer != null) {
            if (!payOffer.isActive || isOfferExpired(payOffer.expiryDate)) {
                return null;
            }
            providerName = payOffer.provider != null ? payOffer.provider : "Payment Offer";

            if (!evaluateUserEligibility(payOffer.userEligibility, providerName, prefs)) {
                return null;
            }
            eligibilityStatus = payOffer.userEligibility != null ? payOffer.userEligibility : "STANDARD";

            // Check min transaction against original MRP (or payable when operator discount applies)
            if (originalMrp.compareTo(CurrencyMath.of(payOffer.minTransactionAmount)) < 0) {
                return null;
            }

            BigDecimal maxCap = payOffer.maxCashback > 0 ? CurrencyMath.of(payOffer.maxCashback) : null;

            if ("FLAT_DISCOUNT".equalsIgnoreCase(payOffer.discountType)
                    || "OPERATOR_INSTANT".equalsIgnoreCase(payOffer.discountType)) {
                payDiscount = CurrencyMath.maxZero(CurrencyMath.of(payOffer.discountAmount));
                if (maxCap != null) {
                    payDiscount = CurrencyMath.min(payDiscount, maxCap);
                }
            } else if ("FLAT_CASHBACK".equalsIgnoreCase(payOffer.discountType)) {
                guaranteedCashback = CurrencyMath.maxZero(CurrencyMath.of(payOffer.cashbackAmount));
                if (maxCap != null) {
                    guaranteedCashback = CurrencyMath.min(guaranteedCashback, maxCap);
                }
            } else if ("UPTO_CASHBACK".equalsIgnoreCase(payOffer.discountType)
                    || "SCRATCH_CARD".equalsIgnoreCase(payOffer.discountType)) {
                potentialCashback = CurrencyMath.maxZero(CurrencyMath.of(payOffer.cashbackAmount));
                if (maxCap != null) {
                    potentialCashback = CurrencyMath.min(potentialCashback, maxCap);
                }
            }

            stacked.add(payOffer.title);
        }

        // 3. Evaluate Non-Monetary Reward Offer (never deducted from fiat effective cost)
        String rewardTitle = null;
        BigDecimal rewardVal = BigDecimal.ZERO;
        if (rewardOffer != null && rewardOffer.isActive && !isOfferExpired(rewardOffer.expiryDate)
                && originalMrp.compareTo(CurrencyMath.of(rewardOffer.minTransactionAmount)) >= 0) {
            rewardTitle = rewardOffer.title;
            rewardVal = CurrencyMath.maxZero(CurrencyMath.of(rewardOffer.cashbackAmount));
            stacked.add(rewardTitle);
        }

        // 4. Deterministic Decimal Financial Reconciliation
        BigDecimal outOfPocket = CurrencyMath.maxZero(CurrencyMath.sub(immediatePayable, payDiscount));
        BigDecimal guaranteedEffectiveCost = CurrencyMath.maxZero(CurrencyMath.sub(outOfPocket, guaranteedCashback));
        BigDecimal potentialEffectiveCost = CurrencyMath.maxZero(CurrencyMath.sub(guaranteedEffectiveCost, potentialCashback));

        BigDecimal totalGuaranteedSavings = CurrencyMath.maxZero(CurrencyMath.sub(originalMrp, guaranteedEffectiveCost));
        BigDecimal totalPotentialSavings = CurrencyMath.maxZero(CurrencyMath.sub(originalMrp, potentialEffectiveCost));

        // 5. Formulate Human-Readable Explanation
        List<String> expParts = new ArrayList<>();
        if (opDiscount.compareTo(BigDecimal.ZERO) > 0) {
            expParts.add("₹" + opDiscount.intValue() + " instant operator discount");
        }
        if (payDiscount.compareTo(BigDecimal.ZERO) > 0) {
            expParts.add("₹" + payDiscount.intValue() + " instant payment discount");
        }
        if (guaranteedCashback.compareTo(BigDecimal.ZERO) > 0) {
            expParts.add("₹" + guaranteedCashback.intValue() + " assured cashback via " + providerName);
        }
        if (potentialCashback.compareTo(BigDecimal.ZERO) > 0) {
            expParts.add("up to ₹" + potentialCashback.intValue() + " conditional cashback via " + providerName);
        }
        if (rewardTitle != null) {
            expParts.add("plus " + rewardTitle);
        }

        String explanation = expParts.isEmpty() ? "Standard recharge price without active promotional offers."
                : String.join(" + ", expParts);

        String actionIntentUri = "provider://recharge";
        String actionLabel = "Recharge in Official App";
        if (opOffer != null && opOffer.provider != null) {
            actionLabel = "Recharge in " + opOffer.provider + " App";
        } else if (payOffer != null) {
            actionLabel = "Recharge via " + providerName;
        }

        DealBreakdown breakdown = new DealBreakdown(
                CurrencyMath.round2(originalMrp),
                CurrencyMath.round2(opDiscount),
                CurrencyMath.round2(outOfPocket),
                providerName,
                CurrencyMath.round2(payDiscount),
                CurrencyMath.round2(guaranteedCashback),
                CurrencyMath.round2(potentialCashback),
                rewardTitle,
                CurrencyMath.round2(rewardVal),
                CurrencyMath.round2(guaranteedEffectiveCost),
                CurrencyMath.round2(potentialEffectiveCost),
                CurrencyMath.round2(totalGuaranteedSavings),
                CurrencyMath.round2(totalPotentialSavings),
                eligibilityStatus,
                potentialCashback.compareTo(BigDecimal.ZERO) > 0 && guaranteedCashback.compareTo(BigDecimal.ZERO) == 0
                        ? "CONDITIONAL" : "HIGH",
                stacked,
                explanation,
                actionIntentUri,
                actionLabel
        );
        breakdown.appliedCouponCode = couponCode;
        return breakdown;
    }

    public static List<DealBreakdown> findBestDeals(double planPrice, String operatorCode,
                                                    List<OfferEntity> allOffers, UserPreferences prefs) {
        List<OfferEntity> opOffers = new ArrayList<>();
        List<OfferEntity> payOffers = new ArrayList<>();
        List<OfferEntity> rewardOffers = new ArrayList<>();

        String opUpper = operatorCode != null ? operatorCode.toUpperCase() : "VI";

        if (allOffers != null) {
            for (OfferEntity o : allOffers) {
                if (o == null || !o.isActive || isOfferExpired(o.expiryDate)) continue;
                boolean matchesOp = o.applicableOperators == null
                        || o.applicableOperators.equalsIgnoreCase("ALL")
                        || o.applicableOperators.toUpperCase().contains(opUpper);
                if (!matchesOp) continue;

                String cat = o.category != null ? o.category.toUpperCase() : "";
                if ("OPERATOR".equals(cat) || "COUPON_CODE".equals(cat)) {
                    opOffers.add(o);
                } else if ("UPI".equals(cat) || "UPI_OFFER".equals(cat)
                        || "PAYMENT_OFFER".equals(cat)
                        || "WALLET".equals(cat) || "BANK_CARD".equals(cat)) {
                    payOffers.add(o);
                } else if ("REWARD".equals(cat)) {
                    rewardOffers.add(o);
                }
            }
        }

        List<OfferEntity> opCandidates = new ArrayList<>(opOffers);
        opCandidates.add(null);

        List<OfferEntity> payCandidates = new ArrayList<>(payOffers);
        payCandidates.add(null);

        List<OfferEntity> rewardCandidates = new ArrayList<>();
        if (!rewardOffers.isEmpty()) {
            rewardCandidates.add(rewardOffers.get(0));
        }
        rewardCandidates.add(null);

        List<DealBreakdown> evaluated = new ArrayList<>();

        for (OfferEntity op : opCandidates) {
            for (OfferEntity pay : payCandidates) {
                // Enforce mutual exclusion rules cleanly
                if (op != null && pay != null && (!op.isStackableWithOperator || !pay.isStackableWithOperator)) {
                    continue;
                }
                for (OfferEntity rew : rewardCandidates) {
                    DealBreakdown deal = evaluateDeal(planPrice, op, pay, rew, prefs);
                    if (deal != null) {
                        evaluated.add(deal);
                    }
                }
            }
        }

        if (evaluated.isEmpty()) {
            DealBreakdown baseline = evaluateDeal(planPrice, null, null, null, prefs);
            if (baseline != null) evaluated.add(baseline);
        }

        // Rank: Highest guaranteed savings, then lowest guaranteed cost, then highest potential savings
        Collections.sort(evaluated, (d1, d2) -> {
            int c1 = Double.compare(d2.totalGuaranteedSavings, d1.totalGuaranteedSavings);
            if (c1 != 0) return c1;
            int c2 = Double.compare(d1.guaranteedEffectiveCost, d2.guaranteedEffectiveCost);
            if (c2 != 0) return c2;
            return Double.compare(d2.totalPotentialSavings, d1.totalPotentialSavings);
        });

        List<DealBreakdown> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (DealBreakdown d : evaluated) {
            String key = d.guaranteedEffectiveCost + "_" + d.potentialEffectiveCost + "_" + d.recommendedPaymentProvider;
            if (!seen.contains(key)) {
                seen.add(key);
                unique.add(d);
            }
        }

        return unique;
    }
}
