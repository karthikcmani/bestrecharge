package com.bestrecharge.app.ui.profile;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.bestrecharge.app.R;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.databinding.FragmentProfileBinding;
import com.bestrecharge.app.engine.UserPreferences;
import com.bestrecharge.app.inspection.ProviderInspectionManager;
import com.bestrecharge.app.ui.dialogs.ChangeNumberDialog;
import com.bestrecharge.app.ui.inspection.ProviderIntelligenceActivity;
import com.bestrecharge.app.utils.UpiRedirectionManager;

import java.util.ArrayList;
import java.util.List;

public class ProfileFragment extends Fragment {

    private FragmentProfileBinding binding;
    private ProfileViewModel viewModel;
    private List<SimProfileEntity> currentSims;
    private boolean isBindingPrefs = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(ProfileViewModel.class);

        viewModel.getAllSims().observe(getViewLifecycleOwner(), sims -> {
            currentSims = sims;
            bindSimCards(sims);
        });

        viewModel.getUserPreferences().observe(getViewLifecycleOwner(), prefs -> {
            if (prefs != null) {
                bindUserPreferences(prefs);
            }
        });

        binding.rowProfSim1.setOnClickListener(v -> {
            if (currentSims != null && !currentSims.isEmpty() && getContext() != null) {
                openSimActionDialog(currentSims.get(0));
            }
        });

        binding.rowProfSim2.setOnClickListener(v -> {
            if (currentSims != null && currentSims.size() > 1 && getContext() != null) {
                openSimActionDialog(currentSims.get(1));
            }
        });

        setupPreferenceListeners();

        binding.btnProfOpenInspection.setOnClickListener(v ->
                startActivity(new Intent(getContext(), ProviderIntelligenceActivity.class)));

        binding.btnProfA11ySettings.setOnClickListener(v -> {
            if (getContext() != null) {
                startActivity(ProviderInspectionManager.getInstance(getContext()).getAccessibilitySettingsIntent());
            }
        });

        binding.btnProfResetDb.setOnClickListener(v -> {
            if (getContext() == null) return;
            new AlertDialog.Builder(getContext())
                    .setTitle("Clear All Stored Data")
                    .setMessage("Delete all extracted plans, imported offers, savings history, SIM entries, and preferences from local Room storage?")
                    .setPositiveButton("Clear Everything", (d, w) ->
                            viewModel.clearAllStoredData(() -> {
                                if (getActivity() != null) {
                                    getActivity().runOnUiThread(() ->
                                            Toast.makeText(getContext(), "All stored local data cleared.", Toast.LENGTH_SHORT).show());
                                }
                            }))
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void bindSimCards(List<SimProfileEntity> sims) {
        if (binding == null) return;
        if (sims == null || sims.isEmpty()) {
            binding.tvProfSim1Number.setText("Mobile number unavailable from SIM information.");
            binding.tvProfSim1Op.setText("Tap to configure number, operator & circle");
            binding.rowProfSim2.setVisibility(View.GONE);
            return;
        }

        SimProfileEntity s1 = sims.get(0);
        String n1 = (s1.mobileNumber != null && !s1.mobileNumber.isEmpty())
                ? "+" + (s1.countryCode != null ? s1.countryCode : "91") + " " + s1.mobileNumber
                : "Mobile number unavailable from SIM information.";
        binding.tvProfSim1Number.setText(n1 + " (" + s1.simSlot + (s1.isPrimary ? " - Active)" : ")"));
        binding.tvProfSim1Op.setText(s1.operatorName + " • " + s1.circleName + " • " + s1.sourceIndicator);

        if (sims.size() > 1) {
            SimProfileEntity s2 = sims.get(1);
            binding.rowProfSim2.setVisibility(View.VISIBLE);
            String n2 = (s2.mobileNumber != null && !s2.mobileNumber.isEmpty())
                    ? "+" + (s2.countryCode != null ? s2.countryCode : "91") + " " + s2.mobileNumber
                    : "Mobile number unavailable from SIM information.";
            binding.tvProfSim2Number.setText(n2 + " (" + s2.simSlot + (s2.isPrimary ? " - Active)" : ")"));
            binding.tvProfSim2Op.setText(s2.operatorName + " • " + s2.circleName + " • " + s2.sourceIndicator);
        } else {
            binding.rowProfSim2.setVisibility(View.GONE);
        }
    }

    private void openSimActionDialog(SimProfileEntity sim) {
        if (getContext() == null) return;
        if (!sim.isPrimary) {
            String[] opts = {"Set as Active Recharge SIM", "Edit Number / Operator"};
            new AlertDialog.Builder(getContext())
                    .setTitle(sim.simSlot + " (" + sim.operatorName + ")")
                    .setItems(opts, (d, which) -> {
                        if (which == 0) {
                            viewModel.setPrimarySim(sim.id);
                        } else {
                            new ChangeNumberDialog(getContext(), sim, updated -> {}).show();
                        }
                    })
                    .show();
        } else {
            new ChangeNumberDialog(getContext(), sim, updated -> {}).show();
        }
    }

    private void bindUserPreferences(UserPreferences prefs) {
        if (binding == null) return;
        isBindingPrefs = true;
        binding.cbPaytm.setChecked(prefs.installedPaymentApps.contains("PAYTM"));
        binding.swPaytmInactive.setChecked(prefs.isPaytmNewOrInactive60d);
        binding.swPaytmInactive.setEnabled(binding.cbPaytm.isChecked());
        binding.cbBhim.setChecked(prefs.installedPaymentApps.contains("BHIM"));
        binding.cbPhonepe.setChecked(prefs.installedPaymentApps.contains("PHONEPE"));
        binding.cbGpay.setChecked(prefs.installedPaymentApps.contains("GPAY"));
        binding.cbAmazonpay.setChecked(prefs.installedPaymentApps.contains("AMAZONPAY"));
        binding.swRupayCard.setChecked(prefs.hasRupayCreditCard);
        isBindingPrefs = false;
    }

    private void setupPreferenceListeners() {
        View.OnClickListener saveTrigger = v -> persistCurrentPreferences();
        binding.cbPaytm.setOnClickListener(saveTrigger);
        binding.swPaytmInactive.setOnClickListener(saveTrigger);
        binding.cbBhim.setOnClickListener(saveTrigger);
        binding.cbPhonepe.setOnClickListener(saveTrigger);
        binding.cbGpay.setOnClickListener(saveTrigger);
        binding.cbAmazonpay.setOnClickListener(saveTrigger);
        binding.swRupayCard.setOnClickListener(saveTrigger);
    }

    private void persistCurrentPreferences() {
        if (isBindingPrefs || binding == null) return;
        UserPreferences prefs = new UserPreferences();
        prefs.installedPaymentApps.clear();
        if (binding.cbPaytm.isChecked()) prefs.installedPaymentApps.add("PAYTM");
        if (binding.cbBhim.isChecked()) prefs.installedPaymentApps.add("BHIM");
        if (binding.cbPhonepe.isChecked()) prefs.installedPaymentApps.add("PHONEPE");
        if (binding.cbGpay.isChecked()) prefs.installedPaymentApps.add("GPAY");
        if (binding.cbAmazonpay.isChecked()) prefs.installedPaymentApps.add("AMAZONPAY");
        if (binding.swRupayCard.isChecked()) prefs.installedPaymentApps.add("BANK_CARD");

        binding.swPaytmInactive.setEnabled(binding.cbPaytm.isChecked());
        prefs.isPaytmNewOrInactive60d = binding.swPaytmInactive.isChecked();
        prefs.hasRupayCreditCard = binding.swRupayCard.isChecked();

        viewModel.saveUserPreferences(prefs);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null && getContext() != null) {
            boolean enabled = ProviderInspectionManager.getInstance(getContext()).isAccessibilityServiceEnabled();
            binding.tvProfA11yStatus.setText(enabled
                    ? "● Accessibility Service is ENABLED for guided provider scans."
                    : "⚠️ Accessibility Service is DISABLED. Enable it to auto-inspect Vi, Jio, Airtel, or BSNL.");
            binding.tvProfA11yStatus.setTextColor(getResources().getColor(
                    enabled ? R.color.savings_green_dark : R.color.warning_amber, null));

            List<UpiRedirectionManager.UpiAppInfo> upiApps = UpiRedirectionManager.discoverInstalledUpiApps(getContext());
            if (upiApps.isEmpty()) {
                binding.tvProfUpiDetected.setText("Installed UPI apps: None detected");
            } else {
                List<String> names = new ArrayList<>();
                for (UpiRedirectionManager.UpiAppInfo a : upiApps) {
                    names.add(a.displayName);
                }
                binding.tvProfUpiDetected.setText("Detected UPI apps: " + android.text.TextUtils.join(", ", names));
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
