package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "products",
    indices = {
        @Index(value = "barcode", unique = true),
        @Index(value = "category_name")
    }
)
public class Product extends BaseEntity {

    @ColumnInfo(name = "name")
    @SerializedName("name")
    public String name;

    @ColumnInfo(name = "barcode")
    @SerializedName("barcode")
    public String barcode;

    @ColumnInfo(name = "type")
    @SerializedName("type")
    public String type; // GOODS, SERVICE

    @ColumnInfo(name = "description")
    @SerializedName("description")
    public String description;

    @ColumnInfo(name = "image_path")
    @SerializedName("image_path")
    public String imagePath;

    @ColumnInfo(name = "image_media_id")
    @SerializedName("image_media_id")
    public String imageMediaId;

    @ColumnInfo(name = "image_hash")
    @SerializedName("image_hash")
    public String imageHash;

    @ColumnInfo(name = "cost_price")
    @SerializedName("cost_price")
    public double costPrice;

    @ColumnInfo(name = "sell_price_retail")
    @SerializedName("sell_price_retail")
    public double sellPriceRetail;

    @ColumnInfo(name = "sell_price_wholesale")
    @SerializedName("sell_price_wholesale")
    public double sellPriceWholesale;

    @ColumnInfo(name = "tax_percent")
    @SerializedName("tax_percent")
    public double taxPercent;

    @ColumnInfo(name = "unit_name")
    @SerializedName("unit_name")
    public String unitName;

    @ColumnInfo(name = "category_name")
    @SerializedName("category_name")
    public String categoryName;

    @ColumnInfo(name = "min_stock_alert")
    @SerializedName("min_stock_alert")
    public double minStockAlert;

    @ColumnInfo(name = "min_stock_alert_unit_id")
    @SerializedName("min_stock_alert_unit_id")
    public String minStockAlertUnitId;

    @ColumnInfo(name = "expiry_date")
    @SerializedName("expiry_date")
    public Long expiryDate;
    @ColumnInfo(name="expiry_warning_days") @SerializedName("expiry_warning_days") public Integer expiryWarningDays;

    @ColumnInfo(name = "default_store_id")
    @SerializedName("default_store_id")
    public String defaultStoreId; // UUID

    @ColumnInfo(name = "default_supplier_id")
    @SerializedName("default_supplier_id")
    public String defaultSupplierId; // UUID

    @ColumnInfo(name = "is_active")
    @SerializedName("is_active")
    public boolean isActive = true;

    public Product() {
        super();
        this.type = "GOODS";
        this.isActive = true;
    }
}
