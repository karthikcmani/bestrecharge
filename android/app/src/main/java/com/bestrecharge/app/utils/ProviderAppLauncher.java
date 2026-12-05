package com.bestrecharge.app.utils;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.util.Log;

import java.util.List;

/**
 * ProviderAppLauncher performs genuine PackageManager discovery (existence, enabled status,
 * versionName, launch intent, deep link activity resolution) and launches telecom provider
 * applications cleanly using verified scheme filters and browser fallbacks.
 */
public class ProviderAppLauncher {

    private static final String TAG = "ProviderAppLauncher";

    public static final String PKG_VI = "com.mventus.selfcare.activity";
    public static final String PKG_JIO = "com.jio.myjio";
    public static final String PKG_AIRTEL = "com.myairtelapp";
    public static final String PKG_BSNL = "in.co.bsnl";
    public static final String PKG_BSNL_ALT = "com.bsnl.csapp";

    public static class AppDiscoveryInfo {
        public final String operatorCode;
        public final String packageName;
        public final boolean isInstalled;
        public final boolean isEnabled;
        public final boolean canLaunch;
        public final String versionName;
        public final int resolvedDeepLinkCount;
        public final String statusMessage;

        public AppDiscoveryInfo(String operatorCode, String packageName, boolean isInstalled,
                                boolean isEnabled, boolean canLaunch, String versionName,
                                int resolvedDeepLinkCount, String statusMessage) {
            this.operatorCode = operatorCode;
            this.packageName = packageName;
            this.isInstalled = isInstalled;
            this.isEnabled = isEnabled;
            this.canLaunch = canLaunch;
            this.versionName = versionName;
            this.resolvedDeepLinkCount = resolvedDeepLinkCount;
            this.statusMessage = statusMessage;
        }
    }

    public static String getPrimaryPackage(String opCode) {
        if (opCode == null) return PKG_VI;
        switch (opCode.trim().toUpperCase()) {
            case "JIO": return PKG_JIO;
            case "AIRTEL": return PKG_AIRTEL;
            case "BSNL": return PKG_BSNL;
            default: return PKG_VI;
        }
    }

    public static AppDiscoveryInfo discoverProviderApp(Context context, String opCode) {
        if (context == null) {
            return new AppDiscoveryInfo(opCode, "", false, false, false, "", 0, "Context unavailable");
        }
        String pkg = getPrimaryPackage(opCode);
        PackageManager pm = context.getPackageManager();
        PackageInfo pInfo = getPackageInfoSafe(pm, pkg);
        if (pInfo == null && "BSNL".equalsIgnoreCase(opCode)) {
            pInfo = getPackageInfoSafe(pm, PKG_BSNL_ALT);
            if (pInfo != null) pkg = PKG_BSNL_ALT;
        }

        if (pInfo == null) {
            return new AppDiscoveryInfo(opCode, pkg, false, false, false, "", 0,
                    getDisplayName(opCode) + " is not installed on this device.");
        }

        ApplicationInfo appInfo = pInfo.applicationInfo;
        boolean enabled = appInfo == null || appInfo.enabled;
        Intent launchIntent = pm.getLaunchIntentForPackage(pkg);
        boolean canLaunch = enabled && launchIntent != null;
        String ver = pInfo.versionName != null ? pInfo.versionName : "Unknown";

        Intent deepLinkProbe = buildVerifiedDeepLinkIntent(opCode, "", 0, pkg);
        List<ResolveInfo> resolved = deepLinkProbe != null
                ? pm.queryIntentActivities(deepLinkProbe, PackageManager.MATCH_DEFAULT_ONLY) : null;
        int deepCount = resolved != null ? resolved.size() : 0;

        String msg;
        if (!enabled) {
            msg = getDisplayName(opCode) + " v" + ver + " is disabled in Android Settings.";
        } else if (!canLaunch) {
            msg = getDisplayName(opCode) + " v" + ver + " is installed without a launchable launcher activity.";
        } else {
            msg = getDisplayName(opCode) + " v" + ver + " installed & launchable.";
        }

        return new AppDiscoveryInfo(opCode, pkg, true, enabled, canLaunch, ver, deepCount, msg);
    }

    public static boolean launchAppMain(Context context, String opCode) {
        if (context == null) return false;
        AppDiscoveryInfo info = discoverProviderApp(context, opCode);
        if (!info.isInstalled || !info.canLaunch) {
            return false;
        }
        try {
            Intent launchIntent = context.getPackageManager().getLaunchIntentForPackage(info.packageName);
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(launchIntent);
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed launching " + info.packageName + ": " + e.getMessage());
        }
        return false;
    }

    public static boolean launchCheckoutFlow(
            Context context,
            String opCode,
            String validMobile,
            double amount,
            boolean allowBrowserFallback
    ) {
        if (context == null) return false;
        String op = opCode != null ? opCode.trim().toUpperCase() : "VI";
        AppDiscoveryInfo info = discoverProviderApp(context, op);
        PackageManager pm = context.getPackageManager();
        String mobile = validMobile != null ? validMobile.replaceAll("[^0-9]", "") : "";
        int amt = (int) Math.round(amount);

        if (info.isInstalled && info.isEnabled) {
            // 1. Try verified custom scheme deep link targeted at exact package
            Intent customScheme = buildVerifiedDeepLinkIntent(op, mobile, amt, info.packageName);
            if (customScheme != null && canResolve(pm, customScheme)) {
                try {
                    populateExtras(customScheme, mobile, amt);
                    context.startActivity(customScheme);
                    return true;
                } catch (Exception e) {
                    Log.w(TAG, "Custom scheme failed for " + op + ": " + e.getMessage());
                }
            }

            // 2. Try verified HTTPS App Link scoped strictly to provider package
            String webUrl = getOfficialWebUrl(op, mobile, amt);
            Intent appLink = new Intent(Intent.ACTION_VIEW, Uri.parse(webUrl));
            appLink.setPackage(info.packageName);
            appLink.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            populateExtras(appLink, mobile, amt);
            if (canResolve(pm, appLink)) {
                try {
                    context.startActivity(appLink);
                    return true;
                } catch (Exception e) {
                    Log.w(TAG, "HTTPS App Link failed for " + op + ": " + e.getMessage());
                }
            }

            // 3. Root launch fallback into provider app
            if (info.canLaunch) {
                Intent launch = pm.getLaunchIntentForPackage(info.packageName);
                if (launch != null) {
                    try {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        populateExtras(launch, mobile, amt);
                        context.startActivity(launch);
                        return true;
                    } catch (Exception e) {
                        Log.w(TAG, "Launcher launch failed for " + op + ": " + e.getMessage());
                    }
                }
            }
        }

        // 4. Browser portal fallback if requested
        if (allowBrowserFallback) {
            return openWebPortal(context, op, mobile, amt);
        }
        return false;
    }

    public static boolean openAppStore(Context context, String opCode) {
        if (context == null) return false;
        String pkg = getPrimaryPackage(opCode);
        PackageManager pm = context.getPackageManager();
        try {
            Intent market = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg));
            market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (canResolve(pm, market)) {
                context.startActivity(market);
                return true;
            }
        } catch (Exception e) {
            Log.w(TAG, "Play Store scheme failed: " + e.getMessage());
        }
        try {
            Intent webStore = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=" + pkg));
            webStore.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (canResolve(pm, webStore)) {
                context.startActivity(webStore);
                return true;
            }
        } catch (Exception e) {
            Log.w(TAG, "Web Play Store failed: " + e.getMessage());
        }
        return openWebPortal(context, opCode, "", 0);
    }

    public static boolean openWebPortal(Context context, String opCode, String mobile, int amt) {
        if (context == null) return false;
        String url = getOfficialWebUrl(opCode, mobile != null ? mobile.replaceAll("[^0-9]", "") : "", amt);
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (canResolve(context.getPackageManager(), web)) {
                context.startActivity(web);
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Web fallback failed: " + e.getMessage());
        }
        return false;
    }

    /**
     * Builds deep-link intents matching real AndroidManifest <intent-filter> authorities/paths verified via ADB:
     * - Vi: myvi://myvi.in/prepaid/recharge?...
     * - MyJio: jio://com.jio.myjio/dl/recharge?...
     */
    public static Intent buildVerifiedDeepLinkIntent(String opCode, String mobile, int amount, String pkg) {
        String op = opCode != null ? opCode.trim().toUpperCase() : "VI";
        Uri uri = null;
        if ("VI".equals(op)) {
            Uri base = Uri.parse("myvi://myvi.in/prepaid/recharge");
            if (base != null) {
                Uri.Builder b = base.buildUpon();
                if (mobile != null && !mobile.isEmpty()) b.appendQueryParameter("mobileNumber", mobile);
                if (amount > 0) b.appendQueryParameter("amount", String.valueOf(amount));
                uri = b.build();
            }
        } else if ("JIO".equals(op)) {
            Uri base = Uri.parse("jio://com.jio.myjio/dl/recharge");
            if (base != null) {
                Uri.Builder b = base.buildUpon();
                if (mobile != null && !mobile.isEmpty()) b.appendQueryParameter("msisdn", mobile);
                if (amount > 0) b.appendQueryParameter("amount", String.valueOf(amount));
                uri = b.build();
            }
        } else if ("AIRTEL".equals(op)) {
            Uri base = Uri.parse("airtel://recharge");
            if (base != null) {
                Uri.Builder b = base.buildUpon();
                if (mobile != null && !mobile.isEmpty()) b.appendQueryParameter("number", mobile);
                if (amount > 0) b.appendQueryParameter("amount", String.valueOf(amount));
                uri = b.build();
            }
        } else {
            return null;
        }
        if (uri == null) return null;

        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        if (pkg != null && !pkg.isEmpty()) {
            intent.setPackage(pkg);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

    public static String getOfficialWebUrl(String opCode, String mobile, int amt) {
        String op = opCode != null ? opCode.trim().toUpperCase() : "VI";
        String mParam = (mobile != null && !mobile.isEmpty()) ? mobile : "";
        String aParam = amt > 0 ? String.valueOf(amt) : "";

        if ("JIO".equals(op)) {
            return "https://www.jio.com/dl/recharge" + (mParam.isEmpty() ? "" : "?msisdn=" + mParam + (aParam.isEmpty() ? "" : "&amount=" + aParam));
        } else if ("AIRTEL".equals(op)) {
            return "https://www.airtel.in/recharge-online" + (mParam.isEmpty() ? "" : "?number=" + mParam + (aParam.isEmpty() ? "" : "&amount=" + aParam));
        } else if ("BSNL".equals(op)) {
            return "https://portal2.bsnl.in/myportal/tariffs.do";
        } else {
            return "https://www.myvi.in/prepaid/online-mobile-recharge" + (mParam.isEmpty() ? "" : "?mobileNumber=" + mParam + (aParam.isEmpty() ? "" : "&amount=" + aParam));
        }
    }

    private static void populateExtras(Intent intent, String mobile, int amount) {
        if (mobile != null && !mobile.isEmpty()) {
            intent.putExtra("mobileNumber", mobile);
            intent.putExtra("mobile", mobile);
            intent.putExtra("msisdn", mobile);
            intent.putExtra("number", mobile);
        }
        if (amount > 0) {
            intent.putExtra("amount", String.valueOf(amount));
            intent.putExtra("recharge_amount", amount);
            intent.putExtra("plan_amount", amount);
        }
        intent.putExtra("source", "BestRecharge");
    }

    private static PackageInfo getPackageInfoSafe(PackageManager pm, String pkg) {
        try {
            return pm.getPackageInfo(pkg, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private static boolean canResolve(PackageManager pm, Intent intent) {
        List<ResolveInfo> list = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY);
        return list != null && !list.isEmpty();
    }

    public static String getDisplayName(String opCode) {
        if ("JIO".equalsIgnoreCase(opCode)) return "MyJio";
        if ("AIRTEL".equalsIgnoreCase(opCode)) return "Airtel Thanks";
        if ("BSNL".equalsIgnoreCase(opCode)) return "BSNL";
        if ("VI".equalsIgnoreCase(opCode)) return "Vi App";
        return "Provider App";
    }
}
