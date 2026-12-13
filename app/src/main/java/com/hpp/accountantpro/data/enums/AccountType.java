package com.hpp.accountantpro.data.enums;

import android.content.Context;
import androidx.annotation.StringRes;
import com.google.gson.annotations.SerializedName;
import com.hpp.accountantpro.R;

public enum AccountType {
    @SerializedName("ASSET") ASSET(R.string.account_type_asset, "Assets"),
    @SerializedName("LIABILITY") LIABILITY(R.string.account_type_liability, "Liabilities"),
    @SerializedName("EQUITY") EQUITY(R.string.account_type_equity, "Equity"),
    @SerializedName("REVENUE") REVENUE(R.string.account_type_revenue, "Revenues"),
    @SerializedName("EXPENSE") EXPENSE(R.string.account_type_expense, "Expenses");

    @StringRes
    private final int labelRes;
    private final String defaultName;

    AccountType(@StringRes int labelRes, String defaultName) {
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
