package com.bestrecharge.app.ui.home;

import android.Manifest;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.bestrecharge.app.R;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.databinding.FragmentHomeBinding;
import com.bestrecharge.app.engine.DealBreakdown;
import com.bestrecharge.app.engine.RechargePreference;
import com.bestrecharge.app.engine.RecommendationEngine;
import com.bestrecharge.app.inspection.ProviderInspectionManager;
import com.bestrecharge.app.telephony.SimDetectorManager;
import com.bestrecharge.app.ui.deals.BestDealActivity;
import com.bestrecharge.app.ui.dialogs.ChangeNumberDialog;
import com.bestrecharge.app.ui.inspection.ProviderIntelligenceActivity;
import com.bestrecharge.app.ui.main.MainActivity;
import com.bestrecharge.app.ui.ocr.ScreenshotImportActivity;
import com.bestrecharge.app.utils.TelecomRedirectionHelper;

import java.util.ArrayList;
import java.util.List;

public class HomeFragment extends Fragment {

    private FragmentHomeBinding binding;
    private HomeViewModel viewModel;
    private List<SimProfileEntity> allSims;
    private SimProfileEntity currentSim;
    private String currentPlanId = "vi_349_hero";
    private DealBreakdown currentTopDeal;

    private ActivityResultLauncher<String[]> telephonyPermissionLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        telephonyPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    boolean granted = false;
                    for (Boolean g : result.values()) {
                        if (Boolean.TRUE.equals(g)) {
                            granted = true;
                            break;
                        }
                    }
                    if (granted) {
                        detectDeviceSims();
                    } else {
                        Toast.makeText(getContext(), "SIM permission denied. Tap Change to enter any number manually.", Toast.LENGTH_SHORT).show();
                    }
                }
        );
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(HomeViewModel.class);

        viewModel.getAllSims().observe(getViewLifecycleOwner(), sims -> {
            allSims = sims;
            if (binding != null) {
                binding.btnSwitchSim.setVisibility(sims != null && sims.size() > 1 ? View.VISIBLE : View.GONE);
            }
        });

        viewModel.getPrimarySim().observe(getViewLifecycleOwner(), sim -> {
            if (sim != null) {
                currentSim = sim;
                bindSimDetails(sim);
            }
        });

        viewModel.getRecommendationResult().observe(getViewLifecycleOwner(), this::renderRecommendationResult);

        binding.btnAutoDetectSim.setOnClickListener(v -> checkAndDetectSim());

        binding.btnSwitchSim.setOnClickListener(v -> showDualSimSwitcher());

        binding.btnChangeNumber.setOnClickListener(v -> {
            if (getContext() != null) {
                new ChangeNumberDialog(getContext(), currentSim, selectedSim -> {
                    currentSim = selectedSim;
                    bindSimDetails(selectedSim);
                    Toast.makeText(getContext(), "Updated active number (" + selectedSim.operatorName + ")", Toast.LENGTH_SHORT).show();
                }).show();
            }
        });

        binding.btnProviderHandsetAction.setOnClickListener(v -> handleProviderHandsetAction());
        binding.cardProviderAppStatus.setOnClickListener(v -> handleProviderHandsetAction());

        binding.chipGroupPreferences.setOnCheckedStateChangeListener((group, checkedIds) -> handleMultiPreferencesChanged(checkedIds));

        binding.btnResetHomeFilters.setOnClickListener(v -> resetPreferenceChips());

        binding.btnInspectDeal.setOnClickListener(v -> openBestDealScreen());
        binding.cardTopDeal.setOnClickListener(v -> openBestDealScreen());

        binding.btnOcrImport.setOnClickListener(v -> startActivity(new Intent(getContext(), ScreenshotImportActivity.class)));

        binding.cardActionCompare.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).navigateToTab(R.id.navigation_compare);
            }
        });

        binding.cardActionOffers.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).navigateToTab(R.id.navigation_offers);
            }
        });

        if (getContext() != null && SimDetectorManager.hasTelephonyPermissions(getContext())) {
            detectDeviceSims();
        }
    }

    private void showDualSimSwitcher() {
        if (getContext() == null || allSims == null || allSims.size() < 2) return;
        String[] labels = new String[allSims.size()];
        for (int i = 0; i < allSims.size(); i++) {
            SimProfileEntity s = allSims.get(i);
            String num = (s.mobileNumber != null && !s.mobileNumber.isEmpty()) ? "+91 " + s.mobileNumber : "Number Unavailable";
            labels[i] = s.simSlot + ": " + s.operatorName + " (" + num + ")";
        }
        new androidx.appcompat.app.AlertDialog.Builder(getContext())
                .setTitle("Switch Active SIM")
                .setItems(labels, (d, idx) -> {
                    SimProfileEntity chosen = allSims.get(idx);
                    viewModel.setPrimarySim(chosen.id);
                })
                .show();
    }

    private void openBestDealScreen() {
        if (currentTopDeal == null) return;
        Intent intent = new Intent(getContext(), BestDealActivity.class);
        intent.putExtra("PLAN_ID", currentPlanId);
        startActivity(intent);
    }

    private void resetPreferenceChips() {
        binding.chipGroupPreferences.clearCheck();
        binding.chipPrefAll.setChecked(true);
    }

    private void bindSimDetails(SimProfileEntity sim) {
        binding.tvSimSlot.setText(sim.simSlot != null ? sim.simSlot.toUpperCase() : "ACTIVE RECHARGE");
        String rawNum = sim.mobileNumber != null ? sim.mobileNumber.replaceAll("[^0-9]", "") : "";
        String numberDisplay;
        if (rawNum.length() == 10) {
            numberDisplay = "+91 " + rawNum.substring(0, 5) + " " + rawNum.substring(5);
        } else if (!rawNum.isEmpty()) {
            numberDisplay = "+91 " + rawNum;
        } else {
            numberDisplay = "Number Unavailable (Tap Change)";
        }
        binding.tvMobileNumber.setText(numberDisplay);
        String opName = sim.operatorName != null ? sim.operatorName : "Vodafone Idea (Vi)";
        String circleName = sim.circleName != null ? sim.circleName : "Pan India";
        String sourceTag = SimProfileEntity.STATE_USER_CONFIRMED.equals(sim.detectionState) ? " • Verified"
                : (SimProfileEntity.STATE_NUMBER_AVAILABLE.equals(sim.detectionState) ? " • Auto-Detected"
                : (SimProfileEntity.STATE_SIM_NOT_AVAILABLE.equals(sim.detectionState) ? " • No Hardware SIM" : " • Number Unavailable"));
        binding.tvOperatorCircle.setText(opName + " • " + circleName + (sim.isPrepaid ? " (Prepaid)" : " (Postpaid)") + sourceTag);

        updateProviderHandsetStatus();
        viewModel.setOperator(sim.operatorCode);
    }

    private void updateProviderHandsetStatus() {
        if (currentSim == null || getContext() == null) return;
        String op = (currentSim.operatorCode != null && !"UNKNOWN".equalsIgnoreCase(currentSim.operatorCode))
                ? currentSim.operatorCode.toUpperCase() : "VI";
        String opName = TelecomRedirectionHelper.getOperatorDisplayName(op);
        boolean installed = TelecomRedirectionHelper.isProviderAppInstalled(getContext(), op);
        boolean a11yReady = ProviderInspectionManager.getInstance(getContext()).isAccessibilityServiceEnabled();

        if (installed && a11yReady) {
            binding.tvProviderHandsetStatus.setText("● " + opName + " installed • Guided inspection ready");
            binding.tvProviderHandsetStatus.setTextColor(getResources().getColor(R.color.savings_green_dark, null));
            binding.btnProviderHandsetAction.setText("Inspect " + opName);
        } else if (installed) {
            binding.tvProviderHandsetStatus.setText("● " + opName + " installed • Enable Accessibility for auto-scan");
            binding.tvProviderHandsetStatus.setTextColor(getResources().getColor(R.color.on_surface_muted, null));
            binding.btnProviderHandsetAction.setText("Setup Scan");
        } else {
            binding.tvProviderHandsetStatus.setText("⚠️ " + opName + " not installed on device (Offline tariff active)");
            binding.tvProviderHandsetStatus.setTextColor(getResources().getColor(R.color.on_surface_muted, null));
            binding.btnProviderHandsetAction.setText("Install App");
        }
    }

    private void handleProviderHandsetAction() {
        if (currentSim == null || getContext() == null) return;
        String op = (currentSim.operatorCode != null && !"UNKNOWN".equalsIgnoreCase(currentSim.operatorCode))
                ? currentSim.operatorCode.toUpperCase() : "VI";
        boolean installed = TelecomRedirectionHelper.isProviderAppInstalled(getContext(), op);

        if (installed) {
            startActivity(new Intent(getContext(), ProviderIntelligenceActivity.class));
        } else {
            TelecomRedirectionHelper.openPlayStore(getContext(), TelecomRedirectionHelper.getPackageForOperator(op));
        }
    }

    private void handleMultiPreferencesChanged(List<Integer> checkedIds) {
        if (currentSim == null) return;
        String op = (currentSim.operatorCode != null && !"UNKNOWN".equalsIgnoreCase(currentSim.operatorCode))
                ? currentSim.operatorCode : "VI";

        RechargePreference pref = new RechargePreference();
        pref.operatorCode = op;
        pref.circleCode = currentSim.circleCode != null ? currentSim.circleCode : "IN";

        if (checkedIds == null || checkedIds.isEmpty()) {
            pref.dataAllowance = RechargePreference.DataAllowance.ANY;
            pref.priority = RechargePreference.RankingPriority.BEST_OVERALL_VALUE;
            triggerProcessingAnimation("Evaluating all plans across data, validity & cashback...");
            viewModel.setRechargePreference(pref);
            return;
        }

        List<Integer> activeIds = new ArrayList<>(checkedIds);
        if (activeIds.contains(R.id.chip_pref_all) && activeIds.size() > 1) {
            binding.chipPrefAll.setChecked(false);
            activeIds.remove(Integer.valueOf(R.id.chip_pref_all));
        }

        List<String> activeFilterNames = new ArrayList<>();

        // Strict budget limits (tightest selected cap applies)
        if (activeIds.contains(R.id.chip_pref_under_100)) {
            pref.maxBudget = 100.0;
            activeFilterNames.add("Under ₹100");
        } else if (activeIds.contains(R.id.chip_pref_under_200)) {
            pref.maxBudget = 200.0;
            activeFilterNames.add("Under ₹200");
        } else if (activeIds.contains(R.id.chip_pref_under_300)) {
            pref.maxBudget = 300.0;
            activeFilterNames.add("Under ₹300");
        } else if (activeIds.contains(R.id.chip_pref_under_500)) {
            pref.maxBudget = 500.0;
            activeFilterNames.add("Under ₹500");
        }

        // Data & Validity Category (strict matching)
        if (activeIds.contains(R.id.chip_pref_validity)) {
            pref.dataAllowance = RechargePreference.DataAllowance.VALIDITY_ONLY;
            pref.priority = RechargePreference.RankingPriority.MAXIMUM_VALIDITY;
            activeFilterNames.add("Validity Only");
        } else if (activeIds.contains(R.id.chip_pref_3_gb)) {
            pref.dataAllowance = RechargePreference.DataAllowance.GB_3_DAY;
            activeFilterNames.add("3 GB/day");
        } else if (activeIds.contains(R.id.chip_pref_2_gb)) {
            pref.dataAllowance = RechargePreference.DataAllowance.GB_2_DAY;
            activeFilterNames.add("2+ GB/day");
        } else if (activeIds.contains(R.id.chip_pref_1_5_gb)) {
            pref.dataAllowance = RechargePreference.DataAllowance.GB_1_5_DAY;
            activeFilterNames.add("1.5+ GB/day");
        } else if (activeIds.contains(R.id.chip_pref_1_gb)) {
            pref.dataAllowance = RechargePreference.DataAllowance.GB_1_DAY;
            activeFilterNames.add("1+ GB/day");
        } else if (activeIds.contains(R.id.chip_pref_daily_data)) {
            pref.dataAllowance = RechargePreference.DataAllowance.DAILY_DATA;
            activeFilterNames.add("Daily Data");
        }

        // Minimum Validity threshold (longest selected requirement applies)
        if (activeIds.contains(R.id.chip_pref_annual)) {
            pref.minValidityDays = 365;
            activeFilterNames.add("365 Days");
        } else if (activeIds.contains(R.id.chip_pref_long_term)) {
            pref.minValidityDays = 84;
            activeFilterNames.add("84+ Days");
        } else if (activeIds.contains(R.id.chip_pref_56_days)) {
            pref.minValidityDays = 56;
            activeFilterNames.add("56+ Days");
        } else if (activeIds.contains(R.id.chip_pref_28_days)) {
            pref.minValidityDays = 28;
            activeFilterNames.add("28+ Days");
        }

        if (activeIds.contains(R.id.chip_pref_unlimited_calls)) {
            pref.unlimitedCallsRequired = true;
            activeFilterNames.add("Unlimited Calls");
        }
        if (activeIds.contains(R.id.chip_pref_ott)) {
            pref.ottRequired = true;
            activeFilterNames.add("OTT Included");
        }

        if (activeIds.contains(R.id.chip_pref_max_cashback)) {
            pref.priority = RechargePreference.RankingPriority.MAXIMUM_CASHBACK;
            activeFilterNames.add("Max Cashback");
        } else if (activeIds.contains(R.id.chip_pref_lowest_cost)) {
            pref.priority = RechargePreference.RankingPriority.LOWEST_EFFECTIVE_COST;
            activeFilterNames.add("Lowest Cost");
        }

        String filterDesc = android.text.TextUtils.join(" • ", activeFilterNames);
        triggerProcessingAnimation("Filtering: " + (filterDesc.isEmpty() ? "best deals" : filterDesc) + "...");
        viewModel.setRechargePreference(pref);
    }

    private void triggerProcessingAnimation(String statusText) {
        binding.cardProcessingState.setVisibility(View.VISIBLE);
        binding.tvProcessingStatus.setText(statusText);

        binding.cardProcessingState.postDelayed(() -> {
            if (binding != null) {
                binding.cardProcessingState.setVisibility(View.GONE);
            }
        }, 450);
    }

    private void renderRecommendationResult(RecommendationEngine.RecommendationResult result) {
        if (binding == null || result == null) return;
        binding.cardProcessingState.setVisibility(View.GONE);

        if (result.matchingPlansCount == 0 || result.topDeal == null || result.topDeal.rechargePlan == null) {
            this.currentTopDeal = null;
            binding.cardTopDeal.setVisibility(View.GONE);
            binding.tvTopDealHeading.setVisibility(View.GONE);
            binding.cardNoMatchingPlan.setVisibility(View.VISIBLE);
            return;
        }

        binding.cardNoMatchingPlan.setVisibility(View.GONE);
        binding.cardTopDeal.setVisibility(View.VISIBLE);
        binding.tvTopDealHeading.setVisibility(View.VISIBLE);
        bindTopDeal(result.topDeal);
    }

    private void bindTopDeal(DealBreakdown deal) {
        this.currentTopDeal = deal;
        RechargePlanEntity plan = deal.rechargePlan;
        currentPlanId = plan.id;
        String opName = plan.operatorName != null ? plan.operatorName : "Vi";

        binding.tvTopDealHeading.setText("TOP RECOMMENDED DEAL FOR " + opName.toUpperCase());
        binding.tvDealBadgeLabel.setText(deal.actionLabel != null ? deal.actionLabel : "BEST DEAL");
        binding.tvDealSaveAmount.setText("Save ₹" + (int) deal.totalPotentialSavings);
        binding.tvDealPlanTitle.setText(opName + " " + (plan.planCategory != null ? plan.planCategory.replace("_", " ") : "") + " ₹" + (int) plan.price);

        String benefits = plan.validityDays + " Days • " +
                (plan.dailyDataGb > 0 ? plan.dailyDataGb + "GB/day" : plan.totalDataGb + "GB Total") +
                " • " + plan.voiceBenefit;
        if (plan.ottBenefits != null && !plan.ottBenefits.isEmpty()) {
            benefits += " • " + plan.ottBenefits;
        }
        binding.tvDealBenefits.setText(benefits);

        binding.tvMrpPrice.setText("₹" + (int) deal.originalMrp);
        binding.tvPayablePrice.setText("₹" + (int) deal.immediatePayable);
        binding.tvGuaranteedEffectivePrice.setText("₹" + (int) deal.guaranteedEffectiveCost);
        binding.tvEffectivePrice.setText("₹" + (int) deal.potentialEffectiveCost);

        binding.tvDealDailyCost.setText(deal.getDailyCostComparisonString());
        binding.tvDealStackExplanation.setText(deal.explanation + (deal.whyRecommended != null ? " • " + deal.whyRecommended : ""));
    }

    private void checkAndDetectSim() {
        if (getContext() == null) return;
        if (SimDetectorManager.hasTelephonyPermissions(getContext())) {
            detectDeviceSims();
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                telephonyPermissionLauncher.launch(new String[]{
                        Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.READ_PHONE_NUMBERS
                });
            } else {
                telephonyPermissionLauncher.launch(new String[]{
                        Manifest.permission.READ_PHONE_STATE
                });
            }
        }
    }

    private void detectDeviceSims() {
        if (getContext() == null) return;
        SimDetectorManager.detectSimCards(getContext(), new SimDetectorManager.OnSimDetectedListener() {
            @Override
            public void onSimsDetected(List<SimProfileEntity> detectedSims) {
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (detectedSims != null && !detectedSims.isEmpty()) {
                        SimProfileEntity primary = detectedSims.get(0);
                        for (SimProfileEntity s : detectedSims) {
                            if (s.isPrimary) {
                                primary = s;
                                break;
                            }
                        }
                        currentSim = primary;
                        bindSimDetails(primary);

                        if (SimProfileEntity.STATE_SIM_NOT_AVAILABLE.equals(primary.detectionState)) {
                            Toast.makeText(getContext(), "No SIM card detected in slots. Enter any number manually.", Toast.LENGTH_SHORT).show();
                        } else if (primary.mobileNumber == null || primary.mobileNumber.isEmpty()) {
                            Toast.makeText(getContext(), primary.operatorName + " (" + primary.simSlot + ") detected. Carrier didn't expose phone number; tap Change to set.", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }

            @Override
            public void onPermissionNeeded() {
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() ->
                        Toast.makeText(getContext(), "Telephony permission needed to read hardware SIM card.", Toast.LENGTH_SHORT).show());
            }

            @Override
            public void onError(String message) {
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() ->
                        Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show());
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        updateProviderHandsetStatus();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
