package com.bestrecharge.app.inspection;

import java.util.Arrays;
import java.util.List;

/**
 * ViInspectionAdapter coordinates multi-tab, deep-scroll inspection of the
 * Vodafone Idea (Vi) Android application (com.mventus.selfcare.activity).
 */
public class ViInspectionAdapter extends BaseProviderInspectionWorkflow {

    public static final String PKG_VI = "com.mventus.selfcare.activity";

    private static final List<String> PLAN_TABS = Arrays.asList(
            "hero unlimited", "truly unlimited", "daily data", "data", "validity", "annual", "unlimited"
    );

    private static final List<String> OFFER_TABS = Arrays.asList(
            "view all offers", "all offers", "upi", "wallets", "bank offers", "coupons", "discounts", "special offers"
    );

    @Override
    public String getProviderCode() {
        return "VI";
    }

    @Override
    public String getTargetPackage() {
        return PKG_VI;
    }

    @Override
    protected String getDisplayName() {
        return "Vi App";
    }

    @Override
    protected List<String> getPlanTabs() {
        return PLAN_TABS;
    }

    @Override
    protected List<String> getOfferTabs() {
        return OFFER_TABS;
    }
}
