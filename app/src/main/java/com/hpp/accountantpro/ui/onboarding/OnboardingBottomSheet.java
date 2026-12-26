package com.hpp.accountantpro.ui.onboarding;
import com.hpp.accountantpro.utils.AppExecutors;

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
 * معالج التهيئة الأول التفاعلي (3 خطوات) داخل BottomSheet حقيقي:
 * - الخطوة 1: اسم النشاط + عملتان فقط (العملة الافتراضية/المكتشفة من الموقع أو «محلي» دائماً كمختارة افتراضياً + الدولار الأمريكي)،
 *   مع تنبيه بإمكانية إضافة أي عملات أخرى لاحقاً من الإعدادات، وإمكانية إظهار وتعديل تفاصيل العملة بالبداية.
 * - الخطوة 2: 10 أنشطة تجارية بأيقونات واضحة وقائمة قابلة للتمرير بسلاسة.
 * - الخطوة 3: اختيار الوضع السهل للتاجر أو الوضع المحاسبي المتقدم + البدء أو استكشاف البيانات التجريبية.
 */
public class OnboardingBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnOnboardingFinishedListener {
        void onOnboardingFinished(boolean demoSeeded, boolean modeChanged);
    }

    private static final String ARG_FORCE_CANCELABLE = "arg_cancelable";

    private static final String[] TEMPLATE_CODES = {
            "SUPERMARKET", "ELECTRONICS", "HARDWARE", "CLOTHING", "PHARMACY",
            "RESTAURANT", "COSMETICS", "STATIONERY", "SERVICES", "GENERAL"
    };

    private PrefsManager prefs;
    private OnOnboardingFinishedListener listener;

    private int currentStep = 1;
    private String selectedTemplate = "SUPERMARKET";
    private int selectedMode = BasicActivity.MODE_SIMPLE;
    private int initialMode = BasicActivity.MODE_SIMPLE;

    // العملة الافتراضية المحفوظة للخيار الأول (إما عملة البلد المكتشفة أو محلي)
    private String defaultCurName;
    private String defaultCurCode;
    private String defaultCurSymbol;

    private androidx.core.widget.NestedScrollView scrollOnboardingRoot;
    private TextView tvStepIndicator, btnTopAction, tvStepTitle, tvStepDesc;
    private View layoutStep1, layoutStep2, layoutStep3, layoutCustomCurrency, layoutFinalButtons;
    private EditText etMainOpening;
    private EditText etBusinessName, etBusinessPhone, etCurrencyName, etCurrencyCode, etCurrencySymbol;
    private TextView btnCurDefault, btnCurUsd, btnToggleCustomCurrency;
    private View[] templateCards;
    private ImageView[] templateChecks;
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
        scrollOnboardingRoot = v.findViewById(R.id.scrollOnboardingRoot);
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
        etMainOpening = v.findViewById(R.id.etMainOpening);
        etCurrencySymbol = v.findViewById(R.id.etCurrencySymbol);

        // ضمان محاذاة حقل الهاتف والاسم حسب اتجاه اللغة (يمين في العربية ويسار في الإنجليزية)
        etBusinessPhone.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        etBusinessPhone.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
        etBusinessName.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        etBusinessName.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);

        btnCurDefault = v.findViewById(R.id.btnCurDefault);
        btnCurUsd = v.findViewById(R.id.btnCurUsd);
        btnToggleCustomCurrency = v.findViewById(R.id.btnToggleCustomCurrency);

        templateCards = new View[]{
                v.findViewById(R.id.cardTplSupermarket),
                v.findViewById(R.id.cardTplElectronics),
                v.findViewById(R.id.cardTplHardware),
                v.findViewById(R.id.cardTplClothing),
                v.findViewById(R.id.cardTplPharmacy),
                v.findViewById(R.id.cardTplRestaurant),
                v.findViewById(R.id.cardTplCosmetics),
                v.findViewById(R.id.cardTplStationery),
                v.findViewById(R.id.cardTplServices),
                v.findViewById(R.id.cardTplGeneral)
        };

        templateChecks = new ImageView[]{
                v.findViewById(R.id.ivCheckSupermarket),
                v.findViewById(R.id.ivCheckElectronics),
                v.findViewById(R.id.ivCheckHardware),
                v.findViewById(R.id.ivCheckClothing),
                v.findViewById(R.id.ivCheckPharmacy),
                v.findViewById(R.id.ivCheckRestaurant),
                v.findViewById(R.id.ivCheckCosmetics),
                v.findViewById(R.id.ivCheckStationery),
                v.findViewById(R.id.ivCheckServices),
                v.findViewById(R.id.ivCheckGeneral)
        };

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

        CountryCurrencyResolver.CurrencySpec localFallback = CountryCurrencyResolver.getLocalFallbackSpec(requireContext());
        String savedName = prefs.getString(PrefsManager.KEY_CURRENCY_NAME, "");
        String savedCode = prefs.getString(PrefsManager.KEY_CURRENCY_CODE, "");
        String savedSym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");

        boolean savedIsUsd = "USD".equalsIgnoreCase(savedCode) || "$".equals(savedSym);

        if (savedName.isEmpty() || savedIsUsd) {
            defaultCurName = localFallback.getDisplayName(requireContext());
            defaultCurCode = localFallback.getDisplayCode(requireContext());
            defaultCurSymbol = localFallback.symbol;
            btnCurDefault.setText(getString(R.string.cur_short_local));
        } else {
            defaultCurName = savedName;
            defaultCurCode = !savedCode.isEmpty() ? savedCode : savedName;
            defaultCurSymbol = !savedSym.isEmpty() ? savedSym : defaultCurCode;
            // إذا كانت العملة المكتشفة من الموقع غير «محلي» نعرض اسمها واضحاً في الكبسولة الأولى
            boolean isLocalLiteral = defaultCurName.equalsIgnoreCase(getString(R.string.local_currency_name))
                    || defaultCurName.equalsIgnoreCase("Local");
            if (isLocalLiteral) {
                btnCurDefault.setText(getString(R.string.cur_short_local));
            } else {
                btnCurDefault.setText(defaultCurName);
            }
        }

        // الخيار الأول (العملة الافتراضية/عملة البلد/محلي) يكون مختاراً دائماً بالبداية
        // إلا إذا كان المستخدم قد اختار الدولار صراحةً مسبقاً
        if (savedIsUsd) {
            applyUsdCurrency();
        } else {
            applyDefaultCurrency();
        }
    }

    private void setupStep1Listeners() {
        btnCurDefault.setOnClickListener(v -> applyDefaultCurrency());
        btnCurUsd.setOnClickListener(v -> applyUsdCurrency());

        btnToggleCustomCurrency.setOnClickListener(v -> {
            boolean show = layoutCustomCurrency.getVisibility() != View.VISIBLE;
            layoutCustomCurrency.setVisibility(show ? View.VISIBLE : View.GONE);
        });
    }

    private void applyDefaultCurrency() {
        etCurrencyName.setText(defaultCurName);
        etCurrencyCode.setText(defaultCurCode);
        etCurrencySymbol.setText(defaultCurSymbol);
        highlightCurrencyPill(btnCurDefault);
    }

    private void applyUsdCurrency() {
        CountryCurrencyResolver.CurrencySpec usd = CountryCurrencyResolver.resolveByCountryIso(requireContext(), "US");
        etCurrencyName.setText(usd.getDisplayName(requireContext()));
        etCurrencyCode.setText(usd.getDisplayCode(requireContext()));
        etCurrencySymbol.setText(usd.symbol);
        highlightCurrencyPill(btnCurUsd);
    }

    private void highlightCurrencyPill(TextView active) {
        TextView[] pills = {btnCurDefault, btnCurUsd};
        int white = ContextCompat.getColor(requireContext(), android.R.color.white);
        int textNormal = ContextCompat.getColor(requireContext(), R.color.primary_text_color);
        for (TextView p : pills) {
            boolean sel = (p == active);
            p.setBackgroundResource(sel ? R.drawable.bg_currency_pill_selected : R.drawable.bg_currency_pill_normal);
            p.setTextColor(sel ? white : textNormal);
        }
    }

    private void setupStep2Listeners() {
        for (int i = 0; i < TEMPLATE_CODES.length; i++) {
            final String code = TEMPLATE_CODES[i];
            templateCards[i].setOnClickListener(v -> selectTemplate(code));
        }
        selectTemplate(selectedTemplate);
    }

    private void selectTemplate(String code) {
        selectedTemplate = code;
        boolean matched = false;
        for (int i = 0; i < TEMPLATE_CODES.length; i++) {
            boolean sel = TEMPLATE_CODES[i].equals(code);
            if (sel) matched = true;
            templateCards[i].setBackgroundResource(sel ? R.drawable.bg_option_card_selected : R.drawable.bg_option_card_normal);
            templateChecks[i].setVisibility(sel ? View.VISIBLE : View.INVISIBLE);
        }
        if (!matched && templateCards.length > 0) {
            selectedTemplate = TEMPLATE_CODES[0];
            templateCards[0].setBackgroundResource(R.drawable.bg_option_card_selected);
            templateChecks[0].setVisibility(View.VISIBLE);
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
        if (currentStep != 1 && getView() != null) {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(getView().getWindowToken(), 0);
            }
        }
        if (scrollOnboardingRoot != null) {
            scrollOnboardingRoot.scrollTo(0, 0);
        }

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
        if (!btnStartNow.isEnabled()) return;
        String raw=etMainOpening.getText().toString().trim();
        double opening=raw.isEmpty()?0:com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(raw,Double.NaN);
        if (!Double.isFinite(opening) || opening<0 || (opening>0 && opening<0.01)) {
            currentStep=1;
            renderStep();
            etMainOpening.setError(getString(R.string.err_invalid_amount));
            etMainOpening.requestFocus();
            return;
        }
        var owner=com.hpp.accountantpro.utils.SessionManager.getInstance(requireContext()).getCurrentUser();
        if (owner==null || !owner.isSuperAdmin) return;
        btnTopAction.setEnabled(false);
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
        final boolean creating = !prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE, false)
                && !"EMPLOYEE".equals(prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST"));

        final String finalShopName = shopName;
        final String finalPhone = phone;
        final boolean modeChanged = (selectedMode != initialMode);
        final CountryCurrencyResolver.CurrencySpec finalSpec =
                new CountryCurrencyResolver.CurrencySpec(curName, curName, curCode, curCode, curSym, false);

        AppExecutors.get().io().execute(() -> {
            if (creating) {
                var db=com.hpp.accountantpro.data.AppDatabase.getDatabase(appCtx);
                try {
                    db.runInTransaction(() -> {
                        com.hpp.accountantpro.data.AppDatabase.initializeNewCompany(appCtx, finalSpec);
                        if (opening>0) new com.hpp.accountantpro.accounting.AccountingEngine(appCtx,db)
                            .postBoxOpeningSync("box_main",opening,owner.id);
                    });
                } catch (RuntimeException failure) {
                    android.util.Log.e("Onboarding","Company setup failed",failure);
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                        if (!isAdded() || getView()==null) return;
                        btnTopAction.setEnabled(true);
                        btnStartNow.setEnabled(true);
                        btnNextStep.setEnabled(true);
                        btnExploreDemo.setEnabled(true);
                        currentStep=1;
                        renderStep();
                        etMainOpening.setError(getString(R.string.setup_opening_error));
                        etMainOpening.requestFocus();
                    });
                    return;
                }
                prefs.saveBoolean(PrefsManager.KEY_ONBOARDING_DONE, true);
                prefs.saveBoolean(PrefsManager.KEY_PENDING_NEW_USER, false);
            } else {
                CountryCurrencyResolver.applyBaseCurrencySync(appCtx, finalSpec);
            }
            // رفع بيانات المنشأة والفرع والمخزن والعملات ومنارة المزامنة في WriteBatch واحد للحسابات المسجلة فقط (لا يُستدعى للضيف)
            com.hpp.accountantpro.data.cloud.CloudAuthRepository.uploadOnboardingCompanySetupBatch(
                    appCtx,
                    finalShopName,
                    finalPhone,
                    selectedTemplate,
                    selectedMode,
                    finalSpec
            );
            if (creating) com.hpp.accountantpro.sync.SyncManager.triggerSync(appCtx);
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
