package com.bestrecharge.app.utils;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.util.Log;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * UpiRedirectionManager discovers installed compatible UPI applications using PackageManager
 * and safely routes the user to targeted UPI apps or chooser dialogs.
 *
 * Security & Compliance (Part 4):
 * - Never fabricates fake merchant VPA / payment recipients.
 * - Never initiates an unauthorized automated payment.
 * - Verifies intent resolution and handles unsupported/missing UPI handlers cleanly.
 */
public class UpiRedirectionManager {

    private static final String TAG = "UpiRedirectionManager";

    public static final String PKG_GPAY = "com.google.android.apps.nbu.paisa.user";
    public static final String PKG_PHONEPE = "com.phonepe.app";
    public static final String PKG_PAYTM = "net.one97.paytm";
    public static final String PKG_BHIM = "in.org.npci.upiapp";
    public static final String PKG_AMAZON = "in.amazon.mShop.android.shopping";
    public static final String PKG_CRED = "com.dreamplug.androidapp";
    public static final String PKG_MOBIKWIK = "com.mobikwik_new";

    public static class UpiAppInfo {
        public final String displayName;
        public final String packageName;
        public final boolean isInstalled;
        public final boolean supportsUpiIntent;
        public final String versionName;

        public UpiAppInfo(String displayName, String packageName, boolean isInstalled,
                          boolean supportsUpiIntent, String versionName) {
            this.displayName = displayName;
            this.packageName = packageName;
            this.isInstalled = isInstalled;
            this.supportsUpiIntent = supportsUpiIntent;
            this.versionName = versionName;
        }
    }

    public static class RedirectionResult {
        public final boolean launched;
        public final String message;
        public final String resolvedPackage;

        public RedirectionResult(boolean launched, String message, String resolvedPackage) {
            this.launched = launched;
            this.message = message;
            this.resolvedPackage = resolvedPackage;
        }
    }

    /**
     * Discovers known and generic compatible UPI payment apps currently installed on the device.
     */
    public static List<UpiAppInfo> discoverInstalledUpiApps(Context context) {
        List<UpiAppInfo> apps = new ArrayList<>();
        if (context == null) return apps;
        PackageManager pm = context.getPackageManager();

        // Probe generic upi://pay handlers discovered via <queries>
        Map<String, Boolean> upiCapablePackages = new LinkedHashMap<>();
        Intent upiProbe = new Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay"));
        List<ResolveInfo> resolved = pm.queryIntentActivities(upiProbe, PackageManager.MATCH_DEFAULT_ONLY);
        if (resolved != null) {
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo != null && ri.activityInfo.packageName != null) {
                    upiCapablePackages.put(ri.activityInfo.packageName, true);
                }
            }
        }

        // Check standard Indian UPI apps explicitly
        Map<String, String> known = new LinkedHashMap<>();
        known.put(PKG_PAYTM, "Paytm");
        known.put(PKG_BHIM, "BHIM");
        known.put(PKG_GPAY, "Google Pay");
        known.put(PKG_PHONEPE, "PhonePe");
        known.put(PKG_AMAZON, "Amazon Pay");
        known.put(PKG_CRED, "CRED");
        known.put(PKG_MOBIKWIK, "MobiKwik");

        for (Map.Entry<String, String> entry : known.entrySet()) {
            String pkg = entry.getKey();
            PackageInfo pInfo = getPackageInfoSafe(pm, pkg);
            if (pInfo != null) {
                boolean supportsUpi = Boolean.TRUE.equals(upiCapablePackages.get(pkg));
                String ver = pInfo.versionName != null ? pInfo.versionName : "";
                apps.add(new UpiAppInfo(entry.getValue(), pkg, true, supportsUpi, ver));
            }
        }

        // Add any extra discovered UPI handlers (e.g. bank UPI apps like iMobile, YONO, Kiwi)
        for (String pkg : upiCapablePackages.keySet()) {
            if (!known.containsKey(pkg)) {
                PackageInfo pInfo = getPackageInfoSafe(pm, pkg);
                if (pInfo != null) {
                    CharSequence labelCS = pInfo.applicationInfo != null ? pm.getApplicationLabel(pInfo.applicationInfo) : pkg;
                    String ver = pInfo.versionName != null ? pInfo.versionName : "";
                    apps.add(new UpiAppInfo(labelCS.toString(), pkg, true, true, ver));
                }
            }
        }

        return apps;
    }

    private static final java.util.regex.Pattern CRED_PATTERN =
            java.util.regex.Pattern.compile("\\bcred(?:\\s+pay|\\s+upi)?\\b(?!ited|it\\b)",
                    java.util.regex.Pattern.CASE_INSENSITIVE);

    public static String mapProviderNameToPackage(String providerName) {
        if (providerName == null) return null;
        String lower = providerName.trim().toLowerCase();
        if (lower.contains("paytm")) return PKG_PAYTM;
        if (lower.contains("bhim")) return PKG_BHIM;
        if (lower.contains("google") || lower.contains("gpay")) return PKG_GPAY;
        if (lower.contains("phonepe")) return PKG_PHONEPE;
        if (lower.contains("amazon")) return PKG_AMAZON;
        if (CRED_PATTERN.matcher(lower).find()) return PKG_CRED;
        if (lower.contains("mobikwik")) return PKG_MOBIKWIK;
        return null;
    }

    public static boolean isUpiUriValid(Uri uri) {
        if (uri == null || !"upi".equalsIgnoreCase(uri.getScheme())) return false;
        String pa = uri.getQueryParameter("pa");
        return pa != null && pa.contains("@") && !pa.equalsIgnoreCase("merchant@example");
    }

    /**
     * Opens a specific recommended UPI app cleanly (for merchant/telecom payment completion or wallet recharge),
     * or opens the verified chooser for a legitimate merchant UPI URI. Never synthesizes fake VPAs.
     */
    public static RedirectionResult openPaymentAppOrChooser(
            Context context,
            String providerName,
            String verifiedMerchantUpiUri
    ) {
        if (context == null) {
            return new RedirectionResult(false, "Context unavailable", null);
        }
        PackageManager pm = context.getPackageManager();
        String targetPkg = mapProviderNameToPackage(providerName);

        // Case 1: Caller supplied a genuine merchant-provided UPI URI
        if (verifiedMerchantUpiUri != null && !verifiedMerchantUpiUri.trim().isEmpty()) {
            Uri parsed = Uri.parse(verifiedMerchantUpiUri.trim());
            if (!isUpiUriValid(parsed)) {
                return new RedirectionResult(false, "Unsupported or unverified UPI payment URI rejected.", null);
            }
            Intent payIntent = new Intent(Intent.ACTION_VIEW, parsed);
            payIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (targetPkg != null && getPackageInfoSafe(pm, targetPkg) != null) {
                payIntent.setPackage(targetPkg);
                if (!pm.queryIntentActivities(payIntent, PackageManager.MATCH_DEFAULT_ONLY).isEmpty()) {
                    context.startActivity(payIntent);
                    return new RedirectionResult(true, "Opened " + providerName + " with merchant payment URI.", targetPkg);
                }
                payIntent.setPackage(null);
            }

            List<ResolveInfo> handlers = pm.queryIntentActivities(payIntent, PackageManager.MATCH_DEFAULT_ONLY);
            if (handlers != null && !handlers.isEmpty()) {
                Intent chooser = Intent.createChooser(payIntent, "Complete Payment via UPI App");
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(chooser);
                return new RedirectionResult(true, "Opened UPI app chooser.", "CHOOSER");
            }
            return new RedirectionResult(false, "No compatible UPI app found on device for this URI.", null);
        }

        // Case 2: Open specific recommended UPI app directly so user completes recharge/checkout safely
        if (targetPkg != null) {
            PackageInfo info = getPackageInfoSafe(pm, targetPkg);
            if (info == null) {
                return new RedirectionResult(false, providerName + " is not installed on this device.", targetPkg);
            }
            Intent launch = pm.getLaunchIntentForPackage(targetPkg);
            if (launch != null) {
                try {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(launch);
                    return new RedirectionResult(true, "Opened " + providerName + " application.", targetPkg);
                } catch (Exception e) {
                    Log.e(TAG, "Failed launching " + targetPkg + ": " + e.getMessage());
                    return new RedirectionResult(false, "Unable to launch " + providerName + ": " + e.getMessage(), targetPkg);
                }
            }
        }

        // Case 3: Discover installed UPI apps and prompt selector if none specified
        List<UpiAppInfo> installed = discoverInstalledUpiApps(context);
        if (installed.isEmpty()) {
            return new RedirectionResult(false, "No compatible UPI applications detected on device.", null);
        }

        // Fallback: show system chooser for installed launcher apps or open first installed app if explicitly desired
        UpiAppInfo first = installed.get(0);
        Intent launch = pm.getLaunchIntentForPackage(first.packageName);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(launch);
            return new RedirectionResult(true, "Opened " + first.displayName + ".", first.packageName);
        }
        return new RedirectionResult(false, "Could not resolve a launchable UPI application.", null);
    }

    private static PackageInfo getPackageInfoSafe(PackageManager pm, String pkg) {
        try {
            return pm.getPackageInfo(pkg, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }
}
