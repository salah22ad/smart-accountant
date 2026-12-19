#!/usr/bin/env python3
"""
apply_fixes_part5.py
Applies verified audit fixes (Item 5: QuickVoucherBottomSheet, QuickExpenseBottomSheet,
VoucherActivity, strings/colors, and verified Part 3 bug fixes) safely & idempotently.

Usage (Termux / Linux / macOS / Windows):
    python3 apply_fixes_part5.py --dry-run
    python3 apply_fixes_part5.py
    python3 apply_fixes_part5.py --fix-appdb-isgroup
"""

import argparse
import datetime
import re
import shutil
import sys
from pathlib import Path

QUICK_VOUCHER_CONTENT = 'package com.hpp.accountantpro.ui.vouchers;\n\nimport android.app.Activity;\nimport android.content.res.ColorStateList;\nimport android.os.Bundle;\nimport android.text.Editable;\nimport android.text.TextWatcher;\nimport android.view.View;\nimport android.widget.ArrayAdapter;\nimport android.widget.AutoCompleteTextView;\nimport android.widget.ImageButton;\nimport android.widget.ImageView;\nimport android.widget.TextView;\nimport android.widget.Toast;\n\nimport androidx.annotation.NonNull;\nimport androidx.annotation.Nullable;\nimport androidx.core.content.ContextCompat;\nimport androidx.lifecycle.ViewModelProvider;\n\nimport com.google.android.material.button.MaterialButton;\nimport com.google.android.material.button.MaterialButtonToggleGroup;\nimport com.google.android.material.card.MaterialCardView;\nimport com.google.android.material.textfield.TextInputEditText;\nimport com.google.android.material.textfield.TextInputLayout;\nimport com.hpp.accountantpro.R;\nimport com.hpp.accountantpro.data.AppRepository;\nimport com.hpp.accountantpro.data.entities.Account;\nimport com.hpp.accountantpro.data.entities.Box;\nimport com.hpp.accountantpro.data.entities.Currency;\nimport com.hpp.accountantpro.data.entities.Partner;\nimport com.hpp.accountantpro.data.entities.User;\nimport com.hpp.accountantpro.data.entities.Voucher;\nimport com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;\nimport com.hpp.accountantpro.utils.NumericInputHelper;\nimport com.hpp.accountantpro.utils.PrefsManager;\nimport com.hpp.accountantpro.utils.SapAccountGuard;\nimport com.hpp.accountantpro.utils.SessionManager;\nimport com.hpp.accountantpro.utils.UIHelper;\n\nimport java.util.ArrayList;\nimport java.util.HashMap;\nimport java.util.List;\nimport java.util.Locale;\nimport java.util.Map;\n\n/**\n * شيت سند القبض / الصرف السريع (Sheet-First — Android 17 Material 3 Expressive).\n * يرحّل قيداً مزدوجاً متوازناً عبر AccountingEngine مع دعم تعدد العملات وحساب المعادل بالعملة الأساسية لحظياً.\n */\npublic class QuickVoucherBottomSheet extends ExpressiveBottomSheetDialogFragment {\n\n    private static final String ARG_INITIAL_TYPE = "arg_initial_type";\n    private static final String ARG_PARTNER_ID = "arg_partner_id";\n    private static final String ARG_AMOUNT = "arg_amount";\n\n    public interface OnVoucherPostedListener {\n        void onVoucherPosted();\n    }\n\n    private OnVoucherPostedListener postedListener;\n    private AppRepository repository;\n    private PrefsManager prefs;\n    private User currentUser;\n\n    private String voucherType = "RECEIPT";\n    private boolean isPartnerMode = true;\n    private String selectedBoxId = null;\n    private String selectedPartnerId = null;\n    private String preselectedPartnerId = null;\n    private double prefillAmount = 0.0;\n    private String selectedAccountId = null;\n    private Currency selectedCurrency = null;\n\n    private List<Box> boxesCache = new ArrayList<>();\n    private List<Partner> partnersCache = new ArrayList<>();\n    private List<Account> accountsCache = new ArrayList<>();\n    private List<Currency> currenciesCache = new ArrayList<>();\n    private final Map<String, Currency> currencyMap = new HashMap<>();\n    private boolean boxCurrencyInitialized = false;\n    private boolean suppressBeneficiaryReset = false;\n    private boolean preselectionApplied = false;\n\n    private MaterialCardView cardVoucherIcon, cardTypeReceipt, cardTypePayment;\n    private ImageView ivVoucherHeaderIcon, ivTypeReceipt, ivTypePayment;\n    private TextView tvTypeReceipt, tvTypePayment, tvLocalEquivalent, tvBoxBalanceHint;\n    private TextInputLayout tilBeneficiary, tilAmount;\n    private AutoCompleteTextView actBeneficiary, actBox, actCurrency;\n    private TextInputEditText etAmount, etExchangeRate, etDescription;\n    private MaterialButton btnPostVoucher;\n\n    public static QuickVoucherBottomSheet newInstance(@Nullable String initialType) {\n        return newInstanceForPartner(initialType, null, 0.0);\n    }\n\n    public static QuickVoucherBottomSheet newInstanceForPartner(@Nullable String initialType,\n                                                                @Nullable String partnerId,\n                                                                double suggestedAmount) {\n        QuickVoucherBottomSheet sheet = new QuickVoucherBottomSheet();\n        Bundle args = new Bundle();\n        if (initialType != null) args.putString(ARG_INITIAL_TYPE, initialType);\n        if (partnerId != null && !partnerId.isEmpty()) args.putString(ARG_PARTNER_ID, partnerId);\n        if (suggestedAmount > 0.0) args.putDouble(ARG_AMOUNT, suggestedAmount);\n        sheet.setArguments(args);\n        return sheet;\n    }\n\n    public void setOnVoucherPostedListener(@Nullable OnVoucherPostedListener listener) {\n        this.postedListener = listener;\n    }\n\n    @Override\n    protected int getContentLayoutRes() {\n        return R.layout.sheet_quick_voucher;\n    }\n\n    @Override\n    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {\n        repository = new AppRepository(requireActivity().getApplication());\n        prefs = PrefsManager.getInstance(requireContext());\n        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();\n\n        if (getArguments() != null) {\n            if ("PAYMENT".equals(getArguments().getString(ARG_INITIAL_TYPE))) {\n                voucherType = "PAYMENT";\n            }\n            preselectedPartnerId = getArguments().getString(ARG_PARTNER_ID, null);\n            prefillAmount = getArguments().getDouble(ARG_AMOUNT, 0.0);\n        }\n        // احترام صلاحيات الموظف عند تحديد النوع الافتراضي\n        if (currentUser != null && !currentUser.isSuperAdmin) {\n            if (!currentUser.canCreateReceipt && !currentUser.canCreatePayment) {\n                Toast.makeText(requireContext(), R.string.err_no_voucher_permission, Toast.LENGTH_LONG).show();\n                dismissAllowingStateLoss();\n                return;\n            }\n            if ("RECEIPT".equals(voucherType) && !currentUser.canCreateReceipt && currentUser.canCreatePayment) {\n                voucherType = "PAYMENT";\n            } else if ("PAYMENT".equals(voucherType) && !currentUser.canCreatePayment && currentUser.canCreateReceipt) {\n                voucherType = "RECEIPT";\n            }\n        }\n\n        cardVoucherIcon = view.findViewById(R.id.cardVoucherIcon);\n        ivVoucherHeaderIcon = view.findViewById(R.id.ivVoucherHeaderIcon);\n        cardTypeReceipt = view.findViewById(R.id.cardTypeReceipt);\n        cardTypePayment = view.findViewById(R.id.cardTypePayment);\n        ivTypeReceipt = view.findViewById(R.id.ivTypeReceipt);\n        ivTypePayment = view.findViewById(R.id.ivTypePayment);\n        tvTypeReceipt = view.findViewById(R.id.tvTypeReceipt);\n        tvTypePayment = view.findViewById(R.id.tvTypePayment);\n        tvLocalEquivalent = view.findViewById(R.id.tvLocalEquivalent);\n        tvBoxBalanceHint = view.findViewById(R.id.tvBoxBalanceHint);\n        tilBeneficiary = view.findViewById(R.id.tilBeneficiary);\n        tilAmount = view.findViewById(R.id.tilAmount);\n        actBeneficiary = view.findViewById(R.id.actBeneficiary);\n        actBox = view.findViewById(R.id.actBox);\n        actCurrency = view.findViewById(R.id.actCurrency);\n        etAmount = view.findViewById(R.id.etAmount);\n        etExchangeRate = view.findViewById(R.id.etExchangeRate);\n        etDescription = view.findViewById(R.id.etDescription);\n        btnPostVoucher = view.findViewById(R.id.btnPostVoucher);\n        ImageButton btnClose = view.findViewById(R.id.btnCloseSheet);\n        MaterialButtonToggleGroup toggleBeneficiary = view.findViewById(R.id.toggleBeneficiaryMode);\n\n        btnClose.setOnClickListener(v -> dismiss());\n\n        cardTypeReceipt.setOnClickListener(v -> {\n            if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canCreateReceipt) {\n                Toast.makeText(requireContext(), R.string.err_no_receipt_permission, Toast.LENGTH_SHORT).show();\n                return;\n            }\n            voucherType = "RECEIPT";\n            applyTypeStyling();\n        });\n\n        cardTypePayment.setOnClickListener(v -> {\n            if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canCreatePayment) {\n                Toast.makeText(requireContext(), R.string.err_no_payment_permission, Toast.LENGTH_SHORT).show();\n                return;\n            }\n            voucherType = "PAYMENT";\n            applyTypeStyling();\n        });\n\n        applyTypeStyling();\n\n        toggleBeneficiary.addOnButtonCheckedListener((group, checkedId, isChecked) -> {\n            if (!isChecked) return;\n            selectedPartnerId = null;\n            selectedAccountId = null;\n            setBeneficiaryTextSafely("");\n            if (checkedId == R.id.btnModePartner) {\n                isPartnerMode = true;\n                tilBeneficiary.setHint(getString(R.string.select_customer_supplier));\n                bindPartnersDropdown();\n            } else {\n                isPartnerMode = false;\n                tilBeneficiary.setHint(getString(R.string.select_account));\n                bindAccountsDropdown();\n            }\n        });\n\n        actBeneficiary.addTextChangedListener(new TextWatcher() {\n            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}\n            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}\n            @Override public void afterTextChanged(Editable s) {\n                if (suppressBeneficiaryReset) return;\n                selectedPartnerId = null;\n                selectedAccountId = null;\n            }\n        });\n\n        TextWatcher calcWatcher = new TextWatcher() {\n            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}\n            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}\n            @Override public void afterTextChanged(Editable s) { updateLocalEquivalentPreview(); }\n        };\n        etAmount.addTextChangedListener(calcWatcher);\n        etExchangeRate.addTextChangedListener(calcWatcher);\n\n        observeData();\n\n        btnPostVoucher.setOnClickListener(v -> submitVoucher());\n    }\n\n    private void applyTypeStyling() {\n        boolean isReceipt = "RECEIPT".equals(voucherType);\n        int emerald = ContextCompat.getColor(requireContext(), R.color.primary_color);\n        int coral = ContextCompat.getColor(requireContext(), R.color.error_color);\n        int muted = ContextCompat.getColor(requireContext(), R.color.secondary_text_color);\n        int emeraldBg = ContextCompat.getColor(requireContext(), R.color.pastel_emerald_bg);\n        int roseBg = ContextCompat.getColor(requireContext(), R.color.pastel_rose_bg);\n        int neutralBg = ContextCompat.getColor(requireContext(), R.color.colorSurfaceVariant);\n        int strokeMuted = ContextCompat.getColor(requireContext(), R.color.card_stroke_color);\n\n        cardTypeReceipt.setCardBackgroundColor(isReceipt ? emeraldBg : neutralBg);\n        cardTypeReceipt.setStrokeColor(isReceipt ? emerald : strokeMuted);\n        cardTypeReceipt.setStrokeWidth(isReceipt ? dp(1.5f) : dp(1f));\n        ivTypeReceipt.setColorFilter(isReceipt ? emerald : muted);\n        tvTypeReceipt.setTextColor(isReceipt ? emerald : muted);\n\n        cardTypePayment.setCardBackgroundColor(!isReceipt ? roseBg : neutralBg);\n        cardTypePayment.setStrokeColor(!isReceipt ? coral : strokeMuted);\n        cardTypePayment.setStrokeWidth(!isReceipt ? dp(1.5f) : dp(1f));\n        ivTypePayment.setColorFilter(!isReceipt ? coral : muted);\n        tvTypePayment.setTextColor(!isReceipt ? coral : muted);\n\n        cardVoucherIcon.setCardBackgroundColor(isReceipt ? emeraldBg : roseBg);\n        ivVoucherHeaderIcon.setColorFilter(isReceipt ? emerald : coral);\n\n        btnPostVoucher.setBackgroundTintList(ColorStateList.valueOf(isReceipt ? emerald : coral));\n        btnPostVoucher.setText(isReceipt ? R.string.voucher_btn_post_receipt : R.string.voucher_btn_post_payment);\n\n        Box activeBox = findBoxById(selectedBoxId);\n        if (activeBox != null) updateBoxBalanceHint(activeBox);\n    }\n\n    private void observeData() {\n        VoucherViewModel vm = new ViewModelProvider(this).get(VoucherViewModel.class);\n\n        actBox.setOnItemClickListener((parent, v, pos, id) -> {\n            if (pos >= 0 && pos < boxesCache.size()) {\n                Box b = boxesCache.get(pos);\n                selectedBoxId = b.id;\n                updateBoxBalanceHint(b);\n                applyBoxCurrencyToSelection(b);\n                boxCurrencyInitialized = true;\n                if (!isPartnerMode) {\n                    if (selectedAccountId != null && selectedAccountId.equals(b.accountId)) {\n                        selectedAccountId = null;\n                        setBeneficiaryTextSafely("");\n                    }\n                    bindAccountsDropdown();\n                }\n                updateLocalEquivalentPreview();\n            }\n        });\n\n        actCurrency.setOnItemClickListener((parent, v, pos, id) -> {\n            if (pos >= 0 && pos < currenciesCache.size()) {\n                selectedCurrency = currenciesCache.get(pos);\n                double rate = selectedCurrency.isBaseCurrency ? 1.0 : selectedCurrency.exchangeRate;\n                etExchangeRate.setText(formatRate(rate));\n                etExchangeRate.setEnabled(!selectedCurrency.isBaseCurrency);\n                updateLocalEquivalentPreview();\n            }\n        });\n\n        vm.getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {\n            boxesCache = boxes != null ? boxes : new ArrayList<>();\n            List<String> names = new ArrayList<>();\n            for (Box b : boxesCache) names.add(b.name);\n            actBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));\n\n            Box activeSelected = findBoxById(selectedBoxId);\n            if (selectedBoxId != null && activeSelected == null) {\n                selectedBoxId = null;\n                actBox.setText("", false);\n            }\n\n            if (!boxesCache.isEmpty() && selectedBoxId == null) {\n                Box preferred = resolvePreferredBox(boxesCache);\n                selectedBoxId = preferred.id;\n                actBox.setText(preferred.name, false);\n                updateBoxBalanceHint(preferred);\n                if (applyBoxCurrencyToSelection(preferred)) {\n                    boxCurrencyInitialized = true;\n                }\n            } else if (activeSelected != null) {\n                actBox.setText(activeSelected.name, false);\n                updateBoxBalanceHint(activeSelected);\n            }\n            updateLocalEquivalentPreview();\n        });\n\n        vm.getAllPartners().observe(getViewLifecycleOwner(), partners -> {\n            partnersCache = partners != null ? partners : new ArrayList<>();\n            if (isPartnerMode) bindPartnersDropdown();\n        });\n\n        vm.getAllAccounts().observe(getViewLifecycleOwner(), accounts -> {\n            accountsCache = accounts != null ? accounts : new ArrayList<>();\n            if (!isPartnerMode) bindAccountsDropdown();\n        });\n\n        repository.getAllCurrencies().observe(getViewLifecycleOwner(), currencies -> {\n            currenciesCache = currencies != null ? currencies : new ArrayList<>();\n            currencyMap.clear();\n            for (Currency c : currenciesCache) {\n                if (c != null && c.id != null) currencyMap.put(c.id, c);\n            }\n            List<String> labels = new ArrayList<>();\n            int baseIdx = 0;\n            for (int i = 0; i < currenciesCache.size(); i++) {\n                Currency c = currenciesCache.get(i);\n                String sym = (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");\n                labels.add(c.name + " (" + sym + ")");\n                if (c.isBaseCurrency) baseIdx = i;\n            }\n            actCurrency.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels));\n\n            if (!currenciesCache.isEmpty() && selectedCurrency == null) {\n                selectedCurrency = currenciesCache.get(baseIdx);\n                actCurrency.setText(labels.get(baseIdx), false);\n                double rate = selectedCurrency.isBaseCurrency ? 1.0 : selectedCurrency.exchangeRate;\n                etExchangeRate.setText(formatRate(rate));\n                etExchangeRate.setEnabled(!selectedCurrency.isBaseCurrency);\n            }\n\n            Box selBox = findBoxById(selectedBoxId);\n            if (selBox != null) {\n                if (!boxCurrencyInitialized && applyBoxCurrencyToSelection(selBox)) {\n                    boxCurrencyInitialized = true;\n                }\n                updateBoxBalanceHint(selBox);\n            }\n            updateLocalEquivalentPreview();\n        });\n    }\n\n    @Nullable\n    private Box findBoxById(@Nullable String id) {\n        if (id == null) return null;\n        for (Box b : boxesCache) {\n            if (b != null && id.equals(b.id)) return b;\n        }\n        return null;\n    }\n\n    private void setBeneficiaryTextSafely(String text) {\n        suppressBeneficiaryReset = true;\n        actBeneficiary.setText(text, false);\n        suppressBeneficiaryReset = false;\n    }\n\n    /** الصندوق الافتراضي الموحد: صندوق المستخدم ← تفضيلات الجهاز ← أول صندوق نشط */\n    private Box resolvePreferredBox(List<Box> list) {\n        if (currentUser != null && currentUser.defaultBoxId != null && !currentUser.defaultBoxId.trim().isEmpty()) {\n            for (Box b : list) {\n                if (currentUser.defaultBoxId.equals(b.id)) return b;\n            }\n        }\n        String prefBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");\n        if (prefBoxId != null && !prefBoxId.trim().isEmpty()) {\n            for (Box b : list) {\n                if (prefBoxId.equals(b.id)) return b;\n            }\n        }\n        return list.get(0);\n    }\n\n    private void updateBoxBalanceHint(Box box) {\n        if (box == null || tvBoxBalanceHint == null || !isAdded()) return;\n        String sym = boxCurrencySymbol(box);\n        String formatted = UIHelper.formatCurrency(box.balance) + (sym.isEmpty() ? "" : " " + sym);\n\n        if ("PAYMENT".equals(voucherType)) {\n            double amount = parseDoubleSafe(etAmount != null && etAmount.getText() != null ? etAmount.getText().toString() : "");\n            if (amount > 0) {\n                double boxDebit = computeAmountInBoxCurrency(amount, box);\n                if (boxDebit > box.balance) {\n                    tvBoxBalanceHint.setText(getString(R.string.warn_exceeds_box_balance, formatted));\n                    tvBoxBalanceHint.setTextColor(ContextCompat.getColor(requireContext(), R.color.error_color));\n                    return;\n                }\n            }\n        }\n        tvBoxBalanceHint.setText(getString(R.string.box_balance_fmt, formatted));\n        tvBoxBalanceHint.setTextColor(ContextCompat.getColor(requireContext(), R.color.secondary_text_color));\n    }\n\n    private double computeAmountInBoxCurrency(double enteredAmount, @NonNull Box box) {\n        if (selectedCurrency != null && selectedCurrency.id != null\n                && box.currencyId != null && selectedCurrency.id.equals(box.currencyId)) {\n            return enteredAmount;\n        }\n        double rate = (selectedCurrency != null && selectedCurrency.isBaseCurrency)\n                ? 1.0\n                : parseDoubleSafe(etExchangeRate != null && etExchangeRate.getText() != null ? etExchangeRate.getText().toString() : "1");\n        if (rate <= 0) rate = 1.0;\n        double local = Math.round(enteredAmount * rate * 100.0) / 100.0;\n\n        Currency boxCur = (box.currencyId != null) ? currencyMap.get(box.currencyId) : null;\n        double boxRate = (boxCur != null && !boxCur.isBaseCurrency && boxCur.exchangeRate > 0.0) ? boxCur.exchangeRate : 1.0;\n        return Math.round((local / boxRate) * 100.0) / 100.0;\n    }\n\n    private String boxCurrencySymbol(Box box) {\n        Currency c = (box != null && box.currencyId != null) ? currencyMap.get(box.currencyId) : null;\n        if (c != null) {\n            return (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");\n        }\n        return prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");\n    }\n\n    /** ضبط عملة السند تلقائياً على عملة الصندوق المختار (G1-08 / G1-11) */\n    private boolean applyBoxCurrencyToSelection(Box box) {\n        if (box == null || box.currencyId == null || currenciesCache.isEmpty()) return false;\n        for (int i = 0; i < currenciesCache.size(); i++) {\n            Currency c = currenciesCache.get(i);\n            if (box.currencyId.equals(c.id)) {\n                selectedCurrency = c;\n                String sym = (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");\n                actCurrency.setText(c.name + " (" + sym + ")", false);\n                double effRate = c.isBaseCurrency ? 1.0 : c.exchangeRate;\n                etExchangeRate.setText(formatRate(effRate));\n                etExchangeRate.setEnabled(!c.isBaseCurrency);\n                updateLocalEquivalentPreview();\n                return true;\n            }\n        }\n        return false;\n    }\n\n    private void bindPartnersDropdown() {\n        ArrayAdapter<Partner> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, partnersCache);\n        actBeneficiary.setAdapter(adapter);\n        actBeneficiary.setOnItemClickListener((parent, view, position, id) -> {\n            Partner p = adapter.getItem(position);\n            if (p != null) {\n                selectedPartnerId = p.id;\n                selectedAccountId = null;\n            }\n        });\n        if (!preselectionApplied && preselectedPartnerId != null && selectedPartnerId == null) {\n            for (Partner p : partnersCache) {\n                if (preselectedPartnerId.equals(p.id)) {\n                    preselectionApplied = true;\n                    selectedPartnerId = p.id;\n                    selectedAccountId = null;\n                    setBeneficiaryTextSafely(p.toString());\n                    if (prefillAmount > 0.0 && etAmount != null && (etAmount.getText() == null || etAmount.getText().toString().trim().isEmpty())) {\n                        etAmount.setText(String.format(Locale.US, "%.2f", prefillAmount));\n                    }\n                    break;\n                }\n            }\n        }\n    }\n\n    private String getSelectedBoxAccountId() {\n        Box b = findBoxById(selectedBoxId);\n        return b != null ? b.accountId : null;\n    }\n\n    private void bindAccountsDropdown() {\n        List<Account> filteredAccounts = SapAccountGuard\n                .filterVoucherGeneralAccounts(accountsCache, getSelectedBoxAccountId());\n        ArrayAdapter<Account> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, filteredAccounts);\n        actBeneficiary.setAdapter(adapter);\n        actBeneficiary.setOnItemClickListener((parent, view, position, id) -> {\n            Account a = adapter.getItem(position);\n            if (a != null) {\n                selectedAccountId = a.id;\n                selectedPartnerId = null;\n            }\n        });\n    }\n\n    private void updateLocalEquivalentPreview() {\n        double foreign = parseDoubleSafe(etAmount != null && etAmount.getText() != null ? etAmount.getText().toString() : "");\n        double rate = (selectedCurrency != null && selectedCurrency.isBaseCurrency)\n                ? 1.0\n                : parseDoubleSafe(etExchangeRate != null && etExchangeRate.getText() != null ? etExchangeRate.getText().toString() : "1");\n        if (rate <= 0) rate = 1.0;\n\n        Box selBox = findBoxById(selectedBoxId);\n        Currency boxCur = (selBox != null && selBox.currencyId != null) ? currencyMap.get(selBox.currencyId) : null;\n        double boxRate = (boxCur != null) ? ((!boxCur.isBaseCurrency && boxCur.exchangeRate > 0.0) ? boxCur.exchangeRate : 1.0) : 0.0;\n        boolean isForeignVoucher = (selectedCurrency != null && !selectedCurrency.isBaseCurrency);\n        boolean isDiffFromBox = (boxCur != null && selectedCurrency != null && boxCur.id != null\n                && !boxCur.id.equals(selectedCurrency.id) && boxRate > 0.0);\n\n        if (foreign > 0 && (isForeignVoucher || isDiffFromBox)) {\n            double local = Math.round(foreign * rate * 100.0) / 100.0;\n            StringBuilder text = new StringBuilder();\n            if (isForeignVoucher) {\n                text.append(getString(R.string.voucher_local_equivalent_fmt, UIHelper.formatCurrency(local, prefs)));\n            }\n            // G1-08: عرض المعادل الذي يؤثر على الصندوق فعلياً عند اختلاف العملتين (حتى لو كان السند بالعملة الأساسية)\n            if (isDiffFromBox) {\n                double boxAmt = Math.round((local / boxRate) * 100.0) / 100.0;\n                String boxSym = (boxCur.symbol != null && !boxCur.symbol.isEmpty()) ? boxCur.symbol : (boxCur.code != null ? boxCur.code : "");\n                if (text.length() > 0) text.append("\\n");\n                text.append(getString(R.string.voucher_box_equivalent_fmt, UIHelper.formatCurrency(boxAmt), boxSym));\n            }\n            tvLocalEquivalent.setVisibility(View.VISIBLE);\n            tvLocalEquivalent.setText(text.toString());\n        } else {\n            tvLocalEquivalent.setVisibility(View.GONE);\n        }\n\n        if (selBox != null) updateBoxBalanceHint(selBox);\n    }\n\n    private void submitVoucher() {\n        if (currentUser != null && !currentUser.isSuperAdmin) {\n            if ("RECEIPT".equals(voucherType) && !currentUser.canCreateReceipt) {\n                Toast.makeText(requireContext(), R.string.err_no_receipt_permission, Toast.LENGTH_SHORT).show();\n                return;\n            }\n            if ("PAYMENT".equals(voucherType) && !currentUser.canCreatePayment) {\n                Toast.makeText(requireContext(), R.string.err_no_payment_permission, Toast.LENGTH_SHORT).show();\n                return;\n            }\n        }\n\n        double foreignAmount = parseDoubleSafe(etAmount.getText() != null ? etAmount.getText().toString() : "");\n        if (foreignAmount <= 0) {\n            tilAmount.setError(getString(R.string.err_invalid_amount));\n            return;\n        }\n        tilAmount.setError(null);\n\n        if (selectedBoxId == null) {\n            Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();\n            return;\n        }\n\n        // محاولة مطابقة النص المكتوب يدوياً إذا لم ينقر المستخدم على العنصر من القائمة\n        resolveTypedBeneficiaryIfNeeded();\n\n        if ((selectedPartnerId == null || selectedPartnerId.trim().isEmpty())\n                && (selectedAccountId == null || selectedAccountId.trim().isEmpty())) {\n            Toast.makeText(requireContext(), R.string.err_invalid_voucher_counterpart, Toast.LENGTH_SHORT).show();\n            return;\n        }\n\n        boolean isBase = (selectedCurrency == null || selectedCurrency.isBaseCurrency);\n        double rate;\n        if (isBase) {\n            rate = 1.0;\n        } else {\n            rate = parseDoubleSafe(etExchangeRate.getText() != null ? etExchangeRate.getText().toString() : "0");\n            if (rate <= 0) {\n                Toast.makeText(requireContext(), R.string.err_invalid_exchange_rate, Toast.LENGTH_SHORT).show();\n                return;\n            }\n        }\n        double localAmount = Math.round(foreignAmount * rate * 100.0) / 100.0;\n\n        String resolvedSymbol;\n        if (selectedCurrency != null && selectedCurrency.symbol != null && !selectedCurrency.symbol.isEmpty()) {\n            resolvedSymbol = selectedCurrency.symbol;\n        } else if (selectedCurrency != null && selectedCurrency.code != null && !selectedCurrency.code.isEmpty()) {\n            resolvedSymbol = selectedCurrency.code;\n        } else {\n            resolvedSymbol = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");\n        }\n\n        Voucher v = new Voucher();\n        v.type = voucherType;\n        v.amount = localAmount;\n        v.currencyAmount = foreignAmount;\n        v.exchangeRate = rate;\n        v.currencySymbol = resolvedSymbol;\n        v.boxId = selectedBoxId;\n        v.partnerId = selectedPartnerId;\n        v.accountId = selectedAccountId;\n        v.userId = currentUser != null ? currentUser.id : null;\n        v.description = etDescription.getText() != null ? etDescription.getText().toString().trim() : "";\n        v.voucherNumber = null;\n\n        btnPostVoucher.setEnabled(false);\n        final Activity host = getActivity();\n        repository.createVoucher(\n                v,\n                () -> {\n                    if (host == null || host.isFinishing() || host.isDestroyed()) return;\n                    host.runOnUiThread(() -> {\n                        if (!isAdded() || getContext() == null) return;\n                        Toast.makeText(getContext(), R.string.msg_voucher_posted_live, Toast.LENGTH_SHORT).show();\n                        if (postedListener != null) postedListener.onVoucherPosted();\n                        dismissAllowingStateLoss();\n                    });\n                },\n                err -> {\n                    if (host == null || host.isFinishing() || host.isDestroyed()) return;\n                    host.runOnUiThread(() -> {\n                        if (!isAdded() || getContext() == null) return;\n                        btnPostVoucher.setEnabled(true);\n                        Toast.makeText(getContext(), getString(R.string.err_generic, err), Toast.LENGTH_LONG).show();\n                    });\n                }\n        );\n    }\n\n    private void resolveTypedBeneficiaryIfNeeded() {\n        if (selectedPartnerId != null || selectedAccountId != null) return;\n        String typed = actBeneficiary.getText() != null ? actBeneficiary.getText().toString().trim() : "";\n        if (typed.isEmpty()) return;\n        if (isPartnerMode) {\n            for (Partner p : partnersCache) {\n                if (typed.equalsIgnoreCase(p.name) || typed.equalsIgnoreCase(p.toString())) {\n                    selectedPartnerId = p.id;\n                    return;\n                }\n            }\n        } else {\n            List<Account> eligible = SapAccountGuard\n                    .filterVoucherGeneralAccounts(accountsCache, getSelectedBoxAccountId());\n            for (Account a : eligible) {\n                if (typed.equalsIgnoreCase(a.name) || typed.equalsIgnoreCase(a.toString())) {\n                    selectedAccountId = a.id;\n                    return;\n                }\n            }\n        }\n    }\n\n    private double parseDoubleSafe(String raw) {\n        if (raw == null || raw.trim().isEmpty()) return 0.0;\n        try {\n            return NumericInputHelper.parseDouble(raw.trim(), 0.0);\n        } catch (NumberFormatException e) {\n            return 0.0;\n        }\n    }\n\n    private String formatRate(double rate) {\n        if (rate <= 0) return "1";\n        if (rate == Math.floor(rate)) return String.format(Locale.US, "%.0f", rate);\n        return String.format(Locale.US, "%.4f", rate);\n    }\n\n    private int dp(float val) {\n        return Math.round(val * getResources().getDisplayMetrics().density);\n    }\n}\n'
VOUCHER_ACTIVITY_CONTENT = 'package com.hpp.accountantpro.ui.vouchers;\n\nimport android.os.Bundle;\nimport android.text.Editable;\nimport android.text.TextWatcher;\nimport android.widget.ArrayAdapter;\nimport android.widget.Toast;\n\nimport androidx.lifecycle.ViewModelProvider;\n\nimport com.google.android.material.tabs.TabLayout;\nimport com.hpp.accountantpro.R;\nimport com.hpp.accountantpro.data.entities.Account;\nimport com.hpp.accountantpro.data.entities.Box;\nimport com.hpp.accountantpro.data.entities.Partner;\nimport com.hpp.accountantpro.data.entities.User;\nimport com.hpp.accountantpro.databinding.ActivityVoucherBinding;\nimport com.hpp.accountantpro.ui.base.BasicActivity;\nimport com.hpp.accountantpro.utils.NumericInputHelper;\nimport com.hpp.accountantpro.utils.PrefsManager;\nimport com.hpp.accountantpro.utils.SapAccountGuard;\nimport com.hpp.accountantpro.utils.SessionManager;\n\nimport java.util.ArrayList;\nimport java.util.List;\n\npublic class VoucherActivity extends BasicActivity {\n\n    private ActivityVoucherBinding binding;\n    private VoucherViewModel viewModel;\n    private PrefsManager prefs;\n    private User currentUser;\n\n    private String currentVoucherType = "RECEIPT";\n    private String selectedBoxId = null;\n    private String selectedPartnerId = null;\n    private String selectedAccountId = null;\n    private boolean isPartnerMode = true;\n    private boolean suppressBeneficiaryReset = false;\n\n    private List<Box> boxesCache = new ArrayList<>();\n    private List<Partner> partnersCache = new ArrayList<>();\n    private List<Account> accountsCache = new ArrayList<>();\n\n    @Override\n    protected void onCreate(Bundle savedInstanceState) {\n        super.onCreate(savedInstanceState);\n        binding = ActivityVoucherBinding.inflate(getLayoutInflater());\n        setContentView(binding.getRoot());\n\n        prefs = PrefsManager.getInstance(this);\n        currentUser = SessionManager.getInstance(this).getCurrentUser();\n        if (currentUser != null && !currentUser.isSuperAdmin\n                && !currentUser.canCreateReceipt && !currentUser.canCreatePayment) {\n            Toast.makeText(this, R.string.err_no_voucher_permission, Toast.LENGTH_LONG).show();\n            finish();\n            return;\n        }\n\n        viewModel = new ViewModelProvider(this).get(VoucherViewModel.class);\n\n        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,\n                getString(R.string.vouchers), R.drawable.ic_back_arrow, null);\n        binding.btnCancel.setOnClickListener(v -> finish());\n\n        binding.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {\n            @Override\n            public void onTabSelected(TabLayout.Tab tab) {\n                if (tab.getPosition() == 0) {\n                    if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canCreateReceipt) {\n                        Toast.makeText(VoucherActivity.this, R.string.err_no_receipt_permission, Toast.LENGTH_SHORT).show();\n                        TabLayout.Tab payTab = binding.tabLayout.getTabAt(1);\n                        if (payTab != null) payTab.select();\n                        return;\n                    }\n                    currentVoucherType = "RECEIPT";\n                    viewModel.setVoucherType("RECEIPT");\n                    binding.btnSave.setBackgroundColor(getColor(R.color.green_accounting));\n                    binding.btnSave.setText(getString(R.string.btn_save_receipt_voucher));\n                } else {\n                    if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canCreatePayment) {\n                        Toast.makeText(VoucherActivity.this, R.string.err_no_payment_permission, Toast.LENGTH_SHORT).show();\n                        TabLayout.Tab recTab = binding.tabLayout.getTabAt(0);\n                        if (recTab != null) recTab.select();\n                        return;\n                    }\n                    currentVoucherType = "PAYMENT";\n                    viewModel.setVoucherType("PAYMENT");\n                    binding.btnSave.setBackgroundColor(getColor(R.color.red_accounting));\n                    binding.btnSave.setText(getString(R.string.btn_save_payment_voucher));\n                }\n            }\n            @Override public void onTabUnselected(TabLayout.Tab tab) {}\n            @Override public void onTabReselected(TabLayout.Tab tab) {}\n        });\n\n        if (currentUser != null && !currentUser.isSuperAdmin\n                && !currentUser.canCreateReceipt && currentUser.canCreatePayment) {\n            TabLayout.Tab payTab = binding.tabLayout.getTabAt(1);\n            if (payTab != null) payTab.select();\n        }\n\n        binding.actBox.setOnItemClickListener((parent, view, position, id) -> {\n            if (position >= 0 && position < boxesCache.size()) {\n                Box b = boxesCache.get(position);\n                selectedBoxId = b.id;\n                if (!isPartnerMode) {\n                    if (selectedAccountId != null && selectedAccountId.equals(b.accountId)) {\n                        selectedAccountId = null;\n                        setBeneficiaryTextSafely("");\n                    }\n                    bindAccountsDropdown();\n                }\n            }\n        });\n\n        viewModel.getAllBoxes().observe(this, boxes -> {\n            boxesCache = boxes != null ? boxes : new ArrayList<>();\n            List<String> names = new ArrayList<>();\n            for (Box b : boxesCache) names.add(b.name);\n            binding.actBox.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names));\n\n            Box current = findBoxById(selectedBoxId);\n            if (selectedBoxId != null && current == null) {\n                selectedBoxId = null;\n                binding.actBox.setText("", false);\n            }\n            if (!boxesCache.isEmpty() && selectedBoxId == null) {\n                Box preferred = resolvePreferredBox(boxesCache);\n                selectedBoxId = preferred.id;\n                binding.actBox.setText(preferred.name, false);\n                if (!isPartnerMode) bindAccountsDropdown();\n            } else if (current != null) {\n                binding.actBox.setText(current.name, false);\n            }\n        });\n\n        viewModel.getAllPartners().observe(this, partners -> {\n            partnersCache = partners != null ? partners : new ArrayList<>();\n            if (isPartnerMode) bindPartnersDropdown();\n        });\n\n        viewModel.getAllAccounts().observe(this, accounts -> {\n            accountsCache = accounts != null ? accounts : new ArrayList<>();\n            if (!isPartnerMode) bindAccountsDropdown();\n        });\n\n        binding.actBeneficiary.addTextChangedListener(new TextWatcher() {\n            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}\n            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}\n            @Override public void afterTextChanged(Editable s) {\n                if (suppressBeneficiaryReset) return;\n                selectedPartnerId = null;\n                selectedAccountId = null;\n            }\n        });\n\n        binding.toggleBeneficiary.addOnButtonCheckedListener((group, checkedId, isChecked) -> {\n            if (!isChecked) return;\n            selectedPartnerId = null;\n            selectedAccountId = null;\n            setBeneficiaryTextSafely("");\n            if (checkedId == R.id.btnSelectPartner) {\n                isPartnerMode = true;\n                binding.tilBeneficiary.setHint(getString(R.string.select_customer_supplier));\n                bindPartnersDropdown();\n            } else {\n                isPartnerMode = false;\n                binding.tilBeneficiary.setHint(getString(R.string.select_account));\n                bindAccountsDropdown();\n            }\n        });\n\n        viewModel.getToastMessage().observe(this, msg -> {\n            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();\n            if (getString(R.string.msg_saved_successfully).equals(msg)) {\n                finish();\n            } else {\n                binding.btnSave.setEnabled(true);\n            }\n        });\n\n        binding.btnSave.setOnClickListener(v -> save());\n    }\n\n    private Box findBoxById(String id) {\n        if (id == null) return null;\n        for (Box b : boxesCache) {\n            if (b != null && id.equals(b.id)) return b;\n        }\n        return null;\n    }\n\n    private Box resolvePreferredBox(List<Box> list) {\n        if (currentUser != null && currentUser.defaultBoxId != null && !currentUser.defaultBoxId.trim().isEmpty()) {\n            for (Box b : list) {\n                if (currentUser.defaultBoxId.equals(b.id)) return b;\n            }\n        }\n        String prefBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");\n        if (prefBoxId != null && !prefBoxId.trim().isEmpty()) {\n            for (Box b : list) {\n                if (prefBoxId.equals(b.id)) return b;\n            }\n        }\n        return list.get(0);\n    }\n\n    private void setBeneficiaryTextSafely(String text) {\n        suppressBeneficiaryReset = true;\n        binding.actBeneficiary.setText(text, false);\n        suppressBeneficiaryReset = false;\n    }\n\n    private void bindPartnersDropdown() {\n        ArrayAdapter<Partner> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, partnersCache);\n        binding.actBeneficiary.setAdapter(adapter);\n        binding.actBeneficiary.setOnItemClickListener((parent, view, position, id) -> {\n            Partner p = adapter.getItem(position);\n            if (p != null) {\n                selectedPartnerId = p.id;\n                selectedAccountId = null;\n            }\n        });\n    }\n\n    private String getSelectedBoxAccountId() {\n        Box b = findBoxById(selectedBoxId);\n        return b != null ? b.accountId : null;\n    }\n\n    private void bindAccountsDropdown() {\n        List<Account> filteredAccounts = SapAccountGuard\n                .filterVoucherGeneralAccounts(accountsCache, getSelectedBoxAccountId());\n        ArrayAdapter<Account> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, filteredAccounts);\n        binding.actBeneficiary.setAdapter(adapter);\n        binding.actBeneficiary.setOnItemClickListener((parent, view, position, id) -> {\n            Account a = adapter.getItem(position);\n            if (a != null) {\n                selectedAccountId = a.id;\n                selectedPartnerId = null;\n            }\n        });\n    }\n\n    private void resolveTypedBeneficiaryIfNeeded() {\n        if (selectedPartnerId != null || selectedAccountId != null) return;\n        String typed = binding.actBeneficiary.getText() != null ? binding.actBeneficiary.getText().toString().trim() : "";\n        if (typed.isEmpty()) return;\n        if (isPartnerMode) {\n            for (Partner p : partnersCache) {\n                if (typed.equalsIgnoreCase(p.name) || typed.equalsIgnoreCase(p.toString())) {\n                    selectedPartnerId = p.id;\n                    return;\n                }\n            }\n        } else {\n            List<Account> eligible = SapAccountGuard\n                    .filterVoucherGeneralAccounts(accountsCache, getSelectedBoxAccountId());\n            for (Account a : eligible) {\n                if (typed.equalsIgnoreCase(a.name) || typed.equalsIgnoreCase(a.toString())) {\n                    selectedAccountId = a.id;\n                    return;\n                }\n            }\n        }\n    }\n\n    private void save() {\n        if (currentUser != null && !currentUser.isSuperAdmin) {\n            if ("RECEIPT".equals(currentVoucherType) && !currentUser.canCreateReceipt) {\n                Toast.makeText(this, R.string.err_no_receipt_permission, Toast.LENGTH_SHORT).show();\n                return;\n            }\n            if ("PAYMENT".equals(currentVoucherType) && !currentUser.canCreatePayment) {\n                Toast.makeText(this, R.string.err_no_payment_permission, Toast.LENGTH_SHORT).show();\n                return;\n            }\n        }\n\n        String amountStr = binding.etAmount.getText() != null ? binding.etAmount.getText().toString().trim() : "";\n        if (amountStr.isEmpty()) {\n            binding.etAmount.setError(getString(R.string.err_required));\n            return;\n        }\n        double amount;\n        try {\n            amount = NumericInputHelper.parseDouble(amountStr);\n        } catch (NumberFormatException e) {\n            binding.etAmount.setError(getString(R.string.err_invalid_amount));\n            return;\n        }\n        if (amount <= 0) {\n            binding.etAmount.setError(getString(R.string.err_invalid_amount));\n            return;\n        }\n        if (selectedBoxId == null) {\n            Toast.makeText(this, getString(R.string.err_select_box), Toast.LENGTH_SHORT).show();\n            return;\n        }\n\n        resolveTypedBeneficiaryIfNeeded();\n        if ((selectedPartnerId == null || selectedPartnerId.trim().isEmpty())\n                && (selectedAccountId == null || selectedAccountId.trim().isEmpty())) {\n            Toast.makeText(this, R.string.err_invalid_voucher_counterpart, Toast.LENGTH_SHORT).show();\n            return;\n        }\n\n        String desc = binding.etDescription.getText() != null ? binding.etDescription.getText().toString().trim() : "";\n        binding.btnSave.setEnabled(false);\n        viewModel.saveVoucher(amount, selectedBoxId, selectedPartnerId, selectedAccountId, desc);\n    }\n}\n'


class Patcher:
    def __init__(self, repo: Path, dry_run: bool, backup: bool, fix_appdb_isgroup: bool):
        self.repo = repo.resolve()
        self.dry_run = dry_run
        self.backup = backup
        self.fix_appdb_isgroup = fix_appdb_isgroup
        self.backup_root = self.repo / ".audit_backups" / datetime.datetime.now().strftime("%Y%m%d_%H%M%S")
        self.modified = []
        self.skipped = []
        self.warnings = []
        self.manual_checks = []

    def _read(self, rel: str):
        p = self.repo / rel
        if not p.exists():
            self.warnings.append(f"MISSING FILE: {rel}")
            return None, None
        return p, p.read_text(encoding="utf-8")

    def _write(self, p: Path, rel: str, old: str, new: str):
        if new == old:
            self.skipped.append(rel)
            print(f"[SKIP] {rel} (already up to date)")
            return
        if self.dry_run:
            self.modified.append(rel)
            print(f"[DRY-RUN] Would update: {rel}")
            return
        if self.backup:
            dst = self.backup_root / rel
            dst.parent.mkdir(parents=True, exist_ok=True)
            if not dst.exists():
                shutil.copy2(p, dst)
        p.write_text(new, encoding="utf-8", newline="\n")
        self.modified.append(rel)
        print(f"[OK] Updated: {rel}")

    def _replace_once(self, text: str, old: str, new: str, label: str, already_marker: str = None):
        if already_marker and already_marker in text:
            return text, "SKIP"
        if old in text:
            count = text.count(old)
            if count != 1:
                self.warnings.append(f"{label}: expected 1 match, found {count} (skipped)")
                return text, "WARN"
            return text.replace(old, new, 1), "OK"
        self.warnings.append(f"{label}: pattern not found (skipped)")
        return text, "WARN"

    def _replace_java_method(self, text: str, signature_regex: str, new_method: str, label: str, already_marker: str = None):
        if already_marker and already_marker in text:
            return text, "SKIP"
        m = re.search(signature_regex, text)
        if not m:
            self.warnings.append(f"{label}: method signature not found (skipped)")
            return text, "WARN"
        brace_open = text.find("{", m.end() - 1)
        if brace_open == -1:
            self.warnings.append(f"{label}: opening brace not found (skipped)")
            return text, "WARN"
        depth = 0
        end = -1
        in_str = None
        escape = False
        i = brace_open
        while i < len(text):
            ch = text[i]
            if escape:
                escape = False
            elif ch == "\\" and in_str is not None:
                escape = True
            elif in_str is not None:
                if ch == in_str:
                    in_str = None
            else:
                if ch in ('"', "'"):
                    in_str = ch
                elif ch == "/" and i + 1 < len(text) and text[i + 1] == "/":
                    nl = text.find("\n", i)
                    if nl == -1:
                        break
                    i = nl
                elif ch == "/" and i + 1 < len(text) and text[i + 1] == "*":
                    close_c = text.find("*/", i + 2)
                    if close_c == -1:
                        break
                    i = close_c + 1
                elif ch == "{":
                    depth += 1
                elif ch == "}":
                    depth -= 1
                    if depth == 0:
                        end = i + 1
                        break
            i += 1
        if end == -1:
            self.warnings.append(f"{label}: unbalanced braces (skipped)")
            return text, "WARN"
        return text[:m.start()] + new_method + text[end:], "OK"

    def _insert_strings(self, rel: str, entries: list):
        p, text = self._read(rel)
        if p is None:
            return
        updated = text
        added = []
        for name, val in entries:
            if re.search(rf'<string\s+name="{re.escape(name)}"', updated):
                continue
            line = f'    <string name="{name}">{val}</string>\n'
            if "</resources>" not in updated:
                self.warnings.append(f"{rel}: </resources> tag missing")
                return
            idx = updated.rfind("</resources>")
            updated = updated[:idx] + line + updated[idx:]
            added.append(name)
        if added:
            print(f"  + {rel}: adding strings {added}")
        self._write(p, rel, text, updated)

    def patch_strings_and_colors(self):
        # 1) Arabic strings (new error messages)
        self._insert_strings(
            "app/src/main/res/values-ar/strings.xml",
            [
                ("err_invalid_exchange_rate", "يرجى إدخال سعر صرف صحيح أكبر من الصفر"),
                ("err_no_voucher_permission", "ليس لديك صلاحية إنشاء سندات قبض أو صرف"),
            ],
        )

        # 2) English strings (translate warning_accountant_only + add new keys + ensure default_currency_symbol)
        rel_en = "app/src/main/res/values/strings.xml"
        p, text = self._read(rel_en)
        if p is not None:
            updated = text
            old_warn = (
                '<string name="warning_accountant_only">'
                'تنبيه: هذا القسم للمحاسبين؛ استشر محاسباً مالياً قبل أي إضافة لضمان دقة الحسابات والتقارير.'
                '</string>'
            )
            new_warn = (
                '<string name="warning_accountant_only">'
                'Warning: This section is for accountants only. Consult a financial accountant before adding entries to ensure accurate accounts and reports.'
                '</string>'
            )
            updated, _ = self._replace_once(
                updated, old_warn, new_warn,
                f"{rel_en}:warning_accountant_only",
                already_marker="Warning: This section is for accountants only."
            )
            for name, val in [
                ("err_invalid_exchange_rate", "Please enter a valid exchange rate greater than zero"),
                ("err_no_voucher_permission", "You do not have permission to create receipt or payment vouchers"),
                ("default_currency_symbol", "﷼"),
            ]:
                if not re.search(rf'<string\s+name="{re.escape(name)}"', updated):
                    idx = updated.rfind("</resources>")
                    if idx != -1:
                        updated = updated[:idx] + f'    <string name="{name}">{val}</string>\n' + updated[idx:]
                        print(f"  + {rel_en}: adding string {name}")
            self._write(p, rel_en, text, updated)

        # 3) Night alert colors contrast fix
        rel_nc = "app/src/main/res/values-night/colors.xml"
        p, text = self._read(rel_nc)
        if p is not None:
            updated = text
            old_block = (
                '    <color name="alert_red_bg">#26D32F2F</color>\n'
                '    <color name="alert_red_border">#D32F2F</color>\n'
                '    <color name="alert_red_text">#B71C1C</color>'
            )
            new_block = (
                '    <color name="alert_red_bg">#33EF5350</color>\n'
                '    <color name="alert_red_border">#EF5350</color>\n'
                '    <color name="alert_red_text">#FF8A80</color>'
            )
            updated, _ = self._replace_once(
                updated, old_block, new_block,
                f"{rel_nc}:alert_red",
                already_marker='<color name="alert_red_text">#FF8A80</color>'
            )
            self._write(p, rel_nc, text, updated)

    def patch_quick_voucher(self):
        rel = "app/src/main/java/com/hpp/accountantpro/ui/vouchers/QuickVoucherBottomSheet.java"
        p, text = self._read(rel)
        if p is None:
            return
        if "class QuickVoucherBottomSheet" not in text:
            self.warnings.append(f"{rel}: unexpected class content (skipped)")
            return
        self._write(p, rel, text, QUICK_VOUCHER_CONTENT)

    def patch_voucher_activity(self):
        rel = "app/src/main/java/com/hpp/accountantpro/ui/vouchers/VoucherActivity.java"
        p, text = self._read(rel)
        if p is None:
            return
        if "class VoucherActivity" not in text:
            self.warnings.append(f"{rel}: unexpected class content (skipped)")
            return
        self._write(p, rel, text, VOUCHER_ACTIVITY_CONTENT)

    def patch_quick_expense(self):
        rel = "app/src/main/java/com/hpp/accountantpro/ui/vouchers/QuickExpenseBottomSheet.java"
        p, text = self._read(rel)
        if p is None:
            return
        updated = text

        # 1) Fields + executor lifecycle + helpers
        old_fields = (
            "    private List<Box> boxesCache = new ArrayList<>();\n"
            "    private List<Account> expenseAccountsCache = new ArrayList<>();"
        )
        new_fields = (
            "    private List<Box> boxesCache = new ArrayList<>();\n"
            "    private List<Account> expenseAccountsCache = new ArrayList<>();\n"
            "    private final java.util.Map<String, com.hpp.accountantpro.data.entities.Currency> currencyMap = new java.util.HashMap<>();\n"
            "    private java.util.concurrent.ExecutorService executor;\n\n"
            "    private java.util.concurrent.ExecutorService getExecutor() {\n"
            "        if (executor == null || executor.isShutdown()) {\n"
            "            executor = Executors.newSingleThreadExecutor();\n"
            "        }\n"
            "        return executor;\n"
            "    }\n\n"
            "    @Override\n"
            "    public void onDestroy() {\n"
            "        super.onDestroy();\n"
            "        if (executor != null) executor.shutdown();\n"
            "    }"
        )
        updated, _ = self._replace_once(
            updated, old_fields, new_fields,
            f"{rel}:fields",
            already_marker="private java.util.concurrent.ExecutorService getExecutor()"
        )

        # 2) Clear selectedCustomAccountId when user types manually in actCustomExpenseAccount
        old_init_calls = (
            "        observeBoxesAndExpenseAccounts();\n"
            "        btnSaveExpense.setOnClickListener(v -> submitExpense());"
        )
        new_init_calls = (
            "        actCustomExpenseAccount.addTextChangedListener(new TextWatcher() {\n"
            "            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}\n"
            "            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}\n"
            "            @Override public void afterTextChanged(Editable s) { selectedCustomAccountId = null; }\n"
            "        });\n"
            "        observeBoxesAndExpenseAccounts();\n"
            "        btnSaveExpense.setOnClickListener(v -> submitExpense());"
        )
        updated, _ = self._replace_once(
            updated, old_init_calls, new_init_calls,
            f"{rel}:custom_acc_watcher",
            already_marker="actCustomExpenseAccount.addTextChangedListener"
        )

        # 3) Observe currencies & use refreshExpenseBoxesDropdown()
        old_obs_head = (
            "    private void observeBoxesAndExpenseAccounts() {\n"
            "        db.boxDao().getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {"
        )
        new_obs_head = (
            "    private void observeBoxesAndExpenseAccounts() {\n"
            "        new com.hpp.accountantpro.data.AppRepository(requireActivity().getApplication())\n"
            "                .getAllCurrencies().observe(getViewLifecycleOwner(), currencies -> {\n"
            "            currencyMap.clear();\n"
            "            if (currencies != null) {\n"
            "                for (com.hpp.accountantpro.data.entities.Currency c : currencies) {\n"
            "                    if (c != null && c.id != null) currencyMap.put(c.id, c);\n"
            "                }\n"
            "            }\n"
            "            if (!boxesCache.isEmpty()) refreshExpenseBoxesDropdown();\n"
            "        });\n\n"
            "        db.boxDao().getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {"
        )
        updated, _ = self._replace_once(
            updated, old_obs_head, new_obs_head,
            f"{rel}:observe_currencies",
            already_marker="currencyMap.clear();"
        )

        old_box_list = (
            "            boxesCache = boxes != null ? boxes : new ArrayList<>();\n"
            "            List<String> names = new ArrayList<>();\n"
            "            for (Box b : boxesCache) {\n"
            '                names.add(b.name + " (" + UIHelper.formatCurrency(b.balance, prefs) + ")");\n'
            "            }\n"
            "            actExpenseBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));\n"
            "            if (!boxesCache.isEmpty() && selectedBoxId == null) {\n"
            "                Box preferred = resolvePreferredBox(boxesCache);\n"
            "                selectedBoxId = preferred.id;\n"
            "                selectedBoxBalance = preferred.balance;\n"
            "                int idx = boxesCache.indexOf(preferred);\n"
            "                actExpenseBox.setText(idx >= 0 ? names.get(idx) : preferred.name, false);\n"
            "                checkBoxBalanceWarning();\n"
            "            }"
        )
        new_box_list = (
            "            boxesCache = boxes != null ? boxes : new ArrayList<>();\n"
            "            refreshExpenseBoxesDropdown();"
        )
        updated, _ = self._replace_once(
            updated, old_box_list, new_box_list,
            f"{rel}:refresh_boxes_call",
            already_marker="boxesCache = boxes != null ? boxes : new ArrayList<>();\n            refreshExpenseBoxesDropdown();"
        )

        # 4) Replace resolvePreferredBox + add boxCurrencySymbol & refreshExpenseBoxesDropdown
        new_helpers_method = (
            "    private String boxCurrencySymbol(@androidx.annotation.Nullable Box box) {\n"
            "        if (box != null && box.currencyId != null) {\n"
            "            com.hpp.accountantpro.data.entities.Currency c = currencyMap.get(box.currencyId);\n"
            "            if (c != null) {\n"
            '                return (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");\n'
            "            }\n"
            "        }\n"
            '        return prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");\n'
            "    }\n\n"
            "    private void refreshExpenseBoxesDropdown() {\n"
            "        if (!isAdded() || getContext() == null) return;\n"
            "        List<String> names = new ArrayList<>();\n"
            "        for (Box b : boxesCache) {\n"
            "            String sym = boxCurrencySymbol(b);\n"
            '            names.add(b.name + " (" + UIHelper.formatCurrency(b.balance) + (sym.isEmpty() ? "" : " " + sym) + ")");\n'
            "        }\n"
            "        actExpenseBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));\n"
            "        int matchedIdx = -1;\n"
            "        if (selectedBoxId != null) {\n"
            "            for (int i = 0; i < boxesCache.size(); i++) {\n"
            "                if (selectedBoxId.equals(boxesCache.get(i).id)) { matchedIdx = i; break; }\n"
            "            }\n"
            "            if (matchedIdx == -1) selectedBoxId = null;\n"
            "        }\n"
            "        if (!boxesCache.isEmpty() && selectedBoxId == null) {\n"
            "            Box preferred = resolvePreferredBox(boxesCache);\n"
            "            selectedBoxId = preferred.id;\n"
            "            selectedBoxBalance = preferred.balance;\n"
            "            int idx = boxesCache.indexOf(preferred);\n"
            "            actExpenseBox.setText(idx >= 0 ? names.get(idx) : preferred.name, false);\n"
            "        } else if (matchedIdx >= 0) {\n"
            "            selectedBoxBalance = boxesCache.get(matchedIdx).balance;\n"
            "            actExpenseBox.setText(names.get(matchedIdx), false);\n"
            "        }\n"
            "        checkBoxBalanceWarning();\n"
            "    }\n\n"
            "    private Box resolvePreferredBox(List<Box> list) {\n"
            "        if (currentUser != null && currentUser.defaultBoxId != null && !currentUser.defaultBoxId.trim().isEmpty()) {\n"
            "            for (Box b : list) {\n"
            "                if (currentUser.defaultBoxId.equals(b.id)) return b;\n"
            "            }\n"
            "        }\n"
            '        String prefBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");\n'
            "        if (prefBoxId != null && !prefBoxId.trim().isEmpty()) {\n"
            "            for (Box b : list) {\n"
            "                if (prefBoxId.equals(b.id)) return b;\n"
            "            }\n"
            "        }\n"
            "        return list.get(0);\n"
            "    }"
        )
        updated, _ = self._replace_java_method(
            updated,
            r"    private Box resolvePreferredBox\(List<Box> list\)\s*\{",
            new_helpers_method,
            f"{rel}:resolvePreferredBox",
            already_marker="private void refreshExpenseBoxesDropdown()"
        )

        # 5) Box currency symbol inside checkBoxBalanceWarning
        old_warn_line = (
            "            tvExpenseBoxWarning.setText(getString(R.string.warn_exceeds_box_balance,\n"
            "                    UIHelper.formatCurrency(selectedBoxBalance, prefs)));"
        )
        new_warn_line = (
            "            Box currentBox = null;\n"
            "            for (Box b : boxesCache) {\n"
            "                if (selectedBoxId != null && selectedBoxId.equals(b.id)) { currentBox = b; break; }\n"
            "            }\n"
            "            String sym = boxCurrencySymbol(currentBox);\n"
            "            tvExpenseBoxWarning.setText(getString(R.string.warn_exceeds_box_balance,\n"
            '                    UIHelper.formatCurrency(selectedBoxBalance) + (sym.isEmpty() ? "" : " " + sym)));'
        )
        updated, _ = self._replace_once(
            updated, old_warn_line, new_warn_line,
            f"{rel}:checkBoxBalanceWarning",
            already_marker="String sym = boxCurrencySymbol(currentBox);"
        )

        # 6) Typed custom expense account fallback
        old_other_check = (
            "        if (CODE_OTHER.equals(selectedCategoryCode) && selectedCustomAccountId == null) {\n"
            "            Toast.makeText(requireContext(), R.string.expense_select_account_hint, Toast.LENGTH_SHORT).show();\n"
            "            return;\n"
            "        }"
        )
        new_other_check = (
            "        if (CODE_OTHER.equals(selectedCategoryCode) && selectedCustomAccountId == null) {\n"
            '            String typed = actCustomExpenseAccount.getText() != null ? actCustomExpenseAccount.getText().toString().trim() : "";\n'
            "            if (!typed.isEmpty()) {\n"
            "                for (Account a : expenseAccountsCache) {\n"
            "                    if (a != null && (typed.equalsIgnoreCase(a.name) || typed.equalsIgnoreCase(a.toString()))) {\n"
            "                        selectedCustomAccountId = a.id;\n"
            "                        break;\n"
            "                    }\n"
            "                }\n"
            "            }\n"
            "        }\n"
            "        if (CODE_OTHER.equals(selectedCategoryCode) && selectedCustomAccountId == null) {\n"
            "            Toast.makeText(requireContext(), R.string.expense_select_account_hint, Toast.LENGTH_SHORT).show();\n"
            "            return;\n"
            "        }"
        )
        updated, _ = self._replace_once(
            updated, old_other_check, new_other_check,
            f"{rel}:other_typed_fallback",
            already_marker="for (Account a : expenseAccountsCache)"
        )

        # 7) Safe thread execution, rounding, leaf verification, currency code fallback
        old_exec = (
            "        btnSaveExpense.setEnabled(false);\n\n"
            "        Executors.newSingleThreadExecutor().execute(() -> {\n"
            "            try {\n"
            "                final String[] resolvedCategoryTitle = {categoryLabel};\n"
            "                db.runInTransaction(() -> {\n"
            "                    String expenseAccountId;\n"
            "                    if (CODE_OTHER.equals(selectedCategoryCode)) {\n"
            "                        expenseAccountId = selectedCustomAccountId;\n"
            "                        Account acc = db.accountDao().getAccountByIdSync(expenseAccountId);\n"
            "                        if (acc != null && acc.name != null) resolvedCategoryTitle[0] = acc.name;\n"
            "                    } else {\n"
            "                        expenseAccountId = ensureExpenseAccountSync(selectedCategoryCode, categoryLabel);\n"
            "                    }\n\n"
            '                    String baseSym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");\n'
            "                    String boxSym = baseSym;\n"
            "                    double exRate = 1.0;\n"
            "                    com.hpp.accountantpro.data.entities.Box selectedBox = (selectedBoxId != null)\n"
            "                            ? db.boxDao().getBoxByIdSync(selectedBoxId) : null;\n"
            "                    if (selectedBox != null && selectedBox.currencyId != null && !selectedBox.currencyId.isEmpty()) {\n"
            "                        com.hpp.accountantpro.data.entities.Currency cur = db.currencyDao().getCurrencyByIdSync(selectedBox.currencyId);\n"
            "                        if (cur != null) {\n"
            "                            if (cur.symbol != null && !cur.symbol.isEmpty()) boxSym = cur.symbol;\n"
            "                            if (!cur.isBaseCurrency && cur.exchangeRate > 0.0) exRate = cur.exchangeRate;\n"
            "                        }\n"
            "                    }\n\n"
            "                    Voucher voucher = new Voucher();\n"
            '                    voucher.type = "PAYMENT";\n'
            "                    voucher.currencyAmount = amount;\n"
            "                    voucher.exchangeRate = exRate;\n"
            "                    voucher.amount = amount * exRate;\n"
            "                    voucher.currencySymbol = boxSym;\n"
            "                    voucher.boxId = selectedBoxId;\n"
            "                    voucher.accountId = expenseAccountId;\n"
            "                    voucher.partnerId = null;\n"
            "                    voucher.userId = userId;\n"
            "                    voucher.description = finalDesc;\n"
            "                    voucher.voucherNumber = null;\n\n"
            "                    AccountingEngine engine = new AccountingEngine(requireContext(), db);\n"
            "                    engine.postVoucherSync(voucher, userName);\n"
            "                });\n\n"
            "                if (!isAdded()) return;\n"
            "                requireActivity().runOnUiThread(() -> {\n"
            "                    Toast.makeText(requireContext(),\n"
            "                            getString(R.string.msg_expense_posted_fmt, resolvedCategoryTitle[0]),\n"
            "                            Toast.LENGTH_SHORT).show();\n"
            "                    if (postedListener != null) postedListener.onExpensePosted();\n"
            "                    dismiss();\n"
            "                });\n"
            "            } catch (Exception e) {\n"
            "                if (!isAdded()) return;\n"
            "                requireActivity().runOnUiThread(() -> {\n"
            "                    btnSaveExpense.setEnabled(true);\n"
            "                    Toast.makeText(requireContext(),\n"
            '                            getString(R.string.err_generic, e.getMessage() != null ? e.getMessage() : "Error"),\n'
            "                            Toast.LENGTH_LONG).show();\n"
            "                });\n"
            "            }\n"
            "        });"
        )
        new_exec = (
            "        final android.content.Context appCtx = requireContext().getApplicationContext();\n"
            "        final android.app.Activity host = getActivity();\n"
            "        btnSaveExpense.setEnabled(false);\n\n"
            "        getExecutor().execute(() -> {\n"
            "            try {\n"
            "                final String[] resolvedCategoryTitle = {categoryLabel};\n"
            "                db.runInTransaction(() -> {\n"
            "                    String expenseAccountId;\n"
            "                    if (CODE_OTHER.equals(selectedCategoryCode)) {\n"
            "                        Account acc = db.accountDao().getAccountByIdSync(selectedCustomAccountId);\n"
            "                        if (acc == null || !acc.isLeaf) {\n"
            "                            throw new IllegalStateException(appCtx.getString(R.string.expense_select_account_hint));\n"
            "                        }\n"
            "                        expenseAccountId = acc.id;\n"
            "                        if (acc.name != null) resolvedCategoryTitle[0] = acc.name;\n"
            "                    } else {\n"
            "                        expenseAccountId = ensureExpenseAccountSync(selectedCategoryCode, categoryLabel);\n"
            "                    }\n\n"
            '                    String baseSym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");\n'
            "                    String boxSym = baseSym;\n"
            "                    double exRate = 1.0;\n"
            "                    Box selectedBox = (selectedBoxId != null)\n"
            "                            ? db.boxDao().getBoxByIdSync(selectedBoxId) : null;\n"
            "                    if (selectedBox != null && selectedBox.currencyId != null && !selectedBox.currencyId.isEmpty()) {\n"
            "                        com.hpp.accountantpro.data.entities.Currency cur = db.currencyDao().getCurrencyByIdSync(selectedBox.currencyId);\n"
            "                        if (cur != null) {\n"
            "                            if (cur.symbol != null && !cur.symbol.isEmpty()) boxSym = cur.symbol;\n"
            "                            else if (cur.code != null && !cur.code.isEmpty()) boxSym = cur.code;\n"
            "                            if (!cur.isBaseCurrency && cur.exchangeRate > 0.0) exRate = cur.exchangeRate;\n"
            "                        }\n"
            "                    }\n\n"
            "                    Voucher voucher = new Voucher();\n"
            '                    voucher.type = "PAYMENT";\n'
            "                    voucher.currencyAmount = amount;\n"
            "                    voucher.exchangeRate = exRate;\n"
            "                    voucher.amount = Math.round(amount * exRate * 100.0) / 100.0;\n"
            "                    voucher.currencySymbol = boxSym;\n"
            "                    voucher.boxId = selectedBoxId;\n"
            "                    voucher.accountId = expenseAccountId;\n"
            "                    voucher.partnerId = null;\n"
            "                    voucher.userId = userId;\n"
            "                    voucher.description = finalDesc;\n"
            "                    voucher.voucherNumber = null;\n\n"
            "                    AccountingEngine engine = new AccountingEngine(appCtx, db);\n"
            "                    engine.postVoucherSync(voucher, userName);\n"
            "                });\n\n"
            "                if (host == null || host.isFinishing() || host.isDestroyed()) return;\n"
            "                host.runOnUiThread(() -> {\n"
            "                    if (!isAdded() || getContext() == null) return;\n"
            "                    Toast.makeText(getContext(),\n"
            "                            getString(R.string.msg_expense_posted_fmt, resolvedCategoryTitle[0]),\n"
            "                            Toast.LENGTH_SHORT).show();\n"
            "                    if (postedListener != null) postedListener.onExpensePosted();\n"
            "                    dismissAllowingStateLoss();\n"
            "                });\n"
            "            } catch (Exception e) {\n"
            "                if (host == null || host.isFinishing() || host.isDestroyed()) return;\n"
            "                host.runOnUiThread(() -> {\n"
            "                    if (!isAdded() || getContext() == null) return;\n"
            "                    btnSaveExpense.setEnabled(true);\n"
            "                    Toast.makeText(getContext(),\n"
            '                            getString(R.string.err_generic, e.getMessage() != null ? e.getMessage() : "Error"),\n'
            "                            Toast.LENGTH_LONG).show();\n"
            "                });\n"
            "            }\n"
            "        });"
        )
        updated, _ = self._replace_once(
            updated, old_exec, new_exec,
            f"{rel}:submitExpense_exec",
            already_marker="getExecutor().execute(() -> {"
        )

        # 8) Guard existing expense account must be leaf
        old_existing = (
            "        Account existing = dao.getAccountByCodeSync(code);\n"
            "        if (existing != null) return existing.id;"
        )
        new_existing = (
            "        Account existing = dao.getAccountByCodeSync(code);\n"
            "        if (existing != null) {\n"
            "            if (!existing.isLeaf) {\n"
            '                throw new IllegalStateException("Expense account code " + code + " is a group account");\n'
            "            }\n"
            "            return existing.id;\n"
            "        }"
        )
        updated, _ = self._replace_once(
            updated, old_existing, new_existing,
            f"{rel}:ensureExpenseAccountSync_leaf",
            already_marker="is a group account"
        )

        # Manual check for tail of ensureExpenseAccountSync (lines 340-370)
        if "parent.isLeaf = false" not in updated and "ensureExpenseAccountSync" in updated:
            self.manual_checks.append(
                f"{rel}: Inspect ensureExpenseAccountSync() lines 330-370 to confirm parentId and parent.isLeaf = false are set when creating a new expense account."
            )

        self._write(p, rel, text, updated)

    def patch_part3_verified_fixes(self):
        # 1) CashTransferBottomSheet.java: replace requireContext() -> appContext inside background tx
        rel_ct = "app/src/main/java/com/hpp/accountantpro/ui/vouchers/CashTransferBottomSheet.java"
        p, text = self._read(rel_ct)
        if p is not None:
            updated = text
            old_ct = "AccountingEngine engine = new AccountingEngine(requireContext(), db);"
            new_ct = "AccountingEngine engine = new AccountingEngine(appContext, db);"
            if "appContext" in updated:
                updated, _ = self._replace_once(
                    updated, old_ct, new_ct,
                    f"{rel_ct}:appContext",
                    already_marker=new_ct
                )
            else:
                self.manual_checks.append(f"{rel_ct}: appContext field not found; check AccountingEngine(requireContext(), db).")
            if "String linkedAccountId = parent != null ? parent.id : null;" in updated:
                self.manual_checks.append(f"{rel_ct}: Verify line ~263 (parent != null ? parent.id : null) doesn't insert a Box with null accountId.")
            if "requireActivity().runOnUiThread" in updated:
                self.manual_checks.append(f"{rel_ct}: Wrap requireActivity().runOnUiThread(...) with host != null && !host.isFinishing() && !host.isDestroyed() and check isAdded() inside.")
            self._write(p, rel_ct, text, updated)

        # 2) ShiftClosingBottomSheet.java: prioritize currentUser.defaultBoxId in bindBoxesDropdown()
        rel_sc = "app/src/main/java/com/hpp/accountantpro/ui/vouchers/ShiftClosingBottomSheet.java"
        p, text = self._read(rel_sc)
        if p is not None:
            updated = text
            old_sc = '        String defaultBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");'
            new_sc = (
                '        String defaultBoxId = "";\n'
                "        if (isAdded() && getContext() != null) {\n"
                "            com.hpp.accountantpro.data.entities.User u = com.hpp.accountantpro.utils.SessionManager.getInstance(getContext()).getCurrentUser();\n"
                "            if (u != null && u.defaultBoxId != null && !u.defaultBoxId.trim().isEmpty()) {\n"
                "                defaultBoxId = u.defaultBoxId;\n"
                "            }\n"
                "        }\n"
                "        if (defaultBoxId.isEmpty()) {\n"
                '            defaultBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");\n'
                "        }"
            )
            updated, _ = self._replace_once(
                updated, old_sc, new_sc,
                f"{rel_sc}:defaultBoxId",
                already_marker="u.defaultBoxId"
            )
            if "new AccountingEngine(requireContext(), db)" in updated:
                self.manual_checks.append(f"{rel_sc}: Line ~332 passes requireContext() to AccountingEngine on a background thread; capture appContext beforehand.")
            self._write(p, rel_sc, text, updated)

        # 3) UserEditorBottomSheet.java: reset deleted defaultBoxId / defaultStoreId
        rel_ue = "app/src/main/java/com/hpp/accountantpro/ui/settings/UserEditorBottomSheet.java"
        p, text = self._read(rel_ue)
        if p is not None:
            updated = text
            old_ue_box = (
                "            actDefaultBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));\n"
                "            actDefaultBox.setText(names.get(selectedIdx), false);"
            )
            new_ue_box = (
                "            if (selectedBoxId != null && selectedIdx == 0) selectedBoxId = null;\n"
                "            actDefaultBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));\n"
                "            actDefaultBox.setText(names.get(selectedIdx), false);"
            )
            updated, _ = self._replace_once(
                updated, old_ue_box, new_ue_box,
                f"{rel_ue}:defaultBox_deleted",
                already_marker="if (selectedBoxId != null && selectedIdx == 0) selectedBoxId = null;"
            )
            old_ue_store = (
                "            actDefaultStore.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));\n"
                "            actDefaultStore.setText(names.get(selectedIdx), false);"
            )
            new_ue_store = (
                "            if (selectedStoreId != null && selectedIdx == 0) selectedStoreId = null;\n"
                "            actDefaultStore.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));\n"
                "            actDefaultStore.setText(names.get(selectedIdx), false);"
            )
            updated, _ = self._replace_once(
                updated, old_ue_store, new_ue_store,
                f"{rel_ue}:defaultStore_deleted",
                already_marker="if (selectedStoreId != null && selectedIdx == 0) selectedStoreId = null;"
            )
            self._write(p, rel_ue, text, updated)

        # 4) SalesViewModel.java: verify candidateStoreId exists in stores table
        rel_sv = "app/src/main/java/com/hpp/accountantpro/ui/sales/SalesViewModel.java"
        p, text = self._read(rel_sv)
        if p is not None:
            updated = text
            old_sv = (
                "    private String resolveValidStoreIdSync(String candidateStoreId) {\n"
                "        if (candidateStoreId != null && !candidateStoreId.trim().isEmpty()\n"
                '                && !"DEFAULT".equals(candidateStoreId)\n'
                '                && !"DEFAULT_STORE_ID".equals(candidateStoreId)\n'
                '                && !"MAIN_STORE_UUID".equals(candidateStoreId)) {\n'
                "            return candidateStoreId;\n"
                "        }\n"
                "        List<Store> stores = db.storeDao().getAllStoresSync();"
            )
            new_sv = (
                "    private String resolveValidStoreIdSync(String candidateStoreId) {\n"
                "        List<Store> stores = db.storeDao().getAllStoresSync();\n"
                "        if (candidateStoreId != null && !candidateStoreId.trim().isEmpty()\n"
                '                && !"DEFAULT".equals(candidateStoreId)\n'
                '                && !"DEFAULT_STORE_ID".equals(candidateStoreId)\n'
                '                && !"MAIN_STORE_UUID".equals(candidateStoreId)\n'
                "                && stores != null) {\n"
                "            for (Store s : stores) {\n"
                "                if (s != null && candidateStoreId.equals(s.id)) {\n"
                "                    return candidateStoreId;\n"
                "                }\n"
                "            }\n"
                "        }"
            )
            updated, _ = self._replace_once(
                updated, old_sv, new_sv,
                f"{rel_sv}:resolveValidStoreIdSync",
                already_marker="candidateStoreId.equals(s.id)"
            )
            self._write(p, rel_sv, text, updated)

        # 5) InvoiceReturnBottomSheet.java check only
        rel_ir = "app/src/main/java/com/hpp/accountantpro/ui/sales/InvoiceReturnBottomSheet.java"
        p, text = self._read(rel_ir)
        if p is not None and "new AccountingEngine(requireContext(), db)" in text:
            self.manual_checks.append(f"{rel_ir}: Line ~469 passes requireContext() to AccountingEngine on a background thread; capture appContext beforehand.")

    def check_or_fix_appdb_isgroup(self):
        rel = "app/src/main/java/com/hpp/accountantpro/data/AppDatabase.java"
        p, text = self._read(rel)
        if p is None:
            return
        hits = [(idx + 1, line.strip()) for idx, line in enumerate(text.splitlines()) if ".isGroup" in line]
        if not hits:
            return
        if not self.fix_appdb_isgroup:
            print(f"[INFO] {rel} contains {len(hits)} '.isGroup' reference(s) (pass --fix-appdb-isgroup after verifying trial balance queries):")
            for lineno, content in hits:
                print(f"       line {lineno}: {content}")
            self.manual_checks.append(
                f"{rel}: Compile error lines using '.isGroup' ({', '.join(str(h[0]) for h in hits)}). Review AccountingEngine & JournalDao.getTrialBalanceSync before running with --fix-appdb-isgroup."
            )
            return
        updated = text
        updated = re.sub(r"\b(\w+)\.isGroup\s*=\s*true\s*;", r"\1.isLeaf = false;", updated)
        updated = re.sub(r"\b(\w+)\.isGroup\s*=\s*false\s*;", r"\1.isLeaf = true;", updated)
        self._write(p, rel, text, updated)
        remaining = [(idx + 1, line.strip()) for idx, line in enumerate(updated.splitlines()) if ".isGroup" in line]
        if remaining:
            self.warnings.append(f"{rel}: remaining '.isGroup' occurrences at lines {[r[0] for r in remaining]}")

    def run(self):
        print(f"=== apply_fixes_part5.py | repo={self.repo} | dry_run={self.dry_run} ===")
        self.patch_strings_and_colors()
        self.patch_quick_voucher()
        self.patch_voucher_activity()
        self.patch_quick_expense()
        self.patch_part3_verified_fixes()
        self.check_or_fix_appdb_isgroup()

        print("\n=== SUMMARY ===")
        print(f"Modified ({len(self.modified)}): " + (", ".join(self.modified) if self.modified else "none"))
        print(f"Skipped  ({len(self.skipped)}): " + (", ".join(self.skipped) if self.skipped else "none"))
        if self.backup and not self.dry_run and self.modified:
            print(f"Backups saved under: {self.backup_root}")
        if self.warnings:
            print("\n=== WARNINGS ===")
            for w in self.warnings:
                print(f"  [WARN] {w}")
        if self.manual_checks:
            print("\n=== MANUAL CHECKS ===")
            for m in self.manual_checks:
                print(f"  [TODO] {m}")
        print("\nNext steps in Termux: git status && git diff --stat")


def main():
    parser = argparse.ArgumentParser(description="Apply verified Item 5 & Part 3 audit fixes.")
    parser.add_argument("--repo", default=".", help="Path to smart-accountant repo root (default: .)")
    parser.add_argument("--dry-run", action="store_true", help="Preview changes without writing files")
    parser.add_argument("--no-backup", action="store_true", help="Skip creating .audit_backups snapshots")
    parser.add_argument("--fix-appdb-isgroup", action="store_true", help="Replace .isGroup = true/false with .isLeaf = false/true in AppDatabase.java")
    args = parser.parse_args()

    repo = Path(args.repo)
    if not (repo / "app" / "src" / "main").exists():
        print(f"[ERROR] '{repo.resolve()}' does not look like the Android repo root (missing app/src/main).", file=sys.stderr)
        sys.exit(1)

    Patcher(
        repo=repo,
        dry_run=args.dry_run,
        backup=not args.no_backup,
        fix_appdb_isgroup=args.fix_appdb_isgroup,
    ).run()


if __name__ == "__main__":
    main()
