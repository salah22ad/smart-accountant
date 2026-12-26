package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.Box;
import java.util.List;

@Dao
public interface BoxDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Box box);

    @Update
    void update(Box box);

    @Query("SELECT * FROM boxes WHERE is_deleted = 0 ORDER BY name ASC")
    LiveData<List<Box>> getAllBoxes();

    @Query("SELECT * FROM boxes WHERE id = :id LIMIT 1")
    LiveData<Box> getBoxById(String id);

    @Query("UPDATE boxes SET balance = balance + :amount WHERE id = :boxId")
    void updateBoxBalance(String boxId, double amount);

    @Query("SELECT COALESCE(SUM(balance), 0.0) FROM boxes WHERE id = :boxId AND is_deleted = 0")
    double getCurrentBalance(String boxId);

    @Query("SELECT * FROM boxes")
    List<Box> getAllBoxesSync();

    @Query("SELECT * FROM boxes WHERE currency_id = :currencyId AND is_deleted = 0 ORDER BY name ASC")
    LiveData<List<Box>> getBoxesByCurrency(String currencyId);

    @Query("SELECT * FROM boxes WHERE id = :id LIMIT 1")
    Box getBoxByIdSync(String id);

    @Query("SELECT account_id FROM boxes WHERE id = :boxId LIMIT 1")
    String getAccountIdByBoxId(String boxId);

    // الصناديق النشطة فقط (للواجهات والمحرك) — تبقى getAllBoxesSync شاملة للمزامنة والزرع
    @Query("SELECT * FROM boxes WHERE is_deleted = 0 ORDER BY name ASC")
    List<Box> getAllActiveBoxesSync();

    @Query("SELECT * FROM boxes WHERE account_id = :accountId AND is_deleted = 0 LIMIT 1")
    Box getBoxByAccountIdSync(String accountId);

    @Query("SELECT * FROM boxes WHERE is_synced = 0")
    List<Box> getUnsyncedBoxesSync();

    @Query("UPDATE boxes SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    @Query("UPDATE boxes SET balance = :balance WHERE id = :boxId")
    void setBoxBalanceSync(String boxId, double balance);

    @Query("DELETE FROM boxes WHERE id = :id")
    void deleteBoxByIdSync(String id);

    // ===== Guest Migration (Phase 2.2) =====
    @Query("UPDATE boxes SET is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void markAllBoxesUnsyncedSync(long now);
}
