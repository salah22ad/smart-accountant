package com.hpp.accountantpro.data.entities;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "balance_snapshots")
public class BalanceSnapshot {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public String id;

    @ColumnInfo(name = "fiscal_year")
    public int fiscalYear;

    @ColumnInfo(name = "account_id")
    public String accountId;

    @ColumnInfo(name = "account_code")
    public String accountCode;

    @ColumnInfo(name = "closing_balance")
    public double closingBalance;

    @ColumnInfo(name = "snapshot_type")
    public String snapshotType = "YEAR_END";

    @ColumnInfo(name = "created_at")
    public long createdAt = 0L;

    @ColumnInfo(name = "is_synced")
    public boolean isSynced = false;

    public BalanceSnapshot() {}
}
