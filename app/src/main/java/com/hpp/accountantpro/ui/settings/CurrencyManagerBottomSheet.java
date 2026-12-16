package com.hpp.accountantpro.ui.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * شيت إدارة العملات وأسعار الصرف اليومية (Sheet-First — Android 17 Material 3 Expressive).
 * يتيح استعراض العملات، تعديل سعر الصرف اليومي مقابل العملة الأساسية، وإضافة عملات جديدة فوراً.
 */
public class CurrencyManagerBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private AppDatabase db;
    private PrefsManager prefs;
    private Currency editingCurrency = null;
    private String baseCode = "YER";

    private RecyclerView rvCurrencies;
    private CurrencyAdapter adapter;
    private TextView tvCurrencyFormTitle, tvCurRateHint;
    private MaterialButton btnResetCurrencyForm, btnSaveCurrency;
    private TextInputLayout tilCurName, tilCurCode, tilCurSymbol, tilCurRate;
    private TextInputEditText etCurName, etCurCode, etCurSymbol, etCurRate;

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
        String savedBaseCode = prefs.getString(PrefsManager.KEY_CURRENCY_CODE, "");
        if (!savedBaseCode.isEmpty()) baseCode = savedBaseCode;

        rvCurrencies = view.findViewById(R.id.rvCurrencies);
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
        ImageButton btnClose = view.findViewById(R.id.btnCloseCurrencySheet);

        btnClose.setOnClickListener(v -> dismiss());
        btnResetCurrencyForm.setOnClickListener(v -> clearForm());
        btnSaveCurrency.setOnClickListener(v -> saveCurrency());

        rvCurrencies.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new CurrencyAdapter(this::populateForEdit);
        rvCurrencies.setAdapter(adapter);

        db.currencyDao().getAllCurrencies().observe(getViewLifecycleOwner(), list -> {
            List<Currency> safe = list != null ? list : new ArrayList<>();
            for (Currency c : safe) {
                if (c.isBaseCurrency && c.code != null && !c.code.isEmpty()) {
                    baseCode = c.code;
                    break;
                }
            }
            adapter.setItems(safe);
        });
    }

    private void populateForEdit(Currency c) {
        editingCurrency = c;
        btnResetCurrencyForm.setVisibility(View.VISIBLE);
        tvCurrencyFormTitle.setText(getString(R.string.edit) + " — " + (c.name != null ? c.name : c.code));
        etCurName.setText(c.name);
        etCurCode.setText(c.code);
        etCurCode.setEnabled(!c.isBaseCurrency);
        etCurSymbol.setText(c.symbol);
        etCurRate.setText(formatRate(c.isBaseCurrency ? 1.0 : c.exchangeRate));
        etCurRate.setEnabled(!c.isBaseCurrency);
        tvCurRateHint.setVisibility(c.isBaseCurrency ? View.VISIBLE : View.GONE);
        if (c.isBaseCurrency) {
            tvCurRateHint.setText(R.string.currency_base_rate_locked_hint);
        }
        etCurRate.requestFocus();
    }

    private void clearForm() {
        editingCurrency = null;
        btnResetCurrencyForm.setVisibility(View.GONE);
        tvCurrencyFormTitle.setText(R.string.currency_add_edit_title);
        etCurName.setText("");
        etCurCode.setText("");
        etCurCode.setEnabled(true);
        etCurSymbol.setText("");
        etCurRate.setText("");
        etCurRate.setEnabled(true);
        tvCurRateHint.setVisibility(View.GONE);
        tilCurName.setError(null);
        tilCurCode.setError(null);
        tilCurRate.setError(null);
    }

    private void saveCurrency() {
        String name = etCurName.getText() != null ? etCurName.getText().toString().trim() : "";
        String code = etCurCode.getText() != null ? etCurCode.getText().toString().trim().toUpperCase(Locale.US) : "";
        String symbol = etCurSymbol.getText() != null ? etCurSymbol.getText().toString().trim() : "";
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

        if (symbol.isEmpty()) symbol = code;

        boolean isEditingBase = (editingCurrency != null && editingCurrency.isBaseCurrency);
        double rate = 1.0;
        if (!isEditingBase) {
            try {
                rate = Double.parseDouble(rateStr.replace(",", "."));
            } catch (NumberFormatException e) {
                rate = 0.0;
            }
            if (rate <= 0.0) {
                tilCurRate.setError(getString(R.string.err_invalid_exchange_rate));
                return;
            }
        }
        tilCurRate.setError(null);

        final String finalSymbol = symbol;
        final double finalRate = rate;
        final Currency targetEdit = editingCurrency;

        btnSaveCurrency.setEnabled(false);

        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                db.runInTransaction(() -> {
                    if (targetEdit != null) {
                        targetEdit.name = name;
                        if (!targetEdit.isBaseCurrency) targetEdit.code = code;
                        targetEdit.symbol = finalSymbol;
                        targetEdit.exchangeRate = targetEdit.isBaseCurrency ? 1.0 : finalRate;
                        targetEdit.updatedAt = System.currentTimeMillis();
                        db.currencyDao().update(targetEdit);

                        if (targetEdit.isBaseCurrency) {
                            prefs.saveString(PrefsManager.KEY_CURRENCY_NAME, name);
                            prefs.saveString(PrefsManager.KEY_CURRENCY_SYMBOL, finalSymbol);
                        }
                    } else {
                        Currency byCode = db.currencyDao().getCurrencyByCodeSync(code);
                        if (byCode != null) {
                            byCode.name = name;
                            byCode.symbol = finalSymbol;
                            byCode.exchangeRate = byCode.isBaseCurrency ? 1.0 : finalRate;
                            byCode.updatedAt = System.currentTimeMillis();
                            db.currencyDao().update(byCode);
                        } else {
                            Currency fresh = new Currency();
                            fresh.name = name;
                            fresh.code = code;
                            fresh.symbol = finalSymbol;
                            fresh.exchangeRate = finalRate;
                            fresh.isBaseCurrency = false;
                            db.currencyDao().insert(fresh);
                        }
                    }
                });

                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnSaveCurrency.setEnabled(true);
                    Toast.makeText(requireContext(), R.string.msg_currency_saved, Toast.LENGTH_SHORT).show();
                    clearForm();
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
            String sym = (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : c.code;
            h.tvSymbol.setText(sym);
            h.tvName.setText(c.name + " (" + c.code + ")");
            h.tvBaseBadge.setVisibility(c.isBaseCurrency ? View.VISIBLE : View.GONE);

            if (c.isBaseCurrency) {
                h.tvRate.setText(R.string.currency_base_rate_locked_hint);
            } else {
                h.tvRate.setText(getString(R.string.currency_rate_preview_fmt,
                        c.code, formatRate(c.exchangeRate), baseCode));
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
