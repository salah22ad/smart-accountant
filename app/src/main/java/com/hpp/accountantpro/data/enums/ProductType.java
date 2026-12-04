package com.hpp.accountantpro.data.enums;

import com.google.gson.annotations.SerializedName;

public enum ProductType {
    @SerializedName("GOODS")
    GOODS("سلعة مخزنية"),      // سلعة مخزنية (لها رصيد)
    
    @SerializedName("SERVICE")
    SERVICE("سلعة خدمبة") ;    // خدمة (ليس لها رصيد، مثل الصيانة أو التوصيل)

    private final String arabicName;

    ProductType(String arabicName) {
        this.arabicName = arabicName;
    }

    @Override
    public String toString() {
        return arabicName;
    }
}