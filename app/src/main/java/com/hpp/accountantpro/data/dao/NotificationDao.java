package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import com.hpp.accountantpro.data.entities.AppNotification;
import java.util.List;

@Dao
public interface NotificationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(AppNotification notification);

    @Query("SELECT * FROM notifications WHERE is_deleted = 0 ORDER BY created_at DESC")
    LiveData<List<AppNotification>> getAllNotifications();

    @Query("SELECT COUNT(*) FROM notifications WHERE is_read = 0 AND is_deleted = 0")
    LiveData<Integer> getUnreadCount();

    @Query("UPDATE notifications SET is_read = 1 WHERE id = :id")
    void markAsRead(String id);
}
