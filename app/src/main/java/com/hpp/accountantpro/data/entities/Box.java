package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "boxes",
    foreignKeys = {
        @ForeignKey(entity = Currency.class, parentColumns = "id", childColumns = "currency_id"),
        @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "account_id")
    },
    indices = {@Index(value = "currency_id"), @Index(value = "account_id")}
)
public class Box extends BaseEntity {

    @ColumnInfo(name = "name")
    @SerializedName("name")
    public String name;

    @ColumnInfo(name = "currency_id")
    @SerializedName("currency_id")
    public String currencyId; // UUID

    @ColumnInfo(name = "account_id")
    @SerializedName("account_id")
    public String accountId; // UUID

    @ColumnInfo(name = "balance")
    @SerializedName("balance")
    public double balance;

    public Box() { super(); }
}