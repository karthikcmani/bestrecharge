package com.bestrecharge.app.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * CurrencyMath provides deterministic, decimal-safe INR currency calculations
 * using BigDecimal (RoundingMode.HALF_UP) and calendar-safe ISO-8601 expiry helpers.
 */
public final class CurrencyMath {

    private static final int SCALE = 2;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);

    private CurrencyMath() {}

    public static BigDecimal of(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return ZERO;
        }
        return BigDecimal.valueOf(value).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal add(BigDecimal a, BigDecimal b) {
        BigDecimal left = a != null ? a : ZERO;
        BigDecimal right = b != null ? b : ZERO;
        return left.add(right).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal sub(BigDecimal a, BigDecimal b) {
        BigDecimal left = a != null ? a : ZERO;
        BigDecimal right = b != null ? b : ZERO;
        return left.subtract(right).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal nonNegativeSub(double a, double b) {
        BigDecimal res = sub(of(a), of(b));
        return res.compareTo(BigDecimal.ZERO) < 0 ? ZERO : res;
    }

    public static BigDecimal min(BigDecimal a, BigDecimal b) {
        if (a == null) return b != null ? b : ZERO;
        if (b == null) return a;
        return a.compareTo(b) <= 0 ? a : b;
    }

    public static BigDecimal maxZero(BigDecimal val) {
        if (val == null || val.compareTo(BigDecimal.ZERO) < 0) {
            return ZERO;
        }
        return val.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static double divPerDay(double totalAmount, int validityDays) {
        int days = validityDays > 0 ? validityDays : 1;
        return of(totalAmount)
                .divide(BigDecimal.valueOf(days), SCALE, RoundingMode.HALF_UP)
                .doubleValue();
    }

    public static double round2(double value) {
        return of(value).doubleValue();
    }

    public static double round2(BigDecimal value) {
        return (value != null ? value.setScale(SCALE, RoundingMode.HALF_UP) : ZERO).doubleValue();
    }

    /**
     * Calendar-safe ISO date expiry check (YYYY-MM-DD). An offer expiring today is still active.
     */
    public static boolean isDateExpired(String expiryDate) {
        if (expiryDate == null || expiryDate.trim().isEmpty()) {
            return false;
        }
        try {
            LocalDate expiry = LocalDate.parse(expiryDate.trim());
            return expiry.isBefore(LocalDate.now());
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /**
     * Dynamic default active expiry date (+30 days from today) for newly parsed/seeded offers.
     */
    public static String defaultActiveExpiryDate() {
        return LocalDate.now().plusDays(30).toString();
    }

    public static String todayIsoDate() {
        return LocalDate.now().toString();
    }
}
