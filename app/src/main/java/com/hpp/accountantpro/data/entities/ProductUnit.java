package com.hpp.accountantpro.data.entities;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;

import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

/**
 * وحدات التعبئة الإضافية للصنف (يدعم 1..N وحدة مثل: شدة، علبة، درزن، كرتون).
 * معامل التحويل (conversionFactor) يمثل دائماً عدد الوحدات الأساسية داخل 1 من هذه الوحدة (يجب أن يكون > 1).
 */
@Entity(
    tableName = "product_units",
    foreignKeys = @ForeignKey(
        entity = Product.class,
        parentColumns = "id",
        childColumns = "product_id",
        onDelete = ForeignKey.CASCADE
    ),
    indices = {
        @Index(value = "product_id"),
        @Index(value = "barcode", unique = true),
        @Index(value = {"product_id", "unit_name"}, unique = true)
    }
)
public class ProductUnit extends BaseEntity {

    @NonNull
    @ColumnInfo(name = "product_id")
    @PropertyName("product_id")
    @SerializedName("product_id")
    public String productId = "";

    @NonNull
    @ColumnInfo(name = "unit_name")
    @PropertyName("unit_name")
    @SerializedName("unit_name")
    public String unitName = "";

    @ColumnInfo(name = "conversion_factor")
    @PropertyName("conversion_factor")
    @SerializedName("conversion_factor")
    public double conversionFactor = 1.0;

    @ColumnInfo(name = "barcode")
    @PropertyName("barcode")
    @SerializedName("barcode")
    public String barcode;

    @ColumnInfo(name = "sell_price_retail")
    @PropertyName("sell_price_retail")
    @SerializedName("sell_price_retail")
    public double sellPriceRetail;

    @ColumnInfo(name = "sell_price_wholesale")
    @PropertyName("sell_price_wholesale")
    @SerializedName("sell_price_wholesale")
    public double sellPriceWholesale;

    @ColumnInfo(name = "cost_price")
    @PropertyName("cost_price")
    @SerializedName("cost_price")
    public double costPrice;

    @ColumnInfo(name = "is_default_purchase")
    @PropertyName("is_default_purchase")
    @SerializedName("is_default_purchase")
    public boolean isDefaultPurchase = false;

    @ColumnInfo(name = "sort_order")
    @PropertyName("sort_order")
    @SerializedName("sort_order")
    public int sortOrder = 0;

    public ProductUnit() {
        super();
    }
}
