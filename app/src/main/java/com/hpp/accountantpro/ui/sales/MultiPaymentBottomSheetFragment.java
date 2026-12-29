package com.hpp.accountantpro.ui.sales;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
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
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MultiPaymentBottomSheetFragment extends BottomSheetDialogFragment {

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
    private final List<Currency> currencies = new ArrayList<>();
    private final List<BoxCurrencyOption> boxCurrencyOptions = new ArrayList<>();
    private final List<LegRow> legRows = new ArrayList<>();

    private boolean boxesLoaded = false;
    private boolean currenciesLoaded = false;
    private boolean initialLegAdded = false;
    private boolean updatingText = false;
    private boolean confirmSubmitted = false;
    private boolean returnChangeInCash = true;

    private static final class BoxCurrencyOption {
        @NonNull final Box box;
        @Nullable final Currency currency;
        @Nullable final String currencyId;
        final boolean isBase;
        final boolean isBoxNativeCurrency;
        @NonNull final String symbol;
        @NonNull final String label;

        BoxCurrencyOption(@NonNull Box box,
                          @Nullable Currency currency,
                          @Nullable String currencyId,
                          boolean isBase,
                          boolean isBoxNativeCurrency,
                          @NonNull String symbol,
                          @NonNull String label) {
            this.box = box;
            this.currency = currency;
            this.currencyId = currencyId;
            this.isBase = isBase;
            this.isBoxNativeCurrency = isBoxNativeCurrency;
            this.symbol = symbol;
            this.label = label;
        }

        String key() {
            return box.id + "|" + (currencyId != null ? currencyId : "");
        }
    }

    private static final class LegRow {
        ItemPaymentLegBinding rowBinding;
        @Nullable BoxCurrencyOption selectedOption;
        boolean isBase = true;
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
            com.hpp.accountantpro.ui.base.SurfaceSheet.applySurface(bottomSheet);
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
            Insets nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            boolean imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            int extraBottom = imeVisible ? 0 : nav.bottom;
            if (binding != null) {
                binding.llFooter.setPadding(
                        binding.llFooter.getPaddingLeft(),
                        binding.llFooter.getPaddingTop(),
                        binding.llFooter.getPaddingRight(),
                        baseFooterBottomPad + extraBottom
                );
            }
            return insets;
        });

        setupHeaderAndSummary();
        setupOverpaymentToggle();

        binding.btnCloseSheet.setOnClickListener(v -> dismissAllowingStateLoss());
        binding.btnAddLeg.setOnClickListener(v -> {
            if (boxCurrencyOptions.isEmpty()) {
                Toast.makeText(requireContext(), R.string.multi_payment_no_boxes, Toast.LENGTH_SHORT).show();
                return;
            }
            addLegRow(pickNextUnusedOption(), false);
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
            currencies.clear();
            if (list != null) {
                for (Currency c : list) {
                    if (c != null && !c.isDeleted) currencies.add(c);
                }
            }
            currenciesLoaded = true;
            onReferenceDataChanged();
        });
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
        boolean showPartnerBal = hasPartner && PrefsManager.getInstance(requireContext())
                .getBoolean(PrefsManager.KEY_SHOW_CURRENT_BALANCE, true);
        binding.tvSheetSubtitle.setText(showPartnerBal
                ? getString(R.string.multi_payment_subtitle_partner, displayPartner, UIHelper.formatSmartAmount(prevBalance))
                : displayPartner);

        binding.tvInvoiceNet.setText(UIHelper.formatSmartAmount(invoiceNet));
        binding.rowProjectedBalance.setVisibility(showPartnerBal ? View.VISIBLE : View.GONE);
        recalculateTotals();
    }

    private void setupOverpaymentToggle() {
        if (binding == null) return;
        binding.btnChangeCash.setText(isPurchase
                ? R.string.multi_payment_change_cash_btn_purchase
                : R.string.multi_payment_change_cash_btn_sales);
        binding.btnCreditPartner.setText(isPurchase
                ? R.string.multi_payment_credit_partner_btn_purchase
                : R.string.multi_payment_credit_partner_btn_sales);

        binding.tgOverpaymentMode.check(R.id.btnChangeCash);
        returnChangeInCash = true;
        updateOverpaymentToggleStyle();

        binding.tgOverpaymentMode.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            returnChangeInCash = (checkedId == R.id.btnChangeCash);
            updateOverpaymentToggleStyle();
            recalculateTotals();
        });
    }

    private void updateOverpaymentToggleStyle() {
        if (binding == null || !isAdded()) return;
        int accentRes = isPurchase ? R.color.icon_purchases : R.color.primary_color;
        int accent = ContextCompat.getColor(requireContext(), accentRes);
        ColorStateList accentList = ColorStateList.valueOf(accent);
        ColorStateList transparent = ColorStateList.valueOf(Color.TRANSPARENT);
        int white = Color.WHITE;

        binding.btnChangeCash.setStrokeColor(accentList);
        binding.btnCreditPartner.setStrokeColor(accentList);
        if (returnChangeInCash) {
            binding.btnChangeCash.setBackgroundTintList(accentList);
            binding.btnChangeCash.setTextColor(white);
            binding.btnCreditPartner.setBackgroundTintList(transparent);
            binding.btnCreditPartner.setTextColor(accent);
        } else {
            binding.btnCreditPartner.setBackgroundTintList(accentList);
            binding.btnCreditPartner.setTextColor(white);
            binding.btnChangeCash.setBackgroundTintList(transparent);
            binding.btnChangeCash.setTextColor(accent);
        }
    }

    private void rebuildBoxCurrencyOptions() {
        boxCurrencyOptions.clear();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Box b : boxes) {
            if (b == null || b.id == null) continue;
            if (!currencies.isEmpty()) {
                for (Currency c : currencies) {
                    if (c == null) continue;
                    if (!seen.add(b.id + "/" + c.id)) continue;
                    String sym = getCurrencySymbol(c);
                    String code = (c.code != null && !c.code.trim().isEmpty()) ? c.code.trim() : "";
                    String tag = (!code.isEmpty() && !code.equalsIgnoreCase(sym)) ? (sym + " - " + code) : sym;
                    boolean isBoxNative = (b.currencyId != null && c.id != null && b.currencyId.trim().equals(c.id.trim()));
                    String label = isBoxNative
                            ? (b.name + " (" + tag + ") • " + UIHelper.formatSmartAmount(b.balance))
                            : (b.name + " (" + tag + ")");
                    boxCurrencyOptions.add(new BoxCurrencyOption(b, c, c.id, c.isBaseCurrency, isBoxNative, sym, label));
                }
            } else {
                String fallbackSym = getString(R.string.default_currency_symbol);
                String label = b.name + " (" + fallbackSym + ") • " + UIHelper.formatSmartAmount(b.balance);
                boxCurrencyOptions.add(new BoxCurrencyOption(b, null, b.currencyId, true, true, fallbackSym, label));
            }
        }
    }

    private void onReferenceDataChanged() {
        if (binding == null || !isAdded()) return;
        if (!boxesLoaded || !currenciesLoaded) return;

        rebuildBoxCurrencyOptions();

        if (boxCurrencyOptions.isEmpty()) {
            binding.tvValidationError.setText(R.string.multi_payment_no_boxes);
            binding.tvValidationError.setVisibility(View.VISIBLE);
            binding.btnConfirmMultiPayment.setEnabled(false);
            binding.btnAddLeg.setEnabled(false);
            return;
        }
        binding.btnAddLeg.setEnabled(true);

        if (!initialLegAdded) {
            initialLegAdded = true;
            addLegRow(pickDefaultInitialOption(), !hasPartner);
        } else {
            for (LegRow lr : legRows) {
                bindBoxDropdown(lr);
                applyOptionCurrencyToRow(lr, false);
            }
        }
        recalculateTotals();
    }

    @Nullable
    private BoxCurrencyOption pickDefaultInitialOption() {
        if (boxCurrencyOptions.isEmpty()) return null;
        for (BoxCurrencyOption opt : boxCurrencyOptions) {
            if (opt.isBase && opt.isBoxNativeCurrency) return opt;
        }
        for (BoxCurrencyOption opt : boxCurrencyOptions) {
            if (opt.isBase) return opt;
        }
        return boxCurrencyOptions.get(0);
    }

    @Nullable
    private BoxCurrencyOption pickNextUnusedOption() {
        if (boxCurrencyOptions.isEmpty()) return null;
        for (BoxCurrencyOption candidate : boxCurrencyOptions) {
            boolean used = false;
            for (LegRow lr : legRows) {
                if (lr.selectedOption != null && candidate.key().equals(lr.selectedOption.key())) {
                    used = true;
                    break;
                }
            }
            if (!used) return candidate;
        }
        return boxCurrencyOptions.get(0);
    }

    private void addLegRow(@Nullable BoxCurrencyOption defaultOption, boolean autoFillRemaining) {
        if (binding == null || !isAdded()) return;
        ItemPaymentLegBinding rowBinding = ItemPaymentLegBinding.inflate(
                getLayoutInflater(), binding.llLegsContainer, false);

        LegRow lr = new LegRow();
        lr.rowBinding = rowBinding;
        lr.selectedOption = defaultOption != null ? defaultOption : (boxCurrencyOptions.isEmpty() ? null : boxCurrencyOptions.get(0));

        legRows.add(lr);
        binding.llLegsContainer.addView(rowBinding.getRoot());

        rowBinding.actBox.setDropDownBackgroundResource(R.color.mp_dropdown_bg);
        bindBoxDropdown(lr);
        applyOptionCurrencyToRow(lr, true);

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (updatingText) return;
                updateRateWarningHint(lr);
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
        if (!hasPartner && legRows.size() <= 1) return;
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

    private String getCurrencySymbol(@Nullable Currency cur) {
        if (cur == null) return getString(R.string.default_currency_symbol);
        if (cur.symbol != null && !cur.symbol.trim().isEmpty()) return cur.symbol.trim();
        if (cur.code != null && !cur.code.trim().isEmpty()) return cur.code.trim();
        return getString(R.string.default_currency_symbol);
    }

    private String getBaseCurrencySymbol() {
        for (Currency c : currencies) {
            if (c != null && c.isBaseCurrency) return getCurrencySymbol(c);
        }
        return getString(R.string.default_currency_symbol);
    }

    private String getPrimaryBoxName() {
        for (LegRow lr : legRows) {
            if (lr.selectedOption == null || lr.rowBinding == null) continue;
            String rawAmt = lr.rowBinding.etForeignAmount.getText() != null
                    ? lr.rowBinding.etForeignAmount.getText().toString() : "";
            double f = parseStrict(rawAmt);
            if (Double.isFinite(f) && f > 0.0) {
                return lr.selectedOption.box.name;
            }
        }
        for (BoxCurrencyOption opt : boxCurrencyOptions) {
            if (opt.isBase && opt.isBoxNativeCurrency) return opt.box.name;
        }
        if (!legRows.isEmpty() && legRows.get(0).selectedOption != null) {
            return legRows.get(0).selectedOption.box.name;
        }
        if (!boxes.isEmpty()) return boxes.get(0).name;
        return "";
    }

    private void bindBoxDropdown(LegRow lr) {
        if (!isAdded()) return;
        List<String> labels = new ArrayList<>();
        int selectedIndex = -1;
        String currentKey = lr.selectedOption != null ? lr.selectedOption.key() : null;
        for (int i = 0; i < boxCurrencyOptions.size(); i++) {
            BoxCurrencyOption opt = boxCurrencyOptions.get(i);
            labels.add(opt.label);
            if (currentKey != null && currentKey.equals(opt.key())) {
                selectedIndex = i;
            }
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels);
        lr.rowBinding.actBox.setAdapter(adapter);
        if (selectedIndex >= 0) {
            lr.selectedOption = boxCurrencyOptions.get(selectedIndex);
            lr.rowBinding.actBox.setText(labels.get(selectedIndex), false);
        } else if (!boxCurrencyOptions.isEmpty()) {
            lr.selectedOption = boxCurrencyOptions.get(0);
            lr.rowBinding.actBox.setText(labels.get(0), false);
        }
        lr.rowBinding.actBox.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < boxCurrencyOptions.size()) {
                lr.selectedOption = boxCurrencyOptions.get(position);
                applyOptionCurrencyToRow(lr, true);
                recalculateTotals();
            }
        });
    }

    private void applyOptionCurrencyToRow(LegRow lr, boolean resetRate) {
        BoxCurrencyOption opt = lr.selectedOption;
        if (opt == null) return;

        lr.isBase = opt.isBase;
        lr.currencySymbol = opt.symbol;
        lr.rowBinding.tvCurrencyBadge.setText(lr.currencySymbol);

        // P1-3: رصيد الصندوق يُعرض دائماً برمز عملة الصندوق الأصلية لا برمز عملة الدفع
        String boxNativeSymbol = null;
        for (BoxCurrencyOption o : boxCurrencyOptions) {
            if (opt.box != null && o.box != null && opt.box.id != null
                    && opt.box.id.equals(o.box.id) && o.isBoxNativeCurrency && o.symbol != null) {
                boxNativeSymbol = o.symbol; break;
            }
        }
        String balSym = (boxNativeSymbol != null && !boxNativeSymbol.isEmpty()) ? boxNativeSymbol
                : (opt.isBase ? getBaseCurrencySymbol() : "");
        String balLabel = UIHelper.formatSmartAmount(opt.box.balance) + (balSym.isEmpty() ? "" : " " + balSym);
        lr.rowBinding.tvBoxBalanceHint.setText(getString(R.string.box_balance_fmt, balLabel));

        if (lr.isBase) {
            lr.rowBinding.etExchangeRate.setEnabled(false);
            lr.rowBinding.tilExchangeRate.setHelperText(getString(R.string.multi_payment_base_rate_locked));
            if (resetRate || lr.rowBinding.etExchangeRate.getText() == null || lr.rowBinding.etExchangeRate.getText().toString().trim().isEmpty()) {
                updatingText = true;
                lr.rowBinding.etExchangeRate.setText("1");
                updatingText = false;
            }
        } else {
            boolean locked = com.hpp.accountantpro.utils.DrawerPolicy.dedicated(
                    com.hpp.accountantpro.utils.SessionManager.getInstance(requireContext()).getCurrentUser());
            lr.rowBinding.etExchangeRate.setEnabled(!locked);
            if (locked) resetRate = true;
            if (resetRate || lr.rowBinding.etExchangeRate.getText() == null || lr.rowBinding.etExchangeRate.getText().toString().trim().isEmpty()) {
                updatingText = true;
                if (opt.currency != null && opt.currency.exchangeRate > 0.0) {
                    lr.rowBinding.etExchangeRate.setText(formatInputNumber(opt.currency.exchangeRate));
                } else {
                    lr.rowBinding.etExchangeRate.setText("");
                }
                updatingText = false;
            }
            updateRateWarningHint(lr);
        }
    }

    private void updateRateWarningHint(LegRow lr) {
        if (!isAdded() || lr.isBase) return;
        double r = parseSafe(lr.rowBinding.etExchangeRate.getText() != null ? lr.rowBinding.etExchangeRate.getText().toString() : "");
        if (Math.abs(r - 1.0) < 0.0001) {
            lr.rowBinding.tilExchangeRate.setHelperText(getString(R.string.multi_payment_rate_one_warn));
        } else {
            lr.rowBinding.tilExchangeRate.setHelperText(null);
        }
    }

    private void fillRemainingForRow(LegRow target) {
        double otherLocal = 0.0;
        for (LegRow lr : legRows) {
            if (lr == target) continue;
            double f = parseStrict(lr.rowBinding.etForeignAmount.getText() != null ? lr.rowBinding.etForeignAmount.getText().toString() : "");
            double r = lr.isBase ? 1.0 : parseStrict(lr.rowBinding.etExchangeRate.getText() != null ? lr.rowBinding.etExchangeRate.getText().toString() : "");
            if (Double.isFinite(f) && f > 0.0 && Double.isFinite(r) && r > 0.0) {
                otherLocal = round2(otherLocal + round2(round2(f) * r));
            }
        }
        double neededLocal = round2(Math.max(0.0, invoiceNet - otherLocal));
        double rate = target.isBase ? 1.0 : parseStrict(target.rowBinding.etExchangeRate.getText() != null ? target.rowBinding.etExchangeRate.getText().toString() : "");
        if (!Double.isFinite(rate) || rate <= 0.0) {
            Toast.makeText(requireContext(), R.string.multi_payment_bad_rate_err, Toast.LENGTH_SHORT).show();
            return;
        }
        double foreignVal;
        if (target.isBase) {
            foreignVal = neededLocal;
        } else {
            double raw = neededLocal / rate;
            double floor2 = Math.floor((raw + 1e-9) * 100.0) / 100.0;
            double ceil2 = Math.ceil((raw - 1e-9) * 100.0) / 100.0;
            double floorLocal = round2(floor2 * rate);
            double ceilLocal = round2(ceil2 * rate);
            if (!hasPartner && floorLocal < neededLocal - 0.01) {
                foreignVal = ceil2;
            } else {
                foreignVal = Math.abs(floorLocal - neededLocal) <= Math.abs(ceilLocal - neededLocal) ? floor2 : ceil2;
            }
        }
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
            double f = parseStrict(fStr);
            double r = lr.isBase ? 1.0 : parseStrict(rStr);

            if (!fStr.isEmpty() && (!Double.isFinite(f) || f < 0.0)) {
                errorMsg = getString(R.string.multi_payment_empty_leg_err);
            } else if (Double.isFinite(f) && f > 0.0) {
                if (lr.selectedOption == null) {
                    errorMsg = getString(R.string.err_select_box);
                } else if (!Double.isFinite(r) || r <= 0.0) {
                    errorMsg = getString(R.string.multi_payment_bad_rate_err);
                } else {
                    double legLocal = round2(round2(f) * r);
                    totalPaidLocal = round2(totalPaidLocal + legLocal);
                    validCount++;
                    lr.rowBinding.tvLegLocalEq.setText(getString(R.string.multi_payment_local_eq_fmt, UIHelper.formatSmartAmount(legLocal)));
                    continue;
                }
            }
            lr.rowBinding.tvLegLocalEq.setText(getString(R.string.multi_payment_local_eq_fmt, UIHelper.formatSmartAmount(0.0)));
        }

        double diff = round2(invoiceNet - totalPaidLocal);
        boolean isOverpaid = diff < -0.01;
        double changeLocal = isOverpaid ? Math.abs(diff) : 0.0;
        boolean effectiveReturnChange = !hasPartner || returnChangeInCash;
        String baseSym = getBaseCurrencySymbol();

        binding.tvTotalPaidLocal.setText(UIHelper.formatSmartAmount(totalPaidLocal));

        int creditColor = ContextCompat.getColor(requireContext(), R.color.credit_color);
        int debitColor = ContextCompat.getColor(requireContext(), R.color.debit_color);
        int primaryColor = ContextCompat.getColor(requireContext(), isPurchase ? R.color.icon_purchases : R.color.primary_color);

        if (isOverpaid) {
            binding.tvRemainingLabel.setText(isPurchase
                    ? R.string.multi_payment_overpaid_change_purchase
                    : R.string.multi_payment_overpaid_change_sales);
            binding.tvRemainingLocal.setText(UIHelper.formatSmartAmount(changeLocal) + " " + baseSym);
            binding.tvRemainingLocal.setTextColor(primaryColor);

            binding.llOverpaymentResolution.setVisibility(View.VISIBLE);
            binding.tgOverpaymentMode.setVisibility(hasPartner ? View.VISIBLE : View.GONE);
            if (!hasPartner) {
                binding.tvCashChangeAutoNote.setVisibility(View.VISIBLE);
                binding.tvCashChangeAutoNote.setText(getString(
                        isPurchase ? R.string.multi_payment_cash_change_auto_note_purchase : R.string.multi_payment_cash_change_auto_note_sales,
                        getPrimaryBoxName(),
                        UIHelper.formatSmartAmount(changeLocal) + " " + baseSym
                ));
            } else {
                binding.tvCashChangeAutoNote.setVisibility(View.GONE);
            }

            double netBoxDelta = effectiveReturnChange ? round2(totalPaidLocal - changeLocal) : totalPaidLocal;
            String impactVal = (isPurchase ? "-" : "+") + UIHelper.formatSmartAmount(netBoxDelta) + " " + baseSym;
            binding.tvNetBoxImpact.setText(getString(R.string.multi_payment_net_box_impact_fmt, getPrimaryBoxName(), impactVal));
        } else {
            binding.tvRemainingLabel.setText(R.string.multi_payment_remaining_due);
            binding.tvRemainingLocal.setText(UIHelper.formatSmartAmount(Math.max(0.0, diff)));
            binding.tvRemainingLocal.setTextColor(Math.abs(diff) <= 0.01 ? creditColor : debitColor);
            binding.llOverpaymentResolution.setVisibility(View.GONE);
        }

        if (hasPartner) {
            double effectiveSettled = (isOverpaid && effectiveReturnChange) ? invoiceNet : totalPaidLocal;
            double sign = (isPurchase && "BOTH".equals(partnerType)) ? -1.0 : 1.0;
            double projected = round2(prevBalance + sign * invoiceNet - sign * effectiveSettled);
            binding.tvProjectedBalance.setText(UIHelper.formatSmartAmount(projected));
            binding.tvProjectedBalance.setTextColor(projected > 0.01 ? debitColor : creditColor);
        }

        if (errorMsg == null) {
            if (boxCurrencyOptions.isEmpty()) {
                errorMsg = getString(R.string.multi_payment_no_boxes);
            } else if (!hasPartner && invoiceNet > 0.0 && (validCount == 0 || diff > 0.01)) {
                errorMsg = getString(R.string.multi_payment_cash_exact_required);
            }
        }

        if (errorMsg != null) {
            binding.tvValidationError.setText(errorMsg);
            binding.tvValidationError.setVisibility(View.VISIBLE);
            binding.btnConfirmMultiPayment.setEnabled(false);
        } else {
            binding.tvValidationError.setVisibility(View.GONE);
            binding.btnConfirmMultiPayment.setEnabled(true);
            if (hasPartner && validCount == 0) {
                binding.btnConfirmMultiPayment.setText(R.string.multi_payment_confirm_credit_zero);
            } else if (isOverpaid && effectiveReturnChange) {
                binding.btnConfirmMultiPayment.setText(getString(
                        R.string.multi_payment_confirm_with_change_fmt,
                        UIHelper.formatSmartAmount(changeLocal) + " " + baseSym
                ));
            } else {
                binding.btnConfirmMultiPayment.setText(R.string.multi_payment_confirm_post);
            }
        }
    }

    private void submitPayments() {
        if (binding == null || confirmSubmitted) return;
        ArrayList<PaymentLeg> legs = new ArrayList<>();
        double totalLocal = 0.0;

        for (LegRow lr : legRows) {
            String fStr = lr.rowBinding.etForeignAmount.getText() != null ? lr.rowBinding.etForeignAmount.getText().toString().trim() : "";
            if (fStr.isEmpty()) continue;
            double f = parseStrict(fStr);
            if (!Double.isFinite(f) || f < 0.0) {
                Toast.makeText(requireContext(), R.string.multi_payment_empty_leg_err, Toast.LENGTH_SHORT).show();
                return;
            }
            if (f == 0.0) continue;
            if (lr.selectedOption == null) {
                Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
                return;
            }
            double r = lr.isBase ? 1.0 : parseStrict(lr.rowBinding.etExchangeRate.getText() != null ? lr.rowBinding.etExchangeRate.getText().toString().trim() : "");
            if (!Double.isFinite(r) || r <= 0.0) {
                Toast.makeText(requireContext(), R.string.multi_payment_bad_rate_err, Toast.LENGTH_SHORT).show();
                return;
            }
            PaymentLeg leg = new PaymentLeg(
                    lr.selectedOption.box.id,
                    lr.selectedOption.currencyId,
                    round2(f),
                    r,
                    lr.currencySymbol
            );
            legs.add(leg);
            totalLocal = round2(totalLocal + leg.localEquivalent);
        }

        double diff = round2(invoiceNet - totalLocal);
        if (!hasPartner && invoiceNet > 0.0 && (legs.isEmpty() || diff > 0.01)) {
            Toast.makeText(requireContext(), R.string.multi_payment_cash_exact_required, Toast.LENGTH_SHORT).show();
            return;
        }

        String note = binding.etNote.getText() != null ? binding.etNote.getText().toString().trim() : "";
        Bundle result = new Bundle();
        result.putString("invoice_id", invoiceId);
        result.putSerializable("legs", legs);
        result.putString("note", note);
        result.putBoolean("return_change_in_cash", !hasPartner || returnChangeInCash);

        confirmSubmitted = true;
        getParentFragmentManager().setFragmentResult("REQ_MULTI_PAYMENT_" + invoiceId, result);
        dismissAllowingStateLoss();
    }

    private double parseSafe(String raw) {
        double v = parseStrict(raw);
        return Double.isFinite(v) ? v : 0.0;
    }

    private double parseStrict(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return NumericInputHelper.parseDouble(raw.trim(), Double.NaN);
        } catch (Exception e) {
            return Double.NaN;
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
}
