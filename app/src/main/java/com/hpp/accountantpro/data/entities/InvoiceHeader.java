package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "invoice_headers",
    foreignKeys = {
        @ForeignKey(entity = Partner.class, parentColumns = "id", childColumns = "partner_id"),
        @ForeignKey(entity = Box.class, parentColumns = "id", childColumns = "box_id"),
        @ForeignKey(entity = User.class, parentColumns = "id", childColumns = "user_id")
    },
    indices = {
        @Index(value = "partner_id"),
        @Index(value = "box_id"),
        @Index(value = "user_id"),
        @Index(value = "currency_id"),
        @Index(value = "date"),
        @Index(value = "status")
    }
)
public class InvoiceHeader extends BaseEntity {

    @ColumnInfo(name = "invoice_number")
    @PropertyName("invoice_number")
    @SerializedName("invoice_number")
    public String invoiceNumber;

    @ColumnInfo(name = "date")
    @PropertyName("date")
    @SerializedName("date")
    public Long date;

    @ColumnInfo(name = "type")
    @PropertyName("type")
    @SerializedName("type")
    public String type; // SALES, PURCHASE, SALES_RETURN, PURCHASE_RETURN, QUOTATION

    @ColumnInfo(name = "status")
    @PropertyName("status")
    @SerializedName("status")
    public String status; // DRAFT, POSTED, CANCELED

    @ColumnInfo(name = "payment_type")
    @PropertyName("payment_type")
    @SerializedName("payment_type")
    public String paymentType; // CASH, CREDIT

    @ColumnInfo(name = "partner_id")
    @PropertyName("partner_id")
    @SerializedName("partner_id")
    public String partnerId; // UUID

    @ColumnInfo(name = "user_id")
    @PropertyName("user_id")
    @SerializedName("user_id")
    public String userId; // UUID

    @ColumnInfo(name = "box_id")
    @PropertyName("box_id")
    @SerializedName("box_id")
    public String boxId; // UUID

    @ColumnInfo(name = "currency_id")
    @PropertyName("currency_id")
    @SerializedName("currency_id")
    public String currencyId; // UUID

    @ColumnInfo(name = "reference_invoice_id")
    @PropertyName("reference_invoice_id")
    @SerializedName("reference_invoice_id")
    public String referenceInvoiceId; // For returns linked to original invoice

    @ColumnInfo(name = "notes")
    @PropertyName("notes")
    @SerializedName("notes")
    public String notes;

    @ColumnInfo(name = "exchange_rate")
    @PropertyName("exchange_rate")
    @SerializedName("exchange_rate")
    public double exchangeRate = 1.0;

    @ColumnInfo(name = "received_amount")
    @PropertyName("received_amount")
    @SerializedName("received_amount")
    public double receivedAmount;

    @ColumnInfo(name = "local_equivalent")
    @PropertyName("local_equivalent")
    @SerializedName("local_equivalent")
    public double localEquivalent;

    @ColumnInfo(name = "total_amount")
    @PropertyName("total_amount")
    @SerializedName("total_amount")
    public double totalAmount;

    @ColumnInfo(name = "discount_amount")
    @PropertyName("discount_amount")
    @SerializedName("discount_amount")
    public double discountAmount;

    @ColumnInfo(name = "total_discount")
    @PropertyName("total_discount")
    @SerializedName("total_discount")
    public double totalDiscount;

    @ColumnInfo(name = "tax_amount")
    @PropertyName("tax_amount")
    @SerializedName("tax_amount")
    public double taxAmount;

    @ColumnInfo(name = "net_amount")
    @PropertyName("net_amount")
    @SerializedName("net_amount")
    public double netAmount;

    @ColumnInfo(name = "paid_amount")
    @PropertyName("paid_amount")
    @SerializedName("paid_amount")
    public double paidAmount;

    @ColumnInfo(name = "remaining_amount")
    @PropertyName("remaining_amount")
    @SerializedName("remaining_amount")
    public double remainingAmount;

    public InvoiceHeader() {
        super();
    }
}
