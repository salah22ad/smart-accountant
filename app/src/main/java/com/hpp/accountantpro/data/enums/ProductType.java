package com.hpp.accountantpro.data.enums;

import android.content.Context;
import androidx.annotation.StringRes;
import com.google.gson.annotations.SerializedName;
import com.hpp.accountantpro.R;

public enum ProductType {
    @SerializedName("GOODS")
    GOODS(R.string.product_type_goods, "Inventory Item"),

    @SerializedName("SERVICE")
    SERVICE(R.string.product_type_service, "Service Item");

    @StringRes
    private final int labelRes;
    private final String defaultName;

    ProductType(@StringRes int labelRes, String defaultName) {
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
