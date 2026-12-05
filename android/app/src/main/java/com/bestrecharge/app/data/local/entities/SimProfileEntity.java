package com.bestrecharge.app.data.local.entities;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.bestrecharge.app.data.local.DataStatuses;

import java.io.Serializable;

/**
 * SimProfileEntity stores genuine hardware SIM and user-verified subscription metadata.
 * Enforces explicit source indicators: AUTO-DETECTED, USER-ENTERED, NOT AVAILABLE, USER VERIFIED.
 */
@Entity(tableName = "sim_profiles")
public class SimProfileEntity implements Serializable {

    public static final String STATE_SIM_NOT_AVAILABLE = "SIM_NOT_AVAILABLE";
    public static final String STATE_SIM_DISABLED = "SIM_DISABLED";
    public static final String STATE_NUMBER_UNAVAILABLE = "NUMBER_UNAVAILABLE";
    public static final String STATE_NUMBER_AVAILABLE = "NUMBER_AVAILABLE";
    public static final String STATE_MANUAL_NUMBER_ENTRY = "MANUAL_NUMBER_ENTRY";
    public static final String STATE_USER_CONFIRMED = "USER_CONFIRMED";
    public static final String STATE_OPERATOR_UNVERIFIED = "OPERATOR_UNVERIFIED";
    public static final String STATE_PERMISSION_DENIED = "PERMISSION_DENIED";

    public static final String BILLING_UNKNOWN = "UNKNOWN";
    public static final String BILLING_PREPAID = "PREPAID";
    public static final String BILLING_POSTPAID = "POSTPAID";

    @PrimaryKey
    @NonNull
    public String id;
    public String mobileNumber;
    public String countryCode = "91";
    public String operatorCode;      // VI, JIO, AIRTEL, BSNL, UNKNOWN
    public String operatorName;
    public String circleCode;
    public String circleName;
    public String simSlot;           // SIM 1, SIM 2
    public boolean isPrepaid;
    public boolean isPrimary;

    // Advanced Hardware Telephony Fields (Part 2)
    public int subscriptionId = -1;
    public String carrierName = "";
    public String mccMnc = "";
    public String countryIso = "in";
    public String simState = "UNKNOWN";
    public String networkOperatorName = "";
    public String networkOperatorCode = "";
    public String subscriptionType = BILLING_UNKNOWN;
    public boolean simEnabled = true;
    public String detectionState = STATE_NUMBER_UNAVAILABLE;
    public String sourceIndicator = DataStatuses.SOURCE_NOT_AVAILABLE;
    public boolean isManuallyEntered = false;
    public boolean isUserConfirmed = false;

    public SimProfileEntity() {
        this.id = "sim_default";
    }

    @Ignore
    public SimProfileEntity(@NonNull String id, String mobileNumber, String operatorCode,
                            String operatorName, String circleCode, String circleName,
                            String simSlot, boolean isPrepaid, boolean isPrimary) {
        this.id = id;
        this.mobileNumber = mobileNumber != null ? mobileNumber : "";
        this.operatorCode = operatorCode;
        this.operatorName = operatorName;
        this.circleCode = circleCode;
        this.circleName = circleName;
        this.simSlot = simSlot;
        this.isPrepaid = isPrepaid;
        this.isPrimary = isPrimary;
        this.subscriptionType = isPrepaid ? BILLING_PREPAID : BILLING_POSTPAID;
        if (this.mobileNumber.isEmpty()) {
            this.detectionState = STATE_NUMBER_UNAVAILABLE;
            this.sourceIndicator = DataStatuses.SOURCE_NOT_AVAILABLE;
        } else {
            this.detectionState = STATE_NUMBER_AVAILABLE;
            this.sourceIndicator = DataStatuses.SOURCE_AUTO_DETECTED;
        }
    }

    @Ignore
    public SimProfileEntity(@NonNull String id, String mobileNumber, String operatorCode,
                            String operatorName, String circleCode, String circleName,
                            String simSlot, boolean isPrepaid, boolean isPrimary,
                            int subscriptionId, String carrierName, String mccMnc,
                            String countryIso, String simState, String detectionState,
                            boolean isManuallyEntered, boolean isUserConfirmed) {
        this.id = id;
        this.mobileNumber = mobileNumber != null ? mobileNumber : "";
        this.operatorCode = operatorCode;
        this.operatorName = operatorName;
        this.circleCode = circleCode;
        this.circleName = circleName;
        this.simSlot = simSlot;
        this.isPrepaid = isPrepaid;
        this.isPrimary = isPrimary;
        this.subscriptionId = subscriptionId;
        this.carrierName = carrierName != null ? carrierName : "";
        this.mccMnc = mccMnc != null ? mccMnc : "";
        this.countryIso = countryIso != null ? countryIso : "in";
        this.simState = simState != null ? simState : "UNKNOWN";
        this.detectionState = detectionState != null ? detectionState : STATE_NUMBER_UNAVAILABLE;
        this.isManuallyEntered = isManuallyEntered;
        this.isUserConfirmed = isUserConfirmed;
        if (isUserConfirmed) {
            this.sourceIndicator = DataStatuses.SOURCE_USER_VERIFIED;
        } else if (isManuallyEntered) {
            this.sourceIndicator = DataStatuses.SOURCE_USER_ENTERED;
        } else if (!this.mobileNumber.isEmpty()) {
            this.sourceIndicator = DataStatuses.SOURCE_AUTO_DETECTED;
        } else {
            this.sourceIndicator = DataStatuses.SOURCE_NOT_AVAILABLE;
        }
    }
}
