package com.bestrecharge.app.ocr;

import android.graphics.Bitmap;

import com.bestrecharge.app.engine.CurrencyMath;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ScreenshotOcrManager provides F-Droid compliant, zero-proprietary-SDK
 * offer text analysis and assisted screenshot inspection.
 *
 * Notice: Because proprietary Google Play Services / ML Kit vision binaries are
 * excluded for 100% open-source F-Droid compliance, processScreenshot() honestly
 * reports image dimensions and prompts assisted text entry/clipboard paste rather
 * than fabricating nonexistent offer text from raw pixels.
 */
public class ScreenshotOcrManager {

    public interface OcrCallback {
        void onSuccess(ParsedOffer parsedOffer, String rawText);
        void onManualTextRequired(int width, int height, String explanation);
        void onError(Exception e);
    }

    /**
     * Validates an imported screenshot bitmap cleanly without fabricating unavailable OCR text.
     */
    public static void processScreenshot(Bitmap bitmap, OcrCallback callback) {
        if (callback == null) return;
        if (bitmap == null) {
            callback.onError(new IllegalArgumentException("Bitmap cannot be null"));
            return;
        }

        try {
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            if (width <= 0 || height <= 0) {
                callback.onError(new IllegalArgumentException("Invalid image dimensions"));
                return;
            }
            String guidance = "Screenshot loaded (" + width + "×" + height + "px). " +
                    "On-device proprietary ML vision is excluded for F-Droid compliance. " +
                    "Paste or type the promotional text visible above to auto-parse cashback rules, " +
                    "or use Guided Provider Inspection for automatic UI text extraction.";
            callback.onManualTextRequired(width, height, guidance);
        } catch (Exception e) {
            callback.onError(e);
        }
    }

    public static ParsedOffer parseExtractedText(String rawText) {
        if (rawText == null) return new ParsedOffer();
        ParsedOffer offer = new ParsedOffer();
        offer.termsAndConditions = rawText;

        String text = rawText.replace("\n", " ").replace("₹", " Rs ").replace("Rs.", " Rs ");
        String textLower = text.toLowerCase();

        // 1. Provider & Payment Method
        if (textLower.contains("paytm")) {
            offer.provider = "Paytm";
            offer.paymentMethodRequired = "Paytm UPI";
        } else if (textLower.contains("bhim")) {
            offer.provider = "BHIM";
            offer.paymentMethodRequired = "BHIM Payments App";
        } else if (textLower.contains("phonepe")) {
            offer.provider = "PhonePe";
            offer.paymentMethodRequired = "PhonePe UPI";
        } else if (textLower.contains("google pay") || textLower.contains("gpay")) {
            offer.provider = "Google Pay";
            offer.paymentMethodRequired = "Google Pay UPI";
        } else if (textLower.contains("amazon pay")) {
            offer.provider = "Amazon Pay";
            offer.paymentMethodRequired = "Amazon Pay UPI";
        } else if (textLower.contains("rupay") || textLower.contains("hdfc") || textLower.contains("icici") || textLower.contains("sbi")) {
            offer.provider = textLower.contains("rupay") ? "RuPay" : "Bank Card";
            offer.category = "BANK_CARD";
            offer.paymentMethodRequired = offer.provider;
        } else if (textLower.contains("vi upi") || textLower.contains("app exclusive") || textLower.contains("saved rs 15") || textLower.contains("saved ₹15")) {
            offer.provider = "Vi";
            offer.category = "OPERATOR";
        }

        // 2. Instant Discount
        Pattern savePattern = Pattern.compile("(?:saved|save|off|discount)\\s*(?:of|up to)?\\s*(?:rs|rs\\.)?\\s*(\\d+)");
        Matcher saveMatcher = savePattern.matcher(textLower);
        if (saveMatcher.find()) {
            try {
                offer.discountAmount = Double.parseDouble(saveMatcher.group(1));
                offer.discountType = "FLAT_DISCOUNT";
            } catch (Exception ignored) {}
        }

        // 3. Cashback Amount
        Pattern cbPattern = Pattern.compile("(?:cashback|cash back)[^\\d]{0,20}(?:rs|rs\\.)?\\s*(\\d+)");
        Matcher cbMatcher = cbPattern.matcher(textLower);
        if (cbMatcher.find()) {
            try {
                offer.cashbackAmount = Double.parseDouble(cbMatcher.group(1));
            } catch (Exception ignored) {}
        } else {
            Pattern cbAltPattern = Pattern.compile("(?:rs|rs\\.)?\\s*(\\d+)\\s*(?:cashback|cash back)");
            Matcher cbAltMatcher = cbAltPattern.matcher(textLower);
            if (cbAltMatcher.find()) {
                try {
                    offer.cashbackAmount = Double.parseDouble(cbAltMatcher.group(1));
                } catch (Exception ignored) {}
            }
        }

        // 4. Minimum Transaction Value
        Pattern minPattern = Pattern.compile("(?:transaction|txn|order|value)[^\\d]{0,25}(?:rs|rs\\.?|₹)?\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
        Matcher minMatcher = minPattern.matcher(textLower);
        if (minMatcher.find()) {
            try {
                offer.minTransactionAmount = Double.parseDouble(minMatcher.group(1));
            } catch (Exception ignored) {}
        }

        // 5. Discount Type (Upto vs Flat)
        if (textLower.contains("upto") || textLower.contains("up to") || textLower.contains("scratch card")) {
            offer.discountType = "UPTO_CASHBACK";
        } else if (offer.cashbackAmount > 0 && (offer.discountType == null || offer.discountType.isEmpty())) {
            offer.discountType = "FLAT_CASHBACK";
        }

        // 6. User Eligibility
        if (textLower.contains("first time") || textLower.contains("new user")) {
            offer.userEligibility = "NEW_USER";
        } else if (textLower.contains("inactive") || textLower.contains("dormant") || textLower.contains("60 days") || textLower.contains("60_days")) {
            offer.userEligibility = "INACTIVE_60_DAYS";
        } else {
            offer.userEligibility = "ALL";
        }

        // 7. Title and Category
        if (offer.category == null) {
            offer.category = "UPI";
        }

        if (offer.discountAmount > 0) {
            offer.title = offer.provider + " Flat ₹" + (int) offer.discountAmount + " Instant Off";
        } else if (offer.cashbackAmount > 0) {
            String prefix = "UPTO_CASHBACK".equals(offer.discountType) ? " Up to ₹" : " Assured ₹";
            offer.title = offer.provider + prefix + (int) offer.cashbackAmount + " Cashback";
        } else {
            offer.title = offer.provider + " Promotional Recharge Offer";
        }

        offer.expiryDate = CurrencyMath.defaultActiveExpiryDate();
        return offer;
    }
}
