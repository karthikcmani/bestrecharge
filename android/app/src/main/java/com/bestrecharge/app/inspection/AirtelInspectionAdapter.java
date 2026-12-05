package com.bestrecharge.app.inspection;

import java.util.Arrays;
import java.util.List;

/**
 * AirtelInspectionAdapter coordinates multi-tab, deep-scroll inspection of the
 * Airtel Thanks Android application (com.myairtelapp).
 */
public class AirtelInspectionAdapter extends BaseProviderInspectionWorkflow {

    public static final String PKG_AIRTEL = "com.myairtelapp";

    private static final List<String> PLAN_TABS = Arrays.asList(
            "truly unlimited", "data", "talktime", "cricket", "international roaming", "recommended"
    );

    private static final List<String> OFFER_TABS = Arrays.asList(
            "offers", "airtel payments bank", "coupons", "rewards", "cashback"
    );

    @Override
    public String getProviderCode() {
        return "AIRTEL";
    }

    @Override
    public String getTargetPackage() {
        return PKG_AIRTEL;
    }

    @Override
    protected String getDisplayName() {
        return "Airtel Thanks";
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
