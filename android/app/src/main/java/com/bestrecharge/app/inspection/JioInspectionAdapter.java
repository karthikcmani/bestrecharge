package com.bestrecharge.app.inspection;

import java.util.Arrays;
import java.util.List;

/**
 * JioInspectionAdapter coordinates multi-tab, deep-scroll inspection of the
 * Reliance Jio MyJio application (com.jio.myjio).
 */
public class JioInspectionAdapter extends BaseProviderInspectionWorkflow {

    public static final String PKG_JIO = "com.jio.myjio";

    private static final List<String> PLAN_TABS = Arrays.asList(
            "true 5g", "popular plans", "annual", "data packs", "value", "entertainment"
    );

    private static final List<String> OFFER_TABS = Arrays.asList(
            "offers", "partner offers", "jiopay", "coupons", "cashback"
    );

    @Override
    public String getProviderCode() {
        return "JIO";
    }

    @Override
    public String getTargetPackage() {
        return PKG_JIO;
    }

    @Override
    protected String getDisplayName() {
        return "MyJio App";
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
