package com.bestrecharge.app.engine;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * UserPreferences stores installed payment applications, promotional eligibility flags,
 * and saved recharge filter defaults.
 */
public class UserPreferences implements Serializable {
    public List<String> installedPaymentApps = new ArrayList<>();
    public boolean isPaytmNewOrInactive60d = true;
    public boolean isBhimNewUser = true;
    public boolean isPhonePeNewUser = false;
    public boolean hasRupayCreditCard = false;

    // Default preference persistence fields
    public String defaultPriority = "BEST_OVERALL_VALUE";
    public int defaultMinValidityDays = 0;
    public double defaultMaxBudget = 0.0;
    public boolean defaultUnlimitedCallsOnly = false;
    public boolean defaultOttPreferred = false;

    public UserPreferences() {
        installedPaymentApps.add("PAYTM");
        installedPaymentApps.add("BHIM");
        installedPaymentApps.add("PHONEPE");
        installedPaymentApps.add("GPAY");
        installedPaymentApps.add("AMAZONPAY");
    }

    public boolean supportsProvider(String providerName) {
        if (providerName == null) return true;
        String upper = providerName.toUpperCase();
        if (upper.contains("PAYTM")) return installedPaymentApps.contains("PAYTM");
        if (upper.contains("BHIM")) return installedPaymentApps.contains("BHIM");
        if (upper.contains("PHONEPE")) return installedPaymentApps.contains("PHONEPE");
        if (upper.contains("GOOGLE") || upper.contains("GPAY")) return installedPaymentApps.contains("GPAY");
        if (upper.contains("AMAZON")) return installedPaymentApps.contains("AMAZONPAY");
        if (upper.contains("RUPAY") || upper.contains("HDFC") || upper.contains("ICICI")
                || upper.contains("SBI") || upper.contains("AXIS")) {
            return hasRupayCreditCard || installedPaymentApps.contains("BANK_CARD");
        }
        return true;
    }
}
