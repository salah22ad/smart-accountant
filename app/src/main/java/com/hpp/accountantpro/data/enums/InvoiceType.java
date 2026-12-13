package com.hpp.accountantpro.data.enums;

import android.content.Context;
import androidx.annotation.StringRes;
import com.google.gson.annotations.SerializedName;
import com.hpp.accountantpro.R;

public enum InvoiceType {
    @SerializedName("SALES")
    SALES(R.string.invoice_type_sales, "Sales Invoice"),

    @SerializedName("PURCHASE")
    PURCHASE(R.string.invoice_type_purchase, "Purchase Invoice"),

    @SerializedName("SALES_RETURN")
    SALES_RETURN(R.string.invoice_type_sales_return, "Sales Return"),

    @SerializedName("PURCHASE_RETURN")
    PURCHASE_RETURN(R.string.invoice_type_purchase_return, "Purchase Return"),

    @SerializedName("QUOTATION")
    QUOTATION(R.string.invoice_type_quotation, "Quotation");

    @StringRes
    private final int labelRes;
    private final String defaultName;

    InvoiceType(@StringRes int labelRes, String defaultName) {
        this.labelRes = labelRes;
        this.defaultName = defaultName;
    }

    @StringRes
    public int getLabelRes() {
        return labelRes;
    }

    public String getDisplayName(Context context) {
        return context != null ? context.getString(labelRes) : defaultName;
    }

    @Override
    public String toString() {
        return defaultName;
    }
}
