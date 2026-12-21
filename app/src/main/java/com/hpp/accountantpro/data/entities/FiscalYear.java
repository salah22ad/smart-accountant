package com.hpp.accountantpro.data.entities;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "fiscal_years")
public class FiscalYear {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public String id;

    @ColumnInfo(name = "year")
    public int year;

    @ColumnInfo(name = "status")
    public String status = "OPEN";

    @ColumnInfo(name = "closing_entry_id")
    public String closingEntryId;

    @ColumnInfo(name = "closed_at")
    public long closedAt = 0L;

    @ColumnInfo(name = "closed_by")
    public String closedBy;

    @ColumnInfo(name = "is_synced")
    public boolean isSynced = false;

    @ColumnInfo(name = "updated_at")
    public long updatedAt = 0L;

    public FiscalYear() {}
}
