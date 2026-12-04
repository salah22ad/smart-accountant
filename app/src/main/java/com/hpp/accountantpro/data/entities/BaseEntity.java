package com.hpp.accountantpro.data.entities;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.PrimaryKey;
import com.google.firebase.database.PropertyName; 
import com.google.gson.annotations.SerializedName;
import java.util.UUID;

/**
 * الكلاس الأساسي لجميع جداول قاعدة البيانات.
 * يوفر معرفاً فريداً عالمياً (UUID) ويدعم حقول المزامنة والحماية.
 */
public class BaseEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    @PropertyName("id")
    @SerializedName("id")
    public String id;

    @ColumnInfo(name = "created_at")
    @PropertyName("created_at")
    @SerializedName("created_at")
    public Long createdAt;

    @ColumnInfo(name = "updated_at")
    @PropertyName("updated_at")
    @SerializedName("updated_at")
    public Long updatedAt;

    @ColumnInfo(name = "is_synced")
    @PropertyName("is_synced")
    @SerializedName("is_synced")
    public boolean isSynced; // هل تمت مزامنة هذا السجل مع السيرفر؟

    @ColumnInfo(name = "is_deleted")
    @PropertyName("is_deleted")
    @SerializedName("is_deleted")
    public boolean isDeleted; // للحذف المنطقي (Soft Delete) لضمان التزامن

    public BaseEntity() {
        // توليد معرف فريد عالمياً عند إنشاء أي كائن جديد
        this.id = UUID.randomUUID().toString();
        this.createdAt = System.currentTimeMillis();
        this.updatedAt = System.currentTimeMillis();
        this.isSynced = false;
        this.isDeleted = false;
    }
}