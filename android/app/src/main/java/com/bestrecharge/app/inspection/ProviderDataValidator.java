package com.bestrecharge.app.inspection;

import com.bestrecharge.app.data.local.DataStatuses;
import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;
import com.bestrecharge.app.engine.CurrencyMath;

import java.util.ArrayList;
import java.util.List;

/**
 * ProviderDataValidator sanitizes, validates, and stamps validity/verification statuses
 * onto extracted plans and offers before saving to persistent local storage (Parts 5 & 6).
 */
public class ProviderDataValidator {

    public static List<RechargePlanEntity> validatePlans(List<RechargePlanEntity> candidates) {
        List<RechargePlanEntity> valid = new ArrayList<>();
        if (candidates == null) return valid;

        for (RechargePlanEntity p : candidates) {
            if (p == null) continue;
            if (p.price < 10 || p.price > 20000) continue;
            if (p.validityDays <= 0 || p.validityDays > 730) continue;
            if (p.verificationStatus == null || p.verificationStatus.isEmpty()) {
                p.verificationStatus = DataStatuses.EXTRACTED_UNVERIFIED;
            }
            if (p.validityStatus == null || p.validityStatus.isEmpty()) {
                p.validityStatus = p.isActive ? DataStatuses.VALIDITY_ACTIVE : DataStatuses.VALIDITY_NOT_AVAILABLE;
            }
            valid.add(p);
        }
        return valid;
    }

    public static List<OfferEntity> validateOffers(List<OfferEntity> candidates) {
        List<OfferEntity> valid = new ArrayList<>();
        if (candidates == null) return valid;

        for (OfferEntity o : candidates) {
            if (o == null || o.title == null || o.title.trim().isEmpty()) continue;
            if (o.provider == null || o.provider.trim().isEmpty()) continue;

            // Reject fabricated zero-benefit entries unless loyalty reward points exist
            if (o.discountAmount <= 0 && o.cashbackAmount <= 0 && !"REWARD".equalsIgnoreCase(o.category)) {
                continue;
            }

            if (CurrencyMath.isDateExpired(o.expiryDate)) {
                o.verificationStatus = DataStatuses.EXPIRED;
                o.validityStatus = DataStatuses.VALIDITY_EXPIRED;
                o.isActive = false;
            } else {
                if (o.verificationStatus == null || o.verificationStatus.isEmpty()) {
                    o.verificationStatus = DataStatuses.EXTRACTED_UNVERIFIED;
                }
                if (o.validityStatus == null || o.validityStatus.isEmpty()) {
                    o.validityStatus = DataStatuses.VALIDITY_ACTIVE;
                }
            }
            valid.add(o);
        }
        return valid;
    }
}
