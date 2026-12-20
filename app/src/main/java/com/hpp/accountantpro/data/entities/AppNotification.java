package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import com.google.gson.annotations.SerializedName;

@Entity(tableName = "notifications")
public class AppNotification extends BaseEntity {

    @ColumnInfo(name = "title")
    @SerializedName("title")
    public String title;

    @ColumnInfo(name = "message")
    @SerializedName("message")
    public String message;

    @ColumnInfo(name = "target_user_id")
    @SerializedName("target_user_id")
    public String targetUserId;

    @ColumnInfo(name = "is_read")
    @SerializedName("is_read")
    public boolean isRead;

    @ColumnInfo(name = "type")
    @SerializedName("type")
    public String type; // ALERT, INFO, TRANSACTION

    public AppNotification() { super(); }

    @Ignore
    public AppNotification(String title, String message, String targetUserId, String type) {
        super();
        this.title = title;
        this.message = message;
        this.targetUserId = targetUserId;
        this.type = type;
        this.isRead = false;
    }
}
