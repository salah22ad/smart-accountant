package com.hpp.accountantpro.data.enums;
import com.google.gson.annotations.SerializedName;

public enum AccountType {
    @SerializedName("ASSET") ASSET("أصول"),
    @SerializedName("LIABILITY") LIABILITY("خصوم"),
    @SerializedName("EQUITY") EQUITY("حقوق ملكية"),
    @SerializedName("REVENUE") REVENUE("إيرادات"),
    @SerializedName("EXPENSE") EXPENSE("مصروفات");

    private final String arabicName;
    AccountType(String arabicName) { this.arabicName = arabicName; }
    @Override public String toString() { return arabicName; }
}