package com.hpp.accountantpro.ui.settings;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.NumericInputHelper;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.CurrencySubunitHelper;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * شيت إدارة العملات وأسعار الصرف والفكة (المرحلة F.4):
 * - عند الفتح: يعرض قائمة العملات الحالية فقط وأسفلها زر (+ إضافة عملة جديدة).
 * - عند اختيار تعديل عملة: يفتح النموذج ببياناتها وزر (حفظ التعديل).
 * - عند النقر على (+ إضافة عملة جديدة): يفتح النموذج فارغاً مع زر (حفظ العملة) واقتراح الفكة تلقائياً.
 */
public class CurrencyManagerBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private AppDatabase db;
    private PrefsManager prefs;
    private Currency editingCurrency = null;
    private String baseSymbolOrCode = CurrencySubunitHelper.RIAL_UNICODE_SYMBOL;
    private boolean isArabicUi = resolveArabicUi();

    private RecyclerView rvCurrencies;
    private CurrencyAdapter adapter;
    private View cardCurrencyForm;
    private TextView tvCurrencyFormTitle, tvCurRateHint;
    private MaterialButton btnShowAddCurrencyForm, btnResetCurrencyForm, btnSaveCurrency;
    private TextInputLayout tilCurName, tilCurCode, tilCurSymbol, tilCurRate;
    private TextInputEditText etCurName, etCurCode, etCurSymbol, etCurRate;
    private AutoCompleteTextView actCurSubunit;

    public static CurrencyManagerBottomSheet newInstance() {
        return new CurrencyManagerBottomSheet();
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_currency_manager;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        db = AppDatabase.getDatabase(requireContext());
        prefs = PrefsManager.getInstance(requireContext());
        isArabicUi = resolveArabicUi();

        String savedBaseSym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
        if (!savedBaseSym.isEmpty()) {
            baseSymbolOrCode = CurrencySubunitHelper.normalizeSymbol(
                    prefs.getString(PrefsManager.KEY_CURRENCY_CODE, ""), savedBaseSym);
        }

        rvCurrencies = view.findViewById(R.id.rvCurrencies);
        cardCurrencyForm = view.findViewById(R.id.cardCurrencyForm);
        btnShowAddCurrencyForm = view.findViewById(R.id.btnShowAddCurrencyForm);
        tvCurrencyFormTitle = view.findViewById(R.id.tvCurrencyFormTitle);
        tvCurRateHint = view.findViewById(R.id.tvCurRateHint);
        btnResetCurrencyForm = view.findViewById(R.id.btnResetCurrencyForm);
        btnSaveCurrency = view.findViewById(R.id.btnSaveCurrency);
        tilCurName = view.findViewById(R.id.tilCurName);
        tilCurCode = view.findViewById(R.id.tilCurCode);
        tilCurSymbol = view.findViewById(R.id.tilCurSymbol);
        tilCurRate = view.findViewById(R.id.tilCurRate);
        etCurName = view.findViewById(R.id.etCurName);
        etCurCode = view.findViewById(R.id.etCurCode);
        etCurSymbol = view.findViewById(R.id.etCurSymbol);
        etCurRate = view.findViewById(R.id.etCurRate);
        actCurSubunit = view.findViewById(R.id.actCurSubunit);
        ImageButton btnClose = view.findViewById(R.id.btnCloseCurrencySheet);

        setupSubunitDropdown();

        btnClose.setOnClickListener(v -> dismiss());
        btnShowAddCurrencyForm.setOnClickListener(v -> openAddForm());
        btnResetCurrencyForm.setOnClickListener(v -> collapseForm());
        btnSaveCurrency.setOnClickListener(v -> saveCurrency());

        // اقتراح الفكة ورمز الريال تلقائياً عند كتابة كود العملة في وضع الإضافة
        etCurCode.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (editingCurrency != null || s == null) return;
                String code = s.toString().trim().toUpperCase(Locale.US);
                if (code.length() == 3) {
                    if (actCurSubunit.getText() == null || actCurSubunit.getText().toString().trim().isEmpty()) {
                        actCurSubunit.setText(CurrencySubunitHelper.resolveDefaultSubunit(code, isArabicUi), false);
                    }
                    if ((etCurSymbol.getText() == null || etCurSymbol.getText().toString().trim().isEmpty())
                            && CurrencySubunitHelper.isRialCurrency(code)) {
                        etCurSymbol.setText(CurrencySubunitHelper.RIAL_UNICODE_SYMBOL);
                    }
                }
            }
        });

        rvCurrencies.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new CurrencyAdapter(this::populateForEdit);
        rvCurrencies.setAdapter(adapter);

        // الحالة الابتدائية: إخفاء النموذج وإظهار القائمة + زر الإضافة فقط
        collapseForm();

        db.currencyDao().getAllCurrencies().observe(getViewLifecycleOwner(), list -> {
            List<Currency> safe = list != null ? list : new ArrayList<>();
            for (Currency c : safe) {
                if (c.isBaseCurrency) {
                    String s = CurrencySubunitHelper.normalizeSymbol(c.code, c.symbol);
                    if (!s.isEmpty()) baseSymbolOrCode = s;
                    break;
                }
            }
            adapter.setItems(safe);
        });
    }
    private boolean resolveArabicUi() {
        try {
            android.content.res.Configuration cfg = requireContext().getResources().getConfiguration();
            if (cfg != null && cfg.getLocales() != null && !cfg.getLocales().isEmpty()) {
                String lang = cfg.getLocales().get(0).getLanguage();
                if ("ar".equalsIgnoreCase(lang)) return true;
                if ("en".equalsIgnoreCase(lang)) return false;
            }
        } catch (Exception ignored) {}
        return "ar".equalsIgnoreCase(java.util.Locale.getDefault().getLanguage());
    }


    private void setupSubunitDropdown() {
        List<String> options = CurrencySubunitHelper.getStandardSubunitOptions(isArabicUi);
        actCurSubunit.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, options));
    }

    private void openAddForm() {
        editingCurrency = null;
        cardCurrencyForm.setVisibility(View.VISIBLE);
        btnShowAddCurrencyForm.setVisibility(View.GONE);
        tvCurrencyFormTitle.setText(R.string.currency_add_new_title);
        btnSaveCurrency.setText(R.string.btn_save_currency_new);

        etCurName.setText("");
        etCurCode.setText("");
        etCurCode.setEnabled(true);
        etCurSymbol.setText("");
        actCurSubunit.setText("", false);
        etCurRate.setText("");
        etCurRate.setEnabled(true);
        tvCurRateHint.setVisibility(View.GONE);
        clearFieldErrors();
        etCurName.requestFocus();
    }

    private void populateForEdit(Currency c) {
        editingCurrency = c;
        cardCurrencyForm.setVisibility(View.VISIBLE);
        btnShowAddCurrencyForm.setVisibility(View.GONE);
        tvCurrencyFormTitle.setText(getString(R.string.currency_edit_title_fmt, c.name != null ? c.name : c.code));
        btnSaveCurrency.setText(R.string.btn_save_currency_edit);

        etCurName.setText(c.name);
        etCurCode.setText(c.code);
        etCurCode.setEnabled(!c.isBaseCurrency);
        etCurSymbol.setText(CurrencySubunitHelper.normalizeSymbol(c.code, c.symbol));
        String sub = (c.subunitName != null && !c.subunitName.trim().isEmpty())
                ? c.subunitName.trim()
                : CurrencySubunitHelper.resolveDefaultSubunit(c.code, isArabicUi);
        actCurSubunit.setText(sub, false);

        etCurRate.setText(formatRate(c.isBaseCurrency ? 1.0 : c.exchangeRate));
        etCurRate.setEnabled(!c.isBaseCurrency);
        tvCurRateHint.setVisibility(c.isBaseCurrency ? View.VISIBLE : View.GONE);
        if (c.isBaseCurrency) {
            tvCurRateHint.setText(R.string.currency_base_rate_locked_hint);
        }
        clearFieldErrors();
        if (!c.isBaseCurrency) {
            etCurRate.requestFocus();
        } else {
            etCurName.requestFocus();
        }
    }

    private void collapseForm() {
        editingCurrency = null;
        cardCurrencyForm.setVisibility(View.GONE);
        btnShowAddCurrencyForm.setVisibility(View.VISIBLE);
        clearFieldErrors();
    }

    private void clearFieldErrors() {
        tilCurName.setError(null);
        tilCurCode.setError(null);
        tilCurRate.setError(null);
    }

    private void saveCurrency() {
        String name = etCurName.getText() != null ? etCurName.getText().toString().trim() : "";
        String code = etCurCode.getText() != null ? etCurCode.getText().toString().trim().toUpperCase(Locale.US) : "";
        String rawSymbol = etCurSymbol.getText() != null ? etCurSymbol.getText().toString().trim() : "";
        String rawSubunit = actCurSubunit.getText() != null ? actCurSubunit.getText().toString().trim() : "";
        String rateStr = etCurRate.getText() != null ? etCurRate.getText().toString().trim() : "";

        if (name.isEmpty()) {
            tilCurName.setError(getString(R.string.err_required));
            return;
        }
        tilCurName.setError(null);

        if (code.isEmpty()) {
            tilCurCode.setError(getString(R.string.err_required));
            return;
        }
        tilCurCode.setError(null);

        final String finalSymbol = CurrencySubunitHelper.normalizeSymbol(code, rawSymbol.isEmpty() ? code : rawSymbol);
        final String finalSubunit = rawSubunit.isEmpty()
                ? CurrencySubunitHelper.resolveDefaultSubunit(code, isArabicUi)
                : rawSubunit;

        boolean isEditingBase = (editingCurrency != null && editingCurrency.isBaseCurrency);
        double rate = 1.0;
        if (!isEditingBase) {
            try {
                rate = NumericInputHelper.parseDouble(rateStr);
            } catch (NumberFormatException e) {
                rate = 0.0;
            }
            if (rate <= 0.0) {
                tilCurRate.setError(getString(R.string.err_invalid_exchange_rate));
                return;
            }
        }
        tilCurRate.setError(null);

        final double finalRate = rate;
        final Currency targetEdit = editingCurrency;
        final android.content.Context appCtx = requireContext().getApplicationContext();

        btnSaveCurrency.setEnabled(false);

        AppExecutors.get().io().execute(() -> {
            try {
                db.runInTransaction(() -> {
                    long now = System.currentTimeMillis();
                    if (targetEdit != null) {
                        targetEdit.name = name;
                        if (!targetEdit.isBaseCurrency) targetEdit.code = code;
                        targetEdit.symbol = finalSymbol;
                        targetEdit.subunitName = finalSubunit;
                        targetEdit.exchangeRate = targetEdit.isBaseCurrency ? 1.0 : finalRate;
                        targetEdit.isSynced = false;
                        targetEdit.updatedAt = now;
                        db.currencyDao().update(targetEdit);

                        if (targetEdit.isBaseCurrency) {
                            prefs.saveString(PrefsManager.KEY_CURRENCY_NAME, name);
                            prefs.saveString(PrefsManager.KEY_CURRENCY_SYMBOL, finalSymbol);
                            prefs.saveString(PrefsManager.KEY_CURRENCY_SUBUNIT, finalSubunit);
                        }
                    } else {
                        Currency byCode = db.currencyDao().getCurrencyByCodeSync(code);
                        if (byCode != null) {
                            byCode.name = name;
                            byCode.symbol = finalSymbol;
                            byCode.subunitName = finalSubunit;
                            byCode.exchangeRate = byCode.isBaseCurrency ? 1.0 : finalRate;
                            byCode.isSynced = false;
                            byCode.updatedAt = now;
                            db.currencyDao().update(byCode);
                        } else {
                            Currency fresh = new Currency();
                            fresh.name = name;
                            fresh.code = code;
                            fresh.symbol = finalSymbol;
                            fresh.subunitName = finalSubunit;
                            fresh.exchangeRate = finalRate;
                            fresh.isBaseCurrency = false;
                            fresh.isSynced = false;
                            db.currencyDao().insert(fresh);
                        }
                    }
                });

                SyncManager.triggerSync(appCtx);

                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnSaveCurrency.setEnabled(true);
                    Toast.makeText(requireContext(), R.string.msg_currency_saved, Toast.LENGTH_SHORT).show();
                    collapseForm();
                });
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnSaveCurrency.setEnabled(true);
                    Toast.makeText(requireContext(),
                            getString(R.string.err_generic, e.getMessage() != null ? e.getMessage() : "Error"),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private String formatRate(double rate) {
        if (rate == Math.floor(rate)) return String.format(Locale.US, "%.0f", rate);
        return String.format(Locale.US, "%.4f", rate);
    }

    private interface OnCurrencySelect {
        void onSelect(Currency currency);
    }

    private class CurrencyAdapter extends RecyclerView.Adapter<CurrencyAdapter.VH> {
        private final OnCurrencySelect listener;
        private final List<Currency> items = new ArrayList<>();

        CurrencyAdapter(OnCurrencySelect l) { this.listener = l; }

        void setItems(List<Currency> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_currency_row, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Currency c = items.get(position);
            String sym = CurrencySubunitHelper.normalizeSymbol(c.code, c.symbol);
            h.tvSymbol.setText(!sym.isEmpty() ? sym : c.code);
            h.tvName.setText(c.name + " (" + c.code + ")");
            h.tvBaseBadge.setVisibility(c.isBaseCurrency ? View.VISIBLE : View.GONE);

            String sub = (c.subunitName != null && !c.subunitName.trim().isEmpty())
                    ? c.subunitName.trim()
                    : CurrencySubunitHelper.resolveDefaultSubunit(c.code, isArabicUi);
            String subPart = getString(R.string.currency_subunit_preview_fmt, sub);

            if (c.isBaseCurrency) {
                h.tvRate.setText(subPart + " • " + getString(R.string.currency_base_rate_locked_hint));
            } else {
                String ratePreview = getString(R.string.currency_rate_preview_fmt,
                        c.code, formatRate(c.exchangeRate), baseSymbolOrCode);
                h.tvRate.setText(ratePreview + " • " + subPart);
            }
            h.itemView.setOnClickListener(v -> listener.onSelect(c));
        }

        @Override public int getItemCount() { return items.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvSymbol, tvName, tvBaseBadge, tvRate;
            VH(View v) {
                super(v);
                tvSymbol = v.findViewById(R.id.tvCurRowSymbol);
                tvName = v.findViewById(R.id.tvCurRowName);
                tvBaseBadge = v.findViewById(R.id.tvCurRowBaseBadge);
                tvRate = v.findViewById(R.id.tvCurRowRatePreview);
            }
        }
    }
}
