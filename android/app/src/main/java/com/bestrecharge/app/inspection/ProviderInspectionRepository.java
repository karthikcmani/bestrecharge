package com.bestrecharge.app.inspection;

import android.content.Context;

import com.bestrecharge.app.data.local.AppDatabase;
import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;

import java.util.List;
import java.util.concurrent.Executors;

/**
 * ProviderInspectionRepository validates and persists inspected telecom plans,
 * offers, and terms & conditions to Room while updating session telemetry.
 */
public class ProviderInspectionRepository {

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

        Executors.newSingleThreadExecutor().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(context);

            for (RechargePlanEntity p : validPlans) {
                db.rechargePlanDao().insert(p);
                if (!session.extractedPlans.contains(p)) {
                    session.extractedPlans.add(p);
                }
            }

            for (OfferEntity o : validOffers) {
                db.offerDao().insert(o);
                if (!session.extractedOffers.contains(o)) {
                    session.extractedOffers.add(o);
                }
            }

            if (termsText != null && !termsText.trim().isEmpty()) {
                if (!session.extractedTerms.contains(termsText)) {
                    session.extractedTerms.add(termsText);
                }
            }

            InspectionStateManager.getInstance().updateSession(session);
        });
    }
}
