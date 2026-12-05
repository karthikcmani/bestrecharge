package com.bestrecharge.app.ui.deals;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bestrecharge.app.BestRechargeApp;
import com.bestrecharge.app.R;
import com.bestrecharge.app.data.local.AppDatabase;
import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.local.entities.RechargePlanEntity;
import com.bestrecharge.app.data.local.entities.SavingsRecordEntity;
import com.bestrecharge.app.data.local.entities.SimProfileEntity;
import com.bestrecharge.app.data.repository.SavingsRepository;
import com.bestrecharge.app.data.repository.UserPreferenceRepository;
import com.bestrecharge.app.databinding.ActivityBestDealBinding;
import com.bestrecharge.app.engine.DealBreakdown;
import com.bestrecharge.app.engine.DealCalculator;
import com.bestrecharge.app.engine.UserPreferences;
import com.bestrecharge.app.inspection.ProviderInspectionManager;
import com.bestrecharge.app.inspection.ProviderInspectionService;
import com.bestrecharge.app.ui.dialogs.ChangeNumberDialog;
import com.bestrecharge.app.utils.TelecomRedirectionHelper;
import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executors;

public class BestDealActivity extends AppCompatActivity {

    private ActivityBestDealBinding binding;
    private DealBreakdown activeDeal;
    private List<DealBreakdown> allCalculatedDeals;
    private RechargePlanEntity activePlan;
    private SimProfileEntity primarySim;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBestDealBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(insets.left, insets.top, insets.right, 0);
            return windowInsets;
        });

        binding.btnDealBack.setOnClickListener(v -> finish());

        String planId = getIntent().getStringExtra("PLAN_ID");
        loadDealData(planId);

        binding.btnContinueToRecharge.setOnClickListener(v -> {
            if (activeDeal != null && activePlan != null) {
                ensureNumberThenProceed(activeDeal);
            }
        });

        binding.btnOpenUpiApp.setOnClickListener(v -> {
            String paymentProvider = activeDeal != null ? activeDeal.recommendedPaymentProvider : null;
            com.bestrecharge.app.utils.UpiRedirectionManager.RedirectionResult result =
                    com.bestrecharge.app.utils.UpiRedirectionManager.openPaymentAppOrChooser(
                            this, paymentProvider, null);
            android.widget.Toast.makeText(this, result.message, android.widget.Toast.LENGTH_SHORT).show();
        });
    }

    private void loadDealData(String planId) {
        Executors.newSingleThreadExecutor().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(this);
            RechargePlanEntity plan = planId != null ? db.rechargePlanDao().getPlanById(planId) : null;
            if (plan == null) {
                List<RechargePlanEntity> all = db.rechargePlanDao().getAllPlans();
                if (!all.isEmpty()) plan = all.get(0);
            }
            if (plan == null) {
                runOnUiThread(() -> {
                    android.widget.Toast.makeText(this,
                            "No recharge plans available yet. Inspect a provider app or add a plan first.",
                            android.widget.Toast.LENGTH_LONG).show();
                    finish();
                });
                return;
            }
            activePlan = plan;

            primarySim = db.simProfileDao().getPrimarySimProfile();
            List<OfferEntity> offers = db.offerDao().getAllOffers();
            UserPreferences prefs = new UserPreferenceRepository(getApplication()).getUserPreferencesSync();

            List<DealBreakdown> deals = DealCalculator.findBestDeals(
                    plan.price, plan.operatorCode, offers, prefs
            );
            allCalculatedDeals = deals;

            final RechargePlanEntity finalPlan = plan;
            if (deals != null && !deals.isEmpty()) {
                activeDeal = deals.get(0);
                runOnUiThread(() -> {
                    bindDeal(activeDeal, finalPlan);
                    populateAlternativeDeals(deals, finalPlan);
                });
            }
        });
    }

    private void bindDeal(DealBreakdown deal, RechargePlanEntity plan) {
        deal.validityDays = plan.validityDays;
        deal.recalculateDailyCosts();
        binding.tvDetailPlanHeader.setText(plan.operatorName + " – ₹" + (int) plan.price);
        binding.tvDetailPlanSpecs.setText(plan.validityDays + " Days • " +
                (plan.dailyDataGb > 0 ? plan.dailyDataGb + "GB/day" : plan.totalDataGb + "GB Total") +
                " • " + plan.voiceBenefit);

        String statusText = (plan.verificationStatus != null ? plan.verificationStatus : com.bestrecharge.app.data.local.DataStatuses.EXTRACTED_UNVERIFIED)
                + (plan.source != null && !plan.source.isEmpty() ? " • " + plan.source : "");
        binding.tvDetailVerificationBadge.setText(statusText);

        binding.tvDetailSavingsBadge.setText("Save ₹" + (int) deal.totalPotentialSavings);
        binding.tvRowMrp.setText("₹" + (int) deal.originalMrp);
        binding.tvRowOpDiscount.setText("- ₹" + (int) (deal.operatorDiscount + deal.appliedPaymentDiscount));
        binding.tvRowPayable.setText("₹" + (int) deal.immediatePayable);
        binding.tvRowPaymentMethod.setText(deal.recommendedPaymentProvider);

        boolean hasConditional = deal.potentialCashback > 0;
        binding.tvRowCashbackLabel.setText(hasConditional ? "Conditional Cashback (Up to)" : "Assured Cashback");
        double totalCb = deal.guaranteedCashback + deal.potentialCashback;
        binding.tvRowCashback.setText("+ ₹" + (int) totalCb);

        binding.tvRowGuaranteedEffective.setText("₹" + (int) deal.guaranteedEffectiveCost);
        binding.tvRowEffective.setText("₹" + (int) deal.potentialEffectiveCost);

        binding.tvDetailDailyCost.setText(deal.getDailyCostComparisonString());
        binding.tvDetailExplanation.setText(deal.explanation);
        binding.btnContinueToRecharge.setText(deal.actionLabel != null ? deal.actionLabel : "Continue to Recharge");

        binding.btnDetailVerifyOfficial.setOnClickListener(v -> {
            if (activePlan != null) {
                String mobile = (primarySim != null && primarySim.mobileNumber != null) ? primarySim.mobileNumber : "";
                TelecomRedirectionHelper.redirectToRechargeCheckout(
                        this,
                        activePlan.operatorCode,
                        mobile,
                        activePlan.price,
                        "Verify official plan ₹" + (int) activePlan.price
                );
            }
        });
    }

    private void populateAlternativeDeals(List<DealBreakdown> deals, RechargePlanEntity plan) {
        binding.llAlternativeDeals.removeAllViews();
        int count = 0;
        for (int i = 1; i < deals.size() && count < 4; i++) {
            DealBreakdown alt = deals.get(i);
            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, 12);
            card.setLayoutParams(lp);
            card.setRadius(24f);
            card.setCardElevation(2f);
            card.setCardBackgroundColor(getResources().getColor(R.color.surface, null));

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(36, 28, 36, 28);

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvTitle = new TextView(this);
            tvTitle.setText(alt.recommendedPaymentProvider + (alt.appliedCouponCode != null ? " + " + alt.appliedCouponCode : ""));
            tvTitle.setTextColor(getResources().getColor(R.color.on_surface, null));
            tvTitle.setTextSize(14f);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);

            TextView tvSub = new TextView(this);
            tvSub.setText(alt.explanation);
            tvSub.setTextColor(getResources().getColor(R.color.on_surface_muted, null));
            tvSub.setTextSize(12f);

            left.addView(tvTitle);
            left.addView(tvSub);

            TextView tvEff = new TextView(this);
            tvEff.setText("Net: ₹" + (int) alt.potentialEffectiveCost +
                    (alt.guaranteedEffectiveCost != alt.potentialEffectiveCost ? "\n(Assured ₹" + (int) alt.guaranteedEffectiveCost + ")" : ""));
            tvEff.setTextColor(getResources().getColor(R.color.savings_green_dark, null));
            tvEff.setTextSize(13f);
            tvEff.setTypeface(null, android.graphics.Typeface.BOLD);
            tvEff.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_END);

            row.addView(left);
            row.addView(tvEff);
            card.addView(row);

            card.setOnClickListener(v -> {
                activeDeal = alt;
                bindDeal(alt, plan);
                Toast.makeText(this, "Selected " + alt.recommendedPaymentProvider + " deal", Toast.LENGTH_SHORT).show();
            });

            binding.llAlternativeDeals.addView(card);
            count++;
        }

        if (count == 0) {
            TextView tvNone = new TextView(this);
            tvNone.setText("No alternative eligible promotional combinations for this plan and your profile settings.");
            tvNone.setTextColor(getResources().getColor(R.color.on_surface_muted, null));
            tvNone.setTextSize(12f);
            binding.llAlternativeDeals.addView(tvNone);
        }
    }

    private void ensureNumberThenProceed(DealBreakdown deal) {
        String rawMobile = (primarySim != null && primarySim.mobileNumber != null) ? primarySim.mobileNumber.trim() : "";
        if (rawMobile.isEmpty()) {
            new ChangeNumberDialog(this, primarySim, updatedSim -> {
                primarySim = updatedSim;
                recordAndOpenPayment(deal);
            }).show();
            return;
        }
        recordAndOpenPayment(deal);
    }

    private void recordAndOpenPayment(DealBreakdown deal) {
        String mobile = primarySim != null && primarySim.mobileNumber != null ? primarySim.mobileNumber : "";
        String operator = activePlan != null ? activePlan.operatorName : "Vi";
        String opCode = activePlan != null && activePlan.operatorCode != null ? activePlan.operatorCode : "VI";
        String circle = primarySim != null && primarySim.circleName != null ? primarySim.circleName : "Pan India";
        String planName = activePlan != null ? activePlan.description : "Mobile Recharge";
        String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());

        String opAppName = "JIO".equalsIgnoreCase(opCode) ? "MyJio App" :
                "AIRTEL".equalsIgnoreCase(opCode) ? "Airtel Thanks" :
                "BSNL".equalsIgnoreCase(opCode) ? "BSNL Portal" : "Vi App";

        String couponText = deal.appliedCouponCode != null ? deal.appliedCouponCode
                : ((deal.stackedOffers != null && !deal.stackedOffers.isEmpty()) ? deal.stackedOffers.get(0) : "RECHARGE");

        String codePrefix = (primarySim != null && primarySim.countryCode != null && !primarySim.countryCode.isEmpty())
                ? "+" + primarySim.countryCode : "+91";
        String displayPhone = (mobile != null && !mobile.isEmpty()) ? codePrefix + " " + mobile : "Not provided";

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Recharge via " + opAppName)
                .setMessage("Number: " + displayPhone + "\n" +
                        "Plan: ₹" + (int) deal.originalMrp + "\n" +
                        "Immediate Pay: ₹" + (int) deal.immediatePayable + "\n" +
                        "Guaranteed Net Cost: ₹" + (int) deal.guaranteedEffectiveCost + "\n" +
                        "Best Potential Cost: ₹" + (int) deal.potentialEffectiveCost + "\n\n" +
                        "Handover Instructions:\n" +
                        "1. Open " + opAppName + " checkout for ₹" + (int) deal.originalMrp + ".\n" +
                        (deal.operatorDiscount > 0 ? "2. Verify ₹" + (int) deal.operatorDiscount + " operator/coupon discount.\n" : "") +
                        "3. Select " + deal.recommendedPaymentProvider + " to qualify for ₹" +
                        (int) (deal.guaranteedCashback + deal.potentialCashback) + " cashback.")
                .setPositiveButton("Open " + opAppName, (dialog, which) -> {
                    SavingsRecordEntity record = createPendingRecord(mobile, operator, circle, planName, opAppName, couponText, deal, dateStr);
                    new SavingsRepository(getApplication()).insertRecord(record);
                    BestRechargeApp.pendingCelebrationRecord = record;

                    if (ProviderInspectionService.isServiceRunning()) {
                        ProviderInspectionManager.getInstance(this)
                                .startCheckoutAutomation(
                                        opCode,
                                        mobile,
                                        deal.originalMrp,
                                        deal.recommendedPaymentProvider,
                                        couponText
                                );
                    } else {
                        String promoSummary = "Recharge ₹" + (int) deal.originalMrp + " for +91 " + mobile +
                                (deal.operatorDiscount > 0 ? " | Save ₹" + (int) deal.operatorDiscount : "") +
                                " | Pay with " + deal.recommendedPaymentProvider;
                        TelecomRedirectionHelper.redirectToRechargeCheckout(
                                this, opCode, mobile, deal.originalMrp, promoSummary
                        );
                    }
                })
                .setNeutralButton("Direct Web Checkout", (dialog, which) -> {
                    SavingsRecordEntity record = createPendingRecord(mobile, operator, circle, planName, "Web Checkout", couponText, deal, dateStr);
                    new SavingsRepository(getApplication()).insertRecord(record);
                    BestRechargeApp.pendingCelebrationRecord = record;

                    TelecomRedirectionHelper.openDirectWebCheckout(
                            this, opCode, mobile, deal.originalMrp
                    );
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private SavingsRecordEntity createPendingRecord(String mobile, String operator, String circle,
                                                    String planName, String channel, String offerTitle,
                                                    DealBreakdown deal, String dateStr) {
        double expectedCb = deal.guaranteedCashback + deal.potentialCashback;
        // Effective cost only reflects guaranteed deduction until cashback is confirmed received
        return new SavingsRecordEntity(
                "rec_" + UUID.randomUUID().toString().substring(0, 8),
                mobile, operator, circle, planName,
                deal.originalMrp, deal.operatorDiscount + deal.appliedPaymentDiscount, deal.immediatePayable,
                deal.recommendedPaymentProvider,
                offerTitle,
                expectedCb,
                0.0, "PENDING", deal.immediatePayable, dateStr,
                "Initiated via " + channel + " with " + deal.recommendedPaymentProvider
        );
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (BestRechargeApp.pendingCelebrationRecord != null) {
            SavingsRecordEntity rec = BestRechargeApp.pendingCelebrationRecord;
            BestRechargeApp.pendingCelebrationRecord = null;
            showSavingsThankYouDialog(rec);
        }
    }

    private void showSavingsThankYouDialog(SavingsRecordEntity rec) {
        int immediateSaved = (int) Math.max(0, rec.originalMrp - rec.amountPaid);
        int expectedCb = (int) rec.expectedCashback;
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Recharge Logged in Tracker")
                .setMessage("Logged recharge for +91 " + rec.mobileNumber + "!\n\n" +
                        "• Original MRP: ₹" + (int) rec.originalMrp + "\n" +
                        "• Immediate Paid: ₹" + (int) rec.amountPaid + " (Instant Savings: ₹" + immediateSaved + ")\n" +
                        "• Pending Cashback Claim: ₹" + expectedCb + "\n\n" +
                        "Mark cashback as RECEIVED in the Savings tab once credited to count it toward realized savings.")
                .setPositiveButton("Done", (d, w) -> finish())
                .setCancelable(false)
                .show();
    }
}
