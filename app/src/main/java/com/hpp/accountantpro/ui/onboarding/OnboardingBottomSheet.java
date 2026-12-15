package com.hpp.accountantpro.ui.onboarding;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.CountryCurrencyResolver;
import com.hpp.accountantpro.utils.DemoDataSeeder;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.concurrent.Executors;

/**
 * معالج التهيئة الأول التفاعلي (3 خطوات) داخل BottomSheet حقيقي مطابق للرؤية البصرية
 * (openOnboarding في android_17_material_3_expressive.html) بدلاً من شاشة كاملة.
 */
public class OnboardingBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnOnboardingFinishedListener {
        void onOnboardingFinished(boolean demoSeeded, boolean modeChanged);
    }

    private static final String ARG_FORCE_CANCELABLE = "arg_cancelable";

    private PrefsManager prefs;
    private OnOnboardingFinishedListener listener;

    private int currentStep = 1;
    private String selectedTemplate = "SUPERMARKET";
    private int selectedMode = BasicActivity.MODE_SIMPLE;
    private int initialMode = BasicActivity.MODE_SIMPLE;

    private TextView tvStepIndicator, btnTopAction, tvStepTitle, tvStepDesc;
    private View layoutStep1, layoutStep2, layoutStep3, layoutCustomCurrency, layoutFinalButtons;
    private EditText etBusinessName, etBusinessPhone, etCurrencyName, etCurrencyCode, etCurrencySymbol;
    private TextView btnCurYer, btnCurSar, btnCurUsd, btnCurLocal, btnToggleCustomCurrency;
    private View cardTplSupermarket, cardTplElectronics, cardTplHardware, cardTplServices, cardTplGeneral;
    private ImageView ivCheckSupermarket, ivCheckElectronics, ivCheckHardware, ivCheckServices, ivCheckGeneral;
    private View cardModeSimple, cardModeAdvanced;
    private MaterialButton btnNextStep, btnExploreDemo, btnStartNow;

    public static OnboardingBottomSheet newInstance(boolean cancelable) {
        OnboardingBottomSheet sheet = new OnboardingBottomSheet();
        Bundle args = new Bundle();
        args.putBoolean(ARG_FORCE_CANCELABLE, cancelable);
        sheet.setArguments(args);
        return sheet;
    }

    public void setOnOnboardingFinishedListener(@Nullable OnOnboardingFinishedListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_onboarding;
    }

    @Override
    protected boolean isSheetCancelable() {
        return getArguments() == null || getArguments().getBoolean(ARG_FORCE_CANCELABLE, true);
    }

    @Override
    protected void onSheetViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        prefs = PrefsManager.getInstance(requireContext());
        initialMode = BasicActivity.getSavedExperienceMode(requireContext());
        selectedMode = initialMode;
        String savedTpl = prefs.getString(PrefsManager.KEY_BUSINESS_TEMPLATE, "SUPERMARKET");
        if (!savedTpl.isEmpty()) selectedTemplate = savedTpl;

        bindViews(v);
        prefillDetectedValues();
        setupStep1Listeners();
        setupStep2Listeners();
        setupStep3Listeners();
        setupFooterListeners();
        renderStep();
    }

    private void bindViews(@NonNull View v) {
        tvStepIndicator = v.findViewById(R.id.tvStepIndicator);
        btnTopAction = v.findViewById(R.id.btnTopAction);
        tvStepTitle = v.findViewById(R.id.tvStepTitle);
        tvStepDesc = v.findViewById(R.id.tvStepDesc);

        layoutStep1 = v.findViewById(R.id.layoutStep1);
        layoutStep2 = v.findViewById(R.id.layoutStep2);
        layoutStep3 = v.findViewById(R.id.layoutStep3);
        layoutCustomCurrency = v.findViewById(R.id.layoutCustomCurrency);
        layoutFinalButtons = v.findViewById(R.id.layoutFinalButtons);

        etBusinessName = v.findViewById(R.id.etBusinessName);
        etBusinessPhone = v.findViewById(R.id.etBusinessPhone);
        etCurrencyName = v.findViewById(R.id.etCurrencyName);
        etCurrencyCode = v.findViewById(R.id.etCurrencyCode);
        etCurrencySymbol = v.findViewById(R.id.etCurrencySymbol);

        btnCurYer = v.findViewById(R.id.btnCurYer);
        btnCurSar = v.findViewById(R.id.btnCurSar);
        btnCurUsd = v.findViewById(R.id.btnCurUsd);
        btnCurLocal = v.findViewById(R.id.btnCurLocal);
        btnToggleCustomCurrency = v.findViewById(R.id.btnToggleCustomCurrency);

        cardTplSupermarket = v.findViewById(R.id.cardTplSupermarket);
        cardTplElectronics = v.findViewById(R.id.cardTplElectronics);
        cardTplHardware = v.findViewById(R.id.cardTplHardware);
        cardTplServices = v.findViewById(R.id.cardTplServices);
        cardTplGeneral = v.findViewById(R.id.cardTplGeneral);

        ivCheckSupermarket = v.findViewById(R.id.ivCheckSupermarket);
        ivCheckElectronics = v.findViewById(R.id.ivCheckElectronics);
        ivCheckHardware = v.findViewById(R.id.ivCheckHardware);
        ivCheckServices = v.findViewById(R.id.ivCheckServices);
        ivCheckGeneral = v.findViewById(R.id.ivCheckGeneral);

        cardModeSimple = v.findViewById(R.id.cardModeSimple);
        cardModeAdvanced = v.findViewById(R.id.cardModeAdvanced);

        btnNextStep = v.findViewById(R.id.btnNextStep);
        btnExploreDemo = v.findViewById(R.id.btnExploreDemo);
        btnStartNow = v.findViewById(R.id.btnStartNow);
    }

    private void prefillDetectedValues() {
        String savedShop = prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, "");
        if (!savedShop.isEmpty()) etBusinessName.setText(savedShop);

        String savedPhone = prefs.getString(PrefsManager.KEY_PHONE, "");
        if (!savedPhone.isEmpty()) etBusinessPhone.setText(savedPhone);

        String curName = prefs.getString(PrefsManager.KEY_CURRENCY_NAME, getString(R.string.local_currency_name));
        String curCode = prefs.getString(PrefsManager.KEY_CURRENCY_CODE, getString(R.string.local_currency_code));
        String curSym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, getString(R.string.local_currency_symbol));

        etCurrencyName.setText(curName);
        etCurrencyCode.setText(curCode);
        etCurrencySymbol.setText(curSym);

        if ("YER".equalsIgnoreCase(curCode) || "ر.ي".equals(curCode)) {
            highlightCurrencyPill(btnCurYer);
        } else if ("SAR".equalsIgnoreCase(curCode) || "ر.س".equals(curCode)) {
            highlightCurrencyPill(btnCurSar);
        } else if ("USD".equalsIgnoreCase(curCode) || "$".equals(curSym)) {
            highlightCurrencyPill(btnCurUsd);
        } else {
            highlightCurrencyPill(btnCurLocal);
        }
    }

    private void setupStep1Listeners() {
        btnCurYer.setOnClickListener(v -> applyPreset("YE", btnCurYer));
        btnCurSar.setOnClickListener(v -> applyPreset("SA", btnCurSar));
        btnCurUsd.setOnClickListener(v -> applyPreset("US", btnCurUsd));
        btnCurLocal.setOnClickListener(v -> {
            CountryCurrencyResolver.CurrencySpec local = CountryCurrencyResolver.getLocalFallbackSpec(requireContext());
            etCurrencyName.setText(local.getDisplayName(requireContext()));
            etCurrencyCode.setText(local.getDisplayCode(requireContext()));
            etCurrencySymbol.setText(local.symbol);
            highlightCurrencyPill(btnCurLocal);
        });

        btnToggleCustomCurrency.setOnClickListener(v -> {
            boolean show = layoutCustomCurrency.getVisibility() != View.VISIBLE;
            layoutCustomCurrency.setVisibility(show ? View.VISIBLE : View.GONE);
        });
    }

    private void applyPreset(String iso, TextView pill) {
        CountryCurrencyResolver.CurrencySpec spec = CountryCurrencyResolver.resolveByCountryIso(requireContext(), iso);
        etCurrencyName.setText(spec.getDisplayName(requireContext()));
        etCurrencyCode.setText(spec.getDisplayCode(requireContext()));
        etCurrencySymbol.setText(spec.symbol);
        highlightCurrencyPill(pill);
    }

    private void highlightCurrencyPill(TextView active) {
        TextView[] pills = {btnCurYer, btnCurSar, btnCurUsd, btnCurLocal};
        int white = ContextCompat.getColor(requireContext(), android.R.color.white);
        int textNormal = ContextCompat.getColor(requireContext(), R.color.primary_text_color);
        for (TextView p : pills) {
            boolean sel = (p == active);
            p.setBackgroundResource(sel ? R.drawable.bg_currency_pill_selected : R.drawable.bg_currency_pill_normal);
            p.setTextColor(sel ? white : textNormal);
        }
    }

    private void setupStep2Listeners() {
        cardTplSupermarket.setOnClickListener(v -> selectTemplate("SUPERMARKET"));
        cardTplElectronics.setOnClickListener(v -> selectTemplate("ELECTRONICS"));
        cardTplHardware.setOnClickListener(v -> selectTemplate("HARDWARE"));
        cardTplServices.setOnClickListener(v -> selectTemplate("SERVICES"));
        cardTplGeneral.setOnClickListener(v -> selectTemplate("GENERAL"));
        selectTemplate(selectedTemplate);
    }

    private void selectTemplate(String code) {
        selectedTemplate = code;
        View[] cards = {cardTplSupermarket, cardTplElectronics, cardTplHardware, cardTplServices, cardTplGeneral};
        ImageView[] checks = {ivCheckSupermarket, ivCheckElectronics, ivCheckHardware, ivCheckServices, ivCheckGeneral};
        String[] codes = {"SUPERMARKET", "ELECTRONICS", "HARDWARE", "SERVICES", "GENERAL"};
        for (int i = 0; i < codes.length; i++) {
            boolean sel = codes[i].equals(code);
            cards[i].setBackgroundResource(sel ? R.drawable.bg_option_card_selected : R.drawable.bg_option_card_normal);
            checks[i].setVisibility(sel ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private void setupStep3Listeners() {
        cardModeSimple.setOnClickListener(v -> selectMode(BasicActivity.MODE_SIMPLE));
        cardModeAdvanced.setOnClickListener(v -> selectMode(BasicActivity.MODE_ADVANCED));
        selectMode(selectedMode);
    }

    private void selectMode(int mode) {
        selectedMode = mode;
        cardModeSimple.setBackgroundResource(
                mode == BasicActivity.MODE_SIMPLE ? R.drawable.bg_option_card_selected : R.drawable.bg_option_card_normal);
        cardModeAdvanced.setBackgroundResource(
                mode == BasicActivity.MODE_ADVANCED ? R.drawable.bg_option_card_selected : R.drawable.bg_option_card_normal);
    }

    private void setupFooterListeners() {
        btnTopAction.setOnClickListener(v -> {
            if (currentStep == 1) {
                finishOnboarding(false);
            } else {
                currentStep--;
                renderStep();
            }
        });

        btnNextStep.setOnClickListener(v -> {
            if (currentStep < 3) {
                currentStep++;
                renderStep();
            }
        });

        btnStartNow.setOnClickListener(v -> finishOnboarding(false));
        btnExploreDemo.setOnClickListener(v -> finishOnboarding(true));
    }

    private void renderStep() {
        tvStepIndicator.setText(getString(R.string.onboarding_step_indicator, currentStep, 3));
        btnTopAction.setText(currentStep == 1 ? R.string.btn_skip : R.string.btn_previous);

        layoutStep1.setVisibility(currentStep == 1 ? View.VISIBLE : View.GONE);
        layoutStep2.setVisibility(currentStep == 2 ? View.VISIBLE : View.GONE);
        layoutStep3.setVisibility(currentStep == 3 ? View.VISIBLE : View.GONE);

        btnNextStep.setVisibility(currentStep < 3 ? View.VISIBLE : View.GONE);
        layoutFinalButtons.setVisibility(currentStep == 3 ? View.VISIBLE : View.GONE);

        if (currentStep == 1) {
            tvStepTitle.setText(R.string.onboarding_step1_short_title);
            tvStepDesc.setText(R.string.onboarding_step1_short_desc);
        } else if (currentStep == 2) {
            tvStepTitle.setText(R.string.onboarding_step2_short_title);
            tvStepDesc.setText(R.string.onboarding_step2_desc);
        } else {
            tvStepTitle.setText(R.string.onboarding_step3_short_title);
            tvStepDesc.setText(R.string.onboarding_step3_short_desc);
        }
    }

    private void finishOnboarding(boolean loadDemo) {
        btnStartNow.setEnabled(false);
        btnExploreDemo.setEnabled(false);
        btnNextStep.setEnabled(false);

        Context appCtx = requireContext().getApplicationContext();

        String shopName = etBusinessName.getText() != null ? etBusinessName.getText().toString().trim() : "";
        if (shopName.isEmpty()) shopName = getString(R.string.app_name);
        String phone = etBusinessPhone.getText() != null ? etBusinessPhone.getText().toString().trim() : "";

        String curName = etCurrencyName.getText() != null ? etCurrencyName.getText().toString().trim() : getString(R.string.local_currency_name);
        String curCode = etCurrencyCode.getText() != null ? etCurrencyCode.getText().toString().trim() : getString(R.string.local_currency_code);
        String curSym = etCurrencySymbol.getText() != null ? etCurrencySymbol.getText().toString().trim() : getString(R.string.local_currency_symbol);

        if (curName.isEmpty()) curName = getString(R.string.local_currency_name);
        if (curCode.isEmpty()) curCode = curName;
        if (curSym.isEmpty()) curSym = curCode;

        prefs.saveString(PrefsManager.KEY_SHOP_NAME_AR, shopName);
        prefs.saveString(PrefsManager.KEY_SHOP_NAME_EN, shopName);
        if (!phone.isEmpty()) prefs.saveString(PrefsManager.KEY_PHONE, phone);
        prefs.saveString(PrefsManager.KEY_BUSINESS_TEMPLATE, selectedTemplate);
        prefs.saveInt(PrefsManager.KEY_EXPERIENCE_MODE, selectedMode);
        prefs.saveBoolean(PrefsManager.KEY_ONBOARDING_DONE, true);

        final boolean modeChanged = (selectedMode != initialMode);
        final CountryCurrencyResolver.CurrencySpec finalSpec =
                new CountryCurrencyResolver.CurrencySpec(curName, curName, curCode, curCode, curSym, false);

        Executors.newSingleThreadExecutor().execute(() -> {
            CountryCurrencyResolver.applyBaseCurrencySync(appCtx, finalSpec);
            if (loadDemo) {
                DemoDataSeeder.seedDemoDataSync(appCtx);
            }
            if (isAdded() && getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    if (loadDemo) {
                        Toast.makeText(appCtx, appCtx.getString(R.string.msg_demo_seeded), Toast.LENGTH_SHORT).show();
                    }
                    dismissAllowingStateLoss();
                    if (listener != null) {
                        listener.onOnboardingFinished(loadDemo, modeChanged);
                    }
                });
            }
        });
    }
}
