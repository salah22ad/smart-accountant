package com.hpp.accountantpro.data.enums;

import android.content.Context;
import androidx.annotation.StringRes;
import com.google.gson.annotations.SerializedName;
import com.hpp.accountantpro.R;

public enum AccountNature {
    @SerializedName("DEBIT")
    DEBIT(R.string.account_nature_debit, "Debit"),

    @SerializedName("CREDIT")
    CREDIT(R.string.account_nature_credit, "Credit");

    @StringRes
    private final int labelRes;
    private final String defaultName;

    AccountNature(@StringRes int labelRes, String defaultName) {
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
