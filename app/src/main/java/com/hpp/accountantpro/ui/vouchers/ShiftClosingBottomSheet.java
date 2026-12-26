package com.hpp.accountantpro.ui.vouchers;
import com.hpp.accountantpro.utils.AppExecutors;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.accounting.AccountingEngine;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.DashboardDao;
import com.hpp.accountantpro.data.dao.ReportsDao;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.PdfReportManager;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.ShiftClosingHelper;
import com.hpp.accountantpro.utils.ThermalPrinterManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

import com.hpp.accountantpro.data.entities.Voucher;
import java.util.LinkedHashMap;
import java.util.Map;
import com.hpp.accountantpro.utils.InvoicePaymentDisplayHelper;
import java.util.HashMap;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.enums.InvoiceType;
/**
 * شيت إغلاق الوردية ومطابقة الصندوق اليومي (Z-Report — Sheet-First).
 * يعرض ملخص حركة الوردية (مبيعات نقدية/آجلة، مرتجعات، مشتريات، قبض وصرف)،
 * يقارن الرصيد الدفتري بالنقد الفعلي المعدود مع خيار ترحيل قيد تسوية العجز/الزيادة،
 * ويتيح طباعة تقرير Z-Report حرارياً أو PDF أو مشاركته مباشرة.
 */
public class ShiftClosingBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnShiftClosedListener {
        void onShiftClosed();
    }

    private OnShiftClosedListener listener;
    private AppDatabase db;
    private PrefsManager prefs;
    private User currentUser;

    private AutoCompleteTextView actShiftBox;
    private TextView tvShiftPeriod, tvShiftSalesTotal, tvShiftSalesBreakdown;
    private TextView tvShiftReturnsTotal, tvShiftPurchasesTotal, tvShiftReceipts, tvShiftPayments;
    private TextView tvShiftChangeReturned, tvShiftForeignReceipts, tvShiftCreditedToAccount;
    private TextView tvExpectedBookCash, tvVarianceStatus, tvVarianceAmount;
    private MaterialCardView cardVarianceBanner;
    private TextInputEditText etActualCountedCash, etShiftNotes;
    private MaterialSwitch switchPostVarianceAdjustment;
    private MaterialButton btnMatchExpected, btnConfirmCloseShift, btnPrintZReport, btnShareZReport;

    private List<Box> boxesCache = new ArrayList<>();
    private final java.util.Map<String, Currency> currencyMap = new java.util.HashMap<>();
    private Box selectedBox;

    private long shiftStartMillis;
    private long shiftEndMillis;
    private int salesCount;
    private double totalSales, cashSales, creditSales;
    private int returnsCount;
    private double salesReturns, purchasesTotal, receiptsTotal, paymentsTotal;
    private double expectedBookBalance;
    private final Map<Currency,TextInputEditText> foreignCounts = new LinkedHashMap<>();
    private android.widget.LinearLayout countCurrencies;
    private android.widget.TextView countEquivalent;
    private boolean scopedShift;
    private String openingDetail = "";
    private String lastClosingRef = "";
    private boolean shiftAlreadyClosed = false;
    private List<Voucher> shiftVouchersCache = new ArrayList<>();
    private double shiftChangeReturnedTotal = 0.0;
    private double shiftCreditedToAccountTotal = 0.0;
    private String shiftForeignReceiptsSummary = "-";

    public static ShiftClosingBottomSheet newInstance() {
        return new ShiftClosingBottomSheet();
    }

    public void setOnShiftClosedListener(@Nullable OnShiftClosedListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_shift_closing;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        db = AppDatabase.getDatabase(requireContext());
        prefs = PrefsManager.getInstance(requireContext());
        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();

        actShiftBox = view.findViewById(R.id.actShiftBox);
        tvShiftPeriod = view.findViewById(R.id.tvShiftPeriod);
        tvShiftSalesTotal = view.findViewById(R.id.tvShiftSalesTotal);
        tvShiftSalesBreakdown = view.findViewById(R.id.tvShiftSalesBreakdown);
        tvShiftReturnsTotal = view.findViewById(R.id.tvShiftReturnsTotal);
        tvShiftPurchasesTotal = view.findViewById(R.id.tvShiftPurchasesTotal);
        tvShiftReceipts = view.findViewById(R.id.tvShiftReceipts);
        tvShiftPayments = view.findViewById(R.id.tvShiftPayments);
        tvShiftChangeReturned = view.findViewById(R.id.tvShiftChangeReturned);
        tvShiftForeignReceipts = view.findViewById(R.id.tvShiftForeignReceipts);
        tvShiftCreditedToAccount = view.findViewById(R.id.tvShiftCreditedToAccount);
        tvExpectedBookCash = view.findViewById(R.id.tvExpectedBookCash);
        tvVarianceStatus = view.findViewById(R.id.tvVarianceStatus);
        tvVarianceAmount = view.findViewById(R.id.tvVarianceAmount);
        cardVarianceBanner = view.findViewById(R.id.cardVarianceBanner);
        etActualCountedCash = view.findViewById(R.id.etActualCountedCash);
        etShiftNotes = view.findViewById(R.id.etShiftNotes);
        switchPostVarianceAdjustment = view.findViewById(R.id.switchPostVarianceAdjustment);
        btnMatchExpected = view.findViewById(R.id.btnMatchExpected);
        btnConfirmCloseShift = view.findViewById(R.id.btnConfirmCloseShift);
        btnPrintZReport = view.findViewById(R.id.btnPrintZReport);
        btnShareZReport = view.findViewById(R.id.btnShareZReport);

        view.findViewById(R.id.btnCloseShiftSheet).setOnClickListener(v -> dismiss());

        countCurrencies = view.findViewById(R.id.countCurrencies);
        countEquivalent = view.findViewById(R.id.countEquivalent);
        btnMatchExpected.setOnClickListener(v -> {
            for (var input : foreignCounts.values()) input.setText("0");
            etActualCountedCash.setText(String.format(Locale.US, "%.2f", expectedBookBalance));
            recalculateVariance();
        });

        etActualCountedCash.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { recalculateVariance(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        btnConfirmCloseShift.setOnClickListener(v -> executeShiftClosing());
        btnPrintZReport.setOnClickListener(v -> printZReport());
        btnShareZReport.setOnClickListener(v -> shareZReport());

        loadShiftData();
    }

    private void loadShiftData() {
        shiftEndMillis = System.currentTimeMillis();
        Calendar todayStart = Calendar.getInstance();
        todayStart.set(Calendar.HOUR_OF_DAY, 0);
        todayStart.set(Calendar.MINUTE, 0);
        todayStart.set(Calendar.SECOND, 0);
        todayStart.set(Calendar.MILLISECOND, 0);
        long lastClose = prefs.getLong(PrefsManager.KEY_LAST_SHIFT_CLOSE_TIME, 0L);
        shiftStartMillis = (lastClose > todayStart.getTimeInMillis() && lastClose < shiftEndMillis)
                ? lastClose : todayStart.getTimeInMillis();

        SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.US);
        tvShiftPeriod.setText(getString(R.string.shift_period_fmt,
                timeFmt.format(new Date(shiftStartMillis)),
                timeFmt.format(new Date(shiftEndMillis))));

        final android.content.Context shiftDataCtx = requireContext().getApplicationContext();
        AppExecutors.get().io().execute(() -> {
            DashboardDao dDao = db.dashboardDao();
            List<Box> boxes = db.boxDao().getAllActiveBoxesSync();
            List<Currency> currencies = db.currencyDao().getAllActiveCurrenciesSync();
            var open = currentUser == null ? null : db.shiftDao().getOpenShiftForUserSync(currentUser.id);
            if (open == null && currentUser != null && currentUser.requireShiftOpening) {
                if (getActivity() != null) requireActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    Toast.makeText(requireContext(), "لا توجد وردية مفتوحة", Toast.LENGTH_LONG).show();
                    dismiss();
                });
                return;
            }
            double[] totals = new double[9];
            List<Voucher> periodVouchers = new ArrayList<>();
            if (open != null) {
                shiftStartMillis = open.openedAt;
                boxes.removeIf(b -> !open.boxId.equals(b.id));
                for (InvoiceHeader h : db.shiftDao().invoices(open.id)) {
                    if ("SALES".equals(h.type)) {
                        totals[0]++; totals[1] += h.netAmount; totals[2] += h.paidAmount; totals[3] += h.remainingAmount;
                    } else if ("SALES_RETURN".equals(h.type)) {
                        totals[4]++; totals[5] += h.netAmount; totals[1] -= h.netAmount;
                    } else if ("PURCHASE".equals(h.type)) totals[6] += h.netAmount;
                }
                for (Voucher v : db.shiftDao().vouchers(open.id)) {
                    periodVouchers.add(v);
                    if ("RECEIPT".equals(v.type)) totals[7] += v.amount;
                    if ("PAYMENT".equals(v.type)) totals[8] += v.amount;
                }
            } else {
                totals[0] = dDao.getInvoiceCountSync(shiftStartMillis, shiftEndMillis);
                totals[1] = dDao.getSalesTotalSync(shiftStartMillis, shiftEndMillis);
                totals[2] = dDao.getShiftSalesCashSync(shiftStartMillis, shiftEndMillis);
                totals[3] = dDao.getShiftSalesCreditSync(shiftStartMillis, shiftEndMillis);
                totals[4] = dDao.getShiftReturnCountSync(shiftStartMillis, shiftEndMillis);
                totals[5] = dDao.getShiftSalesReturnsSync(shiftStartMillis, shiftEndMillis);
                totals[6] = dDao.getShiftPurchasesSync(shiftStartMillis, shiftEndMillis);
                totals[7] = dDao.getShiftReceiptsSync(shiftStartMillis, shiftEndMillis);
                totals[8] = dDao.getShiftPaymentsSync(shiftStartMillis, shiftEndMillis);
            List<Voucher> allVouchers = db.voucherDao().getAllActiveVouchersSync();

            if (allVouchers != null) {
                for (Voucher v : allVouchers) {
                    if (v != null && v.date != null && v.date >= shiftStartMillis && v.date <= shiftEndMillis) {
                        periodVouchers.add(v);
                    }
                }
            }

            }
            int sCount = (int) totals[0];
            double sTotal = totals[1];
            double sCash = totals[2];
            double sCredit = totals[3];
            int rCount = (int) totals[4];
            double sRet = totals[5];
            double pur = totals[6];
            double rec = totals[7];
            double pay = totals[8];
            String baseSymLocal = InvoicePaymentDisplayHelper.resolveBaseSymbol(shiftDataCtx);
            String baseCodeLocal = null;
            if (currencies != null) {
                for (Currency c : currencies) {
                    if (c != null && c.isBaseCurrency && c.code != null && !c.code.trim().isEmpty()) {
                        baseCodeLocal = c.code.trim();
                        break;
                    }
                }
            }
            Map<String, InvoiceHeader> invCache = new HashMap<>();
            double shiftChgRet = 0.0;
            Map<String, double[]> fxReceiptsMap = new LinkedHashMap<>();
            for (Voucher v : periodVouchers) {
                if (v == null) continue;
                InvoiceHeader inv = null;
                if (v.invoiceId != null && !v.invoiceId.trim().isEmpty()) {
                    String invId = v.invoiceId.trim();
                    if (invCache.containsKey(invId)) {
                        inv = invCache.get(invId);
                    } else {
                        inv = db.invoiceDao().getInvoiceHeaderByIdSync(invId);
                        invCache.put(invId, inv);
                    }
                }
                if ("PAYMENT".equalsIgnoreCase(v.type)
                        && InvoicePaymentDisplayHelper.isChangeVoucher(shiftDataCtx, inv, v)) {
                    shiftChgRet += Math.max(0.0, v.amount);
                }
                if ("RECEIPT".equalsIgnoreCase(v.type)
                        && InvoicePaymentDisplayHelper.isForeignVoucher(v)) {
                    String fSym = (v.currencySymbol != null && !v.currencySymbol.trim().isEmpty())
                            ? v.currencySymbol.trim() : "";
                    if (baseCodeLocal != null && fSym.equalsIgnoreCase(baseCodeLocal)) {
                        fSym = baseSymLocal;
                    }
                    double[] bucket = fxReceiptsMap.get(fSym);
                    if (bucket == null) {
                        bucket = new double[]{0.0, 0.0};
                        fxReceiptsMap.put(fSym, bucket);
                    }
                    bucket[0] += v.currencyAmount;
                    bucket[1] += v.amount;
                }
            }
            double shiftCredited = 0.0;
            for (InvoiceHeader inv : invCache.values()) {
                if (inv == null || inv.id == null) continue;
                if (!InvoiceType.SALES.name().equals(inv.type)) continue;
                if (inv.date != null && (inv.date < shiftStartMillis || inv.date > shiftEndMillis)) continue;
                List<Voucher> invVouchers = db.voucherDao().getVouchersByInvoiceIdSync(inv.id);
                InvoicePaymentDisplayHelper.Summary sum =
                        InvoicePaymentDisplayHelper.summarize(shiftDataCtx, inv, invVouchers);
                shiftCredited += sum.creditedToAccount;
            }
            shiftChgRet = Math.round(shiftChgRet * 100.0) / 100.0;
            shiftCredited = Math.round(shiftCredited * 100.0) / 100.0;
            StringBuilder fxSb = new StringBuilder();
            for (Map.Entry<String, double[]> fxEntry : fxReceiptsMap.entrySet()) {
                if (fxSb.length() > 0) fxSb.append(" | ");
                String fSym = fxEntry.getKey();
                double fAmt = Math.round(fxEntry.getValue()[0] * 100.0) / 100.0;
                double lAmt = Math.round(fxEntry.getValue()[1] * 100.0) / 100.0;
                fxSb.append(UIHelper.formatSmartAmount(fAmt));
                if (!fSym.isEmpty()) fxSb.append(" ").append(fSym);
                fxSb.append(" (= ").append(UIHelper.formatSmartAmount(lAmt)).append(" ").append(baseSymLocal).append(")");
            }
            final double fShiftChangeReturned = shiftChgRet;
            final double fShiftCredited = shiftCredited;
            final String fShiftFxSummary = fxSb.length() > 0 ? fxSb.toString() : "-";
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                boxesCache = com.hpp.accountantpro.utils.DrawerPolicy.visible(currentUser, boxes);
                scopedShift = open != null;
                openingDetail = open != null && open.notes != null ? open.notes : "";
                currencyMap.clear();
                if (currencies != null) {
                    for (Currency c : currencies) currencyMap.put(c.id, c);
                }
                salesCount = sCount;
                totalSales = sTotal;
                cashSales = sCash;
                creditSales = sCredit;
                returnsCount = rCount;
                salesReturns = sRet;
                purchasesTotal = pur;
                receiptsTotal = rec;
                paymentsTotal = pay;
                shiftVouchersCache = periodVouchers;

                tvShiftSalesTotal.setText(UIHelper.formatCurrency(totalSales, prefs));
                tvShiftSalesBreakdown.setText(getString(R.string.shift_sales_breakdown_fmt,
                        salesCount,
                        UIHelper.formatCurrency(cashSales, prefs),
                        UIHelper.formatCurrency(creditSales, prefs)));
                tvShiftReturnsTotal.setText(UIHelper.formatCurrency(salesReturns, prefs));
                tvShiftPurchasesTotal.setText(getString(R.string.shift_purchases_fmt,
                        UIHelper.formatCurrency(purchasesTotal, prefs)));
                tvShiftReceipts.setText(UIHelper.formatCurrency(receiptsTotal, prefs));
                tvShiftPayments.setText(UIHelper.formatCurrency(paymentsTotal, prefs));
                shiftChangeReturnedTotal = fShiftChangeReturned;
                shiftCreditedToAccountTotal = fShiftCredited;
                shiftForeignReceiptsSummary = fShiftFxSummary;
                if (tvShiftChangeReturned != null) {
                    tvShiftChangeReturned.setText(UIHelper.formatCurrency(shiftChangeReturnedTotal, prefs));
                }
                if (tvShiftForeignReceipts != null) {
                    tvShiftForeignReceipts.setText(shiftForeignReceiptsSummary);
                }
                if (tvShiftCreditedToAccount != null) {
                    tvShiftCreditedToAccount.setText(UIHelper.formatCurrency(shiftCreditedToAccountTotal, prefs));
                }

                if (open != null) tvShiftPeriod.setText(getString(R.string.shift_period_fmt,
                        timeFmt.format(new Date(open.openedAt)), timeFmt.format(new Date(shiftEndMillis))));
                bindBoxesDropdown();
            });
        });
    }

    private void bindBoxesDropdown() {
        List<String> labels = new ArrayList<>();
        String defaultBoxId = "";
        if (isAdded() && getContext() != null) {
            com.hpp.accountantpro.data.entities.User u = com.hpp.accountantpro.utils.SessionManager.getInstance(getContext()).getCurrentUser();
            if (u != null && u.defaultBoxId != null && !u.defaultBoxId.trim().isEmpty()) {
                defaultBoxId = u.defaultBoxId;
            }
        }
        if (defaultBoxId.isEmpty()) {
            defaultBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");
        }
        int defaultIdx = 0;
        for (int i = 0; i < boxesCache.size(); i++) {
            Box b = boxesCache.get(i);
            String sym = boxCurrencySymbol(b);
            labels.add(b.name + " (" + UIHelper.formatCurrency(b.balance) + (sym.isEmpty() ? "" : " " + sym) + ")");
            if (b.id.equals(defaultBoxId)) defaultIdx = i;
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_dropdown_item_1line, labels);
        actShiftBox.setAdapter(adapter);
        actShiftBox.setOnItemClickListener((parent, v, pos, id) -> {
            if (pos >= 0 && pos < boxesCache.size()) {
                selectBox(boxesCache.get(pos));
            }
        });
        if (!boxesCache.isEmpty()) {
            actShiftBox.setText(labels.get(defaultIdx), false);
            selectBox(boxesCache.get(defaultIdx));
        }
    }

    private void selectBox(@NonNull Box box) {
        selectedBox = box;
        countCurrencies.removeAllViews();
        foreignCounts.clear();
        Currency primary = currencyMap.get(box.currencyId);
        if (scopedShift && (primary == null || primary.isBaseCurrency)) {
            for (Currency currency : currencyMap.values()) {
                if (currency.isBaseCurrency) continue;
                var row = new com.google.android.material.textfield.TextInputLayout(requireContext(),null,
                        com.google.android.material.R.attr.textInputOutlinedStyle);
                row.setHint("المعدود · "+currency.code+" × "+currency.exchangeRate);
                var input = new TextInputEditText(row.getContext());
                input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
                input.setText("0");
                row.addView(input,-1,-2);
                countCurrencies.addView(row);
                foreignCounts.put(currency,input);
                input.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
                    public void onTextChanged(CharSequence s,int start,int before,int count) { recalculateVariance(); }
                    public void afterTextChanged(Editable e) {}
                });
            }
        }
        var parent = (android.view.View) etActualCountedCash.getParent();
        if (parent.getParent() instanceof com.google.android.material.textfield.TextInputLayout)
            ((com.google.android.material.textfield.TextInputLayout)parent.getParent()).setHint(
                    getString(R.string.shift_actual_counted_cash)+" · "+boxCurrencySymbol(box));
        expectedBookBalance = box.balance;
        tvExpectedBookCash.setText(formatInBoxCurrency(expectedBookBalance));
        etActualCountedCash.setText(scopedShift ? "" : String.format(Locale.US, "%.2f", expectedBookBalance));
        recalculateVariance();
    }

    private String boxCurrencySymbol(Box box) {
        Currency c = (box != null && box.currencyId != null) ? currencyMap.get(box.currencyId) : null;
        if (c != null) {
            return (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");
        }
        return prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
    }

    private String formatInBoxCurrency(double value) {
        String sym = boxCurrencySymbol(selectedBox);
        return UIHelper.formatCurrency(value) + (sym.isEmpty() ? "" : " " + sym);
    }

    private void setCountEditable(boolean enabled) {
        etActualCountedCash.setEnabled(enabled);
        etShiftNotes.setEnabled(enabled);
        btnMatchExpected.setEnabled(enabled);
        for (var input : foreignCounts.values()) input.setEnabled(enabled);
    }

    private double parseActualCash() {
        double primary = com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(
                String.valueOf(etActualCountedCash.getText()), -1);
        if (!Double.isFinite(primary) || primary < 0) return -1;
        java.math.BigDecimal total = java.math.BigDecimal.valueOf(primary);
        for (var item : foreignCounts.entrySet()) {
            double amount = com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(
                    String.valueOf(item.getValue().getText()),-1);
            double rate = item.getKey().exchangeRate;
            if (!Double.isFinite(amount) || amount < 0 || (amount > 0 && (!Double.isFinite(rate) || rate <= 0))) return -1;
            if (amount > 0) total = total.add(java.math.BigDecimal.valueOf(amount).multiply(java.math.BigDecimal.valueOf(rate)));
        }
        double result = total.setScale(2,java.math.RoundingMode.HALF_UP).doubleValue();
        return Double.isFinite(result) ? result : -1;
    }

    private String countDetail() {
        if (!scopedShift) return "";
        StringBuilder text = new StringBuilder("عدّ الإغلاق · ").append(boxCurrencySymbol(selectedBox))
                .append(" ").append(etActualCountedCash.getText());
        for (var item : foreignCounts.entrySet())
            text.append("\n").append(item.getKey().code).append(" ").append(item.getValue().getText())
                    .append(" × ").append(item.getKey().exchangeRate);
        return text.append("\n").toString();
    }

    private void recalculateVariance() {
        double actual = parseActualCash();
        countEquivalent.setText(actual < 0 ? "أدخل العدّ بكل عملة أو صفراً" : "الإجمالي · "+formatInBoxCurrency(actual));
        cardVarianceBanner.setVisibility(actual < 0 ? View.GONE : View.VISIBLE);
        if (actual < 0) return;
        double variance = ShiftClosingHelper.calculateVariance(expectedBookBalance, actual);
        int status = ShiftClosingHelper.classifyVariance(variance);

        String formatted = (variance > 0 ? "+" : "") + formatInBoxCurrency(variance);
        tvVarianceAmount.setText(formatted);

        if (status == ShiftClosingHelper.STATUS_MATCHED) {
            cardVarianceBanner.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.pastel_emerald_bg));
            int c = ContextCompat.getColor(requireContext(), R.color.primary_color);
            tvVarianceStatus.setText(R.string.shift_status_matched);
            tvVarianceStatus.setTextColor(c);
            tvVarianceAmount.setTextColor(c);
            switchPostVarianceAdjustment.setVisibility(View.GONE);
        } else if (status == ShiftClosingHelper.STATUS_SHORTAGE) {
            cardVarianceBanner.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.pastel_rose_bg));
            int c = ContextCompat.getColor(requireContext(), R.color.error_color);
            tvVarianceStatus.setText(R.string.shift_status_shortage);
            tvVarianceStatus.setTextColor(c);
            tvVarianceAmount.setTextColor(c);
            switchPostVarianceAdjustment.setVisibility(View.VISIBLE);
        } else {
            cardVarianceBanner.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.pastel_amber_bg));
            int c = ContextCompat.getColor(requireContext(), R.color.icon_purchases);
            tvVarianceStatus.setText(R.string.shift_status_surplus);
            tvVarianceStatus.setTextColor(c);
            tvVarianceAmount.setTextColor(c);
            switchPostVarianceAdjustment.setVisibility(View.VISIBLE);
        }
    }

    private void executeShiftClosing() {
        if (currentUser != null && !currentUser.canCloseShift && !currentUser.isSuperAdmin) {
            Toast.makeText(requireContext(), R.string.err_no_close_shift_permission, Toast.LENGTH_SHORT).show();
            return;
        }
        if (selectedBox == null) {
            Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
            return;
        }
        if (shiftAlreadyClosed) {
            Toast.makeText(requireContext(), R.string.msg_shift_already_closed, Toast.LENGTH_SHORT).show();
            return;
        }

        double actual = parseActualCash();
        if (!Double.isFinite(actual) || actual < 0) {
            etActualCountedCash.setError(getString(R.string.err_invalid_amount));
            return;
        }
        boolean postAdj = switchPostVarianceAdjustment.getVisibility() == View.VISIBLE
                && switchPostVarianceAdjustment.isChecked();
        String notes = countDetail() + (etShiftNotes.getText() != null ? etShiftNotes.getText().toString().trim() : "");
        String uid = currentUser != null ? currentUser.id : null;
        String uName = currentUser != null
                ? (currentUser.fullName != null && !currentUser.fullName.isEmpty() ? currentUser.fullName : currentUser.username)
                : "Admin";

        final String closingBox = selectedBox.id;
        final double countedAgainst = expectedBookBalance;
        actShiftBox.setEnabled(false);
        setCountEditable(false);
        btnConfirmCloseShift.setEnabled(false);
        // P1-7: التقاط السياق على خيط الواجهة قبل النزول للخيط الخلفي
        final android.content.Context shiftCtx = requireContext().getApplicationContext();
        AppExecutors.get().io().execute(() -> {
            try {
                AccountingEngine engine = new AccountingEngine(shiftCtx, db);
                var open = db.shiftDao().getOpenShiftForUserSync(uid);
                final String reference;
                if (open != null) {
                    if (!open.boxId.equals(closingBox) || open.openedAt != shiftStartMillis)
                        throw new IllegalStateException("تغيرت الوردية، أعد الجرد");
                    if (Math.abs(actual - countedAgainst) >= 0.005 && !postAdj)
                        throw new IllegalStateException("يلزم تأكيد تسوية الفرق");
                    db.runInTransaction(() -> {
                        if (Math.abs(db.boxDao().getBoxByIdSync(open.boxId).balance - countedAgainst) >= 0.005)
                            throw new IllegalStateException("تغير الرصيد، أعد الجرد");
                        com.hpp.accountantpro.accounting.ShiftAccountingHelper.closeShiftWithSettlementSync(
                                db, open, currentUser, actual, notes);
                    });
                    reference = open.shiftNumber;
                } else {
                    if (currentUser == null || currentUser.requireShiftOpening)
                        throw new IllegalStateException("لا توجد وردية مفتوحة");
                    reference = db.runInTransaction(() ->
                            engine.postShiftClosingSync(closingBox, countedAgainst, actual, postAdj, notes, uid, uName)).closingNumber;
                }
                com.hpp.accountantpro.sync.SyncManager.triggerSync(shiftCtx);
                long closeNow = System.currentTimeMillis();
                prefs.saveLong(PrefsManager.KEY_LAST_SHIFT_CLOSE_TIME, closeNow);
                // P1-7: تخزين وقت آخر إغلاق لكل صندوق على حدة
                prefs.saveLong(PrefsManager.KEY_LAST_SHIFT_CLOSE_BOX_PREFIX + closingBox, closeNow);

                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    shiftAlreadyClosed = true;
                    lastClosingRef = reference;
                    btnConfirmCloseShift.setText(getString(R.string.msg_shift_closed_ref, reference));
                    Toast.makeText(requireContext(),
                            getString(R.string.msg_shift_closed_success, reference),
                            Toast.LENGTH_LONG).show();
                    if (listener != null) listener.onShiftClosed();
                });
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    setCountEditable(true);
                    actShiftBox.setEnabled(true);
                    btnConfirmCloseShift.setEnabled(true);
                    Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private String buildReportBody() {
        double actual = parseActualCash();
        double variance = ShiftClosingHelper.calculateVariance(expectedBookBalance, actual);
        int status = ShiftClosingHelper.classifyVariance(variance);
        String statusLabel = getString(status == ShiftClosingHelper.STATUS_MATCHED
                ? R.string.shift_status_matched
                : (status == ShiftClosingHelper.STATUS_SHORTAGE ? R.string.shift_status_shortage : R.string.shift_status_surplus));
        String shopName = prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, getString(R.string.app_name));
        String cashier = currentUser != null
                ? (currentUser.fullName != null && !currentUser.fullName.isEmpty() ? currentUser.fullName : currentUser.username)
                : "-";
        String boxName = selectedBox != null ? selectedBox.name : "-";
        String sym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, getString(R.string.local_currency_symbol));
        String boxSym = boxCurrencySymbol(selectedBox);
        if (boxSym.isEmpty()) boxSym = sym;
        String notes = countDetail() + (etShiftNotes.getText() != null ? etShiftNotes.getText().toString().trim() : "");
        boolean isArabic = "ar".equals(com.hpp.accountantpro.ui.base.BasicActivity.getSavedLanguage(requireContext())); // P1-7

        String report = ShiftClosingHelper.buildZReportText(
                shopName, cashier, boxName, sym, boxSym,
                shiftStartMillis, shiftEndMillis,
                salesCount, totalSales, cashSales, creditSales,
                returnsCount, salesReturns, purchasesTotal, receiptsTotal, paymentsTotal,
                expectedBookBalance, actual, variance, statusLabel, lastClosingRef, openingDetail+"\n"+notes, isArabic);
        Map<String, double[]> byCurrency = new LinkedHashMap<>();
        String baseCode = null;
        for (Currency c : currencyMap.values()) {
            if (c != null && c.isBaseCurrency && c.code != null && !c.code.trim().isEmpty()) {
                baseCode = c.code.trim();
                break;
            }
        }
        String boxFilterId = selectedBox != null ? selectedBox.id : null;
        for (Voucher v : shiftVouchersCache) {
            if (v == null) continue;
            if (boxFilterId != null && !boxFilterId.equals(v.boxId)) continue;
            String vSym = (v.currencySymbol != null && !v.currencySymbol.trim().isEmpty())
                    ? v.currencySymbol.trim() : sym;
            if (baseCode != null && vSym.equalsIgnoreCase(baseCode)) {
                vSym = sym;
            }
            double rawAmt = v.currencyAmount > 0.0 ? v.currencyAmount : v.amount;
            if (rawAmt <= 0.0) continue;
            double[] bucket = byCurrency.get(vSym);
            if (bucket == null) {
                bucket = new double[]{0.0, 0.0};
                byCurrency.put(vSym, bucket);
            }
            if ("PAYMENT".equals(v.type)) bucket[1] += rawAmt;
            else bucket[0] += rawAmt;
        }
        StringBuilder extraReport = new StringBuilder();
        if (shiftChangeReturnedTotal > 0.009) {
            extraReport.append(getString(R.string.shift_change_returned)).append(": ")
                    .append(UIHelper.formatCurrency(shiftChangeReturnedTotal, prefs)).append("\n");
        }
        if (shiftCreditedToAccountTotal > 0.009) {
            extraReport.append(getString(R.string.shift_credited_surplus)).append(": ")
                    .append(UIHelper.formatCurrency(shiftCreditedToAccountTotal, prefs)).append("\n");
        }
        if (shiftForeignReceiptsSummary != null && !"-".equals(shiftForeignReceiptsSummary)) {
            extraReport.append(getString(R.string.shift_foreign_receipts)).append(": ")
                    .append(shiftForeignReceiptsSummary).append("\n");
        }
        return report
                + (extraReport.length() > 0 ? "\n" + extraReport.toString() : "")
                + ShiftClosingHelper.buildCurrencyBreakdownSection(
                        byCurrency, getString(R.string.shift_currency_breakdown_header), isArabic);
    }

    private void printZReport() {
        if (parseActualCash()<0) { etActualCountedCash.setError(getString(R.string.err_invalid_amount)); return; }
        ThermalPrinterManager printer = new ThermalPrinterManager(requireContext());
        if (printer.isThermalConfigured()) {
            printer.printPlainText(getString(R.string.shift_closing_title), buildReportBody(),
                    new ThermalPrinterManager.PrintCallback() {
                        @Override
                        public void onSuccess(String message) {
                            if (isAdded()) requireActivity().runOnUiThread(() ->
                                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show());
                        }
                        @Override
                        public void onError(String error) {
                            if (isAdded()) requireActivity().runOnUiThread(() -> {
                                Toast.makeText(requireContext(), error, Toast.LENGTH_SHORT).show();
                                exportZReportPdf();
                            });
                        }
                    });
        } else {
            exportZReportPdf();
        }
    }

    private void exportZReportPdf() {
        if (parseActualCash()<0) { etActualCountedCash.setError(getString(R.string.err_invalid_amount)); return; }
        // P1-7: التقاط القيم على خيط الواجهة ثم توليد PDF في الخلفية
        final android.content.Context pdfCtx = requireContext().getApplicationContext();
        final double actual = parseActualCash();
        String detail = openingDetail+"\n"+countDetail();
        AppExecutors.get().io().execute(() -> exportZReportPdfBody(pdfCtx, actual,detail));
    }

    private void exportZReportPdfBody(android.content.Context ctx, double actual,String detail) {
        double variance = ShiftClosingHelper.calculateVariance(expectedBookBalance, actual);
        List<ReportsDao.ReportRow> rows = new ArrayList<>();
        rows.add(makeRow(getString(R.string.shift_total_sales), salesCount, totalSales));
        rows.add(makeRow(getString(R.string.shift_returns_purchases), returnsCount, salesReturns));
        rows.add(makeRow(getString(R.string.shift_cash_receipts), 0, receiptsTotal));
        rows.add(makeRow(getString(R.string.shift_cash_payments), 0, paymentsTotal));
        if (shiftChangeReturnedTotal > 0.009) {
            rows.add(makeRow(ctx.getString(R.string.shift_change_returned), 0, shiftChangeReturnedTotal));
        }
        if (shiftCreditedToAccountTotal > 0.009) {
            rows.add(makeRow(ctx.getString(R.string.shift_credited_surplus), 0, shiftCreditedToAccountTotal));
        }
        rows.add(makeRow(getString(R.string.shift_expected_cash), 0, expectedBookBalance));
        for (String line : detail.split("\n"))
            if (!line.trim().isEmpty()) rows.add(makeRow(line,0,0));
        rows.add(makeRow(getString(R.string.shift_actual_counted_cash), 0, actual));
        rows.add(makeRow(getString(R.string.shift_variance_label), 0, variance));

        String[] headers = {
                getString(R.string.label_item),
                getString(R.string.quantity),
                getString(R.string.amount)
        };
        new PdfReportManager(ctx).createReportPdf(
                getString(R.string.shift_closing_title), headers, rows);
    }

    private ReportsDao.ReportRow makeRow(String name, double count, double total) {
        ReportsDao.ReportRow r = new ReportsDao.ReportRow();
        r.name = name;
        r.count = count;
        r.total = total;
        return r;
    }

    private void shareZReport() {
        if (parseActualCash()<0) { etActualCountedCash.setError(getString(R.string.err_invalid_amount)); return; }
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.shift_closing_title));
        share.putExtra(Intent.EXTRA_TEXT, buildReportBody());
        startActivity(Intent.createChooser(share, getString(R.string.btn_share_z_report)));
    }
}
