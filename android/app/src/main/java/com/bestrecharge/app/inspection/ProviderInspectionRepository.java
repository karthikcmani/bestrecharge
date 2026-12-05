package com.bestrecharge.app.inspection;

import android.content.Context;

import com.bestrecharge.app.data.local.AppDatabase;
import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ProviderInspectionRepository validates and persists inspected telecom plans,
 * offers, and terms & conditions to Room while updating session telemetry atomically.
 */
public class ProviderInspectionRepository {

    private static final ExecutorService DB_EXECUTOR = Executors.newSingleThreadExecutor();

    public static void saveValidatedInspectionData(
            Context context,
            ProviderInspectionSession session,
            List<RechargePlanEntity> plans,
            List<OfferEntity> offers,
            String termsText
    ) {
        if (context == null || session == null) return;

        List<RechargePlanEntity> validPlans = ProviderDataValidator.validatePlans(plans);
        List<OfferEntity> validOffers = ProviderDataValidator.validateOffers(offers);

        synchronized (session) {
            for (RechargePlanEntity p : validPlans) {
                if (!session.extractedPlans.contains(p)) {
                    session.extractedPlans.add(p);
                }
            }
            for (OfferEntity o : validOffers) {
                if (!session.extractedOffers.contains(o)) {
                    session.extractedOffers.add(o);
                }
            }
            if (termsText != null && !termsText.trim().isEmpty()) {
                if (!session.extractedTerms.contains(termsText)) {
                    session.extractedTerms.add(termsText);
                }
            }
        }

        InspectionStateManager.getInstance().updateSession(session);

        if (validPlans.isEmpty() && validOffers.isEmpty()) {
            return;
        }

        Context appCtx = context.getApplicationContext();
        DB_EXECUTOR.execute(() -> {
            AppDatabase db = AppDatabase.getInstance(appCtx);
            if (!validPlans.isEmpty()) {
                db.rechargePlanDao().insertAll(validPlans);
            }
            if (!validOffers.isEmpty()) {
                db.offerDao().insertAll(validOffers);
            }
        });
    }
}
