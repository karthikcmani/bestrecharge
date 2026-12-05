package com.bestrecharge.app.utils;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

/**
 * TelecomRedirectionHelper delegates provider app discovery & deep-link launching to
 * ProviderAppLauncher and never fabricates fallback phone numbers.
 */
public class TelecomRedirectionHelper {

    private static final String TAG = "TelecomRedirection";

    public static final String PKG_VI = ProviderAppLauncher.PKG_VI;
    public static final String PKG_JIO = ProviderAppLauncher.PKG_JIO;
    public static final String PKG_AIRTEL = ProviderAppLauncher.PKG_AIRTEL;
    public static final String PKG_BSNL = ProviderAppLauncher.PKG_BSNL;

    public static boolean redirectToRechargeCheckout(
            Context context,
            String operatorCode,
            String rawMobileNumber,
            double amount,
            String promoInstruction
    ) {
        if (context == null) return false;
        String mobile = sanitizeDigitsOnly(rawMobileNumber);
        String op = operatorCode != null ? operatorCode.trim().toUpperCase() : "VI";
        int amtInt = (int) Math.round(amount);

        if (promoInstruction != null && !promoInstruction.trim().isEmpty()) {
            copyToClipboard(context, "Recharge Offer Details", promoInstruction);
        }

        boolean ok = ProviderAppLauncher.launchCheckoutFlow(context, op, mobile, amount, true);
        if (ok) {
            showToast(context, "Opening " + getOperatorDisplayName(op) + (amtInt > 0 ? " for ₹" + amtInt : ""));
        } else {
            showToast(context, "Could not launch " + getOperatorDisplayName(op) + " or browser portal.");
        }
        return ok;
    }

    public static boolean openDirectWebCheckout(Context context, String opCode, String mobile, double amount) {
        String cleanNum = sanitizeDigitsOnly(mobile);
        int amtInt = (int) Math.round(amount);
        boolean ok = ProviderAppLauncher.openWebPortal(context, opCode, cleanNum, amtInt);
        if (ok) {
            showToast(context, "Opening official online checkout portal");
        } else {
            showToast(context, "Could not open web portal");
        }
        return ok;
    }

    public static String getPackageForOperator(String opCode) {
        return ProviderAppLauncher.getPrimaryPackage(opCode);
    }

    public static boolean isProviderAppInstalled(Context context, String opCode) {
        return ProviderAppLauncher.discoverProviderApp(context, opCode).isInstalled;
    }

    public static void openPlayStore(Context context, String packageName) {
        if (context == null || packageName == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + packageName));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (android.content.ActivityNotFoundException anfe) {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + packageName));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        }
    }

    public static String sanitizeDigitsOnly(String input) {
        if (input == null) return "";
        String digits = input.replaceAll("[^0-9]", "");
        if (digits.length() > 10) {
            digits = digits.substring(digits.length() - 10);
        }
        return digits;
    }

    public static String getOperatorDisplayName(String opCode) {
        return ProviderAppLauncher.getDisplayName(opCode);
    }

    private static void copyToClipboard(Context context, String label, String text) {
        try {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                ClipData clip = ClipData.newPlainText(label, text);
                clipboard.setPrimaryClip(clip);
            }
        } catch (Exception e) {
            Log.w(TAG, "Clipboard copy error: " + e.getMessage());
        }
    }

    private static void showToast(Context context, String msg) {
        try {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {}
    }
}
