package com.bestrecharge.app.inspection;

import java.util.Arrays;
import java.util.List;

/**
 * BsnlInspectionAdapter coordinates multi-tab, deep-scroll inspection of the
 * BSNL Selfcare Android application (in.co.bsnl).
 */
public class BsnlInspectionAdapter extends BaseProviderInspectionWorkflow {

    public static final String PKG_BSNL = "in.co.bsnl";

    private static final List<String> PLAN_TABS = Arrays.asList(
            "pv", "stv", "data", "topup", "voice", "annual", "unlimited"
    );

    private static final List<String> OFFER_TABS = Arrays.asList(
            "offers", "discounts", "coupons", "upi"
    );

    @Override
    public String getProviderCode() {
        return "BSNL";
    }

    @Override
    public String getTargetPackage() {
        return PKG_BSNL;
    }

    @Override
    protected String getDisplayName() {
        return "BSNL Selfcare";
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
