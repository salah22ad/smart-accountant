package com.hpp.accountantpro.ui.vouchers;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * شيت سند القبض / الصرف السريع (Sheet-First — Android 17 Material 3 Expressive).
 * يرحّل قيداً مزدوجاً متوازناً عبر AccountingEngine مع دعم تعدد العملات وحساب المعادل بالعملة الأساسية لحظياً.
 */
public class QuickVoucherBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_INITIAL_TYPE = "arg_initial_type";
    private static final String ARG_PARTNER_ID = "arg_partner_id";
    private static final String ARG_AMOUNT = "arg_amount";

    public interface OnVoucherPostedListener {
        void onVoucherPosted();
    }

    private OnVoucherPostedListener postedListener;
    private AppRepository repository;
    private PrefsManager prefs;
    private User currentUser;

    private String voucherType = "RECEIPT";
    private boolean isPartnerMode = true;
    private String selectedBoxId = null;
    private String selectedPartnerId = null;
    private String preselectedPartnerId = null;
    private double prefillAmount = 0.0;
    private String selectedAccountId = null;
    private Currency selectedCurrency = null;

    private List<Box> boxesCache = new ArrayList<>();
    private List<Partner> partnersCache = new ArrayList<>();
    private List<Account> accountsCache = new ArrayList<>();
    private List<Currency> currenciesCache = new ArrayList<>();
    private final java.util.Map<String, Currency> currencyMap = new java.util.HashMap<>();
    private boolean boxCurrencyInitialized = false;

    private MaterialCardView cardVoucherIcon, cardTypeReceipt, cardTypePayment;
    private ImageView ivVoucherHeaderIcon, ivTypeReceipt, ivTypePayment;
    private TextView tvTypeReceipt, tvTypePayment, tvLocalEquivalent, tvBoxBalanceHint;
    private TextInputLayout tilBeneficiary, tilAmount;
    private AutoCompleteTextView actBeneficiary, actBox, actCurrency;
    private TextInputEditText etAmount, etExchangeRate, etDescription;
    private MaterialButton btnPostVoucher;

    public static QuickVoucherBottomSheet newInstance(@Nullable String initialType) {
        return newInstanceForPartner(initialType, null, 0.0);
    }

    public static QuickVoucherBottomSheet newInstanceForPartner(@Nullable String initialType,
                                                                @Nullable String partnerId,
                                                                double suggestedAmount) {
        QuickVoucherBottomSheet sheet = new QuickVoucherBottomSheet();
        Bundle args = new Bundle();
        if (initialType != null) args.putString(ARG_INITIAL_TYPE, initialType);
        if (partnerId != null && !partnerId.isEmpty()) args.putString(ARG_PARTNER_ID, partnerId);
        if (suggestedAmount > 0.0) args.putDouble(ARG_AMOUNT, suggestedAmount);
        sheet.setArguments(args);
        return sheet;
    }

    public void setOnVoucherPostedListener(@Nullable OnVoucherPostedListener listener) {
        this.postedListener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_quick_voucher;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        repository = new AppRepository(requireActivity().getApplication());
        prefs = PrefsManager.getInstance(requireContext());
        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();

        if (getArguments() != null) {
            if ("PAYMENT".equals(getArguments().getString(ARG_INITIAL_TYPE))) {
                voucherType = "PAYMENT";
            }
            preselectedPartnerId = getArguments().getString(ARG_PARTNER_ID, null);
            prefillAmount = getArguments().getDouble(ARG_AMOUNT, 0.0);
        }
        // احترام صلاحيات الموظف عند تحديد النوع الافتراضي
        if (currentUser != null && !currentUser.isSuperAdmin) {
            if ("RECEIPT".equals(voucherType) && !currentUser.canCreateReceipt && currentUser.canCreatePayment) {
                voucherType = "PAYMENT";
            } else if ("PAYMENT".equals(voucherType) && !currentUser.canCreatePayment && currentUser.canCreateReceipt) {
                voucherType = "RECEIPT";
            }
        }

        cardVoucherIcon = view.findViewById(R.id.cardVoucherIcon);
        ivVoucherHeaderIcon = view.findViewById(R.id.ivVoucherHeaderIcon);
        cardTypeReceipt = view.findViewById(R.id.cardTypeReceipt);
        cardTypePayment = view.findViewById(R.id.cardTypePayment);
        ivTypeReceipt = view.findViewById(R.id.ivTypeReceipt);
        ivTypePayment = view.findViewById(R.id.ivTypePayment);
        tvTypeReceipt = view.findViewById(R.id.tvTypeReceipt);
        tvTypePayment = view.findViewById(R.id.tvTypePayment);
        tvLocalEquivalent = view.findViewById(R.id.tvLocalEquivalent);
        tvBoxBalanceHint = view.findViewById(R.id.tvBoxBalanceHint);
        tilBeneficiary = view.findViewById(R.id.tilBeneficiary);
        tilAmount = view.findViewById(R.id.tilAmount);
        actBeneficiary = view.findViewById(R.id.actBeneficiary);
        actBox = view.findViewById(R.id.actBox);
        actCurrency = view.findViewById(R.id.actCurrency);
        etAmount = view.findViewById(R.id.etAmount);
        etExchangeRate = view.findViewById(R.id.etExchangeRate);
        etDescription = view.findViewById(R.id.etDescription);
        btnPostVoucher = view.findViewById(R.id.btnPostVoucher);
        ImageButton btnClose = view.findViewById(R.id.btnCloseSheet);
        MaterialButtonToggleGroup toggleBeneficiary = view.findViewById(R.id.toggleBeneficiaryMode);

        btnClose.setOnClickListener(v -> dismiss());

        cardTypeReceipt.setOnClickListener(v -> {
            if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canCreateReceipt) {
                Toast.makeText(requireContext(), R.string.err_no_receipt_permission, Toast.LENGTH_SHORT).show();
                return;
            }
            voucherType = "RECEIPT";
            applyTypeStyling();
        });

        cardTypePayment.setOnClickListener(v -> {
            if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canCreatePayment) {
                Toast.makeText(requireContext(), R.string.err_no_payment_permission, Toast.LENGTH_SHORT).show();
                return;
            }
            voucherType = "PAYMENT";
            applyTypeStyling();
        });

        applyTypeStyling();

        toggleBeneficiary.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            selectedPartnerId = null;
            selectedAccountId = null;
            actBeneficiary.setText("", false);
            if (checkedId == R.id.btnModePartner) {
                isPartnerMode = true;
                tilBeneficiary.setHint(getString(R.string.select_customer_supplier));
                bindPartnersDropdown();
            } else {
                isPartnerMode = false;
                tilBeneficiary.setHint(getString(R.string.select_account));
                bindAccountsDropdown();
            }
        });

        TextWatcher calcWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { updateLocalEquivalentPreview(); }
        };
        etAmount.addTextChangedListener(calcWatcher);
        etExchangeRate.addTextChangedListener(calcWatcher);

        observeData();

        btnPostVoucher.setOnClickListener(v -> submitVoucher());
    }

    private void applyTypeStyling() {
        boolean isReceipt = "RECEIPT".equals(voucherType);
        int emerald = ContextCompat.getColor(requireContext(), R.color.primary_color);
        int coral = ContextCompat.getColor(requireContext(), R.color.error_color);
        int muted = ContextCompat.getColor(requireContext(), R.color.secondary_text_color);
        int emeraldBg = ContextCompat.getColor(requireContext(), R.color.pastel_emerald_bg);
        int roseBg = ContextCompat.getColor(requireContext(), R.color.pastel_rose_bg);
        int neutralBg = ContextCompat.getColor(requireContext(), R.color.colorSurfaceVariant);
        int strokeMuted = ContextCompat.getColor(requireContext(), R.color.card_stroke_color);

        cardTypeReceipt.setCardBackgroundColor(isReceipt ? emeraldBg : neutralBg);
        cardTypeReceipt.setStrokeColor(isReceipt ? emerald : strokeMuted);
        cardTypeReceipt.setStrokeWidth(isReceipt ? dp(1.5f) : dp(1f));
        ivTypeReceipt.setColorFilter(isReceipt ? emerald : muted);
        tvTypeReceipt.setTextColor(isReceipt ? emerald : muted);

        cardTypePayment.setCardBackgroundColor(!isReceipt ? roseBg : neutralBg);
        cardTypePayment.setStrokeColor(!isReceipt ? coral : strokeMuted);
        cardTypePayment.setStrokeWidth(!isReceipt ? dp(1.5f) : dp(1f));
        ivTypePayment.setColorFilter(!isReceipt ? coral : muted);
        tvTypePayment.setTextColor(!isReceipt ? coral : muted);

        cardVoucherIcon.setCardBackgroundColor(isReceipt ? emeraldBg : roseBg);
        ivVoucherHeaderIcon.setColorFilter(isReceipt ? emerald : coral);

        btnPostVoucher.setBackgroundTintList(ColorStateList.valueOf(isReceipt ? emerald : coral));
        btnPostVoucher.setText(isReceipt ? R.string.voucher_btn_post_receipt : R.string.voucher_btn_post_payment);
    }

    private void observeData() {
        VoucherViewModel vm = new ViewModelProvider(this).get(VoucherViewModel.class);

        vm.getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {
            boxesCache = boxes != null ? boxes : new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (Box b : boxesCache) names.add(b.name);
            actBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));
            if (!boxesCache.isEmpty() && selectedBoxId == null) {
                Box preferred = resolvePreferredBox(boxesCache);
                selectedBoxId = preferred.id;
                actBox.setText(preferred.name, false);
                updateBoxBalanceHint(preferred);
                if (applyBoxCurrencyToSelection(preferred)) {
                    boxCurrencyInitialized = true;
                }
            }
            actBox.setOnItemClickListener((parent, v, pos, id) -> {
                if (pos >= 0 && pos < boxesCache.size()) {
                    Box b = boxesCache.get(pos);
                    selectedBoxId = b.id;
                    updateBoxBalanceHint(b);
                    applyBoxCurrencyToSelection(b);
                    boxCurrencyInitialized = true;
                    if (!isPartnerMode) bindAccountsDropdown();
                }
            });
        });

        vm.getAllPartners().observe(getViewLifecycleOwner(), partners -> {
            partnersCache = partners != null ? partners : new ArrayList<>();
            if (isPartnerMode) bindPartnersDropdown();
        });

        vm.getAllAccounts().observe(getViewLifecycleOwner(), accounts -> {
            accountsCache = accounts != null ? accounts : new ArrayList<>();
            if (!isPartnerMode) bindAccountsDropdown();
        });

        repository.getAllCurrencies().observe(getViewLifecycleOwner(), currencies -> {
            currenciesCache = currencies != null ? currencies : new ArrayList<>();
            currencyMap.clear();
            for (Currency c : currenciesCache) currencyMap.put(c.id, c);
            List<String> labels = new ArrayList<>();
            for (Currency c : currenciesCache) {
                String sym = (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : c.code;
                labels.add(c.name + " (" + sym + ")");
            }
            actCurrency.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels));
            if (!currenciesCache.isEmpty() && selectedCurrency == null) {
                selectedCurrency = currenciesCache.get(0);
                actCurrency.setText(labels.get(0), false);
                etExchangeRate.setText(formatRate(selectedCurrency.exchangeRate));
                etExchangeRate.setEnabled(!selectedCurrency.isBaseCurrency);
                updateLocalEquivalentPreview();
            }
            // G1-11: تحديث تلميح الرصيد دائماً، وفرض عملة الصندوق تلقائياً مرة واحدة فقط حتى لا يُمسح اختيار المستخدم لاحقاً
            if (selectedBoxId != null) {
                for (Box b : boxesCache) {
                    if (b != null && selectedBoxId.equals(b.id)) {
                        updateBoxBalanceHint(b);
                        if (!boxCurrencyInitialized && applyBoxCurrencyToSelection(b)) {
                            boxCurrencyInitialized = true;
                        } else {
                            updateLocalEquivalentPreview();
                        }
                        break;
                    }
                }
            }
            actCurrency.setOnItemClickListener((parent, v, pos, id) -> {
                if (pos >= 0 && pos < currenciesCache.size()) {
                    selectedCurrency = currenciesCache.get(pos);
                    etExchangeRate.setText(formatRate(selectedCurrency.exchangeRate));
                    etExchangeRate.setEnabled(!selectedCurrency.isBaseCurrency);
                    updateLocalEquivalentPreview();
                }
            });
        });
    }

    private Box resolvePreferredBox(List<Box> list) {
        if (currentUser != null && currentUser.defaultBoxId != null) {
            for (Box b : list) {
                if (currentUser.defaultBoxId.equals(b.id)) return b;
            }
        }
        return list.get(0);
    }

    private void updateBoxBalanceHint(Box box) {
        if (box == null || tvBoxBalanceHint == null) return;
        // G1-11: عرض رصيد الصندوق برمز عملته الفعلية (وليس عملة PrefsManager الافتراضية)
        String sym = boxCurrencySymbol(box);
        String formatted = UIHelper.formatCurrency(box.balance) + (sym.isEmpty() ? "" : " " + sym);
        tvBoxBalanceHint.setText(getString(R.string.box_balance_fmt, formatted));
    }

    private String boxCurrencySymbol(Box box) {
        Currency c = (box != null && box.currencyId != null) ? currencyMap.get(box.currencyId) : null;
        if (c != null) {
            return (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");
        }
        return prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
    }

    /** ضبط عملة السند تلقائياً على عملة الصندوق المختار (G1-08 / G1-11) */
    private boolean applyBoxCurrencyToSelection(Box box) {
        if (box == null || box.currencyId == null || currenciesCache.isEmpty()) return false;
        for (int i = 0; i < currenciesCache.size(); i++) {
            Currency c = currenciesCache.get(i);
            if (box.currencyId.equals(c.id)) {
                selectedCurrency = c;
                String sym = (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");
                actCurrency.setText(c.name + " (" + sym + ")", false);
                etExchangeRate.setText(formatRate(c.exchangeRate));
                etExchangeRate.setEnabled(!c.isBaseCurrency);
                updateLocalEquivalentPreview();
                return true;
            }
        }
        return false;
    }

    private void bindPartnersDropdown() {
        ArrayAdapter<Partner> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, partnersCache);
        actBeneficiary.setAdapter(adapter);
        actBeneficiary.setOnItemClickListener((parent, view, position, id) -> {
            Partner p = adapter.getItem(position);
            if (p != null) {
                selectedPartnerId = p.id;
                selectedAccountId = null;
            }
        });
        if (preselectedPartnerId != null && selectedPartnerId == null) {
            for (Partner p : partnersCache) {
                if (preselectedPartnerId.equals(p.id)) {
                    selectedPartnerId = p.id;
                    selectedAccountId = null;
                    actBeneficiary.setText(p.toString(), false);
                    if (prefillAmount > 0.0 && etAmount != null && (etAmount.getText() == null || etAmount.getText().toString().trim().isEmpty())) {
                        etAmount.setText(String.format(Locale.US, "%.2f", prefillAmount));
                    }
                    break;
                }
            }
        }
    }

    private String getSelectedBoxAccountId() {
        if (selectedBoxId == null) return null;
        for (Box b : boxesCache) {
            if (selectedBoxId.equals(b.id)) return b.accountId;
        }
        return null;
    }

    private void bindAccountsDropdown() {
        List<Account> filteredAccounts = com.hpp.accountantpro.utils.SapAccountGuard
                .filterVoucherGeneralAccounts(accountsCache, getSelectedBoxAccountId());
        ArrayAdapter<Account> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, filteredAccounts);
        actBeneficiary.setAdapter(adapter);
        actBeneficiary.setOnItemClickListener((parent, view, position, id) -> {
            Account a = adapter.getItem(position);
            if (a != null) {
                selectedAccountId = a.id;
                selectedPartnerId = null;
            }
        });
    }

    private void updateLocalEquivalentPreview() {
        double foreign = parseDoubleSafe(etAmount != null && etAmount.getText() != null ? etAmount.getText().toString() : "");
        double rate = parseDoubleSafe(etExchangeRate != null && etExchangeRate.getText() != null ? etExchangeRate.getText().toString() : "1");
        if (rate <= 0) rate = 1.0;

        Box selBox = null;
        if (selectedBoxId != null) {
            for (Box b : boxesCache) {
                if (b != null && selectedBoxId.equals(b.id)) { selBox = b; break; }
            }
        }
        Currency boxCur = (selBox != null && selBox.currencyId != null) ? currencyMap.get(selBox.currencyId) : null;
        double boxRate = (boxCur != null) ? ((!boxCur.isBaseCurrency && boxCur.exchangeRate > 0.0) ? boxCur.exchangeRate : 1.0) : 0.0;
        boolean isForeignVoucher = (selectedCurrency != null && !selectedCurrency.isBaseCurrency);
        boolean isDiffFromBox = (boxCur != null && selectedCurrency != null && !boxCur.id.equals(selectedCurrency.id) && boxRate > 0.0);

        if (foreign > 0 && (isForeignVoucher || isDiffFromBox)) {
            double local = Math.round(foreign * rate * 100.0) / 100.0;
            StringBuilder text = new StringBuilder();
            if (isForeignVoucher) {
                text.append(getString(R.string.voucher_local_equivalent_fmt, UIHelper.formatCurrency(local, prefs)));
            }
            // G1-08: عرض المعادل الذي يؤثر على الصندوق فعلياً عند اختلاف العملتين (حتى لو كان السند بالعملة الأساسية)
            if (isDiffFromBox) {
                double boxAmt = Math.round((local / boxRate) * 100.0) / 100.0;
                String boxSym = (boxCur.symbol != null && !boxCur.symbol.isEmpty()) ? boxCur.symbol : (boxCur.code != null ? boxCur.code : "");
                if (text.length() > 0) text.append("\n");
                text.append(getString(R.string.voucher_box_equivalent_fmt, UIHelper.formatCurrency(boxAmt), boxSym));
            }
            tvLocalEquivalent.setVisibility(View.VISIBLE);
            tvLocalEquivalent.setText(text.toString());
        } else {
            tvLocalEquivalent.setVisibility(View.GONE);
        }
    }

    private void submitVoucher() {
        if (currentUser != null && !currentUser.isSuperAdmin) {
            if ("RECEIPT".equals(voucherType) && !currentUser.canCreateReceipt) {
                Toast.makeText(requireContext(), R.string.err_no_receipt_permission, Toast.LENGTH_SHORT).show();
                return;
            }
            if ("PAYMENT".equals(voucherType) && !currentUser.canCreatePayment) {
                Toast.makeText(requireContext(), R.string.err_no_payment_permission, Toast.LENGTH_SHORT).show();
                return;
            }
        }

        double foreignAmount = parseDoubleSafe(etAmount.getText() != null ? etAmount.getText().toString() : "");
        if (foreignAmount <= 0) {
            tilAmount.setError(getString(R.string.err_invalid_amount));
            return;
        }
        tilAmount.setError(null);

        if (selectedBoxId == null) {
            Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
            return;
        }

        // محاولة مطابقة النص المكتوب يدوياً إذا لم ينقر المستخدم على العنصر من القائمة
        resolveTypedBeneficiaryIfNeeded();

        if ((selectedPartnerId == null || selectedPartnerId.trim().isEmpty())
                && (selectedAccountId == null || selectedAccountId.trim().isEmpty())) {
            Toast.makeText(requireContext(), R.string.err_invalid_voucher_counterpart, Toast.LENGTH_SHORT).show();
            return;
        }

        double rate = parseDoubleSafe(etExchangeRate.getText() != null ? etExchangeRate.getText().toString() : "1");
        if (rate <= 0) rate = 1.0;
        double localAmount = Math.round(foreignAmount * rate * 100.0) / 100.0;

        Voucher v = new Voucher();
        v.type = voucherType;
        v.amount = localAmount;
        v.currencyAmount = foreignAmount;
        v.exchangeRate = rate;
        v.currencySymbol = selectedCurrency != null ? selectedCurrency.symbol : prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
        v.boxId = selectedBoxId;
        v.partnerId = selectedPartnerId;
        v.accountId = selectedAccountId;
        v.userId = currentUser != null ? currentUser.id : null;
        v.description = etDescription.getText() != null ? etDescription.getText().toString().trim() : "";
        v.voucherNumber = null;

        btnPostVoucher.setEnabled(false);
        repository.createVoucher(
                v,
                () -> {
                    if (!isAdded()) return;
                    requireActivity().runOnUiThread(() -> {
                        Toast.makeText(requireContext(), R.string.msg_voucher_posted_live, Toast.LENGTH_SHORT).show();
                        if (postedListener != null) postedListener.onVoucherPosted();
                        dismiss();
                    });
                },
                err -> {
                    if (!isAdded()) return;
                    requireActivity().runOnUiThread(() -> {
                        btnPostVoucher.setEnabled(true);
                        Toast.makeText(requireContext(), getString(R.string.err_generic, err), Toast.LENGTH_LONG).show();
                    });
                }
        );
    }

    private void resolveTypedBeneficiaryIfNeeded() {
        if (selectedPartnerId != null || selectedAccountId != null) return;
        String typed = actBeneficiary.getText() != null ? actBeneficiary.getText().toString().trim() : "";
        if (typed.isEmpty()) return;
        if (isPartnerMode) {
            for (Partner p : partnersCache) {
                if (typed.equalsIgnoreCase(p.name) || typed.equalsIgnoreCase(p.toString())) {
                    selectedPartnerId = p.id;
                    return;
                }
            }
        } else {
            List<Account> eligible = com.hpp.accountantpro.utils.SapAccountGuard
                    .filterVoucherGeneralAccounts(accountsCache, getSelectedBoxAccountId());
            for (Account a : eligible) {
                if (typed.equalsIgnoreCase(a.name) || typed.equalsIgnoreCase(a.toString())) {
                    selectedAccountId = a.id;
                    return;
                }
            }
        }
    }

    private double parseDoubleSafe(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(raw.trim(), 0.0);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private String formatRate(double rate) {
        if (rate <= 0) return "1";
        if (rate == Math.floor(rate)) return String.format(Locale.US, "%.0f", rate);
        return String.format(Locale.US, "%.4f", rate);
    }

    private int dp(float val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }
}
