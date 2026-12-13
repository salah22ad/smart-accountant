package com.hpp.accountantpro.data.entities;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "stock_balances",
    primaryKeys = {"product_id", "store_id"},
    foreignKeys = {
        @ForeignKey(entity = Product.class, parentColumns = "id", childColumns = "product_id", onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = Store.class, parentColumns = "id", childColumns = "store_id", onDelete = ForeignKey.CASCADE)
    },
    indices = {@Index(value = "store_id")}
)
public class StockBalance {

    @NonNull
    @ColumnInfo(name = "product_id")
    @PropertyName("product_id")
    @SerializedName("product_id")
    public String productId; // UUID

    @NonNull
    @ColumnInfo(name = "store_id")
    @PropertyName("store_id")
    @SerializedName("store_id")
    public String storeId; // UUID

    @ColumnInfo(name = "quantity")
    @PropertyName("quantity")
    @SerializedName("quantity")
    public double quantity;

    @ColumnInfo(name = "last_updated")
    @PropertyName("last_updated")
    @SerializedName("last_updated")
    public long lastUpdated;

    public StockBalance() {
        this.lastUpdated = System.currentTimeMillis();
    }

    @Ignore
    public StockBalance(@NonNull String productId, @NonNull String storeId, double quantity) {
        this.productId = productId;
        this.storeId = storeId;
        this.quantity = quantity;
        this.lastUpdated = System.currentTimeMillis();
    }
}
