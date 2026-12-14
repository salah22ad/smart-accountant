package com.hpp.accountantpro.ui.onboarding;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOnboardingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupEdgeToEdge(binding.rootOnboarding, binding.onboardingHeader, binding.onboardingFooter);

        prefs = PrefsManager.getInstance(this);

        prefillDetectedValues();
        setupPresetsAndListeners();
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
    }

    private void setupPresetsAndListeners() {
        binding.btnChangeLang.setOnClickListener(v -> showLanguagePickerDialog());

        binding.chipCurYer.setOnClickListener(v -> applyPreset("YE"));
        binding.chipCurSar.setOnClickListener(v -> applyPreset("SA"));
        binding.chipCurUsd.setOnClickListener(v -> applyPreset("US"));
        binding.chipCurLocal.setOnClickListener(v -> {
            CountryCurrencyResolver.CurrencySpec local = CountryCurrencyResolver.getLocalFallbackSpec(this);
            binding.etCurrencyName.setText(local.getDisplayName(this));
            binding.etCurrencyCode.setText(local.getDisplayCode(this));
            binding.etCurrencySymbol.setText(local.symbol);
        });

        binding.btnPrevStep.setOnClickListener(v -> {
            if (currentStep > 1) {
                currentStep--;
                renderStep();
            }
        });

        binding.btnNextStep.setOnClickListener(v -> {
            if (currentStep == 1) {
                if (!validateStep1()) return;
                currentStep = 2;
                renderStep();
            } else if (currentStep == 2) {
                currentStep = 3;
                renderStep();
            } else {
                finishOnboarding();
            }
        });
    }

    private void applyPreset(String iso) {
        CountryCurrencyResolver.CurrencySpec spec = CountryCurrencyResolver.resolveByCountryIso(this, iso);
        binding.etCurrencyName.setText(spec.getDisplayName(this));
        binding.etCurrencyCode.setText(spec.getDisplayCode(this));
        binding.etCurrencySymbol.setText(spec.symbol);
    }

    private boolean validateStep1() {
        String shopName = binding.etBusinessName.getText() != null ? binding.etBusinessName.getText().toString().trim() : "";
        if (shopName.isEmpty()) {
            binding.etBusinessName.setText(getString(R.string.app_name));
        }
        String curName = binding.etCurrencyName.getText() != null ? binding.etCurrencyName.getText().toString().trim() : "";
        if (curName.isEmpty()) {
            binding.etCurrencyName.setText(getString(R.string.local_currency_name));
        }
        return true;
    }

    private void renderStep() {
        binding.progressSteps.setProgress(currentStep);
        binding.tvStepIndicator.setText(getString(R.string.onboarding_step_indicator, currentStep, 3));

        binding.layoutStep1.setVisibility(currentStep == 1 ? View.VISIBLE : View.GONE);
        binding.layoutStep2.setVisibility(currentStep == 2 ? View.VISIBLE : View.GONE);
        binding.layoutStep3.setVisibility(currentStep == 3 ? View.VISIBLE : View.GONE);

        binding.btnPrevStep.setVisibility(currentStep > 1 ? View.VISIBLE : View.GONE);

        if (currentStep == 1) {
            binding.tvStepTitle.setText(R.string.onboarding_step1_title);
            binding.tvStepDesc.setText(R.string.onboarding_step1_desc);
            binding.btnNextStep.setText(R.string.btn_next);
        } else if (currentStep == 2) {
            binding.tvStepTitle.setText(R.string.onboarding_step2_title);
            binding.tvStepDesc.setText(R.string.onboarding_step2_desc);
            binding.btnNextStep.setText(R.string.btn_next);
        } else {
            binding.tvStepTitle.setText(R.string.onboarding_step3_title);
            binding.tvStepDesc.setText(R.string.onboarding_step3_desc);
            binding.btnNextStep.setText(R.string.btn_finish_start);
        }
    }

    private void finishOnboarding() {
        binding.btnNextStep.setEnabled(false);

        String shopName = binding.etBusinessName.getText() != null ? binding.etBusinessName.getText().toString().trim() : "";
        if (shopName.isEmpty()) shopName = getString(R.string.app_name);
        String phone = binding.etBusinessPhone.getText() != null ? binding.etBusinessPhone.getText().toString().trim() : "";

        String curName = binding.etCurrencyName.getText() != null ? binding.etCurrencyName.getText().toString().trim() : getString(R.string.local_currency_name);
        String curCode = binding.etCurrencyCode.getText() != null ? binding.etCurrencyCode.getText().toString().trim() : getString(R.string.local_currency_code);
        String curSym = binding.etCurrencySymbol.getText() != null ? binding.etCurrencySymbol.getText().toString().trim() : getString(R.string.local_currency_symbol);

        if (curName.isEmpty()) curName = getString(R.string.local_currency_name);
        if (curCode.isEmpty()) curCode = curName;
        if (curSym.isEmpty()) curSym = curCode;

        String template = resolveSelectedTemplate();
        int expMode = binding.rbModeAdvanced.isChecked() ? MODE_ADVANCED : MODE_SIMPLE;
        boolean loadDemo = binding.swDemoData.isChecked();

        prefs.saveString(PrefsManager.KEY_SHOP_NAME_AR, shopName);
        prefs.saveString(PrefsManager.KEY_SHOP_NAME_EN, shopName);
        if (!phone.isEmpty()) prefs.saveString(PrefsManager.KEY_PHONE, phone);
        prefs.saveString(PrefsManager.KEY_BUSINESS_TEMPLATE, template);
        prefs.saveInt(PrefsManager.KEY_EXPERIENCE_MODE, expMode);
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

    private String resolveSelectedTemplate() {
        int checked = binding.rgBusinessTemplate.getCheckedRadioButtonId();
        if (checked == R.id.rbTplElectronics) return "ELECTRONICS";
        if (checked == R.id.rbTplHardware) return "HARDWARE";
        if (checked == R.id.rbTplServices) return "SERVICES";
        if (checked == R.id.rbTplGeneral) return "GENERAL";
        return "SUPERMARKET";
    }
}
