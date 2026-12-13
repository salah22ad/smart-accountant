package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "vouchers",
    foreignKeys = {
        @ForeignKey(entity = Box.class, parentColumns = "id", childColumns = "box_id"),
        @ForeignKey(entity = Partner.class, parentColumns = "id", childColumns = "partner_id"),
        @ForeignKey(entity = User.class, parentColumns = "id", childColumns = "user_id")
    },
    indices = {
        @Index(value = "box_id"),
        @Index(value = "partner_id"),
        @Index(value = "user_id"),
        @Index(value = "account_id"),
        @Index(value = "invoice_id")
    }
)
public class Voucher extends BaseEntity {

    @ColumnInfo(name = "voucher_number")
    @PropertyName("voucher_number")
    @SerializedName("voucher_number")
    public String voucherNumber;

    @ColumnInfo(name = "type")
    @PropertyName("type")
    @SerializedName("type")
    public String type; // RECEIPT, PAYMENT

    @ColumnInfo(name = "amount")
    @PropertyName("amount")
    @SerializedName("amount")
    public double amount;

    @ColumnInfo(name = "box_id")
    @PropertyName("box_id")
    @SerializedName("box_id")
    public String boxId;

    @ColumnInfo(name = "partner_id")
    @PropertyName("partner_id")
    @SerializedName("partner_id")
    public String partnerId;
    @ColumnInfo(name = "account_id")
    @PropertyName("account_id")
    @SerializedName("account_id")
    public String accountId;
    @ColumnInfo(name = "user_id")
    @PropertyName("user_id")
    @SerializedName("user_id")
    public String userId;

    @ColumnInfo(name = "description")
    @PropertyName("description")
    @SerializedName("description")
    public String description;

    @ColumnInfo(name = "date")
    @PropertyName("date")
    @SerializedName("date")
    public Long date;

    @ColumnInfo(name = "invoice_id")
    @PropertyName("invoice_id")
    @SerializedName("invoice_id")
    public String invoiceId;
    @ColumnInfo(name = "currency_amount")
    @PropertyName("currency_amount")
    @SerializedName("currency_amount")
    public double currencyAmount; // المبلغ بالعملة الأجنبية
    @ColumnInfo(name = "currency_symbol")
    @PropertyName("currency_symbol")
    @SerializedName("currency_symbol")
    public String currencySymbol; // رمز العملة
    @ColumnInfo(name = "exchange_rate")
    @PropertyName("exchange_rate")
    @SerializedName("exchange_rate")
    public double exchangeRate;
    public Voucher() {
        super();
        this.date = System.currentTimeMillis();
    }
}