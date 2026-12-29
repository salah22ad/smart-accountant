package com.hpp.accountantpro.utils;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class DocumentPreviewHelper {

    private DocumentPreviewHelper() {}

    public static void showInvoicePreview(@NonNull Activity activity,
                                          @NonNull String invoiceId,
                                          @Nullable User currentUser) {
        AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(activity.getApplicationContext());
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(invoiceId);
            if (header == null) return;
            List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(invoiceId);
            if (details == null) details = new ArrayList<>();
            String partnerName = null;
            if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                Partner p = db.partnerDao().getPartnerByIdSync(header.partnerId);
                if (p != null) partnerName = p.name;
            }
            User docUser = (header.userId != null && !header.userId.trim().isEmpty())
                    ? db.userDao().getUserByIdSync(header.userId)
                    : currentUser;
            if (docUser == null) docUser = currentUser;
            List<Voucher> vouchers = db.voucherDao().getVouchersByInvoiceIdSync(invoiceId);
            Map<String, String> boxNames = new HashMap<>();
            List<Box> boxes = db.boxDao().getAllBoxesSync();
            if (boxes != null) {
                for (Box b : boxes) {
                    if (b != null && b.id != null) boxNames.put(b.id, b.name != null ? b.name : "");
                }
            }

            final List<InvoiceDetailItem> finalDetails = details;
            final String finalPartnerName = partnerName;
            final User finalUser = docUser;
            final List<Voucher> finalVouchers = vouchers;
            final Map<String, String> finalBoxNames = boxNames;

            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                renderInvoiceSheet(activity, header, finalDetails, finalPartnerName, finalUser, finalVouchers, finalBoxNames);
            });
        });
    }

    public static void showVoucherPreview(@NonNull Activity activity,
                                          @NonNull String voucherId,
                                          @Nullable User currentUser) {
        AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(activity.getApplicationContext());
            Voucher voucher = db.voucherDao().getVoucherByIdSync(voucherId);
            if (voucher == null) return;
            String partnerName = null;
            String accountName = null;
            String boxName = null;
            if (voucher.partnerId != null && !voucher.partnerId.trim().isEmpty()) {
                Partner p = db.partnerDao().getPartnerByIdSync(voucher.partnerId);
                if (p != null) partnerName = p.name;
            }
            if (voucher.accountId != null && !voucher.accountId.trim().isEmpty()) {
                Account a = db.accountDao().getAccountByIdSync(voucher.accountId);
                if (a != null) accountName = a.name;
            }
            if (voucher.boxId != null && !voucher.boxId.trim().isEmpty()) {
                Box b = db.boxDao().getBoxByIdSync(voucher.boxId);
                if (b != null) boxName = b.name;
            }
            User docUser = (voucher.userId != null && !voucher.userId.trim().isEmpty())
                    ? db.userDao().getUserByIdSync(voucher.userId)
                    : currentUser;
            if (docUser == null) docUser = currentUser;

            final String fPartner = partnerName;
            final String fAccount = accountName;
            final String fBox = boxName;
            final User fUser = docUser;

            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                renderVoucherSheet(activity, voucher, fPartner, fAccount, fBox, fUser);
            });
        });
    }

    private static void renderInvoiceSheet(Activity activity,
                                           InvoiceHeader header,
                                           List<InvoiceDetailItem> details,
                                           @Nullable String partnerName,
                                           @Nullable User docUser,
                                           @Nullable List<Voucher> vouchers,
                                           @Nullable Map<String, String> boxNames) {
        boolean rtl = isRtl(activity);
        BottomSheetDialog dialog = new com.hpp.accountantpro.ui.base.SurfaceSheet(activity);
        LinearLayout root = createRootContainer(activity, rtl);
        ScrollView scroll = new ScrollView(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);

        String invType = header.type != null ? header.type : InvoiceType.SALES.name();
        boolean isPurchaseLike = InvoiceType.PURCHASE.name().equals(invType)
                || InvoiceType.PURCHASE_RETURN.name().equals(invType);
        String docTitle;
        if (InvoiceType.PURCHASE.name().equals(invType)) docTitle = activity.getString(R.string.pdf_purchase_invoice);
        else if (InvoiceType.SALES_RETURN.name().equals(invType)) docTitle = activity.getString(R.string.pdf_sales_return_invoice);
        else if (InvoiceType.PURCHASE_RETURN.name().equals(invType)) docTitle = activity.getString(R.string.pdf_purchase_return_invoice);
        else docTitle = activity.getString(R.string.pdf_sales_tax_invoice);

        addShopHeader(activity, body, docTitle);
        String invNum = header.invoiceNumber != null ? header.invoiceNumber : "-";
        long dt = header.date != null ? header.date : System.currentTimeMillis();
        String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(dt));
        String displayPartner = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : ((header.partnerId != null && !header.partnerId.trim().isEmpty())
                ? activity.getString(isPurchaseLike ? R.string.registered_supplier : R.string.registered_customer)
                : activity.getString(isPurchaseLike ? R.string.cash_supplier : R.string.cash_customer));

        addKeyValueRow(activity, body, activity.getString(R.string.label_invoice_number_colon), invNum, false);
        addKeyValueRow(activity, body, activity.getString(R.string.label_date_colon), dateStr, false);
        addKeyValueRow(activity, body, activity.getString(isPurchaseLike ? R.string.label_supplier_colon : R.string.label_customer_colon), displayPartner, false);
        addKeyValueRow(activity, body, activity.getString(R.string.label_user_colon), docUser != null && docUser.fullName != null ? docUser.fullName : "-", false);
        addDivider(activity, body);

        for (InvoiceDetailItem item : details) {
            String qty = UnitConversionHelper.formatQty(item.quantity)
                    + (item.unitName != null && !item.unitName.trim().isEmpty() ? (" " + item.unitName.trim()) : "");
            String left = (item.productName != null ? item.productName : "-") + " (" + qty + " x " + UIHelper.formatSmartAmount(item.price) + ")";
            addKeyValueRow(activity, body, left, UIHelper.formatSmartAmount(item.total), false);
        }

        InvoicePaymentDisplayHelper.Summary paySummary =
                InvoicePaymentDisplayHelper.summarize(activity, header, vouchers);
        String payBaseCur = paySummary.baseSymbol;

        addDivider(activity, body);
        addKeyValueRow(activity, body, activity.getString(R.string.label_total_colon), UIHelper.formatSmartAmount(header.totalAmount), false);
        if (header.discountAmount > 0.001) {
            addKeyValueRow(activity, body, activity.getString(R.string.label_discount_colon), UIHelper.formatSmartAmount(header.discountAmount), false);
        }
        if (header.taxAmount > 0.001) {
            addKeyValueRow(activity, body, activity.getString(R.string.label_tax_colon), UIHelper.formatSmartAmount(header.taxAmount), false);
        }
        addKeyValueRow(activity, body, activity.getString(R.string.label_net_colon), UIHelper.formatSmartAmount(header.netAmount) + " " + payBaseCur, true);
        if (paySummary.showExtendedSummary) {
            addKeyValueRow(activity, body, activity.getString(R.string.label_total_tendered_colon), UIHelper.formatSmartAmount(paySummary.totalTendered) + " " + payBaseCur, false);
        }
        addKeyValueRow(activity, body, activity.getString(R.string.label_paid_colon), UIHelper.formatSmartAmount(header.paidAmount) + " " + payBaseCur, false);
        if (paySummary.totalChangeReturned > 0.009) {
            addColoredKeyValueRow(activity, body,
                    activity.getString(R.string.label_change_returned_colon),
                    UIHelper.formatSmartAmount(paySummary.totalChangeReturned) + " " + payBaseCur,
                    ContextCompat.getColor(activity, R.color.icon_purchases), true);
        }
        if (paySummary.creditedToAccount > 0.009) {
            int credRes = paySummary.isPurchase
                    ? R.string.label_credited_to_supplier_colon
                    : R.string.label_credited_to_account_colon;
            addColoredKeyValueRow(activity, body,
                    activity.getString(credRes),
                    UIHelper.formatSmartAmount(paySummary.creditedToAccount) + " " + payBaseCur,
                    ContextCompat.getColor(activity, R.color.credit_color), true);
        }
        if (header.remainingAmount > 0.009) {
            addColoredKeyValueRow(activity, body,
                    activity.getString(R.string.label_remaining_colon),
                    UIHelper.formatSmartAmount(header.remainingAmount) + " " + payBaseCur,
                    ContextCompat.getColor(activity, R.color.debit_color), false);
        }

        if (vouchers != null && !vouchers.isEmpty()) {
            addDivider(activity, body);
            TextView tvPayHeader = new TextView(activity);
            tvPayHeader.setText(activity.getString(R.string.label_payments_breakdown));
            tvPayHeader.setTextSize(13f);
            tvPayHeader.setTypeface(tvPayHeader.getTypeface(), Typeface.BOLD);
            tvPayHeader.setTextColor(ContextCompat.getColor(activity, R.color.primary_text_color));
            tvPayHeader.setPadding(0, dp(activity, 2), 0, dp(activity, 4));
            body.addView(tvPayHeader);

            for (Voucher v : vouchers) {
                if (v == null) continue;
                boolean isChange = InvoicePaymentDisplayHelper.isChangeVoucher(activity, header, v);
                String vNum = v.voucherNumber != null ? v.voucherNumber : "-";
                String bName = (boxNames != null && v.boxId != null && boxNames.containsKey(v.boxId))
                        ? boxNames.get(v.boxId) : "-";
                String typeTag = isChange
                        ? activity.getString(R.string.label_change_returned_short)
                        : activity.getString("PAYMENT".equalsIgnoreCase(v.type)
                                ? R.string.label_voucher_payment_short
                                : R.string.label_voucher_receipt_short);
                String rowTitle = vNum + " | " + bName + " (" + typeTag + ")";
                String rowAmt = InvoicePaymentDisplayHelper.formatVoucherAmount(activity, v, isChange, payBaseCur);
                addColoredKeyValueRow(activity, body, rowTitle, rowAmt,
                        ContextCompat.getColor(activity, isChange ? R.color.icon_purchases : R.color.primary_text_color),
                        isChange);
                if (InvoicePaymentDisplayHelper.isForeignVoucher(v)) {
                    TextView tvFx = new TextView(activity);
                    tvFx.setText(InvoicePaymentDisplayHelper.formatForeignConversionNote(activity, v, payBaseCur));
                    tvFx.setTextSize(11.5f);
                    tvFx.setTextColor(ContextCompat.getColor(activity, R.color.secondary_text_color));
                    tvFx.setPaddingRelative(dp(activity, 8), 0, 0, dp(activity, 4));
                    body.addView(tvFx);
                }
            }
        }

        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        addActionButtons(activity, root, dialog,
                () -> {
                    ThermalPrinterManager printer = new ThermalPrinterManager(activity);
                    printer.printInvoiceReceipt(header, details, docUser, partnerName, vouchers, boxNames,
                            new ThermalPrinterManager.PrintCallback() {
                                @Override public void onSuccess(String message) {
                                    activity.runOnUiThread(() -> Toast.makeText(activity, message, Toast.LENGTH_SHORT).show());
                                }
                                @Override public void onError(String error) {
                                    activity.runOnUiThread(() -> Toast.makeText(activity, error, Toast.LENGTH_LONG).show());
                                }
                            });
                },
                () -> showPaperSizePicker(activity, size -> AppExecutors.get().io().execute(() -> {
                    File pdf = new PdfReportManager(activity.getApplicationContext())
                            .createInvoicePdfFile(header, details, docUser, partnerName, vouchers, boxNames, size);
                    openPdfFile(activity, pdf);
                })));

        AppFontHelper.applyFontToViewTree(activity, root);
        dialog.setContentView(root);
        dialog.show();
    }

    private static void renderVoucherSheet(Activity activity,
                                           Voucher voucher,
                                           @Nullable String partnerName,
                                           @Nullable String accountName,
                                           @Nullable String boxName,
                                           @Nullable User docUser) {
        boolean rtl = isRtl(activity);
        boolean isReceipt = "RECEIPT".equalsIgnoreCase(voucher.type);
        BottomSheetDialog dialog = new com.hpp.accountantpro.ui.base.SurfaceSheet(activity);
        LinearLayout root = createRootContainer(activity, rtl);
        ScrollView scroll = new ScrollView(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);

        String title = activity.getString(isReceipt ? R.string.voucher_btn_post_receipt : R.string.voucher_btn_post_payment);
        addShopHeader(activity, body, title);

        String vNum = voucher.voucherNumber != null ? voucher.voucherNumber : "-";
        long dt = voucher.date != null ? voucher.date : System.currentTimeMillis();
        String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(dt));
        String counterpart = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : ((accountName != null && !accountName.trim().isEmpty()) ? accountName.trim() : "-");
        String sym = (voucher.currencySymbol != null && !voucher.currencySymbol.trim().isEmpty())
                ? (" " + voucher.currencySymbol.trim()) : "";
        double shownAmt = voucher.currencyAmount > 0.0 ? voucher.currencyAmount : voucher.amount;

        addKeyValueRow(activity, body, activity.getString(R.string.label_voucher_number_colon), vNum, false);
        addKeyValueRow(activity, body, activity.getString(R.string.label_date_colon), dateStr, false);
        addKeyValueRow(activity, body, activity.getString(R.string.label_counterpart_colon), counterpart, false);
        addKeyValueRow(activity, body, activity.getString(R.string.label_box_bank_colon), boxName != null ? boxName : "-", false);
        addDivider(activity, body);
        addKeyValueRow(activity, body, activity.getString(R.string.label_amount_colon), UIHelper.formatSmartAmount(shownAmt) + sym, true);
        if (voucher.exchangeRate > 0.0 && Math.abs(voucher.exchangeRate - 1.0) > 0.0001) {
            addKeyValueRow(activity, body, activity.getString(R.string.label_exchange_rate_colon), UIHelper.formatSmartAmount(voucher.exchangeRate), false);
            addKeyValueRow(activity, body, activity.getString(R.string.label_local_equivalent_colon), UIHelper.formatSmartAmount(voucher.amount), false);
        }
        if (voucher.description != null && !voucher.description.trim().isEmpty()) {
            addKeyValueRow(activity, body, activity.getString(R.string.label_description_colon), voucher.description.trim(), false);
        }
        addKeyValueRow(activity, body, activity.getString(R.string.label_in_words_colon), Tafqeet.toWords(activity, Math.abs(voucher.amount)), false);
        addKeyValueRow(activity, body, activity.getString(R.string.label_user_colon), docUser != null && docUser.fullName != null ? docUser.fullName : "-", false);

        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        addActionButtons(activity, root, dialog,
                () -> {
                    ThermalPrinterManager printer = new ThermalPrinterManager(activity);
                    printer.printVoucherReceipt(voucher, partnerName, accountName, boxName, docUser,
                            new ThermalPrinterManager.PrintCallback() {
                                @Override public void onSuccess(String message) {
                                    activity.runOnUiThread(() -> Toast.makeText(activity, message, Toast.LENGTH_SHORT).show());
                                }
                                @Override public void onError(String error) {
                                    activity.runOnUiThread(() -> Toast.makeText(activity, error, Toast.LENGTH_LONG).show());
                                }
                            });
                },
                () -> showPaperSizePicker(activity, size -> AppExecutors.get().io().execute(() -> {
                    File pdf = new PdfReportManager(activity.getApplicationContext())
                            .createVoucherPdfFile(voucher, partnerName, accountName, boxName, docUser, size);
                    openPdfFile(activity, pdf);
                })));

        AppFontHelper.applyFontToViewTree(activity, root);
        dialog.setContentView(root);
        dialog.show();
    }

    private static LinearLayout createRootContainer(Activity activity, boolean rtl) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        int pad = dp(activity, 20);
        root.setPadding(pad, dp(activity, 14), pad, dp(activity, 18));
        root.setBackgroundColor(ContextCompat.getColor(activity, R.color.surface_color));
        return root;
    }

    private static void addShopHeader(Activity activity, LinearLayout parent, String docTitle) {
        PrefsManager prefs = PrefsManager.getInstance(activity);
        boolean rtl = isRtl(activity);
        String ar = prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, "").trim();
        String en = prefs.getString(PrefsManager.KEY_SHOP_NAME_EN, "").trim();
        String shopName = rtl ? (!ar.isEmpty() ? ar : (!en.isEmpty() ? en : activity.getString(R.string.app_name)))
                : (!en.isEmpty() ? en : (!ar.isEmpty() ? ar : activity.getString(R.string.app_name)));

        TextView tvShop = new TextView(activity);
        tvShop.setText(shopName);
        tvShop.setTextSize(17);
        tvShop.setTypeface(tvShop.getTypeface(), Typeface.BOLD);
        tvShop.setGravity(Gravity.CENTER);
        tvShop.setTextColor(ContextCompat.getColor(activity, R.color.primary_text_color));
        parent.addView(tvShop);

        String phone = prefs.getString(PrefsManager.KEY_PHONE, "").trim();
        if (!phone.isEmpty()) {
            TextView tvPhone = new TextView(activity);
            tvPhone.setText(phone);
            tvPhone.setTextSize(12);
            tvPhone.setGravity(Gravity.CENTER);
            tvPhone.setTextColor(ContextCompat.getColor(activity, R.color.secondary_text_color));
            parent.addView(tvPhone);
        }

        TextView tvDoc = new TextView(activity);
        tvDoc.setText(docTitle);
        tvDoc.setTextSize(15);
        tvDoc.setTypeface(tvDoc.getTypeface(), Typeface.BOLD);
        tvDoc.setGravity(Gravity.CENTER);
        tvDoc.setTextColor(ContextCompat.getColor(activity, R.color.primary_color));
        tvDoc.setPadding(0, dp(activity, 8), 0, dp(activity, 10));
        parent.addView(tvDoc);
        addDivider(activity, parent);
    }

    private static void addKeyValueRow(Activity activity, LinearLayout parent, String label, String value, boolean highlight) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(activity, 5), 0, dp(activity, 5));

        TextView tvLabel = new TextView(activity);
        tvLabel.setText(label);
        tvLabel.setTextSize(highlight ? 14 : 12.5f);
        tvLabel.setTextColor(ContextCompat.getColor(activity, highlight ? R.color.primary_color : R.color.secondary_text_color));
        if (highlight) tvLabel.setTypeface(tvLabel.getTypeface(), Typeface.BOLD);
        row.addView(tvLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));

        TextView tvVal = new TextView(activity);
        tvVal.setText(value);
        tvVal.setTextSize(highlight ? 14.5f : 12.5f);
        tvVal.setGravity(Gravity.END);
        tvVal.setTextColor(ContextCompat.getColor(activity, highlight ? R.color.primary_color : R.color.primary_text_color));
        if (highlight) tvVal.setTypeface(tvVal.getTypeface(), Typeface.BOLD);
        row.addView(tvVal, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        parent.addView(row);
    }

    private static void addColoredKeyValueRow(Activity activity, LinearLayout parent,
                                              String label, String value, int color, boolean bold) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(activity, 4), 0, dp(activity, 4));

        TextView tvLabel = new TextView(activity);
        tvLabel.setText(label);
        tvLabel.setTextSize(12.5f);
        tvLabel.setTextColor(color);
        if (bold) tvLabel.setTypeface(tvLabel.getTypeface(), Typeface.BOLD);
        row.addView(tvLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f));

        TextView tvVal = new TextView(activity);
        tvVal.setText(value);
        tvVal.setTextSize(12.5f);
        tvVal.setGravity(Gravity.END);
        tvVal.setTextColor(color);
        if (bold) tvVal.setTypeface(tvVal.getTypeface(), Typeface.BOLD);
        row.addView(tvVal, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        parent.addView(row);
    }

    private static void addDivider(Activity activity, LinearLayout parent) {
        View div = new View(activity);
        div.setBackgroundColor(ContextCompat.getColor(activity, R.color.divider_color));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.topMargin = dp(activity, 6);
        lp.bottomMargin = dp(activity, 6);
        parent.addView(div, lp);
    }

    private static void addActionButtons(Activity activity, LinearLayout root, BottomSheetDialog dialog,
                                         Runnable onThermal, Runnable onPdf) {
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(0, dp(activity, 12), 0, 0);

        MaterialButton btnThermal = new MaterialButton(activity);
        btnThermal.setText(activity.getString(R.string.btn_print_thermal));
        btnThermal.setInsetTop(0);
        btnThermal.setInsetBottom(0);
        btnThermal.setOnClickListener(v -> onThermal.run());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(dp(activity, 6));
        bar.addView(btnThermal, lp1);

        MaterialButton btnPdf = new MaterialButton(activity);
        btnPdf.setText(activity.getString(R.string.btn_export_pdf));
        btnPdf.setInsetTop(0);
        btnPdf.setInsetBottom(0);
        btnPdf.setBackgroundColor(Color.parseColor("#006C50"));
        btnPdf.setOnClickListener(v -> onPdf.run());
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.setMarginEnd(dp(activity, 6));
        bar.addView(btnPdf, lp2);

        MaterialButton btnClose = new MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnClose.setText(activity.getString(R.string.close));
        btnClose.setInsetTop(0);
        btnClose.setInsetBottom(0);
        btnClose.setOnClickListener(v -> dialog.dismiss());
        bar.addView(btnClose, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));

        root.addView(bar);
    }

    private static void openPdfFile(Activity activity, @Nullable File pdf) {
        activity.runOnUiThread(() -> {
            if (activity.isFinishing() || activity.isDestroyed() || pdf == null) return;
            try {
                Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".provider", pdf);
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(uri, "application/pdf");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.title_open_report)));
            } catch (Exception e) {
                Toast.makeText(activity, activity.getString(R.string.err_export_failed, e.getMessage()), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static boolean isRtl(Activity activity) {
        try {
            return activity.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static int dp(Activity activity, int v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }

    private static void showPaperSizePicker(Activity activity,
                                            java.util.function.Consumer<PdfReportManager.PaperSize> onSelected) {
        String saved = new PrefsManager(activity).getPdfPaperSize();
        PdfReportManager.PaperSize size = "A5".equalsIgnoreCase(saved)
                ? PdfReportManager.PaperSize.A5
                : PdfReportManager.PaperSize.A4;
        onSelected.accept(size);
    }

}
