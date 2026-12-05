package com.bestrecharge.app.ui.onboarding;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bestrecharge.app.R;
import com.bestrecharge.app.data.local.DataStatuses;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.data.repository.SimRepository;
import com.bestrecharge.app.databinding.ActivityOnboardingBinding;
import com.bestrecharge.app.telephony.PhoneNumberValidator;
import com.bestrecharge.app.ui.main.MainActivity;

import java.util.UUID;

public class OnboardingActivity extends AppCompatActivity {

    private ActivityOnboardingBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOnboardingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnOnboardingContinue.setOnClickListener(v -> {
            String rawInput = binding.etOnboardingMobile.getText() != null
                    ? binding.etOnboardingMobile.getText().toString().trim() : "";
            String finalMobile = "";
            String numberSource = DataStatuses.SOURCE_NOT_AVAILABLE;
            String countryCode = "91";
            String countryIso = "IN";

            if (!rawInput.isEmpty()) {
                PhoneNumberValidator.ValidationResult result = PhoneNumberValidator.validate(rawInput, "IN");
                if (!result.isValid) {
                    Toast.makeText(this, "Enter a valid mobile number or leave blank to detect SIM.", Toast.LENGTH_SHORT).show();
                    return;
                }
                finalMobile = result.nationalNumber;
                countryCode = String.valueOf(result.countryCallingCode);
                countryIso = result.regionCode;
                numberSource = DataStatuses.SOURCE_USER_ENTERED;
            }

            String opCode = "VI";
            String opName = "Vodafone Idea (Vi)";
            int checkedId = binding.rgOperator.getCheckedRadioButtonId();
            if (checkedId == R.id.rb_jio) {
                opCode = "JIO";
                opName = "Reliance Jio";
            } else if (checkedId == R.id.rb_airtel) {
                opCode = "AIRTEL";
                opName = "Bharti Airtel";
            } else if (checkedId == R.id.rb_bsnl) {
                opCode = "BSNL";
                opName = "BSNL";
            }

            SimProfileEntity sim = new SimProfileEntity(
                    "sim_" + UUID.randomUUID().toString().substring(0, 8),
                    finalMobile,
                    opCode,
                    opName,
                    "DL",
                    "Delhi NCR",
                    "SIM 1",
                    true,
                    true
            );
            sim.countryIso = countryIso;
            sim.countryCode = countryCode;
            sim.sourceIndicator = numberSource;
            sim.isManuallyEntered = !finalMobile.isEmpty();
            sim.detectionState = finalMobile.isEmpty()
                    ? SimProfileEntity.STATE_NUMBER_UNAVAILABLE
                    : SimProfileEntity.STATE_MANUAL_NUMBER_ENTRY;

            new SimRepository(getApplication()).insertOrUpdateSim(sim);

            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }
}
