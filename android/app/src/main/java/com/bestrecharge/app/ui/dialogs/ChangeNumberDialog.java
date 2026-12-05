package com.bestrecharge.app.ui.dialogs;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.bestrecharge.app.R;
import com.bestrecharge.app.data.local.DataStatuses;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.data.repository.SimRepository;
import com.bestrecharge.app.databinding.DialogChangeNumberBinding;
import com.bestrecharge.app.telephony.PhoneNumberValidator;
import com.bestrecharge.app.telephony.SimDetectorManager;
import com.bestrecharge.app.utils.TelecomNumberSeriesHelper;

public class ChangeNumberDialog extends Dialog {

    public interface OnNumberSelectedListener {
        void onNumberSelected(SimProfileEntity simProfile);
    }

    private DialogChangeNumberBinding binding;
    private final SimProfileEntity currentSim;
    private final OnNumberSelectedListener listener;
    private boolean userPickedOperator = false;

    private static final String[] COUNTRY_CODES = {
            "+91 (IN)", "+1 (US)", "+44 (GB)", "+971 (AE)", "+65 (SG)", "+61 (AU)"
    };
    private static final String[] COUNTRY_REGIONS = {"IN", "US", "GB", "AE", "SG", "AU"};

    private static final String[] CIRCLES = {
            "Select Circle", "Delhi NCR", "Mumbai", "Maharashtra & Goa", "Karnataka",
            "Tamil Nadu", "Andhra Pradesh & Telangana", "Kerala", "Gujarat",
            "Punjab", "West Bengal", "Kolkata", "UP East", "UP West",
            "Bihar & Jharkhand", "Rajasthan", "Madhya Pradesh", "Haryana", "Pan India"
    };

    public ChangeNumberDialog(@NonNull Context context, SimProfileEntity currentSim, OnNumberSelectedListener listener) {
        super(context);
        this.currentSim = currentSim;
        this.listener = listener;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = DialogChangeNumberBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        if (getWindow() != null) {
            getWindow().setLayout(
                    (int) (getContext().getResources().getDisplayMetrics().widthPixels * 0.92),
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }

        binding.spinnerDialogCountry.setAdapter(new ArrayAdapter<>(
                getContext(), android.R.layout.simple_spinner_dropdown_item, COUNTRY_CODES
        ));
        binding.spinnerDialogCircle.setAdapter(new ArrayAdapter<>(
                getContext(), android.R.layout.simple_spinner_dropdown_item, CIRCLES
        ));

        if (currentSim != null) {
            if (currentSim.mobileNumber != null && !currentSim.mobileNumber.isEmpty()) {
                binding.etDialogMobileNumber.setText(currentSim.mobileNumber);
                binding.etDialogMobileNumber.setSelection(currentSim.mobileNumber.length());
            }
            if (currentSim.countryIso != null
                    && (!"UNKNOWN".equalsIgnoreCase(currentSim.operatorCode) || (currentSim.mobileNumber != null && !currentSim.mobileNumber.isEmpty()))) {
                for (int i = 0; i < COUNTRY_REGIONS.length; i++) {
                    if (COUNTRY_REGIONS[i].equalsIgnoreCase(currentSim.countryIso)) {
                        binding.spinnerDialogCountry.setSelection(i);
                        break;
                    }
                }
            }
            if (currentSim.operatorCode != null && !"UNKNOWN".equalsIgnoreCase(currentSim.operatorCode)) {
                selectOperatorRadio(currentSim.operatorCode);
                userPickedOperator = true;
            }
            selectCircleInSpinner(currentSim.circleName);
            if (SimProfileEntity.BILLING_POSTPAID.equalsIgnoreCase(currentSim.subscriptionType)) {
                binding.rbDialogPostpaid.setChecked(true);
            } else if (SimProfileEntity.BILLING_UNKNOWN.equalsIgnoreCase(currentSim.subscriptionType)) {
                binding.rbDialogBillingUnknown.setChecked(true);
            } else {
                binding.rbDialogPrepaid.setChecked(true);
            }
        }

        binding.rgDialogOperators.setOnCheckedChangeListener((group, checkedId) -> {
            if (group.findViewById(checkedId) != null && group.findViewById(checkedId).isPressed()) {
                userPickedOperator = true;
            }
        });

        binding.etDialogMobileNumber.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s != null && s.length() >= 4 && getSelectedRegion().equals("IN")) {
                    TelecomNumberSeriesHelper.AllocationInfo alloc = TelecomNumberSeriesHelper.getAllocation(s.toString());
                    if (alloc != null) {
                        if (!userPickedOperator && binding.rgDialogOperators.getCheckedRadioButtonId() == -1) {
                            selectOperatorRadio(alloc.operatorCode);
                        }
                        if (binding.spinnerDialogCircle.getSelectedItemPosition() == 0) {
                            selectCircleInSpinner(alloc.circleName);
                        }
                    }
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.btnDialogCancel.setOnClickListener(v -> dismiss());

        binding.btnDialogApply.setOnClickListener(v -> {
            String rawInput = binding.etDialogMobileNumber.getText() != null
                    ? binding.etDialogMobileNumber.getText().toString().trim() : "";

            String region = getSelectedRegion();
            PhoneNumberValidator.ValidationResult valRes = PhoneNumberValidator.validate(rawInput, region);
            if (!valRes.isValid) {
                binding.tilDialogMobile.setError(valRes.errorReason);
                Toast.makeText(getContext(), "Invalid number for +" + region + ": " + valRes.errorReason, Toast.LENGTH_LONG).show();
                return;
            }
            binding.tilDialogMobile.setError(null);

            int checkedOpId = binding.rgDialogOperators.getCheckedRadioButtonId();
            if (checkedOpId == -1) {
                Toast.makeText(getContext(), "Please select the telecom operator (Vi, Jio, Airtel, or BSNL).", Toast.LENGTH_SHORT).show();
                return;
            }

            String opCode = "VI";
            if (checkedOpId == R.id.rb_dialog_jio) opCode = "JIO";
            else if (checkedOpId == R.id.rb_dialog_airtel) opCode = "AIRTEL";
            else if (checkedOpId == R.id.rb_dialog_bsnl) opCode = "BSNL";

            String opName = SimDetectorManager.mapCarrierToFullName(opCode);

            String subType = SimProfileEntity.BILLING_UNKNOWN;
            boolean isPrepaid = true;
            if (binding.rbDialogPrepaid.isChecked()) {
                subType = SimProfileEntity.BILLING_PREPAID;
                isPrepaid = true;
            } else if (binding.rbDialogPostpaid.isChecked()) {
                subType = SimProfileEntity.BILLING_POSTPAID;
                isPrepaid = false;
            }

            String circle = (String) binding.spinnerDialogCircle.getSelectedItem();
            if (circle == null || "Select Circle".equals(circle)) circle = "Pan India";

            boolean verified = binding.cbDialogUserVerified.isChecked();
            String targetSimId = (currentSim != null && currentSim.id != null && !"sim_none".equals(currentSim.id))
                    ? currentSim.id : "sim_user_1";
            String slotName = (currentSim != null && currentSim.simSlot != null && !"No Active SIM".equals(currentSim.simSlot))
                    ? currentSim.simSlot : "SIM 1";

            SimProfileEntity updatedSim = new SimProfileEntity(
                    targetSimId,
                    valRes.nationalNumber,
                    opCode,
                    opName,
                    mapCircleToCode(circle),
                    circle,
                    slotName,
                    isPrepaid,
                    true,
                    currentSim != null ? currentSim.subscriptionId : -1,
                    currentSim != null && currentSim.carrierName != null && !currentSim.carrierName.isEmpty() ? currentSim.carrierName : opName,
                    currentSim != null ? currentSim.mccMnc : "",
                    valRes.regionCode.toLowerCase(),
                    currentSim != null && currentSim.simState != null ? currentSim.simState : "READY",
                    verified ? SimProfileEntity.STATE_USER_CONFIRMED : SimProfileEntity.STATE_MANUAL_NUMBER_ENTRY,
                    true,
                    verified
            );
            updatedSim.countryCode = valRes.countryCallingCode;
            updatedSim.subscriptionType = subType;
            updatedSim.sourceIndicator = verified ? DataStatuses.SOURCE_USER_VERIFIED : DataStatuses.SOURCE_USER_ENTERED;
            if (currentSim != null) {
                updatedSim.networkOperatorName = currentSim.networkOperatorName;
                updatedSim.networkOperatorCode = currentSim.networkOperatorCode;
            }

            new SimRepository((android.app.Application) getContext().getApplicationContext())
                    .insertOrUpdateSim(updatedSim);

            if (listener != null) {
                listener.onNumberSelected(updatedSim);
            }
            dismiss();
        });
    }

    private String getSelectedRegion() {
        int idx = binding.spinnerDialogCountry.getSelectedItemPosition();
        if (idx >= 0 && idx < COUNTRY_REGIONS.length) {
            return COUNTRY_REGIONS[idx];
        }
        return "IN";
    }

    private void selectOperatorRadio(String opCode) {
        if ("JIO".equalsIgnoreCase(opCode)) binding.rbDialogJio.setChecked(true);
        else if ("AIRTEL".equalsIgnoreCase(opCode)) binding.rbDialogAirtel.setChecked(true);
        else if ("BSNL".equalsIgnoreCase(opCode)) binding.rbDialogBsnl.setChecked(true);
        else if ("VI".equalsIgnoreCase(opCode)) binding.rbDialogVi.setChecked(true);
    }

    private void selectCircleInSpinner(String circleName) {
        if (circleName == null) return;
        for (int i = 0; i < CIRCLES.length; i++) {
            if (CIRCLES[i].equalsIgnoreCase(circleName)) {
                binding.spinnerDialogCircle.setSelection(i);
                break;
            }
        }
    }

    private String mapCircleToCode(String circle) {
        if (circle == null) return "IN";
        switch (circle) {
            case "Delhi NCR": return "DL";
            case "Mumbai": return "MU";
            case "Maharashtra & Goa": return "MH";
            case "Karnataka": return "KA";
            case "Tamil Nadu": return "TN";
            case "Kerala": return "KL";
            case "Gujarat": return "GJ";
            default: return "IN";
        }
    }
}
