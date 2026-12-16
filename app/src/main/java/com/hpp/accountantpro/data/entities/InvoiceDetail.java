package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "invoice_details",
    foreignKeys = {
        @ForeignKey(entity = InvoiceHeader.class, parentColumns = "id", childColumns = "invoice_id", onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = Product.class, parentColumns = "id", childColumns = "product_id"),
        @ForeignKey(entity = Store.class, parentColumns = "id", childColumns = "store_id")
    },
    indices = {
        @Index(value = "invoice_id"),
        @Index(value = "product_id"),
        @Index(value = "store_id")
    }
)
public class InvoiceDetail extends BaseEntity {

    @ColumnInfo(name = "invoice_id")
    @PropertyName("invoice_id")
    @SerializedName("invoice_id")
    public String invoiceId; // UUID

    @ColumnInfo(name = "product_id")
    @PropertyName("product_id")
    @SerializedName("product_id")
    public String productId; // UUID

    @ColumnInfo(name = "store_id")
    @PropertyName("store_id")
    @SerializedName("store_id")
    public String storeId; // UUID

    @ColumnInfo(name = "unit_name")
    @PropertyName("unit_name")
    @SerializedName("unit_name")
    public String unitName;

    @ColumnInfo(name = "unit_id")
    @PropertyName("unit_id")
    @SerializedName("unit_id")
    public String unitId; // null = base unit, UUID = product_units.id

    @ColumnInfo(name = "conversion_factor")
    @PropertyName("conversion_factor")
    @SerializedName("conversion_factor")
    public double conversionFactor = 1.0;

    @ColumnInfo(name = "quantity")
    @PropertyName("quantity")
    @SerializedName("quantity")
    public double quantity;

    @ColumnInfo(name = "price")
    @PropertyName("price")
    @SerializedName("price")
    public double price;

    @ColumnInfo(name = "cost_price")
    @PropertyName("cost_price")
    @SerializedName("cost_price")
    public double costPrice;

    @ColumnInfo(name = "discount")
    @PropertyName("discount")
    @SerializedName("discount")
    public double discount;

    @ColumnInfo(name = "tax_amount")
    @PropertyName("tax_amount")
    @SerializedName("tax_amount")
    public double taxAmount;

    @ColumnInfo(name = "total")
    @PropertyName("total")
    @SerializedName("total")
    public double total;

    public InvoiceDetail() {
        super();
    }
}
