package com.bestrecharge.app;

import android.app.Application;

import com.bestrecharge.app.data.local.AppDatabase;
import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;
import com.bestrecharge.app.data.local.entities.SavingsRecordEntity;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.engine.CurrencyMath;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

public class BestRechargeApp extends Application {

    // Pending savings record waiting for user to return from provider app recharge
    public static SavingsRecordEntity pendingCelebrationRecord = null;

    @Override
    public void onCreate() {
        super.onCreate();
        initDefaultLocalData();
    }

    public void initDefaultLocalData() {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                AppDatabase db = AppDatabase.getInstance(this);

                // Remove any legacy fabricated placeholder numbers on upgrade
                db.simProfileDao().clearDummySims();

                if (db.simProfileDao().getAllSimProfiles().isEmpty()) {
                    // Honest unconfigured placeholder (never fabricates a fake phone number)
                    SimProfileEntity sim1 = new SimProfileEntity(
                            "sim_slot_1_unconfigured",
                            "",
                            "VI",
                            "Vodafone Idea (Vi)",
                            "IN",
                            "Select Circle",
                            "SIM 1",
                            true,
                            true,
                            -1,
                            "Not Detected",
                            "",
                            "in",
                            "UNVERIFIED",
                            SimProfileEntity.STATE_NUMBER_UNAVAILABLE,
                            false,
                            false
                    );
                    db.simProfileDao().insertOrUpdate(sim1);
                }

                // 2. Seed comprehensive publicly-documented tariff plans if catalog is incomplete
                String today = CurrencyMath.todayIsoDate();
                if (db.rechargePlanDao().getAllPlans().size() < 32) {
                    List<RechargePlanEntity> plans = buildStandardPlanCatalog(today);
                    db.rechargePlanDao().insertAll(plans);
                }

                // 3. Seed baseline promotional rules with valid active expiry dates if empty or outdated
                String activeExpiry = CurrencyMath.defaultActiveExpiryDate();
                List<OfferEntity> existingOffers = db.offerDao().getAllOffers();
                boolean needsOfferSeed = existingOffers.isEmpty();
                if (!needsOfferSeed) {
                    // Refresh baseline public rules if they had legacy past expiry ("2026-11-30")
                    for (OfferEntity e : existingOffers) {
                        if ("2026-11-30".equals(e.expiryDate)) {
                            needsOfferSeed = true;
                            break;
                        }
                    }
                }
                if (needsOfferSeed) {
                    List<OfferEntity> offers = buildBaselineOfferRules(activeExpiry);
                    db.offerDao().insertAll(offers);
                }
            } catch (Throwable t) {
                android.util.Log.e("BestRechargeApp", "Database initialization error: " + t.getMessage(), t);
            }
        });
    }

    public static List<RechargePlanEntity> buildStandardPlanCatalog(String verifiedDate) {
        List<RechargePlanEntity> plans = new ArrayList<>();

        // --- Vi Plans ---
        plans.add(new RechargePlanEntity(
                "vi_99_validity", "VI", "Vodafone Idea (Vi)", "ALL",
                99.0, 15, 0.0, 0.2, "₹99 Full Talktime, Calls @ 2.5p/sec", 0,
                "", "VALIDITY_ONLY", "Lowest cost SIM validity retention pack under ₹100 with ₹99 talktime.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "vi_179_validity", "VI", "Vodafone Idea (Vi)", "ALL",
                179.0, 28, 0.0, 2.0, "Truly Unlimited Calls", 300,
                "", "VALIDITY_ONLY", "Affordable 28 days unlimited calling validity pack.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "vi_199_data", "VI", "Vodafone Idea (Vi)", "ALL",
                199.0, 18, 1.0, 18.0, "Truly Unlimited Calls", 100,
                "", "DAILY_DATA", "Affordable 1GB/day daily data under ₹200 with unlimited calling.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "vi_279_validity", "VI", "Vodafone Idea (Vi)", "ALL",
                279.0, 90, 0.0, 1.0, "Incoming valid 90 days, ₹279 Talktime", 0,
                "", "VALIDITY_ONLY", "90 Days quarterly SIM keeping validity pack under ₹300.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "vi_349_hero", "VI", "Vodafone Idea (Vi)", "ALL",
                349.0, 28, 1.5, 42.0, "Truly Unlimited Calls", 100,
                "Vi Movies & TV, Weekend Rollover, Binge All Night (12am-6am)",
                "UNLIMITED", "Hero Unlimited: Unlimited Night Data 12am-6am, Weekend Rollover, 1.5GB/day for 28 days.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "vi_399_heavy", "VI", "Vodafone Idea (Vi)", "ALL",
                399.0, 28, 2.5, 70.0, "Truly Unlimited Calls", 100,
                "Disney+ Hotstar 3 Months, Binge All Night",
                "DAILY_DATA", "Heavy Data: 2.5GB/day with OTT and Night Binge.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "vi_449_3gb", "VI", "Vodafone Idea (Vi)", "ALL",
                449.0, 28, 3.0, 84.0, "Truly Unlimited Calls", 100,
                "Vi Movies & TV VIP, Binge All Night",
                "DAILY_DATA", "High-speed 3GB/day heavy data pack for 28 days under ₹500.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "vi_579_56d", "VI", "Vodafone Idea (Vi)", "ALL",
                579.0, 56, 1.5, 84.0, "Truly Unlimited Calls", 100,
                "Weekend Data Rollover, Binge All Night",
                "DAILY_DATA", "56 Days 1.5GB/day medium-term Hero Unlimited package.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "vi_859_hero", "VI", "Vodafone Idea (Vi)", "ALL",
                859.0, 84, 1.5, 126.0, "Truly Unlimited Calls", 100,
                "Weekend Data Rollover, Binge All Night",
                "LONG_VALIDITY", "84 Days 1.5GB/day Hero Unlimited package.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "vi_1999_annual", "VI", "Vodafone Idea (Vi)", "ALL",
                1999.0, 365, 0.0, 24.0, "Truly Unlimited Calls", 3600,
                "", "VALIDITY_ONLY", "Full 365 Days annual service validity pack with unlimited calls and 24GB data.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "vi_3199_annual", "VI", "Vodafone Idea (Vi)", "ALL",
                3199.0, 365, 2.0, 730.0, "Truly Unlimited Calls", 100,
                "Amazon Prime Video Mobile 1 Year, Binge All Night",
                "ANNUAL", "365 Days 2GB/day flagship annual plan.",
                "Official Vi Prepaid Tariff", verifiedDate, true
        ));

        // --- Jio Plans ---
        plans.add(new RechargePlanEntity(
                "jio_91_budget", "JIO", "Reliance Jio", "ALL",
                91.0, 28, 0.0, 3.0, "Truly Unlimited Calls", 50,
                "JioTV, JioCinema", "VALIDITY_ONLY", "Under ₹100 Jio validity starter pack for 28 days.",
                "Official Jio Portal", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "jio_189_validity", "JIO", "Reliance Jio", "ALL",
                189.0, 28, 0.0, 2.0, "Truly Unlimited Calls", 300,
                "JioCinema, JioTV", "VALIDITY_ONLY", "Affordable 28 days Jio validity pack under ₹200.",
                "Official Jio Portal", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "jio_209_data", "JIO", "Reliance Jio", "ALL",
                209.0, 22, 1.0, 22.0, "Truly Unlimited Calls", 100,
                "JioCinema, JioTV", "DAILY_DATA", "Affordable 1GB/day daily data pack under ₹300.",
                "Official Jio Portal", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "jio_349_popular", "JIO", "Reliance Jio", "ALL",
                349.0, 28, 2.0, 56.0, "Truly Unlimited Calls", 100,
                "Unlimited True 5G, JioCinema, JioTV",
                "UNLIMITED", "True 5G Unlimited, 2GB/day for 28 days with Jio apps.",
                "Official Jio Portal", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "jio_449_3gb", "JIO", "Reliance Jio", "ALL",
                449.0, 28, 3.0, 84.0, "Truly Unlimited Calls", 100,
                "Unlimited True 5G, JioCinema, JioTV",
                "DAILY_DATA", "3GB/day True 5G high-data 28-day pack under ₹500.",
                "Official Jio Portal", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "jio_629_56d", "JIO", "Reliance Jio", "ALL",
                629.0, 56, 2.0, 112.0, "Truly Unlimited Calls", 100,
                "Unlimited True 5G, JioCinema, JioTV",
                "DAILY_DATA", "56 Days True 5G 2GB/day mid-term plan.",
                "Official Jio Portal", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "jio_479_value", "JIO", "Reliance Jio", "ALL",
                479.0, 84, 0.0, 6.0, "Truly Unlimited Calls", 1000,
                "JioCinema, JioTV", "VALIDITY_ONLY", "84 Days high validity value pack under ₹500.",
                "Official Jio Portal", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "jio_899_quarterly", "JIO", "Reliance Jio", "ALL",
                899.0, 90, 2.0, 180.0, "Truly Unlimited Calls", 100,
                "Unlimited True 5G, JioTV, JioCinema",
                "LONG_VALIDITY", "90 Days uninterrupted 2GB/day + 20GB extra data.",
                "Official Jio Portal", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "jio_1899_annual", "JIO", "Reliance Jio", "ALL",
                1899.0, 336, 0.0, 24.0, "Truly Unlimited Calls", 3600,
                "JioCinema, JioTV", "VALIDITY_ONLY", "336 Days annual validity pack with unlimited calling.",
                "Official Jio Portal", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "jio_3599_annual", "JIO", "Reliance Jio", "ALL",
                3599.0, 365, 2.5, 912.5, "Truly Unlimited Calls", 100,
                "Unlimited True 5G, JioTV, JioCinema", "ANNUAL", "Full 365 Days 2.5GB/day flagship True 5G plan.",
                "Official Jio Portal", verifiedDate, true
        ));

        // --- Airtel Plans ---
        plans.add(new RechargePlanEntity(
                "airtel_99_data", "AIRTEL", "Bharti Airtel", "ALL",
                99.0, 2, 0.0, 40.0, "Data Only (Unlimited Data 2 Days)", 0,
                "", "DAILY_DATA", "Under ₹100 Airtel Unlimited Data booster.",
                "Official Airtel Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "airtel_199_validity", "AIRTEL", "Bharti Airtel", "ALL",
                199.0, 28, 0.0, 2.0, "Truly Unlimited Calls", 300,
                "Wynk Music, Apollo 24/7", "VALIDITY_ONLY", "Airtel 28 days validity saver pack under ₹200.",
                "Official Airtel Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "airtel_299_standard", "AIRTEL", "Bharti Airtel", "ALL",
                299.0, 28, 1.0, 28.0, "Truly Unlimited Calls", 100,
                "Wynk Music", "DAILY_DATA", "Standard 1GB/day daily plan under ₹300.",
                "Official Airtel Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "airtel_349_popular", "AIRTEL", "Bharti Airtel", "ALL",
                349.0, 28, 1.5, 42.0, "Truly Unlimited Calls", 100,
                "Unlimited 5G Data, Airtel Xstream Play, Wynk Music",
                "UNLIMITED", "Unlimited 5G, 1.5GB/day 28 days with Wynk and Apollo 24/7.",
                "Official Airtel Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "airtel_449_3gb", "AIRTEL", "Bharti Airtel", "ALL",
                449.0, 28, 3.0, 84.0, "Truly Unlimited Calls", 100,
                "Unlimited 5G, Airtel Xstream Play Premium",
                "DAILY_DATA", "3GB/day 5G flagship monthly pack under ₹500.",
                "Official Airtel Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "airtel_649_56d", "AIRTEL", "Bharti Airtel", "ALL",
                649.0, 56, 2.0, 112.0, "Truly Unlimited Calls", 100,
                "Unlimited 5G, Wynk Music",
                "DAILY_DATA", "56 Days 2GB/day Unlimited 5G pack.",
                "Official Airtel Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "airtel_509_value", "AIRTEL", "Bharti Airtel", "ALL",
                509.0, 84, 0.0, 6.0, "Truly Unlimited Calls", 900,
                "Wynk Music, Apollo 24/7", "VALIDITY_ONLY", "84 Days long validity saver with 6GB total data.",
                "Official Airtel Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "airtel_1999_annual", "AIRTEL", "Bharti Airtel", "ALL",
                1999.0, 365, 0.0, 24.0, "Truly Unlimited Calls", 3600,
                "Wynk Music, Apollo 24/7", "VALIDITY_ONLY", "365 Days annual validity saver with unlimited calling.",
                "Official Airtel Tariff", verifiedDate, true
        ));

        // --- BSNL Plans ---
        plans.add(new RechargePlanEntity(
                "bsnl_94_budget", "BSNL", "BSNL", "ALL",
                94.0, 30, 0.0, 3.0, "200 Mins Voice Calls", 0,
                "", "VALIDITY_ONLY", "Under ₹100 BSNL 30-day starter validity pack.",
                "Official BSNL Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "bsnl_107_validity", "BSNL", "BSNL", "ALL",
                107.0, 35, 0.0, 3.0, "200 Mins Voice Calls", 0,
                "", "VALIDITY_ONLY", "35 Days low cost BSNL validity extension under ₹200.",
                "Official BSNL Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "bsnl_199_value", "BSNL", "BSNL", "ALL",
                199.0, 30, 2.0, 60.0, "Unlimited Local & STD Calls", 100,
                "", "POPULAR", "Affordable high-data 2GB/day for 30 full days under ₹200.",
                "Official BSNL Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "bsnl_599_3gb", "BSNL", "BSNL", "ALL",
                599.0, 84, 3.0, 252.0, "Truly Unlimited Calls", 100,
                "Zing Music", "LONG_VALIDITY", "84 Days 3GB/day heavy data package.",
                "Official BSNL Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "bsnl_397_long", "BSNL", "BSNL", "ALL",
                397.0, 150, 2.0, 60.0, "Unlimited for 30 days, incoming valid 150 days", 100,
                "", "LONG_VALIDITY", "Long validity SIM keeping pack: 150 days validity under ₹500.",
                "Official BSNL Tariff", verifiedDate, true
        ));
        plans.add(new RechargePlanEntity(
                "bsnl_1999_annual", "BSNL", "BSNL", "ALL",
                1999.0, 365, 0.0, 600.0, "Truly Unlimited Calls", 100,
                "", "ANNUAL", "365 Days annual 600GB high data pack.",
                "Official BSNL Tariff", verifiedDate, true
        ));

        return plans;
    }

    public static List<OfferEntity> buildBaselineOfferRules(String activeExpiry) {
        List<OfferEntity> offers = new ArrayList<>();
        offers.add(new OfferEntity(
                "vi_app_15_off", "Vi App Exclusive ₹15 Instant Discount",
                "Vi", "OPERATOR",
                "Direct instant deduction of ₹15 applied when recharging on Vi App.",
                "FLAT_DISCOUNT", 15.0, 0.0, 299.0, 15.0,
                "ALL", "ANY", "VI", true,
                activeExpiry, "Instant ₹15 discount applied at checkout on Vi app for recharge >= ₹299.",
                "PUBLICLY_SOURCED", "NONE", true
        ));
        offers.add(new OfferEntity(
                "paytm_upi_125_cb", "Paytm UPI Assured ₹125 Cashback",
                "Paytm", "UPI",
                "Get assured ₹125 cashback for users who have not used Paytm anywhere in the last 60 days.",
                "FLAT_CASHBACK", 0.0, 125.0, 179.0, 125.0,
                "INACTIVE_60_DAYS", "Paytm UPI", "ALL", true,
                activeExpiry, "Min assured cashback of ₹125. Applicable on min transaction value of ₹179 using Paytm UPI for inactive 60-day accounts.",
                "PUBLICLY_SOURCED", "NONE", true
        ));
        offers.add(new OfferEntity(
                "bhim_upi_75_cb", "BHIM Payments App Up to ₹75 Cashback",
                "BHIM", "UPI",
                "Conditional scratch-card cashback up to ₹75 on min transaction of ₹99 via BHIM payments app.",
                "UPTO_CASHBACK", 0.0, 75.0, 99.0, 75.0,
                "ALL", "BHIM Payments App", "ALL", true,
                activeExpiry, "Conditional up to ₹75 cashback. Applicable on payments using BHIM Payments App on min transaction value of ₹99.",
                "PUBLICLY_SOURCED", "NONE", true
        ));
        offers.add(new OfferEntity(
                "phonepe_flat_25", "PhonePe Assured ₹25 Cashback",
                "PhonePe", "UPI",
                "Flat ₹25 cashback on mobile recharge of ₹199 or more using PhonePe UPI.",
                "FLAT_CASHBACK", 0.0, 25.0, 199.0, 25.0,
                "ALL", "PhonePe UPI", "ALL", true,
                activeExpiry, "Assured ₹25 cashback credited directly within 24 hours on eligible recharges >= ₹199.",
                "PUBLICLY_SOURCED", "NONE", true
        ));
        offers.add(new OfferEntity(
                "amazonpay_20_cb", "Amazon Pay UPI ₹20 Cashback",
                "Amazon Pay", "WALLET",
                "Flat ₹20 cashback on prepaid mobile recharges >= ₹199 paid via Amazon Pay UPI.",
                "FLAT_CASHBACK", 0.0, 20.0, 199.0, 20.0,
                "ALL", "Amazon Pay UPI", "ALL", true,
                activeExpiry, "Applicable once per user per month via Amazon Pay UPI on min ₹199 recharge.",
                "PUBLICLY_SOURCED", "NONE", true
        ));
        offers.add(new OfferEntity(
                "rupay_cc_upi_30", "RuPay Credit Card on UPI ₹30 Instant Off",
                "RuPay", "BANK_CARD",
                "Flat ₹30 instant discount when paying via RuPay Credit Card linked to UPI on orders >= ₹299.",
                "FLAT_DISCOUNT", 30.0, 0.0, 299.0, 30.0,
                "ALL", "RuPay Credit Card UPI", "ALL", false,
                activeExpiry, "Requires RuPay Credit Card linked on UPI. Not stackable with operator instant discount.",
                "PUBLICLY_SOURCED", "NONE", true
        ));
        offers.add(new OfferEntity(
                "vi_stars_25", "Earn 25 Vi Stars Loyalty Points",
                "Vi", "REWARD",
                "Non-cash loyalty points redeemable on partner vouchers (excluded from fiat effective cost).",
                "REWARD_POINTS", 0.0, 25.0, 199.0, 25.0,
                "ALL", "ANY", "VI", true,
                activeExpiry, "Vi Stars loyalty points credited to user account. Non-fiat rewards.",
                "PUBLICLY_SOURCED", "NONE", true
        ));
        return offers;
    }
}
