package com.hpp.accountantpro.data.enums;

import android.content.Context;
import androidx.annotation.StringRes;
import com.google.gson.annotations.SerializedName;
import com.hpp.accountantpro.R;

public enum PartnerType {
    @SerializedName("CUSTOMER")
    CUSTOMER(R.string.customer, "Customer"),

    @SerializedName("SUPPLIER")
    SUPPLIER(R.string.supplier, "Supplier"),

    @SerializedName("BOTH")
    BOTH(R.string.partner_type_both, "Customer & Supplier");

    @StringRes
    private final int labelRes;
    private final String defaultName;

    PartnerType(@StringRes int labelRes, String defaultName) {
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
