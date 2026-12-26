package com.hpp.accountantpro.data.entities;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.util.UUID;

@Entity(
    tableName = "cash_shifts",
    indices = {
        @Index(value = {"user_id", "status"}),
        @Index(value = {"box_id", "status"})
    }
)
public class CashShift {

    public static final String STATUS_OPEN = "OPEN";
    public static final String STATUS_PENDING_HANDOVER = "PENDING_HANDOVER";
    public static final String STATUS_CLOSED = "CLOSED";

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public String id = UUID.randomUUID().toString();

    @ColumnInfo(name = "shift_number")
    public String shiftNumber;

    @ColumnInfo(name = "user_id")
    public String userId;

    @ColumnInfo(name = "user_name")
    public String userName;

    @ColumnInfo(name = "box_id")
    public String boxId;

    @ColumnInfo(name = "opening_balance")
    public double openingBalance = 0.0;

    @ColumnInfo(name = "expected_closing_balance")
    public double expectedClosingBalance = 0.0;

    @ColumnInfo(name = "actual_closing_balance")
    public double actualClosingBalance = 0.0;

    @ColumnInfo(name = "variance")
    public double variance = 0.0;

    @ColumnInfo(name = "transit_amount")
    public double transitAmount = 0.0;

    @NonNull
    @ColumnInfo(name = "status")
    public String status = STATUS_OPEN;

    @ColumnInfo(name = "opened_at")
    public long openedAt = System.currentTimeMillis();

    @Nullable
    @ColumnInfo(name = "closed_at")
    public Long closedAt;

    @Nullable
    @ColumnInfo(name = "approved_by")
    public String approvedBy;

    @Nullable
    @ColumnInfo(name = "approved_at")
    public Long approvedAt;

    @Nullable
    @ColumnInfo(name = "notes")
    public String notes;

    @ColumnInfo(name = "is_synced")
    public boolean isSynced = false;

    @ColumnInfo(name = "updated_at")
    public long updatedAt = System.currentTimeMillis();
}
