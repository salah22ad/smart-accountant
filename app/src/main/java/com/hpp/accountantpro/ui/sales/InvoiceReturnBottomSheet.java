package com.hpp.accountantpro.ui.sales;
import com.hpp.accountantpro.utils.AppExecutors;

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
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.InvoiceDetail;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * شيت مرتجعات المبيعات والمشتريات (Sheet-First — Android 17 Material 3 Expressive).
 * يدعم المرتجع الكلي أو الجزئي لكميات محددة مع خيار الرد النقدي من الصندوق أو التسوية من رصيد الشريك،
 * ويرحّل مباشرة عبر AccountingEngine.postSalesReturnSync / postPurchaseReturnSync.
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

    private InvoiceHeader selectedInvoice = null;
    private String selectedPartnerName = "";
    private boolean isCashRefund = true;
    private String selectedBoxId = null;

    private final List<Box> boxesCache = new ArrayList<>();
    private final List<PostedInvoiceRow> allPostedRows = new ArrayList<>();
    private final List<ReturnLineDraft> returnLines = new ArrayList<>();

    private LinearLayout layoutStepPick, layoutStepEdit;
    private MaterialButtonToggleGroup toggleReturnType;
    private TextInputEditText etSearchPosted, etReturnReason;
    private RecyclerView rvPostedInvoices, rvReturnLines;
    private TextView tvEmptyPosted, tvSelectedInvNumber, tvSelectedInvMeta, tvRefundCash, tvRefundPartner, tvReturnGrandTotal;
    private MaterialCardView cardRefundCash, cardRefundPartner;
    private TextInputLayout tilReturnBox;
    private AutoCompleteTextView actReturnBox;
    private MaterialButton btnReturnAll, btnChangeInvoice, btnPostReturn;

    private PostedInvoiceAdapter postedAdapter;
    private ReturnLinesAdapter linesAdapter;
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
        toggleReturnType = view.findViewById(R.id.toggleReturnType);
        etSearchPosted = view.findViewById(R.id.etSearchPostedInvoices);
        etReturnReason = view.findViewById(R.id.etReturnReason);
        rvPostedInvoices = view.findViewById(R.id.rvPostedInvoices);
        rvReturnLines = view.findViewById(R.id.rvReturnLines);
        tvEmptyPosted = view.findViewById(R.id.tvEmptyPostedInvoices);
        tvSelectedInvNumber = view.findViewById(R.id.tvSelectedInvNumber);
        tvSelectedInvMeta = view.findViewById(R.id.tvSelectedInvMeta);
        tvRefundCash = view.findViewById(R.id.tvRefundCash);
        tvRefundPartner = view.findViewById(R.id.tvRefundPartner);
        tvReturnGrandTotal = view.findViewById(R.id.tvReturnGrandTotal);
        cardRefundCash = view.findViewById(R.id.cardRefundCash);
        cardRefundPartner = view.findViewById(R.id.cardRefundPartner);
        tilReturnBox = view.findViewById(R.id.tilReturnBox);
        actReturnBox = view.findViewById(R.id.actReturnBox);
        btnReturnAll = view.findViewById(R.id.btnReturnAll);
        btnChangeInvoice = view.findViewById(R.id.btnChangeInvoice);
        btnPostReturn = view.findViewById(R.id.btnPostReturn);
        ImageButton btnClose = view.findViewById(R.id.btnCloseReturnSheet);

        btnClose.setOnClickListener(v -> dismiss());

        rvPostedInvoices.setLayoutManager(new LinearLayoutManager(requireContext()));
        postedAdapter = new PostedInvoiceAdapter(row -> loadInvoiceForReturn(row.header, row.partnerName));
        rvPostedInvoices.setAdapter(postedAdapter);

        rvReturnLines.setLayoutManager(new LinearLayoutManager(requireContext()));
        linesAdapter = new ReturnLinesAdapter(this::recalculateGrandTotal);
        rvReturnLines.setAdapter(linesAdapter);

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

        cardRefundCash.setOnClickListener(v -> {
            isCashRefund = true;
            applyRefundStyling();
        });
        cardRefundPartner.setOnClickListener(v -> {
            if (selectedInvoice == null || selectedInvoice.partnerId == null || selectedInvoice.partnerId.trim().isEmpty()) {
                Toast.makeText(requireContext(), R.string.err_return_cash_only_walkin, Toast.LENGTH_SHORT).show();
                return;
            }
            isCashRefund = false;
            applyRefundStyling();
        });

        btnReturnAll.setOnClickListener(v -> {
            for (ReturnLineDraft d : returnLines) {
                d.returnQty = d.original.quantity;
            }
            linesAdapter.notifyDataSetChanged();
            recalculateGrandTotal();
        });

        btnChangeInvoice.setOnClickListener(v -> {
            selectedInvoice = null;
            layoutStepEdit.setVisibility(View.GONE);
            layoutStepPick.setVisibility(View.VISIBLE);
            loadPostedInvoices();
        });

        btnPostReturn.setOnClickListener(v -> com.hpp.accountantpro.utils.ShiftGuard.ensureOpenShift(requireActivity(), this::submitReturn));

        observeBoxes();

        if (preselectedInvoiceId != null && !preselectedInvoiceId.isEmpty()) {
            loadPreselectedInvoice(preselectedInvoiceId);
        } else {
            loadPostedInvoices();
        }
    }

    private void observeBoxes() {
        db.boxDao().getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {
            boxesCache.clear();
            if (boxes != null) boxesCache.addAll(com.hpp.accountantpro.utils.DrawerPolicy.visible(currentUser, boxes));
            List<String> names = new ArrayList<>();
            for (Box b : boxesCache) names.add(b.name);
            actReturnBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));
            if (!boxesCache.isEmpty() && selectedBoxId == null) {
                selectedBoxId = boxesCache.get(0).id;
                actReturnBox.setText(boxesCache.get(0).name, false);
            }
            actReturnBox.setOnItemClickListener((parent, v, pos, id) -> {
                if (pos >= 0 && pos < boxesCache.size()) selectedBoxId = boxesCache.get(pos).id;
            });
        });
    }

    private void loadPreselectedInvoice(String invoiceId) {
        AppExecutors.get().io().execute(() -> {
            InvoiceHeader h = db.invoiceDao().getInvoiceHeaderByIdSync(invoiceId);
            if (h == null || !InvoiceStatus.POSTED.name().equals(h.status)
                    || (!InvoiceType.SALES.name().equals(h.type) && !InvoiceType.PURCHASE.name().equals(h.type))
                    ) {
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
                            pName = (p != null && p.name != null) ? p.name : getString(R.string.cash_customer);
                            nameCache.put(h.partnerId, pName);
                        }
                    } else {
                        pName = InvoiceType.PURCHASE.name().equals(h.type)
                                ? getString(R.string.cash_supplier) : getString(R.string.cash_customer);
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
        if (currentUser != null && !currentUser.isSuperAdmin) {
            if (!isPurchase && !currentUser.canDoReturn) {
                Toast.makeText(requireContext(), R.string.err_no_return_permission, Toast.LENGTH_SHORT).show();
                return;
            }
            if (isPurchase && !currentUser.canDoPurchaseReturn) {
                Toast.makeText(requireContext(), R.string.err_no_return_permission, Toast.LENGTH_SHORT).show();
                return;
            }
        }

        selectedInvoice = header;
        selectedPartnerName = partnerName;
        boolean hasPartner = header.partnerId != null && !header.partnerId.trim().isEmpty();
        isCashRefund = !hasPartner || "CASH".equals(header.paymentType);

        AppExecutors.get().io().execute(() -> {
            List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(header.id);
            List<ReturnLineDraft> drafts = new ArrayList<>();
            if (details != null) {
                for (InvoiceDetailItem item : details) {
                    drafts.add(new ReturnLineDraft(item, item.quantity)); // يبدأ بإرجاع كامل قابل للتعديل
                }
            }
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                returnLines.clear();
                returnLines.addAll(drafts);
                linesAdapter.setItems(returnLines);

                tvSelectedInvNumber.setText(header.invoiceNumber != null ? header.invoiceNumber : "#");
                String dateStr = sdf.format(new Date(header.date != null ? header.date : System.currentTimeMillis()));
                tvSelectedInvMeta.setText(partnerName + " • " + dateStr + " • " + UIHelper.formatCurrency(header.netAmount, prefs));

                cardRefundPartner.setAlpha(hasPartner ? 1.0f : 0.45f);
                applyRefundStyling();
                recalculateGrandTotal();

                layoutStepPick.setVisibility(View.GONE);
                layoutStepEdit.setVisibility(View.VISIBLE);
            });
        });
    }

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
    }

    private void recalculateGrandTotal() {
        double total = 0.0;
        for (ReturnLineDraft d : returnLines) {
            total += d.returnQty * d.original.price;
        }
        tvReturnGrandTotal.setText(UIHelper.formatCurrency(Math.round(total * 100.0) / 100.0, prefs));
    }

    private void submitReturn() {
        if (selectedInvoice == null) return;

        List<ReturnLineDraft> chosen = new ArrayList<>();
        for (ReturnLineDraft d : returnLines) {
            if (d.returnQty > 0.0001) chosen.add(d);
        }
        if (chosen.isEmpty()) {
            Toast.makeText(requireContext(), R.string.err_select_return_items, Toast.LENGTH_SHORT).show();
            return;
        }

        final boolean isPurchase = InvoiceType.PURCHASE.name().equals(selectedInvoice.type);
        final String reason = etReturnReason.getText() != null ? etReturnReason.getText().toString().trim() : "";
        final String userId = currentUser != null ? currentUser.id : null;
        final String userName = currentUser != null ? currentUser.fullName : "System";
        final String boxIdToUse = selectedBoxId != null ? selectedBoxId : selectedInvoice.boxId;

        btnPostReturn.setEnabled(false);

        // P1-4: التقاط السياق على خيط الواجهة قبل النزول للخيط الخلفي
        final android.content.Context appCtx = requireContext().getApplicationContext();
        AppExecutors.get().io().execute(() -> {
            try {
                final String[] createdNumber = {""};
                db.runInTransaction(() -> {
                    InvoiceHeader returnHeader = new InvoiceHeader();
                    returnHeader.type = isPurchase ? InvoiceType.PURCHASE_RETURN.name() : InvoiceType.SALES_RETURN.name();
                    returnHeader.status = InvoiceStatus.DRAFT.name();
                    returnHeader.paymentType = isCashRefund ? "CASH" : "CREDIT";
                    returnHeader.partnerId = selectedInvoice.partnerId;
                    returnHeader.referenceInvoiceId = selectedInvoice.id;
                    returnHeader.boxId = boxIdToUse;
                    returnHeader.currencyId = selectedInvoice.currencyId;
                    returnHeader.exchangeRate = selectedInvoice.exchangeRate > 0 ? selectedInvoice.exchangeRate : 1.0;
                    returnHeader.date = System.currentTimeMillis();
                    String validUserId = null;
                    if (userId != null && !userId.trim().isEmpty()) {
                        User dbUser = db.userDao().getUserByIdSync(userId);
                        if (dbUser != null) validUserId = dbUser.id;
                    }
                    returnHeader.userId = validUserId;
                    returnHeader.notes = reason;
                    db.invoiceDao().insertHeader(returnHeader);

                    // P1-4: توريث نسبة خصم وضريبة الفاتورة الأصلية على المرتجع نسبياً
                    double origRatio = selectedInvoice.totalAmount > 0.0
                            ? (selectedInvoice.discountAmount / selectedInvoice.totalAmount) : 0.0;
                    double taxRatio = selectedInvoice.totalAmount > 0.0
                            ? (selectedInvoice.taxAmount / selectedInvoice.totalAmount) : 0.0;
                    double retSub = 0.0;
                    for (ReturnLineDraft d0 : chosen) retSub += d0.returnQty * d0.original.price;
                    retSub = Math.round(retSub * 100.0) / 100.0;
                    returnHeader.discountAmount = Math.round(retSub * origRatio * 100.0) / 100.0;
                    returnHeader.taxAmount = Math.round(retSub * taxRatio * 100.0) / 100.0;

                    List<InvoiceDetailItem> engineItems = new ArrayList<>();
                    for (ReturnLineDraft d : chosen) {
                        // P1-4: التحقق من الكمية المتبقية القابلة للإرجاع لكل سطر
                        double alreadyReturned = db.invoiceDao().getReturnedQuantitySync(
                                selectedInvoice.id, d.original.productId, d.original.unitId);
                        double maxReturnable = Math.max(0.0, d.original.quantity - alreadyReturned);
                        if (d.returnQty > maxReturnable + 0.000001) {
                            throw new IllegalStateException("الكمية القابلة للإرجاع المتبقية غير كافية: "
                                    + (d.original.productName != null ? d.original.productName : ""));
                        }
                        double lineTotal = Math.round(d.returnQty * d.original.price * 100.0) / 100.0;
                        double factor = d.original.conversionFactor > 0.0 ? d.original.conversionFactor : 1.0;
                        InvoiceDetail detail = new InvoiceDetail();
                        detail.invoiceId = returnHeader.id;
                        detail.productId = d.original.productId;
                        detail.storeId = d.original.storeId;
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
                        itemDto.storeId = d.original.storeId;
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
                            ? engine.postPurchaseReturnSync(returnHeader, engineItems, isCashRefund, boxIdToUse, userName)
                            : engine.postSalesReturnSync(returnHeader, engineItems, isCashRefund, boxIdToUse, userName);
                    createdNumber[0] = posted.invoiceNumber != null ? posted.invoiceNumber : "";
                });

                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(requireContext(),
                            getString(R.string.msg_return_posted_fmt, createdNumber[0]),
                            Toast.LENGTH_LONG).show();
                    if (postedListener != null) postedListener.onReturnPosted();
                    dismiss();
                });
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnPostReturn.setEnabled(true);
                    Toast.makeText(requireContext(),
                            getString(R.string.err_generic, e.getMessage() != null ? e.getMessage() : "Error"),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private int dp(float val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }

    private String formatQty(double q) {
        if (q == Math.floor(q)) return String.format(Locale.US, "%.0f", q);
        return String.format(Locale.US, "%.2f", q);
    }

    private static class PostedInvoiceRow {
        final InvoiceHeader header;
        final String partnerName;
        PostedInvoiceRow(InvoiceHeader h, String p) { this.header = h; this.partnerName = p; }
    }

    private static class ReturnLineDraft {
        final InvoiceDetailItem original;
        double returnQty;
        ReturnLineDraft(InvoiceDetailItem orig, double qty) { this.original = orig; this.returnQty = qty; }
    }

    private interface OnPickPostedInvoice {
        void onPick(PostedInvoiceRow row);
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

    private class ReturnLinesAdapter extends RecyclerView.Adapter<ReturnLinesAdapter.VH> {
        private final Runnable onChanged;
        private List<ReturnLineDraft> list = new ArrayList<>();

        ReturnLinesAdapter(Runnable onChanged) { this.onChanged = onChanged; }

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
            h.tvOrig.setText(getString(R.string.return_orig_qty_fmt,
                    formatQty(d.original.quantity) + uLabel, UIHelper.formatCurrency(d.original.price, prefs)));
            h.tvQty.setText(formatQty(d.returnQty));
            h.tvSubtotal.setText(UIHelper.formatCurrency(d.returnQty * d.original.price, prefs));

            h.btnDec.setOnClickListener(v -> {
                if (d.returnQty > 0) {
                    d.returnQty = Math.max(0.0, d.returnQty - 1.0);
                    notifyItemChanged(h.getBindingAdapterPosition());
                    onChanged.run();
                }
            });
            h.btnInc.setOnClickListener(v -> {
                if (d.returnQty < d.original.quantity) {
                    d.returnQty = Math.min(d.original.quantity, d.returnQty + 1.0);
                    notifyItemChanged(h.getBindingAdapterPosition());
                    onChanged.run();
                }
            });
        }

        @Override public int getItemCount() { return list.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvOrig, tvSubtotal, tvQty;
            ImageButton btnDec, btnInc;
            VH(View v) {
                super(v);
                tvName = v.findViewById(R.id.tvReturnItemName);
                tvOrig = v.findViewById(R.id.tvReturnItemOrigMeta);
                tvSubtotal = v.findViewById(R.id.tvReturnLineSubtotal);
                tvQty = v.findViewById(R.id.tvReturnQty);
                btnDec = v.findViewById(R.id.btnReturnDec);
                btnInc = v.findViewById(R.id.btnReturnInc);
            }
        }
    }
}
