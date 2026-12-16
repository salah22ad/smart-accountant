package com.hpp.accountantpro.data.relations;

import androidx.room.ColumnInfo;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

/**
 * هذا الكلاس ليس جدولاً في قاعدة البيانات، بل هو (DTO)
 * يستخدم لاستقبال البيانات المدمجة من جدول التفاصيل وجدول المنتجات.
 * تم تطبيق نفس معايير الحماية (SerializedName) لضمان عدم ضياع البيانات عند التشفير.
 */
public class InvoiceDetailItem {

    @ColumnInfo(name = "id")
    @PropertyName("id")
    @SerializedName("id")
    public String id; // UUID الخاص بسطر التفاصيل (لأجل الحذف أو التعديل)

    @ColumnInfo(name = "invoice_id")
    @PropertyName("invoice_id")
    @SerializedName("invoice_id")
    public String invoiceId;

    // هذا الحقل يأتي من جدول المنتجات (Products) عبر JOIN
    @ColumnInfo(name = "product_name")
    @PropertyName("product_name")
    @SerializedName("product_name")
    public String productName;

    @ColumnInfo(name = "quantity")
    @PropertyName("quantity")
    @SerializedName("quantity")
    public double quantity;
    @ColumnInfo(name = "product_id")
    @PropertyName("product_id")
    @SerializedName("product_id")
    public String productId;

    @ColumnInfo(name = "price")
    @PropertyName("price")
    @SerializedName("price")
    public double price;

    @ColumnInfo(name = "total")
    @PropertyName("total")
    @SerializedName("total")
    public double total;
    @ColumnInfo(name = "store_id")
    @PropertyName("store_id")
    @SerializedName("store_id")
    public String storeId;

    @ColumnInfo(name = "unit_name")
    @PropertyName("unit_name")
    @SerializedName("unit_name")
    public String unitName;

    @ColumnInfo(name = "unit_id")
    @PropertyName("unit_id")
    @SerializedName("unit_id")
    public String unitId;

    @ColumnInfo(name = "conversion_factor")
    @PropertyName("conversion_factor")
    @SerializedName("conversion_factor")
    public double conversionFactor = 1.0;

    // كونستركتور فارغ مطلوب لعمليات التحويل (Serialization)
    public InvoiceDetailItem() {
    }
}