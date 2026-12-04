package com.hpp.accountantpro.data.enums;

import com.google.gson.annotations.SerializedName;

public enum InvoiceType {
    @SerializedName("SALES")
    SALES("فاتورة مبيعات"),          // فاتورة مبيعات
    
    @SerializedName("PURCHASE")
    PURCHASE("فاتورة مشتريات"),       // فاتورة مشتريات
    
    @SerializedName("SALES_RETURN")
    SALES_RETURN("مرتجع مبيعات"),   // مرتجع مبيعات
    
    @SerializedName("PURCHASE_RETURN")
    PURCHASE_RETURN("مرتجع مشتريات"),// مرتجع مشتريات
    
    @SerializedName("QUOTATION")
    QUOTATION("عرض سعر")  ;

    private final String arabicName;

    InvoiceType(String arabicName) {
        this.arabicName = arabicName;
    }

    @Override
    public String toString() {
        return arabicName;
    }
}