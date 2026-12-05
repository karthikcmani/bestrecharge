package com.bestrecharge.app;

import android.app.Application;

import com.bestrecharge.app.data.local.AppDatabase;
import com.bestrecharge.app.data.local.DataStatuses;
import com.bestrecharge.app.data.local.entities.SavingsRecordEntity;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;

import java.util.concurrent.Executors;

public class BestRechargeApp extends Application {

    // Pending savings record waiting for user return from provider checkout
    public static SavingsRecordEntity pendingCelebrationRecord = null;

    @Override
    public void onCreate() {
        super.onCreate();
        initHonestEmptyStateIfNeeded();
    }

    private void initHonestEmptyStateIfNeeded() {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                AppDatabase db = AppDatabase.getInstance(this);
                db.simProfileDao().clearDummySims();

                if (db.simProfileDao().getAllSimProfiles().isEmpty()) {
                    // Honest unconfigured state: zero fabricated numbers or operators
                    SimProfileEntity initial = new SimProfileEntity(
                            "sim_unconfigured",
                            "",
                            "UNKNOWN",
                            "Operator Not Detected",
                            "IN",
                            "Select Circle",
                            "SIM 1",
                            true,
                            true,
                            -1,
                            "",
                            "",
                            "in",
                            "UNKNOWN",
                            SimProfileEntity.STATE_NUMBER_UNAVAILABLE,
                            false,
                            false
                    );
                    initial.subscriptionType = SimProfileEntity.BILLING_UNKNOWN;
                    initial.sourceIndicator = DataStatuses.SOURCE_NOT_AVAILABLE;
                    db.simProfileDao().insertOrUpdate(initial);
                }
            } catch (Throwable t) {
                android.util.Log.e("BestRechargeApp", "Database initialization error: " + t.getMessage(), t);
            }
        });
    }
}
