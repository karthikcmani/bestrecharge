package com.bestrecharge.app.data.local;

/**
 * Canonical provenance, verification, validity, and SIM source status constants (Parts 2 & 6).
 */
public final class DataStatuses {

    private DataStatuses() {}

    // Verification statuses for Plans & Offers
    public static final String VERIFIED = "VERIFIED";
    public static final String USER_PROVIDED = "USER PROVIDED";
    public static final String EXTRACTED_UNVERIFIED = "EXTRACTED BUT UNVERIFIED";
    public static final String EXPIRED = "EXPIRED";
    public static final String NOT_AVAILABLE = "NOT AVAILABLE";

    // Validity statuses
    public static final String VALIDITY_ACTIVE = "ACTIVE";
    public static final String VALIDITY_EXPIRED = "EXPIRED";
    public static final String VALIDITY_NOT_AVAILABLE = "NOT AVAILABLE";

    // Mobile number / SIM source indicators (Part 2)
    public static final String SOURCE_AUTO_DETECTED = "AUTO-DETECTED";
    public static final String SOURCE_USER_ENTERED = "USER-ENTERED";
    public static final String SOURCE_NOT_AVAILABLE = "NOT AVAILABLE";
    public static final String SOURCE_USER_VERIFIED = "USER VERIFIED";
}
