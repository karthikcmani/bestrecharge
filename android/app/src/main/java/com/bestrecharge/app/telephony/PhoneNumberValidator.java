package com.bestrecharge.app.telephony;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber;

import java.util.Locale;

/**
 * Open-source libphonenumber wrapper for country-code-aware mobile number validation
 * and formatting. Never fabricates missing digits.
 */
public final class PhoneNumberValidator {

    private static final PhoneNumberUtil PHONE_UTIL = PhoneNumberUtil.getInstance();

    public static class ValidationResult {
        public final boolean isValid;
        public final String regionCode;
        public final String countryCallingCode;
        public final String nationalNumber;
        public final String formattedE164;
        public final String formattedNational;
        public final String errorReason;

        public ValidationResult(boolean isValid, String regionCode, String countryCallingCode,
                                String nationalNumber, String formattedE164,
                                String formattedNational, String errorReason) {
            this.isValid = isValid;
            this.regionCode = regionCode;
            this.countryCallingCode = countryCallingCode;
            this.nationalNumber = nationalNumber;
            this.formattedE164 = formattedE164;
            this.formattedNational = formattedNational;
            this.errorReason = errorReason;
        }
    }

    private PhoneNumberValidator() {}

    public static ValidationResult validate(String rawNumber, String defaultRegionIso) {
        if (rawNumber == null || rawNumber.trim().isEmpty()) {
            return new ValidationResult(false, "", "", "", "", "", "Phone number is empty");
        }
        String region = (defaultRegionIso == null || defaultRegionIso.trim().isEmpty())
                ? "IN" : defaultRegionIso.trim().toUpperCase(Locale.US);

        try {
            Phonenumber.PhoneNumber parsed = PHONE_UTIL.parse(rawNumber.trim(), region);
            boolean valid = PHONE_UTIL.isValidNumber(parsed);
            if (!valid) {
                return new ValidationResult(false, region, String.valueOf(parsed.getCountryCode()),
                        String.valueOf(parsed.getNationalNumber()), "", "", "Invalid mobile number for " + region);
            }
            String resolvedRegion = PHONE_UTIL.getRegionCodeForNumber(parsed);
            if (resolvedRegion == null) resolvedRegion = region;
            String e164 = PHONE_UTIL.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
            String national = String.valueOf(parsed.getNationalNumber());
            String formattedNat = PHONE_UTIL.format(parsed, PhoneNumberUtil.PhoneNumberFormat.NATIONAL);

            return new ValidationResult(
                    true,
                    resolvedRegion,
                    String.valueOf(parsed.getCountryCode()),
                    national,
                    e164,
                    formattedNat,
                    null
            );
        } catch (NumberParseException e) {
            return new ValidationResult(false, region, "", "", "", "", "Malformed phone number");
        }
    }

    public static String extractValidNationalNumber(String rawNumber, String countryIso) {
        ValidationResult res = validate(rawNumber, countryIso);
        return res.isValid ? res.nationalNumber : "";
    }
}
