package com.bestrecharge.app.inspection;

import android.content.Context;

import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;

import java.util.List;

/**
 * OfferExtractionCoordinator delegates validation & persistence to ProviderInspectionRepository.
 */
public class OfferExtractionCoordinator {

    public static void saveInspectedData(
            Context context,
            ProviderInspectionSession session,
            List<RechargePlanEntity> plans,
            List<OfferEntity> offers,
            String termsText
    ) {
        ProviderInspectionRepository.saveValidatedInspectionData(context, session, plans, offers, termsText);
    }
}
