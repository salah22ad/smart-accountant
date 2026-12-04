package com.hpp.accountantpro.data.enums;

import com.google.gson.annotations.SerializedName;

public enum PartnerType {
    @SerializedName("CUSTOMER")
    CUSTOMER("عميل"),   // عميل
    
    @SerializedName("SUPPLIER")
    SUPPLIER("مورد"),   // مورد
    
    @SerializedName("BOTH")
    BOTH("عميل ومورد") ;       // عميل ومورد في آن واحد


    private final String arabicName;

    PartnerType(String arabicName) {
        this.arabicName = arabicName;
    }

    @Override
    public String toString() {
        return arabicName;
    }
}