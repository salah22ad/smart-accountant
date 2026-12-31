package com.hpp.accountantpro.data.entities;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "stock_movements",
    foreignKeys = {
        @ForeignKey(entity = Product.class, parentColumns = "id", childColumns = "product_id", onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = Store.class, parentColumns = "id", childColumns = "store_id", onDelete = ForeignKey.CASCADE)
    },
    indices = {
        @Index(value = "shift_id"),
        @Index(value = "product_id"),
        @Index(value = "store_id"),
        @Index(value = "movement_date"),
        @Index(value = "reference_id")
    }
)
public class StockMovement extends BaseEntity {

    @ColumnInfo(name = "movement_date")
    @SerializedName("movement_date")
    public long movementDate;

    @NonNull
    @ColumnInfo(name = "product_id")
    @SerializedName("product_id")
    public String productId = "";

    @NonNull
    @ColumnInfo(name = "store_id")
    @SerializedName("store_id")
    public String storeId = "";

    @ColumnInfo(name = "movement_type")
    @SerializedName("movement_type")
    public String movementType; // OPENING, PURCHASE, SALE, SALES_RETURN, PURCHASE_RETURN, ADJUSTMENT_IN, ADJUSTMENT_OUT

    @ColumnInfo(name = "quantity_in")
    @SerializedName("quantity_in")
    public double quantityIn;

    @ColumnInfo(name = "quantity_out")
    @SerializedName("quantity_out")
    public double quantityOut;

    @ColumnInfo(name = "unit_cost")
    @SerializedName("unit_cost")
    public double unitCost;

    @ColumnInfo(name = "balance_after")
    @SerializedName("balance_after")
    public double balanceAfter;

    @ColumnInfo(name = "reference_type")
    @SerializedName("reference_type")
    public String referenceType;

    @ColumnInfo(name = "reference_id")
    @SerializedName("reference_id")
    public String referenceId;

    @ColumnInfo(name = "notes")
    @SerializedName("notes")
    public String notes;

    @ColumnInfo(name = "user_id")
    @SerializedName("user_id")
    public String userId;

    @ColumnInfo(name = "shift_id")
    public String shiftId;

    @ColumnInfo(name = "lot_code") @com.google.gson.annotations.SerializedName("lot_code")
    public String lotCode;

    @ColumnInfo(name = "lot_expiry") @com.google.gson.annotations.SerializedName("lot_expiry")
    public String lotExpiry;

    public StockMovement() {
        super();
        this.movementDate = System.currentTimeMillis();
    }
}
