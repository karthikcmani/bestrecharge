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
import com.bestrecharge.app.data.local.DataStatuses;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.databinding.FragmentHomeBinding;
import com.bestrecharge.app.engine.DealBreakdown;
import com.bestrecharge.app.engine.RechargePreference;
import com.bestrecharge.app.engine.RecommendationEngine;
import com.bestrecharge.app.inspection.ProviderInspectionManager;
import com.bestrecharge.app.inspection.ProviderInspectionSession;
import com.bestrecharge.app.inspection.ProviderSessionManager;
import com.bestrecharge.app.telephony.SimDetectorManager;
import com.bestrecharge.app.ui.deals.BestDealActivity;
import com.bestrecharge.app.ui.dialogs.ChangeNumberDialog;
import com.bestrecharge.app.ui.inspection.ProviderIntelligenceActivity;
import com.bestrecharge.app.ui.main.MainActivity;
import com.bestrecharge.app.ui.ocr.ScreenshotImportActivity;
import com.bestrecharge.app.utils.ProviderAppLauncher;
import com.bestrecharge.app.utils.TelecomRedirectionHelper;

import java.util.ArrayList;
import java.util.List;

public class HomeFragment extends Fragment {

    private FragmentHomeBinding binding;
    private HomeViewModel viewModel;
    private List<SimProfileEntity> allSims;
    private SimProfileEntity currentSim;
    private String currentPlanId = null;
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
                        if (getContext() != null) {
                            SimDetectorManager.registerReactiveListeners(getContext(), createSimListener());
                        }
                    } else {
                        Toast.makeText(getContext(),
                                "Telephony permission denied. Tap Change to enter mobile number & operator manually.",
                                Toast.LENGTH_LONG).show();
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

        binding.btnChangeNumber.setOnClickListener(v -> openChangeNumberDialog());

        binding.btnOpenProviderDirect.setOnClickListener(v -> openConfiguredProviderApp());
        binding.btnProviderHandsetAction.setOnClickListener(v -> handleProviderInspectionAction());
        binding.cardProviderAppStatus.setOnClickListener(v -> handleProviderInspectionAction());

        binding.chipGroupPreferences.setOnCheckedStateChangeListener((group, checkedIds) -> handleMultiPreferencesChanged(checkedIds));

        binding.btnResetHomeFilters.setOnClickListener(v -> resetPreferenceChips());
        binding.btnEmptyInspectProvider.setOnClickListener(v -> startActivity(new Intent(getContext(), ProviderIntelligenceActivity.class)));
        binding.btnEmptyAddPlan.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).navigateToTab(R.id.navigation_compare);
            }
        });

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

        if (getContext() != null) {
            if (SimDetectorManager.hasTelephonyPermissions(getContext())) {
                detectDeviceSims();
                SimDetectorManager.registerReactiveListeners(getContext(), createSimListener());
            } else {
                android.content.SharedPreferences sp = getContext().getSharedPreferences("bestrecharge_prefs", android.content.Context.MODE_PRIVATE);
                if (!sp.getBoolean("telephony_prompted", false)) {
                    sp.edit().putBoolean("telephony_prompted", true).apply();
                    checkAndDetectSim();
                }
            }
        }
    }

    private void openChangeNumberDialog() {
        if (getContext() != null) {
            new ChangeNumberDialog(getContext(), currentSim, selectedSim -> {
                currentSim = selectedSim;
                bindSimDetails(selectedSim);
                Toast.makeText(getContext(), "Updated active number (" + selectedSim.operatorName + ")", Toast.LENGTH_SHORT).show();
            }).show();
        }
    }

    private void showDualSimSwitcher() {
        if (getContext() == null || allSims == null || allSims.size() < 2) return;
        String[] labels = new String[allSims.size()];
        for (int i = 0; i < allSims.size(); i++) {
            SimProfileEntity s = allSims.get(i);
            String num = (s.mobileNumber != null && !s.mobileNumber.isEmpty()) ? "+" + s.countryCode + " " + s.mobileNumber : "Unavailable";
            labels[i] = s.simSlot + ": " + s.operatorName + " (" + num + ")";
        }
        new androidx.appcompat.app.AlertDialog.Builder(getContext())
                .setTitle("Switch Active SIM")
                .setItems(labels, (d, idx) -> viewModel.setPrimarySim(allSims.get(idx).id))
                .show();
    }

    private void openBestDealScreen() {
        if (currentTopDeal == null || currentPlanId == null) return;
        Intent intent = new Intent(getContext(), BestDealActivity.class);
        intent.putExtra("PLAN_ID", currentPlanId);
        startActivity(intent);
    }

    private void resetPreferenceChips() {
        binding.chipGroupPreferences.clearCheck();
        binding.chipPrefAll.setChecked(true);
    }

    private void bindSimDetails(SimProfileEntity sim) {
        if (binding == null || sim == null) return;
        String slotHeader = (sim.simSlot != null ? sim.simSlot.toUpperCase() : "SIM 1")
                + (sim.simState != null && !"UNKNOWN".equals(sim.simState) ? " • " + sim.simState : "");
        binding.tvSimSlot.setText(slotHeader);

        String cc = (sim.countryCode != null && !sim.countryCode.isEmpty()) ? "+" + sim.countryCode : "+91";
        String rawNum = sim.mobileNumber != null ? sim.mobileNumber.trim() : "";
        if (!rawNum.isEmpty()) {
            binding.tvMobileNumber.setText(cc + " " + rawNum);
        } else {
            binding.tvMobileNumber.setText("Mobile number unavailable from SIM information.");
        }

        String opName = (sim.operatorName != null && !sim.operatorName.isEmpty()) ? sim.operatorName : "Operator Unverified";
        String circleName = (sim.circleName != null && !sim.circleName.isEmpty()) ? sim.circleName : "Select Circle";
        String billing = SimProfileEntity.BILLING_UNKNOWN.equals(sim.subscriptionType)
                ? ""
                : (" (" + sim.subscriptionType + ")");
        String mccTag = (sim.mccMnc != null && !sim.mccMnc.isEmpty()) ? " • " + sim.mccMnc : "";

        binding.tvOperatorCircle.setText(opName + " • " + circleName + billing + mccTag);
        binding.tvSimSourceBadge.setText(sim.sourceIndicator != null ? sim.sourceIndicator : DataStatuses.SOURCE_NOT_AVAILABLE);

        updateProviderHandsetStatus();
        viewModel.setOperator(sim.operatorCode);
    }

    private void updateProviderHandsetStatus() {
        if (currentSim == null || getContext() == null || binding == null) return;
        String rawOp = currentSim.operatorCode;
        if (rawOp == null || rawOp.trim().isEmpty() || "UNKNOWN".equalsIgnoreCase(rawOp)) {
            binding.tvProviderHandsetStatus.setText("Telecom operator unrecognized. Tap Change to select Vi, Jio, Airtel or BSNL.");
            binding.tvProviderHandsetStatus.setTextColor(getResources().getColor(R.color.on_surface_muted, null));
            binding.btnOpenProviderDirect.setText("Select");
            binding.btnProviderHandsetAction.setText("Inspector");
            return;
        }
        String op = rawOp.trim().toUpperCase();

        ProviderAppLauncher.AppDiscoveryInfo info = ProviderAppLauncher.discoverProviderApp(getContext(), op);
        boolean a11yReady = ProviderInspectionManager.getInstance(getContext()).isAccessibilityServiceEnabled();
        ProviderInspectionSession paused = ProviderSessionManager.getInstance().getActiveSession();

        if (!info.isInstalled) {
            binding.tvProviderHandsetStatus.setText(info.statusMessage);
            binding.tvProviderHandsetStatus.setTextColor(getResources().getColor(R.color.on_surface_muted, null));
            binding.btnOpenProviderDirect.setText("Install");
            binding.btnProviderHandsetAction.setText("Inspector");
        } else if (!info.canLaunch) {
            binding.tvProviderHandsetStatus.setText(info.statusMessage);
            binding.tvProviderHandsetStatus.setTextColor(getResources().getColor(R.color.warning_amber, null));
            binding.btnOpenProviderDirect.setText("Open");
            binding.btnProviderHandsetAction.setText("Inspector");
        } else {
            String openLabel = "Open " + op;
            binding.btnOpenProviderDirect.setText(openLabel);
            if (paused != null && paused.isActive()) {
                binding.tvProviderHandsetStatus.setText("● Active " + paused.providerCode + " inspection (" + paused.getCollectedPlansCount() + " plans, " + paused.getCollectedOffersCount() + " offers)");
                binding.btnProviderHandsetAction.setText("Resume");
            } else if (a11yReady) {
                binding.tvProviderHandsetStatus.setText("● " + info.statusMessage + " • Accessibility Enabled");
                binding.tvProviderHandsetStatus.setTextColor(getResources().getColor(R.color.savings_green_dark, null));
                binding.btnProviderHandsetAction.setText("Inspect");
            } else {
                binding.tvProviderHandsetStatus.setText("● " + info.statusMessage + " • Enable Accessibility to scan");
                binding.tvProviderHandsetStatus.setTextColor(getResources().getColor(R.color.on_surface_muted, null));
                binding.btnProviderHandsetAction.setText("Setup");
            }
        }
    }

    private void openConfiguredProviderApp() {
        if (currentSim == null || getContext() == null) return;
        String rawOp = currentSim.operatorCode;
        if (rawOp == null || rawOp.trim().isEmpty() || "UNKNOWN".equalsIgnoreCase(rawOp)) {
            openChangeNumberDialog();
            return;
        }
        String op = rawOp.trim().toUpperCase();
        ProviderAppLauncher.AppDiscoveryInfo info = ProviderAppLauncher.discoverProviderApp(getContext(), op);
        if (!info.isInstalled) {
            TelecomRedirectionHelper.openPlayStore(getContext(), info.packageName);
            return;
        }
        if (!ProviderAppLauncher.launchAppMain(getContext(), op)) {
            Toast.makeText(getContext(), "Failed to launch " + ProviderAppLauncher.getDisplayName(op), Toast.LENGTH_LONG).show();
        }
    }

    private void handleProviderInspectionAction() {
        if (getContext() == null) return;
        ProviderInspectionSession paused = ProviderSessionManager.getInstance().getActiveSession();
        if (paused != null && paused.isActive()) {
            ProviderInspectionManager.getInstance(getContext()).resumeInspection();
            return;
        }
        startActivity(new Intent(getContext(), ProviderIntelligenceActivity.class));
    }

    private void handleMultiPreferencesChanged(List<Integer> checkedIds) {
        if (currentSim == null) return;
        String op = (currentSim.operatorCode != null && !"UNKNOWN".equalsIgnoreCase(currentSim.operatorCode))
                ? currentSim.operatorCode : "ALL";

        RechargePreference pref = new RechargePreference();
        pref.operatorCode = op;
        pref.circleCode = currentSim.circleCode != null ? currentSim.circleCode : "IN";

        if (checkedIds == null || checkedIds.isEmpty()) {
            pref.dataAllowance = RechargePreference.DataAllowance.ANY;
            pref.priority = RechargePreference.RankingPriority.BEST_OVERALL_VALUE;
            viewModel.setRechargePreference(pref);
            return;
        }

        List<Integer> activeIds = new ArrayList<>(checkedIds);
        if (activeIds.contains(R.id.chip_pref_all) && activeIds.size() > 1) {
            binding.chipPrefAll.setChecked(false);
            activeIds.remove(Integer.valueOf(R.id.chip_pref_all));
        }

        if (activeIds.contains(R.id.chip_pref_under_100)) pref.maxBudget = 100.0;
        else if (activeIds.contains(R.id.chip_pref_under_200)) pref.maxBudget = 200.0;
        else if (activeIds.contains(R.id.chip_pref_under_300)) pref.maxBudget = 300.0;
        else if (activeIds.contains(R.id.chip_pref_under_500)) pref.maxBudget = 500.0;

        if (activeIds.contains(R.id.chip_pref_validity)) {
            pref.dataAllowance = RechargePreference.DataAllowance.VALIDITY_ONLY;
            pref.priority = RechargePreference.RankingPriority.MAXIMUM_VALIDITY;
        } else if (activeIds.contains(R.id.chip_pref_3_gb)) {
            pref.dataAllowance = RechargePreference.DataAllowance.GB_3_DAY;
        } else if (activeIds.contains(R.id.chip_pref_2_gb)) {
            pref.dataAllowance = RechargePreference.DataAllowance.GB_2_DAY;
        } else if (activeIds.contains(R.id.chip_pref_1_5_gb)) {
            pref.dataAllowance = RechargePreference.DataAllowance.GB_1_5_DAY;
        } else if (activeIds.contains(R.id.chip_pref_1_gb)) {
            pref.dataAllowance = RechargePreference.DataAllowance.GB_1_DAY;
        } else if (activeIds.contains(R.id.chip_pref_daily_data)) {
            pref.dataAllowance = RechargePreference.DataAllowance.DAILY_DATA;
        }

        if (activeIds.contains(R.id.chip_pref_annual)) pref.minValidityDays = 365;
        else if (activeIds.contains(R.id.chip_pref_long_term)) pref.minValidityDays = 84;
        else if (activeIds.contains(R.id.chip_pref_56_days)) pref.minValidityDays = 56;
        else if (activeIds.contains(R.id.chip_pref_28_days)) pref.minValidityDays = 28;

        if (activeIds.contains(R.id.chip_pref_unlimited_calls)) pref.unlimitedCallsRequired = true;
        if (activeIds.contains(R.id.chip_pref_ott)) pref.ottRequired = true;

        if (activeIds.contains(R.id.chip_pref_max_cashback)) {
            pref.priority = RechargePreference.RankingPriority.MAXIMUM_CASHBACK;
        } else if (activeIds.contains(R.id.chip_pref_lowest_cost)) {
            pref.priority = RechargePreference.RankingPriority.LOWEST_EFFECTIVE_COST;
        }

        viewModel.setRechargePreference(pref);
    }

    private void renderRecommendationResult(RecommendationEngine.RecommendationResult result) {
        if (binding == null || result == null) return;
        binding.cardProcessingState.setVisibility(View.GONE);

        if (result.totalPlansEvaluated == 0) {
            this.currentTopDeal = null;
            this.currentPlanId = null;
            binding.cardTopDeal.setVisibility(View.GONE);
            binding.tvTopDealHeading.setVisibility(View.GONE);
            binding.cardNoMatchingPlan.setVisibility(View.VISIBLE);
            binding.tvEmptyPlanTitle.setText("No inspected or added plans available yet.");
            binding.tvEmptyPlanDesc.setText("Inspect your installed telecom app or add real tariff plans in Compare to calculate optimal deals.");
            binding.btnEmptyInspectProvider.setVisibility(View.VISIBLE);
            binding.btnEmptyAddPlan.setVisibility(View.VISIBLE);
            binding.btnResetHomeFilters.setVisibility(View.GONE);
            return;
        }

        if (result.matchingPlansCount == 0 || result.topDeal == null || result.topDeal.rechargePlan == null) {
            this.currentTopDeal = null;
            this.currentPlanId = null;
            binding.cardTopDeal.setVisibility(View.GONE);
            binding.tvTopDealHeading.setVisibility(View.GONE);
            binding.cardNoMatchingPlan.setVisibility(View.VISIBLE);
            binding.tvEmptyPlanTitle.setText("No plans match your selected preferences.");
            binding.tvEmptyPlanDesc.setText("Adjust your budget, validity, or daily data filters to see matching plans.");
            binding.btnEmptyInspectProvider.setVisibility(View.GONE);
            binding.btnEmptyAddPlan.setVisibility(View.GONE);
            binding.btnResetHomeFilters.setVisibility(View.VISIBLE);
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
        String opName = plan.operatorName != null ? plan.operatorName : plan.operatorCode;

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
        SimDetectorManager.detectSimCards(getContext(), createSimListener());
    }

    private SimDetectorManager.OnSimDetectedListener createSimListener() {
        return new SimDetectorManager.OnSimDetectedListener() {
            @Override
            public void onSimsDetected(List<SimProfileEntity> detectedSims) {
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (detectedSims != null && !detectedSims.isEmpty() && binding != null) {
                        SimProfileEntity primary = detectedSims.get(0);
                        for (SimProfileEntity s : detectedSims) {
                            if (s.isPrimary) {
                                primary = s;
                                break;
                            }
                        }
                        currentSim = primary;
                        bindSimDetails(primary);
                    }
                });
            }

            @Override
            public void onPermissionDenied() {
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (getContext() != null) {
                        Toast.makeText(getContext(), "Telephony permission required to read hardware SIM.", Toast.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public void onError(String message) {
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (getContext() != null) Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
                });
            }
        };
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
