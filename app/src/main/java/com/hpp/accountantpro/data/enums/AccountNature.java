package com.hpp.accountantpro.data.enums;

import com.google.gson.annotations.SerializedName;

public enum AccountNature {
    @SerializedName("DEBIT")
    DEBIT("مدين"),  // طبيعة الأصول والمصروفات

    @SerializedName("CREDIT")
    CREDIT("دائن");  // طبيعة الخصوم والإيرادات وحقوق الملكية

    private final String arabicName;

    AccountNature(String arabicName) {
        this.arabicName = arabicName;
    }

    @Override
    public String toString() {
        return arabicName;
    }
}