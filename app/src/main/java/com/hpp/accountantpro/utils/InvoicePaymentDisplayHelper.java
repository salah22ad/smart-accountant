package com.hpp.accountantpro.utils;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.data.enums.InvoiceType;

import java.util.List;

public final class InvoicePaymentDisplayHelper {

    private InvoicePaymentDisplayHelper() {}

    public static final class Summary {
        public double totalTendered;
        public double totalChangeReturned;
        public double creditedToAccount;
        public int paymentLegsCount;
        public boolean hasForeignLeg;
        public boolean isPurchase;
        public boolean showExtendedSummary;
        public String baseSymbol = "";
    }

    public static boolean isReturn(@Nullable InvoiceHeader header) {
        if (header == null || header.type == null) return false;
        return InvoiceType.SALES_RETURN.name().equals(header.type)
                || InvoiceType.PURCHASE_RETURN.name().equals(header.type);
    }

    public static boolean isChangeVoucher(@Nullable Context context,
                                          @Nullable InvoiceHeader header,
                                          @Nullable Voucher v) {
        if (v == null || isReturn(header)) return false;
        if (header != null && header.type != null) {
            if (InvoiceType.SALES.name().equals(header.type) && "PAYMENT".equalsIgnoreCase(v.type)) {
                return true;
            }
            if (InvoiceType.PURCHASE.name().equals(header.type) && "RECEIPT".equalsIgnoreCase(v.type)) {
                return true;
            }
        }
        if (context != null && v.description != null) {
            String chgSales = context.getString(R.string.voucher_change_prefix_sales);
            String chgPur = context.getString(R.string.voucher_change_prefix_purchase);
            return v.description.startsWith(chgSales) || v.description.startsWith(chgPur);
        }
        return false;
    }

    public static boolean isForeignVoucher(@Nullable Voucher v) {
        if (v == null) return false;
        return v.exchangeRate > 0.0
                && Math.abs(v.exchangeRate - 1.0) > 0.0001
                && v.currencyAmount > 0.0
                && Math.abs(v.currencyAmount - v.amount) > 0.009;
    }

    @NonNull
    public static String resolveBaseSymbol(@NonNull Context context) {
        String fallback = context.getString(R.string.default_currency_symbol);
        String sym = PrefsManager.getInstance(context).getString(PrefsManager.KEY_CURRENCY_SYMBOL, fallback);
        return (sym != null && !sym.trim().isEmpty()) ? sym.trim() : fallback;
    }

    @NonNull
    public static String formatVoucherAmount(@NonNull Context context,
                                             @NonNull Voucher v,
                                             boolean isChange,
                                             @NonNull String baseSymbol) {
        String sign = isChange ? "-" : "";
        String sym = (v.currencySymbol != null && !v.currencySymbol.trim().isEmpty())
                ? v.currencySymbol.trim()
                : baseSymbol;
        if (isForeignVoucher(v)) {
            return sign + UIHelper.formatSmartAmount(v.amount) + " " + baseSymbol;
        }
        double shown = (v.currencyAmount > 0.0 && Math.abs(v.currencyAmount - v.amount) <= 0.009)
                ? v.currencyAmount
                : v.amount;
        return sign + UIHelper.formatSmartAmount(shown) + " " + sym;
    }

    @NonNull
    public static String formatForeignConversionNote(@NonNull Context context,
                                                     @NonNull Voucher v,
                                                     @NonNull String baseSymbol) {
        String fSym = (v.currencySymbol != null && !v.currencySymbol.trim().isEmpty())
                ? v.currencySymbol.trim()
                : "";
        return context.getString(
                R.string.label_fx_conversion_fmt,
                UIHelper.formatSmartAmount(v.currencyAmount),
                fSym,
                UIHelper.formatSmartAmount(v.exchangeRate),
                UIHelper.formatSmartAmount(v.amount),
                baseSymbol
        );
    }

    @NonNull
    public static Summary summarize(@NonNull Context context,
                                    @NonNull InvoiceHeader header,
                                    @Nullable List<Voucher> vouchers) {
        Summary s = new Summary();
        s.baseSymbol = resolveBaseSymbol(context);
        s.isPurchase = InvoiceType.PURCHASE.name().equals(header.type);
        if (isReturn(header)) {
            s.totalTendered = Math.max(0.0, round2(header.paidAmount));
            return s;
        }

        boolean hasPartner = header.partnerId != null && !header.partnerId.trim().isEmpty();
        if (vouchers != null && !vouchers.isEmpty()) {
            double tendered = 0.0;
            double change = 0.0;
            for (Voucher v : vouchers) {
                if (v == null) continue;
                if (isChangeVoucher(context, header, v)) {
                    change = round2(change + Math.max(0.0, v.amount));
                } else {
                    tendered = round2(tendered + Math.max(0.0, v.amount));
                    s.paymentLegsCount++;
                    if (isForeignVoucher(v)) {
                        s.hasForeignLeg = true;
                    }
                }
            }
            s.totalTendered = tendered;
            s.totalChangeReturned = change;
            double netApplied = round2(tendered - change);
            if (hasPartner && netApplied > header.netAmount + 0.009) {
                s.creditedToAccount = round2(netApplied - header.netAmount);
            }
        } else {
            s.totalTendered = Math.max(0.0, round2(header.paidAmount));
            if (hasPartner && header.paidAmount > header.netAmount + 0.009) {
                s.creditedToAccount = round2(header.paidAmount - header.netAmount);
            }
        }

        s.showExtendedSummary = s.hasForeignLeg
                || s.paymentLegsCount > 1
                || s.totalChangeReturned > 0.009
                || s.creditedToAccount > 0.009;
        return s;
    }

    private static double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
