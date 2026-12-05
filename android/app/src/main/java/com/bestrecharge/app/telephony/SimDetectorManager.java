package com.bestrecharge.app.telephony;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PersistableBundle;
import android.telephony.CarrierConfigManager;
import android.telephony.ServiceState;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.annotation.RequiresApi;
import androidx.core.content.ContextCompat;

import com.bestrecharge.app.data.local.AppDatabase;
import com.bestrecharge.app.data.local.DataStatuses;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.utils.TelecomNumberSeriesHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * SimDetectorManager queries genuine Android telephony APIs (SubscriptionManager,
 * TelephonyManager, CarrierConfigManager, TelephonyCallback) for single and dual SIM cards.
 *
 * Strictly enforces:
 * 1. Never fabricates, guesses, or infers mobile numbers from MCC/MNC.
 * 2. Explicitly labels number origin (AUTO-DETECTED, USER-ENTERED, USER VERIFIED, NOT AVAILABLE).
 * 3. Respects MNP by using hardware carrier & MCC/MNC rather than phone prefix.
 */
public class SimDetectorManager {

    private static final String TAG = "SimDetectorManager";

    public interface OnSimDetectedListener {
        void onSimsDetected(List<SimProfileEntity> detectedSims);
        void onPermissionDenied();
        void onError(String message);
    }

    private static SubscriptionManager.OnSubscriptionsChangedListener activeSubListener;
    private static Object activeTelephonyCallback; // TelephonyCallback on API 31+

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

    public static boolean hasPhoneNumbersPermission(Context context) {
        if (context == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Registers native Android listeners for SIM insertion, swap, removal, or service state changes.
     */
    public static void registerReactiveListeners(Context context, OnSimDetectedListener listener) {
        if (context == null || !hasTelephonyPermissions(context)) return;
        Context appCtx = context.getApplicationContext();

        try {
            SubscriptionManager sm = (SubscriptionManager) appCtx.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm != null && activeSubListener == null) {
                activeSubListener = new SubscriptionManager.OnSubscriptionsChangedListener() {
                    @Override
                    public void onSubscriptionsChanged() {
                        Log.i(TAG, "System reported subscription change; refreshing SIM profiles");
                        detectSimCards(appCtx, listener);
                    }
                };
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    sm.addOnSubscriptionsChangedListener(Executors.newSingleThreadExecutor(), activeSubListener);
                } else {
                    sm.addOnSubscriptionsChangedListener(activeSubListener);
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activeTelephonyCallback == null) {
                TelephonyManager tm = (TelephonyManager) appCtx.getSystemService(Context.TELEPHONY_SERVICE);
                if (tm != null) {
                    TelephonyCallback cb = createApi31Callback(appCtx, listener);
                    activeTelephonyCallback = cb;
                    tm.registerTelephonyCallback(Executors.newSingleThreadExecutor(), cb);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not register reactive SIM listener: " + e.getMessage());
        }
    }

    public static void unregisterReactiveListeners(Context context) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        try {
            SubscriptionManager sm = (SubscriptionManager) appCtx.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm != null && activeSubListener != null) {
                sm.removeOnSubscriptionsChangedListener(activeSubListener);
                activeSubListener = null;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activeTelephonyCallback != null) {
                TelephonyManager tm = (TelephonyManager) appCtx.getSystemService(Context.TELEPHONY_SERVICE);
                if (tm != null) {
                    tm.unregisterTelephonyCallback((TelephonyCallback) activeTelephonyCallback);
                }
                activeTelephonyCallback = null;
            }
        } catch (Exception ignored) {}
    }

    @RequiresApi(api = Build.VERSION_CODES.S)
    private static TelephonyCallback createApi31Callback(Context appCtx, OnSimDetectedListener listener) {
        return new SimServiceStateCallback(appCtx, listener);
    }

    @RequiresApi(api = Build.VERSION_CODES.S)
    private static class SimServiceStateCallback extends TelephonyCallback
            implements TelephonyCallback.ServiceStateListener, TelephonyCallback.ActiveDataSubscriptionIdListener {
        private final Context appCtx;
        private final OnSimDetectedListener listener;
        private int lastSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID;

        SimServiceStateCallback(Context appCtx, OnSimDetectedListener listener) {
            this.appCtx = appCtx;
            this.listener = listener;
        }

        @Override
        public void onServiceStateChanged(ServiceState serviceState) {
            // Ignored unless subscription changes significantly
        }

        @Override
        public void onActiveDataSubscriptionIdChanged(int subId) {
            if (subId != lastSubId) {
                lastSubId = subId;
                detectSimCards(appCtx, listener);
            }
        }
    }

    public static void detectSimCards(Context context, OnSimDetectedListener listener) {
        if (context == null) return;
        if (!hasTelephonyPermissions(context)) {
            if (listener != null) listener.onPermissionDenied();
            return;
        }

        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                SubscriptionManager subscriptionManager = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
                TelephonyManager defaultTm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
                CarrierConfigManager carrierConfigManager = (CarrierConfigManager) context.getSystemService(Context.CARRIER_CONFIG_SERVICE);

                if (subscriptionManager == null || defaultTm == null) {
                    if (listener != null) listener.onError("Telephony services unavailable on device");
                    return;
                }

                List<SubscriptionInfo> subscriptionInfoList;
                try {
                    subscriptionInfoList = subscriptionManager.getActiveSubscriptionInfoList();
                } catch (SecurityException se) {
                    if (listener != null) listener.onPermissionDenied();
                    return;
                }

                List<SimProfileEntity> existingSims = AppDatabase.getInstance(context).simProfileDao().getAllSimProfiles();
                List<SimProfileEntity> detectedList = new ArrayList<>();

                if (subscriptionInfoList == null || subscriptionInfoList.isEmpty()) {
                    String simStateDesc = mapSimStateToString(defaultTm.getSimState());
                    String detectionState = "PERM_DISABLED".equals(simStateDesc)
                            ? SimProfileEntity.STATE_SIM_DISABLED
                            : SimProfileEntity.STATE_SIM_NOT_AVAILABLE;

                    SimProfileEntity existingPrimary = findPrimaryExisting(existingSims);
                    if (existingPrimary != null && existingPrimary.isUserConfirmed
                            && existingPrimary.mobileNumber != null && !existingPrimary.mobileNumber.isEmpty()) {
                        detectedList.add(existingPrimary);
                    } else {
                        SimProfileEntity emptySim = new SimProfileEntity(
                                "sim_none",
                                "",
                                "UNKNOWN",
                                "No Active SIM Detected",
                                "IN",
                                "Select Circle",
                                "No Active SIM",
                                true,
                                true,
                                -1,
                                "None",
                                "",
                                "in",
                                simStateDesc,
                                detectionState,
                                false,
                                false
                        );
                        emptySim.sourceIndicator = DataStatuses.SOURCE_NOT_AVAILABLE;
                        emptySim.subscriptionType = SimProfileEntity.BILLING_UNKNOWN;
                        emptySim.simEnabled = !"PERM_DISABLED".equals(simStateDesc) && !"ABSENT".equals(simStateDesc);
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

                    TelephonyManager subTm = defaultTm.createForSubscriptionId(subId);

                    // 3 & 4. Carrier Display Name & SIM Operator Name
                    CharSequence displayCS = info.getDisplayName();
                    CharSequence carrierCS = info.getCarrierName();
                    String simOpName = subTm.getSimOperatorName();
                    String rawCarrier = (carrierCS != null && !carrierCS.toString().trim().isEmpty())
                            ? carrierCS.toString().trim()
                            : (displayCS != null && !displayCS.toString().trim().isEmpty()
                            ? displayCS.toString().trim() : (simOpName != null ? simOpName.trim() : ""));

                    // 5. Numeric MCC/MNC
                    String mccMnc = subTm.getSimOperator();
                    if ((mccMnc == null || mccMnc.isEmpty()) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        String mcc = info.getMccString() != null ? info.getMccString() : "";
                        String mnc = info.getMncString() != null ? info.getMncString() : "";
                        mccMnc = mcc + mnc;
                    }

                    // 6. Country Info
                    String countryIso = info.getCountryIso() != null && !info.getCountryIso().isEmpty()
                            ? info.getCountryIso().toLowerCase()
                            : (subTm.getSimCountryIso() != null ? subTm.getSimCountryIso().toLowerCase() : "in");
                    if (countryIso.isEmpty()) countryIso = "in";

                    // 7. SIM State
                    int rawState = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && slotIndex >= 0)
                            ? defaultTm.getSimState(slotIndex)
                            : subTm.getSimState();
                    String simStateDesc = mapSimStateToString(rawState);

                    // 8. Network Operator Info
                    String networkOpName = subTm.getNetworkOperatorName() != null ? subTm.getNetworkOperatorName().trim() : "";
                    String networkOpNumeric = subTm.getNetworkOperator() != null ? subTm.getNetworkOperator().trim() : "";

                    // Determine Operator strictly from hardware carrier / MCC-MNC (never from prefix!)
                    String opCode = mapCarrierToCode(rawCarrier);
                    if ("UNKNOWN".equals(opCode)) opCode = mapCarrierToCode(simOpName);
                    if ("UNKNOWN".equals(opCode)) opCode = mapCarrierToCode(networkOpName);
                    if ("UNKNOWN".equals(opCode) && mccMnc != null && !mccMnc.isEmpty()) {
                        opCode = mapMccMncToOperator(mccMnc);
                    }
                    String opName = "UNKNOWN".equals(opCode)
                            ? (!rawCarrier.isEmpty() ? rawCarrier : "Operator Unverified (Tap Change)")
                            : mapCarrierToFullName(opCode);

                    // 9. Mobile Number from OS APIs -> strictly validate via libphonenumber
                    String osRawNumber = "";
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && hasPhoneNumbersPermission(context)) {
                            osRawNumber = subscriptionManager.getPhoneNumber(subId);
                        }
                        if ((osRawNumber == null || osRawNumber.trim().isEmpty()) && hasTelephonyPermissions(context)) {
                            osRawNumber = info.getNumber();
                        }
                        if ((osRawNumber == null || osRawNumber.trim().isEmpty()) && hasPhoneNumbersPermission(context)) {
                            osRawNumber = subTm.getLine1Number();
                        }
                    } catch (SecurityException se) {
                        Log.d(TAG, "Number access restricted for subId " + subId);
                    } catch (Exception ignored) {}

                    PhoneNumberValidator.ValidationResult valRes =
                            PhoneNumberValidator.validate(osRawNumber, countryIso.toUpperCase());

                    String validOsNumber = valRes.isValid ? valRes.nationalNumber : "";
                    String countryCallingCode = valRes.isValid ? valRes.countryCallingCode : "91";

                    SimProfileEntity matchedExisting = findExistingForSlot(existingSims, subId, slotLabel);

                    String finalNumber;
                    boolean isManual = false;
                    boolean isConfirmed = false;
                    String detectionState;
                    String sourceIndicator;

                    if (!validOsNumber.isEmpty()) {
                        finalNumber = validOsNumber;
                        detectionState = SimProfileEntity.STATE_NUMBER_AVAILABLE;
                        sourceIndicator = DataStatuses.SOURCE_AUTO_DETECTED;
                        if (matchedExisting != null && matchedExisting.isUserConfirmed) {
                            isConfirmed = true;
                            sourceIndicator = DataStatuses.SOURCE_USER_VERIFIED;
                        }
                    } else if (matchedExisting != null && matchedExisting.mobileNumber != null
                            && !matchedExisting.mobileNumber.isEmpty()
                            && PhoneNumberValidator.validate(matchedExisting.mobileNumber, countryIso.toUpperCase()).isValid) {
                        finalNumber = matchedExisting.mobileNumber;
                        countryCallingCode = matchedExisting.countryCode != null ? matchedExisting.countryCode : "91";
                        isManual = matchedExisting.isManuallyEntered;
                        isConfirmed = matchedExisting.isUserConfirmed;
                        detectionState = isConfirmed ? SimProfileEntity.STATE_USER_CONFIRMED : SimProfileEntity.STATE_MANUAL_NUMBER_ENTRY;
                        sourceIndicator = isConfirmed ? DataStatuses.SOURCE_USER_VERIFIED : DataStatuses.SOURCE_USER_ENTERED;
                    } else {
                        finalNumber = "";
                        detectionState = SimProfileEntity.STATE_NUMBER_UNAVAILABLE;
                        sourceIndicator = DataStatuses.SOURCE_NOT_AVAILABLE;
                    }

                    // 10. Subscription / Billing type (PREPAID/POSTPAID only when reliably available)
                    String subType = SimProfileEntity.BILLING_UNKNOWN;
                    boolean isPrepaid = true;
                    if (matchedExisting != null && !SimProfileEntity.BILLING_UNKNOWN.equals(matchedExisting.subscriptionType)) {
                        subType = matchedExisting.subscriptionType;
                        isPrepaid = matchedExisting.isPrepaid;
                    } else if (carrierConfigManager != null) {
                        try {
                            PersistableBundle bundle = carrierConfigManager.getConfigForSubId(subId);
                            if (bundle != null && bundle.containsKey(CarrierConfigManager.KEY_CARRIER_NAME_OVERRIDE_BOOL)) {
                                // Only mark if carrier config explicitly tells us; otherwise keep UNKNOWN
                                subType = SimProfileEntity.BILLING_UNKNOWN;
                            }
                        } catch (Exception ignored) {}
                    }

                    // Preserve user operator override or resolve UNKNOWN
                    if (matchedExisting != null && matchedExisting.isUserConfirmed
                            && matchedExisting.operatorCode != null && !"UNKNOWN".equals(matchedExisting.operatorCode)) {
                        opCode = matchedExisting.operatorCode;
                        opName = mapCarrierToFullName(opCode);
                    }

                    String circleName = (matchedExisting != null && matchedExisting.isUserConfirmed && matchedExisting.circleName != null)
                            ? matchedExisting.circleName : "Select Circle";
                    String circleCode = (matchedExisting != null && matchedExisting.isUserConfirmed && matchedExisting.circleCode != null)
                            ? matchedExisting.circleCode : "IN";
                    if ("Select Circle".equals(circleName) && !finalNumber.isEmpty()) {
                        TelecomNumberSeriesHelper.AllocationInfo alloc = TelecomNumberSeriesHelper.getAllocation(finalNumber);
                        if (alloc != null) {
                            circleName = alloc.circleName;
                            circleCode = alloc.circleCode;
                        }
                    }

                    boolean wasPrimary = matchedExisting != null && matchedExisting.isPrimary;
                    if (wasPrimary) anyPreviouslyPrimary = true;

                    SimProfileEntity simProfile = new SimProfileEntity(
                            "sim_device_" + (slotIndex >= 0 ? (slotIndex + 1) : (i + 1)),
                            finalNumber,
                            opCode,
                            opName,
                            circleCode,
                            circleName,
                            slotLabel,
                            isPrepaid,
                            wasPrimary,
                            subId,
                            rawCarrier,
                            mccMnc != null ? mccMnc : "",
                            countryIso,
                            simStateDesc,
                            detectionState,
                            isManual,
                            isConfirmed
                    );
                    simProfile.countryCode = countryCallingCode;
                    simProfile.networkOperatorName = networkOpName;
                    simProfile.networkOperatorCode = networkOpNumeric;
                    simProfile.subscriptionType = subType;
                    simProfile.simEnabled = !"PERM_DISABLED".equals(simStateDesc) && !"ABSENT".equals(simStateDesc);
                    simProfile.sourceIndicator = sourceIndicator;

                    Log.i(TAG, String.format("Detected %s [subId=%d, carrier=%s, simOp=%s (%s), net=%s (%s), state=%s, numberPresent=%b, source=%s]",
                            slotLabel, subId, rawCarrier, opCode, mccMnc, networkOpName, networkOpNumeric,
                            simStateDesc, !finalNumber.isEmpty(), sourceIndicator));

                    detectedList.add(simProfile);
                }

                if (!anyPreviouslyPrimary && !detectedList.isEmpty()) {
                    detectedList.get(0).isPrimary = true;
                }

                persistSims(context, detectedList);
                if (listener != null) listener.onSimsDetected(detectedList);

            } catch (Exception e) {
                Log.e(TAG, "SIM detection failed", e);
                if (listener != null) listener.onError("SIM detection error: " + e.getMessage());
            }
        });
    }

    public static String sanitizeIndianMobile(String rawNumber) {
        return PhoneNumberValidator.extractValidNationalNumber(rawNumber, "IN");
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

    public static String mapSimStateToString(int state) {
        switch (state) {
            case TelephonyManager.SIM_STATE_READY:
                return "READY";
            case TelephonyManager.SIM_STATE_ABSENT:
                return "ABSENT";
            case TelephonyManager.SIM_STATE_PIN_REQUIRED:
                return "PIN_REQUIRED";
            case TelephonyManager.SIM_STATE_PUK_REQUIRED:
                return "PUK_REQUIRED";
            case TelephonyManager.SIM_STATE_NETWORK_LOCKED:
                return "NETWORK_LOCKED";
            case TelephonyManager.SIM_STATE_NOT_READY:
                return "NOT_READY";
            case TelephonyManager.SIM_STATE_PERM_DISABLED:
                return "PERM_DISABLED";
            case TelephonyManager.SIM_STATE_CARD_IO_ERROR:
                return "CARD_IO_ERROR";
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
        return "Operator Unverified";
    }
}
