package com.bestrecharge.app.data.repository;

import android.app.Application;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import com.bestrecharge.app.data.local.AppDatabase;
import com.bestrecharge.app.data.local.dao.UserPreferenceDao;
import com.bestrecharge.app.data.local.entities.UserPreferenceEntity;
import com.bestrecharge.app.engine.UserPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * UserPreferenceRepository persists payment app toggles, promotional eligibility flags,
 * and default recharge preferences locally in Room DB.
 */
public class UserPreferenceRepository {

    public static final String KEY_PAYTM_ENABLED = "paytm_enabled";
    public static final String KEY_PAYTM_INACTIVE_60D = "paytm_inactive_60d";
    public static final String KEY_BHIM_ENABLED = "bhim_enabled";
    public static final String KEY_BHIM_NEW_USER = "bhim_new_user";
    public static final String KEY_PHONEPE_ENABLED = "phonepe_enabled";
    public static final String KEY_PHONEPE_NEW_USER = "phonepe_new_user";
    public static final String KEY_GPAY_ENABLED = "gpay_enabled";
    public static final String KEY_AMAZON_ENABLED = "amazon_enabled";
    public static final String KEY_RUPAY_CARD = "has_rupay_card";
    public static final String KEY_DEF_PRIORITY = "def_priority";
    public static final String KEY_DEF_MIN_VALIDITY = "def_min_validity";
    public static final String KEY_DEF_MAX_BUDGET = "def_max_budget";

    private final UserPreferenceDao dao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public UserPreferenceRepository(Application application) {
        this.dao = AppDatabase.getInstance(application).userPreferenceDao();
    }

    public LiveData<UserPreferences> getUserPreferencesLiveData() {
        return Transformations.map(dao.getAllPreferencesLiveData(), this::mapEntitiesToPrefs);
    }

    public UserPreferences getUserPreferencesSync() {
        return mapEntitiesToPrefs(dao.getAllPreferences());
    }

    public void saveUserPreferences(UserPreferences prefs) {
        if (prefs == null) return;
        executor.execute(() -> {
            List<UserPreferenceEntity> entities = new ArrayList<>();
            entities.add(new UserPreferenceEntity(KEY_PAYTM_ENABLED, String.valueOf(prefs.installedPaymentApps.contains("PAYTM"))));
            entities.add(new UserPreferenceEntity(KEY_PAYTM_INACTIVE_60D, String.valueOf(prefs.isPaytmNewOrInactive60d)));
            entities.add(new UserPreferenceEntity(KEY_BHIM_ENABLED, String.valueOf(prefs.installedPaymentApps.contains("BHIM"))));
            entities.add(new UserPreferenceEntity(KEY_BHIM_NEW_USER, String.valueOf(prefs.isBhimNewUser)));
            entities.add(new UserPreferenceEntity(KEY_PHONEPE_ENABLED, String.valueOf(prefs.installedPaymentApps.contains("PHONEPE"))));
            entities.add(new UserPreferenceEntity(KEY_PHONEPE_NEW_USER, String.valueOf(prefs.isPhonePeNewUser)));
            entities.add(new UserPreferenceEntity(KEY_GPAY_ENABLED, String.valueOf(prefs.installedPaymentApps.contains("GPAY"))));
            entities.add(new UserPreferenceEntity(KEY_AMAZON_ENABLED, String.valueOf(prefs.installedPaymentApps.contains("AMAZONPAY"))));
            entities.add(new UserPreferenceEntity(KEY_RUPAY_CARD, String.valueOf(prefs.hasRupayCreditCard)));
            entities.add(new UserPreferenceEntity(KEY_DEF_PRIORITY, prefs.defaultPriority != null ? prefs.defaultPriority : "BEST_OVERALL_VALUE"));
            entities.add(new UserPreferenceEntity(KEY_DEF_MIN_VALIDITY, String.valueOf(prefs.defaultMinValidityDays)));
            entities.add(new UserPreferenceEntity(KEY_DEF_MAX_BUDGET, String.valueOf(prefs.defaultMaxBudget)));
            dao.setPreferences(entities);
        });
    }

    public void setPreference(String key, String value) {
        executor.execute(() -> dao.setPreference(new UserPreferenceEntity(key, value)));
    }

    private UserPreferences mapEntitiesToPrefs(List<UserPreferenceEntity> list) {
        UserPreferences prefs = new UserPreferences();
        if (list == null || list.isEmpty()) {
            return prefs;
        }
        prefs.installedPaymentApps.clear();
        boolean paytm = true;
        boolean bhim = true;
        boolean phonepe = true;
        boolean gpay = true;
        boolean amazon = true;

        for (UserPreferenceEntity e : list) {
            if (e == null || e.key == null || e.value == null) continue;
            switch (e.key) {
                case KEY_PAYTM_ENABLED:
                    paytm = Boolean.parseBoolean(e.value);
                    break;
                case KEY_PAYTM_INACTIVE_60D:
                    prefs.isPaytmNewOrInactive60d = Boolean.parseBoolean(e.value);
                    break;
                case KEY_BHIM_ENABLED:
                    bhim = Boolean.parseBoolean(e.value);
                    break;
                case KEY_BHIM_NEW_USER:
                    prefs.isBhimNewUser = Boolean.parseBoolean(e.value);
                    break;
                case KEY_PHONEPE_ENABLED:
                    phonepe = Boolean.parseBoolean(e.value);
                    break;
                case KEY_PHONEPE_NEW_USER:
                    prefs.isPhonePeNewUser = Boolean.parseBoolean(e.value);
                    break;
                case KEY_GPAY_ENABLED:
                    gpay = Boolean.parseBoolean(e.value);
                    break;
                case KEY_AMAZON_ENABLED:
                    amazon = Boolean.parseBoolean(e.value);
                    break;
                case KEY_RUPAY_CARD:
                    prefs.hasRupayCreditCard = Boolean.parseBoolean(e.value);
                    break;
                case KEY_DEF_PRIORITY:
                    prefs.defaultPriority = e.value;
                    break;
                case KEY_DEF_MIN_VALIDITY:
                    try { prefs.defaultMinValidityDays = Integer.parseInt(e.value); } catch (Exception ignored) {}
                    break;
                case KEY_DEF_MAX_BUDGET:
                    try { prefs.defaultMaxBudget = Double.parseDouble(e.value); } catch (Exception ignored) {}
                    break;
            }
        }

        if (paytm) prefs.installedPaymentApps.add("PAYTM");
        if (bhim) prefs.installedPaymentApps.add("BHIM");
        if (phonepe) prefs.installedPaymentApps.add("PHONEPE");
        if (gpay) prefs.installedPaymentApps.add("GPAY");
        if (amazon) prefs.installedPaymentApps.add("AMAZONPAY");
        if (prefs.hasRupayCreditCard) prefs.installedPaymentApps.add("BANK_CARD");

        return prefs;
    }
}
