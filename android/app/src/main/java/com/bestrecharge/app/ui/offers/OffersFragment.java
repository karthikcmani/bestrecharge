package com.bestrecharge.app.ui.offers;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bestrecharge.app.R;
import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.repository.UserPreferenceRepository;
import com.bestrecharge.app.databinding.FragmentOffersBinding;
import com.bestrecharge.app.engine.DealCalculator;
import com.bestrecharge.app.engine.UserPreferences;
import com.bestrecharge.app.ui.ocr.ScreenshotImportActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class OffersFragment extends Fragment implements OfferAdapter.OnOfferClickListener {

    private FragmentOffersBinding binding;
    private OffersViewModel viewModel;
    private OfferAdapter adapter;
    private List<OfferEntity> allOffers = new ArrayList<>();
    private UserPreferences userPreferences = new UserPreferences();

    private String selectedCategory = "ALL";
    private String searchQuery = "";
    private int sortIndex = 0;

    private static final String[] SORT_OPTIONS = {
            "Highest Cashback/Discount",
            "Lowest Min Transaction"
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentOffersBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(OffersViewModel.class);

        adapter = new OfferAdapter(this);
        binding.rvOffers.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvOffers.setAdapter(adapter);

        ArrayAdapter<String> sortAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_dropdown_item, SORT_OPTIONS
        );
        binding.spinnerOfferSort.setAdapter(sortAdapter);
        binding.spinnerOfferSort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                sortIndex = position;
                applyFilters();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        binding.etOfferSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase() : "";
                applyFilters();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        new UserPreferenceRepository(requireActivity().getApplication())
                .getUserPreferencesLiveData()
                .observe(getViewLifecycleOwner(), prefs -> {
                    if (prefs != null) {
                        userPreferences = prefs;
                        applyFilters();
                    }
                });

        viewModel.getAllOffers().observe(getViewLifecycleOwner(), offers -> {
            if (offers != null) {
                allOffers = offers;
                applyFilters();
            }
        });

        binding.chipGroupOfferCategories.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chip_cat_upi)) {
                selectedCategory = "UPI";
            } else if (checkedIds.contains(R.id.chip_cat_operator)) {
                selectedCategory = "OPERATOR";
            } else if (checkedIds.contains(R.id.chip_cat_coupon)) {
                selectedCategory = "COUPON_CODE";
            } else if (checkedIds.contains(R.id.chip_cat_bank)) {
                selectedCategory = "BANK_CARD";
            } else if (checkedIds.contains(R.id.chip_cat_reward)) {
                selectedCategory = "REWARD";
            } else {
                selectedCategory = "ALL";
            }
            applyFilters();
        });

        binding.chipGroupOfferFlags.setOnCheckedStateChangeListener((group, checkedIds) -> applyFilters());

        binding.fabImportScreenshot.setOnClickListener(v ->
                startActivity(new Intent(getContext(), ScreenshotImportActivity.class)));
    }

    private void applyFilters() {
        if (binding == null) return;
        List<Integer> flagIds = binding.chipGroupOfferFlags.getCheckedChipIds();
        boolean guaranteedOnly = flagIds.contains(R.id.chip_flag_guaranteed);
        boolean eligibleOnly = flagIds.contains(R.id.chip_flag_eligible);
        boolean hideExpired = flagIds.contains(R.id.chip_flag_hide_expired);

        List<OfferEntity> filtered = new ArrayList<>();
        for (OfferEntity o : allOffers) {
            if (o == null) continue;

            if (hideExpired && DealCalculator.isOfferExpired(o.expiryDate)) {
                continue;
            }

            if (!"ALL".equals(selectedCategory)) {
                String cat = o.category != null ? o.category.toUpperCase() : "";
                if ("UPI".equals(selectedCategory)) {
                    if (!cat.contains("UPI") && !cat.equals("WALLET") && !cat.equals("PAYMENT_OFFER")) continue;
                } else if (!cat.equalsIgnoreCase(selectedCategory)) {
                    continue;
                }
            }

            if (guaranteedOnly) {
                if ("UPTO_CASHBACK".equalsIgnoreCase(o.discountType)
                        || "SCRATCH_CARD".equalsIgnoreCase(o.discountType)
                        || "REWARD_POINTS".equalsIgnoreCase(o.discountType)) {
                    continue;
                }
            }

            if (eligibleOnly) {
                if (!DealCalculator.evaluateUserEligibility(o.userEligibility, o.provider, userPreferences)) {
                    continue;
                }
            }

            if (!searchQuery.isEmpty()) {
                String hay = ((o.title != null ? o.title : "") + " " +
                        (o.provider != null ? o.provider : "") + " " +
                        (o.description != null ? o.description : "") + " " +
                        (o.paymentMethodRequired != null ? o.paymentMethodRequired : "") + " " +
                        (o.termsAndConditions != null ? o.termsAndConditions : "")).toLowerCase();
                if (!hay.contains(searchQuery)) continue;
            }

            filtered.add(o);
        }

        Collections.sort(filtered, (a, b) -> {
            if (sortIndex == 1) {
                return Double.compare(a.minTransactionAmount, b.minTransactionAmount);
            }
            double valA = Math.max(a.cashbackAmount, a.discountAmount);
            double valB = Math.max(b.cashbackAmount, b.discountAmount);
            return Double.compare(valB, valA);
        });

        adapter.setOffers(filtered);
        if (allOffers.isEmpty()) {
            binding.tvOffersEmpty.setText("No offers scanned or imported yet.\nRun Guided Provider Inspection or tap 'Import Screenshot / Text' below.");
            binding.tvOffersEmpty.setVisibility(View.VISIBLE);
            binding.rvOffers.setVisibility(View.GONE);
        } else if (filtered.isEmpty()) {
            binding.tvOffersEmpty.setText("No offers match your selected filters.");
            binding.tvOffersEmpty.setVisibility(View.VISIBLE);
            binding.rvOffers.setVisibility(View.GONE);
        } else {
            binding.tvOffersEmpty.setVisibility(View.GONE);
            binding.rvOffers.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onViewTerms(OfferEntity offer) {
        OfferDetailBottomSheet sheet = new OfferDetailBottomSheet(offer);
        sheet.show(getParentFragmentManager(), "OfferDetailSheet");
    }

    @Override
    public void onMarkUsed(OfferEntity offer) {
        viewModel.updateOfferTag(offer.id, "USED");
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
