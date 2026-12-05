package com.bestrecharge.app.ui.savings;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bestrecharge.app.data.local.entities.SavingsRecordEntity;
import com.bestrecharge.app.databinding.FragmentSavingsBinding;
import com.bestrecharge.app.engine.CurrencyMath;

import java.math.BigDecimal;
import java.util.List;

public class SavingsFragment extends Fragment implements SavingsRecordAdapter.OnRecordActionListener {

    private FragmentSavingsBinding binding;
    private SavingsViewModel viewModel;
    private SavingsRecordAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSavingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(SavingsViewModel.class);

        adapter = new SavingsRecordAdapter(this);
        binding.rvSavingsRecords.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvSavingsRecords.setAdapter(adapter);

        viewModel.getAllRecords().observe(getViewLifecycleOwner(), records -> {
            if (records != null) {
                adapter.setRecords(records);
                updateSummary(records);
                binding.tvSavingsEmpty.setVisibility(records.isEmpty() ? View.VISIBLE : View.GONE);
                binding.rvSavingsRecords.setVisibility(records.isEmpty() ? View.GONE : View.VISIBLE);
            }
        });
    }

    private void updateSummary(List<SavingsRecordEntity> records) {
        BigDecimal totalSpent = BigDecimal.ZERO;
        BigDecimal totalDiscounts = BigDecimal.ZERO;
        BigDecimal totalReceived = BigDecimal.ZERO;
        BigDecimal totalPending = BigDecimal.ZERO;

        for (SavingsRecordEntity r : records) {
            totalSpent = CurrencyMath.add(totalSpent, CurrencyMath.of(r.amountPaid));
            totalDiscounts = CurrencyMath.add(totalDiscounts, CurrencyMath.of(r.operatorDiscount));
            if ("RECEIVED".equalsIgnoreCase(r.status)) {
                totalReceived = CurrencyMath.add(totalReceived, CurrencyMath.of(r.receivedCashback));
            } else if ("PENDING".equalsIgnoreCase(r.status) || "EXPECTED".equalsIgnoreCase(r.status)) {
                // Pending claims never count toward Total Realized Savings
                totalPending = CurrencyMath.add(totalPending, CurrencyMath.of(r.expectedCashback));
            }
        }

        BigDecimal totalRealizedSavings = CurrencyMath.add(totalDiscounts, totalReceived);
        binding.tvTotalSavingsAggregate.setText("₹" + totalRealizedSavings.intValue());
        binding.tvTotalSpentVal.setText("₹" + totalSpent.intValue());
        binding.tvTotalReceivedVal.setText("₹" + totalReceived.intValue());
        binding.tvTotalPendingVal.setText("₹" + totalPending.intValue());
    }

    @Override
    public void onUpdateStatus(SavingsRecordEntity record) {
        if (getContext() == null) return;
        String[] options = {"Mark as RECEIVED (Enter Amount)", "Mark as PENDING", "Mark as REJECTED", "Mark as EXPIRED"};

        new AlertDialog.Builder(getContext())
                .setTitle("Update Cashback Status")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        promptForReceivedAmount(record);
                    } else if (which == 1) {
                        viewModel.updateStatus(record.id, "PENDING", 0.0, record.amountPaid);
                    } else if (which == 2) {
                        viewModel.updateStatus(record.id, "REJECTED", 0.0, record.amountPaid);
                    } else if (which == 3) {
                        viewModel.updateStatus(record.id, "EXPIRED", 0.0, record.amountPaid);
                    }
                })
                .show();
    }

    private void promptForReceivedAmount(SavingsRecordEntity record) {
        if (getContext() == null) return;
        EditText input = new EditText(getContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        double defaultAmt = record.expectedCashback > 0 ? record.expectedCashback : 0.0;
        input.setText(String.valueOf((int) defaultAmt));
        input.setSelection(input.getText().length());

        new AlertDialog.Builder(getContext())
                .setTitle("Confirm Cashback Received (₹)")
                .setMessage("Enter the exact cashback amount credited to your payment app:")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    double received = 0.0;
                    try {
                        received = Double.parseDouble(input.getText().toString().trim());
                    } catch (Exception ignored) {}
                    if (received < 0) received = 0.0;

                    double effective = CurrencyMath.nonNegativeSub(record.amountPaid, received).doubleValue();
                    viewModel.updateStatus(record.id, "RECEIVED", received, effective);
                    Toast.makeText(getContext(), "Logged ₹" + (int) received + " received cashback", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
