package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import com.google.gson.annotations.SerializedName;

@Entity(tableName = "currencies", indices = {@Index(value = "code", unique = true)})
public class Currency extends BaseEntity {

    @ColumnInfo(name = "name")
    @SerializedName("name")
    public String name;

    @ColumnInfo(name = "code")
    @SerializedName("code")
    public String code; // USD, YER

    @ColumnInfo(name = "symbol")
    @SerializedName("symbol")
    public String symbol;

    @ColumnInfo(name = "exchange_rate")
    @SerializedName("exchange_rate")
    public double exchangeRate;

    @ColumnInfo(name = "is_base_currency")
    @SerializedName("is_base_currency")
    public boolean isBaseCurrency;

    @ColumnInfo(name = "subunit_name")
    @SerializedName("subunit_name")
    public String subunitName;

    public Currency() {
        super();
    }
}
