package com.bestrecharge.app.inspection;

import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;

import java.util.List;

/**
 * ScreenContentParser forwards snapshot extraction to the zero-fabrication
 * ProviderOfferParser while preserving API compatibility.
 */
public class ScreenContentParser {

    public static List<RechargePlanEntity> extractPlans(AccessibilityNodeExtractor.ScreenSnapshot snapshot, String operatorCode) {
        return ProviderOfferParser.extractPlans(snapshot, operatorCode);
    }

    public static List<OfferEntity> extractOffers(AccessibilityNodeExtractor.ScreenSnapshot snapshot, String operatorCode) {
        return ProviderOfferParser.extractOffers(snapshot, operatorCode);
    }
}
