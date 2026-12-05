package com.bestrecharge.app.ui.compare;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bestrecharge.app.R;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.data.repository.SimRepository;
import com.bestrecharge.app.databinding.DialogComparePlansBinding;
import com.bestrecharge.app.databinding.FragmentCompareBinding;
import com.bestrecharge.app.engine.PlanFilterEngine;
import com.bestrecharge.app.engine.RechargePreference;
import com.bestrecharge.app.ui.deals.BestDealActivity;
import com.bestrecharge.app.ui.dialogs.ChangeNumberDialog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class CompareFragment extends Fragment implements PlanAdapter.OnPlanActionListener {

    private FragmentCompareBinding binding;
    private CompareViewModel viewModel;
    private PlanAdapter adapter;
    private List<RechargePlanEntity> currentPlans = new ArrayList<>();
    private List<RechargePlanEntity> selectedForCompare = new ArrayList<>();
    private SimProfileEntity activeSim;

    private String selectedOperator = "ALL";
    private String searchQuery = "";
    private int sortIndex = 0;

    private static final String[] SORT_OPTIONS = {
            "Price: Low to High",
            "Validity: Longest First",
            "Daily Data: Most First",
            "Cost/Day: Lowest First"
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentCompareBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(CompareViewModel.class);

        adapter = new PlanAdapter(this);
        binding.rvPlans.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvPlans.setAdapter(adapter);

        ArrayAdapter<String> sortAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_dropdown_item, SORT_OPTIONS
        );
        binding.spinnerCompareSort.setAdapter(sortAdapter);
        binding.spinnerCompareSort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                sortIndex = position;
                applyFiltersAndSort();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        binding.etCompareSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase() : "";
                applyFiltersAndSort();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        viewModel.getAllPlans().observe(getViewLifecycleOwner(), plans -> {
            if (plans != null) {
                currentPlans = plans;
                applyFiltersAndSort();
            }
        });

        binding.chipGroupOperators.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chip_op_vi)) {
                selectedOperator = "VI";
            } else if (checkedIds.contains(R.id.chip_op_jio)) {
                selectedOperator = "JIO";
            } else if (checkedIds.contains(R.id.chip_op_airtel)) {
                selectedOperator = "AIRTEL";
            } else if (checkedIds.contains(R.id.chip_op_bsnl)) {
                selectedOperator = "BSNL";
            } else {
                selectedOperator = "ALL";
            }
            applyFiltersAndSort();
        });

        binding.chipGroupCompareFilters.setOnCheckedStateChangeListener((group, checkedIds) -> applyFiltersAndSort());

        binding.btnTriggerCompare.setOnClickListener(v -> showComparisonDialog());

        new SimRepository(requireActivity().getApplication())
                .getPrimarySimProfile()
                .observe(getViewLifecycleOwner(), sim -> {
                    if (sim != null) {
                        activeSim = sim;
                        String num = (sim.mobileNumber != null && !sim.mobileNumber.isEmpty())
                                ? "+91 " + sim.mobileNumber : "Number not set";
                        binding.tvCompareActiveSim.setText("Checking for: " + sim.operatorName + " (" + num + ")");
                    }
                });

        binding.btnCompareChangeNumber.setOnClickListener(v -> {
            if (getContext() != null) {
                new ChangeNumberDialog(getContext(), activeSim, selectedSim -> {
                    activeSim = selectedSim;
                    binding.tvCompareActiveSim.setText("Checking for: " + selectedSim.operatorName + " (+91 " + selectedSim.mobileNumber + ")");
                    selectedOperator = selectedSim.operatorCode != null ? selectedSim.operatorCode : "VI";
                    checkOperatorChip(selectedOperator);
                    applyFiltersAndSort();
                }).show();
            }
        });
    }

    private void checkOperatorChip(String op) {
        if ("VI".equalsIgnoreCase(op)) binding.chipOpVi.setChecked(true);
        else if ("JIO".equalsIgnoreCase(op)) binding.chipOpJio.setChecked(true);
        else if ("AIRTEL".equalsIgnoreCase(op)) binding.chipOpAirtel.setChecked(true);
        else if ("BSNL".equalsIgnoreCase(op)) binding.chipOpBsnl.setChecked(true);
        else binding.chipOpAll.setChecked(true);
    }

    private void applyFiltersAndSort() {
        if (binding == null) return;
        RechargePreference pref = new RechargePreference();
        pref.operatorCode = selectedOperator;

        List<Integer> checked = binding.chipGroupCompareFilters.getCheckedChipIds();
        if (checked.contains(R.id.chip_cmp_validity_only)) {
            pref.dataAllowance = RechargePreference.DataAllowance.VALIDITY_ONLY;
        } else if (checked.contains(R.id.chip_cmp_2_gb)) {
            pref.dataAllowance = RechargePreference.DataAllowance.GB_2_DAY;
        } else if (checked.contains(R.id.chip_cmp_1_5_gb)) {
            pref.dataAllowance = RechargePreference.DataAllowance.GB_1_5_DAY;
        }

        if (checked.contains(R.id.chip_cmp_under_200)) {
            pref.maxBudget = 200.0;
        } else if (checked.contains(R.id.chip_cmp_under_300)) {
            pref.maxBudget = 300.0;
        }

        if (checked.contains(R.id.chip_cmp_84_days)) {
            pref.minValidityDays = 84;
        }

        if (checked.contains(R.id.chip_cmp_ott)) {
            pref.ottRequired = true;
        }

        List<RechargePlanEntity> filtered = PlanFilterEngine.filterPlans(currentPlans, pref);

        if (!searchQuery.isEmpty()) {
            List<RechargePlanEntity> matched = new ArrayList<>();
            for (RechargePlanEntity p : filtered) {
                String haystack = (p.price + " " + p.validityDays + " " + p.dailyDataGb + " " +
                        (p.description != null ? p.description : "") + " " +
                        (p.ottBenefits != null ? p.ottBenefits : "") + " " +
                        (p.operatorName != null ? p.operatorName : "")).toLowerCase();
                if (haystack.contains(searchQuery)) {
                    matched.add(p);
                }
            }
            filtered = matched;
        }

        // Sorting
        Collections.sort(filtered, (p1, p2) -> {
            if (sortIndex == 1) {
                return Integer.compare(p2.validityDays, p1.validityDays);
            } else if (sortIndex == 2) {
                return Double.compare(p2.dailyDataGb, p1.dailyDataGb);
            } else if (sortIndex == 3) {
                double c1 = p1.validityDays > 0 ? p1.price / p1.validityDays : p1.price;
                double c2 = p2.validityDays > 0 ? p2.price / p2.validityDays : p2.price;
                return Double.compare(c1, c2);
            }
            return Double.compare(p1.price, p2.price);
        });

        adapter.setPlans(filtered);
        binding.tvCompareEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
        binding.rvPlans.setVisibility(filtered.isEmpty() ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onFindBestDeal(RechargePlanEntity plan) {
        Intent intent = new Intent(getContext(), BestDealActivity.class);
        intent.putExtra("PLAN_ID", plan.id);
        startActivity(intent);
    }

    @Override
    public void onCompareSelectionChanged(List<RechargePlanEntity> selectedPlans) {
        this.selectedForCompare = selectedPlans;
        if (selectedPlans.size() >= 2) {
            binding.cardCompareBar.setVisibility(View.VISIBLE);
            binding.tvCompareCount.setText(selectedPlans.size() + " plans selected for comparison");
        } else {
            binding.cardCompareBar.setVisibility(View.GONE);
        }
    }

    private void showComparisonDialog() {
        if (selectedForCompare.size() < 2 || getContext() == null) return;

        DialogComparePlansBinding dialogBinding = DialogComparePlansBinding.inflate(getLayoutInflater());
        AlertDialog dialog = new AlertDialog.Builder(getContext())
                .setView(dialogBinding.getRoot())
                .create();

        LinearLayout columnsLayout = dialogBinding.llCompareColumns;
        columnsLayout.removeAllViews();

        for (RechargePlanEntity p : selectedForCompare) {
            View colView = getLayoutInflater().inflate(R.layout.item_plan_card, columnsLayout, false);
            colView.setLayoutParams(new LinearLayout.LayoutParams(600, ViewGroup.LayoutParams.WRAP_CONTENT));
            colView.setPadding(8, 8, 8, 8);

            TextView tvPrice = colView.findViewById(R.id.tv_price);
            TextView tvValidity = colView.findViewById(R.id.tv_validity);
            TextView tvData = colView.findViewById(R.id.tv_daily_data);
            TextView tvVoice = colView.findViewById(R.id.tv_voice_sms);
            TextView tvOp = colView.findViewById(R.id.tv_operator_badge);

            double perDay = p.validityDays > 0 ? p.price / p.validityDays : p.price;
            tvPrice.setText("₹" + (int) p.price + "\n(₹" + String.format(Locale.US, "%.2f", perDay) + "/day)");
            tvValidity.setText(p.validityDays + " Days");
            tvData.setText(p.dailyDataGb > 0 ? p.dailyDataGb + " GB/day" : p.totalDataGb + " GB Total");
            tvVoice.setText(p.voiceBenefit);
            tvOp.setText(p.operatorCode);

            colView.findViewById(R.id.cb_compare_select).setVisibility(View.GONE);
            colView.findViewById(R.id.btn_find_best_deal).setOnClickListener(v -> {
                dialog.dismiss();
                onFindBestDeal(p);
            });

            columnsLayout.addView(colView);
        }

        dialogBinding.btnCloseCompare.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
