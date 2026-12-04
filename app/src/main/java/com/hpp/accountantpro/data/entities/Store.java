package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(tableName = "stores")
public class Store extends BaseEntity {

    @ColumnInfo(name = "name")
    @PropertyName("name")
    @SerializedName("name")
    public String name;

    @ColumnInfo(name = "location")
    @PropertyName("location")
    @SerializedName("location")
    public String location;

    public Store() {
        super();
    }
}
