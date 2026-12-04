package com.hpp.accountantpro.data.models;

import androidx.room.Embedded;
import com.hpp.accountantpro.data.entities.Product;

public class ProductWithStock {
    @Embedded
    public Product product;

    // مجموع الكميات في كل المخازن لهذا الصنف
    public double totalQuantity;
}