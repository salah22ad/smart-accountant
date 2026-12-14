package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import com.hpp.accountantpro.data.entities.AuditLog;
import java.util.List;

@Dao
public interface AuditLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(AuditLog log);

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT :limit")
    LiveData<List<AuditLog>> getRecentLogs(int limit);

    @Query("SELECT * FROM audit_logs WHERE user_id = :userId ORDER BY created_at DESC LIMIT 30")
    List<AuditLog> getLogsByUserIdSync(String userId);

}
