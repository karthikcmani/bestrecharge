package com.bestrecharge.app.inspection;

import com.bestrecharge.app.data.local.DataStatuses;
import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;
import com.bestrecharge.app.engine.CurrencyMath;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ProviderOfferParser extracts structured RechargePlanEntity and OfferEntity records strictly
 * from explicit text/numbers observed on screen.
 *
 * Zero-Fabrication Guarantees (Part 6):
 * - Uses strict word-boundary matching (\b) so words like "credited" never falsely match "Cred".
 * - Never invents default ₹ amounts (e.g. ₹20/₹25/₹125) when no amount exists in card text.
 * - Attaches source, timestamp, extraction confidence, and EXTRACTED_UNVERIFIED verification status.
 */
public class ProviderOfferParser {

    private static final Pattern PRICE_PATTERN = Pattern.compile("(?:₹|rs\\.?)\\s*(\\d{2,4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern VALIDITY_PATTERN = Pattern.compile("(\\d{1,3})\\s*(?:days|day)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATA_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:gb/day|gb\\s*per\\s*day|gb)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern CASHBACK_PATTERN = Pattern.compile("(?:cashback|cash back)(?:\\s*(?:of|up to|upto|:)?\\s*(?:₹|rs\\.?)\\s*(\\d+))", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALT_CASHBACK_PATTERN = Pattern.compile("(?:₹|rs\\.?)\\s*(\\d+)\\s*(?:assured\\s*)?(?:cashback|cash back)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MIN_TXN_PATTERN = Pattern.compile("(?:min(?:imum)?\\s*(?:transaction|txn|order|value|recharge)?)[^\\d]{0,25}(?:₹|rs\\.?)\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern DISCOUNT_PATTERN = Pattern.compile("(?:save|off|discount|instant discount)[^\\d]{0,15}(?:₹|rs\\.?)\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALT_DISCOUNT_PATTERN = Pattern.compile("(?:₹|rs\\.?)\\s*(\\d+)\\s*(?:off|discount|instant discount|savings)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAYABLE_PATTERN = Pattern.compile("(?:amount payable|payable)\\s*(?:₹|rs\\.?)\\s*(\\d+)\\s*(?:₹|rs\\.?)\\s*(\\d+)", Pattern.CASE_INSENSITIVE);

    private static final Pattern COUPON_EXPLICIT_PATTERN = Pattern.compile("(?:use\\s+code|coupon\\s*code|promo\\s*code|voucher|coupon|code)[:\\s]+([A-Za-z0-9]{4,15})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern COUPON_APPLY_PATTERN = Pattern.compile("\\b([A-Z0-9]{4,15})\\s+(?:apply|applied)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern APPLY_COUPON_PATTERN = Pattern.compile("\\bapply\\s+([A-Z0-9]{4,15})\\b", Pattern.CASE_INSENSITIVE);

    private static final Map<String, Pattern> PAYMENT_PROVIDER_PATTERNS = new HashMap<>();
    private static final Map<String, Pattern> BANK_PROVIDER_PATTERNS = new HashMap<>();

    static {
        addWordPattern(PAYMENT_PROVIDER_PATTERNS, "Paytm", "\\bpaytm\\b");
        addWordPattern(PAYMENT_PROVIDER_PATTERNS, "BHIM", "\\bbhim\\b");
        addWordPattern(PAYMENT_PROVIDER_PATTERNS, "PhonePe", "\\bphonepe\\b");
        addWordPattern(PAYMENT_PROVIDER_PATTERNS, "Google Pay", "\\b(?:google pay|gpay)\\b");
        addWordPattern(PAYMENT_PROVIDER_PATTERNS, "Amazon Pay", "\\bamazon pay\\b");
        addWordPattern(PAYMENT_PROVIDER_PATTERNS, "CRED", "\\bcred(?:\\s+pay|\\s+upi)?\\b(?!ited|it\\b)");
        addWordPattern(PAYMENT_PROVIDER_PATTERNS, "MobiKwik", "\\bmobikwik\\b");
        addWordPattern(PAYMENT_PROVIDER_PATTERNS, "Vi UPI", "\\bvi upi\\b");
        addWordPattern(PAYMENT_PROVIDER_PATTERNS, "JioPay", "\\bjiopay\\b");
        addWordPattern(PAYMENT_PROVIDER_PATTERNS, "Airtel Payments Bank", "\\bairtel payments bank\\b");

        addWordPattern(BANK_PROVIDER_PATTERNS, "HDFC Bank", "\\bhdfc\\b");
        addWordPattern(BANK_PROVIDER_PATTERNS, "ICICI Bank", "\\bicici\\b");
        addWordPattern(BANK_PROVIDER_PATTERNS, "SBI", "\\bsbi\\b");
        addWordPattern(BANK_PROVIDER_PATTERNS, "Axis Bank", "\\baxis bank\\b");
        addWordPattern(BANK_PROVIDER_PATTERNS, "Kotak", "\\bkotak\\b");
        addWordPattern(BANK_PROVIDER_PATTERNS, "RuPay", "\\brupay\\b");
    }

    private static void addWordPattern(Map<String, Pattern> map, String name, String regex) {
        map.put(name, Pattern.compile(regex, Pattern.CASE_INSENSITIVE));
    }

    public static List<RechargePlanEntity> extractPlans(AccessibilityNodeExtractor.ScreenSnapshot snapshot, String operatorCode) {
        List<RechargePlanEntity> plans = new ArrayList<>();
        if (snapshot == null) return plans;

        String op = operatorCode != null ? operatorCode.toUpperCase(Locale.US) : "UNKNOWN";
        String opName = mapOpFullName(op);
        String nowTs = currentIsoTimestamp();
        String today = CurrencyMath.todayIsoDate();
        List<String> texts = snapshot.getAllVisibleTexts();
        Set<String> seenPlanIds = new HashSet<>();

        for (int i = 0; i < texts.size(); i++) {
            String line = texts.get(i);
            String lowerLine = line.toLowerCase(Locale.US);
            if (lowerLine.contains("wallet balance") || lowerLine.contains("current balance")
                    || lowerLine.contains("available balance")) {
                continue;
            }
            Matcher priceMatcher = PRICE_PATTERN.matcher(line);
            if (priceMatcher.find()) {
                try {
                    double price = Double.parseDouble(priceMatcher.group(1));
                    if (price < 10 || price > 10000) continue;

                    int validityDays = 0;
                    double dailyData = 0.0;
                    double totalData = 0.0;
                    String voice = "Not specified on card";
                    StringBuilder descBuilder = new StringBuilder(line);

                    for (int j = i; j < Math.min(texts.size(), i + 6); j++) {
                        String ctx = texts.get(j);
                        if (j > i && PRICE_PATTERN.matcher(ctx).find() && VALIDITY_PATTERN.matcher(ctx).find()) {
                            break;
                        }
                        if (j > i) descBuilder.append(" • ").append(ctx);

                        if (validityDays == 0) {
                            Matcher valMatcher = VALIDITY_PATTERN.matcher(ctx);
                            if (valMatcher.find()) {
                                validityDays = Integer.parseInt(valMatcher.group(1));
                            }
                        }
                        Matcher dataMatcher = DATA_PATTERN.matcher(ctx);
                        if (dataMatcher.find()) {
                            double data = Double.parseDouble(dataMatcher.group(1));
                            if (ctx.toLowerCase(Locale.US).contains("gb/day") || ctx.toLowerCase(Locale.US).contains("per day")) {
                                dailyData = data;
                            } else if (totalData == 0.0) {
                                totalData = data;
                            }
                        }
                        if (ctx.toLowerCase(Locale.US).contains("unlimited calls")) {
                            voice = "Truly Unlimited";
                        }
                    }

                    // Require genuine validity days when parsing from screen to avoid treating wallet balances as plans
                    if (validityDays <= 0) continue;

                    String planCategory = dailyData > 0 ? "DAILY_DATA" : (validityDays >= 84 ? "LONG_VALIDITY" : "VALIDITY_ONLY");
                    String planId = op.toLowerCase(Locale.US) + "_insp_" + (int) price + "_" + validityDays + "d";

                    if (!seenPlanIds.contains(planId)) {
                        seenPlanIds.add(planId);
                        double confidence = (dailyData > 0 || totalData > 0) ? 0.90 : 0.78;
                        RechargePlanEntity plan = new RechargePlanEntity(
                                planId,
                                op,
                                opName,
                                "ALL",
                                price,
                                validityDays,
                                dailyData,
                                dailyData > 0 ? (dailyData * validityDays) : totalData,
                                voice,
                                100,
                                "",
                                planCategory,
                                descBuilder.toString(),
                                opName + " App (Guided Inspection)",
                                today,
                                true,
                                nowTs,
                                DataStatuses.EXTRACTED_UNVERIFIED,
                                DataStatuses.VALIDITY_ACTIVE,
                                confidence
                        );
                        plans.add(plan);
                    }
                } catch (Exception ignored) {}
            }
        }
        return plans;
    }

    public static List<OfferEntity> extractOffers(AccessibilityNodeExtractor.ScreenSnapshot snapshot, String operatorCode) {
        List<OfferEntity> offers = new ArrayList<>();
        if (snapshot == null) return offers;

        String op = operatorCode != null ? operatorCode.toUpperCase(Locale.US) : "UNKNOWN";
        Set<String> seenSigs = new HashSet<>();

        List<List<AccessibilityNodeExtractor.ExtractedElement>> cardClusters = clusterElementsByCards(snapshot);
        for (List<AccessibilityNodeExtractor.ExtractedElement> cluster : cardClusters) {
            OfferEntity offer = parseOfferFromCluster(cluster, op);
            if (offer != null) {
                String sig = offer.provider + "_" + (int) offer.discountAmount + "_" + (int) offer.cashbackAmount;
                if (!seenSigs.contains(sig)) {
                    seenSigs.add(sig);
                    offers.add(offer);
                }
            }
        }

        // Fallback single-text scan when card coordinates aren't populated (e.g. unit test snapshots or flat containers)
        if (offers.isEmpty()) {
            String fullText = String.join("\n", snapshot.getAllVisibleTexts());
            for (Map.Entry<String, Pattern> entry : PAYMENT_PROVIDER_PATTERNS.entrySet()) {
                if (entry.getValue().matcher(fullText).find()) {
                    OfferEntity offer = parseOfferForProvider(entry.getKey(), fullText, op, "UPI");
                    if (offer != null) {
                        String sig = offer.provider + "_" + (int) offer.discountAmount + "_" + (int) offer.cashbackAmount;
                        if (seenSigs.add(sig)) offers.add(offer);
                    }
                }
            }
            for (Map.Entry<String, Pattern> entry : BANK_PROVIDER_PATTERNS.entrySet()) {
                if (entry.getValue().matcher(fullText).find()) {
                    OfferEntity offer = parseOfferForProvider(entry.getKey(), fullText, op, "BANK_CARD");
                    if (offer != null) {
                        String sig = offer.provider + "_" + (int) offer.discountAmount + "_" + (int) offer.cashbackAmount;
                        if (seenSigs.add(sig)) offers.add(offer);
                    }
                }
            }
            extractCouponsFromText(fullText, op, offers, seenSigs);
        }

        return offers;
    }

    private static List<List<AccessibilityNodeExtractor.ExtractedElement>> clusterElementsByCards(
            AccessibilityNodeExtractor.ScreenSnapshot snapshot
    ) {
        List<List<AccessibilityNodeExtractor.ExtractedElement>> clusters = new ArrayList<>();
        if (snapshot.elements.isEmpty()) return clusters;

        List<AccessibilityNodeExtractor.ExtractedElement> sorted = new ArrayList<>(snapshot.elements);
        Collections.sort(sorted, Comparator.comparingInt(a -> a.top));

        List<AccessibilityNodeExtractor.ExtractedElement> currentCluster = new ArrayList<>();
        int clusterTop = -1;

        for (AccessibilityNodeExtractor.ExtractedElement elem : sorted) {
            if (elem.getEffectiveLabel().isEmpty()) continue;
            if (currentCluster.isEmpty()) {
                currentCluster.add(elem);
                clusterTop = elem.top;
            } else if (Math.abs(elem.top - clusterTop) < 280) {
                currentCluster.add(elem);
            } else {
                clusters.add(new ArrayList<>(currentCluster));
                currentCluster.clear();
                currentCluster.add(elem);
                clusterTop = elem.top;
            }
        }
        if (!currentCluster.isEmpty()) clusters.add(currentCluster);
        return clusters;
    }

    private static OfferEntity parseOfferFromCluster(List<AccessibilityNodeExtractor.ExtractedElement> cluster, String operatorCode) {
        StringBuilder sb = new StringBuilder();
        for (AccessibilityNodeExtractor.ExtractedElement e : cluster) {
            sb.append(e.getEffectiveLabel()).append(" ");
        }
        String cardText = sb.toString().trim();
        if (cardText.length() < 6) return null;

        // 1. Explicit Coupon extraction
        Matcher couponMatcher = findFirstCouponMatcher(cardText);
        if (couponMatcher != null) {
            String code = couponMatcher.group(1).toUpperCase(Locale.US);
            if (!isIgnoredWord(code)) {
                double discount = extractDiscountStrict(cardText);
                double cashback = extractCashbackStrict(cardText);
                if (discount <= 0 && cashback <= 0) {
                    return null; // Never fabricate ₹15 when coupon value isn't explicitly readable
                }
                double minTxn = extractMinTxnStrict(cardText);
                return new OfferEntity(
                        "insp_cpn_" + code.toLowerCase(Locale.US) + "_" + (int) Math.max(discount, cashback),
                        "Coupon " + code + (discount > 0 ? " (₹" + (int) discount + " Off)" : " (₹" + (int) cashback + " Cashback)"),
                        "Coupon: " + code,
                        "COUPON_CODE",
                        "Extracted coupon " + code + " from " + operatorCode + " screen.",
                        discount > 0 ? "OPERATOR_INSTANT" : "FLAT_CASHBACK",
                        discount,
                        cashback,
                        minTxn,
                        cashback,
                        "ALL",
                        code,
                        operatorCode,
                        true,
                        CurrencyMath.defaultActiveExpiryDate(),
                        cardText,
                        DataStatuses.EXTRACTED_UNVERIFIED,
                        "NONE",
                        true,
                        operatorCode + " App (Guided Inspection)",
                        currentIsoTimestamp(),
                        DataStatuses.VALIDITY_ACTIVE,
                        0.82
                );
            }
        }

        // 2. Payment App offers (word-boundary matched)
        for (Map.Entry<String, Pattern> entry : PAYMENT_PROVIDER_PATTERNS.entrySet()) {
            if (entry.getValue().matcher(cardText).find()) {
                OfferEntity o = parseOfferForProvider(entry.getKey(), cardText, operatorCode, "UPI");
                if (o != null) return o;
            }
        }

        // 3. Bank / Card offers
        for (Map.Entry<String, Pattern> entry : BANK_PROVIDER_PATTERNS.entrySet()) {
            if (entry.getValue().matcher(cardText).find()) {
                OfferEntity o = parseOfferForProvider(entry.getKey(), cardText, operatorCode, "BANK_CARD");
                if (o != null) return o;
            }
        }

        // 4. Explicit Payable strike-through discount (e.g., Amount Payable ₹349 -> ₹334)
        Matcher payableMatcher = PAYABLE_PATTERN.matcher(cardText);
        if (payableMatcher.find()) {
            try {
                double orig = Double.parseDouble(payableMatcher.group(1));
                double pay = Double.parseDouble(payableMatcher.group(2));
                double diff = orig - pay;
                if (diff > 0 && diff < orig) {
                    return new OfferEntity(
                            "insp_op_disc_" + (int) diff,
                            operatorCode + " App ₹" + (int) diff + " Instant Discount",
                            operatorCode,
                            "OPERATOR",
                            "Extracted checkout price reduction on " + operatorCode + " App.",
                            "FLAT_DISCOUNT",
                            diff,
                            0.0,
                            orig,
                            diff,
                            "ALL",
                            operatorCode + " App",
                            operatorCode,
                            true,
                            CurrencyMath.defaultActiveExpiryDate(),
                            cardText,
                            DataStatuses.EXTRACTED_UNVERIFIED,
                            "NONE",
                            true,
                            operatorCode + " App (Checkout Screen)",
                            currentIsoTimestamp(),
                            DataStatuses.VALIDITY_ACTIVE,
                            0.92
                    );
                }
            } catch (Exception ignored) {}
        }

        return null;
    }

    private static OfferEntity parseOfferForProvider(String provider, String text, String operatorCode, String category) {
        double cashback = extractCashbackStrict(text);
        double discount = extractDiscountStrict(text);

        // ZERO FABRICATION: if no actual discount/cashback number appeared in the screen text, reject!
        if (cashback <= 0 && discount <= 0) {
            return null;
        }

        double minTxn = extractMinTxnStrict(text);
        String lower = text.toLowerCase(Locale.US);
        boolean isUpto = lower.contains("upto") || lower.contains("up to") || lower.contains("scratch card");

        String discountType;
        if (discount > 0) {
            discountType = "FLAT_DISCOUNT";
        } else {
            discountType = isUpto ? "UPTO_CASHBACK" : "FLAT_CASHBACK";
        }

        String eligibility = "ALL";
        if (lower.contains("60 days") || lower.contains("not used paytm") || lower.contains("inactive")) {
            eligibility = "INACTIVE_60_DAYS";
        } else if (lower.contains("first time") || lower.contains("new user") || lower.contains("first transaction")) {
            eligibility = "NEW_USER";
        }

        String offerId = "insp_" + provider.toLowerCase(Locale.US).replace(" ", "_") + "_" + (int) (cashback > 0 ? cashback : discount);
        String title = provider + (discount > 0
                ? " Flat ₹" + (int) discount + " Off"
                : (isUpto ? " Up to ₹" : " ₹") + (int) cashback + " Cashback");

        double confidence = minTxn > 0 ? 0.88 : 0.72;

        return new OfferEntity(
                offerId,
                title,
                provider,
                category,
                "Extracted from " + operatorCode + " app screen (tap to inspect terms).",
                discountType,
                discount,
                cashback,
                minTxn,
                cashback > 0 ? cashback : discount,
                eligibility,
                provider + ("BANK_CARD".equals(category) ? " Card" : " UPI"),
                operatorCode,
                true,
                CurrencyMath.defaultActiveExpiryDate(),
                text,
                DataStatuses.EXTRACTED_UNVERIFIED,
                "NONE",
                true,
                operatorCode + " App (Guided Inspection)",
                currentIsoTimestamp(),
                DataStatuses.VALIDITY_ACTIVE,
                confidence
        );
    }

    private static void extractCouponsFromText(String text, String operatorCode, List<OfferEntity> offers, Set<String> seenSigs) {
        Matcher m = findFirstCouponMatcher(text);
        if (m != null) {
            String code = m.group(1).toUpperCase(Locale.US);
            double discount = extractDiscountStrict(text);
            double cashback = extractCashbackStrict(text);
            if (!isIgnoredWord(code) && (discount > 0 || cashback > 0)) {
                double minTxn = extractMinTxnStrict(text);
                String sig = "Coupon: " + code + "_" + (int) discount + "_" + (int) cashback;
                if (seenSigs.add(sig)) {
                    offers.add(new OfferEntity(
                            "insp_cpn_" + code.toLowerCase(Locale.US) + "_" + (int) Math.max(discount, cashback),
                            "Coupon " + code + " (Flat ₹" + (int) Math.max(discount, cashback) + " Off)",
                            "Coupon: " + code,
                            "COUPON_CODE",
                            "Use code " + code + " during recharge checkout.",
                            discount > 0 ? "OPERATOR_INSTANT" : "FLAT_CASHBACK",
                            discount,
                            cashback,
                            minTxn,
                            Math.max(discount, cashback),
                            "ALL",
                            code,
                            operatorCode,
                            true,
                            CurrencyMath.defaultActiveExpiryDate(),
                            text,
                            DataStatuses.EXTRACTED_UNVERIFIED,
                            "NONE",
                            true,
                            operatorCode + " App (Guided Inspection)",
                            currentIsoTimestamp(),
                            DataStatuses.VALIDITY_ACTIVE,
                            0.80
                    ));
                }
            }
        }
    }

    private static Matcher findFirstCouponMatcher(String text) {
        Matcher m = COUPON_EXPLICIT_PATTERN.matcher(text);
        if (m.find()) return m;
        m = COUPON_APPLY_PATTERN.matcher(text);
        if (m.find()) return m;
        m = APPLY_COUPON_PATTERN.matcher(text);
        if (m.find()) return m;
        return null;
    }

    private static boolean isIgnoredWord(String code) {
        return code.length() < 4 || code.equals("TERMS") || code.equals("CLOSE")
                || code.equals("OFFER") || code.equals("COUPON") || code.equals("APPLY");
    }

    private static double extractCashbackStrict(String text) {
        Matcher cbAlt = ALT_CASHBACK_PATTERN.matcher(text);
        if (cbAlt.find()) {
            try { return Double.parseDouble(cbAlt.group(1)); } catch (Exception ignored) {}
        }
        Matcher cb = CASHBACK_PATTERN.matcher(text);
        if (cb.find()) {
            try { return Double.parseDouble(cb.group(1)); } catch (Exception ignored) {}
        }
        return 0.0;
    }

    private static double extractDiscountStrict(String text) {
        Matcher altDisc = ALT_DISCOUNT_PATTERN.matcher(text);
        if (altDisc.find()) {
            try { return Double.parseDouble(altDisc.group(1)); } catch (Exception ignored) {}
        }
        Matcher disc = DISCOUNT_PATTERN.matcher(text);
        if (disc.find()) {
            try { return Double.parseDouble(disc.group(1)); } catch (Exception ignored) {}
        }
        return 0.0;
    }

    private static double extractMinTxnStrict(String text) {
        Matcher minM = MIN_TXN_PATTERN.matcher(text);
        if (minM.find()) {
            try { return Double.parseDouble(minM.group(1)); } catch (Exception ignored) {}
        }
        return 0.0;
    }

    private static String mapOpFullName(String op) {
        if ("JIO".equalsIgnoreCase(op)) return "Reliance Jio";
        if ("AIRTEL".equalsIgnoreCase(op)) return "Bharti Airtel";
        if ("BSNL".equalsIgnoreCase(op)) return "BSNL";
        if ("VI".equalsIgnoreCase(op)) return "Vodafone Idea (Vi)";
        return op;
    }

    private static String currentIsoTimestamp() {
        return LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }
}
