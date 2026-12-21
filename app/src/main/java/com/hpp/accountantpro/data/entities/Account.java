package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "accounts",
    foreignKeys = @ForeignKey(
        entity = Account.class,
        parentColumns = "id",
        childColumns = "parent_id",
        onDelete = ForeignKey.RESTRICT
    ),
    indices = {@Index(value = "code", unique = true), @Index(value = "parent_id")}
)
public class Account extends BaseEntity {

    @ColumnInfo(name = "name")
    @SerializedName("name")
    public String name;

    @ColumnInfo(name = "code")
    @SerializedName("code")
    public String code;

    @ColumnInfo(name = "parent_id")
    @SerializedName("parent_id")
    public String parentId; // UUID (String)

    @ColumnInfo(name = "type")
    @SerializedName("type")
    public String type; // Enum stored as String

    @ColumnInfo(name = "nature")
    @SerializedName("nature")
    public String nature; // Enum stored as String

    @ColumnInfo(name = "level")
    @SerializedName("level")
    public int level;

    @ColumnInfo(name = "is_leaf")
    @SerializedName("is_leaf")
    public boolean isLeaf;

    @ColumnInfo(name = "current_balance")
    @SerializedName("current_balance")
    public double currentBalance;

    @ColumnInfo(name = "is_active")
    @SerializedName("is_active")
    public boolean isActive;

    @ColumnInfo(name = "is_system")
    @SerializedName("is_system")
    public boolean isSystem = false;

    @ColumnInfo(name = "code_status")
    public String codeStatus = "CONFIRMED";

    @ColumnInfo(name = "requested_code")
    public String requestedCode;

    @ColumnInfo(name = "code_confirmed_at")
    public long codeConfirmedAt = 0L;

    @ColumnInfo(name = "created_by_code")
    public String createdByCode;

    public Account() { super(); }

    @Ignore
    public Account(String name, String code, String type, String nature, int level, boolean isLeaf, String parentId) {
        super();
        this.name = name;
        this.code = code;
        this.type = type;
        this.nature = nature;
        this.level = level;
        this.isLeaf = isLeaf;
        this.parentId = parentId;
        this.currentBalance = 0.0;
        this.isActive = true;
        this.isSystem = com.hpp.accountantpro.utils.AccountConstants.isSystemCode(code);
    }
    @Override
    public String toString() {
        return code + " - " + name;
    }
}