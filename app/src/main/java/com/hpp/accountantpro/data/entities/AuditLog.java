package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import com.google.gson.annotations.SerializedName;

@Entity(tableName = "audit_logs")
public class AuditLog extends BaseEntity {

    @ColumnInfo(name = "user_id")
    @SerializedName("user_id")
    public String userId;

    @ColumnInfo(name = "user_name")
    @SerializedName("user_name")
    public String userName;

    @ColumnInfo(name = "action_type")
    @SerializedName("action_type")
    public String actionType; // LOGIN, DELETE, UPDATE

    @ColumnInfo(name = "details")
    @SerializedName("details")
    public String details;

    @ColumnInfo(name = "timestamp")
    @SerializedName("timestamp")
    public long timestamp;

    public AuditLog() {
        super();
        this.timestamp = System.currentTimeMillis();
    }

    @Ignore
    public AuditLog(String userId, String userName, String actionType, String details) {
        super();
        this.userId = userId;
        this.userName = userName;
        this.actionType = actionType;
        this.details = details;
        this.timestamp = System.currentTimeMillis();
    }
}
