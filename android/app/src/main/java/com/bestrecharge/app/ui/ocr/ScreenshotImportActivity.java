package com.bestrecharge.app.ui.ocr;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bestrecharge.app.data.local.entities.OfferEntity;
import com.bestrecharge.app.data.repository.RechargeRepository;
import com.bestrecharge.app.databinding.ActivityScreenshotImportBinding;
import com.bestrecharge.app.engine.CurrencyMath;
import com.bestrecharge.app.ocr.ParsedOffer;
import com.bestrecharge.app.ocr.ScreenshotOcrManager;

import java.util.UUID;

public class ScreenshotImportActivity extends AppCompatActivity {

    private ActivityScreenshotImportBinding binding;
    private ParsedOffer currentParsed;
    private ActivityResultLauncher<String> galleryLauncher;
    private boolean isAutoPopulating = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityScreenshotImportBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(insets.left, insets.top, insets.right, 0);
            return windowInsets;
        });

        binding.btnOcrBack.setOnClickListener(v -> finish());

        galleryLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                this::handleImageUri
        );

        binding.btnPickGallery.setOnClickListener(v -> galleryLauncher.launch("image/*"));
        binding.btnPasteClipboard.setOnClickListener(v -> pasteFromClipboardAndParse());
        binding.btnLoadSampleOcr.setOnClickListener(v -> loadSampleViPaytmOcr());
        binding.btnConfirmSaveOffer.setOnClickListener(v -> saveExtractedOffer());

        // Live rule parsing whenever user pastes or edits terms manually
        binding.etExtractedTerms.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (isAutoPopulating || s == null) return;
                String raw = s.toString().trim();
                if (raw.length() >= 8) {
                    ParsedOffer parsed = ScreenshotOcrManager.parseExtractedText(raw);
                    currentParsed = parsed;
                    populateFieldsWithoutOverwritingTerms(parsed);
                }
            }
        });
    }

    private void handleImageUri(Uri uri) {
        if (uri == null) return;
        try {
            Bitmap bitmap;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri));
            } else {
                bitmap = MediaStore.Images.Media.getBitmap(getContentResolver(), uri);
            }
            binding.ivScreenshotPreview.setImageTintList(null);
            binding.ivScreenshotPreview.setImageBitmap(bitmap);

            ScreenshotOcrManager.processScreenshot(bitmap, new ScreenshotOcrManager.OcrCallback() {
                @Override
                public void onSuccess(ParsedOffer parsedOffer, String rawText) {
                    currentParsed = parsedOffer;
                    populateForm(parsedOffer);
                    binding.tvOcrStatusNote.setText("Offer text extracted successfully. Review details below.");
                }

                @Override
                public void onManualTextRequired(int width, int height, String explanation) {
                    binding.tvOcrStatusNote.setText(explanation);
                    Toast.makeText(ScreenshotImportActivity.this,
                            "Loaded image (" + width + "x" + height + "). Paste offer text to parse automatically.",
                            Toast.LENGTH_LONG).show();
                }

                @Override
                public void onError(Exception e) {
                    Toast.makeText(ScreenshotImportActivity.this, "Image load error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            });
        } catch (Exception e) {
            Toast.makeText(this, "Failed to load image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void pasteFromClipboardAndParse() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip()) {
            Toast.makeText(this, "Clipboard is empty. Copy offer terms first.", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipData.Item item = clipboard.getPrimaryClip().getItemAt(0);
        CharSequence text = item != null ? item.coerceToText(this) : null;
        if (text == null || text.toString().trim().isEmpty()) {
            Toast.makeText(this, "No text found on clipboard.", Toast.LENGTH_SHORT).show();
            return;
        }

        String raw = text.toString().trim();
        ParsedOffer parsed = ScreenshotOcrManager.parseExtractedText(raw);
        currentParsed = parsed;
        populateForm(parsed);
        binding.tvOcrStatusNote.setText("Parsed offer rules from clipboard text (" + raw.length() + " chars).");
        Toast.makeText(this, "Parsed offer rules from clipboard!", Toast.LENGTH_SHORT).show();
    }

    private void loadSampleViPaytmOcr() {
        String sampleText = "terms & conditions\n" +
                "- Offer valid on Vi recharge\n" +
                "- Min assured cashback of ₹125\n" +
                "- Applicable on min transaction value of ₹179\n" +
                "- Eligibility for Cashback: complete payment on merchant app/website using Paytm UPI\n" +
                "- Offer valid for Users who have not used Paytm anywhere in the last 60 days; flat ₹125 cashback.";

        ParsedOffer parsed = ScreenshotOcrManager.parseExtractedText(sampleText);
        currentParsed = parsed;
        populateForm(parsed);
        binding.tvOcrStatusNote.setText("Loaded example promotional terms into review form.");
        Toast.makeText(this, "Loaded sample terms for preview", Toast.LENGTH_SHORT).show();
    }

    private void populateForm(ParsedOffer offer) {
        isAutoPopulating = true;
        populateFieldsWithoutOverwritingTerms(offer);
        binding.etExtractedTerms.setText(offer.termsAndConditions);
        isAutoPopulating = false;
    }

    private void populateFieldsWithoutOverwritingTerms(ParsedOffer offer) {
        isAutoPopulating = true;
        binding.etExtractedTitle.setText(offer.title);
        binding.etExtractedProvider.setText(offer.provider);
        binding.etExtractedCashback.setText(String.valueOf((int) (offer.cashbackAmount > 0 ? offer.cashbackAmount : offer.discountAmount)));
        binding.etExtractedMinTxn.setText(String.valueOf((int) offer.minTransactionAmount));
        binding.etExtractedEligibility.setText(offer.userEligibility);
        isAutoPopulating = false;
    }

    private void saveExtractedOffer() {
        String title = binding.etExtractedTitle.getText() != null ? binding.etExtractedTitle.getText().toString().trim() : "";
        String provider = binding.etExtractedProvider.getText() != null ? binding.etExtractedProvider.getText().toString().trim() : "";
        if (title.isEmpty()) {
            Toast.makeText(this, "Please enter an Offer Title before saving.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (provider.isEmpty()) provider = "UPI";

        double amount = 0;
        try {
            amount = Double.parseDouble(binding.etExtractedCashback.getText().toString());
        } catch (Exception ignored) {}

        double minTxn = 0;
        try {
            minTxn = Double.parseDouble(binding.etExtractedMinTxn.getText().toString());
        } catch (Exception ignored) {}

        String eligibility = binding.etExtractedEligibility.getText() != null
                ? binding.etExtractedEligibility.getText().toString().trim() : "ALL";
        String terms = binding.etExtractedTerms.getText() != null
                ? binding.etExtractedTerms.getText().toString().trim() : "";

        boolean isInstantDiscount = currentParsed != null && "FLAT_DISCOUNT".equalsIgnoreCase(currentParsed.discountType);
        double discAmt = isInstantDiscount ? amount : 0.0;
        double cbAmt = isInstantDiscount ? 0.0 : amount;

        OfferEntity entity = new OfferEntity(
                "imported_" + UUID.randomUUID().toString().substring(0, 8),
                title,
                provider,
                currentParsed != null && currentParsed.category != null ? currentParsed.category : "UPI",
                "User confirmed offer imported locally",
                currentParsed != null && currentParsed.discountType != null ? currentParsed.discountType : "FLAT_CASHBACK",
                discAmt,
                cbAmt,
                minTxn,
                cbAmt,
                eligibility.isEmpty() ? "ALL" : eligibility,
                provider + " UPI",
                "ALL",
                true,
                CurrencyMath.defaultActiveExpiryDate(),
                terms,
                "USER_IMPORTED",
                "NONE",
                true
        );

        new RechargeRepository(getApplication()).insertOffer(entity);
        Toast.makeText(this, "Offer saved to local database!", Toast.LENGTH_SHORT).show();
        finish();
    }
}
