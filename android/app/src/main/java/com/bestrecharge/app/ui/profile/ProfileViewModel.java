package com.bestrecharge.app.ui.profile;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.bestrecharge.app.data.local.AppDatabase;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.data.repository.SimRepository;
import com.bestrecharge.app.data.repository.UserPreferenceRepository;
import com.bestrecharge.app.engine.CurrencyMath;
import com.bestrecharge.app.engine.UserPreferences;
import com.bestrecharge.app.BestRechargeApp;

import java.util.List;
import java.util.concurrent.Executors;

public class ProfileViewModel extends AndroidViewModel {
    private final SimRepository simRepository;
    private final UserPreferenceRepository prefRepository;

    public ProfileViewModel(@NonNull Application application) {
        super(application);
        this.simRepository = new SimRepository(application);
        this.prefRepository = new UserPreferenceRepository(application);
    }

    public LiveData<List<SimProfileEntity>> getAllSims() {
        return simRepository.getAllSimProfiles();
    }

    public LiveData<UserPreferences> getUserPreferences() {
        return prefRepository.getUserPreferencesLiveData();
    }

    public void saveUserPreferences(UserPreferences prefs) {
        prefRepository.saveUserPreferences(prefs);
    }

    public void setPrimarySim(String simId) {
        simRepository.setPrimarySim(simId);
    }

    public void refreshBaselineCatalog() {
        Executors.newSingleThreadExecutor().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(getApplication());
            db.rechargePlanDao().insertAll(BestRechargeApp.buildStandardPlanCatalog(CurrencyMath.todayIsoDate()));
            db.offerDao().insertAll(BestRechargeApp.buildBaselineOfferRules(CurrencyMath.defaultActiveExpiryDate()));
        });
    }
}
