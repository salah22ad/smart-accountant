package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "partners",
    foreignKeys = @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "account_id"),
    indices = {@Index("phone"), @Index("account_id")}
)
public class Partner extends BaseEntity {

    @ColumnInfo(name = "name")
    @PropertyName("name")
    @SerializedName("name")
    public String name;

    @ColumnInfo(name = "business_name")
    @PropertyName("business_name")
    @SerializedName("business_name")
    public String businessName;

    @ColumnInfo(name = "type")
    @PropertyName("type")
    @SerializedName("type")
    public String type; // CUSTOMER, SUPPLIER, BOTH

    @ColumnInfo(name = "phone")
    @PropertyName("phone")
    @SerializedName("phone")
    public String phone;

    @ColumnInfo(name = "email")
    @PropertyName("email")
    @SerializedName("email")
    public String email;

    @ColumnInfo(name = "address")
    @PropertyName("address")
    @SerializedName("address")
    public String address;

    @ColumnInfo(name = "tax_number")
    @PropertyName("tax_number")
    @SerializedName("tax_number")
    public String taxNumber;

    @ColumnInfo(name = "bank_account")
    @PropertyName("bank_account")
    @SerializedName("bank_account")
    public String bankAccount;

    @ColumnInfo(name = "notes")
    @PropertyName("notes")
    @SerializedName("notes")
    public String notes;

    @ColumnInfo(name = "credit_limit")
    @PropertyName("credit_limit")
    @SerializedName("credit_limit")
    public double creditLimit;

    @ColumnInfo(name = "account_id")
    @PropertyName("account_id")
    @SerializedName("account_id")
    public String accountId; // UUID linked to Chart of Accounts

    @ColumnInfo(name = "current_balance")
    @PropertyName("current_balance")
    @SerializedName("current_balance")
    public double currentBalance;

    public Partner() { super(); }

    @Override
    public String toString() { return name != null ? name : ""; }
}
