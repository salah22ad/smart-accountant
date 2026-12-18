package com.hpp.accountantpro.ui.sales;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.databinding.ItemPaymentLegBinding;
import com.hpp.accountantpro.databinding.SheetMultiPaymentBinding;
import com.hpp.accountantpro.utils.NumericInputHelper;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MultiPaymentBottomSheetFragment extends BottomSheetDialogFragment {

    private static final String TAG = "MultiPayDiag";

    private static final String ARG_INVOICE_ID = "arg_invoice_id";
    private static final String ARG_INVOICE_NET = "arg_invoice_net";
    private static final String ARG_IS_PURCHASE = "arg_is_purchase";
    private static final String ARG_HAS_PARTNER = "arg_has_partner";
    private static final String ARG_PARTNER_NAME = "arg_partner_name";
    private static final String ARG_PARTNER_TYPE = "arg_partner_type";
    private static final String ARG_PREV_BALANCE = "arg_prev_balance";

    private SheetMultiPaymentBinding binding;
    private SalesViewModel salesViewModel;

    private String invoiceId = "";
    private double invoiceNet = 0.0;
    private boolean isPurchase = false;
    private boolean hasPartner = false;
    private String partnerName = "";
    private String partnerType = "";
    private double prevBalance = 0.0;

    private final List<Box> boxes = new ArrayList<>();
    private final Map<String, Currency> currencyById = new HashMap<>();
    private final Map<String, Currency> currencyByIdLower = new HashMap<>();
    private final Map<String, Currency> currencyByCodeUpper = new HashMap<>();
    private final Map<String, Currency> currencyBySymbol = new HashMap<>();
    private final List<LegRow> legRows = new ArrayList<>();

    private boolean boxesLoaded = false;
    private boolean currenciesLoaded = false;
    private boolean initialLegAdded = false;
    private boolean updatingText = false;
    private boolean confirmSubmitted = false;
    private boolean diagLogged = false;

    private static final class LegRow {
        ItemPaymentLegBinding rowBinding;
        @Nullable Box selectedBox;
        boolean isBase = true;
        boolean currencyUnlinked = false;
        String currencySymbol = "";
    }

    public static MultiPaymentBottomSheetFragment newInstance(@NonNull String invoiceId,
                                                              double invoiceNet,
                                                              boolean isPurchase,
                                                              boolean hasPartner,
                                                              @Nullable String partnerName,
                                                              @Nullable String partnerType,
                                                              double prevBalance) {
        MultiPaymentBottomSheetFragment f = new MultiPaymentBottomSheetFragment();
        Bundle args = new Bundle();
        args.putString(ARG_INVOICE_ID, invoiceId);
        args.putDouble(ARG_INVOICE_NET, invoiceNet);
        args.putBoolean(ARG_IS_PURCHASE, isPurchase);
        args.putBoolean(ARG_HAS_PARTNER, hasPartner);
        args.putString(ARG_PARTNER_NAME, partnerName != null ? partnerName : "");
        args.putString(ARG_PARTNER_TYPE, partnerType != null ? partnerType : "");
        args.putDouble(ARG_PREV_BALANCE, prevBalance);
        f.setArguments(args);
        return f;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = getArguments();
        if (args != null) {
            invoiceId = args.getString(ARG_INVOICE_ID, "");
            invoiceNet = round2(Math.max(0.0, args.getDouble(ARG_INVOICE_NET, 0.0)));
            isPurchase = args.getBoolean(ARG_IS_PURCHASE, false);
            hasPartner = args.getBoolean(ARG_HAS_PARTNER, false);
            partnerName = args.getString(ARG_PARTNER_NAME, "");
            partnerType = args.getString(ARG_PARTNER_TYPE, "");
            prevBalance = args.getDouble(ARG_PREV_BALANCE, 0.0);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setCanceledOnTouchOutside(true);
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = SheetMultiPaymentBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (!(dialog instanceof BottomSheetDialog)) return;
        BottomSheetDialog bsDialog = (BottomSheetDialog) dialog;

        Window window = bsDialog.getWindow();
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.55f);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.setNavigationBarColor(ContextCompat.getColor(requireContext(), R.color.mp_sheet_bg));
            }
        }

        View bottomSheet = bsDialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (bottomSheet != null) {
            bottomSheet.setBackgroundColor(Color.TRANSPARENT);
            bottomSheet.setPadding(0, 0, 0, 0);

            int maxHeight = (int) (getResources().getDisplayMetrics().heightPixels * 0.86f);
            ViewGroup.LayoutParams lp = bottomSheet.getLayoutParams();
            if (lp != null) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                bottomSheet.setLayoutParams(lp);
            }

            BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
            behavior.setMaxHeight(maxHeight);
            behavior.setSkipCollapsed(true);
            behavior.setDraggable(true);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        salesViewModel = new ViewModelProvider(requireActivity()).get(SalesViewModel.class);

        final int baseFooterBottomPad = binding.llFooter.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootMultiPaymentSheet, (v, insets) -> {
            Insets navAndIme = insets.getInsets(WindowInsetsCompat.Type.navigationBars() | WindowInsetsCompat.Type.ime());
            if (binding != null) {
                binding.llFooter.setPadding(
                        binding.llFooter.getPaddingLeft(),
                        binding.llFooter.getPaddingTop(),
                        binding.llFooter.getPaddingRight(),
                        baseFooterBottomPad + navAndIme.bottom
                );
            }
            return insets;
        });

        setupHeaderAndSummary();

        binding.btnCloseSheet.setOnClickListener(v -> dismissAllowingStateLoss());
        binding.btnAddLeg.setOnClickListener(v -> {
            if (boxes.isEmpty()) {
                Toast.makeText(requireContext(), R.string.multi_payment_no_boxes, Toast.LENGTH_SHORT).show();
                return;
            }
            addLegRow(pickNextUnusedBox(), false);
        });
        binding.btnConfirmMultiPayment.setOnClickListener(v -> submitPayments());

        salesViewModel.getBoxes().observe(getViewLifecycleOwner(), list -> {
            boxes.clear();
            if (list != null) {
                for (Box b : list) {
                    if (b != null && !b.isDeleted) boxes.add(b);
                }
            }
            boxesLoaded = true;
            onReferenceDataChanged();
        });

        salesViewModel.getCurrencies().observe(getViewLifecycleOwner(), list -> {
            indexCurrencies(list);
            currenciesLoaded = true;
            onReferenceDataChanged();
        });

        // SalesViewModel.getCurrencies() already returns all active currencies
    }

    private void indexCurrencies(@Nullable List<Currency> list) {
        currencyById.clear();
        currencyByIdLower.clear();
        currencyByCodeUpper.clear();
        currencyBySymbol.clear();
        if (list == null) return;
        for (Currency c : list) {
            if (c == null) continue;
            if (c.id != null && !c.id.trim().isEmpty()) {
                String cleanId = c.id.trim();
                currencyById.put(cleanId, c);
                currencyByIdLower.put(cleanId.toLowerCase(Locale.US), c);
            }
            if (c.code != null && !c.code.trim().isEmpty()) {
                currencyByCodeUpper.put(c.code.trim().toUpperCase(Locale.US), c);
            }
            if (c.symbol != null && !c.symbol.trim().isEmpty()) {
                currencyBySymbol.put(c.symbol.trim(), c);
            }
        }
    }

    @Nullable
    private Currency resolveCurrencyForBox(@Nullable Box box) {
        if (box == null || box.currencyId == null || box.currencyId.trim().isEmpty()) {
            return null;
        }
        String key = box.currencyId.trim();
        Currency cur = currencyById.get(key);
        if (cur == null) cur = currencyByIdLower.get(key.toLowerCase(Locale.US));
        if (cur == null) cur = currencyByCodeUpper.get(key.toUpperCase(Locale.US));
        if (cur == null) cur = currencyBySymbol.get(key);
        return cur;
    }

    private void logDiagnosticsOnce() {
        if (diagLogged) return;
        diagLogged = true;
        Log.d(TAG, "Currencies loaded=" + currencyById.size() + " | Boxes loaded=" + boxes.size());
        for (Currency c : currencyById.values()) {
            Log.d(TAG, "CUR id=" + c.id + " code=" + c.code + " symbol=" + c.symbol
                    + " base=" + c.isBaseCurrency + " rate=" + c.exchangeRate);
        }
        for (Box b : boxes) {
            Currency resolved = resolveCurrencyForBox(b);
            Log.d(TAG, "BOX id=" + b.id + " name=" + b.name + " currencyId=" + b.currencyId
                    + " balance=" + b.balance
                    + " -> resolved=" + (resolved != null ? (resolved.code + "/" + resolved.symbol + "/base=" + resolved.isBaseCurrency) : "NULL"));
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        legRows.clear();
        binding = null;
    }

    private void setupHeaderAndSummary() {
        if (binding == null) return;
        int accentRes = isPurchase ? R.color.icon_purchases : R.color.primary_color;
        int pastelRes = isPurchase ? R.color.pastel_amber_bg : R.color.pastel_emerald_bg;
        int accentColor = ContextCompat.getColor(requireContext(), accentRes);

        binding.cardHeaderIcon.setCardBackgroundColor(ContextCompat.getColor(requireContext(), pastelRes));
        binding.ivHeaderIcon.setImageTintList(ColorStateList.valueOf(accentColor));
        binding.btnConfirmMultiPayment.setBackgroundTintList(ColorStateList.valueOf(accentColor));
        binding.tvSheetTitle.setText(isPurchase ? R.string.multi_payment_title_purchase : R.string.multi_payment_title_sales);

        String displayPartner = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : getString(isPurchase ? R.string.cash_supplier : R.string.cash_customer);
        binding.tvSheetSubtitle.setText(hasPartner
                ? getString(R.string.multi_payment_subtitle_partner, displayPartner, UIHelper.formatSmartAmount(prevBalance))
                : displayPartner);

        binding.tvInvoiceNet.setText(UIHelper.formatSmartAmount(invoiceNet));
        binding.rowProjectedBalance.setVisibility(hasPartner ? View.VISIBLE : View.GONE);
        recalculateTotals();
    }

    private void onReferenceDataChanged() {
        if (binding == null || !isAdded()) return;
        if (!boxesLoaded || !currenciesLoaded) return;

        logDiagnosticsOnce();

        if (boxes.isEmpty()) {
            binding.tvValidationError.setText(R.string.multi_payment_no_boxes);
            binding.tvValidationError.setVisibility(View.VISIBLE);
            binding.btnConfirmMultiPayment.setEnabled(false);
            binding.btnAddLeg.setEnabled(false);
            return;
        }
        binding.btnAddLeg.setEnabled(true);

        if (!initialLegAdded) {
            initialLegAdded = true;
            addLegRow(boxes.get(0), !hasPartner);
        } else {
            for (LegRow lr : legRows) {
                bindBoxDropdown(lr);
                applyBoxCurrencyToRow(lr, false);
            }
        }
        recalculateTotals();
    }

    @Nullable
    private Box pickNextUnusedBox() {
        if (boxes.isEmpty()) return null;
        for (Box candidate : boxes) {
            boolean used = false;
            for (LegRow lr : legRows) {
                if (lr.selectedBox != null && candidate.id.equals(lr.selectedBox.id)) {
                    used = true;
                    break;
                }
            }
            if (!used) return candidate;
        }
        return boxes.get(0);
    }

    private void addLegRow(@Nullable Box defaultBox, boolean autoFillRemaining) {
        if (binding == null || !isAdded()) return;
        ItemPaymentLegBinding rowBinding = ItemPaymentLegBinding.inflate(
                getLayoutInflater(), binding.llLegsContainer, false);

        LegRow lr = new LegRow();
        lr.rowBinding = rowBinding;
        lr.selectedBox = defaultBox != null ? defaultBox : (boxes.isEmpty() ? null : boxes.get(0));

        legRows.add(lr);
        binding.llLegsContainer.addView(rowBinding.getRoot());

        rowBinding.actBox.setDropDownBackgroundResource(R.color.mp_dropdown_bg);
        bindBoxDropdown(lr);
        applyBoxCurrencyToRow(lr, true);

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (updatingText) return;
                recalculateTotals();
            }
        };
        rowBinding.etForeignAmount.addTextChangedListener(watcher);
        rowBinding.etExchangeRate.addTextChangedListener(watcher);

        rowBinding.btnFillRemaining.setOnClickListener(v -> fillRemainingForRow(lr));
        rowBinding.btnRemoveLeg.setOnClickListener(v -> removeLegRow(lr));

        if (autoFillRemaining) {
            fillRemainingForRow(lr);
        }
        refreshLegHeaders();
        recalculateTotals();
    }

    private void removeLegRow(LegRow lr) {
        if (binding == null) return;
        if (!hasPartner && legRows.size() <= 1) {
            return;
        }
        if (hasPartner && legRows.size() <= 1) {
            updatingText = true;
            lr.rowBinding.etForeignAmount.setText("");
            updatingText = false;
            recalculateTotals();
            return;
        }
        legRows.remove(lr);
        binding.llLegsContainer.removeView(lr.rowBinding.getRoot());
        refreshLegHeaders();
        recalculateTotals();
    }

    private void refreshLegHeaders() {
        for (int i = 0; i < legRows.size(); i++) {
            LegRow lr = legRows.get(i);
            lr.rowBinding.tvLegTitle.setText(getString(R.string.multi_payment_leg_label_fmt, i + 1));
            boolean showRemove = hasPartner || legRows.size() > 1;
            lr.rowBinding.btnRemoveLeg.setVisibility(showRemove ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private String formatBoxLabel(@NonNull Box box) {
        Currency cur = resolveCurrencyForBox(box);
        String tag;
        if (cur != null) {
            String sym = getCurrencySymbol(cur);
            String code = (cur.code != null && !cur.code.trim().isEmpty()) ? cur.code.trim() : "";
            tag = (!code.isEmpty() && !code.equalsIgnoreCase(sym)) ? (sym + " - " + code) : sym;
        } else if (box.currencyId != null && !box.currencyId.trim().isEmpty()) {
            tag = "ID:" + box.currencyId.trim();
        } else {
            tag = getString(R.string.multi_payment_currency_missing);
        }
        return box.name + " (" + tag + ") • " + UIHelper.formatSmartAmount(box.balance);
    }

    private String getCurrencySymbol(@Nullable Currency cur) {
        if (cur == null) return "";
        if (cur.symbol != null && !cur.symbol.trim().isEmpty()) return cur.symbol.trim();
        if (cur.code != null && !cur.code.trim().isEmpty()) return cur.code.trim();
        return getString(R.string.default_currency_symbol);
    }

    private void bindBoxDropdown(LegRow lr) {
        if (!isAdded()) return;
        List<String> labels = new ArrayList<>();
        int selectedIndex = -1;
        for (int i = 0; i < boxes.size(); i++) {
            Box b = boxes.get(i);
            labels.add(formatBoxLabel(b));
            if (lr.selectedBox != null && b.id.equals(lr.selectedBox.id)) {
                selectedIndex = i;
            }
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels);
        lr.rowBinding.actBox.setAdapter(adapter);
        if (selectedIndex >= 0) {
            lr.selectedBox = boxes.get(selectedIndex);
            lr.rowBinding.actBox.setText(labels.get(selectedIndex), false);
        }
        lr.rowBinding.actBox.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < boxes.size()) {
                lr.selectedBox = boxes.get(position);
                applyBoxCurrencyToRow(lr, true);
                recalculateTotals();
            }
        });
    }

    private void applyBoxCurrencyToRow(LegRow lr, boolean resetRate) {
        Currency cur = resolveCurrencyForBox(lr.selectedBox);
        lr.currencyUnlinked = (cur == null);
        lr.isBase = (cur != null && cur.isBaseCurrency);

        if (cur != null) {
            lr.currencySymbol = getCurrencySymbol(cur);
            lr.rowBinding.tvCurrencyBadge.setText(lr.currencySymbol);
        } else {
            lr.currencySymbol = "";
            lr.rowBinding.tvCurrencyBadge.setText(R.string.multi_payment_currency_missing);
        }

        if (lr.selectedBox != null) {
            String balLabel = lr.currencySymbol.isEmpty()
                    ? UIHelper.formatSmartAmount(lr.selectedBox.balance)
                    : (UIHelper.formatSmartAmount(lr.selectedBox.balance) + " " + lr.currencySymbol);
            lr.rowBinding.tvBoxBalanceHint.setText(getString(R.string.box_balance_fmt, balLabel));
        } else {
            lr.rowBinding.tvBoxBalanceHint.setText("");
        }

        if (lr.isBase) {
            lr.rowBinding.etExchangeRate.setEnabled(false);
            lr.rowBinding.tilExchangeRate.setHelperText(getString(R.string.multi_payment_base_rate_locked));
            if (resetRate || lr.rowBinding.etExchangeRate.getText() == null || lr.rowBinding.etExchangeRate.getText().toString().trim().isEmpty()) {
                updatingText = true;
                lr.rowBinding.etExchangeRate.setText("1");
                updatingText = false;
            }
        } else {
            lr.rowBinding.etExchangeRate.setEnabled(true);
            lr.rowBinding.tilExchangeRate.setHelperText(
                    lr.currencyUnlinked ? getString(R.string.multi_payment_currency_missing_hint) : null
            );
            double defaultRate = (cur != null && cur.exchangeRate > 0.0) ? cur.exchangeRate : 1.0;
            if (resetRate || lr.rowBinding.etExchangeRate.getText() == null || lr.rowBinding.etExchangeRate.getText().toString().trim().isEmpty()) {
                updatingText = true;
                lr.rowBinding.etExchangeRate.setText(formatInputNumber(defaultRate));
                updatingText = false;
            }
        }
    }

    private void fillRemainingForRow(LegRow target) {
        double otherLocal = 0.0;
        for (LegRow lr : legRows) {
            if (lr == target) continue;
            double f = parseSafe(lr.rowBinding.etForeignAmount.getText() != null ? lr.rowBinding.etForeignAmount.getText().toString() : "");
            double r = lr.isBase ? 1.0 : parseSafe(lr.rowBinding.etExchangeRate.getText() != null ? lr.rowBinding.etExchangeRate.getText().toString() : "");
            if (f > 0.0 && r > 0.0) {
                otherLocal = round2(otherLocal + round2(f * r));
            }
        }
        double neededLocal = round2(Math.max(0.0, invoiceNet - otherLocal));
        double rate = target.isBase ? 1.0 : parseSafe(target.rowBinding.etExchangeRate.getText() != null ? target.rowBinding.etExchangeRate.getText().toString() : "");
        if (rate <= 0.0) {
            Toast.makeText(requireContext(), R.string.multi_payment_bad_rate_err, Toast.LENGTH_SHORT).show();
            return;
        }
        double foreignVal = target.isBase ? neededLocal : floor2(neededLocal / rate);
        updatingText = true;
        target.rowBinding.etForeignAmount.setText(foreignVal > 0.0 ? formatInputNumber(foreignVal) : "");
        updatingText = false;
        recalculateTotals();
    }

    private void recalculateTotals() {
        if (binding == null || !isAdded()) return;
        double totalPaidLocal = 0.0;
        int validCount = 0;
        String errorMsg = null;

        for (LegRow lr : legRows) {
            String fStr = lr.rowBinding.etForeignAmount.getText() != null ? lr.rowBinding.etForeignAmount.getText().toString().trim() : "";
            String rStr = lr.rowBinding.etExchangeRate.getText() != null ? lr.rowBinding.etExchangeRate.getText().toString().trim() : "";
            double f = parseSafe(fStr);
            double r = lr.isBase ? 1.0 : parseSafe(rStr);

            if (!fStr.isEmpty() && f < 0.0) {
                errorMsg = getString(R.string.multi_payment_empty_leg_err);
            }
            if (f > 0.0) {
                if (lr.selectedBox == null) {
                    errorMsg = getString(R.string.err_select_box);
                } else if (r <= 0.0 || !Double.isFinite(r)) {
                    errorMsg = getString(R.string.multi_payment_bad_rate_err);
                } else {
                    double legLocal = round2(f * r);
                    totalPaidLocal = round2(totalPaidLocal + legLocal);
                    validCount++;
                    lr.rowBinding.tvLegLocalEq.setText(getString(R.string.multi_payment_local_eq_fmt, UIHelper.formatSmartAmount(legLocal)));
                    continue;
                }
            }
            lr.rowBinding.tvLegLocalEq.setText(getString(R.string.multi_payment_local_eq_fmt, UIHelper.formatSmartAmount(0.0)));
        }

        double diff = round2(invoiceNet - totalPaidLocal);
        binding.tvTotalPaidLocal.setText(UIHelper.formatSmartAmount(totalPaidLocal));

        int creditColor = ContextCompat.getColor(requireContext(), R.color.credit_color);
        int debitColor = ContextCompat.getColor(requireContext(), R.color.debit_color);

        if (diff < -0.01) {
            binding.tvRemainingLabel.setText(R.string.multi_payment_overpaid_warning);
            binding.tvRemainingLocal.setText(UIHelper.formatSmartAmount(Math.abs(diff)));
            binding.tvRemainingLocal.setTextColor(debitColor);
        } else {
            binding.tvRemainingLabel.setText(R.string.multi_payment_remaining_due);
            binding.tvRemainingLocal.setText(UIHelper.formatSmartAmount(Math.max(0.0, diff)));
            binding.tvRemainingLocal.setTextColor(Math.abs(diff) <= 0.01 ? creditColor : debitColor);
        }

        if (hasPartner) {
            double sign = (isPurchase && "BOTH".equals(partnerType)) ? -1.0 : 1.0;
            double projected = prevBalance + sign * invoiceNet - sign * totalPaidLocal;
            binding.tvProjectedBalance.setText(UIHelper.formatSmartAmount(projected));
            binding.tvProjectedBalance.setTextColor(projected > 0.01 ? debitColor : creditColor);
        }

        if (errorMsg == null) {
            if (boxes.isEmpty()) {
                errorMsg = getString(R.string.multi_payment_no_boxes);
            } else if (!hasPartner && invoiceNet > 0.0 && (validCount == 0 || Math.abs(diff) > 0.01)) {
                errorMsg = getString(R.string.multi_payment_cash_exact_required);
            } else if (hasPartner && diff < -0.01) {
                errorMsg = getString(R.string.multi_payment_exceeds_net);
            }
        }

        if (errorMsg != null) {
            binding.tvValidationError.setText(errorMsg);
            binding.tvValidationError.setVisibility(View.VISIBLE);
            binding.btnConfirmMultiPayment.setEnabled(false);
        } else {
            binding.tvValidationError.setVisibility(View.GONE);
            binding.btnConfirmMultiPayment.setEnabled(true);
            binding.btnConfirmMultiPayment.setText((hasPartner && validCount == 0)
                    ? R.string.multi_payment_confirm_credit_zero
                    : R.string.multi_payment_confirm_post);
        }
    }

    private void submitPayments() {
        if (binding == null || confirmSubmitted) return;
        ArrayList<PaymentLeg> legs = new ArrayList<>();
        double totalLocal = 0.0;

        for (LegRow lr : legRows) {
            String fStr = lr.rowBinding.etForeignAmount.getText() != null ? lr.rowBinding.etForeignAmount.getText().toString().trim() : "";
            if (fStr.isEmpty()) continue;
            double f = parseSafe(fStr);
            if (f <= 0.0) continue;
            if (lr.selectedBox == null) {
                Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
                return;
            }
            double r = lr.isBase ? 1.0 : parseSafe(lr.rowBinding.etExchangeRate.getText() != null ? lr.rowBinding.etExchangeRate.getText().toString().trim() : "");
            if (r <= 0.0 || !Double.isFinite(r)) {
                Toast.makeText(requireContext(), R.string.multi_payment_bad_rate_err, Toast.LENGTH_SHORT).show();
                return;
            }
            PaymentLeg leg = new PaymentLeg(lr.selectedBox.id, round2(f), r, lr.currencySymbol);
            legs.add(leg);
            totalLocal = round2(totalLocal + leg.localEquivalent);
        }

        double diff = round2(invoiceNet - totalLocal);
        if (!hasPartner && invoiceNet > 0.0 && (legs.isEmpty() || Math.abs(diff) > 0.01)) {
            Toast.makeText(requireContext(), R.string.multi_payment_cash_exact_required, Toast.LENGTH_SHORT).show();
            return;
        }
        if (hasPartner && diff < -0.01) {
            Toast.makeText(requireContext(), R.string.multi_payment_exceeds_net, Toast.LENGTH_SHORT).show();
            return;
        }

        String note = binding.etNote.getText() != null ? binding.etNote.getText().toString().trim() : "";
        Bundle result = new Bundle();
        result.putString("invoice_id", invoiceId);
        result.putSerializable("legs", legs);
        result.putString("note", note);

        confirmSubmitted = true;
        getParentFragmentManager().setFragmentResult("REQ_MULTI_PAYMENT_" + invoiceId, result);
        dismissAllowingStateLoss();
    }

    private double parseSafe(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return NumericInputHelper.parseDouble(raw.trim(), 0.0);
        } catch (Exception e) {
            return 0.0;
        }
    }

    private static String formatInputNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-6) {
            return String.format(Locale.US, "%d", Math.round(value));
        }
        return String.format(Locale.US, "%.2f", value);
    }

    private static double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }

    private static double floor2(double val) {
        return Math.floor(val * 100.0 + 1e-9) / 100.0;
    }
}
