package com.hpp.accountantpro.ui.sales;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.accounting.AccountingEngine;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.data.entities.InvoiceDetail;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.ProductUnit;
import com.hpp.accountantpro.data.entities.Store;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.models.BarcodeMatch;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.ui.common.BarcodeScannerDialogFragment;
import com.hpp.accountantpro.ui.common.OptionPickerBottomSheet;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.DrawerPolicy;
import com.hpp.accountantpro.utils.NumericInputHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.ShiftGuard;
import com.hpp.accountantpro.utils.UIHelper;
import com.hpp.accountantpro.utils.UnitConversionHelper;
import com.hpp.accountantpro.utils.UsageLimitExceededException;
import com.hpp.accountantpro.utils.UsageLimitGuard;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * شيت مرتجعات المبيعات والمشتريات (Sheet-First):
 * 1) المرتجع المرتبط بفاتورة: يخصم الكميات المرتجعة مسبقاً، يورّث نسبة الخصم/الضريبة، ويعرض الصافي الحقيقي.
 * 2) الإرجاع الحر (عند تفعيل KEY_ALLOW_RETURN_NO_INVOICE): بدون فاتورة مرجعية، مع اختيار أصناف/وحدات/باركود،
 *    شريك اختياري (نقدي/آجل)، اختيار المخزن، وتعديل الكمية العشرية والسعر.
 */
public class InvoiceReturnBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_INVOICE_ID = "arg_invoice_id";
    private static final String ARG_INVOICE_TYPE = "arg_invoice_type";

    public interface OnReturnPostedListener {
        void onReturnPosted();
    }

    private OnReturnPostedListener postedListener;
    private AppDatabase db;
    private PrefsManager prefs;
    private User currentUser;

    private String filterType = InvoiceType.SALES.name();
    private boolean lockType = false;
    private String preselectedInvoiceId = null;

    private boolean isFreeReturnMode = false;
    private boolean allowFreeReturnSetting = false;

    private InvoiceHeader selectedInvoice = null;
    private String selectedPartnerName = "";
    private String freeSelectedPartnerId = null;
    private String freeSelectedStoreId = null;
    private boolean isCashRefund = true;
    private String selectedBoxId = null;
    private String baseCurrencyId = null;
    private String baseCurrencySymbol = "";

    private final List<Box> boxesCache = new ArrayList<>();
    private final Map<String, Currency> currencyMap = new HashMap<>();
    private final List<Partner> freePartnersCache = new ArrayList<>();
    private final List<Store> storesCache = new ArrayList<>();
    private final List<Product> allProductsCache = new ArrayList<>();
    private final Map<String, List<ProductUnit>> unitsMapCache = new HashMap<>();

    private final List<PostedInvoiceRow> allPostedRows = new ArrayList<>();
    private final List<ReturnLineDraft> returnLines = new ArrayList<>();
    @Nullable private ReturnLineDraft editingLine = null;

    private LinearLayout layoutStepPick, layoutStepEdit, layoutFreeReturnHeader;
    private MaterialCardView cardSelectedInvoiceSummary, cardFreeProductSearchPanel, cardEditReturnLine;
    private MaterialButtonToggleGroup toggleReturnType;
    private TextInputEditText etSearchPosted, etReturnReason, etFreeProductSearch, etEditLineQty, etEditLinePrice;
    private TextInputLayout tilReturnBox, tilFreePartner, tilFreeStore, tilEditLinePrice;
    private RecyclerView rvPostedInvoices, rvReturnLines, rvFreeProductsPick;
    private TextView tvEmptyPosted, tvSelectedInvNumber, tvSelectedInvMeta, tvRefundCash, tvRefundPartner;
    private TextView tvReturnGrandTotal, tvReturnAdjustHint, tvReturnBoxEquivalent, tvFreeReturnBadge;
    private TextView tvFreeProductsEmpty, tvFreeReturnEmptyLines, tvEditReturnLineTitle;
    private MaterialCardView cardRefundCash, cardRefundPartner;
    private AutoCompleteTextView actReturnBox, actFreePartner, actFreeStore;
    private MaterialButton btnStartFreeReturn, btnReturnAll, btnChangeInvoice, btnPostReturn;
    private MaterialButton btnBackToPickFromFree, btnFreeAddProduct, btnFreeScanBarcode, btnApplyLineEdit;

    private PostedInvoiceAdapter postedAdapter;
    private ReturnLinesAdapter linesAdapter;
    private FreeProductPickAdapter freeProductAdapter;
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    public static InvoiceReturnBottomSheet newForType(@NonNull String invoiceType) {
        InvoiceReturnBottomSheet sheet = new InvoiceReturnBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_INVOICE_TYPE, invoiceType);
        sheet.setArguments(args);
        return sheet;
    }

    public static InvoiceReturnBottomSheet newForInvoice(@NonNull String invoiceId) {
        InvoiceReturnBottomSheet sheet = new InvoiceReturnBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_INVOICE_ID, invoiceId);
        sheet.setArguments(args);
        return sheet;
    }

    public static InvoiceReturnBottomSheet newGlobal() {
        return new InvoiceReturnBottomSheet();
    }

    public void setOnReturnPostedListener(@Nullable OnReturnPostedListener listener) {
        this.postedListener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_invoice_return;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        db = AppDatabase.getDatabase(requireContext());
        prefs = PrefsManager.getInstance(requireContext());
        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();
        allowFreeReturnSetting = prefs.getBoolean(PrefsManager.KEY_ALLOW_RETURN_NO_INVOICE, false);

        if (getArguments() != null) {
            preselectedInvoiceId = getArguments().getString(ARG_INVOICE_ID);
            String typeArg = getArguments().getString(ARG_INVOICE_TYPE);
            if (typeArg != null && !typeArg.isEmpty()) {
                filterType = typeArg;
                lockType = true;
            }
        }

        layoutStepPick = view.findViewById(R.id.layoutReturnStepPick);
        layoutStepEdit = view.findViewById(R.id.layoutReturnStepEdit);
        layoutFreeReturnHeader = view.findViewById(R.id.layoutFreeReturnHeader);
        cardSelectedInvoiceSummary = view.findViewById(R.id.cardSelectedInvoiceSummary);
        cardFreeProductSearchPanel = view.findViewById(R.id.cardFreeProductSearchPanel);
        cardEditReturnLine = view.findViewById(R.id.cardEditReturnLine);

        toggleReturnType = view.findViewById(R.id.toggleReturnType);
        etSearchPosted = view.findViewById(R.id.etSearchPostedInvoices);
        etReturnReason = view.findViewById(R.id.etReturnReason);
        etFreeProductSearch = view.findViewById(R.id.etFreeProductSearch);
        etEditLineQty = view.findViewById(R.id.etEditLineQty);
        etEditLinePrice = view.findViewById(R.id.etEditLinePrice);

        tilReturnBox = view.findViewById(R.id.tilReturnBox);
        tilFreePartner = view.findViewById(R.id.tilFreePartner);
        tilFreeStore = view.findViewById(R.id.tilFreeStore);
        tilEditLinePrice = view.findViewById(R.id.tilEditLinePrice);

        rvPostedInvoices = view.findViewById(R.id.rvPostedInvoices);
        rvReturnLines = view.findViewById(R.id.rvReturnLines);
        rvFreeProductsPick = view.findViewById(R.id.rvFreeProductsPick);

        tvEmptyPosted = view.findViewById(R.id.tvEmptyPostedInvoices);
        tvSelectedInvNumber = view.findViewById(R.id.tvSelectedInvNumber);
        tvSelectedInvMeta = view.findViewById(R.id.tvSelectedInvMeta);
        tvRefundCash = view.findViewById(R.id.tvRefundCash);
        tvRefundPartner = view.findViewById(R.id.tvRefundPartner);
        tvReturnGrandTotal = view.findViewById(R.id.tvReturnGrandTotal);
        tvReturnAdjustHint = view.findViewById(R.id.tvReturnAdjustHint);
        tvReturnBoxEquivalent = view.findViewById(R.id.tvReturnBoxEquivalent);
        tvFreeReturnBadge = view.findViewById(R.id.tvFreeReturnBadge);
        tvFreeProductsEmpty = view.findViewById(R.id.tvFreeProductsEmpty);
        tvFreeReturnEmptyLines = view.findViewById(R.id.tvFreeReturnEmptyLines);
        tvEditReturnLineTitle = view.findViewById(R.id.tvEditReturnLineTitle);

        cardRefundCash = view.findViewById(R.id.cardRefundCash);
        cardRefundPartner = view.findViewById(R.id.cardRefundPartner);
        actReturnBox = view.findViewById(R.id.actReturnBox);
        actFreePartner = view.findViewById(R.id.actFreePartner);
        actFreeStore = view.findViewById(R.id.actFreeStore);

        btnStartFreeReturn = view.findViewById(R.id.btnStartFreeReturn);
        btnReturnAll = view.findViewById(R.id.btnReturnAll);
        btnChangeInvoice = view.findViewById(R.id.btnChangeInvoice);
        btnPostReturn = view.findViewById(R.id.btnPostReturn);
        btnBackToPickFromFree = view.findViewById(R.id.btnBackToPickFromFree);
        btnFreeAddProduct = view.findViewById(R.id.btnFreeAddProduct);
        btnFreeScanBarcode = view.findViewById(R.id.btnFreeScanBarcode);
        btnApplyLineEdit = view.findViewById(R.id.btnApplyLineEdit);

        ImageButton btnClose = view.findViewById(R.id.btnCloseReturnSheet);
        btnClose.setOnClickListener(v -> dismiss());

        rvPostedInvoices.setLayoutManager(new LinearLayoutManager(requireContext()));
        postedAdapter = new PostedInvoiceAdapter(row -> loadInvoiceForReturn(row.header, row.partnerName));
        rvPostedInvoices.setAdapter(postedAdapter);

        rvReturnLines.setLayoutManager(new LinearLayoutManager(requireContext()));
        linesAdapter = new ReturnLinesAdapter(this::recalculateGrandTotal, this::openInlineLineEditor, this::removeFreeLine);
        rvReturnLines.setAdapter(linesAdapter);

        rvFreeProductsPick.setLayoutManager(new LinearLayoutManager(requireContext()));
        freeProductAdapter = new FreeProductPickAdapter(this::handlePickProductForFreeReturn);
        rvFreeProductsPick.setAdapter(freeProductAdapter);

        btnStartFreeReturn.setVisibility(allowFreeReturnSetting ? View.VISIBLE : View.GONE);
        btnStartFreeReturn.setOnClickListener(v -> startFreeReturnMode());

        if (lockType) {
            toggleReturnType.setVisibility(View.GONE);
        } else {
            toggleReturnType.check(InvoiceType.PURCHASE.name().equals(filterType)
                    ? R.id.btnTypePurchaseReturn : R.id.btnTypeSalesReturn);
            toggleReturnType.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
                if (!isChecked) return;
                filterType = (checkedId == R.id.btnTypePurchaseReturn)
                        ? InvoiceType.PURCHASE.name() : InvoiceType.SALES.name();
                loadPostedInvoices();
            });
        }

        etSearchPosted.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                postedAdapter.filter(s != null ? s.toString() : "");
                updatePostedEmptyState();
            }
        });

        etFreeProductSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                freeProductAdapter.filter(s != null ? s.toString() : "");
                updateFreeProductsEmptyState();
            }
        });

        btnFreeAddProduct.setOnClickListener(v -> {
            boolean show = cardFreeProductSearchPanel.getVisibility() != View.VISIBLE;
            cardFreeProductSearchPanel.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) {
                etFreeProductSearch.requestFocus();
                freeProductAdapter.filter(etFreeProductSearch.getText() != null ? etFreeProductSearch.getText().toString() : "");
                updateFreeProductsEmptyState();
            }
        });

        btnFreeScanBarcode.setOnClickListener(v -> launchFreeBarcodeScanner());
        btnApplyLineEdit.setOnClickListener(v -> applyInlineLineEdit());

        cardRefundCash.setOnClickListener(v -> {
            isCashRefund = true;
            applyRefundStyling();
            recalculateGrandTotal();
        });
        cardRefundPartner.setOnClickListener(v -> {
            if (!hasActivePartner()) {
                Toast.makeText(requireContext(), R.string.err_return_cash_only_walkin, Toast.LENGTH_SHORT).show();
                return;
            }
            isCashRefund = false;
            applyRefundStyling();
            recalculateGrandTotal();
        });

        btnReturnAll.setOnClickListener(v -> {
            if (isFreeReturnMode) return;
            for (ReturnLineDraft d : returnLines) {
                d.returnQty = d.maxReturnable;
            }
            linesAdapter.notifyDataSetChanged();
            recalculateGrandTotal();
        });

        View.OnClickListener backToPick = v -> resetToPickStep();
        btnChangeInvoice.setOnClickListener(backToPick);
        btnBackToPickFromFree.setOnClickListener(backToPick);

        btnPostReturn.setOnClickListener(v ->
                ShiftGuard.ensureOpenShift(requireActivity(), this::submitReturn));

        observeCurrenciesAndBoxes();

        if (preselectedInvoiceId != null && !preselectedInvoiceId.isEmpty()) {
            loadPreselectedInvoice(preselectedInvoiceId);
        } else {
            loadPostedInvoices();
        }
    }

    private boolean hasReturnPermission(boolean isPurchase) {
        if (currentUser == null) return false;
        if (currentUser.isSuperAdmin) return true;
        return isPurchase ? currentUser.canDoPurchaseReturn : currentUser.canDoReturn;
    }

    private boolean hasActivePartner() {
        if (isFreeReturnMode) {
            return freeSelectedPartnerId != null && !freeSelectedPartnerId.trim().isEmpty();
        }
        return selectedInvoice != null
                && selectedInvoice.partnerId != null
                && !selectedInvoice.partnerId.trim().isEmpty();
    }

    private void resetToPickStep() {
        isFreeReturnMode = false;
        selectedInvoice = null;
        freeSelectedPartnerId = null;
        editingLine = null;
        returnLines.clear();
        linesAdapter.notifyDataSetChanged();
        cardEditReturnLine.setVisibility(View.GONE);
        cardFreeProductSearchPanel.setVisibility(View.GONE);
        layoutStepEdit.setVisibility(View.GONE);
        layoutStepPick.setVisibility(View.VISIBLE);
        loadPostedInvoices();
    }

    private void observeCurrenciesAndBoxes() {
        db.currencyDao().getAllCurrencies().observe(getViewLifecycleOwner(), curs -> {
            currencyMap.clear();
            if (curs != null) {
                for (Currency c : curs) {
                    if (c == null || c.id == null) continue;
                    currencyMap.put(c.id, c);
                    if (c.isBaseCurrency) {
                        baseCurrencyId = c.id;
                        baseCurrencySymbol = (c.symbol != null && !c.symbol.trim().isEmpty()) ? c.symbol.trim() : c.code;
                    }
                }
            }
            if (!boxesCache.isEmpty()) refreshBoxDropdown();
            recalculateGrandTotal();
        });

        db.boxDao().getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {
            boxesCache.clear();
            if (boxes != null) boxesCache.addAll(DrawerPolicy.visible(currentUser, boxes));
            refreshBoxDropdown();
            recalculateGrandTotal();
        });
    }

    private void refreshBoxDropdown() {
        if (!isAdded() || getContext() == null) return;
        List<String> labels = new ArrayList<>();
        for (Box b : boxesCache) {
            String sym = boxCurrencySymbol(b);
            labels.add(b.name + " (" + UIHelper.formatCurrency(b.balance) + (sym.isEmpty() ? "" : " " + sym) + ")");
        }
        actReturnBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels));
        int matchedIdx = -1;
        if (selectedBoxId != null) {
            for (int i = 0; i < boxesCache.size(); i++) {
                if (selectedBoxId.equals(boxesCache.get(i).id)) {
                    matchedIdx = i;
                    break;
                }
            }
            if (matchedIdx == -1) selectedBoxId = null;
        }
        if (selectedBoxId == null && !boxesCache.isEmpty()) {
            Box preferred = resolvePreferredBox(boxesCache);
            selectedBoxId = preferred.id;
            int idx = boxesCache.indexOf(preferred);
            actReturnBox.setText(idx >= 0 ? labels.get(idx) : preferred.name, false);
        } else if (matchedIdx >= 0) {
            actReturnBox.setText(labels.get(matchedIdx), false);
        }
        actReturnBox.setOnItemClickListener((parent, v, pos, id) -> {
            if (pos >= 0 && pos < boxesCache.size()) {
                selectedBoxId = boxesCache.get(pos).id;
                recalculateGrandTotal();
            }
        });
    }

    private Box resolvePreferredBox(List<Box> list) {
        if (currentUser != null && currentUser.defaultBoxId != null && !currentUser.defaultBoxId.trim().isEmpty()) {
            for (Box b : list) {
                if (currentUser.defaultBoxId.equals(b.id)) return b;
            }
        }
        String prefBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");
        if (prefBoxId != null && !prefBoxId.trim().isEmpty()) {
            for (Box b : list) {
                if (prefBoxId.equals(b.id)) return b;
            }
        }
        return list.get(0);
    }

    private String boxCurrencySymbol(@Nullable Box box) {
        if (box != null && box.currencyId != null) {
            Currency c = currencyMap.get(box.currencyId);
            if (c != null) {
                return (c.symbol != null && !c.symbol.trim().isEmpty()) ? c.symbol.trim() : c.code;
            }
        }
        return prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
    }

    @Nullable
    private Box findSelectedBox() {
        if (selectedBoxId == null) return null;
        for (Box b : boxesCache) {
            if (b != null && selectedBoxId.equals(b.id)) return b;
        }
        return null;
    }

    // =========================================================================
    // وضع المرتجع المرتبط بفاتورة
    // =========================================================================

    private void loadPreselectedInvoice(String invoiceId) {
        AppExecutors.get().io().execute(() -> {
            InvoiceHeader h = db.invoiceDao().getInvoiceHeaderByIdSync(invoiceId);
            if (h == null || !InvoiceStatus.POSTED.name().equals(h.status)
                    || (!InvoiceType.SALES.name().equals(h.type) && !InvoiceType.PURCHASE.name().equals(h.type))) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(this::loadPostedInvoices);
                return;
            }
            String pName = resolvePartnerNameSync(h);
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> loadInvoiceForReturn(h, pName));
        });
    }

    private void loadPostedInvoices() {
        final Context appCtx = requireContext().getApplicationContext();
        AppExecutors.get().io().execute(() -> {
            List<InvoiceHeader> list = db.invoiceDao().getPostedInvoicesByTypeSync(filterType, 60);
            List<PostedInvoiceRow> rows = new ArrayList<>();
            Map<String, String> nameCache = new HashMap<>();
            if (list != null) {
                for (InvoiceHeader h : list) {
                    String pName;
                    if (h.partnerId != null && !h.partnerId.trim().isEmpty()) {
                        pName = nameCache.get(h.partnerId);
                        if (pName == null) {
                            Partner p = db.partnerDao().getPartnerByIdSync(h.partnerId);
                            pName = (p != null && p.name != null) ? p.name : appCtx.getString(R.string.cash_customer);
                            nameCache.put(h.partnerId, pName);
                        }
                    } else {
                        pName = InvoiceType.PURCHASE.name().equals(h.type)
                                ? appCtx.getString(R.string.cash_supplier) : appCtx.getString(R.string.cash_customer);
                    }
                    rows.add(new PostedInvoiceRow(h, pName));
                }
            }
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                allPostedRows.clear();
                allPostedRows.addAll(rows);
                postedAdapter.setItems(rows);
                String q = etSearchPosted.getText() != null ? etSearchPosted.getText().toString() : "";
                if (!q.trim().isEmpty()) postedAdapter.filter(q);
                updatePostedEmptyState();
            });
        });
    }

    private String resolvePartnerNameSync(InvoiceHeader h) {
        if (h.partnerId != null && !h.partnerId.trim().isEmpty()) {
            Partner p = db.partnerDao().getPartnerByIdSync(h.partnerId);
            if (p != null && p.name != null) return p.name;
        }
        return InvoiceType.PURCHASE.name().equals(h.type)
                ? getString(R.string.cash_supplier) : getString(R.string.cash_customer);
    }

    private void updatePostedEmptyState() {
        boolean empty = postedAdapter.getItemCount() == 0;
        tvEmptyPosted.setVisibility(empty ? View.VISIBLE : View.GONE);
        rvPostedInvoices.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void loadInvoiceForReturn(InvoiceHeader header, String partnerName) {
        boolean isPurchase = InvoiceType.PURCHASE.name().equals(header.type);
        if (!hasReturnPermission(isPurchase)) {
            Toast.makeText(requireContext(), R.string.err_no_return_permission, Toast.LENGTH_SHORT).show();
            return;
        }

        isFreeReturnMode = false;
        selectedInvoice = header;
        selectedPartnerName = partnerName;
        boolean hasPartner = header.partnerId != null && !header.partnerId.trim().isEmpty();
        isCashRefund = !hasPartner || "CASH".equals(header.paymentType);

        AppExecutors.get().io().execute(() -> {
            List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(header.id);
            List<ReturnLineDraft> drafts = new ArrayList<>();
            boolean hasAnyRemaining = false;
            if (details != null) {
                for (InvoiceDetailItem item : details) {
                    double alreadyRet = db.invoiceDao().getReturnedQuantitySync(
                            header.id, item.productId, item.unitId);
                    double remaining = round4(Math.max(0.0, item.quantity - alreadyRet));
                    if (remaining > 0.0001) hasAnyRemaining = true;
                    drafts.add(new ReturnLineDraft(item, remaining, remaining, alreadyRet, false));
                }
            }
            final boolean anyRem = hasAnyRemaining;
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!anyRem) {
                    selectedInvoice = null;
                    Toast.makeText(requireContext(), R.string.err_all_items_already_returned, Toast.LENGTH_LONG).show();
                    return;
                }
                returnLines.clear();
                returnLines.addAll(drafts);
                linesAdapter.setFreeMode(false);
                linesAdapter.setItems(returnLines);

                tvSelectedInvNumber.setText(header.invoiceNumber != null ? header.invoiceNumber : "#");
                String dateStr = sdf.format(new Date(header.date != null ? header.date : System.currentTimeMillis()));
                tvSelectedInvMeta.setText(partnerName + " • " + dateStr + " • " + UIHelper.formatCurrency(header.netAmount, prefs));

                cardSelectedInvoiceSummary.setVisibility(View.VISIBLE);
                layoutFreeReturnHeader.setVisibility(View.GONE);
                cardFreeProductSearchPanel.setVisibility(View.GONE);
                cardEditReturnLine.setVisibility(View.GONE);
                tvFreeReturnEmptyLines.setVisibility(View.GONE);
                cardRefundPartner.setAlpha(hasPartner ? 1.0f : 0.45f);
                applyRefundStyling();
                recalculateGrandTotal();

                layoutStepPick.setVisibility(View.GONE);
                layoutStepEdit.setVisibility(View.VISIBLE);
            });
        });
    }

    // =========================================================================
    // وضع الإرجاع الحر (بدون فاتورة بيع أو شراء)
    // =========================================================================

    private void startFreeReturnMode() {
        if (!prefs.getBoolean(PrefsManager.KEY_ALLOW_RETURN_NO_INVOICE, false)) {
            Toast.makeText(requireContext(), R.string.err_free_return_disabled, Toast.LENGTH_LONG).show();
            return;
        }
        final boolean isPurchase = InvoiceType.PURCHASE.name().equals(filterType);
        if (!hasReturnPermission(isPurchase)) {
            Toast.makeText(requireContext(), R.string.err_no_return_permission, Toast.LENGTH_SHORT).show();
            return;
        }

        isFreeReturnMode = true;
        selectedInvoice = null;
        freeSelectedPartnerId = null;
        isCashRefund = true;
        editingLine = null;
        returnLines.clear();

        tvFreeReturnBadge.setText(isPurchase
                ? R.string.free_return_badge_purchase
                : R.string.free_return_badge_sales);
        tilFreePartner.setHint(getString(isPurchase ? R.string.select_supplier : R.string.select_customer));

        cardSelectedInvoiceSummary.setVisibility(View.GONE);
        layoutFreeReturnHeader.setVisibility(View.VISIBLE);
        cardEditReturnLine.setVisibility(View.GONE);
        cardFreeProductSearchPanel.setVisibility(View.VISIBLE);
        cardRefundPartner.setAlpha(0.45f);

        linesAdapter.setFreeMode(true);
        linesAdapter.setItems(returnLines);
        updateFreeLinesEmptyState();
        applyRefundStyling();
        recalculateGrandTotal();

        layoutStepPick.setVisibility(View.GONE);
        layoutStepEdit.setVisibility(View.VISIBLE);

        loadFreeReturnReferenceData(isPurchase);
    }

    private void loadFreeReturnReferenceData(boolean isPurchase) {
        final Context appCtx = requireContext().getApplicationContext();
        AppExecutors.get().io().execute(() -> {
            List<Product> products = db.productDao().getAllProductsSync();
            List<ProductUnit> allUnits = db.productUnitDao().getAllActiveUnitsSync();
            List<Store> stores = db.storeDao().getAllStoresSync();

            Map<String, List<ProductUnit>> uMap = new HashMap<>();
            if (allUnits != null) {
                for (ProductUnit u : allUnits) {
                    uMap.computeIfAbsent(u.productId, k -> new ArrayList<>()).add(u);
                }
            }

            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                allProductsCache.clear();
                if (products != null) allProductsCache.addAll(products);
                unitsMapCache.clear();
                unitsMapCache.putAll(uMap);
                freeProductAdapter.setItems(allProductsCache);
                String q = etFreeProductSearch.getText() != null ? etFreeProductSearch.getText().toString() : "";
                if (!q.trim().isEmpty()) freeProductAdapter.filter(q);
                updateFreeProductsEmptyState();

                storesCache.clear();
                if (stores != null) storesCache.addAll(stores);
                bindFreeStoresDropdown();
            });
        });

        (isPurchase ? db.partnerDao().getAllSuppliers() : db.partnerDao().getAllCustomers())
                .observe(getViewLifecycleOwner(), list -> {
                    freePartnersCache.clear();
                    if (list != null) freePartnersCache.addAll(list);
                    bindFreePartnersDropdown(isPurchase);
                });
    }

    private void bindFreePartnersDropdown(boolean isPurchase) {
        List<String> labels = new ArrayList<>();
        labels.add(getString(isPurchase ? R.string.cash_supplier : R.string.cash_customer));
        for (Partner p : freePartnersCache) {
            labels.add(p.name != null ? p.name : "-");
        }
        actFreePartner.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels));
        actFreePartner.setText(labels.get(0), false);
        actFreePartner.setOnItemClickListener((parent, v, pos, id) -> {
            if (pos == 0) {
                freeSelectedPartnerId = null;
                isCashRefund = true;
            } else if (pos - 1 < freePartnersCache.size()) {
                freeSelectedPartnerId = freePartnersCache.get(pos - 1).id;
            }
            cardRefundPartner.setAlpha(hasActivePartner() ? 1.0f : 0.45f);
            applyRefundStyling();
            recalculateGrandTotal();
        });
    }

    private void bindFreeStoresDropdown() {
        List<String> labels = new ArrayList<>();
        int defIdx = 0;
        String userStore = (currentUser != null && currentUser.defaultStoreId != null)
                ? currentUser.defaultStoreId : "";
        for (int i = 0; i < storesCache.size(); i++) {
            Store s = storesCache.get(i);
            labels.add(s.name != null ? s.name : "-");
            if (!userStore.isEmpty() && userStore.equals(s.id)) defIdx = i;
        }
        actFreeStore.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels));
        if (!storesCache.isEmpty()) {
            freeSelectedStoreId = storesCache.get(defIdx).id;
            actFreeStore.setText(labels.get(defIdx), false);
        }
        actFreeStore.setOnItemClickListener((parent, v, pos, id) -> {
            if (pos >= 0 && pos < storesCache.size()) {
                freeSelectedStoreId = storesCache.get(pos).id;
            }
        });
    }

    private void launchFreeBarcodeScanner() {
        BarcodeScannerDialogFragment dlg = new BarcodeScannerDialogFragment();
        dlg.setOnScanListener(code -> AppExecutors.get().io().execute(() -> {
            AppRepository repo = AppRepository.getInstance(requireActivity().getApplication());
            BarcodeMatch match = repo.findProductByBarcodeSync(code);
            if (!isAdded() || getActivity() == null) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                if (match == null) {
                    Toast.makeText(requireContext(), getString(R.string.msg_product_not_found, code), Toast.LENGTH_LONG).show();
                    return;
                }
                addFreeReturnLine(match.product, match.matchedUnit, 1.0);
            });
        }));
        dlg.show(getChildFragmentManager(), "free_return_scanner");
    }

    private void handlePickProductForFreeReturn(@NonNull Product product) {
        List<ProductUnit> extras = unitsMapCache.get(product.id);
        if (extras == null || extras.isEmpty()) {
            addFreeReturnLine(product, null, 1.0);
            return;
        }
        boolean isPurchase = InvoiceType.PURCHASE.name().equals(filterType);
        String baseName = (product.unitName != null && !product.unitName.trim().isEmpty())
                ? product.unitName.trim() : getString(R.string.piece);
        double basePrice = isPurchase
                ? (product.costPrice > 0.0 ? product.costPrice : product.sellPriceRetail)
                : product.sellPriceRetail;

        ArrayList<OptionPickerBottomSheet.OptionItem> options = new ArrayList<>();
        options.add(new OptionPickerBottomSheet.OptionItem(
                "BASE",
                baseName,
                getString(R.string.base_unit_option_subtitle_fmt, UIHelper.formatCurrency(basePrice, prefs)),
                R.drawable.ic_inventory, R.color.pastel_emerald_bg, R.color.primary_color
        ));
        for (ProductUnit pu : extras) {
            double pPrice = isPurchase
                    ? (pu.costPrice > 0.0 ? pu.costPrice : round2(product.costPrice * pu.conversionFactor))
                    : (pu.sellPriceRetail > 0.0 ? pu.sellPriceRetail
                    : UnitConversionHelper.suggestUnitPrice(product.sellPriceRetail, pu.conversionFactor));
            options.add(new OptionPickerBottomSheet.OptionItem(
                    pu.id,
                    pu.unitName,
                    getString(R.string.unit_option_subtitle_fmt,
                            pu.unitName,
                            UnitConversionHelper.formatQty(pu.conversionFactor),
                            baseName,
                            UIHelper.formatCurrency(pPrice, prefs)),
                    R.drawable.ic_shopping_bag, R.color.pastel_teal_bg, R.color.icon_inventory
            ));
        }
        OptionPickerBottomSheet picker = OptionPickerBottomSheet.newInstance(
                getString(R.string.select_sale_unit_title),
                getString(R.string.select_sale_unit_subtitle),
                R.drawable.ic_swap_horiz,
                options,
                0
        );
        picker.setOnOptionSelectedListener((index, key) -> {
            if (index == 0) addFreeReturnLine(product, null, 1.0);
            else if (index - 1 < extras.size()) addFreeReturnLine(product, extras.get(index - 1), 1.0);
        });
        picker.show(getChildFragmentManager(), "free_return_unit_picker");
    }

    private void addFreeReturnLine(@NonNull Product product, @Nullable ProductUnit unit, double qty) {
        boolean isPurchase = InvoiceType.PURCHASE.name().equals(filterType);
        String unitId = unit != null ? unit.id : null;
        double factor = (unit != null && unit.conversionFactor > 0.0) ? unit.conversionFactor : 1.0;
        String unitName = (unit != null && unit.unitName != null && !unit.unitName.trim().isEmpty())
                ? unit.unitName.trim()
                : ((product.unitName != null && !product.unitName.trim().isEmpty())
                ? product.unitName.trim() : getString(R.string.piece));

        for (int i = 0; i < returnLines.size(); i++) {
            ReturnLineDraft d = returnLines.get(i);
            boolean sameUnit = (unitId == null && d.original.unitId == null)
                    || (unitId != null && unitId.equals(d.original.unitId));
            if (product.id.equals(d.original.productId) && sameUnit) {
                d.returnQty = round4(d.returnQty + qty);
                linesAdapter.notifyItemChanged(i);
                recalculateGrandTotal();
                return;
            }
        }

        double fallbackPrice = unit != null
                ? (isPurchase
                ? (unit.costPrice > 0.0 ? unit.costPrice : round2(product.costPrice * factor))
                : (unit.sellPriceRetail > 0.0 ? unit.sellPriceRetail : UnitConversionHelper.suggestUnitPrice(product.sellPriceRetail, factor)))
                : (isPurchase
                ? (product.costPrice > 0.0 ? product.costPrice : product.sellPriceRetail)
                : product.sellPriceRetail);

        String storeId = (freeSelectedStoreId != null && !freeSelectedStoreId.trim().isEmpty())
                ? freeSelectedStoreId : product.defaultStoreId;

        InvoiceDetailItem dto = new InvoiceDetailItem();
        dto.productId = product.id;
        dto.productName = product.name;
        dto.storeId = storeId;
        dto.unitId = unitId;
        dto.unitName = unitName;
        dto.conversionFactor = factor;
        dto.quantity = qty;
        dto.price = fallbackPrice;
        dto.total = round2(qty * fallbackPrice);

        ReturnLineDraft draft = new ReturnLineDraft(dto, qty, 999999.0, 0.0, true);
        returnLines.add(draft);
        linesAdapter.notifyItemInserted(returnLines.size() - 1);
        updateFreeLinesEmptyState();
        recalculateGrandTotal();

        // اقتراح آخر سعر بيع فعلي للصنف/العميل عند تفعيل الإعداد في مرتجع المبيعات الحر
        if (!isPurchase && (prefs.getBoolean(PrefsManager.LAST_CUSTOMER_PRICE, false)
                || prefs.getBoolean(PrefsManager.LAST_PRODUCT_PRICE, false))) {
            final String custId = freeSelectedPartnerId;
            final String curId = baseCurrencyId;
            AppExecutors.get().io().execute(() -> {
                Double last = null;
                if (prefs.getBoolean(PrefsManager.LAST_CUSTOMER_PRICE, false) && custId != null) {
                    last = db.invoiceDao().lastSalePrice(product.id, unitId, curId, "", custId, factor);
                }
                if (last == null && prefs.getBoolean(PrefsManager.LAST_PRODUCT_PRICE, false)) {
                    last = db.invoiceDao().lastSalePrice(product.id, unitId, curId, "", null, factor);
                }
                if (last != null && last > 0.0 && isAdded()) {
                    final double suggested = last;
                    requireActivity().runOnUiThread(() -> {
                        if (!isAdded()) return;
                        if (draft.edited || !btnPostReturn.isEnabled() || !returnLines.contains(draft)
                                || !java.util.Objects.equals(freeSelectedPartnerId, custId)) return;
                        dto.price = suggested;
                        dto.total = round2(draft.returnQty * suggested);
                        linesAdapter.notifyDataSetChanged();
                        recalculateGrandTotal();
                    });
                }
            });
        }
    }

    private void openInlineLineEditor(@NonNull ReturnLineDraft draft) {
        editingLine = draft;
        boolean isPurchase = InvoiceType.PURCHASE.name().equals(
                isFreeReturnMode ? filterType : (selectedInvoice != null ? selectedInvoice.type : InvoiceType.SALES.name()));
        boolean canEditPrice = isFreeReturnMode && (isPurchase || currentUser == null || currentUser.isSuperAdmin || currentUser.canChangePrice);

        tvEditReturnLineTitle.setText(draft.original.productName != null ? draft.original.productName : getString(R.string.free_return_edit_line_title));
        etEditLineQty.setText(formatQty(draft.returnQty));
        etEditLinePrice.setText(String.format(Locale.US, "%.2f", draft.original.price));
        tilEditLinePrice.setVisibility(isFreeReturnMode ? View.VISIBLE : View.GONE);
        etEditLinePrice.setEnabled(canEditPrice);
        cardEditReturnLine.setVisibility(View.VISIBLE);
        etEditLineQty.requestFocus();
    }

    private void applyInlineLineEdit() {
        if (editingLine == null) return;
        double qty = NumericInputHelper.parseDouble(
                etEditLineQty.getText() != null ? etEditLineQty.getText().toString() : "", -1.0);
        if (!Double.isFinite(qty) || qty < 0.0) {
            etEditLineQty.setError(getString(R.string.err_invalid_amount));
            return;
        }
        if (!isFreeReturnMode && qty > editingLine.maxReturnable + 0.0001) {
            etEditLineQty.setError(getString(R.string.return_remaining_qty_fmt, formatQty(editingLine.maxReturnable)));
            return;
        }
        if (isFreeReturnMode) {
            if (qty <= 0.0) {
                etEditLineQty.setError(getString(R.string.err_invalid_amount));
                return;
            }
            if (etEditLinePrice.isEnabled()) {
                double newPrice = NumericInputHelper.parseDouble(
                        etEditLinePrice.getText() != null ? etEditLinePrice.getText().toString() : "", -1.0);
                if (!Double.isFinite(newPrice) || newPrice <= 0.0) {
                    etEditLinePrice.setError(getString(R.string.err_invalid_amount));
                    return;
                }
                editingLine.edited = true;
                editingLine.original.price = round2(newPrice);
            }
        }
        editingLine.returnQty = round4(qty);
        editingLine.original.total = round2(editingLine.returnQty * editingLine.original.price);
        editingLine = null;
        cardEditReturnLine.setVisibility(View.GONE);
        linesAdapter.notifyDataSetChanged();
        recalculateGrandTotal();
    }

    private void removeFreeLine(int position) {
        if (!isFreeReturnMode || position < 0 || position >= returnLines.size()) return;
        ReturnLineDraft removed = returnLines.remove(position);
        if (removed == editingLine) {
            editingLine = null;
            cardEditReturnLine.setVisibility(View.GONE);
        }
        linesAdapter.notifyItemRemoved(position);
        updateFreeLinesEmptyState();
        recalculateGrandTotal();
    }

    private void updateFreeProductsEmptyState() {
        boolean empty = freeProductAdapter.getItemCount() == 0;
        tvFreeProductsEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        rvFreeProductsPick.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void updateFreeLinesEmptyState() {
        boolean showEmpty = isFreeReturnMode && returnLines.isEmpty();
        tvFreeReturnEmptyLines.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
    }

    // =========================================================================
    // الحسابات والعرض والترحيل
    // =========================================================================

    private void applyRefundStyling() {
        int emerald = ContextCompat.getColor(requireContext(), R.color.primary_color);
        int emeraldBg = ContextCompat.getColor(requireContext(), R.color.pastel_emerald_bg);
        int neutralBg = ContextCompat.getColor(requireContext(), R.color.colorSurfaceVariant);
        int muted = ContextCompat.getColor(requireContext(), R.color.secondary_text_color);
        int strokeMuted = ContextCompat.getColor(requireContext(), R.color.card_stroke_color);

        cardRefundCash.setCardBackgroundColor(isCashRefund ? emeraldBg : neutralBg);
        cardRefundCash.setStrokeColor(isCashRefund ? emerald : strokeMuted);
        cardRefundCash.setStrokeWidth(isCashRefund ? dp(1.5f) : dp(1f));
        tvRefundCash.setTextColor(isCashRefund ? emerald : muted);

        cardRefundPartner.setCardBackgroundColor(!isCashRefund ? emeraldBg : neutralBg);
        cardRefundPartner.setStrokeColor(!isCashRefund ? emerald : strokeMuted);
        cardRefundPartner.setStrokeWidth(!isCashRefund ? dp(1.5f) : dp(1f));
        tvRefundPartner.setTextColor(!isCashRefund ? emerald : muted);

        tilReturnBox.setVisibility(isCashRefund ? View.VISIBLE : View.GONE);
        if (!isCashRefund) tvReturnBoxEquivalent.setVisibility(View.GONE);
    }

    private void recalculateGrandTotal() {
        double subTotal = 0.0;
        for (ReturnLineDraft d : returnLines) {
            subTotal += round2(d.returnQty * d.original.price);
        }
        subTotal = round2(subTotal);

        double discount = 0.0;
        double tax = 0.0;
        if (!isFreeReturnMode && selectedInvoice != null && selectedInvoice.totalAmount > 0.0) {
            double discRatio = Math.max(0.0, selectedInvoice.discountAmount) / selectedInvoice.totalAmount;
            double taxRatio = Math.max(0.0, selectedInvoice.taxAmount) / selectedInvoice.totalAmount;
            discount = round2(Math.min(subTotal, subTotal * discRatio));
            tax = round2(subTotal * taxRatio);
        }
        double grandNet = round2(Math.max(0.0, subTotal - discount) + tax);
        tvReturnGrandTotal.setText(UIHelper.formatCurrency(grandNet, prefs));

        if (discount > 0.005 || tax > 0.005) {
            tvReturnAdjustHint.setVisibility(View.VISIBLE);
            tvReturnAdjustHint.setText(getString(R.string.return_discount_tax_hint_fmt,
                    UIHelper.formatCurrency(subTotal, prefs),
                    UIHelper.formatCurrency(discount, prefs),
                    UIHelper.formatCurrency(tax, prefs)));
        } else {
            tvReturnAdjustHint.setVisibility(View.GONE);
        }

        // عرض المعادل الأجنبي إن كان الصندوق المختار بعملة غير العملة الأساسية
        if (isCashRefund && grandNet > 0.0) {
            Box b = findSelectedBox();
            Currency bc = (b != null && b.currencyId != null) ? currencyMap.get(b.currencyId) : null;
            if (bc != null && !bc.isBaseCurrency && bc.exchangeRate > 0.0) {
                double foreign = round2(grandNet / bc.exchangeRate);
                String sym = (bc.symbol != null && !bc.symbol.trim().isEmpty()) ? bc.symbol.trim() : bc.code;
                tvReturnBoxEquivalent.setVisibility(View.VISIBLE);
                tvReturnBoxEquivalent.setText(getString(R.string.return_box_refund_eq_fmt,
                        UIHelper.formatCurrency(foreign) + " " + sym,
                        UIHelper.formatCurrency(bc.exchangeRate)));
                return;
            }
        }
        tvReturnBoxEquivalent.setVisibility(View.GONE);
    }

    private void submitReturn() {
        if (!isFreeReturnMode && selectedInvoice == null) return;

        final boolean freeMode = isFreeReturnMode;
        final boolean isPurchase = freeMode
                ? InvoiceType.PURCHASE.name().equals(filterType)
                : InvoiceType.PURCHASE.name().equals(selectedInvoice.type);

        if (freeMode && !prefs.getBoolean(PrefsManager.KEY_ALLOW_RETURN_NO_INVOICE, false)) {
            Toast.makeText(requireContext(), R.string.err_free_return_disabled, Toast.LENGTH_LONG).show();
            return;
        }
        if (!hasReturnPermission(isPurchase)) {
            Toast.makeText(requireContext(), R.string.err_no_return_permission, Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            UsageLimitGuard.checkOperationLimit(requireContext());
        } catch (UsageLimitExceededException ex) {
            UsageLimitGuard.showLimitDialog(requireActivity(), ex);
            return;
        }

        List<ReturnLineDraft> chosen = new ArrayList<>();
        double checkSub = 0.0;
        for (ReturnLineDraft d : returnLines) {
            if (d.returnQty > 0.0001) {
                if (freeMode && d.original.price <= 0.0) {
                    Toast.makeText(requireContext(), R.string.err_invalid_amount, Toast.LENGTH_SHORT).show();
                    return;
                }
                InvoiceDetailItem line = new InvoiceDetailItem();
                line.productId = d.original.productId;
                line.productName = d.original.productName;
                line.price = d.original.price;
                line.quantity = d.original.quantity;
                line.unitName = d.original.unitName;
                line.unitId = d.original.unitId;
                line.storeId = d.original.storeId;
                line.conversionFactor = d.original.conversionFactor;
                chosen.add(new ReturnLineDraft(line,d.returnQty,d.maxReturnable,d.alreadyReturned,d.isFreeLine));
                checkSub += d.returnQty * d.original.price;
            }
        }
        if (chosen.isEmpty()) {
            Toast.makeText(requireContext(), R.string.err_select_return_items, Toast.LENGTH_SHORT).show();
            return;
        }
        if (round2(checkSub) < 0.01) {
            Toast.makeText(requireContext(), R.string.err_invalid_amount, Toast.LENGTH_SHORT).show();
            return;
        }

        final String targetPartnerId = freeMode ? freeSelectedPartnerId : selectedInvoice.partnerId;
        final boolean effectiveCash = isCashRefund || targetPartnerId == null || targetPartnerId.trim().isEmpty();
        final String boxIdToUse = effectiveCash
                ? (selectedBoxId != null ? selectedBoxId : (!freeMode ? selectedInvoice.boxId : null))
                : null;
        if (effectiveCash && (boxIdToUse == null || boxIdToUse.trim().isEmpty())) {
            Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
            return;
        }

        final String reason = etReturnReason.getText() != null ? etReturnReason.getText().toString().trim() : "";
        final String userId = currentUser != null ? currentUser.id : null;
        final String userName = currentUser != null ? currentUser.fullName : "System";
        final String selectedStoreFallback = freeSelectedStoreId;
        final InvoiceHeader origInv = selectedInvoice;
        final Context appCtx = requireContext().getApplicationContext();

        btnPostReturn.setEnabled(false);

        AppExecutors.get().io().execute(() -> {
            try {
                final String[] createdNumber = {""};
                db.runInTransaction(() -> {
                    InvoiceHeader returnHeader = new InvoiceHeader();
                    returnHeader.type = isPurchase ? InvoiceType.PURCHASE_RETURN.name() : InvoiceType.SALES_RETURN.name();
                    returnHeader.status = InvoiceStatus.DRAFT.name();
                    returnHeader.paymentType = effectiveCash ? "CASH" : "CREDIT";
                    returnHeader.partnerId = targetPartnerId;
                    returnHeader.referenceInvoiceId = freeMode ? null : origInv.id;
                    returnHeader.boxId = boxIdToUse;
                    returnHeader.currencyId = freeMode ? baseCurrencyId : origInv.currencyId;
                    returnHeader.exchangeRate = freeMode ? 1.0 : (origInv.exchangeRate > 0 ? origInv.exchangeRate : 1.0);
                    returnHeader.date = System.currentTimeMillis();

                    String validUserId = null;
                    if (userId != null && !userId.trim().isEmpty()) {
                        User dbUser = db.userDao().getUserByIdSync(userId);
                        if (dbUser != null) validUserId = dbUser.id;
                    }
                    returnHeader.userId = validUserId;
                    if (freeMode) {
                        String tag = appCtx.getString(R.string.free_return_note_tag);
                        returnHeader.notes = reason.isEmpty() ? tag : (tag + " - " + reason);
                    } else {
                        returnHeader.notes = reason;
                    }
                    db.invoiceDao().insertHeader(returnHeader);

                    double retSub = 0.0;
                    for (ReturnLineDraft d0 : chosen) retSub += round2(d0.returnQty * d0.original.price);
                    retSub = round2(retSub);

                    if (!freeMode && origInv.totalAmount > 0.0) {
                        double discRatio = Math.max(0.0, origInv.discountAmount) / origInv.totalAmount;
                        double taxRatio = Math.max(0.0, origInv.taxAmount) / origInv.totalAmount;
                        returnHeader.discountAmount = round2(Math.min(retSub, retSub * discRatio));
                        returnHeader.taxAmount = round2(retSub * taxRatio);
                    } else {
                        returnHeader.discountAmount = 0.0;
                        returnHeader.taxAmount = 0.0;
                    }

                    List<InvoiceDetailItem> engineItems = new ArrayList<>();
                    for (ReturnLineDraft d : chosen) {
                        if (!freeMode) {
                            double alreadyReturned = db.invoiceDao().getReturnedQuantitySync(
                                    origInv.id, d.original.productId, d.original.unitId);
                            double maxReturnable = round4(Math.max(0.0, d.original.quantity - alreadyReturned));
                            if (d.returnQty > maxReturnable + 0.000001) {
                                throw new IllegalStateException("الكمية القابلة للإرجاع المتبقية غير كافية: "
                                        + (d.original.productName != null ? d.original.productName : ""));
                            }
                        }

                        double lineTotal = round2(d.returnQty * d.original.price);
                        double factor = d.original.conversionFactor > 0.0 ? d.original.conversionFactor : 1.0;
                        String targetStore = freeMode
                                ? ((selectedStoreFallback != null && !selectedStoreFallback.isEmpty())
                                ? selectedStoreFallback : d.original.storeId)
                                : d.original.storeId;

                        InvoiceDetail detail = new InvoiceDetail();
                        detail.invoiceId = returnHeader.id;
                        detail.productId = d.original.productId;
                        detail.storeId = targetStore;
                        detail.unitName = d.original.unitName;
                        detail.unitId = d.original.unitId;
                        detail.conversionFactor = factor;
                        detail.quantity = d.returnQty;
                        detail.price = d.original.price;
                        detail.total = lineTotal;
                        db.invoiceDao().insertDetail(detail);

                        InvoiceDetailItem itemDto = new InvoiceDetailItem();
                        itemDto.id = detail.id;
                        itemDto.invoiceId = returnHeader.id;
                        itemDto.productId = d.original.productId;
                        itemDto.productName = d.original.productName;
                        itemDto.storeId = targetStore;
                        itemDto.unitName = d.original.unitName;
                        itemDto.unitId = d.original.unitId;
                        itemDto.conversionFactor = factor;
                        itemDto.quantity = d.returnQty;
                        itemDto.price = d.original.price;
                        itemDto.total = lineTotal;
                        engineItems.add(itemDto);
                    }

                    AccountingEngine engine = new AccountingEngine(appCtx, db);
                    InvoiceHeader posted = isPurchase
                            ? engine.postPurchaseReturnSync(returnHeader, engineItems, effectiveCash, boxIdToUse, userName)
                            : engine.postSalesReturnSync(returnHeader, engineItems, effectiveCash, boxIdToUse, userName);
                    createdNumber[0] = posted.invoiceNumber != null ? posted.invoiceNumber : "";
                });

                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(appCtx,
                            appCtx.getString(R.string.msg_return_posted_fmt, createdNumber[0]),
                            Toast.LENGTH_LONG).show();
                    if (postedListener != null) postedListener.onReturnPosted();
                    dismissAllowingStateLoss();
                });
            } catch (UsageLimitExceededException limitEx) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnPostReturn.setEnabled(true);
                    UsageLimitGuard.showLimitDialog(requireActivity(), limitEx);
                });
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnPostReturn.setEnabled(true);
                    Toast.makeText(appCtx,
                            appCtx.getString(R.string.err_generic, e.getMessage() != null ? e.getMessage() : "Error"),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private int dp(float val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }

    private String formatQty(double q) {
        if (Math.abs(q - Math.rint(q)) < 0.0005) return String.format(Locale.US, "%.0f", q);
        return String.format(Locale.US, "%.2f", q);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    // =========================================================================
    // النماذج والمحوّلات (Adapters)
    // =========================================================================

    private static class PostedInvoiceRow {
        final InvoiceHeader header;
        final String partnerName;
        PostedInvoiceRow(InvoiceHeader h, String p) { this.header = h; this.partnerName = p; }
    }

    private static class ReturnLineDraft {
        final InvoiceDetailItem original;
        double returnQty;
        final double maxReturnable;
        final double alreadyReturned;
        boolean edited;
        final boolean isFreeLine;

        ReturnLineDraft(InvoiceDetailItem orig, double qty, double maxReturnable, double alreadyReturned, boolean isFreeLine) {
            this.original = orig;
            this.returnQty = qty;
            this.maxReturnable = maxReturnable;
            this.alreadyReturned = alreadyReturned;
            this.isFreeLine = isFreeLine;
        }
    }

    private interface OnPickPostedInvoice {
        void onPick(PostedInvoiceRow row);
    }

    private interface OnPickFreeProduct {
        void onPick(Product product);
    }

    private interface OnEditLine {
        void onEdit(ReturnLineDraft draft);
    }

    private interface OnRemoveLine {
        void onRemove(int pos);
    }

    private class PostedInvoiceAdapter extends RecyclerView.Adapter<PostedInvoiceAdapter.VH> {
        private final OnPickPostedInvoice listener;
        private final List<PostedInvoiceRow> full = new ArrayList<>();
        private final List<PostedInvoiceRow> shown = new ArrayList<>();

        PostedInvoiceAdapter(OnPickPostedInvoice l) { this.listener = l; }

        void setItems(List<PostedInvoiceRow> list) {
            full.clear();
            full.addAll(list);
            shown.clear();
            shown.addAll(list);
            notifyDataSetChanged();
        }

        void filter(String q) {
            String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
            shown.clear();
            if (query.isEmpty()) {
                shown.addAll(full);
            } else {
                for (PostedInvoiceRow r : full) {
                    String num = r.header.invoiceNumber != null ? r.header.invoiceNumber.toLowerCase(Locale.ROOT) : "";
                    String pn = r.partnerName != null ? r.partnerName.toLowerCase(Locale.ROOT) : "";
                    if (num.contains(query) || pn.contains(query)) shown.add(r);
                }
            }
            notifyDataSetChanged();
        }

        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_return_invoice_pick, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            PostedInvoiceRow row = shown.get(position);
            h.tvNum.setText(row.header.invoiceNumber != null ? row.header.invoiceNumber : "#");
            String dStr = sdf.format(new Date(row.header.date != null ? row.header.date : System.currentTimeMillis()));
            h.tvMeta.setText(row.partnerName + " • " + dStr);
            h.tvNet.setText(UIHelper.formatCurrency(row.header.netAmount, prefs));
            h.itemView.setOnClickListener(v -> listener.onPick(row));
        }

        @Override public int getItemCount() { return shown.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvNum, tvMeta, tvNet;
            VH(View v) {
                super(v);
                tvNum = v.findViewById(R.id.tvPickInvNumber);
                tvMeta = v.findViewById(R.id.tvPickInvPartnerDate);
                tvNet = v.findViewById(R.id.tvPickInvNet);
            }
        }
    }

    private class FreeProductPickAdapter extends RecyclerView.Adapter<FreeProductPickAdapter.VH> {
        private final OnPickFreeProduct listener;
        private final List<Product> full = new ArrayList<>();
        private final List<Product> shown = new ArrayList<>();

        FreeProductPickAdapter(OnPickFreeProduct l) { this.listener = l; }

        void setItems(List<Product> list) {
            full.clear();
            full.addAll(list);
            shown.clear();
            shown.addAll(list);
            notifyDataSetChanged();
        }

        void filter(String q) {
            String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
            shown.clear();
            if (query.isEmpty()) {
                shown.addAll(full);
            } else {
                for (Product p : full) {
                    String name = p.name != null ? p.name.toLowerCase(Locale.ROOT) : "";
                    String bc = p.barcode != null ? p.barcode.toLowerCase(Locale.ROOT) : "";
                    boolean unitMatch = false;
                    List<ProductUnit> extras = unitsMapCache.get(p.id);
                    if (extras != null) {
                        for (ProductUnit u : extras) {
                            if (u.barcode != null && u.barcode.toLowerCase(Locale.ROOT).contains(query)) {
                                unitMatch = true;
                                break;
                            }
                        }
                    }
                    if (name.contains(query) || bc.contains(query) || unitMatch) shown.add(p);
                }
            }
            notifyDataSetChanged();
        }

        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_return_invoice_pick, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Product p = shown.get(position);
            boolean isPurchase = InvoiceType.PURCHASE.name().equals(filterType);
            String uLabel = (p.unitName != null && !p.unitName.trim().isEmpty()) ? p.unitName.trim() : getString(R.string.piece);
            double displayPrice = isPurchase ? (p.costPrice > 0.0 ? p.costPrice : p.sellPriceRetail) : p.sellPriceRetail;
            h.tvName.setText(p.name != null ? p.name : "-");
            h.tvMeta.setText(uLabel + (p.barcode != null && !p.barcode.isEmpty() ? " • " + p.barcode : ""));
            h.tvPrice.setText(UIHelper.formatCurrency(displayPrice, prefs));
            h.itemView.setOnClickListener(v -> listener.onPick(p));
        }

        @Override public int getItemCount() { return shown.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvMeta, tvPrice;
            VH(View v) {
                super(v);
                tvName = v.findViewById(R.id.tvPickInvNumber);
                tvMeta = v.findViewById(R.id.tvPickInvPartnerDate);
                tvPrice = v.findViewById(R.id.tvPickInvNet);
            }
        }
    }

    private class ReturnLinesAdapter extends RecyclerView.Adapter<ReturnLinesAdapter.VH> {
        private final Runnable onChanged;
        private final OnEditLine onEdit;
        private final OnRemoveLine onRemove;
        private List<ReturnLineDraft> list = new ArrayList<>();
        private boolean freeMode = false;

        ReturnLinesAdapter(Runnable onChanged, OnEditLine onEdit, OnRemoveLine onRemove) {
            this.onChanged = onChanged;
            this.onEdit = onEdit;
            this.onRemove = onRemove;
        }

        void setFreeMode(boolean freeMode) {
            this.freeMode = freeMode;
        }

        void setItems(List<ReturnLineDraft> items) {
            this.list = items;
            notifyDataSetChanged();
        }

        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_return_line, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            ReturnLineDraft d = list.get(position);
            h.tvName.setText(d.original.productName != null ? d.original.productName : "");
            String uLabel = (d.original.unitName != null && !d.original.unitName.trim().isEmpty())
                    ? (" " + d.original.unitName.trim()) : "";
            if (freeMode) {
                h.tvOrig.setText(formatQty(d.returnQty) + uLabel + " × " + UIHelper.formatCurrency(d.original.price, prefs));
            } else {
                String meta = getString(R.string.return_orig_qty_fmt,
                        formatQty(d.original.quantity) + uLabel, UIHelper.formatCurrency(d.original.price, prefs));
                if (d.alreadyReturned > 0.0001) {
                    meta = meta + " • " + getString(R.string.return_remaining_qty_fmt, formatQty(d.maxReturnable) + uLabel);
                }
                h.tvOrig.setText(meta);
            }
            h.tvQty.setText(formatQty(d.returnQty));
            h.tvSubtotal.setText(UIHelper.formatCurrency(round2(d.returnQty * d.original.price), prefs));

            h.btnEdit.setVisibility(freeMode ? View.VISIBLE : View.GONE);
            h.btnRemove.setVisibility(freeMode ? View.VISIBLE : View.GONE);
            h.btnEdit.setOnClickListener(v -> onEdit.onEdit(d));
            h.tvQty.setOnClickListener(v -> onEdit.onEdit(d));
            h.btnRemove.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) onRemove.onRemove(p);
            });

            h.btnDec.setOnClickListener(v -> {
                double minAllowed = freeMode ? 1.0 : 0.0;
                if (d.returnQty > minAllowed) {
                    d.returnQty = round4(Math.max(minAllowed, d.returnQty - 1.0));
                    d.original.total = round2(d.returnQty * d.original.price);
                    int p = h.getBindingAdapterPosition();
                    if (p != RecyclerView.NO_POSITION) notifyItemChanged(p);
                    onChanged.run();
                }
            });
            h.btnInc.setOnClickListener(v -> {
                if (freeMode || d.returnQty < d.maxReturnable) {
                    double next = freeMode ? (d.returnQty + 1.0) : Math.min(d.maxReturnable, d.returnQty + 1.0);
                    d.returnQty = round4(next);
                    d.original.total = round2(d.returnQty * d.original.price);
                    int p = h.getBindingAdapterPosition();
                    if (p != RecyclerView.NO_POSITION) notifyItemChanged(p);
                    onChanged.run();
                }
            });
        }

        @Override public int getItemCount() { return list.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvOrig, tvSubtotal, tvQty;
            ImageButton btnDec, btnInc, btnEdit, btnRemove;
            VH(View v) {
                super(v);
                tvName = v.findViewById(R.id.tvReturnItemName);
                tvOrig = v.findViewById(R.id.tvReturnItemOrigMeta);
                tvSubtotal = v.findViewById(R.id.tvReturnLineSubtotal);
                tvQty = v.findViewById(R.id.tvReturnQty);
                btnDec = v.findViewById(R.id.btnReturnDec);
                btnInc = v.findViewById(R.id.btnReturnInc);
                btnEdit = v.findViewById(R.id.btnReturnEditLine);
                btnRemove = v.findViewById(R.id.btnReturnRemoveLine);
            }
        }
    }
}
