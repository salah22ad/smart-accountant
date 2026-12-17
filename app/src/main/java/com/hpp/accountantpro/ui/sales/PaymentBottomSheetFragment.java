package com.hpp.accountantpro.ui.sales;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.databinding.DialogPaymentBottomSheetBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PaymentBottomSheetFragment extends BottomSheetDialogFragment {

    private static final String ARG_TOTAL_REQUIRED = "arg_total_required";

    private DialogPaymentBottomSheetBinding binding;
    private SalesViewModel salesViewModel;
    private PaymentListener listener;
    private double totalRequiredLocal;

    private List<Box> boxes = new ArrayList<>();
    private List<Currency> currencies = new ArrayList<>();

    public interface PaymentListener {
        void onPaymentConfirmed(String boxId, double foreignAmount, double exchangeRate, String currencySymbol, String note);
    }

    public static PaymentBottomSheetFragment newInstance(double totalAmount, PaymentListener listener) {
        PaymentBottomSheetFragment fragment = new PaymentBottomSheetFragment();
        Bundle args = new Bundle();
        args.putDouble(ARG_TOTAL_REQUIRED, totalAmount);
        fragment.setArguments(args);
        fragment.totalRequiredLocal = totalAmount;
        fragment.listener = listener;
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            totalRequiredLocal = getArguments().getDouble(ARG_TOTAL_REQUIRED, totalRequiredLocal);
        }
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = DialogPaymentBottomSheetBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        salesViewModel = new ViewModelProvider(requireActivity()).get(SalesViewModel.class);

        binding.tvTotalRequired.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(totalRequiredLocal));
        binding.etExchangeRate.setText("1.0");

        salesViewModel.getBoxes().observe(getViewLifecycleOwner(), this::setBoxes);
        salesViewModel.getCurrencies().observe(getViewLifecycleOwner(), this::setCurrencies);

        TextWatcher calculator = new TextWatcher() {
            @Override public void afterTextChanged(Editable s) { calculateLocalEquivalent(); }
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        };
        binding.etForeignAmount.addTextChangedListener(calculator);
        binding.etExchangeRate.addTextChangedListener(calculator);

        binding.btnConfirmPayment.setOnClickListener(v -> {
            if (!validate()) return;
            int boxPos = binding.spBox.getSelectedItemPosition();
            int curPos = binding.spCurrency.getSelectedItemPosition();
            if (boxPos < 0 || boxPos >= boxes.size()) {
                Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
                return;
            }
            String boxId = boxes.get(boxPos).id;
            double foreign = parseDoubleSafe(binding.etForeignAmount.getText() != null ? binding.etForeignAmount.getText().toString() : "", 0.0);
            double rate = parseDoubleSafe(binding.etExchangeRate.getText() != null ? binding.etExchangeRate.getText().toString() : "1.0", 1.0);
            if (rate <= 0.0) rate = 1.0;
            String symbol = (curPos >= 0 && curPos < currencies.size()) ? currencies.get(curPos).symbol : "";
            String note = binding.etNote.getText() != null ? binding.etNote.getText().toString().trim() : "";

            if (listener != null) {
                listener.onPaymentConfirmed(boxId, foreign, rate, symbol, note);
            } else if (salesViewModel != null) {
                salesViewModel.confirmPosting(boxId, foreign, rate, symbol, note);
            }
            dismissAllowingStateLoss();
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private void calculateLocalEquivalent() {
        if (binding == null) return;
        double foreign = parseDoubleSafe(binding.etForeignAmount.getText() != null ? binding.etForeignAmount.getText().toString() : "", 0.0);
        double rate = parseDoubleSafe(binding.etExchangeRate.getText() != null ? binding.etExchangeRate.getText().toString() : "1.0", 1.0);
        double local = foreign * (rate > 0 ? rate : 1.0);
        binding.tvLocalEquivalent.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(local));

        if (local > totalRequiredLocal) binding.tvLocalEquivalent.setTextColor(0xFFE91E63);
        else binding.tvLocalEquivalent.setTextColor(0xFF4CAF50);
    }

    public void setBoxes(List<Box> boxesList) {
        this.boxes = boxesList != null ? boxesList : new ArrayList<>();
        Context ctx = getContext();
        if (binding == null || ctx == null || !isAdded()) return;
        List<String> names = new ArrayList<>();
        for (Box b : boxes) names.add(b.name);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spBox.setAdapter(adapter);
    }

    public void setCurrencies(List<Currency> currencyList) {
        this.currencies = currencyList != null ? currencyList : new ArrayList<>();
        Context ctx = getContext();
        if (binding == null || ctx == null || !isAdded()) return;
        List<String> names = new ArrayList<>();
        for (Currency c : currencies) names.add(c.name + " (" + c.symbol + ")");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spCurrency.setAdapter(adapter);

        binding.spCurrency.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (binding != null && pos >= 0 && pos < currencies.size()) {
                    binding.etExchangeRate.setText(String.valueOf(currencies.get(pos).exchangeRate));
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private boolean validate() {
        if (binding == null) return false;
        String amountStr = binding.etForeignAmount.getText() != null ? binding.etForeignAmount.getText().toString().trim() : "";
        double amount = parseDoubleSafe(amountStr, 0.0);
        if (amountStr.isEmpty() || amount <= 0.0) {
            binding.etForeignAmount.setError(getString(R.string.err_invalid_amount));
            return false;
        }
        if (boxes.isEmpty()) {
            Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    private double parseDoubleSafe(String raw, double defVal) {
        if (raw == null || raw.trim().isEmpty()) return defVal;
        try {
            return com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(raw.trim(), 0.0);
        } catch (NumberFormatException e) {
            return defVal;
        }
    }
}
