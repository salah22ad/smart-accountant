package com.hpp.accountantpro.ui.sales;

import com.hpp.accountantpro.R;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.databinding.DialogPaymentBottomSheetBinding;
import java.util.ArrayList;
import java.util.List;

public class PaymentBottomSheetFragment extends BottomSheetDialogFragment {

    private DialogPaymentBottomSheetBinding binding;
    private PaymentListener listener;
    private double totalRequiredLocal;

    // قوائم البيانات
    private List<Box> boxes = new ArrayList<>();
    private List<Currency> currencies = new ArrayList<>();

    public interface PaymentListener {
        void onPaymentConfirmed(String boxId, double foreignAmount, double exchangeRate, String currencySymbol, String note);
    }

    public static PaymentBottomSheetFragment newInstance(double totalAmount, PaymentListener listener) {
        PaymentBottomSheetFragment fragment = new PaymentBottomSheetFragment();
        fragment.totalRequiredLocal = totalAmount;
        fragment.listener = listener;
        return fragment;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = DialogPaymentBottomSheetBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // تعبئة البيانات الأولية
        binding.tvTotalRequired.setText(String.format("%,.2f", totalRequiredLocal));
        binding.etExchangeRate.setText("1.0"); // افتراضي

        // مراقبة الحسابات (المصارفة اللحظية)
        TextWatcher calculator = new TextWatcher() {
            public void afterTextChanged(Editable s) { calculateLocalEquivalent(); }
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
        };
        binding.etForeignAmount.addTextChangedListener(calculator);
        binding.etExchangeRate.addTextChangedListener(calculator);

        // زر التأكيد
        binding.btnConfirmPayment.setOnClickListener(v -> {
            if (validate()) {
                String boxId = boxes.get(binding.spBox.getSelectedItemPosition()).id;
                double foreign = Double.parseDouble(binding.etForeignAmount.getText().toString());
                double rate = Double.parseDouble(binding.etExchangeRate.getText().toString());
                String symbol = currencies.get(binding.spCurrency.getSelectedItemPosition()).symbol;
                String note = binding.etNote.getText().toString();

                listener.onPaymentConfirmed(boxId, foreign, rate, symbol, note);
                dismiss();
            }
        });
    }

    private void calculateLocalEquivalent() {
        try {
            double foreign = Double.parseDouble(binding.etForeignAmount.getText().toString());
            double rate = Double.parseDouble(binding.etExchangeRate.getText().toString());
            double local = foreign * rate;
            binding.tvLocalEquivalent.setText(String.format("%,.2f", local));

            // تغيير اللون إذا تجاوز المبلغ المطلوب
            if (local > totalRequiredLocal) binding.tvLocalEquivalent.setTextColor(0xFFE91E63);
            else binding.tvLocalEquivalent.setTextColor(0xFF4CAF50);

        } catch (NumberFormatException e) {
            binding.tvLocalEquivalent.setText("0.00");
        }
    }

    public void setBoxes(List<Box> boxesList) {
        this.boxes = boxesList;
        if (binding == null) return;
        List<String> names = new ArrayList<>();
        for (Box b : boxes) names.add(b.name);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spBox.setAdapter(adapter);
    }

    public void setCurrencies(List<Currency> currencyList) {
        this.currencies = currencyList;
        if (binding == null) return;
        List<String> names = new ArrayList<>();
        for (Currency c : currencies) names.add(c.name + " (" + c.symbol + ")");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spCurrency.setAdapter(adapter);

        // عند تغيير العملة، نحدث سعر الصرف تلقائياً
        binding.spCurrency.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) {
                binding.etExchangeRate.setText(String.valueOf(currencies.get(pos).exchangeRate));
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
    }

    private boolean validate() {
        if (binding.etForeignAmount.getText().toString().isEmpty()) {
            binding.etForeignAmount.setError(getString(R.string.err_required));
            return false;
        }
        if (boxes.isEmpty()) {
            // تنبيه: لا توجد صناديق
            return false;
        }
        return true;
    }
}