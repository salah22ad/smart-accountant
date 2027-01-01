package com.hpp.accountantpro.ui.sales;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.PosGuardHelper;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * شيت بيانات رأس الفاتورة والخصم (Sheet-First — Android 17 Material 3 Expressive).
 * يجمع اختيار العميل/المورد + الإضافة السريعة + تبديل (نقدي/آجل) + خصم الفاتورة مع تطبيق سقف خصم الموظف maxDiscountPercent.
 */
public class InvoiceHeaderBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_IS_PURCHASE = "arg_is_purchase";

    private SalesViewModel viewModel;
    private User currentUser;
    private boolean isPurchase = false;

    private final List<Partner> partnersCache = new ArrayList<>();
    private String selectedPartnerId = null;
    private String selectedPaymentType = "CASH";
    private double currentSubTotal = 0.0;

    private TextInputLayout tilHeaderPartner, tilHeaderDiscount;
    private AutoCompleteTextView actHeaderPartner;
    private MaterialCardView cardInlineAddPartner, cardHeaderCash, cardHeaderCredit;
    private TextView tvHeaderCash, tvHeaderCredit, tvDiscountLimitHint;
    private TextInputEditText etInlinePartnerName, etHeaderDiscount;
    private MaterialButton btnSaveHeader;

    public static InvoiceHeaderBottomSheet newInstance(boolean isPurchase) {
        InvoiceHeaderBottomSheet sheet = new InvoiceHeaderBottomSheet();
        Bundle args = new Bundle();
        args.putBoolean(ARG_IS_PURCHASE, isPurchase);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_invoice_header;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(requireActivity()).get(SalesViewModel.class);
        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();
        if (getArguments() != null) {
            isPurchase = getArguments().getBoolean(ARG_IS_PURCHASE, false);
        }

        tilHeaderPartner = view.findViewById(R.id.tilHeaderPartner);
        tilHeaderDiscount = view.findViewById(R.id.tilHeaderDiscount);
        actHeaderPartner = view.findViewById(R.id.actHeaderPartner);
        cardInlineAddPartner = view.findViewById(R.id.cardInlineAddPartner);
        cardHeaderCash = view.findViewById(R.id.cardHeaderCash);
        cardHeaderCredit = view.findViewById(R.id.cardHeaderCredit);
        tvHeaderCash = view.findViewById(R.id.tvHeaderCash);
        tvHeaderCredit = view.findViewById(R.id.tvHeaderCredit);
        tvDiscountLimitHint = view.findViewById(R.id.tvDiscountLimitHint);
        etInlinePartnerName = view.findViewById(R.id.etInlinePartnerName);
        var opening=new com.hpp.accountantpro.ui.partners.OpeningField(view,
                com.hpp.accountantpro.utils.PartnerOpening.allowed(currentUser),isPurchase);
        etHeaderDiscount = view.findViewById(R.id.etHeaderDiscount);
        btnSaveHeader = view.findViewById(R.id.btnSaveHeaderSettings);
        MaterialButton btnToggleInline = view.findViewById(R.id.btnToggleInlinePartner);
        MaterialButton btnSaveInline = view.findViewById(R.id.btnSaveInlinePartner);
        ImageButton btnClose = view.findViewById(R.id.btnCloseHeaderSheet);

        btnClose.setOnClickListener(v -> dismiss());
        tilHeaderPartner.setHint(getString(isPurchase ? R.string.select_supplier : R.string.select_customer));

        // تهيئة صلاحية وسقف الخصم للموظف
        boolean canDiscount = currentUser == null || currentUser.isSuperAdmin || currentUser.canApplyDiscount;
        if (!canDiscount) {
            tilHeaderDiscount.setVisibility(View.GONE);
            tvDiscountLimitHint.setVisibility(View.GONE);
        } else {
            double maxPct = (currentUser == null || currentUser.isSuperAdmin) ? 100.0 : currentUser.maxDiscountPercent;
            tvDiscountLimitHint.setText(getString(R.string.discount_limit_hint_fmt, formatNum(maxPct)));
        }

        // تحميل القيم الحالية للفاتورة النشطة
        InvoiceHeader curHeader = viewModel.getActiveInvoiceHeader().getValue();
        if (curHeader != null) {
            selectedPartnerId = curHeader.partnerId;
            selectedPaymentType = "CREDIT".equals(curHeader.paymentType) ? "CREDIT" : "CASH";
            currentSubTotal = curHeader.totalAmount;
            etHeaderDiscount.setText(formatNum(curHeader.discountAmount));
        }

        applyPaymentStyling();

        cardHeaderCash.setOnClickListener(v -> {
            selectedPaymentType = "CASH";
            applyPaymentStyling();
        });
        cardHeaderCredit.setOnClickListener(v -> {
            selectedPaymentType = "CREDIT";
            applyPaymentStyling();
        });

        btnToggleInline.setOnClickListener(v -> {
            boolean show = cardInlineAddPartner.getVisibility() != View.VISIBLE;
            cardInlineAddPartner.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) etInlinePartnerName.requestFocus();
        });

        btnSaveInline.setOnClickListener(v -> {
            String name = etInlinePartnerName.getText() != null ? etInlinePartnerName.getText().toString().trim() : "";

            if (name.isEmpty()) {
                etInlinePartnerName.setError(getString(R.string.err_required));
                return;
            }
            Double debit=opening.read();
            if(debit==null) return;
            Partner created=new Partner();
            created.name=name;
            created.type=isPurchase?"SUPPLIER":"CUSTOMER";
            btnSaveInline.setEnabled(false);
            btnSaveHeader.setEnabled(false);
            btnToggleInline.setEnabled(false);
            viewModel.createPartner(created,debit,ok->{
                if(!isAdded() || getView()==null || btnSaveInline!=getView().findViewById(R.id.btnSaveInlinePartner)) return;
                btnSaveInline.setEnabled(true);
                btnSaveHeader.setEnabled(true);
                btnToggleInline.setEnabled(true);
                Toast.makeText(requireContext(),ok?R.string.msg_saved_successfully:R.string.failed126,Toast.LENGTH_LONG).show();
                if(!ok) return;
                selectedPartnerId=created.id;
                if(partnersCache.stream().noneMatch(p->created.id.equals(p.id))) partnersCache.add(created);
                actHeaderPartner.setText(name,false);
                etInlinePartnerName.setText("");
                opening.reset(isPurchase);
                cardInlineAddPartner.setVisibility(View.GONE);
            });
        });

        (isPurchase ? viewModel.getAllSuppliers() : viewModel.getAllCustomers())
                .observe(getViewLifecycleOwner(), list -> {
                    partnersCache.clear();
                    if (list != null) partnersCache.addAll(list);
                    List<String> names = new ArrayList<>();
                    for (Partner p : partnersCache) {
                        names.add(p.name);
                        if (selectedPartnerId != null && selectedPartnerId.equals(p.id)
                                && (actHeaderPartner.getText() == null || actHeaderPartner.getText().toString().trim().isEmpty())) {
                            actHeaderPartner.setText(p.name, false);
                        }
                    }
                    actHeaderPartner.setAdapter(new ArrayAdapter<>(requireContext(),
                            android.R.layout.simple_dropdown_item_1line, names));
                    actHeaderPartner.setOnItemClickListener((parent, v, pos, id) -> {
                        if (pos >= 0 && pos < partnersCache.size()) {
                            selectedPartnerId = partnersCache.get(pos).id;
                        }
                    });
                });

        btnSaveHeader.setOnClickListener(v -> saveHeaderSettings());
    }

    private void applyPaymentStyling() {
        boolean isCash = "CASH".equals(selectedPaymentType);
        int emerald = ContextCompat.getColor(requireContext(), R.color.primary_color);
        int coral = ContextCompat.getColor(requireContext(), R.color.debit_color);
        int emeraldBg = ContextCompat.getColor(requireContext(), R.color.pastel_emerald_bg);
        int roseBg = ContextCompat.getColor(requireContext(), R.color.pastel_rose_bg);
        int neutralBg = ContextCompat.getColor(requireContext(), R.color.colorSurfaceVariant);
        int muted = ContextCompat.getColor(requireContext(), R.color.secondary_text_color);
        int strokeMuted = ContextCompat.getColor(requireContext(), R.color.card_stroke_color);

        cardHeaderCash.setCardBackgroundColor(isCash ? emeraldBg : neutralBg);
        cardHeaderCash.setStrokeColor(isCash ? emerald : strokeMuted);
        cardHeaderCash.setStrokeWidth(isCash ? dp(1.5f) : dp(1f));
        tvHeaderCash.setTextColor(isCash ? emerald : muted);

        cardHeaderCredit.setCardBackgroundColor(!isCash ? roseBg : neutralBg);
        cardHeaderCredit.setStrokeColor(!isCash ? coral : strokeMuted);
        cardHeaderCredit.setStrokeWidth(!isCash ? dp(1.5f) : dp(1f));
        tvHeaderCredit.setTextColor(!isCash ? coral : muted);
    }

    private void saveHeaderSettings() {
        String typedName = actHeaderPartner.getText() != null ? actHeaderPartner.getText().toString().trim() : "";
        String resolvedPartnerId = null;
        if (!typedName.isEmpty()) {
            for (Partner p : partnersCache) {
                if (p.name != null && p.name.equalsIgnoreCase(typedName)) {
                    if(resolvedPartnerId==null) resolvedPartnerId=p.id;
                    if(p.id.equals(selectedPartnerId)){
                        resolvedPartnerId=p.id;
                        break;
                    }
                }
            }
        }

        if ("CREDIT".equals(selectedPaymentType) && resolvedPartnerId == null) {
            Toast.makeText(requireContext(), R.string.err_credit_requires_partner, Toast.LENGTH_SHORT).show();
            return;
        }

        double discount = 0.0;
        if (tilHeaderDiscount.getVisibility() == View.VISIBLE && etHeaderDiscount.getText() != null) {
            String dStr = etHeaderDiscount.getText().toString().trim().replace(",", "");
            if (!dStr.isEmpty()) {
                try { discount = Math.max(0.0, Double.parseDouble(dStr)); } catch (NumberFormatException ignored) {}
            }
        }

        tilHeaderDiscount.setError(null);
        if (discount > 0.0 && currentSubTotal > 0.0 && !PosGuardHelper.isDiscountAllowed(currentUser, currentSubTotal, discount)) {
            if (!isPurchase && !viewModel.quotationMode && currentUser!=null
                    && currentUser.canApplyDiscount && discount<=currentSubTotal) {
                Toast.makeText(requireContext(), R.string.sale_limit200, Toast.LENGTH_LONG).show();
            } else if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canApplyDiscount) {
                tilHeaderDiscount.setError(getString(R.string.err_no_discount_permission));
            } else {
                double maxPct = (currentUser == null || currentUser.isSuperAdmin) ? 100.0 : currentUser.maxDiscountPercent;
                tilHeaderDiscount.setError(getString(R.string.err_discount_exceeds_limit_fmt, formatNum(maxPct)));
            }
            if(tilHeaderDiscount.getError()!=null)return;
        }
        tilHeaderDiscount.setError(null);

        viewModel.updateInvoiceHeaderFull(resolvedPartnerId, selectedPaymentType, discount);
        dismiss();
    }

    private String formatNum(double val) {
        if (val == Math.floor(val)) return String.format(Locale.US, "%.0f", val);
        return String.format(Locale.US, "%.2f", val);
    }

    private int dp(float val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }
}
