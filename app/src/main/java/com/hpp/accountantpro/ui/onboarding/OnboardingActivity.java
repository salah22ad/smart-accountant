package com.hpp.accountantpro.ui.onboarding;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivityOnboardingBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.main.MainActivity;
import com.hpp.accountantpro.utils.CountryCurrencyResolver;
import com.hpp.accountantpro.utils.DemoDataSeeder;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.concurrent.Executors;

public class OnboardingActivity extends BasicActivity {

    private ActivityOnboardingBinding binding;
    private PrefsManager prefs;
    private int currentStep = 1;
    private String selectedTemplate = "SUPERMARKET";
    private int selectedMode = MODE_SIMPLE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOnboardingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupEdgeToEdge(binding.rootOnboarding, binding.onboardingHeader, binding.onboardingFooter);

        prefs = PrefsManager.getInstance(this);

        prefillDetectedValues();
        setupStep1Listeners();
        setupStep2Listeners();
        setupStep3Listeners();
        setupFooterListeners();
        renderStep();
    }

    private void prefillDetectedValues() {
        String savedShop = prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, "");
        if (!savedShop.isEmpty()) {
            binding.etBusinessName.setText(savedShop);
        }
        String savedPhone = prefs.getString(PrefsManager.KEY_PHONE, "");
        if (!savedPhone.isEmpty()) {
            binding.etBusinessPhone.setText(savedPhone);
        }

        String curName = prefs.getString(PrefsManager.KEY_CURRENCY_NAME, getString(R.string.local_currency_name));
        String curCode = prefs.getString(PrefsManager.KEY_CURRENCY_CODE, getString(R.string.local_currency_code));
        String curSym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, getString(R.string.local_currency_symbol));

        binding.etCurrencyName.setText(curName);
        binding.etCurrencyCode.setText(curCode);
        binding.etCurrencySymbol.setText(curSym);

        if ("YER".equalsIgnoreCase(curCode) || "ر.ي".equals(curCode)) {
            highlightCurrencyPill(binding.btnCurYer);
        } else if ("SAR".equalsIgnoreCase(curCode) || "ر.س".equals(curCode)) {
            highlightCurrencyPill(binding.btnCurSar);
        } else if ("USD".equalsIgnoreCase(curCode) || "$".equals(curSym)) {
            highlightCurrencyPill(binding.btnCurUsd);
        } else {
            highlightCurrencyPill(binding.btnCurLocal);
        }
    }

    private void setupStep1Listeners() {
        binding.btnChangeLang.setOnClickListener(v -> showLanguagePickerDialog());

        binding.btnCurYer.setOnClickListener(v -> applyPreset("YE", binding.btnCurYer));
        binding.btnCurSar.setOnClickListener(v -> applyPreset("SA", binding.btnCurSar));
        binding.btnCurUsd.setOnClickListener(v -> applyPreset("US", binding.btnCurUsd));
        binding.btnCurLocal.setOnClickListener(v -> {
            CountryCurrencyResolver.CurrencySpec local = CountryCurrencyResolver.getLocalFallbackSpec(this);
            binding.etCurrencyName.setText(local.getDisplayName(this));
            binding.etCurrencyCode.setText(local.getDisplayCode(this));
            binding.etCurrencySymbol.setText(local.symbol);
            highlightCurrencyPill(binding.btnCurLocal);
        });

        binding.btnToggleCustomCurrency.setOnClickListener(v -> {
            boolean show = binding.layoutCustomCurrency.getVisibility() != View.VISIBLE;
            binding.layoutCustomCurrency.setVisibility(show ? View.VISIBLE : View.GONE);
        });
    }

    private void applyPreset(String iso, TextView pill) {
        CountryCurrencyResolver.CurrencySpec spec = CountryCurrencyResolver.resolveByCountryIso(this, iso);
        binding.etCurrencyName.setText(spec.getDisplayName(this));
        binding.etCurrencyCode.setText(spec.getDisplayCode(this));
        binding.etCurrencySymbol.setText(spec.symbol);
        highlightCurrencyPill(pill);
    }

    private void highlightCurrencyPill(TextView active) {
        TextView[] pills = {binding.btnCurYer, binding.btnCurSar, binding.btnCurUsd, binding.btnCurLocal};
        int white = ContextCompat.getColor(this, android.R.color.white);
        int textNormal = ContextCompat.getColor(this, R.color.primary_text_color);
        for (TextView p : pills) {
            boolean sel = (p == active);
            p.setBackgroundResource(sel ? R.drawable.bg_currency_pill_selected : R.drawable.bg_currency_pill_normal);
            p.setTextColor(sel ? white : textNormal);
        }
    }

    private void setupStep2Listeners() {
        binding.cardTplSupermarket.setOnClickListener(v -> selectTemplate("SUPERMARKET"));
        binding.cardTplElectronics.setOnClickListener(v -> selectTemplate("ELECTRONICS"));
        binding.cardTplHardware.setOnClickListener(v -> selectTemplate("HARDWARE"));
        binding.cardTplServices.setOnClickListener(v -> selectTemplate("SERVICES"));
        binding.cardTplGeneral.setOnClickListener(v -> selectTemplate("GENERAL"));
        selectTemplate(selectedTemplate);
    }

    private void selectTemplate(String code) {
        selectedTemplate = code;
        View[] cards = {
                binding.cardTplSupermarket,
                binding.cardTplElectronics,
                binding.cardTplHardware,
                binding.cardTplServices,
                binding.cardTplGeneral
        };
        ImageView[] checks = {
                binding.ivCheckSupermarket,
                binding.ivCheckElectronics,
                binding.ivCheckHardware,
                binding.ivCheckServices,
                binding.ivCheckGeneral
        };
        String[] codes = {"SUPERMARKET", "ELECTRONICS", "HARDWARE", "SERVICES", "GENERAL"};
        for (int i = 0; i < codes.length; i++) {
            boolean sel = codes[i].equals(code);
            cards[i].setBackgroundResource(sel ? R.drawable.bg_option_card_selected : R.drawable.bg_option_card_normal);
            checks[i].setVisibility(sel ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private void setupStep3Listeners() {
        binding.cardModeSimple.setOnClickListener(v -> selectMode(MODE_SIMPLE));
        binding.cardModeAdvanced.setOnClickListener(v -> selectMode(MODE_ADVANCED));
        selectMode(selectedMode);
    }

    private void selectMode(int mode) {
        selectedMode = mode;
        binding.cardModeSimple.setBackgroundResource(
                mode == MODE_SIMPLE ? R.drawable.bg_option_card_selected : R.drawable.bg_option_card_normal);
        binding.cardModeAdvanced.setBackgroundResource(
                mode == MODE_ADVANCED ? R.drawable.bg_option_card_selected : R.drawable.bg_option_card_normal);
    }

    private void setupFooterListeners() {
        binding.btnTopAction.setOnClickListener(v -> {
            if (currentStep == 1) {
                finishOnboarding(false);
            } else {
                currentStep--;
                renderStep();
            }
        });

        binding.btnNextStep.setOnClickListener(v -> {
            if (currentStep < 3) {
                currentStep++;
                renderStep();
            }
        });

        binding.btnStartNow.setOnClickListener(v -> finishOnboarding(false));
        binding.btnExploreDemo.setOnClickListener(v -> finishOnboarding(true));
    }

    private void renderStep() {
        binding.tvStepIndicator.setText(getString(R.string.onboarding_step_indicator, currentStep, 3));
        binding.btnTopAction.setText(currentStep == 1 ? R.string.btn_skip : R.string.btn_previous);

        binding.layoutStep1.setVisibility(currentStep == 1 ? View.VISIBLE : View.GONE);
        binding.layoutStep2.setVisibility(currentStep == 2 ? View.VISIBLE : View.GONE);
        binding.layoutStep3.setVisibility(currentStep == 3 ? View.VISIBLE : View.GONE);

        binding.btnNextStep.setVisibility(currentStep < 3 ? View.VISIBLE : View.GONE);
        binding.layoutFinalButtons.setVisibility(currentStep == 3 ? View.VISIBLE : View.GONE);

        if (currentStep == 1) {
            binding.tvStepTitle.setText(R.string.onboarding_step1_short_title);
            binding.tvStepDesc.setText(R.string.onboarding_step1_short_desc);
        } else if (currentStep == 2) {
            binding.tvStepTitle.setText(R.string.onboarding_step2_short_title);
            binding.tvStepDesc.setText(R.string.onboarding_step2_desc);
        } else {
            binding.tvStepTitle.setText(R.string.onboarding_step3_short_title);
            binding.tvStepDesc.setText(R.string.onboarding_step3_short_desc);
        }
    }

    private void finishOnboarding(boolean loadDemo) {
        binding.btnStartNow.setEnabled(false);
        binding.btnExploreDemo.setEnabled(false);

        String shopName = binding.etBusinessName.getText() != null ? binding.etBusinessName.getText().toString().trim() : "";
        if (shopName.isEmpty()) shopName = getString(R.string.app_name);
        String phone = binding.etBusinessPhone.getText() != null ? binding.etBusinessPhone.getText().toString().trim() : "";

        String curName = binding.etCurrencyName.getText() != null ? binding.etCurrencyName.getText().toString().trim() : getString(R.string.local_currency_name);
        String curCode = binding.etCurrencyCode.getText() != null ? binding.etCurrencyCode.getText().toString().trim() : getString(R.string.local_currency_code);
        String curSym = binding.etCurrencySymbol.getText() != null ? binding.etCurrencySymbol.getText().toString().trim() : getString(R.string.local_currency_symbol);

        if (curName.isEmpty()) curName = getString(R.string.local_currency_name);
        if (curCode.isEmpty()) curCode = curName;
        if (curSym.isEmpty()) curSym = curCode;

        prefs.saveString(PrefsManager.KEY_SHOP_NAME_AR, shopName);
        prefs.saveString(PrefsManager.KEY_SHOP_NAME_EN, shopName);
        if (!phone.isEmpty()) prefs.saveString(PrefsManager.KEY_PHONE, phone);
        prefs.saveString(PrefsManager.KEY_BUSINESS_TEMPLATE, selectedTemplate);
        prefs.saveInt(PrefsManager.KEY_EXPERIENCE_MODE, selectedMode);
        prefs.saveBoolean(PrefsManager.KEY_ONBOARDING_DONE, true);

        final CountryCurrencyResolver.CurrencySpec finalSpec =
                new CountryCurrencyResolver.CurrencySpec(curName, curName, curCode, curCode, curSym, false);

        Executors.newSingleThreadExecutor().execute(() -> {
            CountryCurrencyResolver.applyBaseCurrencySync(this, finalSpec);
            if (loadDemo) {
                DemoDataSeeder.seedDemoDataSync(this);
            }
            runOnUiThread(() -> {
                if (loadDemo) {
                    Toast.makeText(this, getString(R.string.msg_demo_seeded), Toast.LENGTH_SHORT).show();
                }
                Intent intent = new Intent(this, MainActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            });
        });
    }
}
