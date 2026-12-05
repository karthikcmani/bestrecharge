package com.bestrecharge.app.ui.offers;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bestrecharge.app.data.local.AppDatabase;
import com.bestrecharge.app.data.local.DataStatuses;
import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.databinding.BottomSheetOfferDetailBinding;
import com.bestrecharge.app.utils.UpiRedirectionManager;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.Locale;
import java.util.concurrent.Executors;

public class OfferDetailBottomSheet extends BottomSheetDialogFragment {

    private BottomSheetOfferDetailBinding binding;
    private final OfferEntity offer;

    public OfferDetailBottomSheet(OfferEntity offer) {
        this.offer = offer;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = BottomSheetOfferDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (offer != null) {
            binding.tvSheetTitle.setText(offer.title);
            binding.tvSheetProvider.setText("Provider: " + offer.provider + " • Category: " + offer.category);

            String provenance = String.format(Locale.US,
                    "Source: %s\nStatus: %s • Validity: %s\nExtracted: %s • Confidence: %d%%",
                    offer.dataSource != null && !offer.dataSource.isEmpty() ? offer.dataSource : "Local",
                    offer.verificationStatus != null ? offer.verificationStatus : DataStatuses.EXTRACTED_UNVERIFIED,
                    offer.validityStatus != null ? offer.validityStatus : DataStatuses.VALIDITY_ACTIVE,
                    offer.extractionTimestamp != null && !offer.extractionTimestamp.isEmpty() ? offer.extractionTimestamp : "N/A",
                    Math.round(offer.extractionConfidence * 100));
            binding.tvSheetProvenance.setText(provenance);

            binding.tvSheetTerms.setText(offer.termsAndConditions != null && !offer.termsAndConditions.isEmpty()
                    ? offer.termsAndConditions : "No additional terms captured.");

            binding.btnSheetVerify.setEnabled(!DataStatuses.VERIFIED.equals(offer.verificationStatus));
            binding.btnSheetVerify.setOnClickListener(v -> {
                offer.verificationStatus = DataStatuses.VERIFIED;
                offer.extractionConfidence = 1.0;
                Executors.newSingleThreadExecutor().execute(() -> {
                    if (getContext() != null) {
                        AppDatabase.getInstance(getContext()).offerDao().insert(offer);
                    }
                });
                binding.btnSheetVerify.setEnabled(false);
                Toast.makeText(getContext(), "Marked offer as VERIFIED", Toast.LENGTH_SHORT).show();
            });

            binding.btnSheetOpenUpi.setOnClickListener(v -> {
                if (getContext() == null) return;
                UpiRedirectionManager.RedirectionResult res =
                        UpiRedirectionManager.openPaymentAppOrChooser(getContext(), offer.provider, null);
                Toast.makeText(getContext(), res.message, Toast.LENGTH_SHORT).show();
            });
        }
        binding.btnSheetDismiss.setOnClickListener(v -> dismiss());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
