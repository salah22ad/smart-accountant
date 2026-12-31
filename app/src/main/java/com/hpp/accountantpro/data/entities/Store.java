package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import com.google.gson.annotations.SerializedName;

@Entity(tableName = "stores")
public class Store extends BaseEntity {

    @ColumnInfo(name = "name")
    @SerializedName("name")
    public String name;

    @ColumnInfo(name = "location")
    @SerializedName("location")
    public String location;

    @ColumnInfo(name="keeper") @SerializedName("keeper")
    public String keeper;
    @ColumnInfo(name="contact_phone") @SerializedName("contact_phone")
    public String contactPhone;
    @ColumnInfo(name="notes") @SerializedName("notes")
    public String notes;

    public Store() {
        super();
    }
}
