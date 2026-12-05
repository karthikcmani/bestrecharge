package com.bestrecharge.app.telephony;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import androidx.core.content.ContextCompat;

import com.bestrecharge.app.data.local.AppDatabase;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.utils.TelecomNumberSeriesHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * SimDetectorManager executes genuine Android telephony inspection across single and dual-SIM slots.
 * Enforces strict integrity:
 * 1. Never fabricates a missing mobile number.
 * 2. Respects MNP: Hardware carrier and MCC/MNC always take precedence over prefix guesses.
 * 3. Preserves per-slot user-confirmed numbers and primary SIM selection across re-scans.
 * 4. Separates detection states (SIM_NOT_AVAILABLE, NUMBER_UNAVAILABLE, NUMBER_AVAILABLE, USER_CONFIRMED).
 */
public class SimDetectorManager {

    public interface OnSimDetectedListener {
        void onSimsDetected(List<SimProfileEntity> detectedSims);
        void onPermissionNeeded();
        void onError(String message);
    }

    public static boolean hasTelephonyPermissions(Context context) {
        if (context == null) return false;
        boolean hasPhoneState = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
                == PackageManager.PERMISSION_GRANTED;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            boolean hasPhoneNumbers = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS)
                    == PackageManager.PERMISSION_GRANTED;
            return hasPhoneState || hasPhoneNumbers;
        }
        return hasPhoneState;
    }

    public static void detectSimCards(Context context, OnSimDetectedListener listener) {
        if (context == null) return;
        if (!hasTelephonyPermissions(context)) {
            if (listener != null) listener.onPermissionNeeded();
            return;
        }

        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                SubscriptionManager subscriptionManager = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
                TelephonyManager defaultTm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);

                if (subscriptionManager == null) {
                    if (listener != null) listener.onError("SubscriptionManager unavailable on device");
                    return;
                }

                List<SubscriptionInfo> subscriptionInfoList;
                try {
                    subscriptionInfoList = subscriptionManager.getActiveSubscriptionInfoList();
                } catch (SecurityException se) {
                    if (listener != null) listener.onPermissionNeeded();
                    return;
                }

                List<SimProfileEntity> existingSims = AppDatabase.getInstance(context).simProfileDao().getAllSimProfiles();
                List<SimProfileEntity> detectedList = new ArrayList<>();

                if (subscriptionInfoList == null || subscriptionInfoList.isEmpty()) {
                    String simStateDesc = "ABSENT";
                    if (defaultTm != null) {
                        simStateDesc = mapSimStateToString(defaultTm.getSimState());
                    }

                    // Preserve user-confirmed manual number if present, otherwise report SIM_NOT_AVAILABLE
                    SimProfileEntity existingPrimary = findPrimaryExisting(existingSims);
                    if (existingPrimary != null && existingPrimary.isUserConfirmed && existingPrimary.mobileNumber != null && !existingPrimary.mobileNumber.isEmpty()) {
                        detectedList.add(existingPrimary);
                    } else {
                        SimProfileEntity emptySim = new SimProfileEntity(
                                "sim_none",
                                "",
                                "UNKNOWN",
                                "No Active SIM Detected",
                                "IN",
                                "Pan India",
                                "No SIM",
                                true,
                                true,
                                -1,
                                "None",
                                "",
                                "in",
                                simStateDesc,
                                SimProfileEntity.STATE_SIM_NOT_AVAILABLE,
                                false,
                                false
                        );
                        detectedList.add(emptySim);
                        persistSims(context, detectedList);
                    }
                    if (listener != null) listener.onSimsDetected(detectedList);
                    return;
                }

                boolean anyPreviouslyPrimary = false;
                for (int i = 0; i < subscriptionInfoList.size(); i++) {
                    SubscriptionInfo info = subscriptionInfoList.get(i);
                    int slotIndex = info.getSimSlotIndex();
                    String slotLabel = "SIM " + (slotIndex >= 0 ? (slotIndex + 1) : (i + 1));
                    int subId = info.getSubscriptionId();

                    CharSequence carrierNameCS = info.getCarrierName();
                    if (carrierNameCS == null || carrierNameCS.toString().trim().isEmpty()) {
                        carrierNameCS = info.getDisplayName();
                    }
                    String rawCarrier = carrierNameCS != null ? carrierNameCS.toString().trim() : "";

                    String mccMnc = "";
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        String mcc = info.getMccString() != null ? info.getMccString() : "";
                        String mnc = info.getMncString() != null ? info.getMncString() : "";
                        mccMnc = mcc + mnc;
                    }

                    // Determine operator strictly from hardware carrier name / MCC-MNC first (MNP-safe)
                    String opCode = mapCarrierToCode(rawCarrier);
                    if ("UNKNOWN".equals(opCode) && !mccMnc.isEmpty()) {
                        opCode = mapMccMncToOperator(mccMnc);
                    }
                    String opName = mapCarrierToFullName(opCode);

                    String countryIso = info.getCountryIso() != null ? info.getCountryIso().toLowerCase() : "in";

                    // Read OS-exposed MSISDN where allowed by carrier & permissions
                    String rawNumber = "";
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            rawNumber = subscriptionManager.getPhoneNumber(subId);
                        } else {
                            rawNumber = info.getNumber();
                        }
                    } catch (SecurityException ignored) {
                    } catch (Exception ignored) {}

                    String cleanedNumber = sanitizeIndianMobile(rawNumber);
                    SimProfileEntity matchedExisting = findExistingForSlot(existingSims, subId, slotLabel);

                    boolean isManuallyEntered = false;
                    boolean isUserConfirmed = false;
                    boolean isPrepaid = matchedExisting == null || matchedExisting.isPrepaid;
                    String detectionState;

                    if (!cleanedNumber.isEmpty()) {
                        detectionState = SimProfileEntity.STATE_NUMBER_AVAILABLE;
                        if (matchedExisting != null && matchedExisting.isUserConfirmed
                                && !matchedExisting.operatorCode.isEmpty()
                                && !"UNKNOWN".equals(matchedExisting.operatorCode)) {
                            // Respect explicit manual correction if user overrode operator/circle
                            opCode = matchedExisting.operatorCode;
                            opName = mapCarrierToFullName(opCode);
                            isUserConfirmed = true;
                        }
                    } else if (matchedExisting != null && matchedExisting.isUserConfirmed
                            && matchedExisting.mobileNumber != null && !matchedExisting.mobileNumber.isEmpty()) {
                        cleanedNumber = matchedExisting.mobileNumber;
                        isManuallyEntered = matchedExisting.isManuallyEntered;
                        isUserConfirmed = true;
                        if (matchedExisting.operatorCode != null && !"UNKNOWN".equals(matchedExisting.operatorCode)) {
                            opCode = matchedExisting.operatorCode;
                            opName = mapCarrierToFullName(opCode);
                        }
                        detectionState = SimProfileEntity.STATE_USER_CONFIRMED;
                    } else {
                        detectionState = SimProfileEntity.STATE_NUMBER_UNAVAILABLE;
                    }

                    // Circle identification: preserve user circle if confirmed; else infer circle cleanly
                    String circleName = (matchedExisting != null && matchedExisting.isUserConfirmed && matchedExisting.circleName != null)
                            ? matchedExisting.circleName : "Pan India";
                    String circleCode = (matchedExisting != null && matchedExisting.isUserConfirmed && matchedExisting.circleCode != null)
                            ? matchedExisting.circleCode : "IN";

                    if ((matchedExisting == null || !matchedExisting.isUserConfirmed) && cleanedNumber.length() >= 4) {
                        TelecomNumberSeriesHelper.AllocationInfo alloc = TelecomNumberSeriesHelper.getAllocation(cleanedNumber);
                        if (alloc != null) {
                            circleName = alloc.circleName;
                            circleCode = alloc.circleCode;
                            // NEVER override a verified hardware carrier due to MNP; only resolve UNKNOWN
                            if ("UNKNOWN".equalsIgnoreCase(opCode)) {
                                opCode = alloc.operatorCode;
                                opName = alloc.operatorName;
                            }
                        }
                    }
                    if ("UNKNOWN".equals(opCode)) {
                        opCode = "VI"; // Fallback catalog selection while showing unknown carrier tag cleanly
                        opName = !rawCarrier.isEmpty() ? rawCarrier : "Select Operator";
                    }

                    String simStateDesc = "READY";
                    if (defaultTm != null) {
                        TelephonyManager subTm = defaultTm.createForSubscriptionId(subId);
                        simStateDesc = mapSimStateToString(subTm.getSimState());
                    }

                    boolean wasPrimary = matchedExisting != null && matchedExisting.isPrimary;
                    if (wasPrimary) anyPreviouslyPrimary = true;

                    SimProfileEntity simProfile = new SimProfileEntity(
                            "sim_device_" + (slotIndex >= 0 ? (slotIndex + 1) : (i + 1)),
                            cleanedNumber,
                            opCode,
                            opName,
                            circleCode,
                            circleName,
                            slotLabel,
                            isPrepaid,
                            wasPrimary,
                            subId,
                            rawCarrier.isEmpty() ? opName : rawCarrier,
                            mccMnc,
                            countryIso,
                            simStateDesc,
                            detectionState,
                            isManuallyEntered,
                            isUserConfirmed
                    );
                    detectedList.add(simProfile);
                }

                if (!anyPreviouslyPrimary && !detectedList.isEmpty()) {
                    detectedList.get(0).isPrimary = true;
                }

                persistSims(context, detectedList);
                if (listener != null) listener.onSimsDetected(detectedList);

            } catch (Exception e) {
                if (listener != null) listener.onError("SIM detection error: " + e.getMessage());
            }
        });
    }

    public static String sanitizeIndianMobile(String rawNumber) {
        if (rawNumber == null || rawNumber.trim().isEmpty()) return "";
        String digits = rawNumber.replaceAll("[^0-9]", "");
        if (digits.length() > 10) {
            digits = digits.substring(digits.length() - 10);
        }
        return digits.matches("^[6-9]\\d{9}$") ? digits : "";
    }

    private static SimProfileEntity findPrimaryExisting(List<SimProfileEntity> existingSims) {
        if (existingSims == null) return null;
        for (SimProfileEntity s : existingSims) {
            if (s.isPrimary) return s;
        }
        return existingSims.isEmpty() ? null : existingSims.get(0);
    }

    private static SimProfileEntity findExistingForSlot(List<SimProfileEntity> existingSims, int subId, String slotLabel) {
        if (existingSims == null) return null;
        for (SimProfileEntity s : existingSims) {
            if (subId > 0 && s.subscriptionId == subId) return s;
        }
        for (SimProfileEntity s : existingSims) {
            if (slotLabel != null && slotLabel.equalsIgnoreCase(s.simSlot)) return s;
        }
        return null;
    }

    private static String mapSimStateToString(int state) {
        switch (state) {
            case TelephonyManager.SIM_STATE_READY:
                return "READY";
            case TelephonyManager.SIM_STATE_ABSENT:
                return "ABSENT";
            case TelephonyManager.SIM_STATE_PIN_REQUIRED:
                return "PIN_LOCKED";
            case TelephonyManager.SIM_STATE_PUK_REQUIRED:
                return "PUK_LOCKED";
            case TelephonyManager.SIM_STATE_NETWORK_LOCKED:
                return "NETWORK_LOCKED";
            default:
                return "UNKNOWN";
        }
    }

    private static void persistSims(Context context, List<SimProfileEntity> sims) {
        AppDatabase db = AppDatabase.getInstance(context);
        db.simProfileDao().deleteAllSims();
        for (SimProfileEntity s : sims) {
            db.simProfileDao().insertOrUpdate(s);
        }
    }

    public static String mapCarrierToCode(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "UNKNOWN";
        String lower = raw.toLowerCase();
        if (lower.contains("jio") || lower.contains("reliance")) {
            return "JIO";
        } else if (lower.contains("airtel") || lower.contains("bharti")) {
            return "AIRTEL";
        } else if (lower.contains("bsnl") || lower.contains("cellone")) {
            return "BSNL";
        } else if (lower.contains("vi ") || lower.equals("vi") || lower.contains("vodafone") || lower.contains("idea")) {
            return "VI";
        }
        return "UNKNOWN";
    }

    public static String mapMccMncToOperator(String mccMnc) {
        if (mccMnc == null || mccMnc.length() < 5) return "UNKNOWN";
        if (mccMnc.startsWith("4058") && mccMnc.compareTo("405840") >= 0 && mccMnc.compareTo("405874") <= 0) {
            return "JIO";
        }
        if (mccMnc.startsWith("404")) {
            String mnc = mccMnc.substring(3);
            if (mnc.equals("02") || mnc.equals("03") || mnc.equals("10") || mnc.equals("40")
                    || mnc.equals("45") || mnc.equals("49") || mnc.equals("90") || mnc.equals("92")
                    || mnc.equals("93") || mnc.equals("94") || mnc.equals("95") || mnc.equals("96")
                    || mnc.equals("97") || mnc.equals("98")) {
                return "AIRTEL";
            }
            if (mnc.equals("04") || mnc.equals("05") || mnc.equals("11") || mnc.equals("12")
                    || mnc.equals("13") || mnc.equals("14") || mnc.equals("15") || mnc.equals("19")
                    || mnc.equals("20") || mnc.equals("22") || mnc.equals("24") || mnc.equals("27")
                    || mnc.equals("30") || mnc.equals("43") || mnc.equals("46") || mnc.equals("56")
                    || mnc.equals("78") || mnc.equals("84") || mnc.equals("86")) {
                return "VI";
            }
            if (mnc.equals("34") || mnc.equals("38") || mnc.equals("51") || mnc.equals("53")
                    || mnc.equals("54") || mnc.equals("55") || mnc.equals("57") || mnc.equals("58")
                    || mnc.equals("59") || mnc.equals("62") || mnc.equals("64") || mnc.equals("66")
                    || mnc.equals("71") || mnc.equals("72") || mnc.equals("73") || mnc.equals("74")
                    || mnc.equals("75") || mnc.equals("76") || mnc.equals("77") || mnc.equals("80")
                    || mnc.equals("81")) {
                return "BSNL";
            }
        }
        return "UNKNOWN";
    }

    public static String mapCarrierToFullName(String code) {
        if ("JIO".equalsIgnoreCase(code)) return "Reliance Jio";
        if ("AIRTEL".equalsIgnoreCase(code)) return "Bharti Airtel";
        if ("BSNL".equalsIgnoreCase(code)) return "BSNL";
        if ("VI".equalsIgnoreCase(code)) return "Vodafone Idea (Vi)";
        return "Unknown Operator";
    }
}
