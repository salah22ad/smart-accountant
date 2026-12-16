package com.hpp.accountantpro.data.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.ProductUnit;

/**
 * نتيجة البحث الموحد بالباركود عبر جدولي products و product_units.
 * إذا كانت matchedUnit == null فالمطابقة على باركود الوحدة الأساسية.
 */
public class BarcodeMatch {

    @NonNull
    public final Product product;

    @Nullable
    public final ProductUnit matchedUnit;

    public BarcodeMatch(@NonNull Product product, @Nullable ProductUnit matchedUnit) {
        this.product = product;
        this.matchedUnit = matchedUnit;
    }

    public boolean isPackagingUnit() {
        return matchedUnit != null;
    }
}
