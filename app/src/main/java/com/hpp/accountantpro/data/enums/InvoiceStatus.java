package com.hpp.accountantpro.data.enums;

import com.google.gson.annotations.SerializedName;

public enum InvoiceStatus {
    @SerializedName("DRAFT")
    DRAFT,    // مسودة (لم تؤثر على المخزون أو الحسابات بعد)
    
    @SerializedName("POSTED")
    POSTED,   // مرحلة (تم الحفظ والتأثير المالي والمخزني)
    
    @SerializedName("CANCELED")
    CANCELED  // ملغية (لا تؤثر، ولكن تبقى للأرشيف)
}