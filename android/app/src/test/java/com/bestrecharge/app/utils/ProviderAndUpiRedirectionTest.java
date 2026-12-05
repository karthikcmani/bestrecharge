package com.bestrecharge.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

/**
 * Tests for genuine provider package discovery, web URL routing, and UPI redirection safety (Parts 3, 4 & 11).
 */
public class ProviderAndUpiRedirectionTest {

    @Test
    public void discoverProviderApp_viInstalledAndEnabled_returnsAccurateInfo() throws Exception {
        Context ctx = mock(Context.class);
        PackageManager pm = mock(PackageManager.class);
        when(ctx.getPackageManager()).thenReturn(pm);

        PackageInfo pInfo = new PackageInfo();
        pInfo.versionName = "10.35.0";
        pInfo.applicationInfo = new ApplicationInfo();
        pInfo.applicationInfo.enabled = true;

        when(pm.getPackageInfo(ProviderAppLauncher.PKG_VI, 0)).thenReturn(pInfo);
        when(pm.getLaunchIntentForPackage(ProviderAppLauncher.PKG_VI)).thenReturn(new Intent());
        when(pm.queryIntentActivities(any(), eq(PackageManager.MATCH_DEFAULT_ONLY)))
                .thenReturn(Collections.emptyList());

        ProviderAppLauncher.AppDiscoveryInfo info = ProviderAppLauncher.discoverProviderApp(ctx, "VI");
        assertTrue(info.isInstalled);
        assertTrue(info.isEnabled);
        assertTrue(info.canLaunch);
        assertEquals("10.35.0", info.versionName);
        assertEquals(ProviderAppLauncher.PKG_VI, info.packageName);
    }

    @Test
    public void discoverProviderApp_notInstalled_reportsMissingCleanly() throws Exception {
        Context ctx = mock(Context.class);
        PackageManager pm = mock(PackageManager.class);
        when(ctx.getPackageManager()).thenReturn(pm);
        when(pm.getPackageInfo(ProviderAppLauncher.PKG_AIRTEL, 0))
                .thenThrow(new PackageManager.NameNotFoundException());

        ProviderAppLauncher.AppDiscoveryInfo info = ProviderAppLauncher.discoverProviderApp(ctx, "AIRTEL");
        assertFalse(info.isInstalled);
        assertFalse(info.canLaunch);
        assertTrue(info.statusMessage.contains("not installed"));
    }

    @Test
    public void discoverProviderApp_disabledApp_cannotLaunch() throws Exception {
        Context ctx = mock(Context.class);
        PackageManager pm = mock(PackageManager.class);
        when(ctx.getPackageManager()).thenReturn(pm);

        PackageInfo pInfo = new PackageInfo();
        pInfo.versionName = "8.0.49";
        pInfo.applicationInfo = new ApplicationInfo();
        pInfo.applicationInfo.enabled = false;

        when(pm.getPackageInfo(ProviderAppLauncher.PKG_JIO, 0)).thenReturn(pInfo);

        ProviderAppLauncher.AppDiscoveryInfo info = ProviderAppLauncher.discoverProviderApp(ctx, "JIO");
        assertTrue(info.isInstalled);
        assertFalse(info.isEnabled);
        assertFalse(info.canLaunch);
        assertTrue(info.statusMessage.contains("disabled"));
    }

    @Test
    public void providerWebUrls_matchOfficialCarrierDomains() {
        assertTrue(ProviderAppLauncher.getOfficialWebUrl("VI", "9847012345", 349)
                .startsWith("https://www.myvi.in/"));
        assertTrue(ProviderAppLauncher.getOfficialWebUrl("JIO", "9847012345", 299)
                .startsWith("https://www.jio.com/"));
        assertTrue(ProviderAppLauncher.getOfficialWebUrl("AIRTEL", "9847012345", 349)
                .startsWith("https://www.airtel.in/"));
        assertTrue(ProviderAppLauncher.getOfficialWebUrl("BSNL", "", 0)
                .startsWith("https://portal2.bsnl.in/"));
    }

    @Test
    public void upiMapping_supportsAllRequiredUpiApps() {
        assertEquals(UpiRedirectionManager.PKG_GPAY, UpiRedirectionManager.mapProviderNameToPackage("Google Pay UPI"));
        assertEquals(UpiRedirectionManager.PKG_GPAY, UpiRedirectionManager.mapProviderNameToPackage("GPay"));
        assertEquals(UpiRedirectionManager.PKG_PHONEPE, UpiRedirectionManager.mapProviderNameToPackage("PhonePe"));
        assertEquals(UpiRedirectionManager.PKG_PAYTM, UpiRedirectionManager.mapProviderNameToPackage("Paytm UPI"));
        assertEquals(UpiRedirectionManager.PKG_BHIM, UpiRedirectionManager.mapProviderNameToPackage("BHIM App"));
        assertEquals(UpiRedirectionManager.PKG_AMAZON, UpiRedirectionManager.mapProviderNameToPackage("Amazon Pay"));
        assertEquals(UpiRedirectionManager.PKG_CRED, UpiRedirectionManager.mapProviderNameToPackage("CRED Pay"));
        assertEquals(UpiRedirectionManager.PKG_MOBIKWIK, UpiRedirectionManager.mapProviderNameToPackage("MobiKwik"));
        assertNull(UpiRedirectionManager.mapProviderNameToPackage("HDFC Credit Card"));
    }

    @Test
    public void upiUriValidation_rejectsFakeMerchantAndNonUpiSchemes() {
        Uri fakeMerchant = mock(Uri.class);
        when(fakeMerchant.getScheme()).thenReturn("upi");
        when(fakeMerchant.getQueryParameter("pa")).thenReturn("merchant@example");
        assertFalse(UpiRedirectionManager.isUpiUriValid(fakeMerchant));

        Uri missingVpa = mock(Uri.class);
        when(missingVpa.getScheme()).thenReturn("upi");
        when(missingVpa.getQueryParameter("pa")).thenReturn("");
        assertFalse(UpiRedirectionManager.isUpiUriValid(missingVpa));

        Uri httpUri = mock(Uri.class);
        when(httpUri.getScheme()).thenReturn("https");
        assertFalse(UpiRedirectionManager.isUpiUriValid(httpUri));

        Uri realMerchant = mock(Uri.class);
        when(realMerchant.getScheme()).thenReturn("upi");
        when(realMerchant.getQueryParameter("pa")).thenReturn("vodafone@icici");
        assertTrue(UpiRedirectionManager.isUpiUriValid(realMerchant));
    }

    @Test
    public void discoverInstalledUpiApps_returnsRealHandlersAndHandlesEmpty() throws Exception {
        Context ctx = mock(Context.class);
        PackageManager pm = mock(PackageManager.class);
        when(ctx.getPackageManager()).thenReturn(pm);
        when(pm.queryIntentActivities(any(), eq(PackageManager.MATCH_DEFAULT_ONLY)))
                .thenReturn(Collections.emptyList());
        when(pm.getPackageInfo(any(String.class), anyInt()))
                .thenThrow(new PackageManager.NameNotFoundException());

        // Zero installed UPI apps
        assertTrue(UpiRedirectionManager.discoverInstalledUpiApps(ctx).isEmpty());
        UpiRedirectionManager.RedirectionResult noneResult =
                UpiRedirectionManager.openPaymentAppOrChooser(ctx, null, null);
        assertFalse(noneResult.launched);

        // Now simulate Paytm + generic bank UPI app installed
        ResolveInfo riPaytm = new ResolveInfo();
        riPaytm.activityInfo = new ActivityInfo();
        riPaytm.activityInfo.packageName = UpiRedirectionManager.PKG_PAYTM;
        when(pm.queryIntentActivities(any(), eq(PackageManager.MATCH_DEFAULT_ONLY)))
                .thenReturn(Collections.singletonList(riPaytm));

        PackageInfo paytmInfo = new PackageInfo();
        paytmInfo.versionName = "10.0";
        when(pm.getPackageInfo(eq(UpiRedirectionManager.PKG_PAYTM), eq(0))).thenReturn(paytmInfo);

        List<UpiRedirectionManager.UpiAppInfo> apps = UpiRedirectionManager.discoverInstalledUpiApps(ctx);
        assertEquals(1, apps.size());
        assertEquals("Paytm", apps.get(0).displayName);
        assertTrue(apps.get(0).supportsUpiIntent);
    }
}
