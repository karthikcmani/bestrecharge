package com.bestrecharge.app.telephony;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.pm.PackageManager;
import android.telephony.TelephonyManager;

import com.bestrecharge.app.data.local.DataStatuses;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;

import org.junit.Test;

/**
 * Adversarial & functional tests for hardware SIM detection states, MNP-safe carrier mapping,
 * zero number fabrication, and libphonenumber multi-country validation (Parts 2 & 11).
 */
public class SimAndPhoneNumberTest {

    @Test
    public void validate_indianNumbers_variousFormatsValid() {
        PhoneNumberValidator.ValidationResult r1 = PhoneNumberValidator.validate("+91 98470 12345", "IN");
        assertTrue(r1.isValid);
        assertEquals("91", r1.countryCallingCode);
        assertEquals("9847012345", r1.nationalNumber);
        assertEquals("IN", r1.regionCode);
        assertEquals("+919847012345", r1.formattedE164);

        PhoneNumberValidator.ValidationResult r2 = PhoneNumberValidator.validate("09847012345", "IN");
        assertTrue(r2.isValid);
        assertEquals("9847012345", r2.nationalNumber);
    }

    @Test
    public void validate_internationalNumbers_supportedViaLibPhoneNumber() {
        PhoneNumberValidator.ValidationResult us = PhoneNumberValidator.validate("+1 415 555 0199", "IN");
        assertTrue(us.isValid);
        assertEquals("1", us.countryCallingCode);
        assertEquals("US", us.regionCode);

        PhoneNumberValidator.ValidationResult gb = PhoneNumberValidator.validate("07400 123456", "GB");
        assertTrue(gb.isValid);
        assertEquals("44", gb.countryCallingCode);
        assertEquals("GB", gb.regionCode);

        PhoneNumberValidator.ValidationResult ae = PhoneNumberValidator.validate("+971501234567", "AE");
        assertTrue(ae.isValid);
        assertEquals("971", ae.countryCallingCode);
    }

    @Test
    public void validate_rejectsFakeZerosAndMalformedNumbers() {
        assertFalse(PhoneNumberValidator.validate("0000000000", "IN").isValid);
        assertFalse(PhoneNumberValidator.validate("12345", "IN").isValid);
        assertFalse(PhoneNumberValidator.validate("", "IN").isValid);
        assertFalse(PhoneNumberValidator.validate(null, "IN").isValid);
        assertEquals("", SimDetectorManager.sanitizeIndianMobile("00000000000"));
        assertEquals("", SimDetectorManager.sanitizeIndianMobile("abc"));
    }

    @Test
    public void mnpSafety_hardwareCarrierOverridesNumberPrefix() {
        // Real Vi India SIM (MCC/MNC 40419) takes precedence even if number looks like another series
        assertEquals("VI", SimDetectorManager.mapCarrierToCode("Vi India"));
        assertEquals("VI", SimDetectorManager.mapMccMncToOperator("40419"));
        assertEquals("JIO", SimDetectorManager.mapCarrierToCode("Jio 4G"));
        assertEquals("JIO", SimDetectorManager.mapMccMncToOperator("405854"));
        assertEquals("AIRTEL", SimDetectorManager.mapCarrierToCode("airtel"));
        assertEquals("AIRTEL", SimDetectorManager.mapMccMncToOperator("40410"));
        assertEquals("BSNL", SimDetectorManager.mapCarrierToCode("BSNL Mobile"));
        assertEquals("UNKNOWN", SimDetectorManager.mapCarrierToCode("Unknown MVNO"));
    }

    @Test
    public void simStates_coverAllRequiredEdgeCases() {
        assertEquals("READY", SimDetectorManager.mapSimStateToString(TelephonyManager.SIM_STATE_READY));
        assertEquals("ABSENT", SimDetectorManager.mapSimStateToString(TelephonyManager.SIM_STATE_ABSENT));
        assertEquals("PERM_DISABLED", SimDetectorManager.mapSimStateToString(TelephonyManager.SIM_STATE_PERM_DISABLED));
        assertEquals("PIN_REQUIRED", SimDetectorManager.mapSimStateToString(TelephonyManager.SIM_STATE_PIN_REQUIRED));
        assertEquals("NOT_READY", SimDetectorManager.mapSimStateToString(TelephonyManager.SIM_STATE_NOT_READY));
    }

    @Test
    public void simProfile_unavailableNumberNeverFabricated_sourceIndicatorsAccurate() {
        SimProfileEntity unavailable = new SimProfileEntity(
                "sim_1", "", "VI", "Vodafone Idea (Vi)", "KL", "Kerala", "SIM 1", true, true
        );
        assertEquals("", unavailable.mobileNumber);
        assertEquals(SimProfileEntity.STATE_NUMBER_UNAVAILABLE, unavailable.detectionState);
        assertEquals(DataStatuses.SOURCE_NOT_AVAILABLE, unavailable.sourceIndicator);
        assertNotEquals("9847837607", unavailable.mobileNumber);

        SimProfileEntity autoDetected = new SimProfileEntity(
                "sim_1", "9847012345", "VI", "Vodafone Idea (Vi)", "KL", "Kerala", "SIM 1", true, true
        );
        assertEquals(SimProfileEntity.STATE_NUMBER_AVAILABLE, autoDetected.detectionState);
        assertEquals(DataStatuses.SOURCE_AUTO_DETECTED, autoDetected.sourceIndicator);
    }

    @Test
    public void detectSimCards_whenPermissionDenied_triggersCallbackWithoutReading() {
        Context mockCtx = mock(Context.class);
        when(mockCtx.checkPermission(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt())).thenReturn(PackageManager.PERMISSION_DENIED);

        SimDetectorManager.OnSimDetectedListener listener = mock(SimDetectorManager.OnSimDetectedListener.class);
        SimDetectorManager.detectSimCards(mockCtx, listener);
        verify(listener).onPermissionDenied();
    }
}
