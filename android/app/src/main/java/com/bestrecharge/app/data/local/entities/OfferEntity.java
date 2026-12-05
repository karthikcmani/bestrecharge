package com.bestrecharge.app.data.local.entities;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.bestrecharge.app.data.local.DataStatuses;

@Entity(tableName = "offers")
public class OfferEntity {
    @PrimaryKey
    @NonNull
    public String id;
    public String title;
    public String provider;             // Vi, Paytm, BHIM, PhonePe, Google Pay
    public String category;             // OPERATOR, UPI, WALLET, BANK_CARD, REWARD, COUPON_CODE
    public String description;
    public String discountType;         // FLAT_DISCOUNT, FLAT_CASHBACK, UPTO_CASHBACK, REWARD_POINTS
    public double discountAmount;       // instant operator/coupon discount
    public double cashbackAmount;       // flat or max cashback
    public double minTransactionAmount;
    public double maxCashback;
    public String userEligibility;      // ALL, NEW_USER, INACTIVE_60_DAYS, REPEAT_USER
    public String paymentMethodRequired;// Paytm UPI, BHIM Payments App, PhonePe UPI, ANY
    public String applicableOperators;  // ALL, VI, JIO, AIRTEL, BSNL
    public boolean isStackableWithOperator;
    public String expiryDate;           // YYYY-MM-DD or "" if unknown
    public String termsAndConditions;
    public String verificationStatus;   // VERIFIED, USER PROVIDED, EXTRACTED BUT UNVERIFIED, EXPIRED, NOT AVAILABLE
    public String userTag;              // NONE, INTERESTED, USED, NOT_ELIGIBLE
    public boolean isActive;

    // Provenance fields (Part 6)
    public String dataSource = "User Entry";
    public String extractionTimestamp = "";
    public String validityStatus = DataStatuses.VALIDITY_ACTIVE;
    public double extractionConfidence = 0.0;

    public OfferEntity(@NonNull String id, String title, String provider, String category,
                       String description, String discountType, double discountAmount,
                       double cashbackAmount, double minTransactionAmount, double maxCashback,
                       String userEligibility, String paymentMethodRequired,
                       String applicableOperators, boolean isStackableWithOperator,
                       String expiryDate, String termsAndConditions,
                       String verificationStatus, String userTag, boolean isActive) {
        this.id = id;
        this.title = title;
        this.provider = provider;
        this.category = category;
        this.description = description;
        this.discountType = discountType;
        this.discountAmount = discountAmount;
        this.cashbackAmount = cashbackAmount;
        this.minTransactionAmount = minTransactionAmount;
        this.maxCashback = maxCashback;
        this.userEligibility = userEligibility;
        this.paymentMethodRequired = paymentMethodRequired;
        this.applicableOperators = applicableOperators;
        this.isStackableWithOperator = isStackableWithOperator;
        this.expiryDate = expiryDate;
        this.termsAndConditions = termsAndConditions;
        this.verificationStatus = verificationStatus != null ? verificationStatus : DataStatuses.EXTRACTED_UNVERIFIED;
        this.userTag = userTag;
        this.isActive = isActive;
        this.validityStatus = isActive ? DataStatuses.VALIDITY_ACTIVE : DataStatuses.VALIDITY_EXPIRED;
        this.extractionConfidence = 0.75;
    }

    @Ignore
    public OfferEntity(@NonNull String id, String title, String provider, String category,
                       String description, String discountType, double discountAmount,
                       double cashbackAmount, double minTransactionAmount, double maxCashback,
                       String userEligibility, String paymentMethodRequired,
                       String applicableOperators, boolean isStackableWithOperator,
                       String expiryDate, String termsAndConditions,
                       String verificationStatus, String userTag, boolean isActive,
                       String dataSource, String extractionTimestamp,
                       String validityStatus, double extractionConfidence) {
        this(id, title, provider, category, description, discountType, discountAmount,
                cashbackAmount, minTransactionAmount, maxCashback, userEligibility,
                paymentMethodRequired, applicableOperators, isStackableWithOperator,
                expiryDate, termsAndConditions, verificationStatus, userTag, isActive);
        this.dataSource = dataSource != null ? dataSource : "Unknown";
        this.extractionTimestamp = extractionTimestamp != null ? extractionTimestamp : "";
        this.validityStatus = validityStatus != null ? validityStatus : DataStatuses.VALIDITY_ACTIVE;
        this.extractionConfidence = extractionConfidence;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        OfferEntity that = (OfferEntity) o;
        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
